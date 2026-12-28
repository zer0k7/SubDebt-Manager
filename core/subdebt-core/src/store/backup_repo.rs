use rusqlite::{params, TransactionBehavior};
use serde_json::json;
use sha2::{Digest, Sha256};

use crate::error::LedgerError;
use crate::plans_queries::load_all_plans;
use crate::schema::CURRENT_SCHEMA_VERSION;
use crate::security_model::{BackupBundlePayload, BackupSnapshotRecord, CloudSyncStateRecord};
use crate::store::backup_restore::{export_allowlisted_tables, export_portable_reminder_prefs};
use crate::store::money_queries::load_all_account_summaries;
use crate::store::people_queries::load_all_people;
use crate::store::{read_revision, LedgerStore};

impl LedgerStore {
    pub fn build_backup_bundle(
        &self,
        includes_wallet: bool,
        today_date: &str,
    ) -> Result<BackupBundlePayload, LedgerError> {
        let revision = read_revision(&self.conn)?;
        let people = load_all_people(&self.conn)?;
        let accounts = load_all_account_summaries(&self.conn)?;
        let plans = load_all_plans(&self.conn, today_date)?;
        let fx_rates = self.list_manual_fx_rates()?;
        let presets = self.list_report_presets()?;
        let raw_tables = export_allowlisted_tables(&self.conn)?;
        let portable_preferences = export_portable_reminder_prefs(&self.conn)?;
        let count = (people.len() + accounts.len() + plans.len()) as u32;
        let payload = json!({
            "format": "subdebt_native_backup_v2",
            "schema_version": CURRENT_SCHEMA_VERSION,
            "db_revision": revision,
            "includes_wallet": includes_wallet,
            "includes_portable_wallet": false,
            "excluded": [
                "auto_backup_runs",
                "cloud_sync_state",
                "backup_snapshots",
                "reminder_registry",
                "reminder_outbox",
                "reminder_deliveries",
                "budget_alert_state",
                "legacy_import_ledger",
                "app_pin",
                "raw_keys",
                "biometric_state",
                "cloud_tokens",
                "uri_grants",
                "absolute_paths",
                "device_bound_wallet_ciphertext"
            ],
            "people": people,
            "accounts": accounts,
            "plans": plans,
            "manual_fx_rates": fx_rates,
            "report_presets": presets,
            "portable_preferences": portable_preferences,
            "raw_tables": raw_tables,
        });
        let json_payload = serde_json::to_string(&payload)
            .map_err(|_| LedgerError::storage("backup_encode_failed"))?;
        let mut hasher = Sha256::new();
        hasher.update(json_payload.as_bytes());
        let manifest_sha256 = format!("{:x}", hasher.finalize());
        Ok(BackupBundlePayload {
            json_payload,
            manifest_sha256,
            schema_version: CURRENT_SCHEMA_VERSION,
            db_revision: revision,
            record_count: count,
        })
    }

    pub fn record_backup_snapshot(
        &mut self,
        rec: &BackupSnapshotRecord,
    ) -> Result<(), LedgerError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_snap"))?;
        tx.execute(
            "INSERT INTO backup_snapshots (id, target_kind, destination_label, is_portable, includes_wallet, manifest_sha256, schema_version, db_revision, status, error_message, created_at_epoch_ms)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11)",
            params![rec.id, rec.target_kind, rec.destination_label, if rec.is_portable { 1i64 } else { 0i64 }, if rec.includes_wallet { 1i64 } else { 0i64 }, rec.manifest_sha256, rec.schema_version, rec.db_revision as i64, rec.status, rec.error_message, rec.created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("insert_snap_failed"))?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_snap"))?;
        Ok(())
    }

    pub fn list_backup_snapshots(&self) -> Result<Vec<BackupSnapshotRecord>, LedgerError> {
        let mut s = self.conn.prepare(
            "SELECT id, target_kind, destination_label, is_portable, includes_wallet, manifest_sha256, schema_version, db_revision, status, error_message, created_at_epoch_ms
             FROM backup_snapshots ORDER BY created_at_epoch_ms DESC LIMIT 30",
        ).map_err(|_| LedgerError::storage("prep_snaps"))?;
        let rows = s
            .query_map([], |r| {
                Ok(BackupSnapshotRecord {
                    id: r.get(0)?,
                    target_kind: r.get(1)?,
                    destination_label: r.get(2)?,
                    is_portable: r.get::<_, i64>(3)? != 0,
                    includes_wallet: r.get::<_, i64>(4)? != 0,
                    manifest_sha256: r.get(5)?,
                    schema_version: r.get(6)?,
                    db_revision: r.get::<_, i64>(7)? as u64,
                    status: r.get(8)?,
                    error_message: r.get(9)?,
                    created_at_epoch_ms: r.get(10)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_snaps"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_snaps"))
    }

    pub fn upsert_cloud_sync_state(
        &mut self,
        rec: &CloudSyncStateRecord,
    ) -> Result<(), LedgerError> {
        self.conn.execute(
            "INSERT INTO cloud_sync_state (provider_id, remote_snapshot_id, remote_revision, last_uploaded_at_epoch_ms, last_status, last_error)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6)
             ON CONFLICT (provider_id) DO UPDATE SET
               remote_snapshot_id = excluded.remote_snapshot_id,
               remote_revision = excluded.remote_revision,
               last_uploaded_at_epoch_ms = excluded.last_uploaded_at_epoch_ms,
               last_status = excluded.last_status,
               last_error = excluded.last_error",
            params![rec.provider_id, rec.remote_snapshot_id, rec.remote_revision.map(|v| v as i64), rec.last_uploaded_at_epoch_ms, rec.last_status, rec.last_error],
        ).map_err(|_| LedgerError::storage("upsert_cloud_state"))?;
        Ok(())
    }

    pub fn list_cloud_sync_states(&self) -> Result<Vec<CloudSyncStateRecord>, LedgerError> {
        let mut s = self.conn.prepare(
            "SELECT provider_id, remote_snapshot_id, remote_revision, last_uploaded_at_epoch_ms, last_status, last_error FROM cloud_sync_state ORDER BY provider_id ASC",
        ).map_err(|_| LedgerError::storage("prep_cloud_state"))?;
        let rows = s
            .query_map([], |r| {
                Ok(CloudSyncStateRecord {
                    provider_id: r.get(0)?,
                    remote_snapshot_id: r.get(1)?,
                    remote_revision: r.get::<_, Option<i64>>(2)?.map(|v| v as u64),
                    last_uploaded_at_epoch_ms: r.get(3)?,
                    last_status: r.get(4)?,
                    last_error: r.get(5)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_cloud_state"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_cloud_state"))
    }
}
