use std::collections::HashSet;

use rusqlite::{params, Connection, OptionalExtension, TransactionBehavior};

use crate::engine::{build_obligation_views, build_person_balances};
use crate::error::LedgerError;
use crate::model::EntryDirection;
use crate::money::validate_iso_date;
use crate::money_model::MONTHLY_BUDGET_SENTINEL;
use crate::plans_queries::load_all_plans;
use crate::reminders_engine::{
    channel_for_plan, evaluate_budget_threshold, fire_date_for_lead, group_reminders_by_slot,
    is_after_cutoff, is_channel_enabled, local_datetime_to_epoch_ms, resolve_lead_days,
    resolve_person_lead_days,
};
use crate::reminders_model::{
    DeliveryEligibility, PendingBudgetAlert, PlannedReminder, ReminderChannel,
    ReminderPlanSnapshot, ReminderPreferences, ReminderRegistryEntry,
    UpdateReminderPreferencesCommand,
};
use crate::store::budgets_repo::{compute_budgets_for_month, compute_month_metrics};
use crate::store::people_queries::{
    load_all_allocations, load_all_obligations, load_all_payments, load_all_people,
};
use crate::store::{read_revision, LedgerStore};

impl LedgerStore {
    pub fn get_reminder_preferences(&self) -> Result<ReminderPreferences, LedgerError> {
        load_preferences(&self.conn)
    }

    pub fn update_reminder_preferences(
        &mut self,
        cmd: &UpdateReminderPreferencesCommand,
    ) -> Result<ReminderPreferences, LedgerError> {
        if cmd.preferred_hour > 23 || cmd.preferred_minute > 59 {
            return Err(LedgerError::validation("invalid_reminder_time"));
        }
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        let current_gen: i64 = tx.query_row("SELECT generation FROM reminder_preferences WHERE id = 1", [], |r| r.get(0))
            .optional().map_err(|_| LedgerError::storage("read_pref_gen"))?.unwrap_or(1);
        let next_gen = current_gen + 1;
        tx.execute(
            "INSERT INTO reminder_preferences (id, master_enabled, bills_recharges_enabled, subscriptions_trials_enabled, debts_i_owe_enabled, credits_owed_to_me_enabled, monthly_budget_enabled, category_budget_enabled, preferred_hour, preferred_minute, timezone_id, generation, updated_at_epoch_ms)
             VALUES (1, ?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12)
             ON CONFLICT(id) DO UPDATE SET
               master_enabled = excluded.master_enabled,
               bills_recharges_enabled = excluded.bills_recharges_enabled,
               subscriptions_trials_enabled = excluded.subscriptions_trials_enabled,
               debts_i_owe_enabled = excluded.debts_i_owe_enabled,
               credits_owed_to_me_enabled = excluded.credits_owed_to_me_enabled,
               monthly_budget_enabled = excluded.monthly_budget_enabled,
               category_budget_enabled = excluded.category_budget_enabled,
               preferred_hour = excluded.preferred_hour,
               preferred_minute = excluded.preferred_minute,
               timezone_id = excluded.timezone_id,
               generation = excluded.generation,
               updated_at_epoch_ms = excluded.updated_at_epoch_ms",
            params![
                b(cmd.master_enabled), b(cmd.bills_recharges_enabled), b(cmd.subscriptions_trials_enabled),
                b(cmd.debts_i_owe_enabled), b(cmd.credits_owed_to_me_enabled), b(cmd.monthly_budget_enabled),
                b(cmd.category_budget_enabled), cmd.preferred_hour as i64, cmd.preferred_minute as i64,
                cmd.timezone_id.trim(), next_gen, cmd.updated_at_epoch_ms
            ],
        ).map_err(|_| LedgerError::storage("update_prefs_failed"))?;
        tx.execute("INSERT INTO reminder_outbox (generation, reason, created_at_epoch_ms) VALUES (?1, 'prefs_updated', ?2)", params![next_gen, cmd.updated_at_epoch_ms])
            .map_err(|_| LedgerError::storage("outbox_prefs_failed"))?;
        let updated = load_preferences(&tx)?;
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(updated)
    }

    pub fn plan_reminders(
        &self,
        now_epoch_ms: i64,
        today_date: &str,
        tz_override: Option<&str>,
    ) -> Result<ReminderPlanSnapshot, LedgerError> {
        let today = validate_iso_date(today_date)?;
        let prefs = load_preferences(&self.conn)?;
        let tz = tz_override.filter(|s| !s.trim().is_empty()).unwrap_or(&prefs.timezone_id);
        let revision = read_revision(&self.conn)?;
        let delivered = load_delivered_keys(&self.conn)?;

        let mut items = Vec::new();
        if prefs.master_enabled {
            append_plan_reminders(&self.conn, &prefs, tz, &today, now_epoch_ms, &delivered, &mut items)?;
            append_person_reminders(&self.conn, &prefs, tz, &today, now_epoch_ms, &delivered, &mut items)?;
        }
        items.sort_by(|a, b| a.fire_at_epoch_ms.cmp(&b.fire_at_epoch_ms).then_with(|| a.logical_key.cmp(&b.logical_key)));
        let grouped_slots = group_reminders_by_slot(&items, prefs.generation);
        let registry = load_registry(&self.conn)?;
        let month_key = &today[0..7];
        let pending_budget_alerts = collect_budget_alerts(&self.conn, &prefs, "INR", month_key)?;

        Ok(ReminderPlanSnapshot {
            revision,
            generation: prefs.generation,
            preferences: prefs,
            items,
            grouped_slots,
            registry,
            pending_budget_alerts,
        })
    }

    pub fn replace_reminder_registry(&mut self, entries: &[ReminderRegistryEntry], updated_at_epoch_ms: i64) -> Result<(), LedgerError> {
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        tx.execute("DELETE FROM reminder_registry", []).map_err(|_| LedgerError::storage("clear_registry_failed"))?;
        for e in entries {
            tx.execute(
                "INSERT INTO reminder_registry (logical_key, channel_kind, fire_at_epoch_ms, generation, is_scheduled, last_error, updated_at_epoch_ms)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
                params![e.logical_key, e.channel.as_str(), e.fire_at_epoch_ms, e.generation as i64, b(e.is_scheduled), e.last_error, updated_at_epoch_ms],
            ).map_err(|_| LedgerError::storage("insert_registry_failed"))?;
        }
        tx.commit().map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(())
    }

    pub fn mark_reminder_delivered(&mut self, logical_key: &str, delivered_at_epoch_ms: i64) -> Result<(), LedgerError> {
        self.conn.execute(
            "INSERT OR IGNORE INTO reminder_deliveries (logical_key, delivered_at_epoch_ms) VALUES (?1, ?2)",
            params![logical_key, delivered_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("mark_delivered_failed"))?;
        Ok(())
    }

    pub fn check_delivery_eligibility(
        &self,
        logical_key: &str,
        expected_generation: u64,
        now_epoch_ms: i64,
        today_date: &str,
        tz_override: Option<&str>,
    ) -> Result<DeliveryEligibility, LedgerError> {
        let prefs = load_preferences(&self.conn)?;
        if !prefs.master_enabled {
            return Ok(deny(prefs.generation, "master_disabled"));
        }
        if expected_generation < prefs.generation {
            return Ok(deny(prefs.generation, "stale_generation"));
        }
        let delivered = load_delivered_keys(&self.conn)?;
        if delivered.contains(logical_key) {
            return Ok(deny(prefs.generation, "already_delivered"));
        }
        let plan = self.plan_reminders(now_epoch_ms - 86_400_000, today_date, tz_override)?;
        let Some(item) = plan.items.iter().find(|i| i.logical_key == logical_key).cloned() else {
            return Ok(deny(prefs.generation, "item_settled_or_ineligible"));
        };
        if !is_channel_enabled(&prefs, item.channel) {
            return Ok(deny(prefs.generation, "channel_disabled"));
        }
        let group_count = plan.items.iter().filter(|i| i.channel == item.channel && i.fire_at_epoch_ms == item.fire_at_epoch_ms).count() as u32;
        Ok(DeliveryEligibility {
            allowed: true,
            reason: "eligible".to_string(),
            current_generation: prefs.generation,
            item: Some(item),
            active_group_count: group_count,
        })
    }

    pub fn consume_budget_alert(&mut self, currency: &str, month_key: &str, category: &str, stage: u32) -> Result<(), LedgerError> {
        let (a80, a100) = if stage >= 100 { (1i64, 1i64) } else { (1i64, 0i64) };
        self.conn.execute(
            "INSERT INTO budget_alert_state (currency, month_key, category, alerted_80, alerted_100)
             VALUES (?1, ?2, ?3, ?4, ?5)
             ON CONFLICT (currency, month_key, category)
             DO UPDATE SET alerted_80 = MAX(alerted_80, excluded.alerted_80), alerted_100 = MAX(alerted_100, excluded.alerted_100)",
            params![currency, month_key, category, a80, a100],
        ).map_err(|_| LedgerError::storage("consume_budget_alert_failed"))?;
        Ok(())
    }
}

fn append_plan_reminders(
    conn: &Connection,
    prefs: &ReminderPreferences,
    tz: &str,
    today: &str,
    now_epoch_ms: i64,
    delivered: &HashSet<String>,
    out: &mut Vec<PlannedReminder>,
) -> Result<(), LedgerError> {
    let plans = load_all_plans(conn, today)?;
    for p in plans {
        if p.status != crate::plans_model::PlanStatus::Active || p.remaining_due_minor <= 0 {
            continue;
        }
        let channel = channel_for_plan(p.kind, p.is_trial);
        if !is_channel_enabled(prefs, channel) {
            continue;
        }
        let leads = resolve_lead_days(p.kind, p.is_trial, p.reminder_mode, &p.reminder_lead_days);
        for lead in leads {
            let fire_date = fire_date_for_lead(&p.next_due_date, lead)?;
            if is_after_cutoff(&fire_date, prefs.preferred_hour, prefs.preferred_minute, &p.next_due_date, p.cutoff_local_time.as_deref()) {
                continue;
            }
            let fire_at = local_datetime_to_epoch_ms(&fire_date, prefs.preferred_hour, prefs.preferred_minute, tz)?;
            if fire_at < now_epoch_ms {
                continue;
            }
            let stage = if lead == 0 { "same_day".to_string() } else { format!("lead_{}", lead) };
            let key = format!("plan:{}:{}:{}", p.id, p.next_due_date, stage);
            if delivered.contains(&key) {
                continue;
            }
            out.push(PlannedReminder {
                logical_key: key,
                channel,
                fire_at_epoch_ms: fire_at,
                fire_date,
                due_date: p.next_due_date.clone(),
                item_id: p.id.clone(),
                occurrence_id: p.active_occurrence_id.clone(),
                stage,
                title: if p.is_trial { format!("{} trial ending", p.name) } else { format!("{} due", p.name) },
                private_body: "Upcoming payment reminder".to_string(),
                amount_minor: p.remaining_due_minor,
                currency: p.currency.clone(),
                generation: prefs.generation,
                route_kind: "plan".to_string(),
            });
        }
    }
    Ok(())
}

fn append_person_reminders(
    conn: &Connection,
    prefs: &ReminderPreferences,
    tz: &str,
    today: &str,
    now_epoch_ms: i64,
    delivered: &HashSet<String>,
    out: &mut Vec<PlannedReminder>,
) -> Result<(), LedgerError> {
    let people = load_all_people(conn)?;
    let obs = load_all_obligations(conn)?;
    let pays = load_all_payments(conn)?;
    let allocs = load_all_allocations(conn)?;
    let views = build_obligation_views(&obs, &allocs, &pays, today)?;
    for person in people {
        let balances = build_person_balances(&person.id, &views, today)?;
        if balances.iter().all(|b| b.net_minor == 0) {
            continue;
        }
        for ob in views.iter().filter(|o| o.person_id == person.id && !o.is_voided && o.remaining_minor > 0) {
            let Some(ref due_date) = ob.due_date else { continue; };
            let (channel, title) = if ob.direction == EntryDirection::Got {
                (ReminderChannel::DebtsIOwe, format!("You owe {}", person.display_name))
            } else {
                (ReminderChannel::CreditsOwedToMe, format!("{} owes you", person.display_name))
            };
            if !is_channel_enabled(prefs, channel) {
                continue;
            }
            for lead in resolve_person_lead_days() {
                let fire_date = fire_date_for_lead(due_date, lead)?;
                let fire_at = local_datetime_to_epoch_ms(&fire_date, prefs.preferred_hour, prefs.preferred_minute, tz)?;
                if fire_at < now_epoch_ms {
                    continue;
                }
                let stage = if lead == 0 { "same_day".to_string() } else { format!("lead_{}", lead) };
                let key = format!("person:{}:{}:{}", ob.id, due_date, stage);
                if delivered.contains(&key) {
                    continue;
                }
                out.push(PlannedReminder {
                    logical_key: key,
                    channel,
                    fire_at_epoch_ms: fire_at,
                    fire_date,
                    due_date: due_date.clone(),
                    item_id: person.id.clone(),
                    occurrence_id: Some(ob.id.clone()),
                    stage,
                    title: title.clone(),
                    private_body: if ob.direction == EntryDirection::Got { "You owe reminder".to_string() } else { "Owes you reminder".to_string() },
                    amount_minor: ob.remaining_minor,
                    currency: ob.currency.clone(),
                    generation: prefs.generation,
                    route_kind: "person".to_string(),
                });
            }
        }
    }
    Ok(())
}

fn collect_budget_alerts(
    conn: &Connection,
    prefs: &ReminderPreferences,
    currency: &str,
    month_key: &str,
) -> Result<Vec<PendingBudgetAlert>, LedgerError> {
    if !prefs.master_enabled || (!prefs.monthly_budget_enabled && !prefs.category_budget_enabled) {
        return Ok(Vec::new());
    }
    let (net_spent, _, _) = compute_month_metrics(conn, currency, month_key)?;
    let (monthly, cats) = compute_budgets_for_month(conn, currency, month_key, net_spent)?;
    let mut alerts = Vec::new();
    let mut check_one = |status: &crate::money_model::BudgetStatus, enabled: bool| -> Result<(), LedgerError> {
        if !enabled || !status.is_configured || status.cap_minor <= 0 {
            return Ok(());
        }
        let prev: Option<(i64, i64)> = conn.query_row(
            "SELECT alerted_80, alerted_100 FROM budget_alert_state WHERE currency = ?1 AND month_key = ?2 AND category = ?3",
            params![currency, month_key, status.category], |r| Ok((r.get(0)?, r.get(1)?)),
        ).optional().map_err(|_| LedgerError::storage("load_budget_alert_state"))?;
        let (p80, p100) = prev.map(|(a, b)| (a != 0, b != 0)).unwrap_or((false, false));
        let (emit, _, _) = evaluate_budget_threshold(status.cap_minor, status.net_spent_minor, p80, p100);
        if let Some(stage) = emit {
            alerts.push(PendingBudgetAlert {
                logical_key: format!("budget:{}:{}:{}:{}", currency, month_key, status.category, stage),
                currency: currency.to_string(),
                month_key: month_key.to_string(),
                category: status.category.clone(),
                is_monthly_overall: status.category == MONTHLY_BUDGET_SENTINEL,
                stage,
                percent_used: status.percent_used,
                net_spent_minor: status.net_spent_minor,
                cap_minor: status.cap_minor,
            });
        }
        Ok(())
    };
    check_one(&monthly, prefs.monthly_budget_enabled)?;
    for cat in &cats {
        check_one(cat, prefs.category_budget_enabled)?;
    }
    Ok(alerts)
}

fn load_preferences(conn: &Connection) -> Result<ReminderPreferences, LedgerError> {
    conn.query_row(
        "SELECT master_enabled, bills_recharges_enabled, subscriptions_trials_enabled, debts_i_owe_enabled, credits_owed_to_me_enabled, monthly_budget_enabled, category_budget_enabled, preferred_hour, preferred_minute, timezone_id, generation, updated_at_epoch_ms FROM reminder_preferences WHERE id = 1",
        [],
        |r| Ok(ReminderPreferences {
            master_enabled: r.get::<_, i64>(0)? != 0,
            bills_recharges_enabled: r.get::<_, i64>(1)? != 0,
            subscriptions_trials_enabled: r.get::<_, i64>(2)? != 0,
            debts_i_owe_enabled: r.get::<_, i64>(3)? != 0,
            credits_owed_to_me_enabled: r.get::<_, i64>(4)? != 0,
            monthly_budget_enabled: r.get::<_, i64>(5)? != 0,
            category_budget_enabled: r.get::<_, i64>(6)? != 0,
            preferred_hour: r.get::<_, i64>(7)? as u32,
            preferred_minute: r.get::<_, i64>(8)? as u32,
            timezone_id: r.get(9)?,
            generation: r.get::<_, i64>(10)? as u64,
            updated_at_epoch_ms: r.get(11)?,
        }),
    ).map_err(|_| LedgerError::storage("load_prefs_failed"))
}

fn load_registry(conn: &Connection) -> Result<Vec<ReminderRegistryEntry>, LedgerError> {
    let mut stmt = conn.prepare("SELECT logical_key, channel_kind, fire_at_epoch_ms, generation, is_scheduled, last_error FROM reminder_registry ORDER BY fire_at_epoch_ms ASC")
        .map_err(|_| LedgerError::storage("prep_registry"))?;
    let rows = stmt.query_map([], |r| {
        let ch_s: String = r.get(1)?;
        Ok(ReminderRegistryEntry {
            logical_key: r.get(0)?,
            channel: ReminderChannel::from_db(&ch_s).unwrap_or(ReminderChannel::BillsRecharges),
            fire_at_epoch_ms: r.get(2)?,
            generation: r.get::<_, i64>(3)? as u64,
            is_scheduled: r.get::<_, i64>(4)? != 0,
            last_error: r.get(5)?,
        })
    }).map_err(|_| LedgerError::storage("q_registry"))?;
    rows.collect::<Result<Vec<_>, _>>().map_err(|_| LedgerError::storage("r_registry"))
}

fn load_delivered_keys(conn: &Connection) -> Result<HashSet<String>, LedgerError> {
    let mut stmt = conn.prepare("SELECT logical_key FROM reminder_deliveries").map_err(|_| LedgerError::storage("prep_deliv"))?;
    let rows = stmt.query_map([], |r| r.get::<_, String>(0)).map_err(|_| LedgerError::storage("q_deliv"))?;
    rows.collect::<Result<HashSet<_>, _>>().map_err(|_| LedgerError::storage("r_deliv"))
}

fn deny(current_generation: u64, reason: &str) -> DeliveryEligibility {
    DeliveryEligibility {
        allowed: false,
        reason: reason.to_string(),
        current_generation,
        item: None,
        active_group_count: 0,
    }
}

fn b(value: bool) -> i64 {
    if value { 1 } else { 0 }
}
