use crate::error::LedgerError;
use crate::money::{checked_add, checked_sub, format_minor};
use crate::money_model::{BudgetStatus, EvenSplitPreview, MONTHLY_BUDGET_SENTINEL};

#[derive(Debug, Clone)]
pub struct PostingSpec {
    pub account_id: Option<String>,
    pub ledger_bucket: &'static str,
    pub currency: String,
    pub delta_minor: i64,
}

pub fn validate_balanced_postings(postings: &[PostingSpec]) -> Result<(), LedgerError> {
    if postings.len() < 2 {
        return Err(LedgerError::invalid_state("postings_incomplete"));
    }
    let currency = &postings[0].currency;
    let mut sum = 0i64;
    for p in postings {
        if &p.currency != currency {
            return Err(LedgerError::CurrencyMismatch);
        }
        if p.delta_minor == 0 {
            return Err(LedgerError::invalid_amount("must_be_nonzero"));
        }
        sum = checked_add(sum, p.delta_minor)?;
    }
    if sum != 0 {
        return Err(LedgerError::invalid_state("journal_unbalanced"));
    }
    Ok(())
}

pub fn compute_even_split(
    total_minor: i64,
    currency: &str,
    share_count: u32,
) -> Result<EvenSplitPreview, LedgerError> {
    if total_minor <= 0 {
        return Err(LedgerError::invalid_amount("must_be_positive"));
    }
    if share_count == 0 {
        return Err(LedgerError::validation("share_count_required"));
    }
    let count_i64 = share_count as i64;
    let base = total_minor / count_i64;
    let remainder = total_minor % count_i64;
    let mut shares = Vec::with_capacity(share_count as usize);
    for idx in 0..count_i64 {
        let share = if idx < remainder {
            checked_add(base, 1)?
        } else {
            base
        };
        shares.push(share);
    }
    let has_remainder = remainder > 0;
    let summary_message = if has_remainder {
        format!(
            "Split {} ways: first {} share(s) get {}, remaining get {}.",
            share_count,
            remainder,
            format_minor(base + 1, currency),
            format_minor(base, currency)
        )
    } else {
        format!(
            "Split evenly {} ways: {} each.",
            share_count,
            format_minor(base, currency)
        )
    };
    Ok(EvenSplitPreview {
        currency: currency.to_string(),
        total_minor,
        share_count,
        shares_minor: shares,
        has_remainder,
        summary_message,
    })
}

pub fn validate_month_key(month_key: &str) -> Result<String, LedgerError> {
    let trimmed = month_key.trim();
    let bytes = trimmed.as_bytes();
    if bytes.len() != 7 || bytes[4] != b'-' {
        return Err(LedgerError::validation("invalid_month_key"));
    }
    let year: i32 = trimmed[0..4]
        .parse()
        .map_err(|_| LedgerError::validation("invalid_month_key"))?;
    let month: u32 = trimmed[5..7]
        .parse()
        .map_err(|_| LedgerError::validation("invalid_month_key"))?;
    if !(1900..=2199).contains(&year) || !(1..=12).contains(&month) {
        return Err(LedgerError::validation("invalid_month_key"));
    }
    Ok(trimmed.to_string())
}

pub fn build_budget_status(
    currency: &str,
    month_key: &str,
    category: &str,
    configured_cap_minor: Option<i64>,
    net_spent_minor: i64,
) -> Result<BudgetStatus, LedgerError> {
    let is_monthly_overall = category == MONTHLY_BUDGET_SENTINEL;
    let (is_configured, cap_minor) = match configured_cap_minor {
        Some(c) => (true, c),
        None => (false, 0),
    };
    let clamped_spent = net_spent_minor.max(0);
    let (remaining_minor, over_by_minor, percent_used) = if !is_configured {
        (0, 0, 0)
    } else if cap_minor == 0 {
        let over = clamped_spent;
        let pct = if clamped_spent > 0 { 100 } else { 0 };
        (0, over, pct)
    } else if clamped_spent <= cap_minor {
        let rem = checked_sub(cap_minor, clamped_spent)?;
        let pct = ((clamped_spent as i128 * 100) / (cap_minor as i128)) as u32;
        (rem, 0, pct)
    } else {
        let over = checked_sub(clamped_spent, cap_minor)?;
        let pct = ((clamped_spent as i128 * 100) / (cap_minor as i128)) as u32;
        (0, over, pct)
    };
    Ok(BudgetStatus {
        currency: currency.to_string(),
        month_key: month_key.to_string(),
        category: if is_monthly_overall {
            "Monthly".to_string()
        } else {
            category.to_string()
        },
        is_monthly_overall,
        is_configured,
        cap_minor,
        net_spent_minor: clamped_spent,
        remaining_minor,
        over_by_minor,
        percent_used,
    })
}
