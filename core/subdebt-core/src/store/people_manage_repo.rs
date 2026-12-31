use rusqlite::{params, TransactionBehavior};

use crate::error::LedgerError;
use crate::model::{
    CommandResult, SetObligationReminderCommand, SetPersonArchivedCommand, UpdatePersonCommand,
};
use crate::plans_engine::format_lead_days_csv;

use super::people_queries::{load_obligation_by_id, load_person_by_id};
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, normalize_optional,
    queue_reminder_refresh, validate_operation_id, FinishCommandInput, LedgerStore, RevisionEntry,
};

impl LedgerStore {
    pub fn update_person(
        &mut self,
        cmd: &UpdatePersonCommand,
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
        let hash = hash_payload("update_person", &(&cmd.person_id, &display_name, &phone));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let prev = load_person_by_id(&tx, &cmd.person_id)?;
        tx.execute(
            "UPDATE people SET display_name = ?1, phone = ?2 WHERE id = ?3",
            params![display_name, phone, prev.id],
        )
        .map_err(|_| LedgerError::storage("update_person_failed"))?;

        let prev_json =
            serde_json::json!({ "display_name": prev.display_name, "phone": prev.phone })
                .to_string();
        let new_json =
            serde_json::json!({ "display_name": display_name, "phone": phone }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "person",
                entity_id: &prev.id,
                action: "update",
                previous_json: Some(&prev_json),
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        queue_reminder_refresh(&tx, "person_updated", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "update_person",
                payload_hash: &hash,
                created_entity_id: Some(prev.id),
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

    pub fn set_person_archived(
        &mut self,
        cmd: &SetPersonArchivedCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("set_person_archived", &(&cmd.person_id, cmd.is_archived));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let prev = load_person_by_id(&tx, &cmd.person_id)?;
        tx.execute(
            "UPDATE people SET is_archived = ?1 WHERE id = ?2",
            params![if cmd.is_archived { 1i64 } else { 0i64 }, prev.id],
        )
        .map_err(|_| LedgerError::storage("archive_person_failed"))?;

        let action = if cmd.is_archived {
            "archive"
        } else {
            "unarchive"
        };
        let prev_json = serde_json::json!({ "is_archived": prev.is_archived }).to_string();
        let new_json = serde_json::json!({ "is_archived": cmd.is_archived }).to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "person",
                entity_id: &prev.id,
                action,
                previous_json: Some(&prev_json),
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        queue_reminder_refresh(&tx, "person_archived_changed", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "set_person_archived",
                payload_hash: &hash,
                created_entity_id: Some(prev.id),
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

    pub fn set_obligation_reminder(
        &mut self,
        cmd: &SetObligationReminderCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let mode = cmd.reminder_mode.trim().to_lowercase();
        if !matches!(mode.as_str(), "off" | "default" | "custom") {
            return Err(LedgerError::validation("invalid_reminder_mode"));
        }
        let lead_csv = normalize_obligation_reminder_csv(&mode, &cmd.reminder_lead_days_csv)?;
        let hash = hash_payload(
            "set_obligation_reminder",
            &(&cmd.obligation_id, &mode, &lead_csv),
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
        tx.execute(
            "UPDATE obligations SET reminder_mode = ?1, reminder_lead_days_csv = ?2 WHERE id = ?3",
            params![mode, lead_csv, ob.id],
        )
        .map_err(|_| LedgerError::storage("update_obligation_reminder_failed"))?;

        let prev_json = serde_json::json!({
            "reminder_mode": ob.reminder_mode,
            "reminder_lead_days_csv": ob.reminder_lead_days_csv
        })
        .to_string();
        let new_json = serde_json::json!({
            "reminder_mode": mode,
            "reminder_lead_days_csv": lead_csv
        })
        .to_string();
        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "obligation",
                entity_id: &ob.id,
                action: "set_reminder",
                previous_json: Some(&prev_json),
                new_json: Some(&new_json),
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        queue_reminder_refresh(&tx, "obligation_reminder_updated", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "set_obligation_reminder",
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

fn normalize_obligation_reminder_csv(mode: &str, raw_csv: &str) -> Result<String, LedgerError> {
    if mode != "custom" {
        return Ok(String::new());
    }
    let trimmed = raw_csv.trim();
    if trimmed.is_empty() {
        return Err(LedgerError::validation("reminder_lead_days_required"));
    }
    let mut days = Vec::new();
    for part in trimmed.split(',') {
        let token = part.trim();
        if token.is_empty() {
            return Err(LedgerError::validation("invalid_reminder_lead_day"));
        }
        let day = token
            .parse::<u32>()
            .map_err(|_| LedgerError::validation("invalid_reminder_lead_day"))?;
        if day > 365 {
            return Err(LedgerError::validation("invalid_reminder_lead_day"));
        }
        days.push(day);
    }
    Ok(format_lead_days_csv(&days))
}
