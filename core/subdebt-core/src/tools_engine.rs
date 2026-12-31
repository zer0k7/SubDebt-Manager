use crate::error::LedgerError;
use crate::plans_engine::{
    add_days, days_in_month, format_ymd, next_due_date, parse_ymd, to_epoch_days,
};
use crate::plans_model::{PlanRecord, PlanScheduleKind, PlanStatus};
use crate::reports_model::{EmiResult, ForecastMonthRow, PayoffResult};

const MAX_FORECAST_WINDOW_OCCURRENCES: usize = 512;

pub fn compute_emi(
    principal_minor: i64,
    annual_rate_bps: u32,
    months: u32,
) -> Result<EmiResult, LedgerError> {
    if principal_minor <= 0 {
        return Err(LedgerError::invalid_amount("must_be_positive"));
    }
    if months == 0 || months > 600 {
        return Err(LedgerError::validation("invalid_emi_months"));
    }
    if annual_rate_bps == 0 {
        let base = principal_minor / (months as i64);
        let rem = principal_minor - base * (months as i64);
        return Ok(EmiResult {
            monthly_emi_minor: base,
            total_payment_minor: principal_minor,
            total_interest_minor: 0,
            final_installment_minor: base + rem,
            months,
        });
    }
    let r = (annual_rate_bps as f64) / 100.0 / 12.0 / 100.0;
    let factor = (1.0 + r).powi(months as i32);
    let p = principal_minor as f64;
    let raw_emi = p * r * factor / (factor - 1.0);
    let emi_minor = raw_emi.round().max(1.0) as i64;
    let mut balance = p;
    let mut total_paid = 0i64;
    let mut last_payment = emi_minor;
    for idx in 1..=months {
        let interest = (balance * r).round() as i64;
        if idx == months {
            let final_due = (balance.round() as i64).max(0) + interest;
            last_payment = final_due;
            total_paid += final_due;
            balance = 0.0;
        } else {
            let pay = emi_minor.min((balance.round() as i64) + interest);
            let principal_part = pay - interest;
            balance = (balance - principal_part as f64).max(0.0);
            total_paid += pay;
            last_payment = pay;
        }
    }
    let total_interest = (total_paid - principal_minor).max(0);
    Ok(EmiResult {
        monthly_emi_minor: emi_minor,
        total_payment_minor: total_paid,
        total_interest_minor: total_interest,
        final_installment_minor: last_payment,
        months,
    })
}

pub fn compute_payoff(
    principal_minor: i64,
    annual_rate_bps: u32,
    monthly_payment_minor: i64,
) -> Result<PayoffResult, LedgerError> {
    if principal_minor <= 0 || monthly_payment_minor <= 0 {
        return Err(LedgerError::invalid_amount("must_be_positive"));
    }
    let r = (annual_rate_bps as f64) / 100.0 / 12.0 / 100.0;
    let mut balance = principal_minor;
    let mut months = 0u32;
    let mut total_paid = 0i64;
    let mut total_interest = 0i64;
    let mut last_payment = 0i64;
    while balance > 0 && months < 600 {
        let interest = ((balance as f64) * r).round() as i64;
        if monthly_payment_minor <= interest && annual_rate_bps > 0 {
            return Err(LedgerError::validation("payment_below_interest"));
        }
        let due = balance
            .checked_add(interest)
            .ok_or(LedgerError::AmountOverflow)?;
        let pay = due.min(monthly_payment_minor);
        balance = due - pay;
        total_paid = total_paid
            .checked_add(pay)
            .ok_or(LedgerError::AmountOverflow)?;
        total_interest = total_interest
            .checked_add(interest)
            .ok_or(LedgerError::AmountOverflow)?;
        last_payment = pay;
        months += 1;
    }
    if balance > 0 {
        return Err(LedgerError::validation("payoff_exceeds_limit"));
    }
    Ok(PayoffResult {
        months_to_payoff: months,
        total_paid_minor: total_paid,
        total_interest_minor: total_interest,
        final_payment_minor: last_payment,
    })
}

pub fn convert_with_manual_fx(amount_minor: i64, rate_scaled: i64) -> Result<i64, LedgerError> {
    if rate_scaled <= 0 {
        return Err(LedgerError::validation("invalid_fx_rate"));
    }
    let prod = (amount_minor as i128)
        .checked_mul(rate_scaled as i128)
        .ok_or(LedgerError::AmountOverflow)?;
    let rounded = if prod >= 0 {
        (prod + 500_000) / 1_000_000
    } else {
        (prod - 500_000) / 1_000_000
    };
    if rounded > i64::MAX as i128 || rounded < i64::MIN as i128 {
        return Err(LedgerError::AmountOverflow);
    }
    Ok(rounded as i64)
}

fn advance_to_forecast_start(
    plan: &PlanRecord,
    start_year: i32,
    start_month: u32,
    min_date: &str,
) -> Result<Option<String>, LedgerError> {
    if plan.next_due_date.as_str() >= min_date {
        return Ok(Some(plan.next_due_date.clone()));
    }
    let (_, cm, cd) = parse_ymd(&plan.next_due_date)?;
    let anchor = plan.anchor_day.unwrap_or(cd);
    match plan.schedule_kind {
        PlanScheduleKind::OneOff => Ok(None),
        PlanScheduleKind::Weekly => {
            let days_behind = to_epoch_days(min_date)? - to_epoch_days(&plan.next_due_date)?;
            let jumps = (days_behind + 6) / 7;
            Ok(Some(add_days(&plan.next_due_date, jumps * 7)?))
        }
        PlanScheduleKind::CustomDays => {
            let step = plan.custom_interval_days.unwrap_or(0) as i64;
            if step <= 0 {
                return Ok(None);
            }
            let days_behind = to_epoch_days(min_date)? - to_epoch_days(&plan.next_due_date)?;
            let jumps = (days_behind + step - 1) / step;
            Ok(Some(add_days(&plan.next_due_date, jumps * step)?))
        }
        PlanScheduleKind::Monthly => {
            let max_d = days_in_month(start_year, start_month);
            Ok(Some(format_ymd(start_year, start_month, anchor.min(max_d))))
        }
        PlanScheduleKind::Yearly => {
            let ny = if cm < start_month {
                start_year + 1
            } else {
                start_year
            };
            let max_d = days_in_month(ny, cm);
            Ok(Some(format_ymd(ny, cm, anchor.min(max_d))))
        }
    }
}

pub fn build_12_month_forecast(
    plans: &[PlanRecord],
    start_month_key: &str,
    report_currency: &str,
) -> Result<Vec<ForecastMonthRow>, LedgerError> {
    if start_month_key.len() < 7 || start_month_key.as_bytes()[4] != b'-' {
        return Err(LedgerError::validation("invalid_month_key"));
    }
    let sy = start_month_key[0..4]
        .parse::<i32>()
        .map_err(|_| LedgerError::validation("invalid_month_key"))?;
    let sm = start_month_key[5..7]
        .parse::<u32>()
        .map_err(|_| LedgerError::validation("invalid_month_key"))?;
    if !(1..=12).contains(&sm) {
        return Err(LedgerError::validation("invalid_month_key"));
    }
    let mut rows: Vec<ForecastMonthRow> = Vec::with_capacity(12);
    let mut keys: Vec<String> = Vec::with_capacity(12);
    for i in 0..12 {
        let total_m = (sm - 1) + i;
        let y = sy + (total_m / 12) as i32;
        let m = (total_m % 12) + 1;
        let mk = format!("{:04}-{:02}", y, m);
        keys.push(mk.clone());
        rows.push(ForecastMonthRow {
            month_key: mk,
            known_charges_minor: 0,
            conditional_trial_minor: 0,
            item_count: 0,
        });
    }
    let max_month = keys.last().cloned().unwrap_or_default();
    let min_month = keys.first().cloned().unwrap_or_default();
    let min_date = format!("{}-01", min_month);

    for plan in plans
        .iter()
        .filter(|p| p.status == PlanStatus::Active && p.currency == report_currency)
    {
        let mut cursor = advance_to_forecast_start(plan, sy, sm, &min_date)?;
        let mut guard = 0usize;
        while let Some(date_str) = cursor.take() {
            if guard >= MAX_FORECAST_WINDOW_OCCURRENCES {
                break;
            }
            guard += 1;
            if let Ok((py, pm, _)) = parse_ymd(&date_str) {
                let mk = format!("{:04}-{:02}", py, pm);
                if mk > max_month {
                    break;
                }
                if mk >= min_month {
                    if let Some(idx) = keys.iter().position(|k| k == &mk) {
                        if plan.is_trial {
                            rows[idx].conditional_trial_minor = rows[idx]
                                .conditional_trial_minor
                                .saturating_add(plan.my_share_minor);
                        } else {
                            rows[idx].known_charges_minor = rows[idx]
                                .known_charges_minor
                                .saturating_add(plan.my_share_minor);
                        }
                        rows[idx].item_count += 1;
                    }
                }
            }
            cursor = next_due_date(
                &date_str,
                plan.schedule_kind,
                plan.anchor_day,
                plan.custom_interval_days,
            )?;
        }
    }
    Ok(rows)
}

pub fn escape_csv_text(raw: &str) -> String {
    let safe = if let Some(first) = raw.chars().next() {
        if matches!(first, '=' | '+' | '-' | '@' | '\t' | '\r') {
            format!("'{}", raw)
        } else {
            raw.to_string()
        }
    } else {
        String::new()
    };
    if safe.contains(',') || safe.contains('"') || safe.contains('\n') || safe.contains('\r') {
        format!("\"{}\"", safe.replace('"', "\"\""))
    } else {
        safe
    }
}

pub fn format_csv_minor_decimal(amount_minor: i64) -> String {
    let neg = amount_minor < 0;
    let abs = amount_minor.unsigned_abs();
    let whole = abs / 100;
    let frac = abs % 100;
    if neg {
        format!("-{}.{:02}", whole, frac)
    } else {
        format!("{}.{:02}", whole, frac)
    }
}
