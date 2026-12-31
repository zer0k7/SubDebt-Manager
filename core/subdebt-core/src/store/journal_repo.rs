use rusqlite::TransactionBehavior;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{
    checked_add, normalize_currency, parse_non_negative_minor, parse_positive_minor,
    validate_iso_date,
};
use crate::money_engine::PostingSpec;
use crate::money_model::{
    ExpenseDetails, FinancialEventKind, RecordExpenseCommand, RecordIncomeCommand,
    RecordTransferCommand, ReverseFinancialEventCommand,
};

use super::accounts_repo::{ensure_can_debit, load_account_row};
pub(crate) use super::journal_helpers::{
    insert_category_split, insert_event_with_postings, insert_expense_tx,
    parse_and_validate_splits, reverse_event_tx,
};
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, normalize_optional,
    normalize_required_label, queue_reminder_refresh, validate_operation_id, FinishCommandInput,
    LedgerStore, RevisionEntry,
};

impl LedgerStore {
    pub fn record_income(
        &mut self,
        cmd: &RecordIncomeCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let hash = hash_payload(
            "record_income",
            &(
                &cmd.account_id,
                &currency,
                amount_minor,
                &effective_date,
                &category,
                &note,
            ),
        );

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let acc = load_account_row(&tx, &cmd.account_id)?;
        if acc.is_archived {
            return Err(LedgerError::AccountArchived);
        }
        if acc.currency != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        let neg = amount_minor
            .checked_neg()
            .ok_or(LedgerError::AmountOverflow)?;
        let postings = vec![
            PostingSpec {
                account_id: Some(acc.id.clone()),
                ledger_bucket: "asset",
                currency: currency.clone(),
                delta_minor: amount_minor,
            },
            PostingSpec {
                account_id: None,
                ledger_bucket: "income",
                currency: currency.clone(),
                delta_minor: neg,
            },
        ];
        let event_id = insert_event_with_postings(
            &tx,
            FinancialEventKind::Income,
            &currency,
            amount_minor,
            0,
            &effective_date,
            Some(&category),
            note.as_deref(),
            None,
            None,
            None,
            cmd.created_at_epoch_ms,
            &postings,
        )?;
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "financial_event",
                entity_id: &event_id,
                action: "create_income",
                previous_json: None,
                new_json: None,
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "record_income",
                payload_hash: &hash,
                created_entity_id: Some(event_id),
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: 0,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_expense(
        &mut self,
        cmd: &RecordExpenseCommand,
    ) -> Result<CommandResult, LedgerError> {
        self.save_expense(cmd, &ExpenseDetails::default())
    }
    pub fn save_expense(
        &mut self,
        cmd: &RecordExpenseCommand,
        details: &ExpenseDetails,
    ) -> Result<CommandResult, LedgerError> {
        if cmd.account_id.is_empty() != details.unlinked {
            return Err(LedgerError::validation("choose_payment_source"));
        }
        if let Some(time) = &details.local_time {
            chrono::NaiveTime::parse_from_str(time, "%H:%M")
                .map_err(|_| LedgerError::validation("invalid_time"))?;
        }
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let parsed_splits = parse_and_validate_splits(&cmd.splits, &currency, amount_minor)?;
        let hash = hash_payload(
            "record_expense",
            &(
                &cmd.account_id,
                &currency,
                amount_minor,
                &effective_date,
                &category,
                &note,
                &parsed_splits,
            ),
        );

        let hash = if details == &ExpenseDetails::default() {
            hash
        } else {
            hash_payload("expense_details", &(hash, details))
        };
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        if let Some(old) = details.editing_id.as_deref() {
            let editable:bool=tx.query_row("SELECT EXISTS(SELECT 1 FROM financial_events WHERE id=?1 AND event_kind='expense' AND is_reversed=0)",[old],|r|r.get(0)).map_err(|_|LedgerError::storage("edit_lookup"))?;
            if !editable {
                return Err(LedgerError::validation("not_editable_expense"));
            }
            reverse_event_tx(
                &tx,
                &op_id,
                old,
                Some("Expense correction"),
                cmd.created_at_epoch_ms,
            )?;
        }
        let event_id = insert_expense_tx(
            &tx,
            &op_id,
            &cmd.account_id,
            &currency,
            amount_minor,
            &effective_date,
            &category,
            note.as_deref(),
            &parsed_splits,
            cmd.created_at_epoch_ms,
        )?;
        super::expense_details::attach(&tx, &event_id, details, cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "expense_recorded", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "record_expense",
                payload_hash: &hash,
                created_entity_id: Some(event_id),
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: 0,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_transfer(
        &mut self,
        cmd: &RecordTransferCommand,
    ) -> Result<CommandResult, LedgerError> {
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
        let hash = hash_payload(
            "record_transfer",
            &(
                &cmd.from_account_id,
                &cmd.to_account_id,
                &currency,
                amount_minor,
                fee_minor,
                &effective_date,
                &note,
            ),
        );

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let from_acc = load_account_row(&tx, &cmd.from_account_id)?;
        let to_acc = load_account_row(&tx, &cmd.to_account_id)?;
        if to_acc.is_archived {
            return Err(LedgerError::AccountArchived);
        }
        if to_acc.currency != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        ensure_can_debit(&tx, &from_acc, &currency, total_debit)?;

        let debit_neg = total_debit
            .checked_neg()
            .ok_or(LedgerError::AmountOverflow)?;
        let mut postings = vec![
            PostingSpec {
                account_id: Some(from_acc.id.clone()),
                ledger_bucket: "asset",
                currency: currency.clone(),
                delta_minor: debit_neg,
            },
            PostingSpec {
                account_id: Some(to_acc.id.clone()),
                ledger_bucket: "asset",
                currency: currency.clone(),
                delta_minor: amount_minor,
            },
        ];
        if fee_minor > 0 {
            postings.push(PostingSpec {
                account_id: None,
                ledger_bucket: "fee",
                currency: currency.clone(),
                delta_minor: fee_minor,
            });
        }
        let event_id = insert_event_with_postings(
            &tx,
            FinancialEventKind::Transfer,
            &currency,
            amount_minor,
            fee_minor,
            &effective_date,
            Some("Transfer"),
            note.as_deref(),
            None,
            None,
            None,
            cmd.created_at_epoch_ms,
            &postings,
        )?;
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "financial_event",
                entity_id: &event_id,
                action: "create_transfer",
                previous_json: None,
                new_json: None,
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "record_transfer",
                payload_hash: &hash,
                created_entity_id: Some(event_id),
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: 0,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn reverse_financial_event(
        &mut self,
        cmd: &ReverseFinancialEventCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let reason = normalize_optional(&cmd.reason, 300)?;
        let hash = hash_payload("reverse_financial_event", &(&cmd.event_id, &reason));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        reverse_event_tx(
            &tx,
            &op_id,
            &cmd.event_id,
            reason.as_deref(),
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "event_reversed", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "reverse_financial_event",
                payload_hash: &hash,
                created_entity_id: Some(cmd.event_id.clone()),
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: 0,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}
