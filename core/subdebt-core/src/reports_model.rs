use serde::{Deserialize, Serialize};

use crate::model::{ObligationView, TimelineItem};
use crate::money_model::{AccountSummary, FinancialEventView};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReportRequest {
    pub currency: String,
    pub date_from: String,
    pub date_to: String,
    pub account_id: Option<String>,
    pub category: Option<String>,
    pub person_id: Option<String>,
    pub search: Option<String>,
    pub timezone_id: String,
    pub include_reversed: bool,
    pub kind_filter: Option<crate::money_model::FinancialEventKind>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CategoryBreakdownRow {
    pub category: String,
    pub gross_expense_minor: i64,
    pub refunded_minor: i64,
    pub net_spent_minor: i64,
    pub share_percent: u32,
    pub entry_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct DailySeriesPoint {
    pub date: String,
    pub gross_expense_minor: i64,
    pub refund_minor: i64,
    pub net_spent_minor: i64,
    pub income_minor: i64,
    pub expense_count: u32,
    pub has_records: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ForecastMonthRow {
    pub month_key: String,
    pub known_charges_minor: i64,
    pub conditional_trial_minor: i64,
    pub item_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReportSnapshot {
    pub revision: u64,
    pub currency: String,
    pub date_from: String,
    pub date_to: String,
    pub opening_balance_minor: i64,
    pub closing_balance_minor: i64,
    pub gross_expense_minor: i64,
    pub refunds_minor: i64,
    pub net_spent_minor: i64,
    pub fees_minor: i64,
    pub income_minor: i64,
    pub transfer_principal_net_minor: i64,
    pub adjustments_net_minor: i64,
    pub net_receivables_change_minor: i64,
    pub recorded_surplus_minor: i64,
    pub has_history: bool,
    pub categories: Vec<CategoryBreakdownRow>,
    pub daily_series: Vec<DailySeriesPoint>,
    pub events: Vec<FinancialEventView>,
    pub forecast_12m: Vec<ForecastMonthRow>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct DailyDiarySnapshot {
    pub revision: u64,
    pub date: String,
    pub currency: String,
    pub gross_expense_minor: i64,
    pub refunds_minor: i64,
    pub net_spent_minor: i64,
    pub expense_count: u32,
    pub has_records: bool,
    pub entries: Vec<FinancialEventView>,
    pub categories: Vec<CategoryBreakdownRow>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PersonStatementSnapshot {
    pub revision: u64,
    pub person_id: String,
    pub display_name: String,
    pub currency: String,
    pub date_from: String,
    pub date_to: String,
    pub opening_net_minor: i64,
    pub closing_net_minor: i64,
    pub open_receivable_minor: i64,
    pub open_payable_minor: i64,
    pub timeline: Vec<TimelineItem>,
    pub open_obligations: Vec<ObligationView>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountStatementSnapshot {
    pub revision: u64,
    pub account: AccountSummary,
    pub date_from: String,
    pub date_to: String,
    pub opening_balance_minor: i64,
    pub closing_balance_minor: i64,
    pub deposits_minor: i64,
    pub withdrawals_minor: i64,
    pub fees_minor: i64,
    pub adjustments_minor: i64,
    pub events: Vec<FinancialEventView>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReceiptAttachmentRecord {
    pub id: String,
    pub event_id: String,
    pub relative_path: String,
    pub mime_type: String,
    pub byte_size: u64,
    pub display_name: String,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ManualFxRateRecord {
    pub base_currency: String,
    pub quote_currency: String,
    pub rate_scaled: i64,
    pub as_of_date: String,
    pub note: Option<String>,
    pub updated_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ReportPresetRecord {
    pub id: String,
    pub name: String,
    pub config_json: String,
    pub updated_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct EmiResult {
    pub monthly_emi_minor: i64,
    pub total_payment_minor: i64,
    pub total_interest_minor: i64,
    pub final_installment_minor: i64,
    pub months: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct PayoffResult {
    pub months_to_payoff: u32,
    pub total_paid_minor: i64,
    pub total_interest_minor: i64,
    pub final_payment_minor: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CsvImportRowInput {
    pub row_key: String,
    pub effective_date: String,
    pub kind: String,
    pub currency: String,
    pub amount_input: String,
    pub category: String,
    pub note: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CsvImportBatchRequest {
    pub batch_id: String,
    pub source_name: String,
    pub account_id: String,
    pub currency: String,
    pub rows: Vec<CsvImportRowInput>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CsvImportBatchResult {
    pub batch_id: String,
    pub imported_count: u32,
    pub skipped_count: u32,
    pub failed_count: u32,
    pub errors: Vec<String>,
    pub net_total_minor: i64,
}
