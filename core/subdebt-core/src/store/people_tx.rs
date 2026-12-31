use rusqlite::{params, OptionalExtension, Transaction};
use uuid::Uuid;

use crate::engine::{build_obligation_views, compute_fifo_allocations};
use crate::error::LedgerError;
use crate::model::{EntryDirection, OverpaymentChoice, SettlementMode};
use crate::money::{checked_sub, validate_iso_date};

use super::accounts_repo::{ensure_can_debit, load_account_row};
use super::people_queries::{
    load_allocations_for_person, load_obligations_for_person, load_payments_for_person,
};
use super::{append_revision, next_sort_order, RevisionEntry};

pub(crate) fn normalize_due_date(raw: &Option<String>) -> Result<Option<String>, LedgerError> {
    match raw {
        Some(d) if !d.trim().is_empty() => Ok(Some(validate_iso_date(d)?)),
        _ => Ok(None),
    }
}

pub(crate) fn active_allocated_for_obligation(
    tx: &Transaction<'_>,
    ob_id: &str,
) -> Result<i64, LedgerError> {
    tx.query_row(
        "SELECT COALESCE(SUM(a.amount_minor), 0)
         FROM allocations a
         INNER JOIN payments p ON p.id = a.payment_id
         WHERE a.obligation_id = ?1 AND a.is_active = 1 AND p.is_reversed = 0",
        params![ob_id],
        |r| r.get(0),
    )
    .map_err(|_| LedgerError::storage("query_allocations_failed"))
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn apply_person_entry_tx(
    tx: &Transaction<'_>,
    op_id: &str,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    due_date: Option<&str>,
    note: Option<&str>,
    is_opening_balance: bool,
    mode: SettlementMode,
    target_obligation_id: Option<&str>,
    overpayment: OverpaymentChoice,
    ts: i64,
) -> Result<(Option<String>, Option<String>, i64, i64), LedgerError> {
    if mode == SettlementMode::NewObligation {
        let id = insert_obligation(
            tx,
            person_id,
            direction,
            currency,
            amount_minor,
            effective_date,
            due_date,
            note,
            is_opening_balance,
            ts,
            op_id,
        )?;
        return Ok((Some(id), None, 0, 0));
    }

    let obligations = load_obligations_for_person(tx, person_id)?;
    let payments = load_payments_for_person(tx, person_id)?;
    let allocations = load_allocations_for_person(tx, person_id)?;
    let views = build_obligation_views(&obligations, &allocations, &payments, effective_date)?;

    let target_id = if mode == SettlementMode::TargetObligation {
        let id = target_obligation_id
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| LedgerError::validation("target_obligation_required"))?;
        let found = views
            .iter()
            .find(|o| o.id == id && !o.is_voided)
            .ok_or_else(|| LedgerError::not_found("target_obligation"))?;
        if found.currency != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        if found.direction != direction.opposite() {
            return Err(LedgerError::validation("target_direction_mismatch"));
        }
        Some(id)
    } else {
        None
    };

    let (lines, allocated, excess) =
        compute_fifo_allocations(&views, currency, direction, amount_minor, target_id)?;
    if excess > 0 && overpayment == OverpaymentChoice::Reject {
        return Err(LedgerError::OverpaymentRequiresChoice {
            excess_minor: excess,
        });
    }

    let mut pay_id_out = None;
    if allocated > 0 {
        let pay_id = insert_payment(
            tx,
            person_id,
            direction,
            currency,
            allocated,
            effective_date,
            note,
            ts,
            op_id,
        )?;
        let mut alloc_sum = 0i64;
        for line in &lines {
            let alloc_id = Uuid::new_v4().to_string();
            tx.execute(
                "INSERT INTO allocations (id, payment_id, obligation_id, amount_minor, is_active) VALUES (?1, ?2, ?3, ?4, 1)",
                params![alloc_id, pay_id, line.obligation_id, line.allocated_minor],
            )
            .map_err(|_| LedgerError::storage("insert_allocation_failed"))?;
            alloc_sum = alloc_sum
                .checked_add(line.allocated_minor)
                .ok_or(LedgerError::AmountOverflow)?;
        }
        if alloc_sum != allocated {
            return Err(LedgerError::invalid_state("allocation_sum_mismatch"));
        }
        pay_id_out = Some(pay_id);
    }

    let opp_id_out = if excess > 0 {
        Some(insert_obligation(
            tx,
            person_id,
            direction,
            currency,
            excess,
            effective_date,
            due_date,
            note,
            false,
            ts,
            op_id,
        )?)
    } else {
        None
    };
    Ok((
        pay_id_out.or_else(|| opp_id_out.clone()),
        opp_id_out,
        allocated,
        excess,
    ))
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_obligation(
    tx: &Transaction<'_>,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    due_date: Option<&str>,
    note: Option<&str>,
    is_opening_balance: bool,
    ts: i64,
    op_id: &str,
) -> Result<String, LedgerError> {
    let id = Uuid::new_v4().to_string();
    let sort_order = next_sort_order(tx)?;
    tx.execute(
        "INSERT INTO obligations (id, person_id, direction, currency, amount_minor, effective_date, due_date, note, is_opening_balance, is_voided, created_at_epoch_ms, sort_order)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, 0, ?10, ?11)",
        params![id, person_id, direction.as_str(), currency, amount_minor, effective_date, due_date, note, if is_opening_balance { 1i64 } else { 0i64 }, ts, sort_order],
    )
    .map_err(|_| LedgerError::storage("insert_obligation_failed"))?;
    let json = serde_json::json!({ "id": id, "direction": direction.as_str(), "amount_minor": amount_minor }).to_string();
    append_revision(
        tx,
        &RevisionEntry {
            operation_id: op_id,
            entity_type: "obligation",
            entity_id: &id,
            action: "create",
            previous_json: None,
            new_json: Some(&json),
            created_at_epoch_ms: ts,
        },
    )?;
    Ok(id)
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_payment(
    tx: &Transaction<'_>,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    note: Option<&str>,
    ts: i64,
    op_id: &str,
) -> Result<String, LedgerError> {
    let id = Uuid::new_v4().to_string();
    let sort_order = next_sort_order(tx)?;
    tx.execute(
        "INSERT INTO payments (id, person_id, direction, currency, amount_minor, effective_date, note, is_reversed, reversed_by_operation_id, created_at_epoch_ms, sort_order)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, 0, NULL, ?8, ?9)",
        params![id, person_id, direction.as_str(), currency, amount_minor, effective_date, note, ts, sort_order],
    )
    .map_err(|_| LedgerError::storage("insert_payment_failed"))?;
    let json = serde_json::json!({ "id": id, "direction": direction.as_str(), "amount_minor": amount_minor }).to_string();
    append_revision(
        tx,
        &RevisionEntry {
            operation_id: op_id,
            entity_type: "payment",
            entity_id: &id,
            action: "create",
            previous_json: None,
            new_json: Some(&json),
            created_at_epoch_ms: ts,
        },
    )?;
    Ok(id)
}

pub(crate) fn reverse_linked_obligation_events(
    tx: &Transaction<'_>,
    obligation_id: &str,
    op_id: &str,
) -> Result<(), LedgerError> {
    tx.execute(
        "UPDATE financial_events
         SET is_reversed = 1, reversed_by_operation_id = ?1
         WHERE is_reversed = 0
           AND (
             person_obligation_id = ?2
             OR id IN (SELECT event_id FROM person_ledger_links WHERE obligation_id = ?2)
           )",
        params![op_id, obligation_id],
    )
    .map_err(|_| LedgerError::storage("reverse_linked_event_failed"))?;
    Ok(())
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn sync_linked_obligation_event(
    tx: &Transaction<'_>,
    obligation_id: &str,
    direction: EntryDirection,
    old_amount_minor: i64,
    new_amount_minor: i64,
    new_effective_date: &str,
    new_note: Option<&str>,
) -> Result<(), LedgerError> {
    let mut stmt = tx
        .prepare(
            "SELECT id, currency FROM financial_events
             WHERE is_reversed = 0
               AND person_payment_id IS NULL
               AND event_kind = 'person_link'
               AND (
                 person_obligation_id = ?1
                 OR id IN (
                   SELECT event_id FROM person_ledger_links
                   WHERE obligation_id = ?1 AND payment_id IS NULL
                 )
               )",
        )
        .map_err(|_| LedgerError::storage("find_linked_event_failed"))?;
    let events = stmt
        .query_map(params![obligation_id], |r| {
            Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?))
        })
        .map_err(|_| LedgerError::storage("query_linked_event_failed"))?
        .collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("row_linked_event_failed"))?;
    drop(stmt);

    for (event_id, currency) in events {
        if direction == EntryDirection::Gave && new_amount_minor > old_amount_minor {
            let increase = checked_sub(new_amount_minor, old_amount_minor)?;
            let account_id: Option<String> = tx
                .query_row(
                    "SELECT account_id FROM postings
                     WHERE event_id = ?1 AND ledger_bucket = 'asset' AND account_id IS NOT NULL
                     LIMIT 1",
                    params![event_id],
                    |r| r.get(0),
                )
                .optional()
                .map_err(|_| LedgerError::storage("load_linked_account_failed"))?;
            if let Some(aid) = account_id {
                let acc = load_account_row(tx, &aid)?;
                ensure_can_debit(tx, &acc, &currency, increase)?;
            }
        }
        let (asset_delta, receivable_delta) = match direction {
            EntryDirection::Gave => (
                new_amount_minor
                    .checked_neg()
                    .ok_or(LedgerError::AmountOverflow)?,
                new_amount_minor,
            ),
            EntryDirection::Got => (
                new_amount_minor,
                new_amount_minor
                    .checked_neg()
                    .ok_or(LedgerError::AmountOverflow)?,
            ),
        };
        tx.execute(
            "UPDATE financial_events
             SET gross_amount_minor = ?1, effective_date = ?2, note = ?3
             WHERE id = ?4",
            params![new_amount_minor, new_effective_date, new_note, event_id],
        )
        .map_err(|_| LedgerError::storage("update_linked_event_failed"))?;
        tx.execute(
            "UPDATE postings SET delta_minor = ?1 WHERE event_id = ?2 AND ledger_bucket = 'asset'",
            params![asset_delta, event_id],
        )
        .map_err(|_| LedgerError::storage("update_asset_posting_failed"))?;
        tx.execute(
            "UPDATE postings SET delta_minor = ?1 WHERE event_id = ?2 AND ledger_bucket = 'receivable'",
            params![receivable_delta, event_id],
        )
        .map_err(|_| LedgerError::storage("update_receivable_posting_failed"))?;
    }
    Ok(())
}
