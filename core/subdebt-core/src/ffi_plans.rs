use std::sync::Mutex;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::plans_model::{
    CreatePlanCommand, LinkExpenseToOccurrenceCommand, PlanDetailSnapshot, PlanLifecycleCommand,
    PlansSnapshot, RecordPlanPaymentCommand, SkipOccurrenceCommand, UnlinkPlanExpenseCommand,
    UpdatePlanCommand, UpdatePlanMetaCommand,
};
use crate::reminders_model::{
    DeliveryEligibility, ReminderPlanSnapshot, ReminderPreferences, ReminderRegistryEntry,
    UpdateReminderPreferencesCommand,
};
use crate::store::LedgerStore;

fn lock_mut<'a>(
    store: &'a Mutex<LedgerStore>,
) -> Result<std::sync::MutexGuard<'a, LedgerStore>, LedgerError> {
    store.lock().map_err(|_| LedgerError::InternalError)
}

pub(crate) fn create_plan(
    store: &Mutex<LedgerStore>,
    cmd: CreatePlanCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.create_plan(&cmd)
}

pub(crate) fn update_plan(
    store: &Mutex<LedgerStore>,
    cmd: UpdatePlanCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.update_plan(&cmd)
}

pub(crate) fn update_plan_meta(
    store: &Mutex<LedgerStore>,
    cmd: UpdatePlanMetaCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.update_plan_meta(&cmd)
}

pub(crate) fn set_plan_status(
    store: &Mutex<LedgerStore>,
    cmd: PlanLifecycleCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.set_plan_status(&cmd)
}

pub(crate) fn skip_plan_occurrence(
    store: &Mutex<LedgerStore>,
    cmd: SkipOccurrenceCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.skip_plan_occurrence(&cmd)
}

pub(crate) fn record_plan_payment(
    store: &Mutex<LedgerStore>,
    cmd: RecordPlanPaymentCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_plan_payment(&cmd)
}

pub(crate) fn link_expense_to_occurrence(
    store: &Mutex<LedgerStore>,
    cmd: LinkExpenseToOccurrenceCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.link_expense_to_occurrence(&cmd)
}

pub(crate) fn unlink_plan_expense(
    store: &Mutex<LedgerStore>,
    cmd: UnlinkPlanExpenseCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.unlink_plan_expense(&cmd)
}

pub(crate) fn query_plans(
    store: &Mutex<LedgerStore>,
    today_date: String,
) -> Result<PlansSnapshot, LedgerError> {
    lock_mut(store)?.query_plans(&today_date)
}

pub(crate) fn query_plan_detail(
    store: &Mutex<LedgerStore>,
    plan_id: String,
    today_date: String,
) -> Result<PlanDetailSnapshot, LedgerError> {
    lock_mut(store)?.query_plan_detail(&plan_id, &today_date)
}

pub(crate) fn get_reminder_preferences(
    store: &Mutex<LedgerStore>,
) -> Result<ReminderPreferences, LedgerError> {
    lock_mut(store)?.get_reminder_preferences()
}

pub(crate) fn update_reminder_preferences(
    store: &Mutex<LedgerStore>,
    cmd: UpdateReminderPreferencesCommand,
) -> Result<ReminderPreferences, LedgerError> {
    lock_mut(store)?.update_reminder_preferences(&cmd)
}

pub(crate) fn plan_reminders(
    store: &Mutex<LedgerStore>,
    now_epoch_ms: i64,
    today_date: String,
    tz_override: Option<String>,
) -> Result<ReminderPlanSnapshot, LedgerError> {
    lock_mut(store)?.plan_reminders(now_epoch_ms, &today_date, tz_override.as_deref())
}

pub(crate) fn replace_reminder_registry(
    store: &Mutex<LedgerStore>,
    entries: Vec<ReminderRegistryEntry>,
    updated_at_epoch_ms: i64,
) -> Result<(), LedgerError> {
    lock_mut(store)?.replace_reminder_registry(&entries, updated_at_epoch_ms)
}

pub(crate) fn mark_reminder_delivered(
    store: &Mutex<LedgerStore>,
    logical_key: String,
    delivered_at_epoch_ms: i64,
) -> Result<(), LedgerError> {
    lock_mut(store)?.mark_reminder_delivered(&logical_key, delivered_at_epoch_ms)
}

pub(crate) fn check_delivery_eligibility(
    store: &Mutex<LedgerStore>,
    logical_key: String,
    expected_generation: u64,
    now_epoch_ms: i64,
    today_date: String,
    tz_override: Option<String>,
) -> Result<DeliveryEligibility, LedgerError> {
    lock_mut(store)?.check_delivery_eligibility(
        &logical_key,
        expected_generation,
        now_epoch_ms,
        &today_date,
        tz_override.as_deref(),
    )
}

pub(crate) fn consume_budget_alert(
    store: &Mutex<LedgerStore>,
    currency: String,
    month_key: String,
    category: String,
    stage: u32,
) -> Result<(), LedgerError> {
    lock_mut(store)?.consume_budget_alert(&currency, &month_key, &category, stage)
}
