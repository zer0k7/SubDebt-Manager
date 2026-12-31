use std::collections::{BTreeMap, HashMap};

use crate::engine::{build_obligation_views, compute_currency_totals};
use crate::error::LedgerError;
use crate::money::{checked_add, normalize_currency, validate_iso_date};
use crate::money_engine::validate_month_key;
use crate::money_model::{
    AccountCurrencyTotal, AccountPassbookQuery, AccountPassbookSnapshot, AccountSummary,
    AccountsSnapshot, ActivityQuery, ActivitySnapshot, FinancialEventKind, FinancialEventView,
    OverviewSnapshot,
};

use super::budgets_repo::{compute_budgets_for_month, compute_month_metrics};
use super::money_query_loaders::{load_all_account_summaries, load_events_internal};
use super::people_queries::{
    load_all_allocations, load_all_obligations, load_all_payments, load_all_people,
};
use super::{read_revision, LedgerStore};

impl LedgerStore {
    pub fn query_accounts(&self) -> Result<AccountsSnapshot, LedgerError> {
        let revision = read_revision(&self.conn)?;
        let accounts = load_all_account_summaries(&self.conn)?;
        let mut by_cur: BTreeMap<String, AccountCurrencyTotal> = BTreeMap::new();
        for acc in accounts.iter().filter(|a| !a.is_archived) {
            let entry = by_cur
                .entry(acc.currency.clone())
                .or_insert(AccountCurrencyTotal {
                    currency: acc.currency.clone(),
                    total_balance_minor: 0,
                    active_accounts_count: 0,
                });
            entry.total_balance_minor =
                checked_add(entry.total_balance_minor, acc.current_balance_minor)?;
            entry.active_accounts_count += 1;
        }
        let mut statement=self.conn.prepare("SELECT DISTINCT COALESCE(json_extract(attributes_json,'$.name'),CASE WHEN json_type(attributes_json)='text' THEN json_extract(attributes_json,'$') END) AS label FROM import_sources WHERE (source_key LIKE 'customCategories:%' OR source_key LIKE 'customizedCategories:%') AND label IS NOT NULL ORDER BY label").map_err(|_| LedgerError::storage("category_query"))?;
        let imported_categories = statement
            .query_map([], |r| r.get::<_, String>(0))
            .map_err(|_| LedgerError::storage("category_query"))?
            .collect::<rusqlite::Result<Vec<_>>>()
            .map_err(|_| LedgerError::storage("category_read"))?;
        Ok(AccountsSnapshot {
            imported_categories,
            imported_preferences:self.conn.query_row("SELECT (SELECT attributes_json FROM import_sources WHERE source_key LIKE 'settings:%' ORDER BY rowid DESC LIMIT 1)",[],|r|r.get(0)).map_err(|_| LedgerError::storage("settings_lookup"))?,
            revision,
            accounts,
            totals_by_currency: by_cur.into_values().collect(),
        })
    }

    pub fn query_account_passbook(
        &self,
        query: &AccountPassbookQuery,
    ) -> Result<AccountPassbookSnapshot, LedgerError> {
        let revision = read_revision(&self.conn)?;
        let all_accounts = load_all_account_summaries(&self.conn)?;
        let account = all_accounts
            .iter()
            .find(|a| a.id == query.account_id)
            .cloned()
            .ok_or_else(|| LedgerError::not_found("account"))?;
        let acc_names: HashMap<String, String> = all_accounts
            .iter()
            .map(|a| (a.id.clone(), a.name.clone()))
            .collect();

        let mut events =
            load_events_internal(&self.conn, None, Some(&query.account_id), &acc_names)?;
        let mut running = crate::legacy_adapter::opening_offset(
            &self.conn,
            &account.currency,
            Some(&account.id),
        )?;
        for ev in &mut events {
            if !ev.is_reversed {
                if let Some(delta) = ev.account_delta_minor {
                    running = checked_add(running, delta)?;
                }
            }
            ev.running_balance_after_minor = Some(running);
        }
        events.reverse();

        if let Some(q) = query
            .search
            .as_deref()
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty())
        {
            events.retain(|ev| {
                contains_opt(&ev.merchant, &q)
                    || contains_opt(&ev.note, &q)
                    || contains_opt(&ev.category, &q)
            });
        }
        let total = events.len() as u32;
        let (page, has_more) = paginate(events, query.offset, query.limit);
        Ok(AccountPassbookSnapshot {
            revision,
            account,
            events: page,
            total_events_count: total,
            has_more,
        })
    }

    pub fn query_activity(&self, query: &ActivityQuery) -> Result<ActivitySnapshot, LedgerError> {
        let currency = normalize_currency(&query.currency)?;
        let month_key = validate_month_key(&query.month_key)?;
        let revision = read_revision(&self.conn)?;
        let acc_names: HashMap<String, String> = load_all_account_summaries(&self.conn)?
            .into_iter()
            .map(|a| (a.id, a.name))
            .collect();

        let (net_spent_minor, income_minor, has_spending_history) =
            compute_month_metrics(&self.conn, &currency, &month_key)?;
        let (monthly_budget, category_budgets) =
            compute_budgets_for_month(&self.conn, &currency, &month_key, net_spent_minor)?;

        let mut events = load_events_internal(&self.conn, Some(&currency), None, &acc_names)?;
        events.reverse();
        apply_activity_filters(&mut events, query);
        let total = events.len() as u32;
        let (page, has_more) = paginate(events, query.offset, query.limit);
        Ok(ActivitySnapshot {
            revision,
            month_key,
            currency,
            net_spent_minor,
            income_minor,
            has_spending_history,
            monthly_budget,
            category_budgets,
            events: page,
            total_events_count: total,
            has_more,
        })
    }

    pub fn query_overview(
        &self,
        currency: &str,
        month_key: &str,
        today_date: &str,
    ) -> Result<OverviewSnapshot, LedgerError> {
        let code = normalize_currency(currency)?;
        let mk = validate_month_key(month_key)?;
        let today = validate_iso_date(today_date)?;
        let revision = read_revision(&self.conn)?;

        let all_accounts = load_all_account_summaries(&self.conn)?;
        let acc_names: HashMap<String, String> = all_accounts
            .iter()
            .map(|a| (a.id.clone(), a.name.clone()))
            .collect();
        let active: Vec<AccountSummary> = all_accounts
            .into_iter()
            .filter(|a| !a.is_archived && a.currency == code)
            .collect();
        let mut total_funds_minor = 0i64;
        for a in &active {
            total_funds_minor = checked_add(total_funds_minor, a.current_balance_minor)?;
        }

        let (month_net_spent_minor, month_income_minor, has_spending_history) =
            compute_month_metrics(&self.conn, &code, &mk)?;
        let (monthly_budget, _) =
            compute_budgets_for_month(&self.conn, &code, &mk, month_net_spent_minor)?;
        let people = load_all_people(&self.conn)?;
        let views = build_obligation_views(
            &load_all_obligations(&self.conn)?,
            &load_all_allocations(&self.conn)?,
            &load_all_payments(&self.conn)?,
            &today,
        )?;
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
    value
        .as_deref()
        .map(|v| v.to_lowercase().contains(needle))
        .unwrap_or(false)
}

fn paginate<T>(items: Vec<T>, offset: u32, limit: u32) -> (Vec<T>, bool) {
    let off = offset as usize;
    let lim = if limit == 0 {
        items.len()
    } else {
        limit as usize
    };
    let end = off.saturating_add(lim).min(items.len());
    let has_more = end < items.len();
    let page = if off < items.len() {
        items.into_iter().skip(off).take(end - off).collect()
    } else {
        Vec::new()
    };
    (page, has_more)
}

fn apply_activity_filters(events: &mut Vec<FinancialEventView>, q: &ActivityQuery) {
    if !q.include_reversed {
        events.retain(|e| !e.is_reversed);
    }
    if let Some(aid) = q.account_id.as_deref().filter(|s| !s.trim().is_empty()) {
        events.retain(|e| {
            e.primary_account_id.as_deref() == Some(aid)
                || e.target_account_id.as_deref() == Some(aid)
        });
    }
    if let Some(cat) = q
        .category
        .as_deref()
        .map(|s| s.trim().to_lowercase())
        .filter(|s| !s.is_empty())
    {
        events.retain(|e| {
            e.category
                .as_deref()
                .map(|c| c.to_lowercase() == cat)
                .unwrap_or(false)
                || e.splits.iter().any(|s| s.category.to_lowercase() == cat)
        });
    }
    if let Some(kind) = q.kind_filter {
        events.retain(|e| e.kind == kind);
    }
    if let Some(df) = q.date_from.as_deref().filter(|s| !s.trim().is_empty()) {
        events.retain(|e| e.effective_date.as_str() >= df);
    }
    if let Some(dt) = q.date_to.as_deref().filter(|s| !s.trim().is_empty()) {
        events.retain(|e| e.effective_date.as_str() <= dt);
    }
    if let Some(needle) = q
        .search
        .as_deref()
        .map(|s| s.trim().to_lowercase())
        .filter(|s| !s.is_empty())
    {
        events.retain(|e| {
            contains_opt(&e.merchant, &needle)
                || contains_opt(&e.payment_method, &needle)
                || contains_opt(&e.note, &needle)
                || contains_opt(&e.category, &needle)
                || contains_opt(&e.primary_account_name, &needle)
        });
    }
}
