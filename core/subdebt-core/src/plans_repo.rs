use rusqlite::{params, OptionalExtension, Transaction, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{checked_add, checked_sub, normalize_currency, parse_non_negative_minor, parse_positive_minor, validate_iso_date};
use crate::plans_engine::{format_lead_days_csv, next_due_date, parse_ymd};
use crate::plans_model::{
    CreatePlanCommand, LinkExpenseToOccurrenceCommand, OccurrenceStatus, PlanLifecycleCommand,
    PlanScheduleKind, PlanStatus, RecordPlanPaymentCommand, SkipOccurrenceCommand,
    UnlinkPlanExpenseCommand, UpdatePlanCommand,
};
use crate::store::accounts_repo::load_account_row;
use crate::store::journal_repo::insert_expense_tx;
use crate::store::{
    check_idempotency, finish_command, hash_payload, next_sort_order, normalize_optional,
    normalize_required_label, queue_reminder_refresh, validate_operation_id, LedgerStore,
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
        if cmd.schedule_kind == PlanScheduleKind::CustomDays && cmd.custom_interval_days.unwrap_or(0) == 0 {
            return Err(LedgerError::validation("custom_interval_required"));
        }
        let lead_csv = format_lead_days_csv(&cmd.reminder_lead_days);
        let hash = hash_payload("create_plan", &(&name, cmd.kind.as_str(), cmd.schedule_kind.as_str(), &currency, amount_minor, my_share_minor, &first_due, &cmd.account_id, &category, &lead_csv));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        if let Some(aid) = cmd.account_id.as_deref().filter(|s| !s.trim().is_empty()) {
            let acc = load_account_row(&tx, aid)?;
            if acc.currency != currency { return Err(LedgerError::CurrencyMismatch); }
        }

        let plan_id = Uuid::new_v4().to_string();
        let sort_order = next_sort_order(&tx)?;
        let effective_next_due = if cmd.is_trial { trial_end.clone().unwrap_or_else(|| first_due.clone()) } else { first_due.clone() };
        tx.execute(
            "INSERT INTO plans (id, name, kind, schedule_kind, custom_interval_days, anchor_day, currency, amount_minor, my_share_minor, is_shared, payer_mode, auto_renew_expected, is_trial, trial_end_date, cutoff_local_time, next_due_date, account_id, category, note, status, reminder_mode, reminder_lead_days_csv, created_at_epoch_ms, sort_order)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19, 'active', ?20, ?21, ?22, ?23)",
            params![plan_id, name, cmd.kind.as_str(), cmd.schedule_kind.as_str(), cmd.custom_interval_days.map(|v| v as i64), anchor_day, currency, amount_minor, my_share_minor, if cmd.is_shared { 1i64 } else { 0i64 }, cmd.payer_mode, if cmd.auto_renew_expected { 1i64 } else { 0i64 }, if cmd.is_trial { 1i64 } else { 0i64 }, trial_end, cmd.cutoff_local_time, effective_next_due, cmd.account_id, category, note, cmd.reminder_mode.as_str(), lead_csv, cmd.created_at_epoch_ms, sort_order],
        ).map_err(|_| LedgerError::storage("insert_plan_failed"))?;

        ensure_occurrence(&tx, &plan_id, &effective_next_due, amount_minor, cmd.is_trial, cmd.created_at_epoch_ms)?;
        record_plan_lifecycle(&tx, &plan_id, &op_id, "create", None, cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "plan_created", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "create_plan", &hash, Some(plan_id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn update_plan(&mut self, cmd: &UpdatePlanCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let name = normalize_required_label(&cmd.name, "plan_name_required", 80)?;
        let next_due = validate_iso_date(&cmd.next_due_date)?;
        let category = normalize_required_label(&cmd.category, "category_required", 60)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let lead_csv = format_lead_days_csv(&cmd.reminder_lead_days);
        let hash = hash_payload("update_plan", &(&cmd.plan_id, &name, &cmd.amount_input, &next_due, &category, &lead_csv));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let currency: String = tx.query_row("SELECT currency FROM plans WHERE id = ?1", params![cmd.plan_id], |r| r.get(0))
            .optional().map_err(|_| LedgerError::storage("load_plan_failed"))?.ok_or_else(|| LedgerError::not_found("plan"))?;
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let my_share_minor = match &cmd.my_share_input {
            Some(s) if !s.trim().is_empty() => parse_non_negative_minor(s, &currency)?,
            _ => amount_minor,
        };
        if my_share_minor > amount_minor { return Err(LedgerError::validation("my_share_exceeds_total")); }

        tx.execute(
            "UPDATE plans SET name = ?1, amount_minor = ?2, my_share_minor = ?3, next_due_date = ?4, cutoff_local_time = ?5, account_id = ?6, category = ?7, note = ?8, reminder_mode = ?9, reminder_lead_days_csv = ?10 WHERE id = ?11",
            params![name, amount_minor, my_share_minor, next_due, cmd.cutoff_local_time, cmd.account_id, category, note, cmd.reminder_mode.as_str(), lead_csv, cmd.plan_id],
        ).map_err(|_| LedgerError::storage("update_plan_failed"))?;
        tx.execute(
            "UPDATE plan_occurrences SET due_date = ?1, expected_amount_minor = ?2 WHERE plan_id = ?3 AND status = 'open' AND paid_minor = 0",
            params![next_due, amount_minor, cmd.plan_id],
        ).map_err(|_| LedgerError::storage("update_open_occ_failed"))?;
        record_plan_lifecycle(&tx, &cmd.plan_id, &op_id, "edit", None, cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "plan_updated", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "update_plan", &hash, Some(cmd.plan_id.clone()), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn set_plan_status(&mut self, cmd: &PlanLifecycleCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("set_plan_status", &(&cmd.plan_id, cmd.new_status.as_str(), &cmd.detail));
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let updated = tx.execute("UPDATE plans SET status = ?1 WHERE id = ?2", params![cmd.new_status.as_str(), cmd.plan_id])
            .map_err(|_| LedgerError::storage("update_plan_status_failed"))?;
        if updated == 0 { return Err(LedgerError::not_found("plan")); }
        if cmd.new_status == PlanStatus::Ended || cmd.new_status == PlanStatus::Archived {
            tx.execute("UPDATE plan_occurrences SET status = 'cancelled' WHERE plan_id = ?1 AND status = 'open' AND paid_minor = 0", params![cmd.plan_id])
                .map_err(|_| LedgerError::storage("cancel_open_occ_failed"))?;
        }
        record_plan_lifecycle(&tx, &cmd.plan_id, &op_id, cmd.new_status.as_str(), cmd.detail.as_deref(), cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "plan_status_changed", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "set_plan_status", &hash, Some(cmd.plan_id.clone()), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn skip_plan_occurrence(&mut self, cmd: &SkipOccurrenceCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("skip_plan_occurrence", &cmd.occurrence_id);
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let (plan_id, due_date, paid): (String, String, i64) = tx.query_row("SELECT plan_id, due_date, paid_minor FROM plan_occurrences WHERE id = ?1", params![cmd.occurrence_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?)))
            .optional().map_err(|_| LedgerError::storage("load_occ_failed"))?.ok_or_else(|| LedgerError::not_found("occurrence"))?;
        if paid > 0 { return Err(LedgerError::invalid_state("occurrence_has_payments")); }
        tx.execute("UPDATE plan_occurrences SET status = 'skipped' WHERE id = ?1", params![cmd.occurrence_id]).map_err(|_| LedgerError::storage("skip_occ_failed"))?;
        advance_plan_next_occurrence(&tx, &plan_id, &due_date, cmd.created_at_epoch_ms)?;
        record_plan_lifecycle(&tx, &plan_id, &op_id, "skip_occurrence", Some(&due_date), cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "occurrence_skipped", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "skip_plan_occurrence", &hash, Some(cmd.occurrence_id.clone()), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn record_plan_payment(&mut self, cmd: &RecordPlanPaymentCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let hash = hash_payload("record_plan_payment", &(&cmd.occurrence_id, &cmd.account_id, &cmd.amount_input, &effective_date, &note));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let (plan_id, due_date, expected, paid, status_str, currency, category, name): (String, String, i64, i64, String, String, String, String) = tx.query_row(
            "SELECT o.plan_id, o.due_date, o.expected_amount_minor, o.paid_minor, o.status, p.currency, p.category, p.name FROM plan_occurrences o INNER JOIN plans p ON p.id = o.plan_id WHERE o.id = ?1",
            params![cmd.occurrence_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?, r.get(5)?, r.get(6)?, r.get(7)?)),
        ).optional().map_err(|_| LedgerError::storage("load_occ_plan_failed"))?.ok_or_else(|| LedgerError::not_found("occurrence"))?;
        let status = OccurrenceStatus::from_db(&status_str).unwrap_or(OccurrenceStatus::Open);
        if matches!(status, OccurrenceStatus::Paid | OccurrenceStatus::Cancelled | OccurrenceStatus::Skipped) {
            return Err(LedgerError::invalid_state("occurrence_closed"));
        }
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let rem = checked_sub(expected, paid)?;
        if amount_minor > rem {
            return Err(LedgerError::validation("payment_exceeds_due"));
        }

        let exp_note = note.unwrap_or_else(|| name.clone());
        let event_id = insert_expense_tx(&tx, &op_id, &cmd.account_id, &currency, amount_minor, &effective_date, &category, Some(&exp_note), &[], cmd.created_at_epoch_ms)?;
        tx.execute(
            "INSERT INTO plan_payment_links (id, occurrence_id, event_id, amount_minor, created_via_plan, is_active, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, 1, 1, ?5)",
            params![Uuid::new_v4().to_string(), cmd.occurrence_id, event_id, amount_minor, cmd.created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("insert_plan_pay_link_failed"))?;

        let new_paid = checked_add(paid, amount_minor)?;
        let new_status = if new_paid >= expected { OccurrenceStatus::Paid } else { OccurrenceStatus::Partial };
        tx.execute("UPDATE plan_occurrences SET paid_minor = ?1, status = ?2 WHERE id = ?3", params![new_paid, new_status.as_str(), cmd.occurrence_id])
            .map_err(|_| LedgerError::storage("update_occ_paid_failed"))?;
        if new_status == OccurrenceStatus::Paid {
            advance_plan_next_occurrence(&tx, &plan_id, &due_date, cmd.created_at_epoch_ms)?;
        }
        queue_reminder_refresh(&tx, "plan_payment_recorded", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "record_plan_payment", &hash, Some(event_id), None, amount_minor, checked_sub(expected, new_paid)?, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn link_expense_to_occurrence(&mut self, cmd: &LinkExpenseToOccurrenceCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("link_expense_to_occurrence", &(&cmd.occurrence_id, &cmd.event_id, &cmd.amount_input));
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let (plan_id, due_date, expected, paid, currency): (String, String, i64, i64, String) = tx.query_row(
            "SELECT o.plan_id, o.due_date, o.expected_amount_minor, o.paid_minor, p.currency FROM plan_occurrences o INNER JOIN plans p ON p.id = o.plan_id WHERE o.id = ?1",
            params![cmd.occurrence_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?)),
        ).optional().map_err(|_| LedgerError::storage("load_occ_failed"))?.ok_or_else(|| LedgerError::not_found("occurrence"))?;
        let (ev_cur, ev_rev): (String, i64) = tx.query_row("SELECT currency, is_reversed FROM financial_events WHERE id = ?1", params![cmd.event_id], |r| Ok((r.get(0)?, r.get(1)?)))
            .optional().map_err(|_| LedgerError::storage("load_ev_failed"))?.ok_or_else(|| LedgerError::not_found("financial_event"))?;
        if ev_rev != 0 { return Err(LedgerError::invalid_state("event_reversed")); }
        if ev_cur != currency { return Err(LedgerError::CurrencyMismatch); }
        let already_linked: i64 = tx.query_row("SELECT COUNT(*) FROM plan_payment_links WHERE event_id = ?1 AND is_active = 1", params![cmd.event_id], |r| r.get(0))
            .map_err(|_| LedgerError::storage("check_link_reuse"))?;
        if already_linked > 0 { return Err(LedgerError::invalid_state("event_already_linked")); }
        let amt = parse_positive_minor(&cmd.amount_input, &currency)?;
        let rem = checked_sub(expected, paid)?;
        if amt > rem { return Err(LedgerError::validation("payment_exceeds_due")); }

        tx.execute(
            "INSERT INTO plan_payment_links (id, occurrence_id, event_id, amount_minor, created_via_plan, is_active, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, 0, 1, ?5)",
            params![Uuid::new_v4().to_string(), cmd.occurrence_id, cmd.event_id, amt, cmd.created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("insert_link_failed"))?;
        let new_paid = checked_add(paid, amt)?;
        let new_status = if new_paid >= expected { OccurrenceStatus::Paid } else { OccurrenceStatus::Partial };
        tx.execute("UPDATE plan_occurrences SET paid_minor = ?1, status = ?2 WHERE id = ?3", params![new_paid, new_status.as_str(), cmd.occurrence_id])
            .map_err(|_| LedgerError::storage("update_occ_link_failed"))?;
        if new_status == OccurrenceStatus::Paid {
            advance_plan_next_occurrence(&tx, &plan_id, &due_date, cmd.created_at_epoch_ms)?;
        }
        queue_reminder_refresh(&tx, "plan_expense_linked", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "link_expense_to_occurrence", &hash, Some(cmd.event_id.clone()), None, amt, checked_sub(expected, new_paid)?, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn unlink_plan_expense(&mut self, cmd: &UnlinkPlanExpenseCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("unlink_plan_expense", &(&cmd.occurrence_id, &cmd.event_id));
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate).map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let amt: i64 = tx.query_row(
            "SELECT amount_minor FROM plan_payment_links WHERE occurrence_id = ?1 AND event_id = ?2 AND is_active = 1",
            params![cmd.occurrence_id, cmd.event_id], |r| r.get(0),
        ).optional().map_err(|_| LedgerError::storage("load_link_failed"))?.ok_or_else(|| LedgerError::not_found("plan_link"))?;
        tx.execute("UPDATE plan_payment_links SET is_active = 0 WHERE occurrence_id = ?1 AND event_id = ?2", params![cmd.occurrence_id, cmd.event_id])
            .map_err(|_| LedgerError::storage("deactivate_link_failed"))?;
        let (expected, paid): (i64, i64) = tx.query_row("SELECT expected_amount_minor, paid_minor FROM plan_occurrences WHERE id = ?1", params![cmd.occurrence_id], |r| Ok((r.get(0)?, r.get(1)?)))
            .map_err(|_| LedgerError::storage("load_occ_unlink_failed"))?;
        let new_paid = checked_sub(paid, amt)?.max(0);
        let new_status = if new_paid == 0 { OccurrenceStatus::Open } else if new_paid >= expected { OccurrenceStatus::Paid } else { OccurrenceStatus::Partial };
        tx.execute("UPDATE plan_occurrences SET paid_minor = ?1, status = ?2 WHERE id = ?3", params![new_paid, new_status.as_str(), cmd.occurrence_id])
            .map_err(|_| LedgerError::storage("update_occ_unlink_failed"))?;
        queue_reminder_refresh(&tx, "plan_expense_unlinked", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "unlink_plan_expense", &hash, Some(cmd.occurrence_id.clone()), None, 0, checked_sub(expected, new_paid)?, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}

fn ensure_occurrence(tx: &Transaction<'_>, plan_id: &str, due_date: &str, expected: i64, is_trial: bool, ts: i64) -> Result<(), LedgerError> {
    tx.execute(
        "INSERT OR IGNORE INTO plan_occurrences (id, plan_id, due_date, expected_amount_minor, paid_minor, status, is_trial_event, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, 0, 'open', ?5, ?6)",
        params![Uuid::new_v4().to_string(), plan_id, due_date, expected, if is_trial { 1i64 } else { 0i64 }, ts],
    ).map_err(|_| LedgerError::storage("insert_occ_failed"))?;
    Ok(())
}

fn advance_plan_next_occurrence(tx: &Transaction<'_>, plan_id: &str, current_due: &str, ts: i64) -> Result<(), LedgerError> {
    let (sched_str, custom_days, anchor, amount): (String, Option<i64>, Option<i64>, i64) = tx.query_row(
        "SELECT schedule_kind, custom_interval_days, anchor_day, amount_minor FROM plans WHERE id = ?1",
        params![plan_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?)),
    ).map_err(|_| LedgerError::storage("load_plan_advance_failed"))?;
    let sched = PlanScheduleKind::from_db(&sched_str).unwrap_or(PlanScheduleKind::OneOff);
    let next = next_due_date(current_due, sched, anchor.map(|v| v as u32), custom_days.map(|v| v as u32))?;
    if let Some(next_date) = next {
        tx.execute("UPDATE plans SET next_due_date = ?1, is_trial = 0, trial_end_date = NULL WHERE id = ?2", params![next_date, plan_id])
            .map_err(|_| LedgerError::storage("advance_plan_failed"))?;
        ensure_occurrence(tx, plan_id, &next_date, amount, false, ts)?;
    } else {
        tx.execute("UPDATE plans SET status = 'ended' WHERE id = ?1", params![plan_id])
            .map_err(|_| LedgerError::storage("end_oneoff_plan_failed"))?;
    }
    Ok(())
}

fn record_plan_lifecycle(tx: &Transaction<'_>, plan_id: &str, op_id: &str, action: &str, detail: Option<&str>, ts: i64) -> Result<(), LedgerError> {
    tx.execute(
        "INSERT INTO plan_lifecycle_events (plan_id, operation_id, action, detail, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, ?5)",
        params![plan_id, op_id, action, detail, ts],
    ).map_err(|_| LedgerError::storage("insert_lifecycle_failed"))?;
    Ok(())
}
