use serde::{Deserialize, Serialize};

use crate::model::CurrencyTotal;

pub use crate::money_commands::*;

pub const MONTHLY_BUDGET_SENTINEL: &str = "__MONTHLY__";

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum AccountType {
    Bank,
    Cash,
    Wallet,
    Savings,
}

impl AccountType {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::Bank => "bank",
            Self::Cash => "cash",
            Self::Wallet => "wallet",
            Self::Savings => "savings",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "bank" => Some(Self::Bank),
            "cash" => Some(Self::Cash),
            "wallet" => Some(Self::Wallet),
            "savings" => Some(Self::Savings),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum FinancialEventKind {
    OpeningBalance,
    Income,
    Expense,
    Transfer,
    Refund,
    SharedBill,
    Adjustment,
    PersonLink,
}

impl FinancialEventKind {
    pub fn as_str(&self) -> &'static str {
        match self {
            Self::OpeningBalance => "opening_balance",
            Self::Income => "income",
            Self::Expense => "expense",
            Self::Transfer => "transfer",
            Self::Refund => "refund",
            Self::SharedBill => "shared_bill",
            Self::Adjustment => "adjustment",
            Self::PersonLink => "person_link",
        }
    }

    pub fn from_db(raw: &str) -> Option<Self> {
        match raw {
            "opening_balance" => Some(Self::OpeningBalance),
            "income" => Some(Self::Income),
            "expense" => Some(Self::Expense),
            "transfer" => Some(Self::Transfer),
            "refund" => Some(Self::Refund),
            "shared_bill" => Some(Self::SharedBill),
            "adjustment" => Some(Self::Adjustment),
            "person_link" => Some(Self::PersonLink),
            _ => None,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum AdjustmentDirection {
    Increase,
    Decrease,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct StartupInfo {
    pub schema_version: i64,
    pub revision: u64,
    pub has_existing_data: bool,
    pub people_count: u32,
    pub accounts_count: u32,
    pub events_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountSummary {
    pub id: String,
    pub name: String,
    pub account_type: AccountType,
    pub currency: String,
    pub masked_identifier: Option<String>,
    pub opening_balance_minor: i64,
    pub current_balance_minor: i64,
    pub total_inflow_minor: i64,
    pub total_outflow_minor: i64,
    pub is_archived: bool,
    pub allow_overdraft: bool,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountsSnapshot {
    pub imported_categories: Vec<String>,
    pub imported_preferences: Option<String>,
    pub revision: u64,
    pub accounts: Vec<AccountSummary>,
    pub totals_by_currency: Vec<AccountCurrencyTotal>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountCurrencyTotal {
    pub currency: String,
    pub total_balance_minor: i64,
    pub active_accounts_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CategorySplitView {
    pub category: String,
    pub amount_minor: i64,
    pub is_user_share: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RefundableCategoryBalance {
    pub category: String,
    pub original_minor: i64,
    pub refunded_minor: i64,
    pub refundable_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SharedParticipantView {
    pub person_id: String,
    pub person_name: String,
    pub obligation_id: String,
    pub amount_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct FinancialEventView {
    pub merchant: Option<String>,
    pub payment_method: Option<String>,
    pub local_time: Option<String>,
    pub id: String,
    pub kind: FinancialEventKind,
    pub currency: String,
    pub gross_amount_minor: i64,
    pub fee_minor: i64,
    pub user_share_minor: i64,
    pub refunded_minor: i64,
    pub refundable_minor: i64,
    pub effective_date: String,
    pub category: Option<String>,
    pub note: Option<String>,
    pub primary_account_id: Option<String>,
    pub primary_account_name: Option<String>,
    pub target_account_id: Option<String>,
    pub target_account_name: Option<String>,
    pub account_delta_minor: Option<i64>,
    pub running_balance_after_minor: Option<i64>,
    pub related_event_id: Option<String>,
    pub person_obligation_id: Option<String>,
    pub person_payment_id: Option<String>,
    pub splits: Vec<CategorySplitView>,
    pub refundable_categories: Vec<RefundableCategoryBalance>,
    pub participants: Vec<SharedParticipantView>,
    pub is_reversed: bool,
    pub created_at_epoch_ms: i64,
    pub sort_order: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountPassbookSnapshot {
    pub revision: u64,
    pub account: AccountSummary,
    pub events: Vec<FinancialEventView>,
    pub total_events_count: u32,
    pub has_more: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BudgetStatus {
    pub currency: String,
    pub month_key: String,
    pub category: String,
    pub is_monthly_overall: bool,
    pub is_configured: bool,
    pub cap_minor: i64,
    pub net_spent_minor: i64,
    pub remaining_minor: i64,
    pub over_by_minor: i64,
    pub percent_used: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ActivitySnapshot {
    pub revision: u64,
    pub month_key: String,
    pub currency: String,
    pub net_spent_minor: i64,
    pub income_minor: i64,
    pub has_spending_history: bool,
    pub monthly_budget: BudgetStatus,
    pub category_budgets: Vec<BudgetStatus>,
    pub events: Vec<FinancialEventView>,
    pub total_events_count: u32,
    pub has_more: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct OverviewSnapshot {
    pub revision: u64,
    pub month_key: String,
    pub currency: String,
    pub total_funds_minor: i64,
    pub active_accounts_count: u32,
    pub month_net_spent_minor: i64,
    pub month_income_minor: i64,
    pub has_spending_history: bool,
    pub monthly_budget: BudgetStatus,
    pub ledger_totals: Vec<CurrencyTotal>,
    pub recent_events: Vec<FinancialEventView>,
    pub accounts_preview: Vec<AccountSummary>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct EvenSplitPreview {
    pub currency: String,
    pub total_minor: i64,
    pub share_count: u32,
    pub shares_minor: Vec<i64>,
    pub has_remainder: bool,
    pub summary_message: String,
}

#[derive(Clone, Debug, Default, Serialize, Deserialize, PartialEq, Eq, uniffi::Record)]
pub struct ExpenseDetails {
    pub unlinked: bool,
    pub editing_id: Option<String>,
    pub historical_source: Option<String>,
    pub merchant: Option<String>,
    pub payment_method: Option<String>,
    pub local_time: Option<String>,
    pub receipt_path: Option<String>,
    pub receipt_mime: Option<String>,
    pub receipt_size: i64,
}
