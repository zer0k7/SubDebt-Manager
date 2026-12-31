use crate::legacy_adapter::Import;
use crate::legacy_format::*;
use crate::model::EntryDirection;
use crate::money::checked_add;
use crate::money_engine::validate_month_key;
use crate::money_model::MONTHLY_BUDGET_SENTINEL;
use crate::store::people_tx::{insert_obligation, insert_payment};
use crate::store::{hash_payload, next_sort_order};
use rusqlite::params;
use serde_json::{json, Value};
use std::collections::HashSet;
use uuid::Uuid;

pub(crate) fn import_records(
    m: &mut Import<'_, '_>,
    v: &Value,
    protected: Option<&Value>,
) -> Result<()> {
    for section in ["debts", "credits"] {
        for r in rows(v, section) {
            obligation(m, r, section)?;
        }
    }
    for r in rows(v, "subscriptions") {
        plan(m, r)?;
    }
    preferences(m, v)?;
    for r in rows(v, "walletItems") {
        wallet(m, r, protected)?;
    }
    Ok(())
}

fn obligation(m: &mut Import<'_, '_>, r: &Value, section: &str) -> Result<()> {
    let debt = section == "debts";
    let key = format!("{section}:{}", required(r, "id")?);
    if m.existing(&key, r)?.is_some() {
        return Ok(());
    }
    let dir = if debt {
        EntryDirection::Got
    } else {
        EntryDirection::Gave
    };
    let cur = currency(r, &m.default_currency)?;
    let amount = positive(r, &cur)?;
    let day = m.day(required(r, if debt { "takenDate" } else { "lentDate" })?)?;
    let due = text(
        r,
        if debt {
            "dueDate"
        } else {
            "expectedReturnDate"
        },
    )
    .map(|s| m.day(s))
    .transpose()?;
    let name = required(r, "personName")?;
    let ts = timestamp(r, m.ts);
    let pid = Uuid::new_v4().to_string();
    m.tx.execute("INSERT INTO people(id,display_name,phone,created_at_epoch_ms,sort_order) VALUES(?1,?2,?3,?4,?5)",params![pid,name,text(r,"phoneNumber"),ts,next_sort_order(m.tx)?]).map_err(db)?;
    let closed = r[if debt { "isPaid" } else { "isReturned" }].as_bool() == Some(true);
    let closed_date = text(r, if debt { "paidDate" } else { "returnedDate" })
        .map(|s| m.day(s))
        .transpose()?;
    let closure = closed.then(|| {
        closed_date.as_ref().map_or_else(
            || "Marked settled in Expo".to_owned(),
            |day| format!("Marked settled in Expo on {day}"),
        )
    });
    let memo = [text(r, "purpose"), text(r, "notes"), closure.as_deref()]
        .into_iter()
        .flatten()
        .collect::<Vec<_>>()
        .join(" · ");
    let ob = insert_obligation(
        m.tx,
        &pid,
        dir,
        &cur,
        amount,
        &day,
        due.as_deref(),
        (!memo.is_empty()).then_some(memo.as_str()),
        false,
        ts,
        &key,
    )?;
    let mut paid = 0;
    let mut seen = HashSet::new();
    for (i, p) in rows(r, "payments").iter().enumerate() {
        let source = text(p, "id")
            .map(str::to_owned)
            .unwrap_or_else(|| format!("index-{i}"));
        if !seen.insert(source.clone()) {
            return Err(invalid("duplicate_payment_id"));
        }
        let n = positive(p, &cur)?;
        paid = checked_add(paid, n)?;
        if paid > amount {
            return Err(invalid("repayments_exceed_principal"));
        }
        let raw = text(p, if debt { "paidDate" } else { "returnedDate" })
            .or_else(|| text(p, "date"))
            .ok_or_else(|| invalid("missing_payment_date"))?;
        let payment_key = format!("{key}:payment:{source}");
        let direction = if debt {
            EntryDirection::Gave
        } else {
            EntryDirection::Got
        };
        let pay = insert_payment(
            m.tx,
            &pid,
            direction,
            &cur,
            n,
            &m.day(raw)?,
            text(p, "notes"),
            timestamp(p, ts),
            &payment_key,
        )?;
        m.tx.execute("INSERT INTO allocations(id,payment_id,obligation_id,amount_minor,is_active) VALUES(?1,?2,?3,?4,1)",params![Uuid::new_v4().to_string(),pay,ob,n]).map_err(db)?;
        m.remember(&payment_key, p, &pay, &json!({"parent":key,"date":raw}))?;
    }
    let closed_minor = if closed { amount - paid } else { 0 };
    if closed_minor > 0 {
        m.warn(format!("{key}: Expo marked the remaining balance settled without an itemized payment. Kept the settlement separately."));
    } else if !closed && paid == amount {
        m.warn(format!(
            "{key}: payments fully cover the principal although Expo still marked it open."
        ));
    }
    m.remember(&key,r,&ob,&json!({"closedMinor":closed_minor,"person":pid,"due":due,"date":day,"paidDate":r["paidDate"],"returnedDate":r["returnedDate"],"isPaid":r["isPaid"],"isReturned":r["isReturned"],"reminderEnabled":r["reminderEnabled"],"reminderDaysBefore":r["reminderDaysBefore"]}))
}

fn plan(m: &mut Import<'_, '_>, r: &Value) -> Result<()> {
    let key = format!("sub:{}", required(r, "id")?);
    if m.existing(&key, r)?.is_some() {
        return Ok(());
    }
    let cur = currency(r, &m.default_currency)?;
    let trial = r["isTrial"].as_bool() == Some(true);
    let kind = if trial {
        "trial"
    } else {
        text(r, "kind").unwrap_or("subscription")
    };
    let cycle = if r["isOneOff"] == true {
        "one_off"
    } else {
        match required(r, "billingCycle")? {
            "custom" => "custom_days",
            "weekly" => "weekly",
            "monthly" => "monthly",
            "yearly" => "yearly",
            _ => return Err(invalid("unknown_billing_cycle")),
        }
    };
    let interval = r["customCycleDays"].as_i64();
    if cycle == "custom_days" && interval.unwrap_or_default() <= 0 {
        return Err(invalid("invalid_plan_interval"));
    }
    let trial_end = text(r, "trialEndDate").map(|s| m.day(s)).transpose()?;
    let due = text(r, "expiryDate")
        .or_else(|| text(r, "nextRenewalDate"))
        .or_else(|| text(r, "trialEndDate"))
        .ok_or_else(|| invalid("missing_plan_expiry"))?;
    let due = m.day(due)?;
    let ts = timestamp(r, m.ts);
    let amount = minor(
        r.get("totalPlanAmount")
            .filter(|x| !x.is_null())
            .unwrap_or(&r["amount"]),
        &cur,
    )?;
    let share = minor(
        r.get("myShareAmount")
            .filter(|x| !x.is_null())
            .unwrap_or(&r["amount"]),
        &cur,
    )?;
    let id = Uuid::new_v4().to_string();
    if amount == 0 && trial {
        m.warn(format!(
            "{key}: free trial retained in import history. Set its price before tracking renewals."
        ));
        return m.remember(&key, r, &id, r);
    }
    if amount <= 0 || share < 0 || share > amount {
        return Err(invalid("invalid_plan_amount"));
    }
    let status =
        if r["isCompleted"] == true || r["status"] == "expired" || r["status"] == "cancelled" {
            "ended"
        } else if r["isActive"] == false || r["status"] == "paused" {
            "paused"
        } else {
            "active"
        };
    let leads = rows(r, "reminderDaysBefore")
        .iter()
        .map(|x| {
            x.as_u64()
                .filter(|d| *d <= 365)
                .map(|d| d.to_string())
                .ok_or_else(|| invalid("invalid_lead_days"))
        })
        .collect::<Result<Vec<_>>>()?
        .join(",");
    let mode = if r["reminderEnabled"] == false {
        "off"
    } else if leads.is_empty() {
        "default"
    } else {
        "custom"
    };
    let anchor = r["anchorDay"].as_i64().or_else(|| due[8..].parse().ok());
    let name = required(r, "name")?;
    let category = text(r, "category").unwrap_or(kind);
    m.tx.execute("INSERT INTO plans(id,name,kind,schedule_kind,custom_interval_days,anchor_day,currency,amount_minor,my_share_minor,is_shared,payer_mode,auto_renew_expected,is_trial,trial_end_date,cutoff_local_time,next_due_date,category,note,status,reminder_mode,reminder_lead_days_csv,created_at_epoch_ms,sort_order)
 VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,'self',?11,?12,?13,?14,?15,?16,?17,?18,?19,?20,?21,?22)",params![id,name,kind,cycle,interval,anchor,cur,amount,share,r["isShared"]==true,r["autoRenew"]==true||r["trialAutoCharge"]==true,trial,trial_end,text(r,"cutoffTime"),due,category,text(r,"urlOrNotes").or_else(||text(r,"description")),status,mode,leads,ts,next_sort_order(m.tx)?]).map_err(db)?;
    m.tx.execute("INSERT INTO plan_occurrences(id,plan_id,due_date,expected_amount_minor,status,is_trial_event,created_at_epoch_ms) VALUES(?1,?2,?3,?4,?5,?6,?7)",params![Uuid::new_v4().to_string(),id,due,amount,if status=="ended"{"cancelled"}else{"open"},trial,ts]).map_err(db)?;
    m.remember(&key, r, &id, r)
}

fn preferences(m: &mut Import<'_, '_>, v: &Value) -> Result<()> {
    for key in [
        "customCategories",
        "customizedCategories",
        "accountCustomCategories",
    ] {
        for c in rows(v, key) {
            let id = hash_payload(key, c);
            let k = format!("{key}:{id}");
            if m.existing(&k, c)?.is_none() {
                m.remember(&k, c, &id, c)?;
            }
        }
    }
    let b = &v["monthlyBudget"];
    if !b.is_null() && b != &json!({}) {
        let export_date = text(v, "exportedAt").map(|s| m.day(s)).transpose()?;
        let month = text(b, "monthKey")
            .or_else(|| export_date.as_deref().and_then(|s| s.get(..7)))
            .ok_or_else(|| invalid("budget_missing_month"))?;
        if !month.is_ascii() {
            return Err(invalid("invalid_budget_month"));
        }
        let month = validate_month_key(month)?;
        let cur = currency(b, &m.default_currency)?;
        let mut caps = Vec::new();
        if let Some(amount) = b.get("amount").or_else(|| b.is_number().then_some(b)) {
            caps.push((MONTHLY_BUDGET_SENTINEL, amount));
        }
        if let Some(limits) = b.get("categoryLimits").filter(|x| !x.is_null()) {
            for (k, n) in limits
                .as_object()
                .ok_or_else(|| invalid("invalid_category_limits"))?
            {
                caps.push((k.as_str(), n));
            }
        }
        if caps.is_empty() {
            return Err(invalid("invalid_budget"));
        }
        for (cat, n) in caps {
            let cap = minor(n, &cur)?;
            if cap == 0 {
                continue;
            }
            if cap < 0 || cat.trim().is_empty() {
                return Err(invalid("invalid_budget"));
            }
            let key = format!("budget:{month}:{cur}:{cat}");
            if m.existing(&key, n)?.is_some() {
                continue;
            }
            let id = Uuid::new_v4().to_string();
            let changed=m.tx.execute("INSERT INTO budgets(id,currency,month_key,category,cap_minor,updated_at_epoch_ms) VALUES(?1,?2,?3,?4,?5,?6) ON CONFLICT(currency,month_key,category) DO NOTHING",params![id,cur,month,cat,cap,m.ts]).map_err(db)?;
            if changed == 0 {
                m.warn(format!("Existing {month} {cat} budget retained."));
                continue;
            }
            m.remember(&key, n, &id, &Value::Null)?;
        }
    }
    let s = &v["settings"];
    if !s.is_object() {
        return Ok(());
    }
    let mut settings = json!({});
    for key in [
        "currency",
        "weekStartDay",
        "numberFormat",
        "dateFormat",
        "cardDensityMode",
        "defaultPaymentMethod",
        "autoArchiveSettled",
        "themeMode",
        "accentColor",
        "defaultLaunchTab",
        "privacyModeEnabled",
        "privacyScreenEnabled",
        "dailyRemindersEnabled",
        "notifDebtsEnabled",
        "notifSubscriptionsEnabled",
        "notifCreditsEnabled",
        "notifSpendingEnabled",
        "notifAccountsEnabled",
        "notifSmartTimingEnabled",
        "dailyReminderTime",
        "morningReminderTime",
        "middayReminderTime",
        "notificationPreferences",
        "autoSnapshotEnabled",
        "autoSnapshotFrequency",
        "autoSnapshotTime",
        "encryptedBackupsEnabled",
        "cloudAutoBackupEnabled",
    ] {
        if let Some(value) = s.get(key) {
            settings[key] = value.clone();
        }
    }
    let id = hash_payload("settings", &settings);
    let key = format!("settings:{id}");
    if m.existing(&key, &settings)?.is_some() {
        return Ok(());
    }
    let p = &s["notificationPreferences"];
    let flag = |key: &str, old: &str| p[key].as_bool().or_else(|| s[old].as_bool());
    let time = text(p, "reminderTime")
        .or_else(|| text(s, "dailyReminderTime"))
        .and_then(|t| t.split_once(':'));
    let hour = time.and_then(|(h, _)| h.parse::<i32>().ok());
    let minute = time.and_then(|(_, n)| n.parse::<i32>().ok());
    let changed=m.tx.execute("UPDATE reminder_preferences SET master_enabled=MIN(master_enabled,COALESCE(?1,master_enabled)),bills_recharges_enabled=COALESCE(?2,bills_recharges_enabled),subscriptions_trials_enabled=COALESCE(?3,subscriptions_trials_enabled),debts_i_owe_enabled=COALESCE(?4,debts_i_owe_enabled),credits_owed_to_me_enabled=COALESCE(?5,credits_owed_to_me_enabled),monthly_budget_enabled=COALESCE(?6,monthly_budget_enabled),category_budget_enabled=COALESCE(?7,category_budget_enabled),preferred_hour=COALESCE(?8,preferred_hour),preferred_minute=COALESCE(?9,preferred_minute),generation=generation+1,updated_at_epoch_ms=?10 WHERE id=1 AND (updated_at_epoch_ms=0 OR ?11)",params![flag("masterEnabled","dailyRemindersEnabled"),flag("billsRecharges","notifSubscriptionsEnabled"),flag("subscriptionsTrials","notifSubscriptionsEnabled"),flag("debts","notifDebtsEnabled"),flag("credits","notifCreditsEnabled"),flag("monthlyBudget","notifSpendingEnabled"),flag("categoryBudgets","notifSpendingEnabled"),hour,minute,m.ts,m.replace]).map_err(db)?;
    if changed == 0 {
        m.warn("Kept this device's existing reminder preferences on merge.".into());
    }
    m.remember(&key, &settings, &id, &settings)
}

fn wallet(m: &mut Import<'_, '_>, r: &Value, protected: Option<&Value>) -> Result<()> {
    let src = required(r, "id")?;
    if device_cipher(r) {
        m.result.unreadable_wallet_count += 1;
        m.warn(format!(
            "Wallet {src}: requires the original device key. Re-enter this item."
        ));
        return Ok(());
    }
    let Some(item) = protected.and_then(|p| p["wallet"].get(src)) else {
        m.warn(format!("Wallet {src}: secure device import required."));
        return Ok(());
    };
    let id = required(item, "id")?;
    let inserted=m.tx.execute("INSERT INTO wallet_items(id,category,nickname,issuer,masked_last4,ciphertext_b64,iv_b64,key_alias,aad_version,needs_legacy_review,created_at_epoch_ms,updated_at_epoch_ms) VALUES(?1,?2,?3,?4,?5,?6,?7,'subdebt_wallet_v1',1,1,?8,?9) ON CONFLICT(id) DO NOTHING",params![id,required(item,"category")?,required(item,"label")?,text(item,"issuer"),text(item,"suffix"),required(item,"cipher")?,required(item,"iv")?,timestamp(r,m.ts),m.ts]).map_err(db)?;
    if inserted == 0 {
        m.result.skipped_count += 1;
        m.warn(format!("Existing protected wallet item {src} retained."));
        return Ok(());
    }
    for media in rows(item, "media") {
        let file = required(media, "file")?;
        if file.contains("..")
            || !file
                .bytes()
                .all(|b| b.is_ascii_alphanumeric() || b == b'.' || b == b'-')
        {
            return Err(invalid("invalid_wallet_path"));
        }
        m.result.installed_files.push(file.to_owned());
        m.tx.execute(
            "INSERT INTO wallet_media VALUES(?1,?2,?3,?4,?5,'subdebt_wallet_media_v1',?6,?7,?8)",
            params![
                Uuid::new_v4().to_string(),
                id,
                required(media, "slot")?,
                file,
                required(media, "iv")?,
                required(media, "mime")?,
                media["size"].as_i64(),
                m.ts
            ],
        )
        .map_err(db)?;
    }
    m.result.imported_count += 1;
    Ok(())
}
