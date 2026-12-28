use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 3 })?;

    tx.execute_batch(
        "CREATE TABLE plans (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL CHECK (length(trim(name)) > 0),
            kind TEXT NOT NULL CHECK (kind IN ('subscription', 'bill', 'recharge', 'trial')),
            schedule_kind TEXT NOT NULL CHECK (schedule_kind IN ('one_off', 'weekly', 'monthly', 'yearly', 'custom_days')),
            custom_interval_days INTEGER CHECK (custom_interval_days IS NULL OR custom_interval_days > 0),
            anchor_day INTEGER CHECK (anchor_day IS NULL OR (anchor_day >= 1 AND anchor_day <= 31)),
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
            my_share_minor INTEGER NOT NULL CHECK (my_share_minor >= 0),
            is_shared INTEGER NOT NULL DEFAULT 0 CHECK (is_shared IN (0, 1)),
            payer_mode TEXT NOT NULL DEFAULT 'self' CHECK (payer_mode IN ('self', 'other')),
            auto_renew_expected INTEGER NOT NULL DEFAULT 0 CHECK (auto_renew_expected IN (0, 1)),
            is_trial INTEGER NOT NULL DEFAULT 0 CHECK (is_trial IN (0, 1)),
            trial_end_date TEXT,
            cutoff_local_time TEXT,
            next_due_date TEXT NOT NULL CHECK (length(next_due_date) = 10),
            account_id TEXT REFERENCES accounts(id) ON DELETE RESTRICT,
            category TEXT NOT NULL,
            note TEXT,
            status TEXT NOT NULL CHECK (status IN ('active', 'paused', 'ended', 'archived')),
            reminder_mode TEXT NOT NULL DEFAULT 'default' CHECK (reminder_mode IN ('default', 'off', 'same_day', 'advance', 'both', 'custom')),
            reminder_lead_days_csv TEXT NOT NULL DEFAULT '1',
            created_at_epoch_ms INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE INDEX idx_plans_status_due ON plans (status, next_due_date);

        CREATE TABLE plan_occurrences (
            id TEXT PRIMARY KEY,
            plan_id TEXT NOT NULL REFERENCES plans(id) ON DELETE RESTRICT,
            due_date TEXT NOT NULL CHECK (length(due_date) = 10),
            period_start_date TEXT,
            period_end_date TEXT,
            expected_amount_minor INTEGER NOT NULL CHECK (expected_amount_minor > 0),
            paid_minor INTEGER NOT NULL DEFAULT 0 CHECK (paid_minor >= 0),
            status TEXT NOT NULL CHECK (status IN ('open', 'partial', 'paid', 'skipped', 'cancelled')),
            is_trial_event INTEGER NOT NULL DEFAULT 0 CHECK (is_trial_event IN (0, 1)),
            created_at_epoch_ms INTEGER NOT NULL,
            UNIQUE (plan_id, due_date)
        );

        CREATE INDEX idx_plan_occ_plan ON plan_occurrences (plan_id, due_date);
        CREATE INDEX idx_plan_occ_status ON plan_occurrences (status, due_date);

        CREATE TABLE plan_payment_links (
            id TEXT PRIMARY KEY,
            occurrence_id TEXT NOT NULL REFERENCES plan_occurrences(id) ON DELETE RESTRICT,
            event_id TEXT NOT NULL REFERENCES financial_events(id) ON DELETE RESTRICT,
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
            created_via_plan INTEGER NOT NULL DEFAULT 1 CHECK (created_via_plan IN (0, 1)),
            is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1)),
            created_at_epoch_ms INTEGER NOT NULL,
            UNIQUE (occurrence_id, event_id)
        );

        CREATE INDEX idx_plan_pay_links_occ ON plan_payment_links (occurrence_id, is_active);
        CREATE INDEX idx_plan_pay_links_event ON plan_payment_links (event_id, is_active);

        CREATE TABLE plan_lifecycle_events (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            plan_id TEXT NOT NULL REFERENCES plans(id) ON DELETE RESTRICT,
            operation_id TEXT NOT NULL,
            action TEXT NOT NULL,
            detail TEXT,
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_plan_lifecycle_plan ON plan_lifecycle_events (plan_id);

        CREATE TABLE reminder_preferences (
            id INTEGER PRIMARY KEY CHECK (id = 1),
            master_enabled INTEGER NOT NULL DEFAULT 1 CHECK (master_enabled IN (0, 1)),
            bills_recharges_enabled INTEGER NOT NULL DEFAULT 1 CHECK (bills_recharges_enabled IN (0, 1)),
            subscriptions_trials_enabled INTEGER NOT NULL DEFAULT 1 CHECK (subscriptions_trials_enabled IN (0, 1)),
            debts_i_owe_enabled INTEGER NOT NULL DEFAULT 1 CHECK (debts_i_owe_enabled IN (0, 1)),
            credits_owed_to_me_enabled INTEGER NOT NULL DEFAULT 1 CHECK (credits_owed_to_me_enabled IN (0, 1)),
            monthly_budget_enabled INTEGER NOT NULL DEFAULT 1 CHECK (monthly_budget_enabled IN (0, 1)),
            category_budget_enabled INTEGER NOT NULL DEFAULT 1 CHECK (category_budget_enabled IN (0, 1)),
            preferred_hour INTEGER NOT NULL DEFAULT 9 CHECK (preferred_hour >= 0 AND preferred_hour <= 23),
            preferred_minute INTEGER NOT NULL DEFAULT 0 CHECK (preferred_minute >= 0 AND preferred_minute <= 59),
            timezone_id TEXT NOT NULL DEFAULT 'Asia/Kolkata',
            generation INTEGER NOT NULL DEFAULT 1,
            updated_at_epoch_ms INTEGER NOT NULL
        );

        INSERT INTO reminder_preferences (id, updated_at_epoch_ms) VALUES (1, 0);

        CREATE TABLE reminder_registry (
            logical_key TEXT PRIMARY KEY,
            channel_kind TEXT NOT NULL,
            fire_at_epoch_ms INTEGER NOT NULL,
            generation INTEGER NOT NULL,
            is_scheduled INTEGER NOT NULL DEFAULT 0 CHECK (is_scheduled IN (0, 1)),
            last_error TEXT,
            updated_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_reminder_reg_fire ON reminder_registry (fire_at_epoch_ms);

        CREATE TABLE reminder_deliveries (
            logical_key TEXT PRIMARY KEY,
            delivered_at_epoch_ms INTEGER NOT NULL
        );

        CREATE TABLE budget_alert_state (
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            month_key TEXT NOT NULL CHECK (length(month_key) = 7),
            category TEXT NOT NULL,
            alerted_80 INTEGER NOT NULL DEFAULT 0 CHECK (alerted_80 IN (0, 1)),
            alerted_100 INTEGER NOT NULL DEFAULT 0 CHECK (alerted_100 IN (0, 1)),
            PRIMARY KEY (currency, month_key, category)
        );

        CREATE TABLE reminder_outbox (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            generation INTEGER NOT NULL,
            reason TEXT NOT NULL,
            created_at_epoch_ms INTEGER NOT NULL
        );",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 3 })?;

    record_version(&tx, 3)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 3 })?;
    Ok(())
}
