use serde::{Deserialize, Serialize};

#[derive(
    Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize, uniffi::Enum,
)]
pub enum ReminderChannel {
    BillsRecharges,
    SubscriptionsTrials,
    DebtsIOwe,
    CreditsOwedToMe,
    Budgets,
}

impl ReminderChannel {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::BillsRecharges => "bills_recharges",
            Self::SubscriptionsTrials => "subscriptions_trials",
            Self::DebtsIOwe => "debts_i_owe",
            Self::CreditsOwedToMe => "credits_owed_to_me",
            Self::Budgets => "budgets",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "bills_recharges" => Some(Self::BillsRecharges),
            "subscriptions_trials" => Some(Self::SubscriptionsTrials),
            "debts_i_owe" => Some(Self::DebtsIOwe),
            "credits_owed_to_me" => Some(Self::CreditsOwedToMe),
            "budgets" => Some(Self::Budgets),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReminderPreferences {
    pub master_enabled: bool,
    pub bills_recharges_enabled: bool,
    pub subscriptions_trials_enabled: bool,
    pub debts_i_owe_enabled: bool,
    pub credits_owed_to_me_enabled: bool,
    pub monthly_budget_enabled: bool,
    pub category_budget_enabled: bool,
    pub preferred_hour: u32,
    pub preferred_minute: u32,
    pub timezone_id: String,
    pub generation: u64,
    pub updated_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UpdateReminderPreferencesCommand {
    pub master_enabled: bool,
    pub bills_recharges_enabled: bool,
    pub subscriptions_trials_enabled: bool,
    pub debts_i_owe_enabled: bool,
    pub credits_owed_to_me_enabled: bool,
    pub monthly_budget_enabled: bool,
    pub category_budget_enabled: bool,
    pub preferred_hour: u32,
    pub preferred_minute: u32,
    pub timezone_id: String,
    pub updated_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlannedReminder {
    pub logical_key: String,
    pub channel: ReminderChannel,
    pub fire_at_epoch_ms: i64,
    pub fire_date: String,
    pub due_date: String,
    pub item_id: String,
    pub occurrence_id: Option<String>,
    pub stage: String,
    pub title: String,
    pub private_body: String,
    pub amount_minor: i64,
    pub currency: String,
    pub generation: u64,
    pub route_kind: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct GroupedAlarmSlot {
    pub slot_key: String,
    pub channel: ReminderChannel,
    pub fire_at_epoch_ms: i64,
    pub generation: u64,
    pub item_count: u32,
    pub logical_keys: Vec<String>,
    pub summary_title: String,
    pub summary_private_body: String,
    pub primary_route_kind: String,
    pub primary_item_id: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReminderRegistryEntry {
    pub logical_key: String,
    pub channel: ReminderChannel,
    pub fire_at_epoch_ms: i64,
    pub generation: u64,
    pub is_scheduled: bool,
    pub last_error: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PendingBudgetAlert {
    pub logical_key: String,
    pub currency: String,
    pub month_key: String,
    pub category: String,
    pub is_monthly_overall: bool,
    pub stage: u32,
    pub percent_used: u32,
    pub net_spent_minor: i64,
    pub cap_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReminderPlanSnapshot {
    pub revision: u64,
    pub generation: u64,
    pub preferences: ReminderPreferences,
    pub items: Vec<PlannedReminder>,
    pub grouped_slots: Vec<GroupedAlarmSlot>,
    pub registry: Vec<ReminderRegistryEntry>,
    pub pending_budget_alerts: Vec<PendingBudgetAlert>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct DeliveryEligibility {
    pub allowed: bool,
    pub reason: String,
    pub current_generation: u64,
    pub item: Option<PlannedReminder>,
    pub active_group_count: u32,
}
