use rusqlite::{params, OptionalExtension, TransactionBehavior};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::money::{normalize_currency, parse_positive_minor, validate_iso_date};
use crate::money_model::{FinancialEventKind, RecordExpenseCommand, RecordIncomeCommand};
use crate::reports_model::{
    CsvImportBatchRequest, CsvImportBatchResult, ManualFxRateRecord, ReceiptAttachmentRecord,
    ReportPresetRecord, ReportRequest,
};
use crate::store::{accounts_repo::load_account_row, queue_reminder_refresh, LedgerStore};
use crate::tools_engine::{escape_csv_text, format_csv_minor_decimal};

impl LedgerStore {
    pub fn add_receipt_attachment(
        &mut self,
        event_id: &str,
        relative_path: &str,
        mime_type: &str,
        byte_size: u64,
        display_name: &str,
        created_at_epoch_ms: i64,
    ) -> Result<ReceiptAttachmentRecord, LedgerError> {
        let id = Uuid::new_v4().to_string();
        self.conn.execute(
            "INSERT INTO receipt_attachments (id, event_id, relative_path, mime_type, byte_size, display_name, created_at_epoch_ms)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7)",
            params![id, event_id, relative_path, mime_type, byte_size as i64, display_name, created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("insert_receipt_failed"))?;
        Ok(ReceiptAttachmentRecord {
            id,
            event_id: event_id.to_string(),
            relative_path: relative_path.to_string(),
            mime_type: mime_type.to_string(),
            byte_size,
            display_name: display_name.to_string(),
            created_at_epoch_ms,
        })
    }

    pub fn list_receipt_attachments(
        &self,
        event_id: &str,
    ) -> Result<Vec<ReceiptAttachmentRecord>, LedgerError> {
        let mut s = self.conn.prepare(
            "SELECT id, event_id, relative_path, mime_type, byte_size, display_name, created_at_epoch_ms
             FROM receipt_attachments WHERE event_id = ?1 ORDER BY created_at_epoch_ms DESC",
        ).map_err(|_| LedgerError::storage("prep_receipts"))?;
        let rows = s
            .query_map(params![event_id], |r| {
                Ok(ReceiptAttachmentRecord {
                    id: r.get(0)?,
                    event_id: r.get(1)?,
                    relative_path: r.get(2)?,
                    mime_type: r.get(3)?,
                    byte_size: r.get::<_, i64>(4)? as u64,
                    display_name: r.get(5)?,
                    created_at_epoch_ms: r.get(6)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_receipts"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_receipts"))
    }

    pub fn delete_receipt_attachment(&mut self, attachment_id: &str) -> Result<(), LedgerError> {
        self.conn
            .execute(
                "DELETE FROM receipt_attachments WHERE id = ?1",
                params![attachment_id],
            )
            .map_err(|_| LedgerError::storage("del_receipt_failed"))?;
        Ok(())
    }

    pub fn upsert_manual_fx_rate(&mut self, rec: &ManualFxRateRecord) -> Result<(), LedgerError> {
        let base = normalize_currency(&rec.base_currency)?;
        let quote = normalize_currency(&rec.quote_currency)?;
        let as_of = validate_iso_date(&rec.as_of_date)?;
        if rec.rate_scaled <= 0 {
            return Err(LedgerError::validation("invalid_fx_rate"));
        }
        self.conn.execute(
            "INSERT INTO manual_fx_rates (base_currency, quote_currency, rate_scaled, as_of_date, note, updated_at_epoch_ms)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6)
             ON CONFLICT (base_currency, quote_currency) DO UPDATE SET
               rate_scaled = excluded.rate_scaled, as_of_date = excluded.as_of_date, note = excluded.note, updated_at_epoch_ms = excluded.updated_at_epoch_ms",
            params![base, quote, rec.rate_scaled, as_of, rec.note, rec.updated_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("upsert_fx_failed"))?;
        Ok(())
    }

    pub fn list_manual_fx_rates(&self) -> Result<Vec<ManualFxRateRecord>, LedgerError> {
        let mut s = self.conn.prepare(
            "SELECT base_currency, quote_currency, rate_scaled, as_of_date, note, updated_at_epoch_ms FROM manual_fx_rates ORDER BY base_currency ASC, quote_currency ASC",
        ).map_err(|_| LedgerError::storage("prep_fx"))?;
        let rows = s
            .query_map([], |r| {
                Ok(ManualFxRateRecord {
                    base_currency: r.get(0)?,
                    quote_currency: r.get(1)?,
                    rate_scaled: r.get(2)?,
                    as_of_date: r.get(3)?,
                    note: r.get(4)?,
                    updated_at_epoch_ms: r.get(5)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_fx"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_fx"))
    }

    pub fn save_report_preset(
        &mut self,
        name: &str,
        config_json: &str,
        ts: i64,
    ) -> Result<ReportPresetRecord, LedgerError> {
        let id = Uuid::new_v4().to_string();
        self.conn.execute(
            "INSERT INTO report_presets (id, name, config_json, updated_at_epoch_ms) VALUES (?1, ?2, ?3, ?4)",
            params![id, name.trim(), config_json, ts],
        ).map_err(|_| LedgerError::storage("save_preset_failed"))?;
        Ok(ReportPresetRecord {
            id,
            name: name.trim().to_string(),
            config_json: config_json.to_string(),
            updated_at_epoch_ms: ts,
        })
    }

    pub fn list_report_presets(&self) -> Result<Vec<ReportPresetRecord>, LedgerError> {
        let mut s = self.conn.prepare("SELECT id, name, config_json, updated_at_epoch_ms FROM report_presets ORDER BY updated_at_epoch_ms DESC")
            .map_err(|_| LedgerError::storage("prep_presets"))?;
        let rows = s
            .query_map([], |r| {
                Ok(ReportPresetRecord {
                    id: r.get(0)?,
                    name: r.get(1)?,
                    config_json: r.get(2)?,
                    updated_at_epoch_ms: r.get(3)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_presets"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_presets"))
    }

    pub fn export_report_csv(
        &self,
        req: &ReportRequest,
        mask_names: bool,
    ) -> Result<String, LedgerError> {
        let rep = self.query_report(req)?;
        let mut out = String::from("Date,Type,Category,Account,Amount,Currency,Note,Reference\n");
        for ev in rep.events {
            let signed = match ev.kind {
                FinancialEventKind::Income | FinancialEventKind::Refund => ev.gross_amount_minor,
                FinancialEventKind::Expense | FinancialEventKind::SharedBill => {
                    -ev.user_share_minor
                }
                _ => ev.account_delta_minor.unwrap_or(ev.gross_amount_minor),
            };
            let acc_label = if mask_names {
                "Masked".to_string()
            } else {
                ev.primary_account_name.unwrap_or_default()
            };
            let note_label = if mask_names {
                String::new()
            } else {
                [ev.merchant, ev.local_time, ev.payment_method, ev.note]
                    .into_iter()
                    .flatten()
                    .collect::<Vec<_>>()
                    .join(" · ")
            };
            let line = format!(
                "{},{},{},{},{},{},{},{}\n",
                escape_csv_text(&ev.effective_date),
                escape_csv_text(ev.kind.as_str()),
                escape_csv_text(ev.category.as_deref().unwrap_or("")),
                escape_csv_text(&acc_label),
                format_csv_minor_decimal(signed),
                escape_csv_text(&ev.currency),
                escape_csv_text(&note_label),
                escape_csv_text(&ev.id)
            );
            out.push_str(&line);
        }
        Ok(out)
    }

    pub fn import_csv_batch(
        &mut self,
        req: &CsvImportBatchRequest,
    ) -> Result<CsvImportBatchResult, LedgerError> {
        let currency = normalize_currency(&req.currency)?;
        {
            let tx = self
                .conn
                .transaction_with_behavior(TransactionBehavior::Immediate)
                .map_err(|_| LedgerError::storage("tx_begin_failed"))?;
            let _ = load_account_row(&tx, &req.account_id)?;
            tx.execute(
                "INSERT OR IGNORE INTO csv_import_batches (id, source_name, account_id, imported_count, skipped_count, failed_count, total_minor, currency, created_at_epoch_ms)
                 VALUES (?1, ?2, ?3, 0, 0, 0, 0, ?4, ?5)",
                params![req.batch_id, req.source_name, req.account_id, currency, req.created_at_epoch_ms],
            ).map_err(|_| LedgerError::storage("insert_batch_failed"))?;
            tx.commit()
                .map_err(|_| LedgerError::storage("tx_commit_failed"))?;
        }

        let (mut imported, mut skipped, mut failed, mut net_total) = (0u32, 0u32, 0u32, 0i64);
        let mut errors = Vec::new();
        for (idx, row) in req.rows.iter().enumerate() {
            let exists: Option<i64> = self
                .conn
                .query_row(
                    "SELECT 1 FROM csv_import_rows WHERE batch_id = ?1 AND row_key = ?2",
                    params![req.batch_id, row.row_key],
                    |r| r.get(0),
                )
                .optional()
                .map_err(|_| LedgerError::storage("check_csv_row"))?;
            if exists.is_some() {
                skipped += 1;
                continue;
            }
            if normalize_currency(&row.currency).unwrap_or_default() != currency {
                failed += 1;
                errors.push(format!("Row {}: currency mismatch", idx + 1));
                continue;
            }
            let Ok(amt_minor) = parse_positive_minor(&row.amount_input, &currency) else {
                failed += 1;
                errors.push(format!("Row {}: invalid amount", idx + 1));
                continue;
            };
            let op_id = format!("csv:{}:{}", req.batch_id, row.row_key);
            let res = if row.kind.eq_ignore_ascii_case("income") {
                self.record_income(&RecordIncomeCommand {
                    operation_id: op_id,
                    account_id: req.account_id.clone(),
                    currency: currency.clone(),
                    amount_input: row.amount_input.clone(),
                    effective_date: row.effective_date.clone(),
                    category: row.category.clone(),
                    note: row.note.clone(),
                    created_at_epoch_ms: req.created_at_epoch_ms,
                })
            } else {
                self.record_expense(&RecordExpenseCommand {
                    operation_id: op_id,
                    account_id: req.account_id.clone(),
                    currency: currency.clone(),
                    amount_input: row.amount_input.clone(),
                    effective_date: row.effective_date.clone(),
                    category: row.category.clone(),
                    note: row.note.clone(),
                    splits: Vec::new(),
                    created_at_epoch_ms: req.created_at_epoch_ms,
                })
            };
            match res {
                Ok(cmd_res) => {
                    let ev_id = cmd_res.created_entity_id;
                    self.conn.execute(
                        "INSERT OR IGNORE INTO csv_import_rows (batch_id, row_key, event_id) VALUES (?1, ?2, ?3)",
                        params![req.batch_id, row.row_key, ev_id],
                    ).map_err(|_| LedgerError::storage("insert_csv_row"))?;
                    imported += 1;
                    net_total += if row.kind.eq_ignore_ascii_case("income") {
                        amt_minor
                    } else {
                        -amt_minor
                    };
                }
                Err(_) => {
                    failed += 1;
                    errors.push(format!("Row {}: rejected by ledger rules", idx + 1));
                }
            }
        }
        let tx = self
            .conn
            .transaction_with_behavior(TransactionBehavior::Immediate)
            .map_err(|_| LedgerError::storage("tx_begin_batch_fin"))?;
        tx.execute(
            "UPDATE csv_import_batches SET imported_count = imported_count + ?1, skipped_count = skipped_count + ?2, failed_count = failed_count + ?3, total_minor = ?4 WHERE id = ?5",
            params![imported as i64, skipped as i64, failed as i64, net_total, req.batch_id],
        ).map_err(|_| LedgerError::storage("update_batch_failed"))?;
        queue_reminder_refresh(&tx, "csv_import_committed", req.created_at_epoch_ms)?;
        tx.commit()
            .map_err(|_| LedgerError::storage("tx_commit_batch_fin"))?;
        Ok(CsvImportBatchResult {
            batch_id: req.batch_id.clone(),
            imported_count: imported,
            skipped_count: skipped,
            failed_count: failed,
            errors,
            net_total_minor: net_total,
        })
    }
}
