use rusqlite::{params, Connection, OptionalExtension, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{
    normalize_currency, parse_non_negative_minor, parse_positive_minor, validate_iso_date,
};
use crate::money_engine::PostingSpec;
use crate::money_model::{
    AdjustmentDirection, CreateAccountCommand, FinancialEventKind, RecordAdjustmentCommand,
    SetAccountArchivedCommand, UpdateAccountCommand,
};

use super::journal_repo::insert_event_with_postings;
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, next_sort_order,
    normalize_optional, validate_operation_id, FinishCommandInput, LedgerStore, RevisionEntry,
};

pub(crate) struct AccountRow {
    pub id: String,
    pub currency: String,
    pub is_archived: bool,
    pub allow_overdraft: bool,
}

impl LedgerStore {
    pub fn create_account(
        &mut self,
        cmd: &CreateAccountCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let name = cmd.name.trim().to_string();
        if name.is_empty() {
            return Err(LedgerError::validation("account_name_required"));
        }
        if name.chars().count() > 80 {
            return Err(LedgerError::validation("account_name_too_long"));
        }
        let currency = normalize_currency(&cmd.currency)?;
        let opening_minor = parse_non_negative_minor(&cmd.opening_balance_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let masked_id = normalize_optional(&cmd.masked_identifier, 32)?;
        let hash = hash_payload(
            "create_account",
            &(
                &name,
                cmd.account_type.as_str(),
                &currency,
                &masked_id,
                opening_minor,
                &effective_date,
                cmd.allow_overdraft,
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

        let account_id = Uuid::new_v4().to_string();
        let sort_order = next_sort_order(&tx)?;
        tx.execute(
            "INSERT INTO accounts (id, name, account_type, currency, masked_identifier, opening_balance_minor, is_archived, allow_overdraft, created_at_epoch_ms, sort_order)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, 0, ?7, ?8, ?9)",
            params![account_id, name, cmd.account_type.as_str(), currency, masked_id, opening_minor, if cmd.allow_overdraft { 1i64 } else { 0i64 }, cmd.created_at_epoch_ms, sort_order],
        )
        .map_err(|_| LedgerError::storage("insert_account_failed"))?;

        if opening_minor > 0 {
            let neg = opening_minor
                .checked_neg()
                .ok_or(LedgerError::AmountOverflow)?;
            let postings = vec![
                PostingSpec {
                    account_id: Some(account_id.clone()),
                    ledger_bucket: "asset",
                    currency: currency.clone(),
                    delta_minor: opening_minor,
                },
                PostingSpec {
                    account_id: None,
                    ledger_bucket: "opening_equity",
                    currency: currency.clone(),
                    delta_minor: neg,
                },
            ];
            insert_event_with_postings(
                &tx,
                FinancialEventKind::OpeningBalance,
                &currency,
                opening_minor,
                0,
                &effective_date,
                Some("Opening balance"),
                Some("Opening balance"),
                None,
                None,
                None,
                cmd.created_at_epoch_ms,
                &postings,
            )?;
        }

        let new_json = serde_json::json!({ "id": account_id, "name": name, "opening_balance_minor": opening_minor }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "account",
                entity_id: &account_id,
                action: "create",
                previous_json: None,
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "create_account",
                payload_hash: &hash,
                created_entity_id: Some(account_id),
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

    pub fn update_account(
        &mut self,
        cmd: &UpdateAccountCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let new_name = cmd.new_name.trim().to_string();
        if new_name.is_empty() {
            return Err(LedgerError::validation("account_name_required"));
        }
        if new_name.chars().count() > 80 {
            return Err(LedgerError::validation("account_name_too_long"));
        }
        let masked_id = normalize_optional(&cmd.new_masked_identifier, 32)?;
        let hash = hash_payload(
            "update_account",
            &(&cmd.account_id, &new_name, &masked_id, cmd.allow_overdraft),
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
        tx.execute(
            "UPDATE accounts SET name = ?1, masked_identifier = ?2, allow_overdraft = ?3 WHERE id = ?4",
            params![new_name, masked_id, if cmd.allow_overdraft { 1i64 } else { 0i64 }, acc.id],
        )
        .map_err(|_| LedgerError::storage("update_account_failed"))?;
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "account",
                entity_id: &acc.id,
                action: "update",
                previous_json: None,
                new_json: None,
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "update_account",
                payload_hash: &hash,
                created_entity_id: Some(acc.id),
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

    pub fn set_account_archived(
        &mut self,
        cmd: &SetAccountArchivedCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("set_account_archived", &(&cmd.account_id, cmd.is_archived));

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
        tx.execute(
            "UPDATE accounts SET is_archived = ?1 WHERE id = ?2",
            params![if cmd.is_archived { 1i64 } else { 0i64 }, acc.id],
        )
        .map_err(|_| LedgerError::storage("archive_account_failed"))?;
        let action = if cmd.is_archived { "archive" } else { "reopen" };
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "account",
                entity_id: &acc.id,
                action,
                previous_json: None,
                new_json: None,
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "set_account_archived",
                payload_hash: &hash,
                created_entity_id: Some(acc.id),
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

    pub fn record_adjustment(
        &mut self,
        cmd: &RecordAdjustmentCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let dir_str = match cmd.direction {
            AdjustmentDirection::Increase => "increase",
            AdjustmentDirection::Decrease => "decrease",
        };
        let hash = hash_payload(
            "record_adjustment",
            &(
                &cmd.account_id,
                &currency,
                dir_str,
                amount_minor,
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

        let acc = load_account_row(&tx, &cmd.account_id)?;
        if acc.is_archived {
            return Err(LedgerError::AccountArchived);
        }
        if acc.currency != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        let (acc_delta, offset_delta) = match cmd.direction {
            AdjustmentDirection::Increase => (
                amount_minor,
                amount_minor
                    .checked_neg()
                    .ok_or(LedgerError::AmountOverflow)?,
            ),
            AdjustmentDirection::Decrease => {
                ensure_can_debit(&tx, &acc, &currency, amount_minor)?;
                (
                    amount_minor
                        .checked_neg()
                        .ok_or(LedgerError::AmountOverflow)?,
                    amount_minor,
                )
            }
        };
        let postings = vec![
            PostingSpec {
                account_id: Some(acc.id.clone()),
                ledger_bucket: "asset",
                currency: currency.clone(),
                delta_minor: acc_delta,
            },
            PostingSpec {
                account_id: None,
                ledger_bucket: "adjustment",
                currency: currency.clone(),
                delta_minor: offset_delta,
            },
        ];
        let event_id = insert_event_with_postings(
            &tx,
            FinancialEventKind::Adjustment,
            &currency,
            amount_minor,
            0,
            &effective_date,
            Some("Adjustment"),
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
                action: "create_adjustment",
                previous_json: None,
                new_json: None,
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "record_adjustment",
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
}

pub(crate) fn load_account_row(
    conn: &Connection,
    account_id: &str,
) -> Result<AccountRow, LedgerError> {
    conn.query_row(
        "SELECT id, currency, is_archived, allow_overdraft FROM accounts WHERE id = ?1",
        params![account_id],
        |r| {
            Ok(AccountRow {
                id: r.get(0)?,
                currency: r.get(1)?,
                is_archived: r.get::<_, i64>(2)? != 0,
                allow_overdraft: r.get::<_, i64>(3)? != 0,
            })
        },
    )
    .optional()
    .map_err(|_| LedgerError::storage("load_account_failed"))?
    .ok_or_else(|| LedgerError::not_found("account"))
}

pub(crate) fn current_account_balance(
    conn: &Connection,
    account_id: &str,
) -> Result<i64, LedgerError> {
    conn.query_row(
        "SELECT COALESCE(SUM(p.delta_minor), 0) + COALESCE((SELECT amount_minor FROM undated_openings WHERE account_id = ?1),0)
         FROM postings p INNER JOIN financial_events e ON e.id = p.event_id
         WHERE p.account_id = ?1 AND e.is_reversed = 0",
        params![account_id],
        |r| r.get(0),
    )
    .map_err(|_| LedgerError::storage("query_balance_failed"))
}

pub(crate) fn ensure_can_debit(
    conn: &Connection,
    acc: &AccountRow,
    currency: &str,
    debit_minor: i64,
) -> Result<(), LedgerError> {
    if acc.is_archived {
        return Err(LedgerError::AccountArchived);
    }
    if acc.currency != currency {
        return Err(LedgerError::CurrencyMismatch);
    }
    if !acc.allow_overdraft {
        let available = current_account_balance(conn, &acc.id)?;
        if available < debit_minor {
            return Err(LedgerError::InsufficientFunds {
                available_minor: available,
            });
        }
    }
    Ok(())
}
