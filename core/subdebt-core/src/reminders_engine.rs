use std::collections::BTreeMap;
use std::str::FromStr;

use chrono::{Duration, LocalResult, NaiveDate, NaiveDateTime, NaiveTime, TimeZone};
use chrono_tz::Tz;

use crate::error::LedgerError;
use crate::plans_engine::{add_days, parse_lead_days_csv, parse_ymd};
use crate::plans_model::{ItemReminderMode, PlanKind};
use crate::reminders_model::{
    GroupedAlarmSlot, PlannedReminder, ReminderChannel, ReminderPreferences,
};

pub fn resolve_lead_days(
    kind: PlanKind,
    is_trial: bool,
    mode: ItemReminderMode,
    custom_days: &[u32],
) -> Vec<u32> {
    match mode {
        ItemReminderMode::Off => Vec::new(),
        ItemReminderMode::SameDay => vec![0],
        ItemReminderMode::Advance => {
            if let Some(&first) = custom_days.iter().find(|&&d| d > 0) {
                vec![first]
            } else {
                vec![1]
            }
        }
        ItemReminderMode::Both => vec![0, 1],
        ItemReminderMode::Custom => {
            let mut out = custom_days.to_vec();
            out.sort_unstable();
            out.dedup();
            out
        }
        ItemReminderMode::Default => {
            if is_trial || kind == PlanKind::Trial || kind == PlanKind::Subscription {
                vec![1]
            } else {
                vec![0, 1]
            }
        }
    }
}

pub fn resolve_person_lead_days(mode: &str, lead_days_csv: &str) -> Vec<u32> {
    match mode.trim() {
        "off" => Vec::new(),
        "custom" => {
            let mut days: Vec<u32> = parse_lead_days_csv(lead_days_csv)
                .into_iter()
                .filter(|&d| d <= 365)
                .collect();
            days.sort_unstable();
            days.dedup();
            days
        }
        _ => vec![0, 1],
    }
}

pub fn is_channel_enabled(prefs: &ReminderPreferences, channel: ReminderChannel) -> bool {
    if !prefs.master_enabled {
        return false;
    }
    match channel {
        ReminderChannel::BillsRecharges => prefs.bills_recharges_enabled,
        ReminderChannel::SubscriptionsTrials => prefs.subscriptions_trials_enabled,
        ReminderChannel::DebtsIOwe => prefs.debts_i_owe_enabled,
        ReminderChannel::CreditsOwedToMe => prefs.credits_owed_to_me_enabled,
        ReminderChannel::Budgets => prefs.monthly_budget_enabled || prefs.category_budget_enabled,
    }
}

pub fn channel_for_plan(kind: PlanKind, is_trial: bool) -> ReminderChannel {
    if is_trial || kind == PlanKind::Trial || kind == PlanKind::Subscription {
        ReminderChannel::SubscriptionsTrials
    } else {
        ReminderChannel::BillsRecharges
    }
}

pub fn local_datetime_to_epoch_ms(
    iso_date: &str,
    hour: u32,
    minute: u32,
    tz_id: &str,
) -> Result<i64, LedgerError> {
    if hour > 23 || minute > 59 {
        return Err(LedgerError::validation("invalid_reminder_time"));
    }
    let (y, m, d) = parse_ymd(iso_date)?;
    let date = NaiveDate::from_ymd_opt(y, m, d)
        .ok_or_else(|| LedgerError::validation("invalid_calendar_day"))?;
    let time = NaiveTime::from_hms_opt(hour, minute, 0)
        .ok_or_else(|| LedgerError::validation("invalid_reminder_time"))?;
    let naive = NaiveDateTime::new(date, time);
    let trimmed = tz_id.trim();

    if let Ok(offset_mins) = parse_explicit_offset_minutes(trimmed) {
        let utc_secs = naive.and_utc().timestamp() - offset_mins * 60;
        return Ok(utc_secs * 1_000);
    }

    let tz = Tz::from_str(trimmed).unwrap_or(chrono_tz::Asia::Kolkata);
    let resolved = resolve_in_tz(&tz, naive)?;
    Ok(resolved.timestamp_millis())
}

fn resolve_in_tz(tz: &Tz, naive: NaiveDateTime) -> Result<chrono::DateTime<Tz>, LedgerError> {
    match tz.from_local_datetime(&naive) {
        LocalResult::Single(dt) => Ok(dt),
        LocalResult::Ambiguous(earliest, _) => Ok(earliest),
        LocalResult::None => {
            let mut cursor = naive;
            for _ in 0..180 {
                cursor += Duration::minutes(1);
                match tz.from_local_datetime(&cursor) {
                    LocalResult::Single(dt) => return Ok(dt),
                    LocalResult::Ambiguous(earliest, _) => return Ok(earliest),
                    LocalResult::None => continue,
                }
            }
            Err(LedgerError::validation("invalid_timezone_transition"))
        }
    }
}

fn parse_explicit_offset_minutes(raw: &str) -> Result<i64, ()> {
    if raw == "UTC" || raw == "GMT" || raw == "Z" {
        return Ok(0);
    }
    if raw.len() == 6 && (raw.starts_with('+') || raw.starts_with('-')) && raw.as_bytes()[3] == b':'
    {
        let sign = if raw.starts_with('-') { -1i64 } else { 1i64 };
        let h = raw[1..3].parse::<i64>().map_err(|_| ())?;
        let m = raw[4..6].parse::<i64>().map_err(|_| ())?;
        if h <= 14 && m <= 59 {
            return Ok(sign * (h * 60 + m));
        }
    }
    Err(())
}

pub fn fire_date_for_lead(due_date: &str, lead_days: u32) -> Result<String, LedgerError> {
    add_days(due_date, -(lead_days as i64))
}

pub fn is_after_cutoff(
    fire_date: &str,
    fire_hour: u32,
    fire_minute: u32,
    due_date: &str,
    cutoff_local_time: Option<&str>,
) -> bool {
    if fire_date > due_date {
        return true;
    }
    if fire_date < due_date {
        return false;
    }
    let Some(raw) = cutoff_local_time
        .map(str::trim)
        .filter(|s| s.len() == 5 && s.as_bytes()[2] == b':')
    else {
        return false;
    };
    let (Ok(ch), Ok(cm)) = (raw[0..2].parse::<u32>(), raw[3..5].parse::<u32>()) else {
        return false;
    };
    fire_hour * 60 + fire_minute > ch * 60 + cm
}

pub fn evaluate_budget_threshold(
    cap_minor: i64,
    net_spent_minor: i64,
    already_80: bool,
    already_100: bool,
) -> (Option<u32>, bool, bool) {
    if cap_minor <= 0 {
        return (None, already_80, already_100);
    }
    let clamped = net_spent_minor.max(0);
    let pct = ((clamped as i128 * 100) / (cap_minor as i128)) as u32;
    if pct >= 100 {
        if !already_100 {
            (Some(100), true, true)
        } else {
            (None, true, true)
        }
    } else if pct >= 80 && !already_80 && !already_100 {
        (Some(80), true, false)
    } else {
        (None, already_80, already_100)
    }
}

pub fn group_reminders_by_slot(
    items: &[PlannedReminder],
    generation: u64,
) -> Vec<GroupedAlarmSlot> {
    let mut map: BTreeMap<(ReminderChannel, i64), Vec<&PlannedReminder>> = BTreeMap::new();
    for item in items {
        map.entry((item.channel, item.fire_at_epoch_ms))
            .or_default()
            .push(item);
    }
    let mut out = Vec::with_capacity(map.len());
    for ((channel, fire_at), group) in map {
        let first = group[0];
        let count = group.len() as u32;
        let slot_key = format!("slot:{}:{}", channel.as_str(), fire_at);
        let (summary_title, summary_private_body) = if count == 1 {
            (first.title.clone(), first.private_body.clone())
        } else {
            let label = match channel {
                ReminderChannel::BillsRecharges => format!("{} bills or recharges due", count),
                ReminderChannel::SubscriptionsTrials => format!("{} renewals upcoming", count),
                ReminderChannel::DebtsIOwe => format!("{} payments you owe due", count),
                ReminderChannel::CreditsOwedToMe => format!("{} collections due", count),
                ReminderChannel::Budgets => format!("{} budget alerts", count),
            };
            (label, "Open SubDebt to review due items".to_string())
        };
        out.push(GroupedAlarmSlot {
            slot_key,
            channel,
            fire_at_epoch_ms: fire_at,
            generation,
            item_count: count,
            logical_keys: group.iter().map(|g| g.logical_key.clone()).collect(),
            summary_title,
            summary_private_body,
            primary_route_kind: if count == 1 {
                first.route_kind.clone()
            } else {
                "plans".to_string()
            },
            primary_item_id: first.item_id.clone(),
        });
    }
    out
}
