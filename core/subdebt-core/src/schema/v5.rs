use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 5 })?;

    tx.execute_batch(
        "CREATE TABLE wallet_items (
            id TEXT PRIMARY KEY,
            category TEXT NOT NULL CHECK (category IN ('card', 'document', 'membership', 'custom')),
            nickname TEXT NOT NULL CHECK (length(trim(nickname)) > 0),
            issuer TEXT,
            masked_last4 TEXT,
            ciphertext_b64 TEXT NOT NULL,
            iv_b64 TEXT NOT NULL,
            key_alias TEXT NOT NULL,
            aad_version INTEGER NOT NULL DEFAULT 1,
            is_archived INTEGER NOT NULL DEFAULT 0 CHECK (is_archived IN (0, 1)),
            needs_legacy_review INTEGER NOT NULL DEFAULT 0 CHECK (needs_legacy_review IN (0, 1)),
            created_at_epoch_ms INTEGER NOT NULL,
            updated_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_wallet_cat_arch ON wallet_items (category, is_archived);

        CREATE TABLE wallet_media (
            id TEXT PRIMARY KEY,
            wallet_item_id TEXT NOT NULL REFERENCES wallet_items(id) ON DELETE RESTRICT,
            slot TEXT NOT NULL CHECK (slot IN ('front', 'back', 'attachment')),
            relative_path TEXT NOT NULL,
            iv_b64 TEXT NOT NULL,
            key_alias TEXT NOT NULL,
            mime_type TEXT NOT NULL,
            byte_size INTEGER NOT NULL CHECK (byte_size >= 0),
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_wallet_media_item ON wallet_media (wallet_item_id);

        CREATE TABLE backup_snapshots (
            id TEXT PRIMARY KEY,
            target_kind TEXT NOT NULL CHECK (target_kind IN ('device', 'folder', 'cloud')),
            destination_label TEXT NOT NULL,
            is_portable INTEGER NOT NULL CHECK (is_portable IN (0, 1)),
            includes_wallet INTEGER NOT NULL CHECK (includes_wallet IN (0, 1)),
            manifest_sha256 TEXT NOT NULL,
            schema_version INTEGER NOT NULL,
            db_revision INTEGER NOT NULL,
            status TEXT NOT NULL CHECK (status IN ('verified', 'partial', 'failed')),
            error_message TEXT,
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE TABLE legacy_import_ledger (
            source_kind TEXT NOT NULL,
            source_id TEXT NOT NULL,
            target_table TEXT NOT NULL,
            target_id TEXT,
            disposition TEXT NOT NULL,
            note TEXT,
            imported_at_epoch_ms INTEGER NOT NULL,
            PRIMARY KEY (source_kind, source_id)
        );

        CREATE TABLE cloud_sync_state (
            provider_id TEXT PRIMARY KEY,
            remote_snapshot_id TEXT,
            remote_revision INTEGER,
            last_uploaded_at_epoch_ms INTEGER,
            last_status TEXT NOT NULL,
            last_error TEXT
        );",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 5 })?;

    record_version(&tx, 5)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 5 })?;
    Ok(())
}
