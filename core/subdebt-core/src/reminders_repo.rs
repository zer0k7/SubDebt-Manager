use rusqlite::{params, OptionalExtension, TransactionBehavior};

use crate::error::LedgerError;
use crate::money::validate_iso_date;
use crate::reminders_engine::{group_reminders_by_slot, is_channel_enabled};
use crate::reminders_model::{
    DeliveryEligibility, ReminderPlanSnapshot, ReminderPreferences, ReminderRegistryEntry,
    UpdateReminderPreferencesCommand,
};
use crate::reminders_queries::{
    append_person_reminders, append_plan_reminders, b, collect_budget_alerts, deny,
    load_delivered_keys, load_preferences, load_registry,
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
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        let current_gen: i64 = tx
            .query_row(
                "SELECT generation FROM reminder_preferences WHERE id = 1",
                [],
                |r| r.get(0),
            )
            .optional()
            .map_err(|_| LedgerError::storage("read_pref_gen"))?
            .unwrap_or(1);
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
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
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
        let tz = tz_override
            .filter(|s| !s.trim().is_empty())
            .unwrap_or(&prefs.timezone_id);
        let revision = read_revision(&self.conn)?;
        let delivered = load_delivered_keys(&self.conn)?;

        let mut items = Vec::new();
        if prefs.master_enabled {
            append_plan_reminders(
                &self.conn,
                &prefs,
                tz,
                &today,
                now_epoch_ms,
                &delivered,
                &mut items,
            )?;
            append_person_reminders(
                &self.conn,
                &prefs,
                tz,
                &today,
                now_epoch_ms,
                &delivered,
                &mut items,
            )?;
        }
        items.sort_by(|a, b| {
            a.fire_at_epoch_ms
                .cmp(&b.fire_at_epoch_ms)
                .then_with(|| a.logical_key.cmp(&b.logical_key))
        });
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

    pub fn replace_reminder_registry(
        &mut self,
        entries: &[ReminderRegistryEntry],
        updated_at_epoch_ms: i64,
    ) -> Result<(), LedgerError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        tx.execute("DELETE FROM reminder_registry", [])
            .map_err(|_| LedgerError::storage("clear_registry_failed"))?;
        for e in entries {
            tx.execute(
                "INSERT INTO reminder_registry (logical_key, channel_kind, fire_at_epoch_ms, generation, is_scheduled, last_error, updated_at_epoch_ms)
                 VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
                params![e.logical_key, e.channel.as_str(), e.fire_at_epoch_ms, e.generation as i64, b(e.is_scheduled), e.last_error, updated_at_epoch_ms],
            ).map_err(|_| LedgerError::storage("insert_registry_failed"))?;
        }
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(())
    }

    pub fn mark_reminder_delivered(
        &mut self,
        logical_key: &str,
        delivered_at_epoch_ms: i64,
    ) -> Result<(), LedgerError> {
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
        let Some(item) = plan
            .items
            .iter()
            .find(|i| i.logical_key == logical_key)
            .cloned()
        else {
            return Ok(deny(prefs.generation, "item_settled_or_ineligible"));
        };
        if !is_channel_enabled(&prefs, item.channel) {
            return Ok(deny(prefs.generation, "channel_disabled"));
        }
        let group_count = plan
            .items
            .iter()
            .filter(|i| i.channel == item.channel && i.fire_at_epoch_ms == item.fire_at_epoch_ms)
            .count() as u32;
        Ok(DeliveryEligibility {
            allowed: true,
            reason: "eligible".to_string(),
            current_generation: prefs.generation,
            item: Some(item),
            active_group_count: group_count,
        })
    }

    pub fn consume_budget_alert(
        &mut self,
        currency: &str,
        month_key: &str,
        category: &str,
        stage: u32,
    ) -> Result<(), LedgerError> {
        let (a80, a100) = if stage >= 100 {
            (1i64, 1i64)
        } else {
            (1i64, 0i64)
        };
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
