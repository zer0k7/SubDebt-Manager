use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let fail = |_| LedgerError::MigrationFailed { version: 9 };
    let tx = conn.transaction().map_err(fail)?;
    tx.execute_batch(
        "ALTER TABLE people ADD COLUMN is_archived INTEGER NOT NULL DEFAULT 0;
         ALTER TABLE obligations ADD COLUMN reminder_mode TEXT NOT NULL DEFAULT 'default';
         ALTER TABLE obligations ADD COLUMN reminder_lead_days_csv TEXT NOT NULL DEFAULT '';",
    )
    .map_err(fail)?;
    record_version(&tx, 9)?;
    tx.commit().map_err(fail)
}
