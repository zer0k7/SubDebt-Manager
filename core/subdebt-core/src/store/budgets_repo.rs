use std::collections::{BTreeMap, HashMap};

use rusqlite::{params, Connection, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::model::CommandResult;
use crate::money::{checked_add, checked_sub, normalize_currency, parse_non_negative_minor};
use crate::money_engine::{build_budget_status, validate_month_key};
use crate::money_model::{
    BudgetStatus, ClearBudgetCommand, SetBudgetCommand, MONTHLY_BUDGET_SENTINEL,
};

use super::{
    append_revision, check_idempotency, finish_command, hash_payload, validate_operation_id,
    FinishCommandInput, LedgerStore, RevisionEntry,
};

impl LedgerStore {
    pub fn set_budget(&mut self, cmd: &SetBudgetCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let month_key = validate_month_key(&cmd.month_key)?;
        let category_key = match &cmd.category {
            Some(c) if !c.trim().is_empty() => c.trim().to_string(),
            _ => MONTHLY_BUDGET_SENTINEL.to_string(),
        };
        let cap_minor = parse_non_negative_minor(&cmd.cap_input, &currency)?;
        let hash = hash_payload(
            "set_budget",
            &(&currency, &month_key, &category_key, cap_minor),
        );

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        let id = Uuid::new_v4().to_string();
        tx.execute(
            "INSERT INTO budgets (id, currency, month_key, category, cap_minor, updated_at_epoch_ms)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6)
             ON CONFLICT (currency, month_key, category)
             DO UPDATE SET cap_minor = excluded.cap_minor, updated_at_epoch_ms = excluded.updated_at_epoch_ms",
            params![id, currency, month_key, category_key, cap_minor, cmd.created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("upsert_budget_failed"))?;

        let (net_spent, _, _) = compute_month_metrics(&tx, &currency, &month_key)?;
        let (a80, a100) = silent_baseline_flags(
            cap_minor,
            net_spent,
            &tx,
            &currency,
            &month_key,
            &category_key,
        )?;
        tx.execute(
            "INSERT INTO budget_alert_state (currency, month_key, category, alerted_80, alerted_100)
             VALUES (?1, ?2, ?3, ?4, ?5)
             ON CONFLICT (currency, month_key, category)
             DO UPDATE SET alerted_80 = excluded.alerted_80, alerted_100 = excluded.alerted_100",
            params![currency, month_key, category_key, a80, a100],
        ).map_err(|_| LedgerError::storage("upsert_budget_alert_state_failed"))?;

        append_revision(
            &tx,
            &RevisionEntry {
                operation_id: &op_id,
                entity_type: "budget",
                entity_id: &category_key,
                action: "set",
                previous_json: None,
                new_json: None,
                created_at_epoch_ms: cmd.created_at_epoch_ms,
            },
        )?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "set_budget",
                payload_hash: &hash,
                created_entity_id: Some(id),
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: 0,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }

    pub fn clear_budget(&mut self, cmd: &ClearBudgetCommand) -> Result<CommandResult, LedgerError> {
        let op_id = validate_operation_id(&cmd.operation_id)?;
        let currency = normalize_currency(&cmd.currency)?;
        let month_key = validate_month_key(&cmd.month_key)?;
        let category_key = match &cmd.category {
            Some(c) if !c.trim().is_empty() => c.trim().to_string(),
            _ => MONTHLY_BUDGET_SENTINEL.to_string(),
        };
        let hash = hash_payload("clear_budget", &(&currency, &month_key, &category_key));

        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
        if let Some(existing) = check_idempotency(&tx, &op_id, &hash)? {
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
            return Ok(existing);
        }

        tx.execute(
            "DELETE FROM budgets WHERE currency = ?1 AND month_key = ?2 AND category = ?3",
            params![currency, month_key, category_key],
        )
        .map_err(|_| LedgerError::storage("delete_budget_failed"))?;
        tx.execute("DELETE FROM budget_alert_state WHERE currency = ?1 AND month_key = ?2 AND category = ?3", params![currency, month_key, category_key])
            .map_err(|_| LedgerError::storage("delete_budget_alert_state_failed"))?;
        let res = finish_command(
            &tx,
            FinishCommandInput {
                op_id: &op_id,
                kind: "clear_budget",
                payload_hash: &hash,
                created_entity_id: None,
                created_opposite_obligation_id: None,
                allocated_total_minor: 0,
                excess_minor: 0,
                ts: cmd.created_at_epoch_ms,
            },
        )?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        Ok(res)
    }
}

fn silent_baseline_flags(
    cap_minor: i64,
    monthly_net_spent: i64,
    conn: &Connection,
    currency: &str,
    month_key: &str,
    category_key: &str,
) -> Result<(i64, i64), LedgerError> {
    if cap_minor <= 0 {
        return Ok((0, 0));
    }
    let spent = if category_key == MONTHLY_BUDGET_SENTINEL {
        monthly_net_spent
    } else {
        let prefix = format!("{}%", month_key);
        let mut stmt = conn.prepare(
            "SELECT e.event_kind, cs.amount_minor FROM category_splits cs INNER JOIN financial_events e ON e.id = cs.event_id WHERE e.currency = ?1 AND e.effective_date LIKE ?2 AND e.is_reversed = 0 AND cs.is_user_share = 1 AND lower(cs.category) = lower(?3)",
        ).map_err(|_| LedgerError::storage("prepare_cat_baseline_failed"))?;
        let rows = stmt
            .query_map(params![currency, prefix, category_key], |r| {
                Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?))
            })
            .map_err(|_| LedgerError::storage("query_cat_baseline_failed"))?;
        let mut total = 0i64;
        for row in rows {
            let (kind, amt) = row.map_err(|_| LedgerError::storage("row_cat_baseline_failed"))?;
            total = if kind == "refund" {
                checked_sub(total, amt)?
            } else {
                checked_add(total, amt)?
            };
        }
        total
    };
    let clamped = spent.max(0);
    let pct = ((clamped as i128 * 100) / (cap_minor as i128)) as u32;
    Ok((
        if pct >= 80 { 1 } else { 0 },
        if pct >= 100 { 1 } else { 0 },
    ))
}

pub(crate) fn compute_month_metrics(
    conn: &Connection,
    currency: &str,
    month_key: &str,
) -> Result<(i64, i64, bool), LedgerError> {
    let prefix = format!("{}%", month_key);
    let net_spent: i64 = conn.query_row(
        "SELECT COALESCE(SUM(p.delta_minor), 0) FROM postings p INNER JOIN financial_events e ON e.id = p.event_id WHERE e.currency = ?1 AND e.effective_date LIKE ?2 AND e.is_reversed = 0 AND p.ledger_bucket IN ('expense', 'fee')",
        params![currency, prefix], |r| r.get(0),
    ).map_err(|_| LedgerError::storage("query_month_spend_failed"))?;
    let income: i64 = conn.query_row(
        "SELECT COALESCE(SUM(-p.delta_minor), 0) FROM postings p INNER JOIN financial_events e ON e.id = p.event_id WHERE e.currency = ?1 AND e.effective_date LIKE ?2 AND e.is_reversed = 0 AND p.ledger_bucket = 'income'",
        params![currency, prefix], |r| r.get(0),
    ).map_err(|_| LedgerError::storage("query_month_income_failed"))?;
    let count: i64 = conn.query_row(
        "SELECT COUNT(*) FROM financial_events WHERE currency = ?1 AND is_reversed = 0 AND event_kind IN ('expense', 'shared_bill', 'refund')",
        params![currency], |r| r.get(0),
    ).map_err(|_| LedgerError::storage("query_spend_history_failed"))?;
    Ok((net_spent, income, count > 0))
}

pub(crate) fn compute_budgets_for_month(
    conn: &Connection,
    currency: &str,
    month_key: &str,
    monthly_net_spent_minor: i64,
) -> Result<(BudgetStatus, Vec<BudgetStatus>), LedgerError> {
    let mut configured: BTreeMap<String, i64> = BTreeMap::new();
    let mut b_stmt = conn
        .prepare("SELECT category, cap_minor FROM budgets WHERE currency = ?1 AND month_key = ?2")
        .map_err(|_| LedgerError::storage("prepare_budgets_failed"))?;
    let b_rows = b_stmt
        .query_map(params![currency, month_key], |r| {
            Ok((r.get::<_, String>(0)?, r.get::<_, i64>(1)?))
        })
        .map_err(|_| LedgerError::storage("query_budgets_failed"))?;
    for r in b_rows {
        let (cat, cap) = r.map_err(|_| LedgerError::storage("row_budgets_failed"))?;
        configured.insert(cat, cap);
    }

    let monthly_cap = configured.remove(MONTHLY_BUDGET_SENTINEL);
    let monthly_status = build_budget_status(
        currency,
        month_key,
        MONTHLY_BUDGET_SENTINEL,
        monthly_cap,
        monthly_net_spent_minor,
    )?;

    let prefix = format!("{}%", month_key);
    let mut spent_by_cat: HashMap<String, i64> = HashMap::new();
    let mut s_stmt = conn.prepare(
        "SELECT cs.category, e.event_kind, cs.amount_minor FROM category_splits cs INNER JOIN financial_events e ON e.id = cs.event_id WHERE e.currency = ?1 AND e.effective_date LIKE ?2 AND e.is_reversed = 0 AND cs.is_user_share = 1",
    ).map_err(|_| LedgerError::storage("prepare_cat_spend_failed"))?;
    let s_rows = s_stmt
        .query_map(params![currency, prefix], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, i64>(2)?,
            ))
        })
        .map_err(|_| LedgerError::storage("query_cat_spend_failed"))?;
    for r in s_rows {
        let (cat, kind, amt) = r.map_err(|_| LedgerError::storage("row_cat_spend_failed"))?;
        let key = cat.to_lowercase();
        let current = spent_by_cat.get(&key).copied().unwrap_or(0);
        spent_by_cat.insert(
            key,
            if kind == "refund" {
                checked_sub(current, amt)?
            } else {
                checked_add(current, amt)?
            },
        );
    }

    let mut cat_statuses = Vec::new();
    for (cat, cap) in configured {
        let spent = spent_by_cat.get(&cat.to_lowercase()).copied().unwrap_or(0);
        cat_statuses.push(build_budget_status(
            currency,
            month_key,
            &cat,
            Some(cap),
            spent,
        )?);
    }
    Ok((monthly_status, cat_statuses))
}
