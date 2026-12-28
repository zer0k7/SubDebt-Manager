use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 6 })?;

    tx.execute_batch(
        "CREATE TABLE auto_backup_runs (
            id TEXT PRIMARY KEY,
            destination_kind TEXT NOT NULL CHECK (destination_kind IN ('folder', 'google_drive')),
            schedule_day TEXT NOT NULL CHECK (length(schedule_day) = 10),
            file_name TEXT NOT NULL CHECK (length(trim(file_name)) > 0),
            doc_uri_hash TEXT NOT NULL,
            remote_or_doc_ref TEXT,
            manifest_sha256 TEXT NOT NULL,
            db_revision INTEGER NOT NULL CHECK (db_revision >= 0),
            byte_size INTEGER NOT NULL CHECK (byte_size >= 0),
            status TEXT NOT NULL CHECK (status IN ('verified', 'pruned', 'failed')),
            created_at_epoch_ms INTEGER NOT NULL,
            UNIQUE (destination_kind, schedule_day)
        );

        CREATE INDEX idx_auto_backup_dest_day ON auto_backup_runs (destination_kind, status, schedule_day DESC);",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 6 })?;

    record_version(&tx, 6)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 6 })?;
    Ok(())
}
