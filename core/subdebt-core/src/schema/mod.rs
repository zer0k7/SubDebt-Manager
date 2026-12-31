mod v1;
mod v2;
mod v3;
mod v4;
mod v5;
mod v6;
mod v7;
mod v8;

use rusqlite::{params, Connection, OptionalExtension};

use crate::error::LedgerError;

pub const CURRENT_SCHEMA_VERSION: i64 = 8;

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
    if applied_version < 8 {
        v8::apply(conn)?;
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

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn upgrades_existing_v7_once_without_resetting_the_ledger() {
        let mut db = Connection::open_in_memory().unwrap();
        configure_connection(&db).unwrap();
        db.execute_batch("CREATE TABLE schema_migrations(version INTEGER PRIMARY KEY,applied_at_epoch_ms INTEGER NOT NULL);").unwrap();
        for migration in [
            v1::apply,
            v2::apply,
            v3::apply,
            v4::apply,
            v5::apply,
            v6::apply,
            v7::apply,
        ] {
            migration(&mut db).unwrap();
        }
        db.execute_batch("INSERT INTO accounts(id,name,account_type,currency,opening_balance_minor,created_at_epoch_ms,sort_order) VALUES('prior','Savings','bank','INR',0,1,1);").unwrap();
        run_migrations(&mut db).unwrap();
        run_migrations(&mut db).unwrap();
        let saved: String = db
            .query_row("SELECT name FROM accounts WHERE id='prior'", [], |r| {
                r.get(0)
            })
            .unwrap();
        assert_eq!(saved, "Savings");
        let version: i64 = db
            .query_row("SELECT MAX(version) FROM schema_migrations", [], |r| {
                r.get(0)
            })
            .unwrap();
        assert_eq!(version, 8);
    }
}
