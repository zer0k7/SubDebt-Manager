use rusqlite::{params, OptionalExtension, Transaction, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{checked_add, normalize_currency, parse_non_negative_minor, parse_positive_minor, validate_iso_date};
use crate::money_engine::{validate_balanced_postings, PostingSpec};
use crate::money_model::{
    FinancialEventKind, RecordExpenseCommand, RecordIncomeCommand, RecordTransferCommand,
    ReverseFinancialEventCommand,
};

use super::accounts_repo::{ensure_can_debit, load_account_row};
use super::people_repo::active_allocated_for_obligation;
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, next_sort_order,
    normalize_optional, normalize_required_label, queue_reminder_refresh, validate_operation_id,
    LedgerStore,
};

impl LedgerStore {
    pub fn record_income(&mut self, cmd: &RecordIncomeCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let hash = hash_payload("record_income", &(&cmd.account_id, &currency, amount_minor, &effective_date, &category, &note));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let acc = load_account_row(&tx, &cmd.account_id)?;
        if acc.is_archived { return Err(LedgerError::AccountArchived); }
        if acc.currency != currency { return Err(LedgerError::CurrencyMismatch); }
        let neg = amount_minor.checked_neg().ok_or(LedgerError::AmountOverflow)?;
        let postings = vec![
            PostingSpec { account_id: Some(acc.id.clone()), ledger_bucket: "asset", currency: currency.clone(), delta_minor: amount_minor },
            PostingSpec { account_id: None, ledger_bucket: "income", currency: currency.clone(), delta_minor: neg },
        ];
        let event_id = insert_event_with_postings(&tx, FinancialEventKind::Income, &currency, amount_minor, 0, &effective_date, Some(&category), note.as_deref(), None, None, None, cmd.created_at_epoch_ms, &postings)?;
        append_revision(&tx, &op_id, "financial_event", &event_id, "create_income", None, None, cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_income", &hash, Some(event_id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_expense(&mut self, cmd: &RecordExpenseCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let parsed_splits = parse_and_validate_splits(&cmd.splits, &currency, amount_minor)?;
        let hash = hash_payload("record_expense", &(&cmd.account_id, &currency, amount_minor, &effective_date, &category, &note, &parsed_splits));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let event_id = insert_expense_tx(&tx, &op_id, &cmd.account_id, &currency, amount_minor, &effective_date, &category, note.as_deref(), &parsed_splits, cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "expense_recorded", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_expense", &hash, Some(event_id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_transfer(&mut self, cmd: &RecordTransferCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        if cmd.from_account_id == cmd.to_account_id {
            return Err(LedgerError::SameAccountTransfer);
        }
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let fee_minor = match &cmd.fee_input {
            Some(f) if !f.trim().is_empty() => parse_non_negative_minor(f, &currency)?,
            _ => 0i64,
        };
        let total_debit = checked_add(amount_minor, fee_minor)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let hash = hash_payload("record_transfer", &(&cmd.from_account_id, &cmd.to_account_id, &currency, amount_minor, fee_minor, &effective_date, &note));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let from_acc = load_account_row(&tx, &cmd.from_account_id)?;
        let to_acc = load_account_row(&tx, &cmd.to_account_id)?;
        if to_acc.is_archived { return Err(LedgerError::AccountArchived); }
        if to_acc.currency != currency { return Err(LedgerError::CurrencyMismatch); }
        ensure_can_debit(&tx, &from_acc, &currency, total_debit)?;

        let debit_neg = total_debit.checked_neg().ok_or(LedgerError::AmountOverflow)?;
        let mut postings = vec![
            PostingSpec { account_id: Some(from_acc.id.clone()), ledger_bucket: "asset", currency: currency.clone(), delta_minor: debit_neg },
            PostingSpec { account_id: Some(to_acc.id.clone()), ledger_bucket: "asset", currency: currency.clone(), delta_minor: amount_minor },
        ];
        if fee_minor > 0 {
            postings.push(PostingSpec { account_id: None, ledger_bucket: "fee", currency: currency.clone(), delta_minor: fee_minor });
        }
        let event_id = insert_event_with_postings(&tx, FinancialEventKind::Transfer, &currency, amount_minor, fee_minor, &effective_date, Some("Transfer"), note.as_deref(), None, None, None, cmd.created_at_epoch_ms, &postings)?;
        append_revision(&tx, &op_id, "financial_event", &event_id, "create_transfer", None, None, cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_transfer", &hash, Some(event_id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn reverse_financial_event(&mut self, cmd: &ReverseFinancialEventCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let reason = normalize_optional(&cmd.reason, 300)?;
        let hash = hash_payload("reverse_financial_event", &(&cmd.event_id, &reason));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        reverse_event_tx(&tx, &op_id, &cmd.event_id, reason.as_deref(), cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "event_reversed", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "reverse_financial_event", &hash, Some(cmd.event_id.clone()), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}

pub(crate) fn parse_and_validate_splits(
    splits: &[crate::money_model::CategorySplitInput],
    currency: &str,
    amount_minor: i64,
) -> Result<Vec<(String, i64)>, LedgerError> {
    if splits.is_empty() { return Ok(Vec::new()); }
    let mut out = Vec::with_capacity(splits.len());
    let mut sum = 0i64;
    for sp in splits {
        let cat = normalize_required_label(&sp.category, "split_category_required", 60)?;
        let amt = parse_positive_minor(&sp.amount_input, currency)?;
        sum = checked_add(sum, amt)?;
        out.push((cat, amt));
    }
    if sum != amount_minor { return Err(LedgerError::SplitSumMismatch); }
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
    let acc = load_account_row(tx, account_id)?;
    ensure_can_debit(tx, &acc, currency, amount_minor)?;
    let neg = amount_minor.checked_neg().ok_or(LedgerError::AmountOverflow)?;
    let postings = vec![
        PostingSpec { account_id: Some(acc.id.clone()), ledger_bucket: "asset", currency: currency.to_string(), delta_minor: neg },
        PostingSpec { account_id: None, ledger_bucket: "expense", currency: currency.to_string(), delta_minor: amount_minor },
    ];
    let event_id = insert_event_with_postings(tx, FinancialEventKind::Expense, currency, amount_minor, 0, effective_date, Some(category), note, None, None, None, ts, &postings)?;
    if parsed_splits.is_empty() {
        insert_category_split(tx, &event_id, category, amount_minor, true)?;
    } else {
        for (cat, amt) in parsed_splits {
            insert_category_split(tx, &event_id, cat, *amt, true)?;
        }
    }
    append_revision(tx, op_id, "financial_event", &event_id, "create_expense", None, None, ts)?;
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
    if is_reversed != 0 { return Err(LedgerError::invalid_state("event_already_reversed")); }
    let kind = FinancialEventKind::from_db(&kind_str).ok_or_else(|| LedgerError::invalid_state("invalid_event_kind"))?;

    let active_plan_links: i64 = tx.query_row(
        "SELECT COUNT(*) FROM plan_payment_links WHERE event_id = ?1 AND is_active = 1",
        params![event_id], |r| r.get(0),
    ).map_err(|_| LedgerError::storage("check_plan_links_failed"))?;
    if active_plan_links > 0 { return Err(LedgerError::invalid_state("event_linked_to_plan")); }

    if kind == FinancialEventKind::Expense || kind == FinancialEventKind::SharedBill {
        let active_refunds: i64 = tx.query_row(
            "SELECT COUNT(*) FROM financial_events WHERE related_event_id = ?1 AND event_kind = 'refund' AND is_reversed = 0",
            params![event_id], |r| r.get(0),
        ).map_err(|_| LedgerError::storage("check_refunds_failed"))?;
        if active_refunds > 0 { return Err(LedgerError::invalid_state("has_linked_refunds")); }
    }

    if kind == FinancialEventKind::SharedBill {
        let allocated: i64 = tx.query_row(
            "SELECT COALESCE(SUM(a.amount_minor), 0) FROM shared_bill_participants sbp INNER JOIN allocations a ON a.obligation_id = sbp.obligation_id INNER JOIN payments p ON p.id = a.payment_id WHERE sbp.event_id = ?1 AND a.is_active = 1 AND p.is_reversed = 0",
            params![event_id], |r| r.get(0),
        ).map_err(|_| LedgerError::storage("check_shared_allocations_failed"))?;
        if allocated > 0 { return Err(LedgerError::ReallocationRequired { allocated_minor: allocated }); }
        tx.execute("UPDATE obligations SET is_voided = 1 WHERE id IN (SELECT obligation_id FROM shared_bill_participants WHERE event_id = ?1)", params![event_id])
            .map_err(|_| LedgerError::storage("void_shared_obligations_failed"))?;
    }

    if let Some(ob_id) = person_ob_id {
        let allocated = active_allocated_for_obligation(tx, &ob_id)?;
        if allocated > 0 { return Err(LedgerError::ReallocationRequired { allocated_minor: allocated }); }
        tx.execute("UPDATE obligations SET is_voided = 1 WHERE id = ?1", params![ob_id])
            .map_err(|_| LedgerError::storage("void_linked_ob_failed"))?;
    }

    if let Some(pay_id) = person_pay_id {
        tx.execute("UPDATE payments SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE id = ?2", params![op_id, pay_id])
            .map_err(|_| LedgerError::storage("reverse_linked_pay_failed"))?;
        tx.execute("UPDATE allocations SET is_active = 0 WHERE payment_id = ?1", params![pay_id])
            .map_err(|_| LedgerError::storage("deactivate_linked_allocs_failed"))?;
    }

    tx.execute("UPDATE financial_events SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE id = ?2", params![op_id, event_id])
        .map_err(|_| LedgerError::storage("reverse_event_failed"))?;
    let json = serde_json::json!({ "is_reversed": true, "reason": reason }).to_string();
    append_revision(tx, op_id, "financial_event", event_id, "reverse", None, Some(&json), ts)?;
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

pub(crate) fn insert_category_split(tx: &Transaction<'_>, event_id: &str, category: &str, amount_minor: i64, is_user_share: bool) -> Result<(), LedgerError> {
    let sid = Uuid::new_v4().to_string();
    tx.execute(
        "INSERT INTO category_splits (id, event_id, category, amount_minor, is_user_share) VALUES (?1, ?2, ?3, ?4, ?5)",
        params![sid, event_id, category, amount_minor, if is_user_share { 1i64 } else { 0i64 }],
    ).map_err(|_| LedgerError::storage("insert_category_split_failed"))?;
    Ok(())
}
