use rusqlite::{params, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::{
    CommandResult, CorrectObligationCommand, CreatePersonCommand, RecordEntryCommand,
    ReversePaymentCommand, VoidObligationCommand,
};
use crate::money::{checked_sub, normalize_currency, parse_positive_minor, validate_iso_date};

use super::people_queries::{ensure_person_exists, load_obligation_by_id, load_payment_by_id};
pub(crate) use super::people_tx::{
    active_allocated_for_obligation, apply_person_entry_tx, normalize_due_date,
    reverse_linked_obligation_events, sync_linked_obligation_event,
};
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, next_sort_order,
    normalize_optional, queue_reminder_refresh, validate_operation_id, FinishCommandInput,
    LedgerStore, RevisionEntry,
};

impl LedgerStore {
    pub fn create_person(
        &mut self,
        cmd: &CreatePersonCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let display_name = cmd.display_name.trim().to_string();
        if display_name.is_empty() {
            return Err(LedgerError::validation("person_name_required"));
        }
        if display_name.chars().count() > 120 {
            return Err(LedgerError::validation("person_name_too_long"));
        }
        let phone = normalize_optional(&cmd.phone, 40)?;
        let hash = hash_payload("create_person", &(&display_name, &phone));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let id = Uuid::new_v4().to_string();
        let sort_order = next_sort_order(&tx)?;
        tx.execute(
            "INSERT INTO people (id, display_name, phone, created_at_epoch_ms, sort_order)
             VALUES (?1, ?2, ?3, ?4, ?5)",
            params![id, display_name, phone, cmd.created_at_epoch_ms, sort_order],
        )
        .map_err(|_| LedgerError::storage("insert_person_failed"))?;

        let new_json = serde_json::json!({ "id": id, "display_name": display_name }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "person",
                entity_id: &id,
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
                kind: "create_person",
                payload_hash: &hash,
                created_entity_id: Some(id),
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

    pub fn record_entry(&mut self, cmd: &RecordEntryCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let due_date = normalize_due_date(&cmd.due_date)?;
        let note = normalize_optional(&cmd.note, 500)?;
        let hash = hash_payload(
            "record_entry",
            &(
                &cmd.person_id,
                cmd.direction.as_str(),
                &currency,
                amount_minor,
                &effective_date,
                &due_date,
                &note,
                cmd.is_opening_balance,
                format!("{:?}", cmd.settlement_mode),
                &cmd.target_obligation_id,
                format!("{:?}", cmd.overpayment_choice),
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

        ensure_person_exists(&tx, &cmd.person_id)?;
        let (created_id, opp_id, allocated, excess) = apply_person_entry_tx(
            &tx,
            &op_id,
            &cmd.person_id,
            cmd.direction,
            &currency,
            amount_minor,
            &effective_date,
            due_date.as_deref(),
            note.as_deref(),
            cmd.is_opening_balance,
            cmd.settlement_mode,
            cmd.target_obligation_id.as_deref(),
            cmd.overpayment_choice,
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "person_entry", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "record_entry",
                payload_hash: &hash,
                created_entity_id: created_id,
                created_opposite_obligation_id: opp_id,
                allocated_total_minor: allocated,
                excess_minor: excess,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn correct_obligation(
        &mut self,
        cmd: &CorrectObligationCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let new_effective_date = validate_iso_date(&cmd.new_effective_date)?;
        let new_due_date = normalize_due_date(&cmd.new_due_date)?;
        let new_note = normalize_optional(&cmd.new_note, 500)?;
        let hash = hash_payload(
            "correct_obligation",
            &(
                &cmd.obligation_id,
                &cmd.new_amount_input,
                &new_effective_date,
                &new_due_date,
                &new_note,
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

        let ob = load_obligation_by_id(&tx, &cmd.obligation_id)?;
        if ob.is_voided {
            return Err(LedgerError::invalid_state("obligation_voided"));
        }
        let new_amount_minor = parse_positive_minor(&cmd.new_amount_input, &ob.currency)?;
        let allocated = crate::money::checked_add(
            active_allocated_for_obligation(&tx, &ob.id)?,
            ob.imported_closure_minor,
        )?;
        if new_amount_minor < allocated {
            return Err(LedgerError::ReallocationRequired {
                allocated_minor: allocated,
            });
        }

        sync_linked_obligation_event(
            &tx,
            &ob.id,
            ob.direction,
            ob.amount_minor,
            new_amount_minor,
            &new_effective_date,
            new_note.as_deref(),
        )?;

        tx.execute(
            "UPDATE obligations SET amount_minor = ?1, effective_date = ?2, due_date = ?3, note = ?4 WHERE id = ?5",
            params![new_amount_minor, new_effective_date, new_due_date, new_note, ob.id],
        )
        .map_err(|_| LedgerError::storage("update_obligation_failed"))?;

        let prev_json = serde_json::json!({ "amount_minor": ob.amount_minor, "effective_date": ob.effective_date }).to_string();
        let new_json = serde_json::json!({ "amount_minor": new_amount_minor, "effective_date": new_effective_date }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "obligation",
                entity_id: &ob.id,
                action: "correct",
                previous_json: Some(&prev_json),
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        queue_reminder_refresh(&tx, "obligation_corrected", cmd.created_at_epoch_ms)?;

        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "correct_obligation",
                payload_hash: &hash,
                created_entity_id: Some(ob.id),
                created_opposite_obligation_id: None,
                allocated_total_minor: allocated,
                excess_minor: checked_sub(new_amount_minor, allocated)?,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn reverse_payment(
        &mut self,
        cmd: &ReversePaymentCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let reason = normalize_optional(&cmd.reason, 300)?;
        let hash = hash_payload("reverse_payment", &(&cmd.payment_id, &reason));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let pay = load_payment_by_id(&tx, &cmd.payment_id)?;
        if pay.is_reversed {
            return Err(LedgerError::invalid_state("payment_already_reversed"));
        }

        tx.execute(
            "UPDATE payments SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE id = ?2",
            params![op_id, pay.id],
        )
        .map_err(|_| LedgerError::storage("reverse_payment_failed"))?;
        tx.execute(
            "UPDATE allocations SET is_active = 0 WHERE payment_id = ?1",
            params![pay.id],
        )
        .map_err(|_| LedgerError::storage("deactivate_allocations_failed"))?;
        tx.execute(
            "UPDATE financial_events SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE person_payment_id = ?2 AND is_reversed = 0",
            params![op_id, pay.id],
        )
        .map_err(|_| LedgerError::storage("reverse_linked_event_failed"))?;

        let new_json = serde_json::json!({ "is_reversed": true, "reason": reason }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "payment",
                entity_id: &pay.id,
                action: "reverse",
                previous_json: None,
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        queue_reminder_refresh(&tx, "payment_reversed", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "reverse_payment",
                payload_hash: &hash,
                created_entity_id: Some(pay.id),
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

    pub fn void_obligation(
        &mut self,
        cmd: &VoidObligationCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let reason = normalize_optional(&cmd.reason, 300)?;
        let hash = hash_payload("void_obligation", &(&cmd.obligation_id, &reason));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let ob = load_obligation_by_id(&tx, &cmd.obligation_id)?;
        if ob.is_voided {
            return Err(LedgerError::invalid_state("obligation_already_voided"));
        }
        let active_allocated = active_allocated_for_obligation(&tx, &ob.id)?;
        if active_allocated > 0 {
            return Err(LedgerError::ReallocationRequired {
                allocated_minor: active_allocated,
            });
        }

        tx.execute(
            "UPDATE obligations SET is_voided = 1 WHERE id = ?1",
            params![ob.id],
        )
        .map_err(|_| LedgerError::storage("void_obligation_failed"))?;
        reverse_linked_obligation_events(&tx, &ob.id, &op_id)?;
        let new_json = serde_json::json!({ "is_voided": true, "reason": reason }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "obligation",
                entity_id: &ob.id,
                action: "void",
                previous_json: None,
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        queue_reminder_refresh(&tx, "obligation_voided", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "void_obligation",
                payload_hash: &hash,
                created_entity_id: Some(ob.id),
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
