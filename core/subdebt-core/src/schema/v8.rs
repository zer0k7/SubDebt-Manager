use crate::error::LedgerError;
use rusqlite::Connection;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let fail = |_| LedgerError::MigrationFailed { version: 8 };
    let tx = conn.transaction().map_err(fail)?;
    tx.execute_batch("
        CREATE TABLE import_sources (
            id TEXT PRIMARY KEY, source_key TEXT NOT NULL UNIQUE, fingerprint TEXT NOT NULL,
            target_id TEXT NOT NULL, attributes_json TEXT NOT NULL
        );
        CREATE TABLE undated_openings (
            account_id TEXT PRIMARY KEY REFERENCES accounts(id), amount_minor INTEGER NOT NULL
        );
        CREATE TABLE spend_details (
            event_id TEXT PRIMARY KEY REFERENCES financial_events(id),
            source_account_id TEXT REFERENCES accounts(id), merchant TEXT, local_time TEXT, payment_method TEXT
        );
        CREATE INDEX idx_import_target ON import_sources(target_id);
    ").map_err(fail)?;
    super::record_version(&tx, 8)?;
    tx.commit().map_err(fail)
}
