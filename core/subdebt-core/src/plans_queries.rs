use std::collections::{BTreeMap, HashMap};

use rusqlite::{params, Connection, OptionalExtension};

use crate::error::LedgerError;
use crate::money::{checked_add, checked_sub, validate_iso_date};
use crate::plans_engine::{add_days, normalized_monthly_equivalent_minor, parse_lead_days_csv};
use crate::plans_model::{
    ItemReminderMode, OccurrenceStatus, PlanDetailSnapshot, PlanKind, PlanOccurrenceView,
    PlanRecord, PlanScheduleKind, PlanStatus, PlansCurrencyMetrics, PlansSnapshot,
};
use crate::store::{read_revision, LedgerStore};

impl LedgerStore {
    pub fn query_plans(&self, today_date: &str) -> Result<PlansSnapshot, LedgerError> {
        let today = validate_iso_date(today_date)?;
        let horizon = add_days(&today, 30)?;
        let revision = read_revision(&self.conn)?;
        let records = load_all_plans(&self.conn, &today)?;

        let mut metrics_map: BTreeMap<String, PlansCurrencyMetrics> = BTreeMap::new();
        let (mut overdue, mut due_today, mut upcoming, mut inactive) =
            (Vec::new(), Vec::new(), Vec::new(), Vec::new());

        for plan in records {
            if plan.status == PlanStatus::Active {
                let m = metrics_map
                    .entry(plan.currency.clone())
                    .or_insert_with(|| empty_metrics(&plan.currency));
                if plan.is_trial {
                    m.active_trial_count += 1;
                    m.conditional_trial_total_minor =
                        checked_add(m.conditional_trial_total_minor, plan.my_share_minor)?;
                } else {
                    m.active_paid_count += 1;
                    let eq = normalized_monthly_equivalent_minor(
                        plan.my_share_minor,
                        plan.schedule_kind,
                        plan.custom_interval_days,
                        plan.status,
                        false,
                    );
                    m.paid_monthly_equivalent_minor =
                        checked_add(m.paid_monthly_equivalent_minor, eq)?;
                }
                if plan.is_overdue {
                    m.overdue_minor = checked_add(m.overdue_minor, plan.remaining_due_minor)?;
                    overdue.push(plan);
                } else if plan.is_due_today {
                    m.due_today_minor = checked_add(m.due_today_minor, plan.remaining_due_minor)?;
                    due_today.push(plan);
                } else {
                    if plan.next_due_date <= horizon {
                        m.upcoming_30d_minor =
                            checked_add(m.upcoming_30d_minor, plan.remaining_due_minor)?;
                    }
                    upcoming.push(plan);
                }
            } else {
                inactive.push(plan);
            }
        }

        Ok(PlansSnapshot {
            revision,
            metrics: metrics_map.into_values().collect(),
            overdue,
            due_today,
            upcoming,
            inactive,
        })
    }

    pub fn query_plan_detail(
        &self,
        plan_id: &str,
        today_date: &str,
    ) -> Result<PlanDetailSnapshot, LedgerError> {
        let today = validate_iso_date(today_date)?;
        let revision = read_revision(&self.conn)?;
        let plan = load_all_plans(&self.conn, &today)?
            .into_iter()
            .find(|p| p.id == plan_id)
            .ok_or_else(|| LedgerError::not_found("plan"))?;
        let occurrences = load_occurrences_for_plan(&self.conn, plan_id)?;
        let mut stmt = self.conn.prepare("SELECT action, detail FROM plan_lifecycle_events WHERE plan_id = ?1 ORDER BY id DESC").map_err(|_| LedgerError::storage("prep_lifecycle"))?;
        let lifecycle_actions = stmt
            .query_map(params![plan_id], |r| {
                let act: String = r.get(0)?;
                let det: Option<String> = r.get(1)?;
                Ok(det.map(|d| format!("{} ({})", act, d)).unwrap_or(act))
            })
            .map_err(|_| LedgerError::storage("q_lifecycle"))?
            .collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_lifecycle"))?;

        Ok(PlanDetailSnapshot {
            revision,
            plan,
            occurrences,
            lifecycle_actions,
        })
    }
}

fn empty_metrics(currency: &str) -> PlansCurrencyMetrics {
    PlansCurrencyMetrics {
        currency: currency.to_string(),
        paid_monthly_equivalent_minor: 0,
        conditional_trial_total_minor: 0,
        due_today_minor: 0,
        overdue_minor: 0,
        upcoming_30d_minor: 0,
        active_paid_count: 0,
        active_trial_count: 0,
    }
}

pub(crate) fn load_all_plans(
    conn: &Connection,
    today: &str,
) -> Result<Vec<PlanRecord>, LedgerError> {
    let mut stmt = conn.prepare(
        "SELECT id, name, kind, schedule_kind, custom_interval_days, anchor_day, currency, amount_minor, my_share_minor, is_shared, payer_mode, auto_renew_expected, is_trial, trial_end_date, cutoff_local_time, next_due_date, account_id, category, note, status, reminder_mode, reminder_lead_days_csv
         FROM plans ORDER BY next_due_date ASC, sort_order ASC",
    ).map_err(|_| LedgerError::storage("prepare_plans_failed"))?;

    let rows = stmt
        .query_map([], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, String>(3)?,
                r.get::<_, Option<i64>>(4)?,
                r.get::<_, Option<i64>>(5)?,
                r.get::<_, String>(6)?,
                r.get::<_, i64>(7)?,
                r.get::<_, i64>(8)?,
                r.get::<_, i64>(9)? != 0,
                r.get::<_, String>(10)?,
                r.get::<_, i64>(11)? != 0,
                r.get::<_, i64>(12)? != 0,
                r.get::<_, Option<String>>(13)?,
                r.get::<_, Option<String>>(14)?,
                r.get::<_, String>(15)?,
                r.get::<_, Option<String>>(16)?,
                r.get::<_, String>(17)?,
                r.get::<_, Option<String>>(18)?,
                r.get::<_, String>(19)?,
                r.get::<_, String>(20)?,
                r.get::<_, String>(21)?,
            ))
        })
        .map_err(|_| LedgerError::storage("query_plans_failed"))?;

    let mut out = Vec::new();
    for r in rows {
        let (
            id,
            name,
            k_s,
            sk_s,
            cd,
            ad,
            cur,
            amt,
            share,
            shared,
            payer,
            auto_r,
            trial,
            trial_end,
            cutoff,
            next_due,
            acc_id,
            cat,
            note,
            st_s,
            rm_s,
            csv,
        ) = r.map_err(|_| LedgerError::storage("row_plans_failed"))?;
        let active_occ: Option<(String, i64, i64)> = conn.query_row(
            "SELECT id, expected_amount_minor, paid_minor FROM plan_occurrences WHERE plan_id = ?1 AND status IN ('open', 'partial') ORDER BY due_date ASC LIMIT 1",
            params![id], |row| Ok((row.get(0)?, row.get(1)?, row.get(2)?)),
        ).optional().map_err(|_| LedgerError::storage("query_active_occ_failed"))?;
        let (occ_id, remaining) = match active_occ {
            Some((oid, exp, paid)) => (Some(oid), checked_sub(exp, paid)?.max(0)),
            None => (None, 0),
        };
        let status = PlanStatus::from_db(&st_s).unwrap_or(PlanStatus::Active);
        let is_overdue = status == PlanStatus::Active && remaining > 0 && next_due.as_str() < today;
        let is_due_today =
            status == PlanStatus::Active && remaining > 0 && next_due.as_str() == today;
        out.push(PlanRecord {
            id,
            name,
            kind: PlanKind::from_db(&k_s).unwrap_or(PlanKind::Subscription),
            schedule_kind: PlanScheduleKind::from_db(&sk_s).unwrap_or(PlanScheduleKind::Monthly),
            custom_interval_days: cd.map(|v| v as u32),
            anchor_day: ad.map(|v| v as u32),
            currency: cur,
            amount_minor: amt,
            my_share_minor: share,
            is_shared: shared,
            payer_mode: payer,
            auto_renew_expected: auto_r,
            is_trial: trial,
            trial_end_date: trial_end,
            cutoff_local_time: cutoff,
            next_due_date: next_due,
            account_id: acc_id,
            category: cat,
            note,
            status,
            reminder_mode: ItemReminderMode::from_db(&rm_s).unwrap_or(ItemReminderMode::Default),
            reminder_lead_days: parse_lead_days_csv(&csv),
            remaining_due_minor: remaining,
            active_occurrence_id: occ_id,
            is_overdue,
            is_due_today,
        });
    }
    Ok(out)
}

fn load_occurrences_for_plan(
    conn: &Connection,
    plan_id: &str,
) -> Result<Vec<PlanOccurrenceView>, LedgerError> {
    let mut links_map: HashMap<String, Vec<String>> = HashMap::new();
    let mut ls = conn
        .prepare("SELECT occurrence_id, event_id FROM plan_payment_links WHERE is_active = 1")
        .map_err(|_| LedgerError::storage("prep_occ_links"))?;
    for r in ls
        .query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?)))
        .map_err(|_| LedgerError::storage("q_occ_links"))?
    {
        let (oid, eid) = r.map_err(|_| LedgerError::storage("r_occ_links"))?;
        links_map.entry(oid).or_default().push(eid);
    }

    let mut stmt = conn.prepare("SELECT id, plan_id, due_date, period_start_date, period_end_date, expected_amount_minor, paid_minor, status, is_trial_event FROM plan_occurrences WHERE plan_id = ?1 ORDER BY due_date DESC").map_err(|_| LedgerError::storage("prep_occs"))?;
    let rows = stmt
        .query_map(params![plan_id], |r| {
            let id: String = r.get(0)?;
            let expected: i64 = r.get(5)?;
            let paid: i64 = r.get(6)?;
            let st_s: String = r.get(7)?;
            Ok(PlanOccurrenceView {
                linked_event_ids: links_map.remove(&id).unwrap_or_default(),
                id,
                plan_id: r.get(1)?,
                due_date: r.get(2)?,
                period_start_date: r.get(3)?,
                period_end_date: r.get(4)?,
                expected_amount_minor: expected,
                paid_minor: paid,
                remaining_minor: (expected - paid).max(0),
                status: OccurrenceStatus::from_db(&st_s).unwrap_or(OccurrenceStatus::Open),
                is_trial_event: r.get::<_, i64>(8)? != 0,
            })
        })
        .map_err(|_| LedgerError::storage("q_occs"))?;
    rows.collect::<Result<Vec<_>, _>>()
        .map_err(|_| LedgerError::storage("r_occs"))
}
