use std::sync::Mutex;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money_model::{
    AccountPassbookQuery, AccountPassbookSnapshot, AccountsSnapshot, ActivityQuery,
    ActivitySnapshot, ClearBudgetCommand, CreateAccountCommand, OverviewSnapshot,
    RecordAdjustmentCommand, RecordExpenseCommand, RecordIncomeCommand,
    RecordLinkedPersonEntryCommand, RecordRefundCommand, RecordSharedBillCommand,
    RecordTransferCommand, ReverseFinancialEventCommand, SetAccountArchivedCommand,
    SetBudgetCommand, StartupInfo, UpdateAccountCommand,
};
use crate::store::LedgerStore;

fn lock_mut<'a>(
    store: &'a Mutex<LedgerStore>,
) -> Result<std::sync::MutexGuard<'a, LedgerStore>, LedgerError> {
    store.lock().map_err(|_| LedgerError::InternalError)
}

pub(crate) fn startup_info(store: &Mutex<LedgerStore>) -> Result<StartupInfo, LedgerError> {
    lock_mut(store)?.startup_info()
}

pub(crate) fn create_account(
    store: &Mutex<LedgerStore>,
    cmd: CreateAccountCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.create_account(&cmd)
}

pub(crate) fn update_account(
    store: &Mutex<LedgerStore>,
    cmd: UpdateAccountCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.update_account(&cmd)
}

pub(crate) fn set_account_archived(
    store: &Mutex<LedgerStore>,
    cmd: SetAccountArchivedCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.set_account_archived(&cmd)
}

pub(crate) fn record_linked_person_entry(
    store: &Mutex<LedgerStore>,
    cmd: RecordLinkedPersonEntryCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_linked_person_entry(&cmd)
}

pub(crate) fn record_income(
    store: &Mutex<LedgerStore>,
    cmd: RecordIncomeCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_income(&cmd)
}

pub(crate) fn record_expense(
    store: &Mutex<LedgerStore>,
    cmd: RecordExpenseCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_expense(&cmd)
}

pub(crate) fn record_transfer(
    store: &Mutex<LedgerStore>,
    cmd: RecordTransferCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_transfer(&cmd)
}

pub(crate) fn record_adjustment(
    store: &Mutex<LedgerStore>,
    cmd: RecordAdjustmentCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_adjustment(&cmd)
}

pub(crate) fn record_shared_bill(
    store: &Mutex<LedgerStore>,
    cmd: RecordSharedBillCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_shared_bill(&cmd)
}

pub(crate) fn record_refund(
    store: &Mutex<LedgerStore>,
    cmd: RecordRefundCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.record_refund(&cmd)
}

pub(crate) fn reverse_financial_event(
    store: &Mutex<LedgerStore>,
    cmd: ReverseFinancialEventCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.reverse_financial_event(&cmd)
}

pub(crate) fn set_budget(
    store: &Mutex<LedgerStore>,
    cmd: SetBudgetCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.set_budget(&cmd)
}

pub(crate) fn clear_budget(
    store: &Mutex<LedgerStore>,
    cmd: ClearBudgetCommand,
) -> Result<CommandResult, LedgerError> {
    lock_mut(store)?.clear_budget(&cmd)
}

pub(crate) fn query_accounts(store: &Mutex<LedgerStore>) -> Result<AccountsSnapshot, LedgerError> {
    lock_mut(store)?.query_accounts()
}

pub(crate) fn query_account_passbook(
    store: &Mutex<LedgerStore>,
    query: AccountPassbookQuery,
) -> Result<AccountPassbookSnapshot, LedgerError> {
    lock_mut(store)?.query_account_passbook(&query)
}

pub(crate) fn query_activity(
    store: &Mutex<LedgerStore>,
    query: ActivityQuery,
) -> Result<ActivitySnapshot, LedgerError> {
    lock_mut(store)?.query_activity(&query)
}

pub(crate) fn query_overview(
    store: &Mutex<LedgerStore>,
    currency: String,
    month_key: String,
    today_date: String,
) -> Result<OverviewSnapshot, LedgerError> {
    lock_mut(store)?.query_overview(&currency, &month_key, &today_date)
}
