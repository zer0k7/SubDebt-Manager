use crate::legacy_adapter_events::{import_finances, reconcile};
use crate::legacy_format::*;
use crate::legacy_records::import_records;
use crate::security_model::{LegacyImportPreview, LegacyImportResult};
use crate::store::{
    backup_schema::CLEAR_ORDER, bump_revision, hash_payload, queue_reminder_refresh, read_revision,
    LedgerStore,
};
use rusqlite::{params, Connection, OptionalExtension, Transaction, TransactionBehavior};
use serde_json::Value;

pub(crate) fn opening_offset(
    conn: &Connection,
    currency: &str,
    account: Option<&str>,
) -> Result<i64> {
    conn.query_row("SELECT COALESCE(SUM(o.amount_minor),0) FROM undated_openings o JOIN accounts a ON a.id=o.account_id WHERE a.currency=?1 AND (?2 IS NULL OR a.id=?2)",params![currency,account],|r|r.get(0)).map_err(db)
}

pub(crate) struct Import<'a, 'db> {
    pub tx: &'a Transaction<'db>,
    pub ts: i64,
    pub default_currency: String,
    pub result: LegacyImportResult,
    pub replace: bool,
    pub zone: Option<chrono_tz::Tz>,
}
impl Import<'_, '_> {
    pub fn calendar(&self, raw: &str) -> Result<(String, Option<String>)> {
        let day = date(raw)?;
        if raw.len() == 10 {
            return Ok((day, None));
        }
        if let Some(zone) = self.zone.filter(|_| raw.ends_with('Z')) {
            let dt = chrono::DateTime::parse_from_rfc3339(raw)
                .map_err(|_| invalid("invalid_activity_timestamp"))?
                .with_timezone(&zone);
            return Ok((
                dt.date_naive().to_string(),
                Some(dt.format("%H:%M").to_string()),
            ));
        }
        Ok((day, raw.get(11..16).map(str::to_owned)))
    }
    pub fn day(&self, raw: &str) -> Result<String> {
        Ok(self.calendar(raw)?.0)
    }

    pub fn warn(&mut self, message: String) {
        self.result.flagged_for_review_count += 1;
        if self.result.warnings.len() < 100 {
            self.result.warnings.push(message);
        }
    }
    pub fn existing(&mut self, key: &str, row: &Value) -> Result<Option<String>> {
        let existing: Option<(String, String)> = self
            .tx
            .query_row(
                "SELECT fingerprint,target_id FROM import_sources WHERE source_key=?1",
                [key],
                |r| Ok((r.get(0)?, r.get(1)?)),
            )
            .optional()
            .map_err(db)?;
        if let Some((fingerprint, id)) = existing {
            if fingerprint != hash_payload("expo", row) {
                return Err(invalid(&format!("changed_record_{key}_merge_blocked")));
            }
            self.result.skipped_count += 1;
            return Ok(Some(id));
        }
        let old: bool = self
            .tx
            .query_row(
                "SELECT EXISTS(SELECT 1 FROM legacy_import_ledger WHERE source_id=?1)",
                [key],
                |r| r.get(0),
            )
            .map_err(db)?;
        if old {
            return Err(invalid("previous_partial_import_use_replace_after_review"));
        }
        Ok(None)
    }
    pub fn remember(&mut self, key: &str, row: &Value, target: &str, extra: &Value) -> Result<()> {
        if target.is_empty() {
            return Err(invalid("missing_import_target"));
        }
        self.tx.execute("INSERT INTO import_sources(id,source_key,fingerprint,target_id,attributes_json) VALUES(?1,?2,?3,?4,?5)",params![hash_payload("expo_key",&key),key,hash_payload("expo",row),target,extra.to_string()]).map_err(db)?;
        self.result.imported_count += 1;
        Ok(())
    }
}

pub fn inspect_legacy_expo_json(raw: &str) -> Result<LegacyImportPreview> {
    let (v, mut p) = parse(raw)?;
    reconcile(&v, &mut p.warnings)?;
    Ok(p)
}
impl LedgerStore {
    pub fn import_legacy_expo_merge(&mut self, raw: &str, ts: i64) -> Result<LegacyImportResult> {
        self.restore_expo(raw, ts, false, None, None)
    }
    pub fn restore_expo(
        &mut self,
        raw: &str,
        ts: i64,
        replace: bool,
        expected_revision: Option<u64>,
        protected: Option<&Value>,
    ) -> Result<LegacyImportResult> {
        let (v, mut preview) = parse(raw)?;
        let accounts = reconcile(&v, &mut preview.warnings)?;
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(db)?;
        if let Some(expected) = expected_revision {
            if read_revision(&tx)? != expected {
                return Err(invalid("ledger_changed_preview_again"));
            }
        }
        if replace {
            if ![
                "accounts",
                "debts",
                "credits",
                "dailySpending",
                "subscriptions",
            ]
            .iter()
            .any(|k| !rows(&v, k).is_empty())
                && rows(&v, "incomeEntries").is_empty()
            {
                return Err(invalid("empty_replace_blocked"));
            }
            tx.execute_batch("PRAGMA defer_foreign_keys=ON; DELETE FROM legacy_import_ledger; DELETE FROM reminder_registry; DELETE FROM reminder_outbox; DELETE FROM budget_alert_state;").map_err(db)?;
            for table in CLEAR_ORDER {
                tx.execute(&format!("DELETE FROM {table}"), [])
                    .map_err(db)?;
            }
        }
        let mut m = Import {
            tx: &tx,
            ts,
            replace,
            zone: protected
                .and_then(|p| text(p, "timezone"))
                .map(|s| {
                    s.parse::<chrono_tz::Tz>()
                        .map_err(|_| invalid("unsupported_device_timezone"))
                })
                .transpose()?,
            default_currency: currency(&v["settings"], "INR")?,
            result: LegacyImportResult {
                installed_files: Vec::new(),
                imported_count: 0,
                skipped_count: 0,
                flagged_for_review_count: 0,
                unreadable_wallet_count: 0,
                warnings: preview.warnings,
            },
        };
        import_finances(&mut m, &v, accounts, protected)?;
        import_records(&mut m, &v, protected)?;
        let result = m.result;
        if replace || result.imported_count > 0 {
            bump_revision(&tx)?;
            queue_reminder_refresh(&tx, "legacy_import", ts)?;
        }
        tx.commit().map_err(db)?;
        Ok(result)
    }
}
