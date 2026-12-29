use rusqlite::{params, OptionalExtension};
use serde_json::Value;

use crate::error::LedgerError;
use crate::legacy_adapter_events::import_events_and_wallet;
use crate::model::{
    CreatePersonCommand, EntryDirection, OverpaymentChoice, RecordEntryCommand, SettlementMode,
};
use crate::money_model::{AccountType, CreateAccountCommand};
use crate::plans_model::{CreatePlanCommand, ItemReminderMode, PlanKind, PlanScheduleKind};
use crate::security_model::{LegacyImportPreview, LegacyImportResult};
use crate::store::LedgerStore;

pub(crate) struct LegacyRecord<'a> {
    pub source_kind: &'a str,
    pub source_id: &'a str,
    pub target_table: &'a str,
    pub target_id: Option<&'a str>,
    pub disposition: &'a str,
    pub note: Option<&'a str>,
    pub ts: i64,
}

fn arr_len(v: &Value, key: &str) -> usize {
    v.get(key)
        .and_then(|x| x.as_array())
        .map(|a| a.len())
        .unwrap_or(0)
}

fn count_embedded_payments(v: &Value, key: &str) -> usize {
    v.get(key)
        .and_then(|x| x.as_array())
        .map(|items| items.iter().map(|it| arr_len(it, "payments")).sum())
        .unwrap_or(0)
}

pub fn inspect_legacy_expo_json(raw_json: &str) -> Result<LegacyImportPreview, LedgerError> {
    let v: Value = serde_json::from_str(raw_json)
        .map_err(|_| LedgerError::validation("invalid_legacy_json"))?;
    let schema = v.get("schemaVersion").and_then(|x| x.as_i64()).unwrap_or(0);
    if schema <= 0 || v.get("debts").is_none() && v.get("accounts").is_none() {
        return Err(LedgerError::validation("unsupported_legacy_format"));
    }
    let version = v
        .get("version")
        .and_then(|x| x.as_str())
        .unwrap_or("unknown")
        .to_string();
    let mut warnings = Vec::new();
    let wallet_count = arr_len(&v, "walletItems") as u32;
    let has_plaintext_wallet = v
        .get("walletItems")
        .and_then(|x| x.as_array())
        .map(|arr| {
            arr.iter().any(|w| {
                let num = w.get("cardNumber").and_then(|x| x.as_str()).unwrap_or("");
                !num.is_empty() && !num.starts_with("enc_v")
            })
        })
        .unwrap_or(false);
    if has_plaintext_wallet {
        warnings.push("Legacy file contains readable wallet fields. Original file stays readable outside SubDebt.".to_string());
    }
    if v.get("settings")
        .and_then(|s| s.get("securityPinCode"))
        .is_some()
    {
        warnings.push(
            "Legacy security PIN is excluded and will never be imported or exported.".to_string(),
        );
    }
    if arr_len(&v, "dailySpending") > 0 && arr_len(&v, "accountTransactions") > 0 {
        warnings.push("Spending rows and passbook events are imported separately without inferring links by amount/date.".to_string());
    }
    Ok(LegacyImportPreview {
        source_version: version,
        source_schema_version: schema,
        subscriptions_count: arr_len(&v, "subscriptions") as u32,
        debts_count: arr_len(&v, "debts") as u32,
        credits_count: arr_len(&v, "credits") as u32,
        embedded_payments_count: (count_embedded_payments(&v, "debts")
            + count_embedded_payments(&v, "credits")) as u32,
        expenses_count: arr_len(&v, "dailySpending") as u32,
        incomes_count: arr_len(&v, "incomeEntries") as u32,
        accounts_count: arr_len(&v, "accounts") as u32,
        passbook_count: arr_len(&v, "accountTransactions") as u32,
        wallet_items_count: wallet_count,
        custom_categories_count: arr_len(&v, "customCategories") as u32,
        warnings,
        has_plaintext_wallet,
    })
}

impl LedgerStore {
    pub fn import_legacy_expo_merge(
        &mut self,
        raw_json: &str,
        ts: i64,
    ) -> Result<LegacyImportResult, LedgerError> {
        let preview = inspect_legacy_expo_json(raw_json)?;
        let v: Value = serde_json::from_str(raw_json)
            .map_err(|_| LedgerError::validation("invalid_legacy_json"))?;
        let (mut imported, mut skipped, mut flagged, mut unreadable_wallet) =
            (0u32, 0u32, 0u32, 0u32);
        let mut warnings = preview.warnings;
        let source_kind = "expo_schema_7";

        let mut account_map: std::collections::HashMap<String, String> =
            std::collections::HashMap::new();
        if let Some(accs) = v.get("accounts").and_then(|x| x.as_array()) {
            for a in accs {
                let src_id = a
                    .get("id")
                    .and_then(|x| x.as_str())
                    .unwrap_or("")
                    .to_string();
                if src_id.is_empty() {
                    continue;
                }
                if let Some(existing) = self.lookup_legacy(source_kind, &format!("acc:{src_id}"))? {
                    account_map.insert(src_id, existing);
                    skipped += 1;
                    continue;
                }
                let name = a
                    .get("name")
                    .and_then(|x| x.as_str())
                    .unwrap_or("Account")
                    .to_string();
                let bal = a
                    .get("initialBalance")
                    .and_then(|x| x.as_f64())
                    .unwrap_or(0.0);
                let kind = match a
                    .get("accountType")
                    .and_then(|x| x.as_str())
                    .unwrap_or("bank")
                {
                    "cash" => AccountType::Cash,
                    "wallet" => AccountType::Wallet,
                    "savings" => AccountType::Savings,
                    _ => AccountType::Bank,
                };
                if let Ok(res) = self.create_account(&CreateAccountCommand {
                    operation_id: format!("leg:acc:{src_id}"),
                    name,
                    account_type: kind,
                    currency: "INR".into(),
                    masked_identifier: None,
                    opening_balance_input: format!("{:.2}", bal),
                    effective_date: "2026-01-01".into(),
                    allow_overdraft: true,
                    created_at_epoch_ms: ts,
                }) {
                    if let Some(new_id) = res.created_entity_id {
                        self.record_legacy(&LegacyRecord {
                            source_kind,
                            source_id: &format!("acc:{src_id}"),
                            target_table: "accounts",
                            target_id: Some(&new_id),
                            disposition: "imported",
                            note: None,
                            ts,
                        })?;
                        account_map.insert(src_id, new_id);
                        imported += 1;
                    }
                }
            }
        }

        if let Some(subs) = v.get("subscriptions").and_then(|x| x.as_array()) {
            for s in subs {
                let src_id = s
                    .get("id")
                    .and_then(|x| x.as_str())
                    .unwrap_or("")
                    .to_string();
                if src_id.is_empty() {
                    continue;
                }
                if self
                    .lookup_legacy(source_kind, &format!("sub:{src_id}"))?
                    .is_some()
                {
                    skipped += 1;
                    continue;
                }
                let is_trial = s.get("isTrial").and_then(|x| x.as_bool()).unwrap_or(false);
                let cycle = s
                    .get("billingCycle")
                    .and_then(|x| x.as_str())
                    .unwrap_or("monthly");
                let sched = match cycle {
                    "yearly" => PlanScheduleKind::Yearly,
                    "weekly" => PlanScheduleKind::Weekly,
                    _ => PlanScheduleKind::Monthly,
                };
                let amt = s
                    .get("amount")
                    .and_then(|x| x.as_f64())
                    .unwrap_or(1.0)
                    .max(0.01);
                let due = s
                    .get("nextRenewalDate")
                    .and_then(|x| x.as_str())
                    .unwrap_or("2027-01-01")
                    .chars()
                    .take(10)
                    .collect::<String>();
                if let Ok(res) = self.create_plan(&CreatePlanCommand {
                    operation_id: format!("leg:sub:{src_id}"),
                    name: s
                        .get("name")
                        .and_then(|x| x.as_str())
                        .unwrap_or("Plan")
                        .into(),
                    kind: if is_trial {
                        PlanKind::Trial
                    } else {
                        PlanKind::Subscription
                    },
                    schedule_kind: sched,
                    custom_interval_days: None,
                    currency: "INR".into(),
                    amount_input: format!("{:.2}", amt),
                    my_share_input: None,
                    is_shared: false,
                    payer_mode: "self".into(),
                    auto_renew_expected: true,
                    is_trial,
                    trial_end_date: None,
                    cutoff_local_time: None,
                    first_due_date: due,
                    account_id: None,
                    category: "Subscriptions".into(),
                    note: None,
                    reminder_mode: ItemReminderMode::Default,
                    reminder_lead_days: vec![],
                    created_at_epoch_ms: ts,
                }) {
                    self.record_legacy(&LegacyRecord {
                        source_kind,
                        source_id: &format!("sub:{src_id}"),
                        target_table: "plans",
                        target_id: res.created_entity_id.as_deref(),
                        disposition: "imported",
                        note: None,
                        ts,
                    })?;
                    imported += 1;
                }
            }
        }

        for (key, dir, date_field, flag_field) in [
            ("debts", EntryDirection::Got, "takenDate", "isPaid"),
            ("credits", EntryDirection::Gave, "lentDate", "isReturned"),
        ] {
            if let Some(items) = v.get(key).and_then(|x| x.as_array()) {
                for it in items {
                    let src_id = it
                        .get("id")
                        .and_then(|x| x.as_str())
                        .unwrap_or("")
                        .to_string();
                    if src_id.is_empty() {
                        continue;
                    }
                    if self
                        .lookup_legacy(source_kind, &format!("{key}:{src_id}"))?
                        .is_some()
                    {
                        skipped += 1;
                        continue;
                    }
                    let pname = it
                        .get("personName")
                        .and_then(|x| x.as_str())
                        .unwrap_or("Contact");
                    let pid = self
                        .create_person(&CreatePersonCommand {
                            operation_id: format!("leg:per:{key}:{src_id}"),
                            display_name: pname.into(),
                            phone: None,
                            created_at_epoch_ms: ts,
                        })?
                        .created_entity_id
                        .unwrap_or_default();
                    let amt = it.get("amount").and_then(|x| x.as_f64()).unwrap_or(0.0);
                    let eff = it
                        .get(date_field)
                        .and_then(|x| x.as_str())
                        .unwrap_or("2026-01-01")
                        .chars()
                        .take(10)
                        .collect::<String>();
                    let _ = self.record_entry(&RecordEntryCommand {
                        operation_id: format!("leg:ob:{key}:{src_id}"),
                        person_id: pid.clone(),
                        direction: dir,
                        currency: "INR".into(),
                        amount_input: format!("{:.2}", amt.max(0.01)),
                        effective_date: eff,
                        due_date: None,
                        note: it
                            .get("purpose")
                            .and_then(|x| x.as_str())
                            .map(|s| s.to_string()),
                        is_opening_balance: false,
                        settlement_mode: SettlementMode::NewObligation,
                        target_obligation_id: None,
                        overpayment_choice: OverpaymentChoice::Reject,
                        created_at_epoch_ms: ts,
                    });
                    let pays = it
                        .get("payments")
                        .and_then(|x| x.as_array())
                        .cloned()
                        .unwrap_or_default();
                    let paid_sum: f64 = pays
                        .iter()
                        .map(|p| p.get("amount").and_then(|x| x.as_f64()).unwrap_or(0.0))
                        .sum();
                    for (pidx, pay) in pays.iter().enumerate() {
                        let pamt = pay.get("amount").and_then(|x| x.as_f64()).unwrap_or(0.0);
                        let pdate = pay
                            .get("date")
                            .and_then(|x| x.as_str())
                            .unwrap_or("2026-01-01")
                            .chars()
                            .take(10)
                            .collect::<String>();
                        let opp_dir = if dir == EntryDirection::Got {
                            EntryDirection::Gave
                        } else {
                            EntryDirection::Got
                        };
                        let _ = self.record_entry(&RecordEntryCommand {
                            operation_id: format!("leg:pay:{key}:{src_id}:{pidx}"),
                            person_id: pid.clone(),
                            direction: opp_dir,
                            currency: "INR".into(),
                            amount_input: format!("{:.2}", pamt.max(0.01)),
                            effective_date: pdate,
                            due_date: None,
                            note: None,
                            is_opening_balance: false,
                            settlement_mode: SettlementMode::FifoOldestFirst,
                            target_obligation_id: None,
                            overpayment_choice: OverpaymentChoice::CreateOppositeObligation,
                            created_at_epoch_ms: ts + pidx as i64,
                        });
                    }
                    let marked_done = it
                        .get(flag_field)
                        .and_then(|x| x.as_bool())
                        .unwrap_or(false);
                    if marked_done && paid_sum + 0.01 < amt {
                        flagged += 1;
                        self.record_legacy(&LegacyRecord {
                            source_kind,
                            source_id: &format!("{key}:{src_id}"),
                            target_table: "obligations",
                            target_id: Some(&pid),
                            disposition: "review_flag_mismatch",
                            note: Some("Settled flag disagrees with payment sum; no synthetic payment invented."),
                            ts,
                        })?;
                    } else {
                        self.record_legacy(&LegacyRecord {
                            source_kind,
                            source_id: &format!("{key}:{src_id}"),
                            target_table: "obligations",
                            target_id: Some(&pid),
                            disposition: "imported",
                            note: None,
                            ts,
                        })?;
                    }
                    imported += 1;
                }
            }
        }

        import_events_and_wallet(
            self,
            &v,
            source_kind,
            &account_map,
            ts,
            &mut imported,
            &mut skipped,
            &mut flagged,
            &mut unreadable_wallet,
            &mut warnings,
        )?;

        Ok(LegacyImportResult {
            imported_count: imported,
            skipped_count: skipped,
            flagged_for_review_count: flagged,
            unreadable_wallet_count: unreadable_wallet,
            warnings,
        })
    }

    pub(crate) fn has_legacy(
        &self,
        source_kind: &str,
        source_id: &str,
    ) -> Result<bool, LedgerError> {
        let found: Option<i64> = self
            .conn
            .query_row(
                "SELECT 1 FROM legacy_import_ledger WHERE source_kind = ?1 AND source_id = ?2",
                params![source_kind, source_id],
                |r| r.get(0),
            )
            .optional()
            .map_err(|_| LedgerError::storage("lookup_legacy_failed"))?;
        Ok(found.is_some())
    }

    pub(crate) fn lookup_legacy(
        &self,
        source_kind: &str,
        source_id: &str,
    ) -> Result<Option<String>, LedgerError> {
        let row: Option<Option<String>> = self.conn.query_row(
            "SELECT target_id FROM legacy_import_ledger WHERE source_kind = ?1 AND source_id = ?2",
            params![source_kind, source_id], |r| r.get(0),
        ).optional().map_err(|_| LedgerError::storage("lookup_legacy_failed"))?;
        Ok(row.flatten())
    }

    pub(crate) fn record_legacy(&self, rec: &LegacyRecord<'_>) -> Result<(), LedgerError> {
        self.conn.execute(
            "INSERT OR REPLACE INTO legacy_import_ledger (source_kind, source_id, target_table, target_id, disposition, note, imported_at_epoch_ms) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
            params![rec.source_kind, rec.source_id, rec.target_table, rec.target_id, rec.disposition, rec.note, rec.ts],
        ).map_err(|_| LedgerError::storage("record_legacy_failed"))?;
        Ok(())
    }
}
