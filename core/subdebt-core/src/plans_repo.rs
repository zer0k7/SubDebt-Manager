use rusqlite::{params, OptionalExtension, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{
    normalize_currency, parse_non_negative_minor, parse_positive_minor, validate_iso_date,
};
use crate::plans_engine::{format_lead_days_csv, parse_ymd};
use crate::plans_model::{
    CreatePlanCommand, PlanLifecycleCommand, PlanScheduleKind, PlanStatus, SkipOccurrenceCommand,
    UpdatePlanCommand,
};
use crate::plans_payments_repo::{
    advance_plan_next_occurrence, ensure_occurrence, record_plan_lifecycle,
};
use crate::store::accounts_repo::load_account_row;
use crate::store::{
    check_idempotency, finish_command, hash_payload, next_sort_order, normalize_optional,
    normalize_required_label, queue_reminder_refresh, validate_operation_id, FinishCommandInput,
    LedgerStore,
};

impl LedgerStore {
    pub fn create_plan(&mut self, cmd: &CreatePlanCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let name = normalize_required_label(&cmd.name, "plan_name_required", 80)?;
        let currency = normalize_currency(&cmd.currency)?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let my_share_minor = if cmd.is_shared {
            match &cmd.my_share_input {
                Some(s) if !s.trim().is_empty() => parse_non_negative_minor(s, &currency)?,
                _ => amount_minor,
            }
        } else {
            amount_minor
        };
        if my_share_minor > amount_minor {
            return Err(LedgerError::validation("my_share_exceeds_total"));
        }
        let first_due = validate_iso_date(&cmd.first_due_date)?;
        let trial_end = match &cmd.trial_end_date {
            Some(d) if !d.trim().is_empty() => Some(validate_iso_date(d)?),
            _ => None,
        };
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let (_, _, day) = parse_ymd(&first_due)?;
        let anchor_day = match cmd.schedule_kind {
            PlanScheduleKind::Monthly | PlanScheduleKind::Yearly => Some(day as i64),
            _ => None,
        };
        if cmd.schedule_kind == PlanScheduleKind::CustomDays
            && cmd.custom_interval_days.unwrap_or(0) == 0
        {
            return Err(LedgerError::validation("custom_interval_required"));
        }
        let lead_csv = format_lead_days_csv(&cmd.reminder_lead_days);
        let hash = hash_payload(
            "create_plan",
            &(
                &name,
                cmd.kind.as_str(),
                cmd.schedule_kind.as_str(),
                &currency,
                amount_minor,
                my_share_minor,
                &first_due,
                &cmd.account_id,
                &category,
                &lead_csv,
            ),
        );

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        if let Some(aid) = cmd.account_id.as_deref().filter(|s| !s.trim().is_empty()) {
            let acc = load_account_row(&tx, aid)?;
            if acc.currency != currency {
                return Err(LedgerError::CurrencyMismatch);
            }
        }

        let plan_id = Uuid::new_v4().to_string();
        let sort_order = next_sort_order(&tx)?;
        let effective_next_due = if cmd.is_trial {
            trial_end.clone().unwrap_or_else(|| first_due.clone())
        } else {
            first_due.clone()
        };
        tx.execute(
            "INSERT INTO plans (id, name, kind, schedule_kind, custom_interval_days, anchor_day, currency, amount_minor, my_share_minor, is_shared, payer_mode, auto_renew_expected, is_trial, trial_end_date, cutoff_local_time, next_due_date, account_id, category, note, status, reminder_mode, reminder_lead_days_csv, created_at_epoch_ms, sort_order)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19, 'active', ?20, ?21, ?22, ?23)",
            params![plan_id, name, cmd.kind.as_str(), cmd.schedule_kind.as_str(), cmd.custom_interval_days.map(|v| v as i64), anchor_day, currency, amount_minor, my_share_minor, if cmd.is_shared { 1i64 } else { 0i64 }, cmd.payer_mode, if cmd.auto_renew_expected { 1i64 } else { 0i64 }, if cmd.is_trial { 1i64 } else { 0i64 }, trial_end, cmd.cutoff_local_time, effective_next_due, cmd.account_id, category, note, cmd.reminder_mode.as_str(), lead_csv, cmd.created_at_epoch_ms, sort_order],
        ).map_err(|_| LedgerError::storage("insert_plan_failed"))?;

        ensure_occurrence(
            &tx,
            &plan_id,
            &effective_next_due,
            amount_minor,
            cmd.is_trial,
            cmd.created_at_epoch_ms,
        )?;
        record_plan_lifecycle(
            &tx,
            &plan_id,
            &op_id,
            "create",
            None,
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "plan_created", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "create_plan",
                payload_hash: &hash,
                created_entity_id: Some(plan_id),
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

    pub fn update_plan(&mut self, cmd: &UpdatePlanCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let name = normalize_required_label(&cmd.name, "plan_name_required", 80)?;
        let next_due = validate_iso_date(&cmd.next_due_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let lead_csv = format_lead_days_csv(&cmd.reminder_lead_days);
        let hash = hash_payload(
            "update_plan",
            &(
                &cmd.plan_id,
                &name,
                &cmd.amount_input,
                &next_due,
                &category,
                &lead_csv,
            ),
        );

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let currency: String = tx
            .query_row(
                "SELECT currency FROM plans WHERE id = ?1",
                params![cmd.plan_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(|_| LedgerError::storage("load_plan_failed"))?
            .ok_or_else(|| LedgerError::not_found("plan"))?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let my_share_minor = match &cmd.my_share_input {
            Some(s) if !s.trim().is_empty() => parse_non_negative_minor(s, &currency)?,
            _ => amount_minor,
        };
        if my_share_minor > amount_minor {
            return Err(LedgerError::validation("my_share_exceeds_total"));
        }

        tx.execute(
            "UPDATE plans SET name = ?1, amount_minor = ?2, my_share_minor = ?3, next_due_date = ?4, cutoff_local_time = ?5, account_id = ?6, category = ?7, note = ?8, reminder_mode = ?9, reminder_lead_days_csv = ?10 WHERE id = ?11",
            params![name, amount_minor, my_share_minor, next_due, cmd.cutoff_local_time, cmd.account_id, category, note, cmd.reminder_mode.as_str(), lead_csv, cmd.plan_id],
        ).map_err(|_| LedgerError::storage("update_plan_failed"))?;
        tx.execute(
            "UPDATE plan_occurrences SET due_date = ?1, expected_amount_minor = ?2 WHERE plan_id = ?3 AND status = 'open' AND paid_minor = 0",
            params![next_due, amount_minor, cmd.plan_id],
        ).map_err(|_| LedgerError::storage("update_open_occ_failed"))?;
        record_plan_lifecycle(
            &tx,
            &cmd.plan_id,
            &op_id,
            "edit",
            None,
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "plan_updated", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "update_plan",
                payload_hash: &hash,
                created_entity_id: Some(cmd.plan_id.clone()),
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

    pub fn set_plan_status(
        &mut self,
        cmd: &PlanLifecycleCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload(
            "set_plan_status",
            &(&cmd.plan_id, cmd.new_status.as_str(), &cmd.detail),
        );
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let updated = tx
            .execute(
                "UPDATE plans SET status = ?1 WHERE id = ?2",
                params![cmd.new_status.as_str(), cmd.plan_id],
            )
            .map_err(|_| LedgerError::storage("update_plan_status_failed"))?;
        if updated == 0 {
            return Err(LedgerError::not_found("plan"));
        }
        if cmd.new_status == PlanStatus::Ended || cmd.new_status == PlanStatus::Archived {
            tx.execute("UPDATE plan_occurrences SET status = 'cancelled' WHERE plan_id = ?1 AND status = 'open' AND paid_minor = 0", params![cmd.plan_id])
                .map_err(|_| LedgerError::storage("cancel_open_occ_failed"))?;
        }
        record_plan_lifecycle(
            &tx,
            &cmd.plan_id,
            &op_id,
            cmd.new_status.as_str(),
            cmd.detail.as_deref(),
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "plan_status_changed", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "set_plan_status",
                payload_hash: &hash,
                created_entity_id: Some(cmd.plan_id.clone()),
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

    pub fn skip_plan_occurrence(
        &mut self,
        cmd: &SkipOccurrenceCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("skip_plan_occurrence", &cmd.occurrence_id);
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let (plan_id, due_date, paid): (String, String, i64) = tx
            .query_row(
                "SELECT plan_id, due_date, paid_minor FROM plan_occurrences WHERE id = ?1",
                params![cmd.occurrence_id],
                |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)),
            )
            .optional()
            .map_err(|_| LedgerError::storage("load_occ_failed"))?
            .ok_or_else(|| LedgerError::not_found("occurrence"))?;
        if paid > 0 {
            return Err(LedgerError::invalid_state("occurrence_has_payments"));
        }
        tx.execute(
            "UPDATE plan_occurrences SET status = 'skipped' WHERE id = ?1",
            params![cmd.occurrence_id],
        )
        .map_err(|_| LedgerError::storage("skip_occ_failed"))?;
        advance_plan_next_occurrence(&tx, &plan_id, &due_date, cmd.created_at_epoch_ms)?;
        record_plan_lifecycle(
            &tx,
            &plan_id,
            &op_id,
            "skip_occurrence",
            Some(&due_date),
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "occurrence_skipped", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "skip_plan_occurrence",
                payload_hash: &hash,
                created_entity_id: Some(cmd.occurrence_id.clone()),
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
