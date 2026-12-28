use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 4 })?;

    tx.execute_batch(
        "ALTER TABLE financial_events ADD COLUMN recorded_time_local TEXT;

        CREATE TABLE receipt_attachments (
            id TEXT PRIMARY KEY,
            event_id TEXT NOT NULL REFERENCES financial_events(id) ON DELETE RESTRICT,
            relative_path TEXT NOT NULL,
            mime_type TEXT NOT NULL,
            byte_size INTEGER NOT NULL CHECK (byte_size >= 0),
            display_name TEXT NOT NULL,
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_receipt_event ON receipt_attachments (event_id);

        CREATE TABLE csv_import_batches (
            id TEXT PRIMARY KEY,
            source_name TEXT NOT NULL,
            account_id TEXT REFERENCES accounts(id) ON DELETE RESTRICT,
            imported_count INTEGER NOT NULL DEFAULT 0,
            skipped_count INTEGER NOT NULL DEFAULT 0,
            failed_count INTEGER NOT NULL DEFAULT 0,
            total_minor INTEGER NOT NULL DEFAULT 0,
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE TABLE csv_import_rows (
            batch_id TEXT NOT NULL REFERENCES csv_import_batches(id) ON DELETE RESTRICT,
            row_key TEXT NOT NULL,
            event_id TEXT REFERENCES financial_events(id) ON DELETE RESTRICT,
            PRIMARY KEY (batch_id, row_key)
        );

        CREATE TABLE manual_fx_rates (
            base_currency TEXT NOT NULL CHECK (length(base_currency) = 3),
            quote_currency TEXT NOT NULL CHECK (length(quote_currency) = 3),
            rate_scaled INTEGER NOT NULL CHECK (rate_scaled > 0),
            as_of_date TEXT NOT NULL CHECK (length(as_of_date) = 10),
            note TEXT,
            updated_at_epoch_ms INTEGER NOT NULL,
            PRIMARY KEY (base_currency, quote_currency)
        );

        CREATE TABLE report_presets (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL CHECK (length(trim(name)) > 0),
            config_json TEXT NOT NULL,
            updated_at_epoch_ms INTEGER NOT NULL
        );",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 4 })?;

    record_version(&tx, 4)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 4 })?;
    Ok(())
}
