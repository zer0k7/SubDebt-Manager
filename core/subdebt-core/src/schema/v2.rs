use rusqlite::Connection;

use crate::error::LedgerError;

use super::record_version;

pub fn apply(conn: &mut Connection) -> Result<(), LedgerError> {
    let tx = conn
        .transaction()
        .map_err(|_| LedgerError::MigrationFailed { version: 2 })?;

    tx.execute_batch(
        "CREATE TABLE accounts (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL CHECK (length(trim(name)) > 0),
            account_type TEXT NOT NULL CHECK (account_type IN ('bank', 'cash', 'wallet', 'savings')),
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            masked_identifier TEXT,
            opening_balance_minor INTEGER NOT NULL CHECK (opening_balance_minor >= 0),
            is_archived INTEGER NOT NULL DEFAULT 0 CHECK (is_archived IN (0, 1)),
            allow_overdraft INTEGER NOT NULL DEFAULT 0 CHECK (allow_overdraft IN (0, 1)),
            created_at_epoch_ms INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE INDEX idx_accounts_active ON accounts (is_archived, currency, sort_order);

        CREATE TABLE financial_events (
            id TEXT PRIMARY KEY,
            event_kind TEXT NOT NULL CHECK (event_kind IN ('opening_balance', 'income', 'expense', 'transfer', 'refund', 'shared_bill', 'adjustment', 'person_link')),
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            gross_amount_minor INTEGER NOT NULL CHECK (gross_amount_minor > 0),
            fee_minor INTEGER NOT NULL DEFAULT 0 CHECK (fee_minor >= 0),
            effective_date TEXT NOT NULL CHECK (length(effective_date) = 10),
            category TEXT,
            note TEXT,
            related_event_id TEXT REFERENCES financial_events(id) ON DELETE RESTRICT,
            person_obligation_id TEXT REFERENCES obligations(id) ON DELETE RESTRICT,
            person_payment_id TEXT REFERENCES payments(id) ON DELETE RESTRICT,
            is_reversed INTEGER NOT NULL DEFAULT 0 CHECK (is_reversed IN (0, 1)),
            reversed_by_operation_id TEXT,
            created_at_epoch_ms INTEGER NOT NULL,
            sort_order INTEGER NOT NULL
        );

        CREATE INDEX idx_events_date ON financial_events (effective_date, created_at_epoch_ms, sort_order, id);
        CREATE INDEX idx_events_related ON financial_events (related_event_id);
        CREATE INDEX idx_events_payment ON financial_events (person_payment_id);
        CREATE INDEX idx_events_obligation ON financial_events (person_obligation_id);

        CREATE TABLE postings (
            id TEXT PRIMARY KEY,
            event_id TEXT NOT NULL REFERENCES financial_events(id) ON DELETE RESTRICT,
            account_id TEXT REFERENCES accounts(id) ON DELETE RESTRICT,
            ledger_bucket TEXT NOT NULL CHECK (ledger_bucket IN ('asset', 'opening_equity', 'income', 'expense', 'fee', 'receivable', 'payable', 'adjustment')),
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            delta_minor INTEGER NOT NULL CHECK (delta_minor != 0)
        );

        CREATE INDEX idx_postings_event ON postings (event_id);
        CREATE INDEX idx_postings_account ON postings (account_id, currency);
        CREATE INDEX idx_postings_bucket ON postings (ledger_bucket, currency);

        CREATE TABLE category_splits (
            id TEXT PRIMARY KEY,
            event_id TEXT NOT NULL REFERENCES financial_events(id) ON DELETE RESTRICT,
            category TEXT NOT NULL CHECK (length(trim(category)) > 0),
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0),
            is_user_share INTEGER NOT NULL DEFAULT 1 CHECK (is_user_share IN (0, 1))
        );

        CREATE INDEX idx_category_splits_event ON category_splits (event_id);
        CREATE INDEX idx_category_splits_category ON category_splits (category);

        CREATE TABLE shared_bill_participants (
            id TEXT PRIMARY KEY,
            event_id TEXT NOT NULL REFERENCES financial_events(id) ON DELETE RESTRICT,
            person_id TEXT NOT NULL REFERENCES people(id) ON DELETE RESTRICT,
            obligation_id TEXT NOT NULL REFERENCES obligations(id) ON DELETE RESTRICT,
            amount_minor INTEGER NOT NULL CHECK (amount_minor > 0)
        );

        CREATE INDEX idx_shared_bill_event ON shared_bill_participants (event_id);
        CREATE INDEX idx_shared_bill_obligation ON shared_bill_participants (obligation_id);

        CREATE TABLE budgets (
            id TEXT PRIMARY KEY,
            currency TEXT NOT NULL CHECK (length(currency) = 3),
            month_key TEXT NOT NULL CHECK (length(month_key) = 7),
            category TEXT NOT NULL,
            cap_minor INTEGER NOT NULL CHECK (cap_minor >= 0),
            updated_at_epoch_ms INTEGER NOT NULL,
            UNIQUE (currency, month_key, category)
        );

        CREATE INDEX idx_budgets_month ON budgets (currency, month_key);

        CREATE TABLE person_ledger_links (
            id TEXT PRIMARY KEY,
            event_id TEXT NOT NULL REFERENCES financial_events(id) ON DELETE RESTRICT,
            account_id TEXT NOT NULL REFERENCES accounts(id) ON DELETE RESTRICT,
            obligation_id TEXT REFERENCES obligations(id) ON DELETE RESTRICT,
            payment_id TEXT REFERENCES payments(id) ON DELETE RESTRICT,
            created_at_epoch_ms INTEGER NOT NULL
        );

        CREATE INDEX idx_person_links_event ON person_ledger_links (event_id);
        CREATE INDEX idx_person_links_account ON person_ledger_links (account_id);
        CREATE INDEX idx_person_links_payment ON person_ledger_links (payment_id);",
    )
    .map_err(|_| LedgerError::MigrationFailed { version: 2 })?;

    record_version(&tx, 2)?;
    tx.commit()
        .map_err(|_| LedgerError::MigrationFailed { version: 2 })?;
    Ok(())
}
