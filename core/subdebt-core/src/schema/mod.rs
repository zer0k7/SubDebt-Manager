mod v1;
mod v2;
mod v3;
mod v4;
mod v5;
mod v6;
mod v7;

use rusqlite::{params, Connection, OptionalExtension};

use crate::error::LedgerError;

pub const CURRENT_SCHEMA_VERSION: i64 = 7;

pub fn configure_connection(conn: &Connection) -> Result<(), LedgerError> {
    conn.execute_batch(
        "PRAGMA foreign_keys = ON;
         PRAGMA journal_mode = WAL;
         PRAGMA synchronous = FULL;
         PRAGMA busy_timeout = 5000;",
    )
    .map_err(|_| LedgerError::storage("pragma_init_failed"))
}

pub fn run_migrations(conn: &mut Connection) -> Result<(), LedgerError> {
    conn.execute_batch(
        "CREATE TABLE IF NOT EXISTS schema_migrations (
            version INTEGER PRIMARY KEY,
            applied_at_epoch_ms INTEGER NOT NULL
        );",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 0 })?;

    let applied_version: i64 = conn
        .query_row(
            "SELECT COALESCE(MAX(version), 0) FROM schema_migrations",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(|_| LedgerError::MigrationFailed { version: 0 })?
        .unwrap_or(0);

    if applied_version > CURRENT_SCHEMA_VERSION {
        return Err(LedgerError::MigrationFailed {
            version: applied_version,
        });
    }

    if applied_version < 1 {
        v1::apply(conn)?;
    }
    if applied_version < 2 {
        v2::apply(conn)?;
    }
    if applied_version < 3 {
        v3::apply(conn)?;
    }
    if applied_version < 4 {
        v4::apply(conn)?;
    }
    if applied_version < 5 {
        v5::apply(conn)?;
    }
    if applied_version < 6 {
        v6::apply(conn)?;
    }
    if applied_version < 7 {
        v7::apply(conn)?;
    }

    Ok(())
}

pub(super) fn record_version(
    conn: &rusqlite::Transaction<'_>,
    version: i64,
) -> Result<(), LedgerError> {
    conn.execute(
        "INSERT INTO schema_migrations (version, applied_at_epoch_ms) VALUES (?1, ?2)",
        params![version, 0i64],
    )
    .map_err(|_| LedgerError::MigrationFailed { version })?;
    Ok(())
}
