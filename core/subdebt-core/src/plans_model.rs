use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum PlanKind {
    Subscription,
    Bill,
    Recharge,
    Trial,
}

impl PlanKind {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Subscription => "subscription",
            Self::Bill => "bill",
            Self::Recharge => "recharge",
            Self::Trial => "trial",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "subscription" => Some(Self::Subscription),
            "bill" => Some(Self::Bill),
            "recharge" => Some(Self::Recharge),
            "trial" => Some(Self::Trial),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum PlanScheduleKind {
    OneOff,
    Weekly,
    Monthly,
    Yearly,
    CustomDays,
}

impl PlanScheduleKind {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::OneOff => "one_off",
            Self::Weekly => "weekly",
            Self::Monthly => "monthly",
            Self::Yearly => "yearly",
            Self::CustomDays => "custom_days",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "one_off" => Some(Self::OneOff),
            "weekly" => Some(Self::Weekly),
            "monthly" => Some(Self::Monthly),
            "yearly" => Some(Self::Yearly),
            "custom_days" => Some(Self::CustomDays),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum PlanStatus {
    Active,
    Paused,
    Ended,
    Archived,
}

impl PlanStatus {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Active => "active",
            Self::Paused => "paused",
            Self::Ended => "ended",
            Self::Archived => "archived",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "active" => Some(Self::Active),
            "paused" => Some(Self::Paused),
            "ended" => Some(Self::Ended),
            "archived" => Some(Self::Archived),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum OccurrenceStatus {
    Open,
    Partial,
    Paid,
    Skipped,
    Cancelled,
}

impl OccurrenceStatus {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Open => "open",
            Self::Partial => "partial",
            Self::Paid => "paid",
            Self::Skipped => "skipped",
            Self::Cancelled => "cancelled",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "open" => Some(Self::Open),
            "partial" => Some(Self::Partial),
            "paid" => Some(Self::Paid),
            "skipped" => Some(Self::Skipped),
            "cancelled" => Some(Self::Cancelled),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum ItemReminderMode {
    Default,
    Off,
    SameDay,
    Advance,
    Both,
    Custom,
}

impl ItemReminderMode {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Default => "default",
            Self::Off => "off",
            Self::SameDay => "same_day",
            Self::Advance => "advance",
            Self::Both => "both",
            Self::Custom => "custom",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "default" => Some(Self::Default),
            "off" => Some(Self::Off),
            "same_day" => Some(Self::SameDay),
            "advance" => Some(Self::Advance),
            "both" => Some(Self::Both),
            "custom" => Some(Self::Custom),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlanRecord {
    pub id: String,
    pub name: String,
    pub kind: PlanKind,
    pub schedule_kind: PlanScheduleKind,
    pub custom_interval_days: Option<u32>,
    pub anchor_day: Option<u32>,
    pub currency: String,
    pub amount_minor: i64,
    pub my_share_minor: i64,
    pub is_shared: bool,
    pub payer_mode: String,
    pub auto_renew_expected: bool,
    pub is_trial: bool,
    pub trial_end_date: Option<String>,
    pub cutoff_local_time: Option<String>,
    pub next_due_date: String,
    pub account_id: Option<String>,
    pub category: String,
    pub note: Option<String>,
    pub status: PlanStatus,
    pub reminder_mode: ItemReminderMode,
    pub reminder_lead_days: Vec<u32>,
    pub remaining_due_minor: i64,
    pub active_occurrence_id: Option<String>,
    pub is_overdue: bool,
    pub is_due_today: bool,
    pub brand_id: Option<String>,
    pub payment_method: Option<String>,
    pub cancel_url: Option<String>,
    pub auto_record: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlanOccurrenceView {
    pub id: String,
    pub plan_id: String,
    pub due_date: String,
    pub period_start_date: Option<String>,
    pub period_end_date: Option<String>,
    pub expected_amount_minor: i64,
    pub paid_minor: i64,
    pub remaining_minor: i64,
    pub status: OccurrenceStatus,
    pub is_trial_event: bool,
    pub linked_event_ids: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlansCurrencyMetrics {
    pub currency: String,
    pub paid_monthly_equivalent_minor: i64,
    pub conditional_trial_total_minor: i64,
    pub due_today_minor: i64,
    pub overdue_minor: i64,
    pub upcoming_30d_minor: i64,
    pub active_paid_count: u32,
    pub active_trial_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlansSnapshot {
    pub revision: u64,
    pub metrics: Vec<PlansCurrencyMetrics>,
    pub overdue: Vec<PlanRecord>,
    pub due_today: Vec<PlanRecord>,
    pub upcoming: Vec<PlanRecord>,
    pub inactive: Vec<PlanRecord>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlanDetailSnapshot {
    pub revision: u64,
    pub plan: PlanRecord,
    pub occurrences: Vec<PlanOccurrenceView>,
    pub lifecycle_actions: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CreatePlanCommand {
    pub operation_id: String,
    pub name: String,
    pub kind: PlanKind,
    pub schedule_kind: PlanScheduleKind,
    pub custom_interval_days: Option<u32>,
    pub currency: String,
    pub amount_input: String,
    pub my_share_input: Option<String>,
    pub is_shared: bool,
    pub payer_mode: String,
    pub auto_renew_expected: bool,
    pub is_trial: bool,
    pub trial_end_date: Option<String>,
    pub cutoff_local_time: Option<String>,
    pub first_due_date: String,
    pub account_id: Option<String>,
    pub category: String,
    pub note: Option<String>,
    pub reminder_mode: ItemReminderMode,
    pub reminder_lead_days: Vec<u32>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UpdatePlanCommand {
    pub operation_id: String,
    pub plan_id: String,
    pub name: String,
    pub amount_input: String,
    pub my_share_input: Option<String>,
    pub next_due_date: String,
    pub cutoff_local_time: Option<String>,
    pub account_id: Option<String>,
    pub category: String,
    pub note: Option<String>,
    pub reminder_mode: ItemReminderMode,
    pub reminder_lead_days: Vec<u32>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UpdatePlanMetaCommand {
    pub operation_id: String,
    pub plan_id: String,
    pub brand_id: Option<String>,
    pub payment_method: Option<String>,
    pub cancel_url: Option<String>,
    pub auto_record: bool,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PlanLifecycleCommand {
    pub operation_id: String,
    pub plan_id: String,
    pub new_status: PlanStatus,
    pub detail: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SkipOccurrenceCommand {
    pub operation_id: String,
    pub occurrence_id: String,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordPlanPaymentCommand {
    pub operation_id: String,
    pub occurrence_id: String,
    pub account_id: String,
    pub amount_input: String,
    pub effective_date: String,
    pub note: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LinkExpenseToOccurrenceCommand {
    pub operation_id: String,
    pub occurrence_id: String,
    pub event_id: String,
    pub amount_input: String,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UnlinkPlanExpenseCommand {
    pub operation_id: String,
    pub occurrence_id: String,
    pub event_id: String,
    pub created_at_epoch_ms: i64,
}
