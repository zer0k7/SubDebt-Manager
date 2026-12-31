use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let fail = |_| LedgerError::MigrationFailed { version: 10 };
    let tx = conn.transaction().map_err(fail)?;
    tx.execute_batch(
        "ALTER TABLE plans ADD COLUMN brand_id TEXT;
         ALTER TABLE plans ADD COLUMN payment_method TEXT;
         ALTER TABLE plans ADD COLUMN cancel_url TEXT;
         ALTER TABLE plans ADD COLUMN auto_record INTEGER NOT NULL DEFAULT 0;",
    )
    .map_err(fail)?;
    record_version(&tx, 10)?;
    tx.commit().map_err(fail)
}
