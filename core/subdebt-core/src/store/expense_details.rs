use crate::error::LedgerError;
use crate::money_model::ExpenseDetails;
use rusqlite::{params, Transaction};
use uuid::Uuid;

pub(super) fn attach(
    tx: &Transaction<'_>,
    id: &str,
    d: &ExpenseDetails,
    ts: i64,
) -> Result<(), LedgerError> {
    if let Some(source) = &d.historical_source {
        let known: bool=tx.query_row("SELECT EXISTS(SELECT 1 FROM spend_details WHERE event_id=?1 AND source_account_id=?2)",params![d.editing_id,source],|r|r.get(0)).map_err(|_|LedgerError::storage("source_lookup"))?;
        if !d.unlinked || !known {
            return Err(LedgerError::validation("unknown_historical_source"));
        }
    }
    let merchant = super::normalize_optional(&d.merchant, 160)?;
    let method = super::normalize_optional(&d.payment_method, 60)?;
    tx.execute("INSERT INTO spend_details(event_id,merchant,payment_method,local_time,source_account_id) VALUES(?1,?2,?3,?4,?5)",params![id,merchant,method,d.local_time,d.historical_source]).map_err(|_|LedgerError::storage("expense_detail_write"))?;
    if let Some(old) = &d.editing_id {
        tx.execute(
            "UPDATE receipt_attachments SET event_id=?1 WHERE event_id=?2",
            params![id, old],
        )
        .map_err(|_| LedgerError::storage("expense_receipt_move"))?;
    }
    if let Some(path) = &d.receipt_path {
        let name = path
            .strip_prefix("receipts/")
            .filter(|s| {
                !s.is_empty()
                    && !s.contains("..")
                    && s.bytes()
                        .all(|c| c.is_ascii_alphanumeric() || c == b'-' || c == b'.')
            })
            .ok_or_else(|| LedgerError::validation("invalid_receipt_path"))?;
        let mime = d
            .receipt_mime
            .as_deref()
            .filter(|m| m.starts_with("image/") || *m == "application/pdf")
            .ok_or_else(|| LedgerError::validation("invalid_receipt_type"))?;
        if !(1..=10_485_760).contains(&d.receipt_size) {
            return Err(LedgerError::validation("invalid_receipt_size"));
        }
        tx.execute(
            "INSERT INTO receipt_attachments VALUES(?1,?2,?3,?4,?5,?6,?7)",
            params![
                Uuid::new_v4().to_string(),
                id,
                path,
                mime,
                d.receipt_size,
                name,
                ts
            ],
        )
        .map_err(|_| LedgerError::storage("expense_receipt_write"))?;
    }
    Ok(())
}
