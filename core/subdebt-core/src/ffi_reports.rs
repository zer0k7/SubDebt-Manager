use std::sync::Mutex;

use crate::error::LedgerError;
use crate::reports_model::{
    AccountStatementSnapshot, CsvImportBatchRequest, CsvImportBatchResult, DailyDiarySnapshot,
    EmiResult, ManualFxRateRecord, PayoffResult, PersonStatementSnapshot, ReceiptAttachmentRecord,
    ReportPresetRecord, ReportRequest, ReportSnapshot,
};
use crate::store::LedgerStore;
use crate::tools_engine::{compute_emi, compute_payoff, convert_with_manual_fx};

fn lock_mut<'a>(
    store: &'a Mutex<LedgerStore>,
) -> Result<std::sync::MutexGuard<'a, LedgerStore>, LedgerError> {
    store.lock().map_err(|_| LedgerError::InternalError)
}

pub(crate) fn query_report(
    store: &Mutex<LedgerStore>,
    req: ReportRequest,
) -> Result<ReportSnapshot, LedgerError> {
    lock_mut(store)?.query_report(&req)
}

pub(crate) fn query_daily_diary(
    store: &Mutex<LedgerStore>,
    currency: String,
    date: String,
    tz_id: String,
) -> Result<DailyDiarySnapshot, LedgerError> {
    lock_mut(store)?.query_daily_diary(&currency, &date, &tz_id)
}

pub(crate) fn query_person_statement(
    store: &Mutex<LedgerStore>,
    person_id: String,
    currency: String,
    date_from: String,
    date_to: String,
) -> Result<PersonStatementSnapshot, LedgerError> {
    lock_mut(store)?.query_person_statement(&person_id, &currency, &date_from, &date_to)
}

pub(crate) fn query_account_statement(
    store: &Mutex<LedgerStore>,
    account_id: String,
    date_from: String,
    date_to: String,
) -> Result<AccountStatementSnapshot, LedgerError> {
    lock_mut(store)?.query_account_statement(&account_id, &date_from, &date_to)
}

pub(crate) fn add_receipt_attachment(
    store: &Mutex<LedgerStore>,
    event_id: String,
    relative_path: String,
    mime_type: String,
    byte_size: u64,
    display_name: String,
    ts: i64,
) -> Result<ReceiptAttachmentRecord, LedgerError> {
    lock_mut(store)?.add_receipt_attachment(
        &event_id,
        &relative_path,
        &mime_type,
        byte_size,
        &display_name,
        ts,
    )
}

pub(crate) fn list_receipt_attachments(
    store: &Mutex<LedgerStore>,
    event_id: String,
) -> Result<Vec<ReceiptAttachmentRecord>, LedgerError> {
    lock_mut(store)?.list_receipt_attachments(&event_id)
}

pub(crate) fn delete_receipt_attachment(
    store: &Mutex<LedgerStore>,
    attachment_id: String,
) -> Result<(), LedgerError> {
    lock_mut(store)?.delete_receipt_attachment(&attachment_id)
}

pub(crate) fn upsert_manual_fx_rate(
    store: &Mutex<LedgerStore>,
    rec: ManualFxRateRecord,
) -> Result<(), LedgerError> {
    lock_mut(store)?.upsert_manual_fx_rate(&rec)
}

pub(crate) fn list_manual_fx_rates(
    store: &Mutex<LedgerStore>,
) -> Result<Vec<ManualFxRateRecord>, LedgerError> {
    lock_mut(store)?.list_manual_fx_rates()
}

pub(crate) fn save_report_preset(
    store: &Mutex<LedgerStore>,
    name: String,
    config_json: String,
    ts: i64,
) -> Result<ReportPresetRecord, LedgerError> {
    lock_mut(store)?.save_report_preset(&name, &config_json, ts)
}

pub(crate) fn list_report_presets(
    store: &Mutex<LedgerStore>,
) -> Result<Vec<ReportPresetRecord>, LedgerError> {
    lock_mut(store)?.list_report_presets()
}

pub(crate) fn export_report_csv(
    store: &Mutex<LedgerStore>,
    req: ReportRequest,
    mask_names: bool,
) -> Result<String, LedgerError> {
    lock_mut(store)?.export_report_csv(&req, mask_names)
}

pub(crate) fn import_csv_batch(
    store: &Mutex<LedgerStore>,
    req: CsvImportBatchRequest,
) -> Result<CsvImportBatchResult, LedgerError> {
    lock_mut(store)?.import_csv_batch(&req)
}

pub(crate) fn calc_emi(
    principal_minor: i64,
    annual_rate_bps: u32,
    months: u32,
) -> Result<EmiResult, LedgerError> {
    compute_emi(principal_minor, annual_rate_bps, months)
}

pub(crate) fn calc_payoff(
    principal_minor: i64,
    annual_rate_bps: u32,
    monthly_payment_minor: i64,
) -> Result<PayoffResult, LedgerError> {
    compute_payoff(principal_minor, annual_rate_bps, monthly_payment_minor)
}

pub(crate) fn calc_fx(amount_minor: i64, rate_scaled: i64) -> Result<i64, LedgerError> {
    convert_with_manual_fx(amount_minor, rate_scaled)
}
