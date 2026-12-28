use crate::error::LedgerError;
use crate::money_model::EvenSplitPreview;
use crate::reports_model::{EmiResult, PayoffResult};
use crate::security_model::LegacyImportPreview;
use crate::{ffi_reports, ffi_security, money, money_engine};

#[uniffi::export]
pub fn preview_legacy_expo_backup(raw_json: String) -> Result<LegacyImportPreview, LedgerError> {
    ffi_security::preview_legacy_expo(raw_json)
}

#[uniffi::export]
pub fn calculate_emi(
    principal_minor: i64,
    annual_rate_bps: u32,
    months: u32,
) -> Result<EmiResult, LedgerError> {
    ffi_reports::calc_emi(principal_minor, annual_rate_bps, months)
}

#[uniffi::export]
pub fn calculate_payoff(
    principal_minor: i64,
    annual_rate_bps: u32,
    monthly_payment_minor: i64,
) -> Result<PayoffResult, LedgerError> {
    ffi_reports::calc_payoff(principal_minor, annual_rate_bps, monthly_payment_minor)
}

#[uniffi::export]
pub fn convert_manual_fx(amount_minor: i64, rate_scaled: i64) -> Result<i64, LedgerError> {
    ffi_reports::calc_fx(amount_minor, rate_scaled)
}

#[uniffi::export]
pub fn format_money_minor(amount_minor: i64, currency: String) -> String {
    money::format_minor(amount_minor, &currency)
}

#[uniffi::export]
pub fn parse_money_to_minor(amount_input: String, currency: String) -> Result<i64, LedgerError> {
    money::parse_positive_minor(&amount_input, &currency)
}

#[uniffi::export]
pub fn preview_even_split(
    total_amount_input: String,
    currency: String,
    share_count: u32,
) -> Result<EvenSplitPreview, LedgerError> {
    let total_minor = money::parse_positive_minor(&total_amount_input, &currency)?;
    money_engine::compute_even_split(total_minor, &currency, share_count)
}
