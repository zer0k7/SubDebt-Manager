use std::collections::HashMap;

use crate::engine::{compute_fifo_allocations, StoredAllocation, StoredPayment};
use crate::error::LedgerError;
use crate::model::{
    AllocationView, EntryDirection, ObligationView, SettlementPreview, TimelineEntryKind,
    TimelineItem,
};
use crate::money::{checked_add, format_minor};

pub fn build_timeline(
    person_id: &str,
    obligation_views: &[ObligationView],
    payments: &[StoredPayment],
    allocations: &[StoredAllocation],
    today_date: &str,
) -> Result<Vec<TimelineItem>, LedgerError> {
    let ob_by_id: HashMap<&str, &ObligationView> = obligation_views
        .iter()
        .map(|o| (o.id.as_str(), o))
        .collect();
    let (mut allocs_by_payment, mut allocs_by_obligation) =
        group_allocations(allocations, &ob_by_id);

    let mut raw: Vec<TimelineItem> = Vec::new();
    for ob in obligation_views.iter().filter(|o| o.person_id == person_id) {
        let linked = allocs_by_obligation
            .remove(ob.id.as_str())
            .unwrap_or_default();
        raw.push(obligation_to_timeline(ob, linked));
    }
    for pay in payments.iter().filter(|p| p.person_id == person_id) {
        let linked = allocs_by_payment
            .remove(pay.id.as_str())
            .unwrap_or_default();
        raw.push(payment_to_timeline(pay, linked));
    }

    raw.sort_by(|a, b| {
        a.effective_date
            .cmp(&b.effective_date)
            .then_with(|| a.created_at_epoch_ms.cmp(&b.created_at_epoch_ms))
            .then_with(|| a.sort_order.cmp(&b.sort_order))
            .then_with(|| a.id.cmp(&b.id))
    });

    apply_running_balances(&mut raw)?;
    let _ = today_date;
    Ok(raw)
}

fn group_allocations<'a>(
    allocations: &'a [StoredAllocation],
    ob_by_id: &HashMap<&str, &ObligationView>,
) -> (
    HashMap<&'a str, Vec<AllocationView>>,
    HashMap<&'a str, Vec<AllocationView>>,
) {
    let mut by_pay: HashMap<&'a str, Vec<AllocationView>> = HashMap::new();
    let mut by_ob: HashMap<&'a str, Vec<AllocationView>> = HashMap::new();
    for alloc in allocations {
        let Some(ob) = ob_by_id.get(alloc.obligation_id.as_str()) else {
            continue;
        };
        let view = AllocationView {
            id: alloc.id.clone(),
            payment_id: alloc.payment_id.clone(),
            obligation_id: alloc.obligation_id.clone(),
            amount_minor: alloc.amount_minor,
            is_active: alloc.is_active,
            obligation_effective_date: ob.effective_date.clone(),
            obligation_note: ob.note.clone(),
            obligation_principal_minor: ob.principal_minor,
            obligation_lifetime_repaid_minor: ob.allocated_minor,
            obligation_remaining_minor: ob.remaining_minor,
        };
        by_pay
            .entry(alloc.payment_id.as_str())
            .or_default()
            .push(view.clone());
        by_ob
            .entry(alloc.obligation_id.as_str())
            .or_default()
            .push(view);
    }
    (by_pay, by_ob)
}

fn obligation_to_timeline(ob: &ObligationView, allocations: Vec<AllocationView>) -> TimelineItem {
    let kind = match ob.direction {
        EntryDirection::Gave => TimelineEntryKind::ObligationGave,
        EntryDirection::Got => TimelineEntryKind::ObligationGot,
    };
    TimelineItem {
        id: format!("ob:{}", ob.id),
        entity_type: "obligation".to_string(),
        entity_id: ob.id.clone(),
        kind,
        direction: ob.direction,
        currency: ob.currency.clone(),
        amount_minor: ob.principal_minor,
        remaining_minor: Some(ob.remaining_minor),
        lifetime_repaid_minor: Some(ob.allocated_minor),
        running_balance_after_minor: 0,
        effective_date: ob.effective_date.clone(),
        due_date: ob.due_date.clone(),
        note: ob.note.clone(),
        is_opening_balance: ob.is_opening_balance,
        is_reversed: false,
        is_voided: ob.is_voided,
        is_overdue: ob.is_overdue,
        created_at_epoch_ms: ob.created_at_epoch_ms,
        sort_order: ob.sort_order,
        allocations,
    }
}

fn payment_to_timeline(pay: &StoredPayment, allocations: Vec<AllocationView>) -> TimelineItem {
    let kind = if pay.is_reversed {
        TimelineEntryKind::Reversal
    } else {
        match pay.direction {
            EntryDirection::Gave => TimelineEntryKind::PaymentGave,
            EntryDirection::Got => TimelineEntryKind::PaymentGot,
        }
    };
    let lifetime_repaid = allocations
        .iter()
        .filter(|a| a.is_active)
        .map(|a| a.obligation_lifetime_repaid_minor)
        .max();
    TimelineItem {
        id: format!("pay:{}", pay.id),
        entity_type: "payment".to_string(),
        entity_id: pay.id.clone(),
        kind,
        direction: pay.direction,
        currency: pay.currency.clone(),
        amount_minor: pay.amount_minor,
        remaining_minor: None,
        lifetime_repaid_minor: lifetime_repaid,
        running_balance_after_minor: 0,
        effective_date: pay.effective_date.clone(),
        due_date: None,
        note: pay.note.clone(),
        is_opening_balance: false,
        is_reversed: pay.is_reversed,
        is_voided: false,
        is_overdue: false,
        created_at_epoch_ms: pay.created_at_epoch_ms,
        sort_order: pay.sort_order,
        allocations,
    }
}

fn apply_running_balances(items: &mut [TimelineItem]) -> Result<(), LedgerError> {
    let mut running_by_currency: HashMap<String, i64> = HashMap::new();
    for item in items.iter_mut() {
        let current = running_by_currency
            .get(&item.currency)
            .copied()
            .unwrap_or(0);
        let next = if item.is_voided || item.is_reversed {
            current
        } else {
            let delta = match item.direction {
                EntryDirection::Gave => item.amount_minor,
                EntryDirection::Got => item
                    .amount_minor
                    .checked_neg()
                    .ok_or(LedgerError::AmountOverflow)?,
            };
            checked_add(current, delta)?
        };
        running_by_currency.insert(item.currency.clone(), next);
        item.running_balance_after_minor = next;
    }
    Ok(())
}

pub fn build_settlement_preview_message(
    currency: &str,
    direction: EntryDirection,
    allocated_minor: i64,
    excess_minor: i64,
    affected_entries: usize,
    projected_net_minor: i64,
) -> String {
    if allocated_minor == 0 {
        let delta_text = format_minor(excess_minor, currency);
        return match direction {
            EntryDirection::Gave => format!("Records {} as money you gave.", delta_text),
            EntryDirection::Got => format!("Records {} as money you got.", delta_text),
        };
    }
    let target_desc = match affected_entries {
        1 => "one entry".to_string(),
        2 => "two entries".to_string(),
        n => format!("{} entries", n),
    };
    let mut parts = vec![format!(
        "{} goes toward {}.",
        format_minor(allocated_minor, currency),
        target_desc
    )];
    if excess_minor > 0 {
        let action = match direction {
            EntryDirection::Gave => "a new loan you gave",
            EntryDirection::Got => "a new borrowing",
        };
        parts.push(format!(
            "Remaining {} requires confirming {}.",
            format_minor(excess_minor, currency),
            action
        ));
    } else if projected_net_minor > 0 {
        parts.push(format!(
            "You’ll still collect {}.",
            format_minor(projected_net_minor, currency)
        ));
    } else if projected_net_minor < 0 {
        parts.push(format!(
            "You’ll still pay {}.",
            format_minor(projected_net_minor.abs(), currency)
        ));
    } else {
        parts.push("This clears the balance.".to_string());
    }
    parts.join(" ")
}

pub fn build_settlement_preview(
    person_id: &str,
    direction: EntryDirection,
    currency: &str,
    requested_amount_minor: i64,
    current_net_minor: i64,
    open_obligations: &[ObligationView],
    target_obligation_id: Option<&str>,
) -> Result<SettlementPreview, LedgerError> {
    let (lines, allocated_total_minor, excess_minor) = compute_fifo_allocations(
        open_obligations,
        currency,
        direction,
        requested_amount_minor,
        target_obligation_id,
    )?;
    let delta = match direction {
        EntryDirection::Gave => requested_amount_minor,
        EntryDirection::Got => requested_amount_minor
            .checked_neg()
            .ok_or(LedgerError::AmountOverflow)?,
    };
    let projected_net_minor = checked_add(current_net_minor, delta)?;
    let summary_message = build_settlement_preview_message(
        currency,
        direction,
        allocated_total_minor,
        excess_minor,
        lines.len(),
        projected_net_minor,
    );
    Ok(SettlementPreview {
        person_id: person_id.to_string(),
        direction,
        currency: currency.to_string(),
        requested_amount_minor,
        allocated_total_minor,
        excess_minor,
        current_net_minor,
        projected_net_minor,
        affected_entries_count: lines.len() as u32,
        lines,
        summary_message,
    })
}
