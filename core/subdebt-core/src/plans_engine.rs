use crate::error::LedgerError;
use crate::money::validate_iso_date;
use crate::plans_model::{PlanScheduleKind, PlanStatus};

pub fn is_leap_year(year: i32) -> bool {
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
}

pub fn days_in_month(year: i32, month: u32) -> u32 {
    match month {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        2 => {
            if is_leap_year(year) {
                29
            } else {
                28
            }
        }
        _ => 0,
    }
}

pub fn parse_ymd(iso: &str) -> Result<(i32, u32, u32), LedgerError> {
    let valid = validate_iso_date(iso)?;
    let y = valid[0..4]
        .parse::<i32>()
        .map_err(|_| LedgerError::validation("invalid_date_year"))?;
    let m = valid[5..7]
        .parse::<u32>()
        .map_err(|_| LedgerError::validation("invalid_date_month"))?;
    let d = valid[8..10]
        .parse::<u32>()
        .map_err(|_| LedgerError::validation("invalid_date_day"))?;
    Ok((y, m, d))
}

pub fn format_ymd(year: i32, month: u32, day: u32) -> String {
    format!("{:04}-{:02}-{:02}", year, month, day)
}

pub fn to_epoch_days(iso: &str) -> Result<i64, LedgerError> {
    let (y, m, d) = parse_ymd(iso)?;
    let mut days = 0i64;
    if y >= 1970 {
        for yr in 1970..y {
            days += if is_leap_year(yr) { 366 } else { 365 };
        }
    } else {
        for yr in y..1970 {
            days -= if is_leap_year(yr) { 366 } else { 365 };
        }
    }
    for mo in 1..m {
        days += days_in_month(y, mo) as i64;
    }
    days += (d - 1) as i64;
    Ok(days)
}

pub fn from_epoch_days(mut days: i64) -> String {
    let mut year = 1970i32;
    if days >= 0 {
        loop {
            let yd = if is_leap_year(year) { 366 } else { 365 };
            if days >= yd {
                days -= yd;
                year += 1;
            } else {
                break;
            }
        }
    } else {
        while days < 0 {
            year -= 1;
            days += if is_leap_year(year) { 366 } else { 365 };
        }
    }
    let mut month = 1u32;
    loop {
        let md = days_in_month(year, month) as i64;
        if days >= md {
            days -= md;
            month += 1;
        } else {
            break;
        }
    }
    format_ymd(year, month, (days + 1) as u32)
}

pub fn add_days(iso: &str, delta_days: i64) -> Result<String, LedgerError> {
    Ok(from_epoch_days(to_epoch_days(iso)? + delta_days))
}

pub fn next_due_date(
    current_date: &str,
    schedule: PlanScheduleKind,
    anchor_day: Option<u32>,
    custom_days: Option<u32>,
) -> Result<Option<String>, LedgerError> {
    let (y, m, d) = parse_ymd(current_date)?;
    let anchor = anchor_day.unwrap_or(d);
    match schedule {
        PlanScheduleKind::OneOff => Ok(None),
        PlanScheduleKind::Weekly => Ok(Some(add_days(current_date, 7)?)),
        PlanScheduleKind::CustomDays => {
            let step = custom_days.unwrap_or(0);
            if step == 0 {
                return Err(LedgerError::validation("custom_interval_required"));
            }
            Ok(Some(add_days(current_date, step as i64)?))
        }
        PlanScheduleKind::Monthly => {
            let (ny, nm) = if m == 12 { (y + 1, 1) } else { (y, m + 1) };
            let max_d = days_in_month(ny, nm);
            Ok(Some(format_ymd(ny, nm, anchor.min(max_d))))
        }
        PlanScheduleKind::Yearly => {
            let ny = y + 1;
            let max_d = days_in_month(ny, m);
            Ok(Some(format_ymd(ny, m, anchor.min(max_d))))
        }
    }
}

pub fn normalized_monthly_equivalent_minor(
    share_minor: i64,
    schedule: PlanScheduleKind,
    custom_days: Option<u32>,
    status: PlanStatus,
    is_trial: bool,
) -> i64 {
    if status != PlanStatus::Active || is_trial || share_minor <= 0 {
        return 0;
    }
    let val = share_minor as i128;
    let rounded = match schedule {
        PlanScheduleKind::OneOff => 0,
        PlanScheduleKind::Monthly => val,
        PlanScheduleKind::Yearly => (val + 6) / 12,
        PlanScheduleKind::Weekly => (val * 52 + 6) / 12,
        PlanScheduleKind::CustomDays => {
            let days = custom_days.unwrap_or(0) as i128;
            if days == 0 {
                0
            } else {
                (val * 365 + (days * 6)) / (days * 12)
            }
        }
    };
    rounded.clamp(0, i64::MAX as i128) as i64
}

pub fn parse_lead_days_csv(csv: &str) -> Vec<u32> {
    let mut out: Vec<u32> = csv
        .split(',')
        .filter_map(|s| s.trim().parse::<u32>().ok())
        .collect();
    out.sort_unstable();
    out.dedup();
    out
}

pub fn format_lead_days_csv(days: &[u32]) -> String {
    let mut clean = days.to_vec();
    clean.sort_unstable();
    clean.dedup();
    clean
        .into_iter()
        .map(|d| d.to_string())
        .collect::<Vec<_>>()
        .join(",")
}

pub fn exclusive_end_date(start_date: &str, validity_days: u32) -> Result<String, LedgerError> {
    add_days(start_date, validity_days as i64)
}

pub fn inclusive_last_valid_day(
    start_date: &str,
    validity_days: u32,
) -> Result<String, LedgerError> {
    if validity_days == 0 {
        return Ok(start_date.to_string());
    }
    add_days(start_date, (validity_days - 1) as i64)
}
