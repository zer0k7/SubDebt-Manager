use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 7 })?;

    tx.execute_batch(
        "CREATE TABLE auto_backup_runs_v7 (
            id TEXT PRIMARY KEY,
            destination_kind TEXT NOT NULL CHECK (destination_kind IN ('folder', 'google_drive')),
            destination_id TEXT NOT NULL CHECK (length(trim(destination_id)) > 0),
            schedule_day TEXT NOT NULL CHECK (length(schedule_day) = 10),
            schedule_generation INTEGER NOT NULL DEFAULT 1,
            is_manual INTEGER NOT NULL DEFAULT 0 CHECK (is_manual IN (0, 1)),
            file_name TEXT NOT NULL CHECK (length(trim(file_name)) > 0),
            doc_uri_hash TEXT NOT NULL,
            remote_or_doc_ref TEXT,
            manifest_sha256 TEXT NOT NULL,
            archive_format TEXT NOT NULL DEFAULT 'SDAR_V2',
            protection_version INTEGER NOT NULL DEFAULT 2,
            includes_wallet INTEGER NOT NULL DEFAULT 0 CHECK (includes_wallet IN (0, 1)),
            wallet_bundle_rev INTEGER NOT NULL DEFAULT 0,
            receipt_rev INTEGER NOT NULL DEFAULT 0,
            db_revision INTEGER NOT NULL CHECK (db_revision >= 0),
            byte_size INTEGER NOT NULL CHECK (byte_size >= 0),
            status TEXT NOT NULL CHECK (status IN ('claimed', 'preparing', 'writing', 'verifying', 'succeeded', 'verified', 'retryable', 'interrupted', 'pruned', 'failed')),
            created_at_epoch_ms INTEGER NOT NULL,
            updated_at_epoch_ms INTEGER NOT NULL
        );

        INSERT INTO auto_backup_runs_v7 (
            id, destination_kind, destination_id, schedule_day, schedule_generation, is_manual,
            file_name, doc_uri_hash, remote_or_doc_ref, manifest_sha256,
            archive_format, protection_version, includes_wallet, wallet_bundle_rev, receipt_rev,
            db_revision, byte_size, status, created_at_epoch_ms, updated_at_epoch_ms
        )
        SELECT
            id, destination_kind, 'legacy:' || destination_kind, schedule_day, 0, 0,
            file_name, doc_uri_hash, remote_or_doc_ref, manifest_sha256,
            'SDAB_V1', 1, 0, 0, 0,
            db_revision, byte_size,
            CASE WHEN status = 'verified' THEN 'succeeded' ELSE status END,
            created_at_epoch_ms, created_at_epoch_ms
        FROM auto_backup_runs;

        DROP TABLE auto_backup_runs;
        ALTER TABLE auto_backup_runs_v7 RENAME TO auto_backup_runs;

        CREATE UNIQUE INDEX idx_auto_backup_dest_day_auto
            ON auto_backup_runs (destination_id, schedule_day)
            WHERE is_manual = 0;

        CREATE INDEX idx_auto_backup_dest_status
            ON auto_backup_runs (destination_id, status, schedule_day DESC, created_at_epoch_ms DESC);",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 7 })?;

    record_version(&tx, 7)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 7 })?;
    Ok(())
}
