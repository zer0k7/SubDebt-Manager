use std::collections::{BTreeMap, HashMap};

use crate::error::LedgerError;
use crate::model::{
    BalanceStatus, CurrencyTotal, EntryDirection, ObligationView, PersonCurrencyBalance,
};
use crate::money::{checked_add, checked_sub, format_minor};

pub use crate::engine_timeline::{
    build_settlement_preview, build_settlement_preview_message, build_timeline,
};

#[derive(Debug, Clone)]
pub struct StoredObligation {
    pub id: String,
    pub person_id: String,
    pub direction: EntryDirection,
    pub currency: String,
    pub amount_minor: i64,
    pub effective_date: String,
    pub due_date: Option<String>,
    pub note: Option<String>,
    pub is_opening_balance: bool,
    pub is_voided: bool,
    pub reminder_mode: String,
    pub reminder_lead_days_csv: String,
    pub imported_closure_minor: i64,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
}

#[derive(Debug, Clone)]
pub struct StoredPayment {
    pub id: String,
    pub person_id: String,
    pub direction: EntryDirection,
    pub currency: String,
    pub amount_minor: i64,
    pub effective_date: String,
    pub note: Option<String>,
    pub is_reversed: bool,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
}

#[derive(Debug, Clone)]
pub struct StoredAllocation {
    pub id: String,
    pub payment_id: String,
    pub obligation_id: String,
    pub amount_minor: i64,
    pub is_active: bool,
}

pub fn obligation_sort_cmp(a: &StoredObligation, b: &StoredObligation) -> std::cmp::Ordering {
    a.effective_date
        .cmp(&b.effective_date)
        .then_with(|| a.created_at_epoch_ms.cmp(&b.created_at_epoch_ms))
        .then_with(|| a.sort_order.cmp(&b.sort_order))
        .then_with(|| a.id.cmp(&b.id))
}

pub fn compute_active_allocated_by_obligation(
    allocations: &[StoredAllocation],
    active_payment_ids: &HashMap<&str, bool>,
    active_obligation_ids: &HashMap<&str, bool>,
) -> Result<HashMap<String, i64>, LedgerError> {
    let mut map: HashMap<String, i64> = HashMap::new();
    for alloc in allocations {
        if !alloc.is_active
            || !active_payment_ids.contains_key(alloc.payment_id.as_str())
            || !active_obligation_ids.contains_key(alloc.obligation_id.as_str())
        {
            continue;
        }
        let current = map.get(&alloc.obligation_id).copied().unwrap_or(0);
        map.insert(
            alloc.obligation_id.clone(),
            checked_add(current, alloc.amount_minor)?,
        );
    }
    Ok(map)
}

pub fn build_obligation_views(
    obligations: &[StoredObligation],
    allocations: &[StoredAllocation],
    payments: &[StoredPayment],
    today_date: &str,
) -> Result<Vec<ObligationView>, LedgerError> {
    let active_payment_ids: HashMap<&str, bool> = payments
        .iter()
        .filter(|p| !p.is_reversed)
        .map(|p| (p.id.as_str(), true))
        .collect();
    let active_obligation_ids: HashMap<&str, bool> = obligations
        .iter()
        .filter(|o| !o.is_voided)
        .map(|o| (o.id.as_str(), true))
        .collect();
    let allocated_map = compute_active_allocated_by_obligation(
        allocations,
        &active_payment_ids,
        &active_obligation_ids,
    )?;

    let mut sorted = obligations.to_vec();
    sorted.sort_by(obligation_sort_cmp);
    sorted
        .into_iter()
        .map(|ob| {
            let allocated = if ob.is_voided {
                0
            } else {
                allocated_map.get(&ob.id).copied().unwrap_or(0)
            };
            let remaining = if ob.is_voided {
                0
            } else {
                checked_sub(
                    checked_sub(ob.amount_minor, allocated)?,
                    ob.imported_closure_minor,
                )?
                .max(0)
            };
            let is_settled = !ob.is_voided && remaining == 0;
            let is_overdue = !ob.is_voided
                && remaining > 0
                && ob
                    .due_date
                    .as_deref()
                    .map(|d| d < today_date)
                    .unwrap_or(false);
            Ok(ObligationView {
                id: ob.id,
                person_id: ob.person_id,
                direction: ob.direction,
                currency: ob.currency,
                principal_minor: ob.amount_minor,
                allocated_minor: allocated,
                remaining_minor: remaining,
                effective_date: ob.effective_date,
                due_date: ob.due_date,
                note: ob.note,
                is_opening_balance: ob.is_opening_balance,
                is_overdue,
                is_settled,
                is_voided: ob.is_voided,
                reminder_mode: ob.reminder_mode,
                reminder_lead_days_csv: ob.reminder_lead_days_csv,
                created_at_epoch_ms: ob.created_at_epoch_ms,
                sort_order: ob.sort_order,
            })
        })
        .collect()
}

pub fn compute_fifo_allocations(
    open_obligations: &[ObligationView],
    currency: &str,
    payment_direction: EntryDirection,
    amount_minor: i64,
    target_obligation_id: Option<&str>,
) -> Result<(Vec<crate::model::AllocationPreviewLine>, i64, i64), LedgerError> {
    if amount_minor <= 0 {
        return Err(LedgerError::invalid_amount("must_be_positive"));
    }
    let opposite = payment_direction.opposite();
    let mut candidates: Vec<&ObligationView> = open_obligations
        .iter()
        .filter(|o| {
            !o.is_voided
                && o.direction == opposite
                && o.currency == currency
                && o.remaining_minor > 0
        })
        .collect();

    if let Some(target_id) = target_obligation_id {
        let target = candidates
            .into_iter()
            .find(|o| o.id == target_id)
            .ok_or_else(|| LedgerError::not_found("target_obligation"))?;
        let allocate = amount_minor.min(target.remaining_minor);
        let line = crate::model::AllocationPreviewLine {
            obligation_id: target.id.clone(),
            obligation_date: target.effective_date.clone(),
            obligation_note: target.note.clone(),
            current_remaining_minor: target.remaining_minor,
            allocated_minor: allocate,
            remaining_after_minor: checked_sub(target.remaining_minor, allocate)?,
        };
        return Ok((vec![line], allocate, checked_sub(amount_minor, allocate)?));
    }

    candidates.sort_by(|a, b| {
        a.effective_date
            .cmp(&b.effective_date)
            .then_with(|| a.created_at_epoch_ms.cmp(&b.created_at_epoch_ms))
            .then_with(|| a.sort_order.cmp(&b.sort_order))
            .then_with(|| a.id.cmp(&b.id))
    });

    let mut left = amount_minor;
    let mut allocated_total = 0i64;
    let mut lines = Vec::new();
    for ob in candidates {
        if left == 0 {
            break;
        }
        let take = left.min(ob.remaining_minor);
        lines.push(crate::model::AllocationPreviewLine {
            obligation_id: ob.id.clone(),
            obligation_date: ob.effective_date.clone(),
            obligation_note: ob.note.clone(),
            current_remaining_minor: ob.remaining_minor,
            allocated_minor: take,
            remaining_after_minor: checked_sub(ob.remaining_minor, take)?,
        });
        allocated_total = checked_add(allocated_total, take)?;
        left = checked_sub(left, take)?;
    }

    Ok((lines, allocated_total, left))
}

pub fn build_person_balances(
    person_id: &str,
    obligation_views: &[ObligationView],
    today_date: &str,
) -> Result<Vec<PersonCurrencyBalance>, LedgerError> {
    let mut grouped: BTreeMap<String, Vec<&ObligationView>> = BTreeMap::new();
    for ob in obligation_views {
        if ob.person_id == person_id && !ob.is_voided {
            grouped.entry(ob.currency.clone()).or_default().push(ob);
        }
    }
    grouped
        .into_iter()
        .map(|(currency, items)| summarize_person_currency(currency, items, today_date))
        .collect()
}

fn summarize_person_currency(
    currency: String,
    items: Vec<&ObligationView>,
    today_date: &str,
) -> Result<PersonCurrencyBalance, LedgerError> {
    let (mut open_rec, mut open_pay, mut rec_cnt, mut pay_cnt) = (0i64, 0i64, 0u32, 0u32);
    let mut next_due: Option<String> = None;
    let mut is_overdue = false;
    for ob in items.into_iter().filter(|o| o.remaining_minor > 0) {
        match ob.direction {
            EntryDirection::Gave => {
                open_rec = checked_add(open_rec, ob.remaining_minor)?;
                rec_cnt += 1;
            }
            EntryDirection::Got => {
                open_pay = checked_add(open_pay, ob.remaining_minor)?;
                pay_cnt += 1;
            }
        }
        if let Some(due) = &ob.due_date {
            if due.as_str() < today_date {
                is_overdue = true;
            }
            if next_due.as_ref().map(|e| due < e).unwrap_or(true) {
                next_due = Some(due.clone());
            }
        }
    }
    let net = checked_sub(open_rec, open_pay)?;
    let (status, status_label) = classify_balance(net, rec_cnt + pay_cnt, &currency);
    Ok(PersonCurrencyBalance {
        currency,
        net_minor: net,
        open_receivable_minor: open_rec,
        open_payable_minor: open_pay,
        open_receivable_count: rec_cnt,
        open_payable_count: pay_cnt,
        status,
        status_label,
        next_due_date: next_due,
        is_overdue,
    })
}

pub fn classify_balance(
    net_minor: i64,
    open_count: u32,
    currency: &str,
) -> (BalanceStatus, String) {
    if net_minor > 0 {
        (
            BalanceStatus::YouWillGet,
            format!("You’ll get {}", format_minor(net_minor, currency)),
        )
    } else if net_minor < 0 {
        (
            BalanceStatus::YouWillPay,
            format!("You’ll pay {}", format_minor(net_minor.abs(), currency)),
        )
    } else if open_count > 0 {
        let word = if open_count == 1 { "entry" } else { "entries" };
        (
            BalanceStatus::BalancedWithOpenEntries,
            format!("Balanced, {} open {}", open_count, word),
        )
    } else {
        (BalanceStatus::Settled, "Settled".to_string())
    }
}

pub fn compute_currency_totals(
    person_ids: &[String],
    obligation_views: &[ObligationView],
    today_date: &str,
) -> Result<Vec<CurrencyTotal>, LedgerError> {
    let mut map: BTreeMap<String, CurrencyTotal> = BTreeMap::new();
    for ob in obligation_views
        .iter()
        .filter(|o| !o.is_voided && o.remaining_minor > 0)
    {
        let e = map
            .entry(ob.currency.clone())
            .or_insert_with(|| empty_total(&ob.currency));
        match ob.direction {
            EntryDirection::Gave => {
                e.gross_to_collect_minor =
                    checked_add(e.gross_to_collect_minor, ob.remaining_minor)?;
                e.open_receivable_count += 1;
            }
            EntryDirection::Got => {
                e.gross_to_pay_minor = checked_add(e.gross_to_pay_minor, ob.remaining_minor)?;
                e.open_payable_count += 1;
            }
        }
    }
    for pid in person_ids {
        for b in build_person_balances(pid, obligation_views, today_date)? {
            let e = map
                .entry(b.currency.clone())
                .or_insert_with(|| empty_total(&b.currency));
            if b.net_minor > 0 {
                e.person_net_to_collect_minor =
                    checked_add(e.person_net_to_collect_minor, b.net_minor)?;
            } else if b.net_minor < 0 {
                e.person_net_to_pay_minor =
                    checked_add(e.person_net_to_pay_minor, b.net_minor.abs())?;
            }
        }
    }
    for e in map.values_mut() {
        e.net_minor = checked_sub(e.gross_to_collect_minor, e.gross_to_pay_minor)?;
    }
    Ok(map.into_values().collect())
}

fn empty_total(currency: &str) -> CurrencyTotal {
    CurrencyTotal {
        currency: currency.to_string(),
        gross_to_collect_minor: 0,
        gross_to_pay_minor: 0,
        person_net_to_collect_minor: 0,
        person_net_to_pay_minor: 0,
        net_minor: 0,
        open_receivable_count: 0,
        open_payable_count: 0,
    }
}
