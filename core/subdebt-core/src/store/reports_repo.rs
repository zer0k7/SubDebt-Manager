use std::collections::{BTreeMap, HashMap};

use rusqlite::params;

use super::money_query_loaders::{load_all_account_summaries, load_events_internal};
use crate::engine::{build_obligation_views, build_person_balances, build_timeline};
use crate::error::LedgerError;
use crate::money::{checked_add, checked_sub, normalize_currency, validate_iso_date};
use crate::money_model::{FinancialEventKind, FinancialEventView};
use crate::plans_queries::load_all_plans;
use crate::reports_model::{
    AccountStatementSnapshot, CategoryBreakdownRow, DailyDiarySnapshot, DailySeriesPoint,
    PersonStatementSnapshot, ReportRequest, ReportSnapshot,
};
use crate::store::people_queries::{
    load_allocations_for_person, load_obligations_for_person, load_payments_for_person,
    load_person_by_id,
};
use crate::store::{read_revision, LedgerStore};
use crate::tools_engine::build_12_month_forecast;

impl LedgerStore {
    pub fn query_report(&self, req: &ReportRequest) -> Result<ReportSnapshot, LedgerError> {
        let currency = normalize_currency(&req.currency)?;
        let from = validate_iso_date(&req.date_from)?;
        let to = validate_iso_date(&req.date_to)?;
        if from > to {
            return Err(LedgerError::validation("invalid_date_range"));
        }
        let revision = read_revision(&self.conn)?;
        let all_accounts = load_all_account_summaries(&self.conn)?;
        let acc_names: HashMap<String, String> = all_accounts
            .iter()
            .map(|a| (a.id.clone(), a.name.clone()))
            .collect();
        let raw = load_events_internal(&self.conn, Some(&currency), None, &acc_names)?;

        let cat_filter = req
            .category
            .as_deref()
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty());
        let search_filter = req
            .search
            .as_deref()
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty());
        let has_content_filter =
            req.kind_filter.is_some() || cat_filter.is_some() || search_filter.is_some();

        let mut opening_balance = if has_content_filter {
            0i64
        } else {
            crate::legacy_adapter::opening_offset(
                &self.conn,
                &currency,
                req.account_id.as_deref(),
            )?
        };
        let mut closing_balance = opening_balance;
        let mut gross_expense = 0i64;
        let mut refunds = 0i64;
        let mut fees = 0i64;
        let mut income = 0i64;
        let mut transfer_net = 0i64;
        let mut adj_net = 0i64;
        let mut recv_change = 0i64;
        let mut filtered: Vec<FinancialEventView> = Vec::new();
        let mut cat_map: BTreeMap<String, (i64, i64, u32)> = BTreeMap::new();
        let mut day_map: BTreeMap<String, DailySeriesPoint> = BTreeMap::new();

        for mut ev in raw {
            if let Some(account) = req.account_id.as_deref() {
                if ev.target_account_id.as_deref() == Some(account)
                    && ev.kind == FinancialEventKind::Transfer
                {
                    ev.account_delta_minor = Some(ev.gross_amount_minor);
                    std::mem::swap(&mut ev.primary_account_id, &mut ev.target_account_id);
                    std::mem::swap(&mut ev.primary_account_name, &mut ev.target_account_name);
                } else if ev.primary_account_id.as_deref() != Some(account) {
                    continue;
                }
            }
            if !req.include_reversed && ev.is_reversed {
                continue;
            }
            let delta = if req.account_id.is_none() && ev.kind == FinancialEventKind::Transfer {
                -ev.fee_minor
            } else {
                ev.account_delta_minor.unwrap_or(0)
            };
            if !ev.is_reversed && ev.effective_date < from {
                if !has_content_filter {
                    opening_balance = checked_add(opening_balance, delta)?;
                    closing_balance = checked_add(closing_balance, delta)?;
                }
                continue;
            }
            if ev.effective_date > to {
                continue;
            }
            if !has_content_filter && !ev.is_reversed {
                closing_balance = checked_add(closing_balance, delta)?;
            }
            if req.kind_filter.is_some_and(|kind| kind != ev.kind) {
                continue;
            }
            if let Some(ref cf) = cat_filter {
                let hit = ev
                    .category
                    .as_deref()
                    .map(|c| c.to_lowercase() == *cf)
                    .unwrap_or(false)
                    || ev.splits.iter().any(|s| s.category.to_lowercase() == *cf);
                if !hit {
                    continue;
                }
            }
            if let Some(ref sf) = search_filter {
                let hit = ev
                    .merchant
                    .as_ref()
                    .is_some_and(|s| s.to_lowercase().contains(sf))
                    || ev
                        .payment_method
                        .as_ref()
                        .is_some_and(|s| s.to_lowercase().contains(sf))
                    || ev
                        .note
                        .as_deref()
                        .map(|n| n.to_lowercase().contains(sf))
                        .unwrap_or(false)
                    || ev
                        .category
                        .as_deref()
                        .map(|c| c.to_lowercase().contains(sf))
                        .unwrap_or(false)
                    || ev
                        .primary_account_name
                        .as_deref()
                        .map(|a| a.to_lowercase().contains(sf))
                        .unwrap_or(false);
                if !hit {
                    continue;
                }
            }
            if !ev.is_reversed {
                let mut filtered_delta = delta;
                let dp = day_map
                    .entry(ev.effective_date.clone())
                    .or_insert(DailySeriesPoint {
                        date: ev.effective_date.clone(),
                        gross_expense_minor: 0,
                        refund_minor: 0,
                        net_spent_minor: 0,
                        income_minor: 0,
                        expense_count: 0,
                        has_records: true,
                    });
                match ev.kind {
                    FinancialEventKind::Expense | FinancialEventKind::SharedBill => {
                        let mut matched_outflow = 0i64;
                        for sp in ev.splits.iter().filter(|s| s.is_user_share) {
                            if let Some(ref cf) = cat_filter {
                                if sp.category.to_lowercase() != *cf {
                                    continue;
                                }
                            }
                            gross_expense = checked_add(gross_expense, sp.amount_minor)?;
                            matched_outflow = checked_add(matched_outflow, sp.amount_minor)?;
                            dp.gross_expense_minor =
                                checked_add(dp.gross_expense_minor, sp.amount_minor)?;
                            let ce = cat_map.entry(sp.category.clone()).or_insert((0, 0, 0));
                            ce.0 = checked_add(ce.0, sp.amount_minor)?;
                            ce.2 += 1;
                        }
                        if cat_filter.is_some() {
                            filtered_delta = -matched_outflow;
                        }
                        dp.expense_count += 1;
                    }
                    FinancialEventKind::Refund => {
                        let mut matched_refund = 0i64;
                        for sp in ev.splits.iter().filter(|s| s.is_user_share) {
                            if let Some(ref cf) = cat_filter {
                                if sp.category.to_lowercase() != *cf {
                                    continue;
                                }
                            }
                            refunds = checked_add(refunds, sp.amount_minor)?;
                            matched_refund = checked_add(matched_refund, sp.amount_minor)?;
                            dp.refund_minor = checked_add(dp.refund_minor, sp.amount_minor)?;
                            let ce = cat_map.entry(sp.category.clone()).or_insert((0, 0, 0));
                            ce.1 = checked_add(ce.1, sp.amount_minor)?;
                        }
                        if cat_filter.is_some() {
                            filtered_delta = matched_refund;
                        }
                    }
                    FinancialEventKind::Income => {
                        income = checked_add(income, ev.gross_amount_minor)?;
                        dp.income_minor = checked_add(dp.income_minor, ev.gross_amount_minor)?;
                    }
                    FinancialEventKind::Transfer => {
                        fees = checked_add(fees, ev.fee_minor)?;
                        if req.account_id.is_some() {
                            transfer_net = checked_add(transfer_net, delta)?;
                        }
                    }
                    FinancialEventKind::Adjustment => {
                        adj_net = checked_add(adj_net, delta)?;
                    }
                    FinancialEventKind::PersonLink => {
                        recv_change = checked_add(recv_change, -delta)?;
                    }
                    FinancialEventKind::OpeningBalance => {}
                }
                if has_content_filter {
                    closing_balance = checked_add(closing_balance, filtered_delta)?;
                }
                dp.net_spent_minor = checked_sub(dp.gross_expense_minor, dp.refund_minor)?;
            }
            filtered.push(ev);
        }

        let net_spent = checked_sub(checked_add(gross_expense, fees)?, refunds)?;
        let total_pos = net_spent.max(1) as i128;
        let mut categories: Vec<CategoryBreakdownRow> = cat_map
            .into_iter()
            .map(|(cat, (g, r, cnt))| {
                let n = g - r;
                let pct = if n > 0 {
                    ((n as i128 * 100) / total_pos) as u32
                } else {
                    0
                };
                CategoryBreakdownRow {
                    category: cat,
                    gross_expense_minor: g,
                    refunded_minor: r,
                    net_spent_minor: n,
                    share_percent: pct,
                    entry_count: cnt,
                }
            })
            .collect();
        categories.sort_by(|a, b| {
            b.net_spent_minor
                .cmp(&a.net_spent_minor)
                .then_with(|| a.category.cmp(&b.category))
        });

        let plans = load_all_plans(&self.conn, &to)?;
        let forecast_12m = build_12_month_forecast(&plans, &from[0..7], &currency)?;
        filtered.reverse();
        let has_history = !filtered.is_empty();
        Ok(ReportSnapshot {
            revision,
            currency,
            date_from: from,
            date_to: to,
            opening_balance_minor: opening_balance,
            closing_balance_minor: closing_balance,
            gross_expense_minor: gross_expense,
            refunds_minor: refunds,
            net_spent_minor: net_spent,
            fees_minor: fees,
            income_minor: income,
            transfer_principal_net_minor: transfer_net,
            adjustments_net_minor: adj_net,
            net_receivables_change_minor: recv_change,
            recorded_surplus_minor: checked_sub(income, net_spent)?,
            has_history,
            categories,
            daily_series: day_map.into_values().collect(),
            events: filtered,
            forecast_12m,
        })
    }

    pub fn query_daily_diary(
        &self,
        currency: &str,
        date: &str,
        tz_id: &str,
    ) -> Result<DailyDiarySnapshot, LedgerError> {
        let rep = self.query_report(&ReportRequest {
            kind_filter: None,
            currency: currency.to_string(),
            date_from: date.to_string(),
            date_to: date.to_string(),
            account_id: None,
            category: None,
            person_id: None,
            search: None,
            timezone_id: tz_id.to_string(),
            include_reversed: false,
        })?;
        let entries: Vec<FinancialEventView> = rep
            .events
            .into_iter()
            .filter(|e| {
                matches!(
                    e.kind,
                    FinancialEventKind::Expense
                        | FinancialEventKind::SharedBill
                        | FinancialEventKind::Refund
                )
            })
            .collect();
        let exp_count = entries
            .iter()
            .filter(|e| e.kind != FinancialEventKind::Refund)
            .count() as u32;
        Ok(DailyDiarySnapshot {
            revision: rep.revision,
            date: rep.date_from,
            currency: rep.currency,
            gross_expense_minor: rep.gross_expense_minor,
            refunds_minor: rep.refunds_minor,
            net_spent_minor: rep.net_spent_minor,
            expense_count: exp_count,
            has_records: !entries.is_empty(),
            entries,
            categories: rep.categories,
        })
    }

    pub fn query_person_statement(
        &self,
        person_id: &str,
        currency: &str,
        date_from: &str,
        date_to: &str,
    ) -> Result<PersonStatementSnapshot, LedgerError> {
        let code = normalize_currency(currency)?;
        let from = validate_iso_date(date_from)?;
        let to = validate_iso_date(date_to)?;
        let revision = read_revision(&self.conn)?;
        let person = load_person_by_id(&self.conn, person_id)?;
        let obs = load_obligations_for_person(&self.conn, person_id)?;
        let pays = load_payments_for_person(&self.conn, person_id)?;
        let allocs = load_allocations_for_person(&self.conn, person_id)?;
        let views = build_obligation_views(&obs, &allocs, &pays, &to)?;
        let full_timeline = build_timeline(person_id, &views, &pays, &allocs, &to)?;
        let opening_net = full_timeline
            .iter()
            .rfind(|t| t.currency == code && t.effective_date < from)
            .map(|t| t.running_balance_after_minor)
            .unwrap_or(0);
        let range_items: Vec<_> = full_timeline
            .into_iter()
            .filter(|t| t.currency == code && t.effective_date >= from && t.effective_date <= to)
            .collect();
        let closing_net = range_items
            .last()
            .map(|t| t.running_balance_after_minor)
            .unwrap_or(opening_net);
        let balances = build_person_balances(person_id, &views, &to)?;
        let b = balances.iter().find(|x| x.currency == code);
        let open_obs = views
            .into_iter()
            .filter(|o| {
                o.currency == code
                    && !o.is_voided
                    && o.remaining_minor > 0
                    && o.effective_date <= to
            })
            .collect();
        Ok(PersonStatementSnapshot {
            revision,
            person_id: person.id,
            display_name: person.display_name,
            currency: code,
            date_from: from,
            date_to: to,
            opening_net_minor: opening_net,
            closing_net_minor: closing_net,
            open_receivable_minor: b.map(|x| x.open_receivable_minor).unwrap_or(0),
            open_payable_minor: b.map(|x| x.open_payable_minor).unwrap_or(0),
            timeline: range_items,
            open_obligations: open_obs,
        })
    }

    pub fn query_account_statement(
        &self,
        account_id: &str,
        date_from: &str,
        date_to: &str,
    ) -> Result<AccountStatementSnapshot, LedgerError> {
        let from = validate_iso_date(date_from)?;
        let to = validate_iso_date(date_to)?;
        let revision = read_revision(&self.conn)?;
        let all_accounts = load_all_account_summaries(&self.conn)?;
        let account = all_accounts
            .iter()
            .find(|a| a.id == account_id)
            .cloned()
            .ok_or_else(|| LedgerError::not_found("account"))?;
        let acc_names: HashMap<String, String> = all_accounts
            .iter()
            .map(|a| (a.id.clone(), a.name.clone()))
            .collect();
        let raw = load_events_internal(&self.conn, None, Some(account_id), &acc_names)?;
        let mut opening =
            crate::legacy_adapter::opening_offset(&self.conn, &account.currency, Some(account_id))?;
        let mut closing = opening;
        let (mut deposits, mut withdrawals, mut fees, mut adjustments) = (0i64, 0i64, 0i64, 0i64);
        let mut events = Vec::new();
        for mut ev in raw {
            let delta = ev.account_delta_minor.unwrap_or(0);
            if !ev.is_reversed && ev.effective_date < from {
                opening = checked_add(opening, delta)?;
                closing = checked_add(closing, delta)?;
                continue;
            }
            if ev.effective_date > to {
                continue;
            }
            if !ev.is_reversed {
                closing = checked_add(closing, delta)?;
                if ev.kind == FinancialEventKind::Adjustment {
                    adjustments = checked_add(adjustments, delta)?;
                } else if ev.kind != FinancialEventKind::OpeningBalance {
                    if delta > 0 {
                        deposits = checked_add(deposits, delta)?;
                    } else {
                        withdrawals = checked_add(withdrawals, delta.unsigned_abs() as i64)?;
                    }
                    fees = checked_add(fees, ev.fee_minor)?;
                }
            }
            ev.running_balance_after_minor = Some(closing);
            events.push(ev);
        }
        let _ = params![account_id];
        Ok(AccountStatementSnapshot {
            revision,
            account,
            date_from: from,
            date_to: to,
            opening_balance_minor: opening,
            closing_balance_minor: closing,
            deposits_minor: deposits,
            withdrawals_minor: withdrawals,
            fees_minor: fees,
            adjustments_minor: adjustments,
            events,
        })
    }
}
