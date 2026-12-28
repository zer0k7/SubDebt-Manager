use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 1 })?;

    tx.execute_batch(
        "CREATE TABLE meta (
            key TEXT PRIMARY KEY,
            value TEXT NOT NULL
        );

        INSERT INTO meta (key, value) VALUES ('db_revision', '0');
        INSERT INTO meta (key, value) VALUES ('next_sort_order', '1');

        CREATE TABLE people (
            id TEXT PRIMARY KEY,
            display_name TEXT NOT NULL CHECK (length(trim(display_name)) > 0),
            phone TEXT,
            created_at_epoch_ms INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE INDEX idx_people_name ON people (lower(display_name));

        CREATE TABLE obligations (
            id TEXT PRIMARY KEY,
            person_id TEXT NOT NULL REFERENCES people(id) ON DELETE RESTRICT,
            direction TEXT NOT NULL CHECK (direction IN ('gave', 'got')),
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
            effective_date TEXT NOT NULL CHECK (length(effective_date) = 10),
            due_date TEXT,
            note TEXT,
            is_opening_balance INTEGER NOT NULL DEFAULT 0 CHECK (is_opening_balance IN (0, 1)),
            is_voided INTEGER NOT NULL DEFAULT 0 CHECK (is_voided IN (0, 1)),
            created_at_epoch_ms INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE INDEX idx_obligations_person ON obligations (person_id, currency, is_voided);
        CREATE INDEX idx_obligations_order ON obligations (person_id, effective_date, created_at_epoch_ms, sort_order, id);

        CREATE TABLE payments (
            id TEXT PRIMARY KEY,
            person_id TEXT NOT NULL REFERENCES people(id) ON DELETE RESTRICT,
            direction TEXT NOT NULL CHECK (direction IN ('gave', 'got')),
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
            effective_date TEXT NOT NULL CHECK (length(effective_date) = 10),
            note TEXT,
            is_reversed INTEGER NOT NULL DEFAULT 0 CHECK (is_reversed IN (0, 1)),
            reversed_by_operation_id TEXT,
            created_at_epoch_ms INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE INDEX idx_payments_person ON payments (person_id, currency, is_reversed);
        CREATE INDEX idx_payments_order ON payments (person_id, effective_date, created_at_epoch_ms, sort_order, id);

        CREATE TABLE allocations (
            id TEXT PRIMARY KEY,
            payment_id TEXT NOT NULL REFERENCES payments(id) ON DELETE RESTRICT,
            obligation_id TEXT NOT NULL REFERENCES obligations(id) ON DELETE RESTRICT,
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
            is_active INTEGER NOT NULL DEFAULT 1 CHECK (is_active IN (0, 1)),
            UNIQUE (payment_id, obligation_id)
        );

        CREATE INDEX idx_allocations_payment ON allocations (payment_id, is_active);
        CREATE INDEX idx_allocations_obligation ON allocations (obligation_id, is_active);

        CREATE TABLE revisions (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            operation_id TEXT NOT NULL,
            entity_type TEXT NOT NULL,
            entity_id TEXT NOT NULL,
            action TEXT NOT NULL,
            previous_json TEXT,
            new_json TEXT,
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_revisions_entity ON revisions (entity_type, entity_id);

        CREATE TABLE operations (
            operation_id TEXT PRIMARY KEY,
            command_kind TEXT NOT NULL,
            payload_hash TEXT NOT NULL,
            result_json TEXT NOT NULL,
            revision INTEGER NOT NULL,
            created_at_epoch_ms INTEGER NOT NULL
        );",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 1 })?;

    record_version(&tx, 1)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 1 })?;
    Ok(())
}
