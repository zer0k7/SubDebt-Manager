pub(crate) mod accounts_repo;
mod auto_backup_repo;
mod backup_repo;
mod backup_restore;
pub(crate) mod backup_schema;
pub(crate) mod budgets_repo;
mod expense_details;
pub(crate) mod journal_helpers;
pub(crate) mod journal_repo;
pub(crate) mod money_queries;
mod money_query_loaders;
pub mod people_queries;
mod people_manage_repo;
mod people_repo;
pub(crate) mod people_tx;
mod portability_repo;
mod refund_helpers;
mod reports_repo;
mod splits_refunds_repo;
mod wallet_repo;

use std::path::Path;

use rusqlite::{params, Connection, OptionalExtension, Transaction};
use sha2::{Digest, Sha256};

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money_model::StartupInfo;
use crate::schema::{configure_connection, run_migrations};

pub struct LedgerStore {
    pub(crate) conn: Connection,
}

impl LedgerStore {
    pub fn open_file(path: &Path) -> Result<Self, LedgerError> {
        if let Some(parent) = path.parent() {
            if !parent.as_os_str().is_empty() {
                std::fs::create_dir_all(parent)
                    .map_err(|_| LedgerError::storage("create_dir_failed"))?;
            }
        }
        let mut conn =
            Connection::open(path).map_err(|_| LedgerError::storage("open_file_failed"))?;
        configure_connection(&conn)?;
        run_migrations(&mut conn)?;
        Ok(Self { conn })
    }

    pub fn open_in_memory() -> Result<Self, LedgerError> {
        let mut conn =
            Connection::open_in_memory().map_err(|_| LedgerError::storage("open_memory_failed"))?;
        configure_connection(&conn)?;
        run_migrations(&mut conn)?;
        Ok(Self { conn })
    }

    pub fn current_revision(&self) -> Result<u64, LedgerError> {
        read_revision(&self.conn)
    }

    pub fn startup_info(&self) -> Result<StartupInfo, LedgerError> {
        let schema_version: i64 = self
            .conn
            .query_row(
                "SELECT COALESCE(MAX(version), 0) FROM schema_migrations",
                [],
                |r| r.get(0),
            )
            .map_err(|_| LedgerError::storage("startup_schema_query_failed"))?;
        let revision = read_revision(&self.conn)?;
        let people_count: i64 = self
            .conn
            .query_row("SELECT COUNT(*) FROM people", [], |r| r.get(0))
            .map_err(|_| LedgerError::storage("startup_people_count_failed"))?;
        let accounts_count: i64 = self
            .conn
            .query_row("SELECT COUNT(*) FROM accounts", [], |r| r.get(0))
            .map_err(|_| LedgerError::storage("startup_accounts_count_failed"))?;
        let events_count: i64 = self
            .conn
            .query_row("SELECT COUNT(*) FROM financial_events", [], |r| r.get(0))
            .map_err(|_| LedgerError::storage("startup_events_count_failed"))?;
        let plans_count: i64 = self
            .conn
            .query_row("SELECT COUNT(*) FROM plans", [], |r| r.get(0))
            .map_err(|_| LedgerError::storage("startup_plans_count_failed"))?;
        let has_existing_data =
            people_count > 0 || accounts_count > 0 || events_count > 0 || plans_count > 0;
        Ok(StartupInfo {
            schema_version,
            revision,
            has_existing_data,
            people_count: people_count as u32,
            accounts_count: accounts_count as u32,
            events_count: events_count as u32,
        })
    }
}

pub(crate) fn validate_operation_id(raw: &str) -> Result<String, LedgerError> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.len() > 128 {
        return Err(LedgerError::validation("invalid_operation_id"));
    }
    Ok(trimmed.to_string())
}

pub(crate) fn normalize_optional(
    value: &Option<String>,
    max_chars: usize,
) -> Result<Option<String>, LedgerError> {
    match value {
        None => Ok(None),
        Some(raw) => {
            let trimmed = raw.trim();
            if trimmed.is_empty() {
                return Ok(None);
            }
            if trimmed.chars().count() > max_chars {
                return Err(LedgerError::validation("field_too_long"));
            }
            Ok(Some(trimmed.to_string()))
        }
    }
}

pub(crate) fn normalize_required_label(
    raw: &str,
    code: &str,
    max_chars: usize,
) -> Result<String, LedgerError> {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return Err(LedgerError::validation(code));
    }
    if trimmed.chars().count() > max_chars {
        return Err(LedgerError::validation("field_too_long"));
    }
    Ok(trimmed.to_string())
}

pub(crate) fn hash_payload<T: serde::Serialize>(kind: &str, payload: &T) -> String {
    let serialized = serde_json::to_vec(payload).unwrap_or_default();
    let mut hasher = Sha256::new();
    hasher.update(kind.as_bytes());
    hasher.update(b":");
    hasher.update(&serialized);
    format!("{:x}", hasher.finalize())
}

pub(crate) fn check_idempotency(
    tx: &Transaction<'_>,
    operation_id: &str,
    payload_hash: &str,
) -> Result<Option<CommandResult>, LedgerError> {
    let row: Option<(String, String)> = tx
        .query_row(
            "SELECT payload_hash, result_json FROM operations WHERE operation_id = ?1",
            params![operation_id],
            |r| Ok((r.get(0)?, r.get(1)?)),
        )
        .optional()
        .map_err(|_| LedgerError::storage("idempotency_lookup_failed"))?;

    let Some((stored_hash, result_json)) = row else {
        return Ok(None);
    };
    if stored_hash != payload_hash {
        return Err(LedgerError::OperationIdConflict);
    }
    let mut parsed: CommandResult = serde_json::from_str(&result_json)
        .map_err(|_| LedgerError::storage("idempotency_decode_failed"))?;
    parsed.replayed = true;
    Ok(Some(parsed))
}

pub(crate) fn store_operation(
    tx: &Transaction<'_>,
    operation_id: &str,
    command_kind: &str,
    payload_hash: &str,
    result: &CommandResult,
    created_at_epoch_ms: i64,
) -> Result<(), LedgerError> {
    let result_json =
        serde_json::to_string(result).map_err(|_| LedgerError::storage("result_encode_failed"))?;
    tx.execute(
        "INSERT INTO operations (operation_id, command_kind, payload_hash, result_json, revision, created_at_epoch_ms)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
        params![
            operation_id,
            command_kind,
            payload_hash,
            result_json,
            result.revision as i64,
            created_at_epoch_ms
        ],
    )
    .map_err(|_| LedgerError::storage("store_operation_failed"))?;
    Ok(())
}

pub(crate) fn read_revision(conn: &Connection) -> Result<u64, LedgerError> {
    let raw: String = conn
        .query_row(
            "SELECT value FROM meta WHERE key = 'db_revision'",
            [],
            |r| r.get(0),
        )
        .map_err(|_| LedgerError::storage("read_revision_failed"))?;
    raw.parse::<u64>()
        .map_err(|_| LedgerError::storage("invalid_revision_value"))
}

pub(crate) fn bump_revision(tx: &Transaction<'_>) -> Result<u64, LedgerError> {
    let next = read_revision(tx)?
        .checked_add(1)
        .ok_or(LedgerError::AmountOverflow)?;
    tx.execute(
        "UPDATE meta SET value = ?1 WHERE key = 'db_revision'",
        params![next.to_string()],
    )
    .map_err(|_| LedgerError::storage("bump_revision_failed"))?;
    Ok(next)
}

pub(crate) fn next_sort_order(tx: &Transaction<'_>) -> Result<i64, LedgerError> {
    let raw: String = tx
        .query_row(
            "SELECT value FROM meta WHERE key = 'next_sort_order'",
            [],
            |r| r.get(0),
        )
        .map_err(|_| LedgerError::storage("read_sort_order_failed"))?;
    let current = raw
        .parse::<i64>()
        .map_err(|_| LedgerError::storage("invalid_sort_order"))?;
    let next = current.checked_add(1).ok_or(LedgerError::AmountOverflow)?;
    tx.execute(
        "UPDATE meta SET value = ?1 WHERE key = 'next_sort_order'",
        params![next.to_string()],
    )
    .map_err(|_| LedgerError::storage("update_sort_order_failed"))?;
    Ok(current)
}

pub(crate) struct RevisionEntry<'a> {
    pub operation_id: &'a str,
    pub entity_type: &'a str,
    pub entity_id: &'a str,
    pub action: &'a str,
    pub previous_json: Option<&'a str>,
    pub new_json: Option<&'a str>,
    pub created_at_epoch_ms: i64,
}

pub(crate) fn append_revision(
    tx: &Transaction<'_>,
    entry: &RevisionEntry<'_>,
) -> Result<(), LedgerError> {
    tx.execute(
        "INSERT INTO revisions (operation_id, entity_type, entity_id, action, previous_json, new_json, created_at_epoch_ms)
         VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
        params![
            entry.operation_id,
            entry.entity_type,
            entry.entity_id,
            entry.action,
            entry.previous_json,
            entry.new_json,
            entry.created_at_epoch_ms
        ],
    )
    .map_err(|_| LedgerError::storage("insert_revision_failed"))?;
    Ok(())
}

pub(crate) fn queue_reminder_refresh(
    tx: &Transaction<'_>,
    reason: &str,
    created_at_epoch_ms: i64,
) -> Result<(), LedgerError> {
    let gen: i64 = tx
        .query_row(
            "SELECT generation FROM reminder_preferences WHERE id = 1",
            [],
            |r| r.get(0),
        )
        .optional()
        .map_err(|_| LedgerError::storage("read_reminder_gen_failed"))?
        .unwrap_or(1);
    tx.execute(
        "INSERT INTO reminder_outbox (generation, reason, created_at_epoch_ms) VALUES (?1, ?2, ?3)",
        params![gen, reason, created_at_epoch_ms],
    )
    .map_err(|_| LedgerError::storage("insert_reminder_outbox_failed"))?;
    Ok(())
}

pub(crate) struct FinishCommandInput<'a> {
    pub op_id: &'a str,
    pub kind: &'a str,
    pub payload_hash: &'a str,
    pub created_entity_id: Option<String>,
    pub created_opposite_obligation_id: Option<String>,
    pub allocated_total_minor: i64,
    pub excess_minor: i64,
    pub ts: i64,
}

pub(crate) fn finish_command(
    tx: &Transaction<'_>,
    input: FinishCommandInput<'_>,
) -> Result<CommandResult, LedgerError> {
    let revision = bump_revision(tx)?;
    let result = CommandResult {
        revision,
        operation_id: input.op_id.to_string(),
        replayed: false,
        created_entity_id: input.created_entity_id,
        created_opposite_obligation_id: input.created_opposite_obligation_id,
        allocated_total_minor: input.allocated_total_minor,
        excess_minor: input.excess_minor,
    };
    store_operation(
        tx,
        input.op_id,
        input.kind,
        input.payload_hash,
        &result,
        input.ts,
    )?;
    Ok(result)
}
