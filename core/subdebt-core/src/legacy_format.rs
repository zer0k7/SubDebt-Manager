use crate::error::LedgerError;
use crate::money::{normalize_currency, parse_non_negative_minor, validate_iso_date};
use crate::security_model::LegacyImportPreview;
use serde_json::Value;
use std::collections::HashSet;

pub(crate) type Result<T> = std::result::Result<T, LedgerError>;
pub(crate) fn invalid(code: &str) -> LedgerError {
    LedgerError::validation(code)
}
pub(crate) fn db(_: rusqlite::Error) -> LedgerError {
    LedgerError::storage("legacy_write_or_read_failed")
}
pub(crate) fn rows<'a>(v: &'a Value, k: &str) -> &'a [Value] {
    v[k].as_array().map(Vec::as_slice).unwrap_or_default()
}
pub(crate) fn text<'a>(v: &'a Value, k: &str) -> Option<&'a str> {
    v[k].as_str().map(str::trim).filter(|s| !s.is_empty())
}
pub(crate) fn required<'a>(v: &'a Value, k: &str) -> Result<&'a str> {
    text(v, k).ok_or_else(|| invalid(&format!("missing_{k}")))
}
pub(crate) fn date(s: &str) -> Result<String> {
    if !s.is_ascii() || (s.len() > 10 && chrono::DateTime::parse_from_rfc3339(s).is_err()) {
        return Err(invalid("invalid_export_date"));
    }
    validate_iso_date(s.get(..10).ok_or_else(|| invalid("invalid_export_date"))?)
}
pub(crate) fn timestamp(row: &Value, fallback: i64) -> i64 {
    text(row, "createdAt")
        .and_then(|s| chrono::DateTime::parse_from_rfc3339(s).ok())
        .map(|d| d.timestamp_millis())
        .unwrap_or(fallback)
}
pub(crate) fn currency(row: &Value, default: &str) -> Result<String> {
    match &row["currency"] {
        Value::Null => normalize_currency(default),
        Value::String(s) => normalize_currency(s),
        _ => Err(invalid("invalid_currency")),
    }
}
pub(crate) fn minor(v: &Value, cur: &str) -> Result<i64> {
    let s = match v {
        Value::Number(n) => n.to_string(),
        Value::String(s) => s.trim().to_owned(),
        _ => return Err(invalid("missing_or_invalid_amount")),
    };
    let raw = s.strip_prefix('-').unwrap_or(&s);
    if raw.is_empty()
        || raw.ends_with('.')
        || raw.matches('.').count() > 1
        || !raw.bytes().all(|c| c.is_ascii_digit() || c == b'.')
    {
        return Err(invalid("invalid_decimal_amount"));
    }
    let raw = if raw.contains('.') {
        raw.trim_end_matches('0').trim_end_matches('.')
    } else {
        raw
    };
    let n = parse_non_negative_minor(raw, cur)?;
    Ok(if s.starts_with('-') { -n } else { n })
}
pub(crate) fn positive(row: &Value, cur: &str) -> Result<i64> {
    let n = minor(&row["amount"], cur)?;
    if n <= 0 {
        Err(invalid("nonpositive_amount"))
    } else {
        Ok(n)
    }
}
pub(crate) fn parse(raw: &str) -> Result<(Value, LegacyImportPreview)> {
    let v: Value = serde_json::from_str(raw.trim_start_matches('\u{feff}'))
        .map_err(|_| invalid("invalid_legacy_json"))?;
    let version = text(&v, "version").unwrap_or("unknown").to_string();
    let schema = match v.get("schemaVersion") {
        None if version == "1.0" => 1,
        Some(n) => n.as_i64().ok_or_else(|| invalid("invalid_schema"))?,
        _ => return Err(invalid("unsupported_legacy_format")),
    };
    if !matches!(schema, 1 | 2 | 4..=7) || v.get("format").is_some() || v.get("type").is_some() {
        return Err(invalid("unsupported_legacy_format"));
    }
    let mut warnings = Vec::new();
    let mut found = false;
    for key in [
        "accounts",
        "accountTransactions",
        "dailySpending",
        "incomeEntries",
        "subscriptions",
        "debts",
        "credits",
        "walletItems",
        "customCategories",
        "customizedCategories",
        "accountCustomCategories",
    ] {
        if let Some(a) = v.get(key) {
            let arr = a
                .as_array()
                .ok_or_else(|| invalid(&format!("invalid_{key}")))?;
            found = true;
            if !key.ends_with("Categories") {
                let mut seen = HashSet::new();
                for item in arr {
                    let id = required(item, "id")?;
                    if !seen.insert(id) {
                        return Err(invalid(&format!("duplicate_id_in_{key}")));
                    }
                    if item
                        .get("payments")
                        .is_some_and(|p| !p.is_null() && !p.is_array())
                    {
                        return Err(invalid("invalid_payments"));
                    }
                }
            }
        }
    }
    if !found && !v["monthlyBudget"].is_object() {
        return Err(invalid("unsupported_legacy_format"));
    }
    for k in [
        "settings",
        "metadata",
        "receiptImages",
        "walletImages",
        "mediaManifest",
    ] {
        if !v[k].is_null() && !v[k].is_object() {
            return Err(invalid(&format!("invalid_{k}")));
        }
    }
    let count = |k| rows(&v, k).len() as u32;
    let payments = |k| {
        rows(&v, k)
            .iter()
            .map(|r| rows(r, "payments").len() as u32)
            .sum::<u32>()
    };
    let has_plaintext_wallet = rows(&v, "walletItems").iter().any(|w| !device_cipher(w));
    if has_plaintext_wallet {
        warnings.push(
            "Wallet data in the original file may be readable. Protect the original file.".into(),
        );
    }
    if v["settings"].get("securityPinCode").is_some() {
        warnings.push("The old PIN and device security settings are excluded.".into());
    }
    if v["settings"].is_object() {
        warnings.push("Theme, density and privacy defaults are used where supported. Existing device choices take priority. Other display and scheduling options remain in import history.".into());
    }
    if v["mediaManifest"].is_object() {
        warnings.push(
            "Cloud references are not image bytes. Only embedded images are available offline."
                .into(),
        );
    }
    if v.get("accounts").is_none() || v.get("dailySpending").is_none() {
        warnings.push("Partial export. Merge preserves records absent from this file.".into());
    }
    for (field, key) in [
        ("totalAccounts", "accounts"),
        ("totalDebts", "debts"),
        ("totalCredits", "credits"),
        ("totalSubscriptions", "subscriptions"),
        ("totalDailySpending", "dailySpending"),
        ("totalIncomeEntries", "incomeEntries"),
        ("totalAccountTransactions", "accountTransactions"),
        ("totalWalletItems", "walletItems"),
    ] {
        if v["metadata"][field]
            .as_u64()
            .is_some_and(|n| n != u64::from(count(key)))
        {
            return Err(invalid(&format!("incomplete_{key}_count")));
        }
    }
    let p = LegacyImportPreview {
        source_version: version,
        source_schema_version: schema,
        subscriptions_count: count("subscriptions"),
        debts_count: count("debts"),
        credits_count: count("credits"),
        embedded_payments_count: payments("debts") + payments("credits"),
        expenses_count: count("dailySpending"),
        incomes_count: count("incomeEntries"),
        accounts_count: count("accounts"),
        passbook_count: count("accountTransactions"),
        wallet_items_count: count("walletItems"),
        custom_categories_count: count("customCategories")
            + count("customizedCategories")
            + count("accountCustomCategories"),
        warnings,
        has_plaintext_wallet,
    };
    Ok((v, p))
}
pub(crate) fn device_cipher(v: &Value) -> bool {
    v.as_object().is_some_and(|o| {
        o.values()
            .any(|s| s.as_str().is_some_and(|t| t.starts_with("enc_v")))
    })
}
