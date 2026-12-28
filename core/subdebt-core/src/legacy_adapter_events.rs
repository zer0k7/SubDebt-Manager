use std::collections::HashMap;

use serde_json::Value;

use crate::error::LedgerError;
use crate::money_model::{RecordExpenseCommand, RecordIncomeCommand};
use crate::store::LedgerStore;

#[allow(clippy::too_many_arguments)]
pub(crate) fn import_events_and_wallet(
    store: &mut LedgerStore,
    v: &Value,
    source_kind: &str,
    account_map: &HashMap<String, String>,
    ts: i64,
    imported: &mut u32,
    skipped: &mut u32,
    flagged: &mut u32,
    unreadable_wallet: &mut u32,
    warnings: &mut Vec<String>,
) -> Result<(), LedgerError> {
        if let Some(default_acc) = account_map.values().next().cloned() {
            if let Some(exps) = v.get("dailySpending").and_then(|x| x.as_array()) {
                for e in exps {
                    let src_id = e
                        .get("id")
                        .and_then(|x| x.as_str())
                        .unwrap_or("")
                        .to_string();
                    if src_id.is_empty()
                        || self
                            .lookup_legacy(source_kind, &format!("exp:{src_id}"))?
                            .is_some()
                    {
                        *skipped += 1;
                        continue;
                    }
                    let amt = e
                        .get("amount")
                        .and_then(|x| x.as_f64())
                        .unwrap_or(0.01)
                        .max(0.01);
                    let dt = e
                        .get("spentAt")
                        .and_then(|x| x.as_str())
                        .unwrap_or("2026-12-01")
                        .chars()
                        .take(10)
                        .collect::<String>();
                    let _ = store.record_expense(&RecordExpenseCommand {
                        operation_id: format!("leg:exp:{src_id}"),
                        account_id: default_acc.clone(),
                        currency: "INR".into(),
                        amount_input: format!("{:.2}", amt),
                        effective_date: dt,
                        category: e
                            .get("category")
                            .and_then(|x| x.as_str())
                            .unwrap_or("General")
                            .into(),
                        note: e
                            .get("title")
                            .and_then(|x| x.as_str())
                            .map(|s| s.to_string()),
                        splits: vec![],
                        created_at_epoch_ms: ts,
                    });
                    store.record_legacy(
                        source_kind,
                        &format!("exp:{src_id}"),
                        "financial_events",
                        None,
                        "imported_unlinked",
                        Some("Preserved without inferring passbook withdrawal link."),
                        ts,
                    )?;
                    *imported += 1;
                }
            }
            if let Some(incs) = v.get("incomeEntries").and_then(|x| x.as_array()) {
                for inc in incs {
                    let src_id = inc
                        .get("id")
                        .and_then(|x| x.as_str())
                        .unwrap_or("")
                        .to_string();
                    if src_id.is_empty()
                        || self
                            .lookup_legacy(source_kind, &format!("inc:{src_id}"))?
                            .is_some()
                    {
                        *skipped += 1;
                        continue;
                    }
                    let amt = inc
                        .get("amount")
                        .and_then(|x| x.as_f64())
                        .unwrap_or(0.01)
                        .max(0.01);
                    let dt = inc
                        .get("date")
                        .and_then(|x| x.as_str())
                        .unwrap_or("2026-12-01")
                        .chars()
                        .take(10)
                        .collect::<String>();
                    let _ = store.record_income(&RecordIncomeCommand {
                        operation_id: format!("leg:inc:{src_id}"),
                        account_id: default_acc.clone(),
                        currency: "INR".into(),
                        amount_input: format!("{:.2}", amt),
                        effective_date: dt,
                        category: inc
                            .get("source")
                            .and_then(|x| x.as_str())
                            .unwrap_or("Income")
                            .into(),
                        note: None,
                        created_at_epoch_ms: ts,
                    });
                    store.record_legacy(
                        source_kind,
                        &format!("inc:{src_id}"),
                        "financial_events",
                        None,
                        "imported",
                        None,
                        ts,
                    )?;
                    *imported += 1;
                }
            }
        }

        if let Some(ws) = v.get("walletItems").and_then(|x| x.as_array()) {
            for w in ws {
                let src_id = w
                    .get("id")
                    .and_then(|x| x.as_str())
                    .unwrap_or("")
                    .to_string();
                if src_id.is_empty() {
                    continue;
                }
                let num = w.get("cardNumber").and_then(|x| x.as_str()).unwrap_or("");
                if num.starts_with("enc_v") {
                    *unreadable_wallet += 1;
                    store.record_legacy(
                        source_kind,
                        &format!("wal:{src_id}"),
                        "wallet_items",
                        None,
                        "unreadable_legacy_cipher",
                        Some("Requires legacy SecureStore key or owner re-entry."),
                        ts,
                    )?;
                } else if !self
                    .lookup_legacy(source_kind, &format!("wal:{src_id}"))?
                    .is_some()
                {
                    store.record_legacy(source_kind, &format!("wal:{src_id}"), "wallet_items", None, "staged_for_reencryption", Some("Wallet item requires authenticated Keystore encryption before storage."), ts)?;
                    *flagged += 1;
                }
            }
            if *unreadable_wallet > 0 {
                warnings.push(format!("{} wallet items use legacy enc_v1/v2 cipher and cannot be decrypted without the original Expo device key.", *unreadable_wallet));
            }
        }

    Ok(())
}
