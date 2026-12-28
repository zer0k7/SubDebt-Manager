use std::collections::HashSet;

use rusqlite::types::{Value as SqlValue, ValueRef};
use rusqlite::{params, Connection, OptionalExtension, Transaction, TransactionBehavior};
use serde_json::{json, Map, Value as JsonValue};

use crate::error::LedgerError;
use crate::schema::CURRENT_SCHEMA_VERSION;
use crate::security_model::{NativeBackupPreview, NativeRestoreResult};
use crate::store::{read_revision, LedgerStore};

const MAX_BUNDLE_BYTES: usize = 64 * 1024 * 1024;
const NATIVE_FORMAT_ID: &str = "subdebt_native_backup_v2";
const LEGACY_NATIVE_FORMAT_V1: &str = "subdebt_native_backup_v1";

struct TableSpec {
    name: &'static str,
    columns: &'static [&'static str],
    pk_col: Option<&'static str>,
}

const PORTABLE_ALLOWLIST: &[TableSpec] = &[
    TableSpec { name: "people", columns: &["id", "display_name", "phone", "created_at_epoch_ms", "sort_order"], pk_col: Some("id") },
    TableSpec { name: "obligations", columns: &["id", "person_id", "direction", "currency", "amount_minor", "effective_date", "due_date", "note", "is_opening_balance", "is_voided", "created_at_epoch_ms", "sort_order"], pk_col: Some("id") },
    TableSpec { name: "payments", columns: &["id", "person_id", "direction", "currency", "amount_minor", "effective_date", "note", "is_reversed", "reversed_by_operation_id", "created_at_epoch_ms", "sort_order"], pk_col: Some("id") },
    TableSpec { name: "allocations", columns: &["id", "payment_id", "obligation_id", "amount_minor", "is_active"], pk_col: Some("id") },
    TableSpec { name: "accounts", columns: &["id", "name", "account_type", "currency", "masked_identifier", "opening_balance_minor", "is_archived", "allow_overdraft", "created_at_epoch_ms", "sort_order"], pk_col: Some("id") },
    TableSpec { name: "financial_events", columns: &["id", "event_kind", "currency", "gross_amount_minor", "fee_minor", "effective_date", "category", "note", "related_event_id", "person_obligation_id", "person_payment_id", "is_reversed", "reversed_by_operation_id", "created_at_epoch_ms", "sort_order", "recorded_time_local"], pk_col: Some("id") },
    TableSpec { name: "postings", columns: &["id", "event_id", "account_id", "ledger_bucket", "currency", "delta_minor"], pk_col: Some("id") },
    TableSpec { name: "category_splits", columns: &["id", "event_id", "category", "amount_minor", "is_user_share"], pk_col: Some("id") },
    TableSpec { name: "shared_bill_participants", columns: &["id", "event_id", "person_id", "obligation_id", "amount_minor"], pk_col: Some("id") },
    TableSpec { name: "budgets", columns: &["id", "currency", "month_key", "category", "cap_minor", "updated_at_epoch_ms"], pk_col: Some("id") },
    TableSpec { name: "person_ledger_links", columns: &["id", "event_id", "account_id", "obligation_id", "payment_id", "created_at_epoch_ms"], pk_col: Some("id") },
    TableSpec { name: "plans", columns: &["id", "name", "kind", "schedule_kind", "custom_interval_days", "anchor_day", "currency", "amount_minor", "my_share_minor", "is_shared", "payer_mode", "auto_renew_expected", "is_trial", "trial_end_date", "cutoff_local_time", "next_due_date", "account_id", "category", "note", "status", "reminder_mode", "reminder_lead_days_csv", "created_at_epoch_ms", "sort_order"], pk_col: Some("id") },
    TableSpec { name: "plan_occurrences", columns: &["id", "plan_id", "due_date", "period_start_date", "period_end_date", "expected_amount_minor", "paid_minor", "status", "is_trial_event", "created_at_epoch_ms"], pk_col: Some("id") },
    TableSpec { name: "plan_payment_links", columns: &["id", "occurrence_id", "event_id", "amount_minor", "created_via_plan", "is_active", "created_at_epoch_ms"], pk_col: Some("id") },
    TableSpec { name: "plan_lifecycle_events", columns: &["plan_id", "operation_id", "action", "detail", "created_at_epoch_ms"], pk_col: None },
    TableSpec { name: "receipt_attachments", columns: &["id", "event_id", "relative_path", "mime_type", "byte_size", "display_name", "created_at_epoch_ms"], pk_col: Some("id") },
    TableSpec { name: "manual_fx_rates", columns: &["base_currency", "quote_currency", "rate_scaled", "as_of_date", "note", "updated_at_epoch_ms"], pk_col: None },
    TableSpec { name: "report_presets", columns: &["id", "name", "config_json", "updated_at_epoch_ms"], pk_col: Some("id") },
    TableSpec { name: "operations", columns: &["operation_id", "command_kind", "payload_hash", "result_json", "revision", "created_at_epoch_ms"], pk_col: Some("operation_id") },
];

const CLEAR_ORDER: &[&str] = &[
    "receipt_attachments",
    "plan_lifecycle_events",
    "plan_payment_links",
    "plan_occurrences",
    "plans",
    "person_ledger_links",
    "budgets",
    "shared_bill_participants",
    "category_splits",
    "postings",
    "csv_import_rows",
    "csv_import_batches",
    "financial_events",
    "allocations",
    "payments",
    "obligations",
    "accounts",
    "people",
    "manual_fx_rates",
    "report_presets",
    "revisions",
    "operations",
];

pub(crate) fn export_allowlisted_tables(conn: &Connection) -> Result<JsonValue, LedgerError> {
    let mut root = Map::new();
    for spec in PORTABLE_ALLOWLIST {
        let cols_sql = spec.columns.join(", ");
        let sql = format!("SELECT {cols_sql} FROM {}", spec.name);
        let mut stmt = conn.prepare(&sql).map_err(|_| LedgerError::storage("export_prep_failed"))?;
        let rows = stmt
            .query_map([], |row| {
                let mut arr = Vec::with_capacity(spec.columns.len());
                for idx in 0..spec.columns.len() {
                    arr.push(value_ref_to_json(row.get_ref(idx)?));
                }
                Ok(JsonValue::Array(arr))
            })
            .map_err(|_| LedgerError::storage("export_query_failed"))?;
        let collected = rows
            .collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("export_row_failed"))?;
        root.insert(spec.name.to_string(), JsonValue::Array(collected));
    }
    Ok(JsonValue::Object(root))
}

pub(crate) fn export_portable_reminder_prefs(conn: &Connection) -> Result<JsonValue, LedgerError> {
    let row = conn.query_row(
        "SELECT bills_recharges_enabled, subscriptions_trials_enabled, debts_i_owe_enabled,
                credits_owed_to_me_enabled, monthly_budget_enabled, category_budget_enabled,
                preferred_hour, preferred_minute, timezone_id
         FROM reminder_preferences WHERE id = 1",
        [],
        |r| {
            Ok(json!({
                "bills_recharges_enabled": r.get::<_, i64>(0)? != 0,
                "subscriptions_trials_enabled": r.get::<_, i64>(1)? != 0,
                "debts_i_owe_enabled": r.get::<_, i64>(2)? != 0,
                "credits_owed_to_me_enabled": r.get::<_, i64>(3)? != 0,
                "monthly_budget_enabled": r.get::<_, i64>(4)? != 0,
                "category_budget_enabled": r.get::<_, i64>(5)? != 0,
                "preferred_hour": r.get::<_, i64>(6)?,
                "preferred_minute": r.get::<_, i64>(7)?,
                "timezone_id": r.get::<_, String>(8)?,
            }))
        },
    ).optional().map_err(|_| LedgerError::storage("export_prefs_failed"))?;
    Ok(row.unwrap_or(JsonValue::Null))
}

fn value_ref_to_json(val: ValueRef<'_>) -> JsonValue {
    match val {
        ValueRef::Null => JsonValue::Null,
        ValueRef::Integer(i) => JsonValue::from(i),
        ValueRef::Real(f) => JsonValue::from(f),
        ValueRef::Text(bytes) => JsonValue::String(String::from_utf8_lossy(bytes).into_owned()),
        ValueRef::Blob(_) => JsonValue::Null,
    }
}

fn json_to_sql(val: &JsonValue) -> Result<SqlValue, LedgerError> {
    match val {
        JsonValue::Null => Ok(SqlValue::Null),
        JsonValue::Bool(b) => Ok(SqlValue::Integer(if *b { 1 } else { 0 })),
        JsonValue::Number(n) => {
            if let Some(i) = n.as_i64() { Ok(SqlValue::Integer(i)) }
            else if let Some(f) = n.as_f64() { Ok(SqlValue::Real(f)) }
            else { Err(LedgerError::validation("backup_number_overflow")) }
        }
        JsonValue::String(s) => Ok(SqlValue::Text(s.clone())),
        JsonValue::Array(_) | JsonValue::Object(_) => Err(LedgerError::validation("backup_invalid_cell")),
    }
}

fn parse_and_validate_bundle(raw_json: &str) -> Result<(JsonValue, String), LedgerError> {
    if raw_json.len() > MAX_BUNDLE_BYTES {
        return Err(LedgerError::validation("backup_too_large"));
    }
    let root: JsonValue = serde_json::from_str(raw_json).map_err(|_| LedgerError::validation("backup_invalid_json"))?;
    let format = root.get("format").and_then(|v| v.as_str()).unwrap_or("").to_string();
    if format != NATIVE_FORMAT_ID && format != LEGACY_NATIVE_FORMAT_V1 {
        return Err(LedgerError::validation("backup_unsupported_format"));
    }
    let schema_version = root.get("schema_version").and_then(|v| v.as_i64()).unwrap_or(0);
    if schema_version < 1 || schema_version > CURRENT_SCHEMA_VERSION {
        return Err(LedgerError::validation("backup_unsupported_schema"));
    }
    if let Some(tables) = root.get("raw_tables").and_then(|v| v.as_object()) {
        for spec in PORTABLE_ALLOWLIST {
            if let Some(rows) = tables.get(spec.name).and_then(|v| v.as_array()) {
                let mut seen = HashSet::new();
                for row in rows {
                    let cells = row.as_array().ok_or_else(|| LedgerError::validation("backup_row_shape"))?;
                    if cells.len() != spec.columns.len() {
                        return Err(LedgerError::validation("backup_col_mismatch"));
                    }
                    if spec.pk_col.is_some() {
                        let pk = cells[0].as_str().ok_or_else(|| LedgerError::validation("backup_missing_id"))?;
                        if pk.trim().is_empty() || pk.contains("..") || !seen.insert(pk.to_string()) {
                            return Err(LedgerError::validation("backup_duplicate_or_invalid_id"));
                        }
                    }
                }
            }
        }
    }
    Ok((root, format))
}

fn count_existing_id(conn: &Connection, table: &str, id: &str) -> bool {
    let sql = format!("SELECT 1 FROM {table} WHERE id = ?1 LIMIT 1");
    conn.query_row(&sql, params![id], |r| r.get::<_, i64>(0))
        .optional().ok().flatten().is_some()
}

fn table_row_count(root: &JsonValue, name: &str) -> u32 {
    root.get("raw_tables").and_then(|t| t.get(name)).and_then(|v| v.as_array()).map(|a| a.len() as u32)
        .unwrap_or_else(|| root.get(name).and_then(|v| v.as_array()).map(|a| a.len() as u32).unwrap_or(0))
}

fn insert_rows(tx: &Transaction<'_>, spec: &TableSpec, rows: &[JsonValue], ignore_conflicts: bool) -> Result<(u32, u32), LedgerError> {
    let cols_sql = spec.columns.join(", ");
    let placeholders = (1..=spec.columns.len()).map(|i| format!("?{i}")).collect::<Vec<_>>().join(", ");
    let verb = if ignore_conflicts { "INSERT OR IGNORE" } else { "INSERT" };
    let sql = format!("{verb} INTO {} ({cols_sql}) VALUES ({placeholders})", spec.name);
    let mut inserted = 0u32;
    let mut skipped = 0u32;
    let mut stmt = tx.prepare(&sql).map_err(|_| LedgerError::storage("restore_prep_failed"))?;
    for row in rows {
        let cells = row.as_array().ok_or_else(|| LedgerError::validation("backup_row_shape"))?;
        let mut params_vec = Vec::with_capacity(cells.len());
        for cell in cells { params_vec.push(json_to_sql(cell)?); }
        let changed = stmt.execute(rusqlite::params_from_iter(params_vec))
            .map_err(|_| LedgerError::storage("restore_insert_failed"))?;
        if changed > 0 { inserted += 1; } else { skipped += 1; }
    }
    Ok((inserted, skipped))
}

impl LedgerStore {
    pub fn preview_native_backup_bundle(&self, raw_json: &str) -> Result<NativeBackupPreview, LedgerError> {
        let (root, format) = parse_and_validate_bundle(raw_json)?;
        let has_full_tables = root.get("raw_tables").and_then(|v| v.as_object()).is_some();
        let includes_wallet = root.get("includes_portable_wallet").and_then(|v| v.as_bool())
            .or_else(|| root.get("includes_wallet").and_then(|v| v.as_bool()))
            .unwrap_or(false);
        let mut warnings = Vec::new();
        if !has_full_tables {
            warnings.push("Summary-only archive detected; full table restore requires a portable v2 archive.".to_string());
        }
        if !includes_wallet {
            warnings.push("Wallet items are not included in this archive; existing wallet stays untouched.".to_string());
        }
        let mut conflicts = 0u32;
        if let Some(tables) = root.get("raw_tables").and_then(|v| v.as_object()) {
            for t in ["people", "accounts", "financial_events", "plans"] {
                if let Some(rows) = tables.get(t).and_then(|v| v.as_array()) {
                    for row in rows {
                        if let Some(id) = row.get(0).and_then(|v| v.as_str()) {
                            if count_existing_id(&self.conn, t, id) { conflicts += 1; }
                        }
                    }
                }
            }
        }
        Ok(NativeBackupPreview {
            format,
            schema_version: root.get("schema_version").and_then(|v| v.as_i64()).unwrap_or(0),
            db_revision: root.get("db_revision").and_then(|v| v.as_u64()).unwrap_or(0),
            includes_wallet,
            has_full_tables,
            people_count: table_row_count(&root, "people"),
            accounts_count: table_row_count(&root, "accounts"),
            events_count: table_row_count(&root, "financial_events"),
            plans_count: table_row_count(&root, "plans"),
            wallet_items_count: root.get("portable_wallet_count").and_then(|v| v.as_u64()).map(|v| v as u32)
                .unwrap_or_else(|| table_row_count(&root, "wallet_items")),
            receipts_count: table_row_count(&root, "receipt_attachments"),
            operations_count: table_row_count(&root, "operations"),
            conflict_count: conflicts,
            warnings,
        })
    }

    pub fn restore_native_backup_bundle(&mut self, raw_json: &str, mode: &str, _ts: i64) -> Result<NativeRestoreResult, LedgerError> {
        let (root, _) = parse_and_validate_bundle(raw_json)?;
        let is_replace = match mode {
            "replace" => true,
            "merge" => false,
            _ => return Err(LedgerError::validation("invalid_restore_mode")),
        };
        let tables = root.get("raw_tables").and_then(|v| v.as_object())
            .ok_or_else(|| LedgerError::validation("backup_missing_raw_tables"))?;
        let mut warnings = Vec::new();
        let tx = self.conn.transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("restore_tx_begin"))?;
        tx.execute_batch("PRAGMA defer_foreign_keys = ON;")
            .map_err(|_| LedgerError::storage("restore_defer_fk"))?;

        let mut replaced_tables = 0u32;
        if is_replace {
            for name in CLEAR_ORDER {
                tx.execute(&format!("DELETE FROM {name}"), [])
                    .map_err(|_| LedgerError::storage("restore_clear_failed"))?;
                replaced_tables += 1;
            }
            tx.execute("DELETE FROM reminder_registry", []).map_err(|_| LedgerError::storage("restore_clear_rem"))?;
            tx.execute("DELETE FROM reminder_outbox", []).map_err(|_| LedgerError::storage("restore_clear_outbox"))?;
            warnings.push("Local PIN, unlock state, and master reminder Off setting were preserved.".to_string());
        }

        let mut inserted_rows = 0u32;
        let mut skipped_rows = 0u32;
        for spec in PORTABLE_ALLOWLIST {
            let Some(rows) = tables.get(spec.name).and_then(|v| v.as_array()) else { continue };
            let (ins, skip) = insert_rows(&tx, spec, rows, !is_replace)?;
            inserted_rows += ins;
            skipped_rows += skip;
        }

        if let Some(prefs) = root.get("portable_preferences").and_then(|v| v.as_object()) {
            if let Some(tz) = prefs.get("timezone_id").and_then(|v| v.as_str()) {
                let hour = prefs.get("preferred_hour").and_then(|v| v.as_i64()).unwrap_or(9).clamp(0, 23);
                let minute = prefs.get("preferred_minute").and_then(|v| v.as_i64()).unwrap_or(0).clamp(0, 59);
                tx.execute(
                    "UPDATE reminder_preferences SET preferred_hour = ?1, preferred_minute = ?2, timezone_id = ?3 WHERE id = 1",
                    params![hour, minute, tz],
                ).map_err(|_| LedgerError::storage("restore_prefs_failed"))?;
            }
        }

        let backup_rev = root.get("db_revision").and_then(|v| v.as_u64()).unwrap_or(1);
        let current_rev = read_revision(&tx).unwrap_or(0);
        let next_rev = if is_replace { backup_rev.max(current_rev + 1) } else { current_rev + 1 };
        tx.execute("UPDATE meta SET value = ?1 WHERE key = 'db_revision'", params![next_rev.to_string()])
            .map_err(|_| LedgerError::storage("restore_rev_update"))?;
        tx.commit().map_err(|_| LedgerError::storage("restore_commit_failed"))?;

        Ok(NativeRestoreResult {
            mode: mode.to_string(),
            inserted_rows,
            skipped_rows,
            replaced_tables,
            restored_revision: next_rev,
            warnings,
        })
    }
}
