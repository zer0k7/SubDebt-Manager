use serde::{Deserialize, Serialize};

use crate::model::{EntryDirection, OverpaymentChoice, SettlementMode};
use crate::money_model::{AccountType, AdjustmentDirection, FinancialEventKind};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CategorySplitInput {
    pub category: String,
    pub amount_input: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SharedParticipantInput {
    pub person_id: String,
    pub amount_input: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CreateAccountCommand {
    pub operation_id: String,
    pub name: String,
    pub account_type: AccountType,
    pub currency: String,
    pub masked_identifier: Option<String>,
    pub opening_balance_input: String,
    pub effective_date: String,
    pub allow_overdraft: bool,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UpdateAccountCommand {
    pub operation_id: String,
    pub account_id: String,
    pub new_name: String,
    pub new_masked_identifier: Option<String>,
    pub allow_overdraft: bool,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SetAccountArchivedCommand {
    pub operation_id: String,
    pub account_id: String,
    pub is_archived: bool,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordIncomeCommand {
    pub operation_id: String,
    pub account_id: String,
    pub currency: String,
    pub amount_input: String,
    pub effective_date: String,
    pub category: String,
    pub note: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordExpenseCommand {
    pub operation_id: String,
    pub account_id: String,
    pub currency: String,
    pub amount_input: String,
    pub effective_date: String,
    pub category: String,
    pub note: Option<String>,
    pub splits: Vec<CategorySplitInput>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordTransferCommand {
    pub operation_id: String,
    pub from_account_id: String,
    pub to_account_id: String,
    pub currency: String,
    pub amount_input: String,
    pub fee_input: Option<String>,
    pub effective_date: String,
    pub note: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordAdjustmentCommand {
    pub operation_id: String,
    pub account_id: String,
    pub currency: String,
    pub direction: AdjustmentDirection,
    pub amount_input: String,
    pub effective_date: String,
    pub note: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordSharedBillCommand {
    pub operation_id: String,
    pub payer_account_id: String,
    pub currency: String,
    pub total_amount_input: String,
    pub user_share_input: String,
    pub effective_date: String,
    pub category: String,
    pub note: Option<String>,
    pub participants: Vec<SharedParticipantInput>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordRefundCommand {
    pub operation_id: String,
    pub original_event_id: String,
    pub target_account_id: String,
    pub amount_input: String,
    pub effective_date: String,
    pub note: Option<String>,
    pub category_allocations: Vec<CategorySplitInput>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct RecordLinkedPersonEntryCommand {
    pub operation_id: String,
    pub person_id: String,
    pub account_id: Option<String>,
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
pub struct ReverseFinancialEventCommand {
    pub operation_id: String,
    pub event_id: String,
    pub reason: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SetBudgetCommand {
    pub operation_id: String,
    pub currency: String,
    pub month_key: String,
    pub category: Option<String>,
    pub cap_input: String,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ClearBudgetCommand {
    pub operation_id: String,
    pub currency: String,
    pub month_key: String,
    pub category: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AccountPassbookQuery {
    pub account_id: String,
    pub search: Option<String>,
    pub limit: u32,
    pub offset: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ActivityQuery {
    pub currency: String,
    pub month_key: String,
    pub search: Option<String>,
    pub account_id: Option<String>,
    pub category: Option<String>,
    pub kind_filter: Option<FinancialEventKind>,
    pub date_from: Option<String>,
    pub date_to: Option<String>,
    pub include_reversed: bool,
    pub limit: u32,
    pub offset: u32,
}
