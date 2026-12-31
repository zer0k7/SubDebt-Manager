use rusqlite::{params, OptionalExtension, Transaction, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{checked_add, checked_sub, parse_positive_minor, validate_iso_date};
use crate::plans_engine::next_due_date;
use crate::plans_model::{
    LinkExpenseToOccurrenceCommand, OccurrenceStatus, PlanScheduleKind, RecordPlanPaymentCommand,
    UnlinkPlanExpenseCommand,
};
use crate::store::journal_repo::insert_expense_tx;
use crate::store::{
    check_idempotency, finish_command, hash_payload, normalize_optional, queue_reminder_refresh,
    validate_operation_id, FinishCommandInput, LedgerStore,
};

impl LedgerStore {
    pub fn record_plan_payment(
        &mut self,
        cmd: &RecordPlanPaymentCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let effective_date = validate_iso_date(&cmd.effective_date)?;
        let note = normalize_optional(&cmd.note, 400)?;
        let hash = hash_payload(
            "record_plan_payment",
            &(
                &cmd.occurrence_id,
                &cmd.account_id,
                &cmd.amount_input,
                &effective_date,
                &note,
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
        let (plan_id, due_date, expected, paid, status_str, currency, category, name): (String, String, i64, i64, String, String, String, String) = tx.query_row(
            "SELECT o.plan_id, o.due_date, o.expected_amount_minor, o.paid_minor, o.status, p.currency, p.category, p.name FROM plan_occurrences o INNER JOIN plans p ON p.id = o.plan_id WHERE o.id = ?1",
            params![cmd.occurrence_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?, r.get(5)?, r.get(6)?, r.get(7)?)),
        ).optional().map_err(|_| LedgerError::storage("load_occ_plan_failed"))?.ok_or_else(|| LedgerError::not_found("occurrence"))?;
        let status = OccurrenceStatus::from_db(&status_str).unwrap_or(OccurrenceStatus::Open);
        if matches!(
            status,
            OccurrenceStatus::Paid | OccurrenceStatus::Cancelled | OccurrenceStatus::Skipped
        ) {
            return Err(LedgerError::invalid_state("occurrence_closed"));
        }
        let amount_minor = parse_positive_minor(&cmd.amount_input, &currency)?;
        let rem = checked_sub(expected, paid)?;
        if amount_minor > rem {
            return Err(LedgerError::validation("payment_exceeds_due"));
        }

        let (created_entity_id, lifecycle_action, lifecycle_detail) =
            if cmd.account_id.trim().is_empty() {
                let det = match &note {
                    Some(n) => format!("{} ({})", due_date, n),
                    None => due_date.clone(),
                };
                (cmd.occurrence_id.clone(), "cash_payment", det)
            } else {
                let exp_note = note.unwrap_or_else(|| name.clone());
                let event_id = insert_expense_tx(
                    &tx,
                    &op_id,
                    &cmd.account_id,
                    &currency,
                    amount_minor,
                    &effective_date,
                    &category,
                    Some(&exp_note),
                    &[],
                    cmd.created_at_epoch_ms,
                )?;
                tx.execute(
                    "INSERT INTO plan_payment_links (id, occurrence_id, event_id, amount_minor, created_via_plan, is_active, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, 1, 1, ?5)",
                    params![Uuid::new_v4().to_string(), cmd.occurrence_id, event_id, amount_minor, cmd.created_at_epoch_ms],
                ).map_err(|_| LedgerError::storage("insert_plan_pay_link_failed"))?;
                (event_id, "payment", due_date.clone())
            };

        let new_paid = checked_add(paid, amount_minor)?;
        let new_status = if new_paid >= expected {
            OccurrenceStatus::Paid
        } else {
            OccurrenceStatus::Partial
        };
        tx.execute(
            "UPDATE plan_occurrences SET paid_minor = ?1, status = ?2 WHERE id = ?3",
            params![new_paid, new_status.as_str(), cmd.occurrence_id],
        )
        .map_err(|_| LedgerError::storage("update_occ_paid_failed"))?;
        if new_status == OccurrenceStatus::Paid {
            advance_plan_next_occurrence(&tx, &plan_id, &due_date, true, cmd.created_at_epoch_ms)?;
        }
        record_plan_lifecycle(
            &tx,
            &plan_id,
            &op_id,
            lifecycle_action,
            Some(&lifecycle_detail),
            cmd.created_at_epoch_ms,
        )?;
        queue_reminder_refresh(&tx, "plan_payment_recorded", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "record_plan_payment",
                payload_hash: &hash,
                created_entity_id: Some(created_entity_id),
                created_opposite_obligation_id: None,
                allocated_total_minor: amount_minor,
                excess_minor: checked_sub(expected, new_paid)?,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn link_expense_to_occurrence(
        &mut self,
        cmd: &LinkExpenseToOccurrenceCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload(
            "link_expense_to_occurrence",
            &(&cmd.occurrence_id, &cmd.event_id, &cmd.amount_input),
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
        let (plan_id, due_date, expected, paid, currency): (String, String, i64, i64, String) = tx.query_row(
            "SELECT o.plan_id, o.due_date, o.expected_amount_minor, o.paid_minor, p.currency FROM plan_occurrences o INNER JOIN plans p ON p.id = o.plan_id WHERE o.id = ?1",
            params![cmd.occurrence_id], |r| Ok((r.get(0)?, r.get(1)?, r.get(2)?, r.get(3)?, r.get(4)?)),
        ).optional().map_err(|_| LedgerError::storage("load_occ_failed"))?.ok_or_else(|| LedgerError::not_found("occurrence"))?;
        let (ev_cur, ev_rev): (String, i64) = tx
            .query_row(
                "SELECT currency, is_reversed FROM financial_events WHERE id = ?1",
                params![cmd.event_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()
            .map_err(|_| LedgerError::storage("load_ev_failed"))?
            .ok_or_else(|| LedgerError::not_found("financial_event"))?;
        if ev_rev != 0 {
            return Err(LedgerError::invalid_state("event_reversed"));
        }
        if ev_cur != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        let already_linked: i64 = tx
            .query_row(
                "SELECT COUNT(*) FROM plan_payment_links WHERE event_id = ?1 AND is_active = 1",
                params![cmd.event_id],
                |r| r.get(0),
            )
            .map_err(|_| LedgerError::storage("check_link_reuse"))?;
        if already_linked > 0 {
            return Err(LedgerError::invalid_state("event_already_linked"));
        }
        let amt = parse_positive_minor(&cmd.amount_input, &currency)?;
        let rem = checked_sub(expected, paid)?;
        if amt > rem {
            return Err(LedgerError::validation("payment_exceeds_due"));
        }

        tx.execute(
            "INSERT INTO plan_payment_links (id, occurrence_id, event_id, amount_minor, created_via_plan, is_active, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, 0, 1, ?5)",
            params![Uuid::new_v4().to_string(), cmd.occurrence_id, cmd.event_id, amt, cmd.created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("insert_link_failed"))?;
        let new_paid = checked_add(paid, amt)?;
        let new_status = if new_paid >= expected {
            OccurrenceStatus::Paid
        } else {
            OccurrenceStatus::Partial
        };
        tx.execute(
            "UPDATE plan_occurrences SET paid_minor = ?1, status = ?2 WHERE id = ?3",
            params![new_paid, new_status.as_str(), cmd.occurrence_id],
        )
        .map_err(|_| LedgerError::storage("update_occ_link_failed"))?;
        if new_status == OccurrenceStatus::Paid {
            advance_plan_next_occurrence(&tx, &plan_id, &due_date, true, cmd.created_at_epoch_ms)?;
        }
        queue_reminder_refresh(&tx, "plan_expense_linked", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "link_expense_to_occurrence",
                payload_hash: &hash,
                created_entity_id: Some(cmd.event_id.clone()),
                created_opposite_obligation_id: None,
                allocated_total_minor: amt,
                excess_minor: checked_sub(expected, new_paid)?,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn unlink_plan_expense(
        &mut self,
        cmd: &UnlinkPlanExpenseCommand,
    ) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let hash = hash_payload("unlink_plan_expense", &(&cmd.occurrence_id, &cmd.event_id));
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(ex) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(ex);
        }
        let amt: i64 = tx.query_row(
            "SELECT amount_minor FROM plan_payment_links WHERE occurrence_id = ?1 AND event_id = ?2 AND is_active = 1",
            params![cmd.occurrence_id, cmd.event_id], |r| r.get(0),
        ).optional().map_err(|_| LedgerError::storage("load_link_failed"))?.ok_or_else(|| LedgerError::not_found("plan_link"))?;
        tx.execute("UPDATE plan_payment_links SET is_active = 0 WHERE occurrence_id = ?1 AND event_id = ?2", params![cmd.occurrence_id, cmd.event_id])
            .map_err(|_| LedgerError::storage("deactivate_link_failed"))?;
        let (expected, paid): (i64, i64) = tx
            .query_row(
                "SELECT expected_amount_minor, paid_minor FROM plan_occurrences WHERE id = ?1",
                params![cmd.occurrence_id],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .map_err(|_| LedgerError::storage("load_occ_unlink_failed"))?;
        let new_paid = checked_sub(paid, amt)?.max(0);
        let new_status = if new_paid == 0 {
            OccurrenceStatus::Open
        } else if new_paid >= expected {
            OccurrenceStatus::Paid
        } else {
            OccurrenceStatus::Partial
        };
        tx.execute(
            "UPDATE plan_occurrences SET paid_minor = ?1, status = ?2 WHERE id = ?3",
            params![new_paid, new_status.as_str(), cmd.occurrence_id],
        )
        .map_err(|_| LedgerError::storage("update_occ_unlink_failed"))?;
        queue_reminder_refresh(&tx, "plan_expense_unlinked", cmd.created_at_epoch_ms)?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "unlink_plan_expense",
                payload_hash: &hash,
                created_entity_id: Some(cmd.occurrence_id.clone()),
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: checked_sub(expected, new_paid)?,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}

pub(crate) fn billed_amount_minor(
    is_shared: bool,
    payer_mode: &str,
    amount_minor: i64,
    my_share_minor: i64,
) -> i64 {
    if is_shared && payer_mode == "other" && my_share_minor > 0 {
        my_share_minor
    } else {
        amount_minor
    }
}

pub(crate) fn ensure_occurrence(
    tx: &Transaction<'_>,
    plan_id: &str,
    due_date: &str,
    expected: i64,
    is_trial: bool,
    ts: i64,
) -> Result<(), LedgerError> {
    tx.execute(
        "INSERT OR IGNORE INTO plan_occurrences (id, plan_id, due_date, expected_amount_minor, paid_minor, status, is_trial_event, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, 0, 'open', ?5, ?6)",
        params![Uuid::new_v4().to_string(), plan_id, due_date, expected, if is_trial { 1i64 } else { 0i64 }, ts],
    ).map_err(|_| LedgerError::storage("insert_occ_failed"))?;
    Ok(())
}

pub(crate) fn advance_plan_next_occurrence(
    tx: &Transaction<'_>,
    plan_id: &str,
    current_due: &str,
    clear_trial: bool,
    ts: i64,
) -> Result<(), LedgerError> {
    let (sched_str, custom_days, anchor, amount, my_share, is_shared, payer_mode, is_trial): (
        String,
        Option<i64>,
        Option<i64>,
        i64,
        i64,
        i64,
        String,
        i64,
    ) = tx
        .query_row(
            "SELECT schedule_kind, custom_interval_days, anchor_day, amount_minor, my_share_minor, is_shared, payer_mode, is_trial FROM plans WHERE id = ?1",
            params![plan_id],
            |r| {
                Ok((
                    r.get(0)?,
                    r.get(1)?,
                    r.get(2)?,
                    r.get(3)?,
                    r.get(4)?,
                    r.get(5)?,
                    r.get(6)?,
                    r.get(7)?,
                ))
            },
        )
        .map_err(|_| LedgerError::storage("load_plan_advance_failed"))?;
    let sched = PlanScheduleKind::from_db(&sched_str).unwrap_or(PlanScheduleKind::OneOff);
    let next = next_due_date(
        current_due,
        sched,
        anchor.map(|v| v as u32),
        custom_days.map(|v| v as u32),
    )?;
    if let Some(next_date) = next {
        let billed = billed_amount_minor(is_shared != 0, &payer_mode, amount, my_share);
        let next_is_trial = if clear_trial {
            tx.execute(
                "UPDATE plans SET next_due_date = ?1, is_trial = 0, trial_end_date = NULL WHERE id = ?2",
                params![next_date, plan_id],
            )
            .map_err(|_| LedgerError::storage("advance_plan_failed"))?;
            false
        } else {
            tx.execute(
                "UPDATE plans SET next_due_date = ?1 WHERE id = ?2",
                params![next_date, plan_id],
            )
            .map_err(|_| LedgerError::storage("advance_plan_failed"))?;
            is_trial != 0
        };
        ensure_occurrence(tx, plan_id, &next_date, billed, next_is_trial, ts)?;
    } else {
        tx.execute(
            "UPDATE plans SET status = 'ended' WHERE id = ?1",
            params![plan_id],
        )
        .map_err(|_| LedgerError::storage("end_oneoff_plan_failed"))?;
    }
    Ok(())
}

pub(crate) fn record_plan_lifecycle(
    tx: &Transaction<'_>,
    plan_id: &str,
    op_id: &str,
    action: &str,
    detail: Option<&str>,
    ts: i64,
) -> Result<(), LedgerError> {
    tx.execute(
        "INSERT INTO plan_lifecycle_events (plan_id, operation_id, action, detail, created_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, ?5)",
        params![plan_id, op_id, action, detail, ts],
    ).map_err(|_| LedgerError::storage("insert_lifecycle_failed"))?;
    Ok(())
}
