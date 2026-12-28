use rusqlite::{params, Transaction, TransactionBehavior};
use uuid::Uuid;

use crate::engine::{build_obligation_views, compute_fifo_allocations};
use crate::error::LedgerError;
use crate::model::{
    CommandResult, CorrectObligationCommand, CreatePersonCommand, EntryDirection,
    OverpaymentChoice, RecordEntryCommand, ReversePaymentCommand, SettlementMode,
    VoidObligationCommand,
};
use crate::money::{checked_sub, normalize_currency, parse_positive_minor, validate_iso_date};

use super::people_queries::{
    ensure_person_exists, load_allocations_for_person, load_obligation_by_id,
    load_obligations_for_person, load_payment_by_id, load_payments_for_person,
};
use super::{
    append_revision, check_idempotency, finish_command, hash_payload, next_sort_order,
    normalize_optional, queue_reminder_refresh, validate_operation_id, LedgerStore,
};

impl LedgerStore {
    pub fn create_person(&mut self, cmd: &CreatePersonCommand) -> Result<CommandResult, LedgerError> {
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

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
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
        append_revision(&tx, &op_id, "person", &id, "create", None, Some(&new_json), cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "create_person", &hash, Some(id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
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

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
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
        let res = finish_command(&tx, &op_id, "record_entry", &hash, created_id, opp_id, allocated, excess, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn correct_obligation(&mut self, cmd: &CorrectObligationCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let new_effective_date = validate_iso_date(&cmd.new_effective_date)?;
        let new_due_date = normalize_due_date(&cmd.new_due_date)?;
        let new_note = normalize_optional(&cmd.new_note, 500)?;
        let hash = hash_payload(
            "correct_obligation",
            &(&cmd.obligation_id, &cmd.new_amount_input, &new_effective_date, &new_due_date, &new_note),
        );

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let ob = load_obligation_by_id(&tx, &cmd.obligation_id)?;
        if ob.is_voided {
            return Err(LedgerError::invalid_state("obligation_voided"));
        }
        let new_amount_minor = parse_positive_minor(&cmd.new_amount_input, &ob.currency)?;
        let allocated = active_allocated_for_obligation(&tx, &ob.id)?;
        if new_amount_minor < allocated {
            return Err(LedgerError::ReallocationRequired { allocated_minor: allocated });
        }

        tx.execute(
            "UPDATE obligations SET amount_minor = ?1, effective_date = ?2, due_date = ?3, note = ?4 WHERE id = ?5",
            params![new_amount_minor, new_effective_date, new_due_date, new_note, ob.id],
        )
        .map_err(|_| LedgerError::storage("update_obligation_failed"))?;

        let prev_json = serde_json::json!({ "amount_minor": ob.amount_minor, "effective_date": ob.effective_date }).to_string();
        let new_json = serde_json::json!({ "amount_minor": new_amount_minor, "effective_date": new_effective_date }).to_string();
        append_revision(&tx, &op_id, "obligation", &ob.id, "correct", Some(&prev_json), Some(&new_json), cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "obligation_corrected", cmd.created_at_epoch_ms)?;

        let res = finish_command(
            &tx,
            &op_id,
            "correct_obligation",
            &hash,
            Some(ob.id),
            None,
            allocated,
            checked_sub(new_amount_minor, allocated)?,
            cmd.created_at_epoch_ms,
        )?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn reverse_payment(&mut self, cmd: &ReversePaymentCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let reason = normalize_optional(&cmd.reason, 300)?;
        let hash = hash_payload("reverse_payment", &(&cmd.payment_id, &reason));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let pay = load_payment_by_id(&tx, &cmd.payment_id)?;
        if pay.is_reversed {
            return Err(LedgerError::invalid_state("payment_already_reversed"));
        }

        tx.execute("UPDATE payments SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE id = ?2", params![op_id, pay.id])
            .map_err(|_| LedgerError::storage("reverse_payment_failed"))?;
        tx.execute("UPDATE allocations SET is_active = 0 WHERE payment_id = ?1", params![pay.id])
            .map_err(|_| LedgerError::storage("deactivate_allocations_failed"))?;
        tx.execute(
            "UPDATE financial_events SET is_reversed = 1, reversed_by_operation_id = ?1 WHERE person_payment_id = ?2 AND is_reversed = 0",
            params![op_id, pay.id],
        )
        .map_err(|_| LedgerError::storage("reverse_linked_event_failed"))?;

        let new_json = serde_json::json!({ "is_reversed": true, "reason": reason }).to_string();
        append_revision(&tx, &op_id, "payment", &pay.id, "reverse", None, Some(&new_json), cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "payment_reversed", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "reverse_payment", &hash, Some(pay.id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn void_obligation(&mut self, cmd: &VoidObligationCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let reason = normalize_optional(&cmd.reason, 300)?;
        let hash = hash_payload("void_obligation", &(&cmd.obligation_id, &reason));

        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let ob = load_obligation_by_id(&tx, &cmd.obligation_id)?;
        if ob.is_voided {
            return Err(LedgerError::invalid_state("obligation_already_voided"));
        }
        let active_allocated = active_allocated_for_obligation(&tx, &ob.id)?;
        if active_allocated > 0 {
            return Err(LedgerError::ReallocationRequired { allocated_minor: active_allocated });
        }

        tx.execute("UPDATE obligations SET is_voided = 1 WHERE id = ?1", params![ob.id])
            .map_err(|_| LedgerError::storage("void_obligation_failed"))?;
        let new_json = serde_json::json!({ "is_voided": true, "reason": reason }).to_string();
        append_revision(&tx, &op_id, "obligation", &ob.id, "void", None, Some(&new_json), cmd.created_at_epoch_ms)?;
        queue_reminder_refresh(&tx, "obligation_voided", cmd.created_at_epoch_ms)?;
        let res = finish_command(&tx, &op_id, "void_obligation", &hash, Some(ob.id), None, 0, 0, cmd.created_at_epoch_ms)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}

pub(crate) fn normalize_due_date(raw: &Option<String>) -> Result<Option<String>, LedgerError> {
    match raw {
        Some(d) if !d.trim().is_empty() => Ok(Some(validate_iso_date(d)?)),
        _ => Ok(None),
    }
}

pub(crate) fn active_allocated_for_obligation(tx: &Transaction<'_>, ob_id: &str) -> Result<i64, LedgerError> {
    tx.query_row(
        "SELECT COALESCE(SUM(a.amount_minor), 0)
         FROM allocations a
         INNER JOIN payments p ON p.id = a.payment_id
         WHERE a.obligation_id = ?1 AND a.is_active = 1 AND p.is_reversed = 0",
        params![ob_id],
        |r| r.get(0),
    )
    .map_err(|_| LedgerError::storage("query_allocations_failed"))
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn apply_person_entry_tx(
    tx: &Transaction<'_>,
    op_id: &str,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    due_date: Option<&str>,
    note: Option<&str>,
    is_opening_balance: bool,
    mode: SettlementMode,
    target_obligation_id: Option<&str>,
    overpayment: OverpaymentChoice,
    ts: i64,
) -> Result<(Option<String>, Option<String>, i64, i64), LedgerError> {
    if mode == SettlementMode::NewObligation {
        let id = insert_obligation(tx, person_id, direction, currency, amount_minor, effective_date, due_date, note, is_opening_balance, ts, op_id)?;
        return Ok((Some(id), None, 0, 0));
    }

    let obligations = load_obligations_for_person(tx, person_id)?;
    let payments = load_payments_for_person(tx, person_id)?;
    let allocations = load_allocations_for_person(tx, person_id)?;
    let views = build_obligation_views(&obligations, &allocations, &payments, effective_date)?;

    let target_id = if mode == SettlementMode::TargetObligation {
        let id = target_obligation_id
            .filter(|s| !s.trim().is_empty())
            .ok_or_else(|| LedgerError::validation("target_obligation_required"))?;
        let found = views.iter().find(|o| o.id == id && !o.is_voided)
            .ok_or_else(|| LedgerError::not_found("target_obligation"))?;
        if found.currency != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        if found.direction != direction.opposite() {
            return Err(LedgerError::validation("target_direction_mismatch"));
        }
        Some(id)
    } else {
        None
    };

    let (lines, allocated, excess) = compute_fifo_allocations(&views, currency, direction, amount_minor, target_id)?;
    if excess > 0 && overpayment == OverpaymentChoice::Reject {
        return Err(LedgerError::OverpaymentRequiresChoice { excess_minor: excess });
    }

    let mut pay_id_out = None;
    if allocated > 0 {
        let pay_id = insert_payment(tx, person_id, direction, currency, allocated, effective_date, note, ts, op_id)?;
        let mut alloc_sum = 0i64;
        for line in &lines {
            let alloc_id = Uuid::new_v4().to_string();
            tx.execute(
                "INSERT INTO allocations (id, payment_id, obligation_id, amount_minor, is_active) VALUES (?1, ?2, ?3, ?4, 1)",
                params![alloc_id, pay_id, line.obligation_id, line.allocated_minor],
            )
            .map_err(|_| LedgerError::storage("insert_allocation_failed"))?;
            alloc_sum = alloc_sum.checked_add(line.allocated_minor).ok_or(LedgerError::AmountOverflow)?;
        }
        if alloc_sum != allocated {
            return Err(LedgerError::invalid_state("allocation_sum_mismatch"));
        }
        pay_id_out = Some(pay_id);
    }

    let opp_id_out = if excess > 0 {
        Some(insert_obligation(tx, person_id, direction, currency, excess, effective_date, due_date, note, false, ts, op_id)?)
    } else {
        None
    };
    Ok((pay_id_out.or_else(|| opp_id_out.clone()), opp_id_out, allocated, excess))
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_obligation(
    tx: &Transaction<'_>,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    due_date: Option<&str>,
    note: Option<&str>,
    is_opening_balance: bool,
    ts: i64,
    op_id: &str,
) -> Result<String, LedgerError> {
    let id = Uuid::new_v4().to_string();
    let sort_order = next_sort_order(tx)?;
    tx.execute(
        "INSERT INTO obligations (id, person_id, direction, currency, amount_minor, effective_date, due_date, note, is_opening_balance, is_voided, created_at_epoch_ms, sort_order)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, 0, ?10, ?11)",
        params![id, person_id, direction.as_str(), currency, amount_minor, effective_date, due_date, note, if is_opening_balance { 1i64 } else { 0i64 }, ts, sort_order],
    )
    .map_err(|_| LedgerError::storage("insert_obligation_failed"))?;
    let json = serde_json::json!({ "id": id, "direction": direction.as_str(), "amount_minor": amount_minor }).to_string();
    append_revision(tx, op_id, "obligation", &id, "create", None, Some(&json), ts)?;
    Ok(id)
}

#[allow(clippy::too_many_arguments)]
pub(crate) fn insert_payment(
    tx: &Transaction<'_>,
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    amount_minor: i64,
    effective_date: &str,
    note: Option<&str>,
    ts: i64,
    op_id: &str,
) -> Result<String, LedgerError> {
    let id = Uuid::new_v4().to_string();
    let sort_order = next_sort_order(tx)?;
    tx.execute(
        "INSERT INTO payments (id, person_id, direction, currency, amount_minor, effective_date, note, is_reversed, reversed_by_operation_id, created_at_epoch_ms, sort_order)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, 0, NULL, ?8, ?9)",
        params![id, person_id, direction.as_str(), currency, amount_minor, effective_date, note, ts, sort_order],
    )
    .map_err(|_| LedgerError::storage("insert_payment_failed"))?;
    let json = serde_json::json!({ "id": id, "direction": direction.as_str(), "amount_minor": amount_minor }).to_string();
    append_revision(tx, op_id, "payment", &id, "create", None, Some(&json), ts)?;
    Ok(id)
}
