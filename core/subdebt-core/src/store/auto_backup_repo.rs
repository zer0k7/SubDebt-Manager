use rusqlite::{params, OptionalExtension, TransactionBehavior};

use crate::error::LedgerError;
use crate::security_model::AutoBackupRunRecord;
use crate::store::LedgerStore;

fn map_run_row(r: &rusqlite::Row<'_>) -> rusqlite::Result<AutoBackupRunRecord> {
    Ok(AutoBackupRunRecord {
        id: r.get(0)?,
        destination_kind: r.get(1)?,
        destination_id: r.get(2)?,
        schedule_day: r.get(3)?,
        schedule_generation: r.get(4)?,
        is_manual: r.get::<_, i64>(5)? != 0,
        file_name: r.get(6)?,
        doc_uri_hash: r.get(7)?,
        remote_or_doc_ref: r.get(8)?,
        manifest_sha256: r.get(9)?,
        archive_format: r.get(10)?,
        protection_version: r.get(11)?,
        includes_wallet: r.get::<_, i64>(12)? != 0,
        wallet_bundle_rev: r.get(13)?,
        receipt_rev: r.get(14)?,
        db_revision: r.get::<_, i64>(15)? as u64,
        byte_size: r.get::<_, i64>(16)? as u64,
        status: r.get(17)?,
        created_at_epoch_ms: r.get(18)?,
        updated_at_epoch_ms: r.get(19)?,
    })
}

const SELECT_COLS: &str =
    "id, destination_kind, destination_id, schedule_day, schedule_generation, is_manual,
     file_name, doc_uri_hash, remote_or_doc_ref, manifest_sha256,
     archive_format, protection_version, includes_wallet, wallet_bundle_rev, receipt_rev,
     db_revision, byte_size, status, created_at_epoch_ms, updated_at_epoch_ms";

impl LedgerStore {
    pub fn record_auto_backup_run(&mut self, rec: &AutoBackupRunRecord) -> Result<(), LedgerError> {
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("autobak_tx_begin"))?;
        if rec.is_manual {
            tx.execute(
                "INSERT INTO auto_backup_runs (
                    id, destination_kind, destination_id, schedule_day, schedule_generation, is_manual,
                    file_name, doc_uri_hash, remote_or_doc_ref, manifest_sha256,
                    archive_format, protection_version, includes_wallet, wallet_bundle_rev, receipt_rev,
                    db_revision, byte_size, status, created_at_epoch_ms, updated_at_epoch_ms
                ) VALUES (?1, ?2, ?3, ?4, ?5, 1, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19)
                ON CONFLICT (id) DO UPDATE SET
                    remote_or_doc_ref = excluded.remote_or_doc_ref,
                    manifest_sha256 = excluded.manifest_sha256,
                    byte_size = excluded.byte_size,
                    status = excluded.status,
                    updated_at_epoch_ms = excluded.updated_at_epoch_ms",
                params![
                    rec.id, rec.destination_kind, rec.destination_id, rec.schedule_day, rec.schedule_generation,
                    rec.file_name, rec.doc_uri_hash, rec.remote_or_doc_ref, rec.manifest_sha256,
                    rec.archive_format, rec.protection_version, if rec.includes_wallet { 1i64 } else { 0i64 },
                    rec.wallet_bundle_rev, rec.receipt_rev, rec.db_revision as i64, rec.byte_size as i64,
                    rec.status, rec.created_at_epoch_ms, rec.updated_at_epoch_ms
                ],
            ).map_err(|_| LedgerError::storage("autobak_manual_insert_failed"))?;
        } else {
            let existing_status: Option<String> = tx.query_row(
                "SELECT status FROM auto_backup_runs WHERE destination_id = ?1 AND schedule_day = ?2 AND is_manual = 0",
                params![rec.destination_id, rec.schedule_day],
                |r| r.get(0),
            ).optional().map_err(|_| LedgerError::storage("autobak_lookup_failed"))?;

            match existing_status.as_deref() {
                Some("succeeded") | Some("verified") | Some("pruned") => {}
                Some(_) => {
                    tx.execute(
                        "UPDATE auto_backup_runs SET
                            id = ?1, schedule_generation = ?2, file_name = ?3, doc_uri_hash = ?4,
                            remote_or_doc_ref = ?5, manifest_sha256 = ?6, archive_format = ?7,
                            protection_version = ?8, includes_wallet = ?9, wallet_bundle_rev = ?10,
                            receipt_rev = ?11, db_revision = ?12, byte_size = ?13, status = ?14,
                            updated_at_epoch_ms = ?15
                         WHERE destination_id = ?16 AND schedule_day = ?17 AND is_manual = 0",
                        params![
                            rec.id,
                            rec.schedule_generation,
                            rec.file_name,
                            rec.doc_uri_hash,
                            rec.remote_or_doc_ref,
                            rec.manifest_sha256,
                            rec.archive_format,
                            rec.protection_version,
                            if rec.includes_wallet { 1i64 } else { 0i64 },
                            rec.wallet_bundle_rev,
                            rec.receipt_rev,
                            rec.db_revision as i64,
                            rec.byte_size as i64,
                            rec.status,
                            rec.updated_at_epoch_ms,
                            rec.destination_id,
                            rec.schedule_day
                        ],
                    )
                    .map_err(|_| LedgerError::storage("autobak_update_failed"))?;
                }
                None => {
                    tx.execute(
                        "INSERT INTO auto_backup_runs (
                            id, destination_kind, destination_id, schedule_day, schedule_generation, is_manual,
                            file_name, doc_uri_hash, remote_or_doc_ref, manifest_sha256,
                            archive_format, protection_version, includes_wallet, wallet_bundle_rev, receipt_rev,
                            db_revision, byte_size, status, created_at_epoch_ms, updated_at_epoch_ms
                        ) VALUES (?1, ?2, ?3, ?4, ?5, 0, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13, ?14, ?15, ?16, ?17, ?18, ?19)",
                        params![
                            rec.id, rec.destination_kind, rec.destination_id, rec.schedule_day, rec.schedule_generation,
                            rec.file_name, rec.doc_uri_hash, rec.remote_or_doc_ref, rec.manifest_sha256,
                            rec.archive_format, rec.protection_version, if rec.includes_wallet { 1i64 } else { 0i64 },
                            rec.wallet_bundle_rev, rec.receipt_rev, rec.db_revision as i64, rec.byte_size as i64,
                            rec.status, rec.created_at_epoch_ms, rec.updated_at_epoch_ms
                        ],
                    ).map_err(|_| LedgerError::storage("autobak_insert_failed"))?;
                }
            }
        }
        tx.commit()
            .map_err(|_| LedgerError::storage("autobak_tx_commit"))?;
        Ok(())
    }

    pub fn list_auto_backup_runs(
        &self,
        destination_kind: &str,
    ) -> Result<Vec<AutoBackupRunRecord>, LedgerError> {
        let sql = format!(
            "SELECT {SELECT_COLS} FROM auto_backup_runs WHERE destination_kind = ?1 ORDER BY schedule_day DESC, created_at_epoch_ms DESC LIMIT 90"
        );
        let mut s = self
            .conn
            .prepare(&sql)
            .map_err(|_| LedgerError::storage("autobak_prep"))?;
        let rows = s
            .query_map(params![destination_kind], map_run_row)
            .map_err(|_| LedgerError::storage("autobak_query"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("autobak_row"))
    }

    pub fn list_auto_backup_runs_for_destination(
        &self,
        destination_id: &str,
    ) -> Result<Vec<AutoBackupRunRecord>, LedgerError> {
        let sql = format!(
            "SELECT {SELECT_COLS} FROM auto_backup_runs WHERE destination_id = ?1 ORDER BY schedule_day DESC, created_at_epoch_ms DESC LIMIT 90"
        );
        let mut s = self
            .conn
            .prepare(&sql)
            .map_err(|_| LedgerError::storage("autobak_dest_prep"))?;
        let rows = s
            .query_map(params![destination_id], map_run_row)
            .map_err(|_| LedgerError::storage("autobak_dest_query"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("autobak_dest_row"))
    }

    pub fn mark_interrupted_auto_backup_runs(
        &mut self,
        older_than_epoch_ms: i64,
    ) -> Result<u32, LedgerError> {
        let changed = self.conn.execute(
            "UPDATE auto_backup_runs SET status = 'interrupted', updated_at_epoch_ms = ?1
             WHERE status IN ('claimed', 'preparing', 'writing', 'verifying') AND updated_at_epoch_ms < ?2",
            params![older_than_epoch_ms, older_than_epoch_ms],
        ).map_err(|_| LedgerError::storage("autobak_interrupt_mark"))?;
        Ok(changed as u32)
    }

    pub fn mark_auto_backup_pruned(&mut self, id: &str) -> Result<(), LedgerError> {
        self.conn
            .execute(
                "UPDATE auto_backup_runs SET status = 'pruned', remote_or_doc_ref = NULL
             WHERE id = ?1 AND status IN ('verified', 'succeeded')",
                params![id],
            )
            .map_err(|_| LedgerError::storage("autobak_prune_mark"))?;
        Ok(())
    }
}
