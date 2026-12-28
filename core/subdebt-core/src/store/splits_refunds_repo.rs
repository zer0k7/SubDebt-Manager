use rusqlite::{params, OptionalExtension, Transaction, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::{CommandResult, EntryDirection};
use crate::money::{
    checked_add, checked_sub, normalize_currency, parse_non_negative_minor, parse_positive_minor,
    validate_iso_date,
};
use crate::money_engine::PostingSpec;
use crate::money_model::{
    CategorySplitInput, FinancialEventKind, RecordLinkedPersonEntryCommand, RecordRefundCommand,
    RecordSharedBillCommand,
};

use super::accounts_repo::{ensure_can_debit, load_account_row};
use super::journal_repo::{insert_category_split, insert_event_with_postings};
use super::people_queries::ensure_person_exists;
use super::people_repo::{apply_person_entry_tx, insert_obligation, normalize_due_date};
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, normalize_optional,
    normalize_required_label, queue_reminder_refresh, validate_operation_id, LedgerStore,
};

impl LedgerStore {
    pub fn record_shared_bill(&mut self, cmd: &RecordSharedBillCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let total_minor = parse_positive_minor(&cmd.total_amount_input, &currency)?;
        let user_share_minor = parse_non_negative_minor(&cmd.user_share_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        if cmd.participants.is_empty() {
            return Err(LedgerError::validation("participants_required"));
        }

        let mut participants = Vec::with_capacity(cmd.participants.len());
        let mut others_sum = 0i64;
        for part in &cmd.participants {
            let amt = parse_positive_minor(&part.amount_input, &currency)?;
            others_sum = checked_add(others_sum, amt)?;
            participants.push((part.person_id.clone(), amt));
        }
        if checked_add(user_share_minor, others_sum)? != total_minor {
            return Err(LedgerError::SplitSumMismatch);
        }
        let hash = hash_payload(
            "record_shared_bill",
            &(&cmd.payer_account_id, &currency, total_minor, user_share_minor, &effective_date, &category, &note, &participants),
        );

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let acc = load_account_row(&tx, &cmd.payer_account_id)?;
        ensure_can_debit(&tx, &acc, &currency, total_minor)?;
        for (pid, _) in &participants {
            ensure_person_exists(&tx, pid)?;
        }

        let event_id = insert_shared_bill_tx(
            &tx, &op_id, &acc.id, &currency, total_minor, user_share_minor, others_sum,
            &effective_date, &category, note.as_deref(), &participants, cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "shared_bill_recorded", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_shared_bill", &hash, Some(event_id), None, others_sum, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_refund(&mut self, cmd: &RecordRefundCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let hash = hash_payload(
            "record_refund",
            &(&cmd.original_event_id, &cmd.target_account_id, &cmd.amount_input, &effective_date, &note, &cmd.category_allocations),
        );

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let (kind_str, currency, orig_cat, is_rev): (String, String, Option<String>, i64) = tx
            .query_row("SELECT event_kind, currency, category, is_reversed FROM financial_events WHERE id = ?1", params![cmd.original_event_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)))
            .optional().map_err(|_| LedgerError::storage("load_original_event_failed"))?
            .ok_or_else(|| LedgerError::not_found("original_event"))?;
        if is_rev != 0 { return Err(LedgerError::invalid_state("original_event_reversed")); }
        let orig_kind = FinancialEventKind::from_db(&kind_str).ok_or_else(|| LedgerError::invalid_state("invalid_event_kind"))?;
        if orig_kind != FinancialEventKind::Expense && orig_kind != FinancialEventKind::SharedBill {
            return Err(LedgerError::invalid_state("event_not_refundable"));
        }

        let refund_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let target_acc = load_account_row(&tx, &cmd.target_account_id)?;
        if target_acc.is_archived { return Err(LedgerError::AccountArchived); }
        if target_acc.currency != currency { return Err(LedgerError::CurrencyMismatch); }

        let orig_share: i64 = tx.query_row("SELECT COALESCE(SUM(delta_minor), 0) FROM postings WHERE event_id = ?1 AND ledger_bucket = 'expense'", params![cmd.original_event_id], |r| r.get(0))
            .map_err(|_| LedgerError::storage("query_expense_share_failed"))?;
        let already: i64 = tx.query_row("SELECT COALESCE(SUM(gross_amount_minor), 0) FROM financial_events WHERE related_event_id = ?1 AND event_kind = 'refund' AND is_reversed = 0", params![cmd.original_event_id], |r| r.get(0))
            .map_err(|_| LedgerError::storage("query_refunded_total_failed"))?;
        let refundable = checked_sub(orig_share, already)?.max(0);
        if refund_minor > refundable {
            return Err(LedgerError::RefundLimitExceeded { refundable_minor: refundable });
        }

        let resolved = resolve_refund_categories(&tx, &cmd.original_event_id, &currency, refund_minor, orig_cat, &cmd.category_allocations)?;
        let neg = refund_minor.checked_neg().ok_or(LedgerError::AmountOverflow)?;
        let postings = vec![
            PostingSpec { account_id: Some(target_acc.id.clone()), ledger_bucket: "asset", currency: currency.clone(), delta_minor: refund_minor },
            PostingSpec { account_id: None, ledger_bucket: "expense", currency: currency.clone(), delta_minor: neg },
        ];
        let primary_cat = resolved.first().map(|s| s.0.clone());
        let event_id = insert_event_with_postings(&tx, FinancialEventKind::Refund, &currency, refund_minor, 0, &effective_date, primary_cat.as_deref(), note.as_deref(), Some(&cmd.original_event_id), None, None, cmd.created_at_epoch_ms, &postings)?;
        for (cat, amt) in resolved {
            insert_category_split(&tx, &event_id, &cat, amt, true)?;
        }
        append_revision(&tx, &op_id, "financial_event", &event_id, "create_refund", None, None, cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "refund_recorded", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_refund", &hash, Some(event_id), None, refund_minor, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_linked_person_entry(&mut self, cmd: &RecordLinkedPersonEntryCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let due_date = normalize_due_date(&cmd.due_date)?;
        let note = normalize_optional(&cmd.note, 500)?;
        let hash = hash_payload(
            "record_linked_person_entry",
            &(&cmd.person_id, &cmd.account_id, cmd.direction.as_str(), &currency, amount_minor, &effective_date, &due_date, &note, cmd.is_opening_balance, format!("{:?}", cmd.settlement_mode), &cmd.target_obligation_id, format!("{:?}", cmd.overpayment_choice)),
        );

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }
        ensure_person_exists(&tx, &cmd.person_id)?;

        let linked_acc = match &cmd.account_id {
            Some(aid) if !aid.trim().is_empty() => {
                let acc = load_account_row(&tx, aid)?;
                if cmd.direction == EntryDirection::Gave {
                    ensure_can_debit(&tx, &acc, &currency, amount_minor)?;
                } else {
                    if acc.is_archived { return Err(LedgerError::AccountArchived); }
                    if acc.currency != currency { return Err(LedgerError::CurrencyMismatch); }
                }
                Some(acc)
            }
            _ => None,
        };

        let (primary_id, opp_id, allocated, excess) = apply_person_entry_tx(
            &tx, &op_id, &cmd.person_id, cmd.direction, &currency, amount_minor, &effective_date,
            due_date.as_deref(), note.as_deref(), cmd.is_opening_balance, cmd.settlement_mode,
            cmd.target_obligation_id.as_deref(), cmd.overpayment_choice, cmd.created_at_epoch_ms,
        )?;

        if let Some(acc) = linked_acc {
            let is_payment = allocated > 0;
            let pay_ref = if is_payment { primary_id.as_deref() } else { None };
            let ob_ref = if is_payment { opp_id.as_deref() } else { primary_id.as_deref() };
            let (acc_delta, counter_delta) = match cmd.direction {
                EntryDirection::Gave => (amount_minor.checked_neg().ok_or(LedgerError::AmountOverflow)?, amount_minor),
                EntryDirection::Got => (amount_minor, amount_minor.checked_neg().ok_or(LedgerError::AmountOverflow)?),
            };
            let postings = vec![
                PostingSpec { account_id: Some(acc.id.clone()), ledger_bucket: "asset", currency: currency.clone(), delta_minor: acc_delta },
                PostingSpec { account_id: None, ledger_bucket: "receivable", currency: currency.clone(), delta_minor: counter_delta },
            ];
            let label = match cmd.direction { EntryDirection::Gave => "Khata out", EntryDirection::Got => "Khata collection" };
            let event_id = insert_event_with_postings(&tx, FinancialEventKind::PersonLink, &currency, amount_minor, 0, &effective_date, Some(label), note.as_deref(), None, ob_ref, pay_ref, cmd.created_at_epoch_ms, &postings)?;
            let link_id = Uuid::new_v4().to_string();
            tx.execute(
                "INSERT INTO person_ledger_links (id, event_id, account_id, obligation_id, payment_id, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
                params![link_id, event_id, acc.id, ob_ref, pay_ref, cmd.created_at_epoch_ms],
            ).map_err(|_| LedgerError::storage("insert_person_link_failed"))?;
        }

        queue_reminder_refresh(&tx, "linked_person_entry", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_linked_person_entry", &hash, primary_id, opp_id, allocated, excess, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}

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
    let debit_neg = total_minor.checked_neg().ok_or(LedgerError::AmountOverflow)?;
    let mut postings = vec![PostingSpec { account_id: Some(account_id.to_string()), ledger_bucket: "asset", currency: currency.to_string(), delta_minor: debit_neg }];
    if user_share_minor > 0 {
        postings.push(PostingSpec { account_id: None, ledger_bucket: "expense", currency: currency.to_string(), delta_minor: user_share_minor });
    }
    postings.push(PostingSpec { account_id: None, ledger_bucket: "receivable", currency: currency.to_string(), delta_minor: others_sum });

    let event_id = insert_event_with_postings(tx, FinancialEventKind::SharedBill, currency, total_minor, 0, effective_date, Some(category), note, None, None, None, ts, &postings)?;
    if user_share_minor > 0 {
        insert_category_split(tx, &event_id, category, user_share_minor, true)?;
    }
    let ob_note = note.map(|n| format!("Shared bill: {}", n)).unwrap_or_else(|| format!("Shared bill ({})", category));
    for (pid, amt) in participants {
        let ob_id = insert_obligation(tx, pid, EntryDirection::Gave, currency, *amt, effective_date, None, Some(&ob_note), false, ts, op_id)?;
        tx.execute("INSERT INTO shared_bill_participants (id, event_id, person_id, obligation_id, amount_minor) VALUES (?1, ?2, ?3, ?4, ?5)", params![Uuid::new_v4().to_string(), event_id, pid, ob_id, *amt])
            .map_err(|_| LedgerError::storage("insert_shared_participant_failed"))?;
        tx.execute("INSERT INTO person_ledger_links (id, event_id, account_id, obligation_id, payment_id, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, NULL, ?5)", params![Uuid::new_v4().to_string(), event_id, account_id, ob_id, ts])
            .map_err(|_| LedgerError::storage("insert_person_link_failed"))?;
    }
    append_revision(tx, op_id, "financial_event", &event_id, "create_shared_bill", None, None, ts)?;
    Ok(event_id)
}

fn resolve_refund_categories(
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
            return Ok(vec![(orig_cat.unwrap_or_else(|| "General".to_string()), refund_minor)]);
        }
        let mut remaining_to_allocate = refund_minor;
        let mut out = Vec::new();
        for (cat, orig_amt) in splits {
            if remaining_to_allocate <= 0 { break; }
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
            return Err(LedgerError::RefundLimitExceeded { refundable_minor: checked_sub(refund_minor, remaining_to_allocate)? });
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
        if amt > cap { return Err(LedgerError::RefundLimitExceeded { refundable_minor: cap }); }
        sum = checked_add(sum, amt)?;
        out.push((cat, amt));
    }
    if sum != refund_minor { return Err(LedgerError::SplitSumMismatch); }
    Ok(out)
}
