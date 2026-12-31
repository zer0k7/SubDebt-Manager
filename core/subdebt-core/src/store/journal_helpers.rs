use rusqlite::{params, OptionalExtension, Transaction};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::money::{checked_add, parse_positive_minor};
use crate::money_engine::{validate_balanced_postings, PostingSpec};
use crate::money_model::FinancialEventKind;

use super::accounts_repo::{ensure_can_debit, load_account_row};
use super::people_repo::active_allocated_for_obligation;
use super::{append_revision, next_sort_order, normalize_required_label, RevisionEntry};

pub(crate) fn parse_and_validate_splits(
    splits: &[crate::money_model::CategorySplitInput],
    currency: &str,
    amount_minor: i64,
) -> Result<Vec<(String, i64)>, LedgerError> {
    if splits.is_empty() {
        return Ok(Vec::new());
    }
    let mut out = Vec::with_capacity(splits.len());
    let mut sum = 0i64;
    for sp in splits {
        let cat = normalize_required_label(&sp.category, "split_category_required", 60)?;
        let amt = parse_positive_minor(&sp.amount_input, currency)?;
        sum = checked_add(sum, amt)?;
        out.push((cat, amt));
    }
    if sum != amount_minor {
        return Err(LedgerError::SplitSumMismatch);
    }
    Ok(out)
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_expense_tx(
    tx: &Transaction<'_>,
    op_id: &str,
    account_id: &str,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    category: &str,
    note: Option<&str>,
    parsed_splits: &[(String, i64)],
    ts: i64,
) -> Result<String, LedgerError> {
    let account = if account_id.is_empty() {
        None
    } else {
        let acc = load_account_row(tx, account_id)?;
        ensure_can_debit(tx, &acc, currency, amount_minor)?;
        Some(acc.id)
    };
    let neg = amount_minor
        .checked_neg()
        .ok_or(LedgerError::AmountOverflow)?;
    let postings = vec![
        PostingSpec {
            ledger_bucket: if account.is_some() {
                "asset"
            } else {
                "adjustment"
            },
            account_id: account,
            currency: currency.to_string(),
            delta_minor: neg,
        },
        PostingSpec {
            account_id: None,
            ledger_bucket: "expense",
            currency: currency.to_string(),
            delta_minor: amount_minor,
        },
    ];
    let event_id = insert_event_with_postings(
        tx,
        FinancialEventKind::Expense,
        currency,
        amount_minor,
        0,
        effective_date,
        Some(category),
        note,
        None,
        None,
        None,
        ts,
        &postings,
    )?;
    if parsed_splits.is_empty() {
        insert_category_split(tx, &event_id, category, amount_minor, true)?;
    } else {
        for (cat, amt) in parsed_splits {
            insert_category_split(tx, &event_id, cat, *amt, true)?;
        }
    }
    append_revision(
        tx,
        &RevisionEntry {
            operation_id: op_id,
            entity_type: "financial_event",
            entity_id: &event_id,
            action: "create_expense",
            previous_json: None,
            new_json: None,
            created_at_epoch_ms: ts,
        },
    )?;
    Ok(event_id)
}

pub(crate) fn reverse_event_tx(
    tx: &Transaction<'_>,
    op_id: &str,
    event_id: &str,
    reason: Option<&str>,
    ts: i64,
) -> Result<(), LedgerError> {
    let (kind_str, is_reversed, person_ob_id, person_pay_id): (String, i64, Option<String>, Option<String>) = tx
        .query_row("SELECT event_kind, is_reversed, person_obligation_id, person_payment_id FROM financial_events WHERE id = ?1", params![event_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)))
        .optional().map_err(|_| LedgerError::storage("load_event_failed"))?.ok_or_else(|| LedgerError::not_found("financial_event"))?;
    if is_reversed != 0 {
        return Err(LedgerError::invalid_state("event_already_reversed"));
    }
    let kind = FinancialEventKind::from_db(&kind_str)
        .ok_or_else(|| LedgerError::invalid_state("invalid_event_kind"))?;

    let active_plan_links: i64 = tx
        .query_row(
            "SELECT COUNT(*) FROM plan_payment_links WHERE event_id = ?1 AND is_active = 1",
            params![event_id],
            |r| r.get(0),
        )
        .map_err(|_| LedgerError::storage("check_plan_links_failed"))?;
    if active_plan_links > 0 {
        return Err(LedgerError::invalid_state("event_linked_to_plan"));
    }

    if kind == FinancialEventKind::Expense || kind == FinancialEventKind::SharedBill {
        let active_refunds: i64 = tx.query_row(
            "SELECT COUNT(*) FROM financial_events WHERE related_event_id = ?1 AND event_kind = 'refund' AND is_reversed = 0",
            params![event_id], |r| r.get(0),
        ).map_err(|_| LedgerError::storage("check_refunds_failed"))?;
        if active_refunds > 0 {
            return Err(LedgerError::invalid_state("has_linked_refunds"));
        }
    }

    if kind == FinancialEventKind::SharedBill {
        let allocated: i64 = tx.query_row(
            "SELECT COALESCE(SUM(a.amount_minor), 0) FROM shared_bill_participants sbp INNER JOIN allocations a ON a.obligation_id = sbp.obligation_id INNER JOIN payments p ON p.id = a.payment_id WHERE sbp.event_id = ?1 AND a.is_active = 1 AND p.is_reversed = 0",
            params![event_id], |r| r.get(0),
        ).map_err(|_| LedgerError::storage("check_shared_allocations_failed"))?;
        if allocated > 0 {
            return Err(LedgerError::ReallocationRequired {
                allocated_minor: allocated,
            });
        }
        tx.execute("UPDATE obligations SET is_voided = 1 WHERE id IN (SELECT obligation_id FROM shared_bill_participants WHERE event_id = ?1)", params![event_id])
            .map_err(|_| LedgerError::storage("void_shared_obligations_failed"))?;
    }

    if let Some(ob_id) = person_ob_id {
        let allocated = active_allocated_for_obligation(tx, &ob_id)?;
        if allocated > 0 {
            return Err(LedgerError::ReallocationRequired {
                allocated_minor: allocated,
            });
        }
        tx.execute(
            "UPDATE obligations SET is_voided = 1 WHERE id = ?1",
            params![ob_id],
        )
        .map_err(|_| LedgerError::storage("void_linked_ob_failed"))?;
    }

    if let Some(pay_id) = person_pay_id {
        tx.execute(
            "UPDATE payments SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE id = ?2",
            params![op_id, pay_id],
        )
        .map_err(|_| LedgerError::storage("reverse_linked_pay_failed"))?;
        tx.execute(
            "UPDATE allocations SET is_active = 0 WHERE payment_id = ?1",
            params![pay_id],
        )
        .map_err(|_| LedgerError::storage("deactivate_linked_allocs_failed"))?;
    }

    tx.execute(
        "UPDATE financial_events SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE id = ?2",
        params![op_id, event_id],
    )
    .map_err(|_| LedgerError::storage("reverse_event_failed"))?;
    let json = serde_json::json!({ "is_reversed": true, "reason": reason }).to_string();
    append_revision(
        tx,
        &RevisionEntry {
            operation_id: op_id,
            entity_type: "financial_event",
            entity_id: event_id,
            action: "reverse",
            previous_json: None,
            new_json: Some(&json),
            created_at_epoch_ms: ts,
        },
    )?;
    Ok(())
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_event_with_postings(
    tx: &Transaction<'_>,
    kind: FinancialEventKind,
    currency: &str,
    gross_amount_minor: i64,
    fee_minor: i64,
    effective_date: &str,
    category: Option<&str>,
    note: Option<&str>,
    related_event_id: Option<&str>,
    person_obligation_id: Option<&str>,
    person_payment_id: Option<&str>,
    ts: i64,
    postings: &[PostingSpec],
) -> Result<String, LedgerError> {
    validate_balanced_postings(postings)?;
    let event_id = Uuid::new_v4().to_string();
    let sort_order = next_sort_order(tx)?;
    tx.execute(
        "INSERT INTO financial_events (id, event_kind, currency, gross_amount_minor, fee_minor, effective_date, category, note, related_event_id, person_obligation_id, person_payment_id, is_reversed, reversed_by_operation_id, created_at_epoch_ms, sort_order)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, 0, NULL, ?12, ?13)",
        params![event_id, kind.as_str(), currency, gross_amount_minor, fee_minor, effective_date, category, note, related_event_id, person_obligation_id, person_payment_id, ts, sort_order],
    ).map_err(|_| LedgerError::storage("insert_event_failed"))?;
    for p in postings {
        let pid = Uuid::new_v4().to_string();
        tx.execute(
            "INSERT INTO postings (id, event_id, account_id, ledger_bucket, currency, delta_minor) VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
            params![pid, event_id, p.account_id, p.ledger_bucket, p.currency, p.delta_minor],
        ).map_err(|_| LedgerError::storage("insert_posting_failed"))?;
    }
    Ok(event_id)
}

pub(crate) fn insert_category_split(
    tx: &Transaction<'_>,
    event_id: &str,
    category: &str,
    amount_minor: i64,
    is_user_share: bool,
) -> Result<(), LedgerError> {
    let sid = Uuid::new_v4().to_string();
    tx.execute(
        "INSERT INTO category_splits (id, event_id, category, amount_minor, is_user_share) VALUES (?1, ?2, ?3, ?4, ?5)",
        params![sid, event_id, category, amount_minor, if is_user_share { 1i64 } else { 0i64 }],
    ).map_err(|_| LedgerError::storage("insert_category_split_failed"))?;
    Ok(())
}
