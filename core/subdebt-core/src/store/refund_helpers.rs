use rusqlite::{params, Transaction};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::EntryDirection;
use crate::money::{checked_add, checked_sub, parse_positive_minor};
use crate::money_engine::PostingSpec;
use crate::money_model::{CategorySplitInput, FinancialEventKind};

use super::journal_helpers::{insert_category_split, insert_event_with_postings};
use super::people_tx::insert_obligation;
use super::{append_revision, normalize_required_label, RevisionEntry};

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_shared_bill_tx(
    tx: &Transaction<'_>,
    op_id: &str,
    account_id: &str,
    currency: &str,
    total_minor: i64,
    user_share_minor: i64,
    others_sum: i64,
    effective_date: &str,
    category: &str,
    note: Option<&str>,
    participants: &[(String, i64)],
    ts: i64,
) -> Result<String, LedgerError> {
    let debit_neg = total_minor
        .checked_neg()
        .ok_or(LedgerError::AmountOverflow)?;
    let mut postings = vec![PostingSpec {
        account_id: Some(account_id.to_string()),
        ledger_bucket: "asset",
        currency: currency.to_string(),
        delta_minor: debit_neg,
    }];
    if user_share_minor > 0 {
        postings.push(PostingSpec {
            account_id: None,
            ledger_bucket: "expense",
            currency: currency.to_string(),
            delta_minor: user_share_minor,
        });
    }
    postings.push(PostingSpec {
        account_id: None,
        ledger_bucket: "receivable",
        currency: currency.to_string(),
        delta_minor: others_sum,
    });

    let event_id = insert_event_with_postings(
        tx,
        FinancialEventKind::SharedBill,
        currency,
        total_minor,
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
    if user_share_minor > 0 {
        insert_category_split(tx, &event_id, category, user_share_minor, true)?;
    }
    let ob_note = note
        .map(|n| format!("Shared bill: {}", n))
        .unwrap_or_else(|| format!("Shared bill ({})", category));
    for (pid, amt) in participants {
        let ob_id = insert_obligation(
            tx,
            pid,
            EntryDirection::Gave,
            currency,
            *amt,
            effective_date,
            None,
            Some(&ob_note),
            false,
            ts,
            op_id,
        )?;
        tx.execute("INSERT INTO shared_bill_participants (id, event_id, person_id, obligation_id, amount_minor) VALUES (?1, ?2, ?3, ?4, ?5)", params![Uuid::new_v4().to_string(), event_id, pid, ob_id, *amt])
            .map_err(|_| LedgerError::storage("insert_shared_participant_failed"))?;
        tx.execute("INSERT INTO person_ledger_links (id, event_id, account_id, obligation_id, payment_id, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, NULL, ?5)", params![Uuid::new_v4().to_string(), event_id, account_id, ob_id, ts])
            .map_err(|_| LedgerError::storage("insert_person_link_failed"))?;
    }
    append_revision(
        tx,
        &RevisionEntry {
            operation_id: op_id,
            entity_type: "financial_event",
            entity_id: &event_id,
            action: "create_shared_bill",
            previous_json: None,
            new_json: None,
            created_at_epoch_ms: ts,
        },
    )?;
    Ok(event_id)
}

pub(crate) fn resolve_refund_categories(
    tx: &Transaction<'_>,
    orig_event_id: &str,
    currency: &str,
    refund_minor: i64,
    orig_cat: Option<String>,
    requested: &[CategorySplitInput],
) -> Result<Vec<(String, i64)>, LedgerError> {
    if requested.is_empty() {
        let mut stmt = tx.prepare(
            "SELECT category, SUM(amount_minor) FROM category_splits WHERE event_id = ?1 AND is_user_share = 1 GROUP BY lower(category) ORDER BY MIN(rowid) ASC",
        ).map_err(|_| LedgerError::storage("prep_auto_cat_refund"))?;
        let splits: Vec<(String, i64)> = stmt
            .query_map(params![orig_event_id], |r| Ok((r.get(0)?, r.get(1)?)))
            .map_err(|_| LedgerError::storage("query_auto_cat_refund"))?
            .collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("row_auto_cat_refund"))?;
        if splits.is_empty() {
            return Ok(vec![(
                orig_cat.unwrap_or_else(|| "General".to_string()),
                refund_minor,
            )]);
        }
        let mut remaining_to_allocate = refund_minor;
        let mut out = Vec::new();
        for (cat, orig_amt) in splits {
            if remaining_to_allocate <= 0 {
                break;
            }
            let prev: i64 = tx.query_row(
                "SELECT COALESCE(SUM(cs.amount_minor), 0) FROM category_splits cs INNER JOIN financial_events e ON e.id = cs.event_id WHERE e.related_event_id = ?1 AND e.event_kind = 'refund' AND e.is_reversed = 0 AND lower(cs.category) = lower(?2)",
                params![orig_event_id, cat], |r| r.get(0),
            ).map_err(|_| LedgerError::storage("query_prev_auto_refund"))?;
            let cap = checked_sub(orig_amt, prev)?.max(0);
            let alloc = remaining_to_allocate.min(cap);
            if alloc > 0 {
                out.push((cat, alloc));
                remaining_to_allocate = checked_sub(remaining_to_allocate, alloc)?;
            }
        }
        if remaining_to_allocate > 0 {
            return Err(LedgerError::RefundLimitExceeded {
                refundable_minor: checked_sub(refund_minor, remaining_to_allocate)?,
            });
        }
        return Ok(out);
    }
    let mut sum = 0i64;
    let mut out = Vec::with_capacity(requested.len());
    for sp in requested {
        let cat = normalize_required_label(&sp.category, "split_category_required", 60)?;
        let amt = parse_positive_minor(&sp.amount_input, currency)?;
        let orig_cat_amt: i64 = tx.query_row(
            "SELECT COALESCE(SUM(amount_minor), 0) FROM category_splits WHERE event_id = ?1 AND lower(category) = lower(?2) AND is_user_share = 1",
            params![orig_event_id, cat], |r| r.get(0),
        ).map_err(|_| LedgerError::storage("query_orig_cat_failed"))?;
        let prev_refund: i64 = tx.query_row(
            "SELECT COALESCE(SUM(cs.amount_minor), 0) FROM category_splits cs INNER JOIN financial_events e ON e.id = cs.event_id WHERE e.related_event_id = ?1 AND e.event_kind = 'refund' AND e.is_reversed = 0 AND lower(cs.category) = lower(?2)",
            params![orig_event_id, cat], |r| r.get(0),
        ).map_err(|_| LedgerError::storage("query_prev_cat_refund_failed"))?;
        let cap = checked_sub(orig_cat_amt, prev_refund)?.max(0);
        if amt > cap {
            return Err(LedgerError::RefundLimitExceeded {
                refundable_minor: cap,
            });
        }
        sum = checked_add(sum, amt)?;
        out.push((cat, amt));
    }
    if sum != refund_minor {
        return Err(LedgerError::SplitSumMismatch);
    }
    Ok(out)
}
