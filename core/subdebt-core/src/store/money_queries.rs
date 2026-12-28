use std::collections::{BTreeMap, HashMap};

use rusqlite::{params, Connection};

use crate::engine::{build_obligation_views, compute_currency_totals};
use crate::error::LedgerError;
use crate::money::{checked_add, checked_sub, normalize_currency, validate_iso_date};
use crate::money_engine::validate_month_key;
use crate::money_model::{
    AccountCurrencyTotal, AccountPassbookQuery, AccountPassbookSnapshot, AccountSummary,
    AccountType, AccountsSnapshot, ActivityQuery, ActivitySnapshot, CategorySplitView,
    FinancialEventKind, FinancialEventView, OverviewSnapshot, RefundableCategoryBalance,
    SharedParticipantView,
};

use super::budgets_repo::{compute_budgets_for_month, compute_month_metrics};
use super::people_queries::{load_all_allocations, load_all_obligations, load_all_payments, load_all_people};
use super::{read_revision, LedgerStore};

impl LedgerStore {
    pub fn query_accounts(&self) -> Result<AccountsSnapshot, LedgerError> {
        let revision = read_revision(&self.conn)?;
        let accounts = load_all_account_summaries(&self.conn)?;
        let mut by_cur: BTreeMap<String, AccountCurrencyTotal> = BTreeMap::new();
        for acc in accounts.iter().filter(|a| !a.is_archived) {
            let entry = by_cur.entry(acc.currency.clone()).or_insert(AccountCurrencyTotal {
                currency: acc.currency.clone(),
                total_balance_minor: 0,
                active_accounts_count: 0,
            });
            entry.total_balance_minor = checked_add(entry.total_balance_minor, acc.current_balance_minor)?;
            entry.active_accounts_count += 1;
        }
        Ok(AccountsSnapshot { revision, accounts, totals_by_currency: by_cur.into_values().collect() })
    }

    pub fn query_account_passbook(&self, query: &AccountPassbookQuery) -> Result<AccountPassbookSnapshot, LedgerError> {
        let revision = read_revision(&self.conn)?;
        let all_accounts = load_all_account_summaries(&self.conn)?;
        let account = all_accounts.iter().find(|a| a.id == query.account_id).cloned().ok_or_else(|| LedgerError::not_found("account"))?;
        let acc_names: HashMap<String, String> = all_accounts.iter().map(|a| (a.id.clone(), a.name.clone())).collect();

        let mut events = load_events_internal(&self.conn, None, Some(&query.account_id), &acc_names)?;
        let mut running = 0i64;
        for ev in &mut events {
            if !ev.is_reversed {
                if let Some(delta) = ev.account_delta_minor {
                    running = checked_add(running, delta)?;
                }
            }
            ev.running_balance_after_minor = Some(running);
        }
        events.reverse();

        if let Some(q) = query.search.as_deref().map(|s| s.trim().to_lowercase()).filter(|s| !s.is_empty()) {
            events.retain(|ev| contains_opt(&ev.note, &q) || contains_opt(&ev.category, &q));
        }
        let total = events.len() as u32;
        let (page, has_more) = paginate(events, query.offset, query.limit);
        Ok(AccountPassbookSnapshot { revision, account, events: page, total_events_count: total, has_more })
    }

    pub fn query_activity(&self, query: &ActivityQuery) -> Result<ActivitySnapshot, LedgerError> {
        let currency = normalize_currency(&query.currency)?;
        let month_key = validate_month_key(&query.month_key)?;
        let revision = read_revision(&self.conn)?;
        let acc_names: HashMap<String, String> = load_all_account_summaries(&self.conn)?.into_iter().map(|a| (a.id, a.name)).collect();

        let (net_spent_minor, income_minor, has_spending_history) = compute_month_metrics(&self.conn, &currency, &month_key)?;
        let (monthly_budget, category_budgets) = compute_budgets_for_month(&self.conn, &currency, &month_key, net_spent_minor)?;

        let mut events = load_events_internal(&self.conn, Some(&currency), None, &acc_names)?;
        events.reverse();
        apply_activity_filters(&mut events, query);
        let total = events.len() as u32;
        let (page, has_more) = paginate(events, query.offset, query.limit);
        Ok(ActivitySnapshot { revision, month_key, currency, net_spent_minor, income_minor, has_spending_history, monthly_budget, category_budgets, events: page, total_events_count: total, has_more })
    }

    pub fn query_overview(&self, currency: &str, month_key: &str, today_date: &str) -> Result<OverviewSnapshot, LedgerError> {
        let code = normalize_currency(currency)?;
        let mk = validate_month_key(month_key)?;
        let today = validate_iso_date(today_date)?;
        let revision = read_revision(&self.conn)?;

        let all_accounts = load_all_account_summaries(&self.conn)?;
        let acc_names: HashMap<String, String> = all_accounts.iter().map(|a| (a.id.clone(), a.name.clone())).collect();
        let active: Vec<AccountSummary> = all_accounts.into_iter().filter(|a| !a.is_archived && a.currency == code).collect();
        let mut total_funds_minor = 0i64;
        for a in &active {
            total_funds_minor = checked_add(total_funds_minor, a.current_balance_minor)?;
        }

        let (month_net_spent_minor, month_income_minor, has_spending_history) = compute_month_metrics(&self.conn, &code, &mk)?;
        let (monthly_budget, _) = compute_budgets_for_month(&self.conn, &code, &mk, month_net_spent_minor)?;
        let people = load_all_people(&self.conn)?;
        let views = build_obligation_views(&load_all_obligations(&self.conn)?, &load_all_allocations(&self.conn)?, &load_all_payments(&self.conn)?, &today)?;
        let person_ids: Vec<String> = people.iter().map(|p| p.id.clone()).collect();
        let ledger_totals = compute_currency_totals(&person_ids, &views, &today)?;

        let mut all_events = load_events_internal(&self.conn, Some(&code), None, &acc_names)?;
        all_events.retain(|e| !e.is_reversed && e.kind != FinancialEventKind::OpeningBalance);
        all_events.reverse();
        Ok(OverviewSnapshot {
            revision,
            month_key: mk,
            currency: code,
            total_funds_minor,
            active_accounts_count: active.len() as u32,
            month_net_spent_minor,
            month_income_minor,
            has_spending_history,
            monthly_budget,
            ledger_totals,
            recent_events: all_events.into_iter().take(6).collect(),
            accounts_preview: active.into_iter().take(4).collect(),
        })
    }
}

fn contains_opt(value: &Option<String>, needle: &str) -> bool {
    value.as_deref().map(|v| v.to_lowercase().contains(needle)).unwrap_or(false)
}

fn paginate<T>(items: Vec<T>, offset: u32, limit: u32) -> (Vec<T>, bool) {
    let off = offset as usize;
    let lim = if limit == 0 { items.len() } else { limit as usize };
    let end = off.saturating_add(lim).min(items.len());
    let has_more = end < items.len();
    let page = if off < items.len() { items.into_iter().skip(off).take(end - off).collect() } else { Vec::new() };
    (page, has_more)
}

fn apply_activity_filters(events: &mut Vec<FinancialEventView>, q: &ActivityQuery) {
    if !q.include_reversed { events.retain(|e| !e.is_reversed); }
    if let Some(aid) = q.account_id.as_deref().filter(|s| !s.trim().is_empty()) {
        events.retain(|e| e.primary_account_id.as_deref() == Some(aid) || e.target_account_id.as_deref() == Some(aid));
    }
    if let Some(cat) = q.category.as_deref().map(|s| s.trim().to_lowercase()).filter(|s| !s.is_empty()) {
        events.retain(|e| e.category.as_deref().map(|c| c.to_lowercase() == cat).unwrap_or(false) || e.splits.iter().any(|s| s.category.to_lowercase() == cat));
    }
    if let Some(kind) = q.kind_filter { events.retain(|e| e.kind == kind); }
    if let Some(df) = q.date_from.as_deref().filter(|s| !s.trim().is_empty()) { events.retain(|e| e.effective_date.as_str() >= df); }
    if let Some(dt) = q.date_to.as_deref().filter(|s| !s.trim().is_empty()) { events.retain(|e| e.effective_date.as_str() <= dt); }
    if let Some(needle) = q.search.as_deref().map(|s| s.trim().to_lowercase()).filter(|s| !s.is_empty()) {
        events.retain(|e| contains_opt(&e.note, &needle) || contains_opt(&e.category, &needle) || contains_opt(&e.primary_account_name, &needle));
    }
}

pub(crate) fn load_all_account_summaries(conn: &Connection) -> Result<Vec<AccountSummary>, LedgerError> {
    let mut s = conn.prepare("SELECT id, name, account_type, currency, masked_identifier, opening_balance_minor, is_archived, allow_overdraft, created_at_epoch_ms, sort_order FROM accounts ORDER BY is_archived ASC, sort_order ASC").map_err(|_| LedgerError::storage("prepare_accs_failed"))?;
    let rows = s.query_map([], |r| {
        let t: String = r.get(2)?;
        Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, AccountType::from_db(&t).unwrap_or(AccountType::Bank), r.get::<_, String>(3)?, r.get::<_, Option<String>>(4)?, r.get::<_, i64>(5)?, r.get::<_, i64>(6)? != 0, r.get::<_, i64>(7)? != 0, r.get::<_, i64>(8)?, r.get::<_, i64>(9)?))
    }).map_err(|_| LedgerError::storage("query_accs_failed"))?;
    let mut stats: HashMap<String, (i64, i64, i64)> = HashMap::new();
    let mut ps = conn.prepare("SELECT p.account_id, e.event_kind, p.delta_minor FROM postings p INNER JOIN financial_events e ON e.id = p.event_id WHERE p.account_id IS NOT NULL AND e.is_reversed = 0").map_err(|_| LedgerError::storage("prepare_acc_stats_failed"))?;
    for pr in ps.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?))).map_err(|_| LedgerError::storage("query_acc_stats_failed"))? {
        let (aid, kind, delta) = pr.map_err(|_| LedgerError::storage("row_acc_stats_failed"))?;
        let e = stats.entry(aid).or_insert((0, 0, 0));
        e.0 = checked_add(e.0, delta)?;
        if kind != "opening_balance" {
            if delta > 0 { e.1 = checked_add(e.1, delta)?; } else { e.2 = checked_add(e.2, delta.unsigned_abs() as i64)?; }
        }
    }
    rows.map(|res| {
        let (id, name, account_type, currency, masked_identifier, opening_balance_minor, is_archived, allow_overdraft, created_at_epoch_ms, sort_order) = res.map_err(|_| LedgerError::storage("row_accs_failed"))?;
        let (bal, inflow, outflow) = stats.get(&id).copied().unwrap_or((0, 0, 0));
        Ok(AccountSummary { id, name, account_type, currency, masked_identifier, opening_balance_minor, current_balance_minor: bal, total_inflow_minor: inflow, total_outflow_minor: outflow, is_archived, allow_overdraft, created_at_epoch_ms, sort_order })
    }).collect()
}

pub(crate) fn load_events_internal(conn: &Connection, currency: Option<&str>, account_filter: Option<&str>, acc_names: &HashMap<String, String>) -> Result<Vec<FinancialEventView>, LedgerError> {
    let (refunded_map, refund_by_cat, mut splits_map, mut part_map, acc_postings) = load_event_maps(conn)?;
    let sql = if account_filter.is_some() {
        "SELECT DISTINCT e.id, e.event_kind, e.currency, e.gross_amount_minor, e.fee_minor, e.effective_date, e.category, e.note, e.related_event_id, e.person_obligation_id, e.person_payment_id, e.is_reversed, e.created_at_epoch_ms, e.sort_order FROM financial_events e INNER JOIN postings p ON p.event_id = e.id WHERE p.account_id = ?1 ORDER BY e.effective_date ASC, e.created_at_epoch_ms ASC, e.sort_order ASC, e.id ASC"
    } else {
        "SELECT id, event_kind, currency, gross_amount_minor, fee_minor, effective_date, category, note, related_event_id, person_obligation_id, person_payment_id, is_reversed, created_at_epoch_ms, sort_order FROM financial_events WHERE currency = ?1 ORDER BY effective_date ASC, created_at_epoch_ms ASC, sort_order ASC, id ASC"
    };
    let param_val = account_filter.or(currency).unwrap_or("INR");
    let mut stmt = conn.prepare(sql).map_err(|_| LedgerError::storage("prepare_events_failed"))?;
    let rows = stmt.query_map(params![param_val], |r| {
        let k: String = r.get(1)?;
        Ok((r.get::<_, String>(0)?, FinancialEventKind::from_db(&k).unwrap_or(FinancialEventKind::Expense), r.get::<_, String>(2)?, r.get::<_, i64>(3)?, r.get::<_, i64>(4)?, r.get::<_, String>(5)?, r.get::<_, Option<String>>(6)?, r.get::<_, Option<String>>(7)?, r.get::<_, Option<String>>(8)?, r.get::<_, Option<String>>(9)?, r.get::<_, Option<String>>(10)?, r.get::<_, i64>(11)? != 0, r.get::<_, i64>(12)?, r.get::<_, i64>(13)?))
    }).map_err(|_| LedgerError::storage("query_events_failed"))?;

    let mut out = Vec::new();
    for r in rows {
        let (id, kind, cur, gross, fee, effective_date, category, note, related_event_id, person_obligation_id, person_payment_id, is_reversed, created_at_epoch_ms, sort_order) = r.map_err(|_| LedgerError::storage("row_events_failed"))?;
        let splits = splits_map.remove(&id).unwrap_or_default();
        let participants = part_map.remove(&id).unwrap_or_default();
        let posts = acc_postings.get(&id).cloned().unwrap_or_default();
        let (primary_id, target_id, delta) = if let Some(aid) = account_filter {
            (Some(aid.to_string()), posts.iter().find(|(a, _)| a != aid).map(|(a, _)| a.clone()), posts.iter().find(|(a, _)| a == aid).map(|(_, d)| *d))
        } else if kind == FinancialEventKind::Transfer {
            let from = posts.iter().find(|(_, d)| *d < 0);
            let to = posts.iter().find(|(_, d)| *d > 0);
            (from.map(|(a, _)| a.clone()), to.map(|(a, _)| a.clone()), from.map(|(_, d)| *d))
        } else {
            (posts.first().map(|(a, _)| a.clone()), None, posts.first().map(|(_, d)| *d))
        };
        let user_share = if kind == FinancialEventKind::SharedBill { splits.iter().filter(|s| s.is_user_share).map(|s| s.amount_minor).sum() } else if kind == FinancialEventKind::Expense { gross } else { 0 };
        let refunded = refunded_map.get(&id).copied().unwrap_or(0);
        let refundable = if !is_reversed && (kind == FinancialEventKind::Expense || kind == FinancialEventKind::SharedBill) { (user_share - refunded).max(0) } else { 0 };
        let refundable_categories = if !is_reversed && (kind == FinancialEventKind::Expense || kind == FinancialEventKind::SharedBill) {
            let per_cat = refund_by_cat.get(&id);
            splits.iter().filter(|s| s.is_user_share).map(|s| {
                let used = per_cat.and_then(|m| m.get(&s.category.to_lowercase())).copied().unwrap_or(0);
                let rem = checked_sub(s.amount_minor, used).unwrap_or(0).max(0);
                RefundableCategoryBalance { category: s.category.clone(), original_minor: s.amount_minor, refunded_minor: used, refundable_minor: rem }
            }).collect()
        } else { Vec::new() };
        out.push(FinancialEventView {
            id, kind, currency: cur, gross_amount_minor: gross, fee_minor: fee, user_share_minor: user_share,
            refunded_minor: refunded, refundable_minor: refundable, effective_date, category, note,
            primary_account_id: primary_id.clone(), primary_account_name: primary_id.as_ref().and_then(|a| acc_names.get(a).cloned()),
            target_account_id: target_id.clone(), target_account_name: target_id.as_ref().and_then(|a| acc_names.get(a).cloned()),
            account_delta_minor: delta, running_balance_after_minor: None, related_event_id, person_obligation_id, person_payment_id,
            splits, refundable_categories, participants, is_reversed, created_at_epoch_ms, sort_order,
        });
    }
    Ok(out)
}

#[allow(clippy::type_complexity)]
fn load_event_maps(conn: &Connection) -> Result<(HashMap<String, i64>, HashMap<String, HashMap<String, i64>>, HashMap<String, Vec<CategorySplitView>>, HashMap<String, Vec<SharedParticipantView>>, HashMap<String, Vec<(String, i64)>>), LedgerError> {
    let mut refunded: HashMap<String, i64> = HashMap::new();
    let mut rs = conn.prepare("SELECT related_event_id, COALESCE(SUM(gross_amount_minor), 0) FROM financial_events WHERE related_event_id IS NOT NULL AND event_kind = 'refund' AND is_reversed = 0 GROUP BY related_event_id").map_err(|_| LedgerError::storage("prep_ref_map"))?;
    for r in rs.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?))).map_err(|_| LedgerError::storage("q_ref_map"))? {
        let (e, a) = r.map_err(|_| LedgerError::storage("r_ref_map"))?;
        refunded.insert(e, a);
    }
    let mut refund_by_cat: HashMap<String, HashMap<String, i64>> = HashMap::new();
    let mut rcs = conn.prepare("SELECT e.related_event_id, lower(cs.category), COALESCE(SUM(cs.amount_minor), 0) FROM financial_events e INNER JOIN category_splits cs ON cs.event_id = e.id WHERE e.related_event_id IS NOT NULL AND e.event_kind = 'refund' AND e.is_reversed = 0 GROUP BY e.related_event_id, lower(cs.category)").map_err(|_| LedgerError::storage("prep_ref_cat"))?;
    for r in rcs.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?))).map_err(|_| LedgerError::storage("q_ref_cat"))? {
        let (e, c, a) = r.map_err(|_| LedgerError::storage("r_ref_cat"))?;
        refund_by_cat.entry(e).or_default().insert(c, a);
    }
    let mut splits: HashMap<String, Vec<CategorySplitView>> = HashMap::new();
    let mut ss = conn.prepare("SELECT event_id, category, amount_minor, is_user_share FROM category_splits").map_err(|_| LedgerError::storage("prep_sp_map"))?;
    for r in ss.query_map([], |r| Ok((r.get::<_, String>(0)?, CategorySplitView { category: r.get(1)?, amount_minor: r.get(2)?, is_user_share: r.get::<_, i64>(3)? != 0 }))).map_err(|_| LedgerError::storage("q_sp_map"))? {
        let (e, v) = r.map_err(|_| LedgerError::storage("r_sp_map"))?;
        splits.entry(e).or_default().push(v);
    }
    let mut parts: HashMap<String, Vec<SharedParticipantView>> = HashMap::new();
    let mut ps = conn.prepare("SELECT sbp.event_id, sbp.person_id, p.display_name, sbp.obligation_id, sbp.amount_minor FROM shared_bill_participants sbp INNER JOIN people p ON p.id = sbp.person_id").map_err(|_| LedgerError::storage("prep_pt_map"))?;
    for r in ps.query_map([], |r| Ok((r.get::<_, String>(0)?, SharedParticipantView { person_id: r.get(1)?, person_name: r.get(2)?, obligation_id: r.get(3)?, amount_minor: r.get(4)? }))).map_err(|_| LedgerError::storage("q_pt_map"))? {
        let (e, v) = r.map_err(|_| LedgerError::storage("r_pt_map"))?;
        parts.entry(e).or_default().push(v);
    }
    let mut acc_posts: HashMap<String, Vec<(String, i64)>> = HashMap::new();
    let mut aps = conn.prepare("SELECT event_id, account_id, delta_minor FROM postings WHERE account_id IS NOT NULL").map_err(|_| LedgerError::storage("prep_ap_map"))?;
    for r in aps.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, i64>(2)?))).map_err(|_| LedgerError::storage("q_ap_map"))? {
        let (e, a, d) = r.map_err(|_| LedgerError::storage("r_ap_map"))?;
        acc_posts.entry(e).or_default().push((a, d));
    }
    Ok((refunded, refund_by_cat, splits, parts, acc_posts))
}
