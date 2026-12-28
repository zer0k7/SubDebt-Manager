use crate::error::LedgerError;

pub const DEFAULT_CURRENCY: &str = "INR";
pub const MAX_SAFE_MINOR: i64 = 9_000_000_000_000_000;

pub fn currency_scale(currency: &str) -> Result<u32, LedgerError> {
    let code = normalize_currency(currency)?;
    match code.as_str() {
        "JPY" | "KRW" | "VND" => Ok(0),
        "BHD" | "KWD" | "OMR" => Ok(3),
        _ => Ok(2),
    }
}

pub fn normalize_currency(currency: &str) -> Result<String, LedgerError> {
    let trimmed = currency.trim().to_ascii_uppercase();
    if trimmed.len() != 3 || !trimmed.bytes().all(|b| b.is_ascii_uppercase()) {
        return Err(LedgerError::validation("invalid_currency_code"));
    }
    Ok(trimmed)
}

pub fn currency_symbol(currency: &str) -> &'static str {
    match currency.trim().to_ascii_uppercase().as_str() {
        "INR" => "₹",
        "USD" => "$",
        "EUR" => "€",
        "GBP" => "£",
        "AED" => "AED ",
        "JPY" => "¥",
        _ => "",
    }
}

pub fn parse_positive_minor(raw: &str, currency: &str) -> Result<i64, LedgerError> {
    let minor = parse_non_negative_minor(raw, currency)?;
    if minor <= 0 {
        return Err(LedgerError::invalid_amount("must_be_positive"));
    }
    Ok(minor)
}

pub fn parse_non_negative_minor(raw: &str, currency: &str) -> Result<i64, LedgerError> {
    let scale = currency_scale(currency)?;
    let cleaned = raw.trim().replace([',', ' ', '\u{00A0}'], "");
    if cleaned.is_empty() {
        return Err(LedgerError::invalid_amount("empty"));
    }
    if cleaned.starts_with('-') {
        return Err(LedgerError::invalid_amount("negative_not_allowed"));
    }
    let unsigned = cleaned.strip_prefix('+').unwrap_or(&cleaned);
    if unsigned.is_empty() {
        return Err(LedgerError::invalid_amount("malformed"));
    }
    let mut parts = unsigned.split('.');
    let whole_str = parts.next().unwrap_or("");
    let frac_str = parts.next();
    if parts.next().is_some() {
        return Err(LedgerError::invalid_amount("multiple_decimal_points"));
    }
    if whole_str.is_empty() && frac_str.map(|f| f.is_empty()).unwrap_or(true) {
        return Err(LedgerError::invalid_amount("malformed"));
    }
    if !whole_str.bytes().all(|b| b.is_ascii_digit()) {
        return Err(LedgerError::invalid_amount("non_digit"));
    }
    let frac_digits = frac_str.unwrap_or("");
    if !frac_digits.bytes().all(|b| b.is_ascii_digit()) {
        return Err(LedgerError::invalid_amount("non_digit"));
    }
    if frac_digits.len() > scale as usize {
        return Err(LedgerError::invalid_amount("excess_precision"));
    }

    let multiplier = pow10(scale)?;
    let whole_val = if whole_str.is_empty() {
        0i64
    } else {
        whole_str
            .parse::<i64>()
            .map_err(|_| LedgerError::AmountOverflow)?
    };
    let scaled_whole = whole_val
        .checked_mul(multiplier)
        .ok_or(LedgerError::AmountOverflow)?;

    let mut frac_val: i64 = 0;
    if scale > 0 && !frac_digits.is_empty() {
        let parsed = frac_digits
            .parse::<i64>()
            .map_err(|_| LedgerError::AmountOverflow)?;
        let pad = scale - (frac_digits.len() as u32);
        let pad_mul = pow10(pad)?;
        frac_val = parsed
            .checked_mul(pad_mul)
            .ok_or(LedgerError::AmountOverflow)?;
    }

    let total = scaled_whole
        .checked_add(frac_val)
        .ok_or(LedgerError::AmountOverflow)?;
    if total > MAX_SAFE_MINOR {
        return Err(LedgerError::AmountOverflow);
    }
    Ok(total)
}

pub fn checked_add(a: i64, b: i64) -> Result<i64, LedgerError> {
    a.checked_add(b).ok_or(LedgerError::AmountOverflow)
}

pub fn checked_sub(a: i64, b: i64) -> Result<i64, LedgerError> {
    a.checked_sub(b).ok_or(LedgerError::AmountOverflow)
}

pub fn pow10(exp: u32) -> Result<i64, LedgerError> {
    10i64.checked_pow(exp).ok_or(LedgerError::AmountOverflow)
}

pub fn format_minor(amount_minor: i64, currency: &str) -> String {
    let code = currency.trim().to_ascii_uppercase();
    let scale = currency_scale(&code).unwrap_or(2);
    let divisor = pow10(scale).unwrap_or(100);
    let negative = amount_minor < 0;
    let abs = amount_minor.unsigned_abs();
    let div_u = divisor as u64;
    let whole = abs / div_u;
    let frac = abs % div_u;

    let whole_grouped = if code == "INR" {
        group_indian(whole)
    } else {
        group_international(whole)
    };

    let sym = currency_symbol(&code);
    let prefix = if negative {
        if sym.is_empty() {
            format!("-{} ", code)
        } else {
            format!("-{}", sym)
        }
    } else if sym.is_empty() {
        format!("{} ", code)
    } else {
        sym.to_string()
    };

    if scale == 0 || frac == 0 {
        format!("{}{}", prefix, whole_grouped)
    } else {
        format!(
            "{}{}.{:0width$}",
            prefix,
            whole_grouped,
            frac,
            width = scale as usize
        )
    }
}

pub fn group_indian(value: u64) -> String {
    let s = value.to_string();
    let len = s.len();
    if len <= 3 {
        return s;
    }
    let last_three = &s[len - 3..];
    let rest = &s[..len - 3];
    let mut chunks = Vec::new();
    let mut idx = rest.len();
    while idx > 2 {
        chunks.push(&rest[idx - 2..idx]);
        idx -= 2;
    }
    if idx > 0 {
        chunks.push(&rest[..idx]);
    }
    chunks.reverse();
    format!("{},{}", chunks.join(","), last_three)
}

pub fn group_international(value: u64) -> String {
    let s = value.to_string();
    let mut chunks = Vec::new();
    let mut idx = s.len();
    while idx > 3 {
        chunks.push(&s[idx - 3..idx]);
        idx -= 3;
    }
    if idx > 0 {
        chunks.push(&s[..idx]);
    }
    chunks.reverse();
    chunks.join(",")
}

pub fn validate_iso_date(date: &str) -> Result<String, LedgerError> {
    let trimmed = date.trim();
    let bytes = trimmed.as_bytes();
    if bytes.len() != 10 || bytes[4] != b'-' || bytes[7] != b'-' {
        return Err(LedgerError::validation("invalid_date_format"));
    }
    let year: i32 = trimmed[0..4]
        .parse()
        .map_err(|_| LedgerError::validation("invalid_date_year"))?;
    let month: u32 = trimmed[5..7]
        .parse()
        .map_err(|_| LedgerError::validation("invalid_date_month"))?;
    let day: u32 = trimmed[8..10]
        .parse()
        .map_err(|_| LedgerError::validation("invalid_date_day"))?;
    if !(1900..=2199).contains(&year) || !(1..=12).contains(&month) {
        return Err(LedgerError::validation("date_out_of_range"));
    }
    let max_day = days_in_month(year, month);
    if day < 1 || day > max_day {
        return Err(LedgerError::validation("invalid_calendar_day"));
    }
    Ok(trimmed.to_string())
}

fn days_in_month(year: i32, month: u32) -> u32 {
    match month {
        1 | 3 | 5 | 7 | 8 | 10 | 12 => 31,
        4 | 6 | 9 | 11 => 30,
        2 => {
            if (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0) {
                29
            } else {
                28
            }
        }
        _ => 0,
    }
}
