use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum EntryDirection {
    Gave,
    Got,
}

impl EntryDirection {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Gave => "gave",
            Self::Got => "got",
        }
    }

    pub fn from_db(value: &str) -> Option<Self> {
        match value {
            "gave" => Some(Self::Gave),
            "got" => Some(Self::Got),
            _ => None,
        }
    }

    pub fn opposite(&self) -> Self {
        match self {
            Self::Gave => Self::Got,
            Self::Got => Self::Gave,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SettlementMode {
    NewObligation,
    FifoOldestFirst,
    TargetObligation,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum OverpaymentChoice {
    Reject,
    CreateOppositeObligation,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum BalanceStatus {
    YouWillGet,
    YouWillPay,
    BalancedWithOpenEntries,
    Settled,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum TimelineEntryKind {
    ObligationGave,
    ObligationGot,
    PaymentGave,
    PaymentGot,
    Reversal,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum PeopleFilter {
    All,
    ToCollect,
    ToPay,
    Settled,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PersonRecord {
    pub id: String,
    pub display_name: String,
    pub phone: Option<String>,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
    pub is_archived: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CurrencyTotal {
    pub currency: String,
    pub gross_to_collect_minor: i64,
    pub gross_to_pay_minor: i64,
    pub person_net_to_collect_minor: i64,
    pub person_net_to_pay_minor: i64,
    pub net_minor: i64,
    pub open_receivable_count: u32,
    pub open_payable_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PersonCurrencyBalance {
    pub currency: String,
    pub net_minor: i64,
    pub open_receivable_minor: i64,
    pub open_payable_minor: i64,
    pub open_receivable_count: u32,
    pub open_payable_count: u32,
    pub status: BalanceStatus,
    pub status_label: String,
    pub next_due_date: Option<String>,
    pub is_overdue: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PersonListItem {
    pub person: PersonRecord,
    pub balances: Vec<PersonCurrencyBalance>,
    pub primary_currency: String,
    pub last_activity_date: Option<String>,
    pub last_activity_epoch_ms: i64,
    pub open_entries_count: u32,
    pub has_overdue: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PeopleSnapshot {
    pub revision: u64,
    pub totals: Vec<CurrencyTotal>,
    pub people: Vec<PersonListItem>,
    pub total_people_count: u32,
    pub has_more: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ObligationView {
    pub id: String,
    pub person_id: String,
    pub direction: EntryDirection,
    pub currency: String,
    pub principal_minor: i64,
    pub allocated_minor: i64,
    pub remaining_minor: i64,
    pub effective_date: String,
    pub due_date: Option<String>,
    pub note: Option<String>,
    pub is_opening_balance: bool,
    pub is_overdue: bool,
    pub is_settled: bool,
    pub is_voided: bool,
    pub reminder_mode: String,
    pub reminder_lead_days_csv: String,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AllocationView {
    pub id: String,
    pub payment_id: String,
    pub obligation_id: String,
    pub amount_minor: i64,
    pub is_active: bool,
    pub obligation_effective_date: String,
    pub obligation_note: Option<String>,
    pub obligation_principal_minor: i64,
    pub obligation_lifetime_repaid_minor: i64,
    pub obligation_remaining_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct TimelineItem {
    pub id: String,
    pub entity_type: String,
    pub entity_id: String,
    pub kind: TimelineEntryKind,
    pub direction: EntryDirection,
    pub currency: String,
    pub amount_minor: i64,
    pub remaining_minor: Option<i64>,
    pub lifetime_repaid_minor: Option<i64>,
    pub running_balance_after_minor: i64,
    pub effective_date: String,
    pub due_date: Option<String>,
    pub note: Option<String>,
    pub is_opening_balance: bool,
    pub is_reversed: bool,
    pub is_voided: bool,
    pub is_overdue: bool,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
    pub allocations: Vec<AllocationView>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PersonDetailSnapshot {
    pub revision: u64,
    pub person: PersonRecord,
    pub balances: Vec<PersonCurrencyBalance>,
    pub open_obligations: Vec<ObligationView>,
    pub all_obligations: Vec<ObligationView>,
    pub timeline: Vec<TimelineItem>,
    pub total_timeline_count: u32,
    pub has_more_timeline: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AllocationPreviewLine {
    pub obligation_id: String,
    pub obligation_date: String,
    pub obligation_note: Option<String>,
    pub current_remaining_minor: i64,
    pub allocated_minor: i64,
    pub remaining_after_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SettlementPreview {
    pub person_id: String,
    pub direction: EntryDirection,
    pub currency: String,
    pub requested_amount_minor: i64,
    pub allocated_total_minor: i64,
    pub excess_minor: i64,
    pub current_net_minor: i64,
    pub projected_net_minor: i64,
    pub affected_entries_count: u32,
    pub lines: Vec<AllocationPreviewLine>,
    pub summary_message: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CommandResult {
    pub revision: u64,
    pub operation_id: String,
    pub replayed: bool,
    pub created_entity_id: Option<String>,
    pub created_opposite_obligation_id: Option<String>,
    pub allocated_total_minor: i64,
    pub excess_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CreatePersonCommand {
    pub operation_id: String,
    pub display_name: String,
    pub phone: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordEntryCommand {
    pub operation_id: String,
    pub person_id: String,
    pub direction: EntryDirection,
    pub currency: String,
    pub amount_input: String,
    pub effective_date: String,
    pub due_date: Option<String>,
    pub note: Option<String>,
    pub is_opening_balance: bool,
    pub settlement_mode: SettlementMode,
    pub target_obligation_id: Option<String>,
    pub overpayment_choice: OverpaymentChoice,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CorrectObligationCommand {
    pub operation_id: String,
    pub obligation_id: String,
    pub new_amount_input: String,
    pub new_effective_date: String,
    pub new_due_date: Option<String>,
    pub new_note: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReversePaymentCommand {
    pub operation_id: String,
    pub payment_id: String,
    pub reason: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct VoidObligationCommand {
    pub operation_id: String,
    pub obligation_id: String,
    pub reason: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UpdatePersonCommand {
    pub operation_id: String,
    pub person_id: String,
    pub display_name: String,
    pub phone: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SetPersonArchivedCommand {
    pub operation_id: String,
    pub person_id: String,
    pub is_archived: bool,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SetObligationReminderCommand {
    pub operation_id: String,
    pub obligation_id: String,
    pub reminder_mode: String,
    pub reminder_lead_days_csv: String,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PeopleQuery {
    pub search: Option<String>,
    pub filter: PeopleFilter,
    pub today_date: String,
    pub limit: u32,
    pub offset: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PersonDetailQuery {
    pub person_id: String,
    pub today_date: String,
    pub timeline_limit: u32,
    pub timeline_offset: u32,
}
