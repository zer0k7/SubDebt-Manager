use rusqlite::{params, OptionalExtension};
use uuid::Uuid;

use crate::error::LedgerError;
use crate::security_model::{UpsertWalletItemCommand, WalletItemRecord, WalletMediaRecord};
use crate::store::{normalize_required_label, LedgerStore};

impl LedgerStore {
    pub fn upsert_wallet_item(
        &mut self,
        cmd: &UpsertWalletItemCommand,
    ) -> Result<WalletItemRecord, LedgerError> {
        let nickname = normalize_required_label(&cmd.nickname, "wallet_nickname_required", 80)?;
        let valid_cat = matches!(
            cmd.category.as_str(),
            "card" | "document" | "membership" | "id" | "bank" | "custom"
        );
        if !valid_cat {
            return Err(LedgerError::validation("invalid_wallet_category"));
        }
        if cmd.ciphertext_b64.trim().is_empty()
            || cmd.iv_b64.trim().is_empty()
            || cmd.key_alias.trim().is_empty()
        {
            return Err(LedgerError::validation("wallet_ciphertext_required"));
        }
        let id = cmd
            .id
            .clone()
            .filter(|s| !s.trim().is_empty())
            .unwrap_or_else(|| Uuid::new_v4().to_string());
        let existing_created: Option<i64> = self
            .conn
            .query_row(
                "SELECT created_at_epoch_ms FROM wallet_items WHERE id = ?1",
                params![id],
                |r| r.get(0),
            )
            .optional()
            .map_err(|_| LedgerError::storage("load_wallet_created"))?;
        let created_at = existing_created.unwrap_or(cmd.timestamp_epoch_ms);
        self.conn.execute(
            "INSERT INTO wallet_items (id, category, nickname, issuer, masked_last4, ciphertext_b64, iv_b64, key_alias, aad_version, is_archived, needs_legacy_review, created_at_epoch_ms, updated_at_epoch_ms)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, 0, ?10, ?11, ?12)
             ON CONFLICT (id) DO UPDATE SET
               category = excluded.category,
               nickname = excluded.nickname,
               issuer = excluded.issuer,
               masked_last4 = excluded.masked_last4,
               ciphertext_b64 = excluded.ciphertext_b64,
               iv_b64 = excluded.iv_b64,
               key_alias = excluded.key_alias,
               aad_version = excluded.aad_version,
               needs_legacy_review = excluded.needs_legacy_review,
               updated_at_epoch_ms = excluded.updated_at_epoch_ms",
            params![id, cmd.category, nickname, cmd.issuer, cmd.masked_last4, cmd.ciphertext_b64, cmd.iv_b64, cmd.key_alias, cmd.aad_version, if cmd.needs_legacy_review { 1i64 } else { 0i64 }, created_at, cmd.timestamp_epoch_ms],
        ).map_err(|_| LedgerError::storage("upsert_wallet_failed"))?;

        Ok(WalletItemRecord {
            id,
            category: cmd.category.clone(),
            nickname,
            issuer: cmd.issuer.clone(),
            masked_last4: cmd.masked_last4.clone(),
            ciphertext_b64: cmd.ciphertext_b64.clone(),
            iv_b64: cmd.iv_b64.clone(),
            key_alias: cmd.key_alias.clone(),
            aad_version: cmd.aad_version,
            is_archived: false,
            needs_legacy_review: cmd.needs_legacy_review,
            created_at_epoch_ms: created_at,
            updated_at_epoch_ms: cmd.timestamp_epoch_ms,
        })
    }

    pub fn list_wallet_items(
        &self,
        search: Option<&str>,
        category: Option<&str>,
        include_archived: bool,
    ) -> Result<Vec<WalletItemRecord>, LedgerError> {
        let mut stmt = self.conn.prepare(
            "SELECT id, category, nickname, issuer, masked_last4, ciphertext_b64, iv_b64, key_alias, aad_version, is_archived, needs_legacy_review, created_at_epoch_ms, updated_at_epoch_ms
             FROM wallet_items ORDER BY is_archived ASC, updated_at_epoch_ms DESC",
        ).map_err(|_| LedgerError::storage("prep_wallet_list"))?;
        let needle = search
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty());
        let cat_filter = category
            .map(|s| s.trim().to_lowercase())
            .filter(|s| !s.is_empty());
        let rows = stmt
            .query_map([], |r| {
                Ok(WalletItemRecord {
                    id: r.get(0)?,
                    category: r.get(1)?,
                    nickname: r.get(2)?,
                    issuer: r.get(3)?,
                    masked_last4: r.get(4)?,
                    ciphertext_b64: r.get(5)?,
                    iv_b64: r.get(6)?,
                    key_alias: r.get(7)?,
                    aad_version: r.get(8)?,
                    is_archived: r.get::<_, i64>(9)? != 0,
                    needs_legacy_review: r.get::<_, i64>(10)? != 0,
                    created_at_epoch_ms: r.get(11)?,
                    updated_at_epoch_ms: r.get(12)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_wallet_list"))?;
        let mut out = Vec::new();
        for res in rows {
            let item = res.map_err(|_| LedgerError::storage("r_wallet_list"))?;
            if !include_archived && item.is_archived {
                continue;
            }
            if let Some(ref cf) = cat_filter {
                if item.category.to_lowercase() != *cf {
                    continue;
                }
            }
            if let Some(ref q) = needle {
                let hit = item.nickname.to_lowercase().contains(q)
                    || item
                        .issuer
                        .as_deref()
                        .map(|i| i.to_lowercase().contains(q))
                        .unwrap_or(false)
                    || item
                        .masked_last4
                        .as_deref()
                        .map(|m| m.to_lowercase().contains(q))
                        .unwrap_or(false)
                    || item.category.to_lowercase().contains(q);
                if !hit {
                    continue;
                }
            }
            out.push(item);
        }
        Ok(out)
    }

    pub fn set_wallet_item_archived(
        &mut self,
        id: &str,
        archived: bool,
        ts: i64,
    ) -> Result<(), LedgerError> {
        self.conn
            .execute(
                "UPDATE wallet_items SET is_archived = ?1, updated_at_epoch_ms = ?2 WHERE id = ?3",
                params![if archived { 1i64 } else { 0i64 }, ts, id],
            )
            .map_err(|_| LedgerError::storage("arch_wallet_failed"))?;
        Ok(())
    }

    pub fn delete_wallet_item(&mut self, id: &str) -> Result<(), LedgerError> {
        self.conn
            .execute(
                "DELETE FROM wallet_media WHERE wallet_item_id = ?1",
                params![id],
            )
            .map_err(|_| LedgerError::storage("del_wallet_media"))?;
        self.conn
            .execute("DELETE FROM wallet_items WHERE id = ?1", params![id])
            .map_err(|_| LedgerError::storage("del_wallet_item"))?;
        Ok(())
    }

    pub fn add_wallet_media(&mut self, rec: &WalletMediaRecord) -> Result<(), LedgerError> {
        self.conn.execute(
            "INSERT INTO wallet_media (id, wallet_item_id, slot, relative_path, iv_b64, key_alias, mime_type, byte_size, created_at_epoch_ms)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9)",
            params![rec.id, rec.wallet_item_id, rec.slot, rec.relative_path, rec.iv_b64, rec.key_alias, rec.mime_type, rec.byte_size as i64, rec.created_at_epoch_ms],
        ).map_err(|_| LedgerError::storage("ins_wallet_media"))?;
        Ok(())
    }

    pub fn list_wallet_media(
        &self,
        wallet_item_id: &str,
    ) -> Result<Vec<WalletMediaRecord>, LedgerError> {
        let mut s = self.conn.prepare(
            "SELECT id, wallet_item_id, slot, relative_path, iv_b64, key_alias, mime_type, byte_size, created_at_epoch_ms FROM wallet_media WHERE wallet_item_id = ?1",
        ).map_err(|_| LedgerError::storage("prep_wm"))?;
        let rows = s
            .query_map(params![wallet_item_id], |r| {
                Ok(WalletMediaRecord {
                    id: r.get(0)?,
                    wallet_item_id: r.get(1)?,
                    slot: r.get(2)?,
                    relative_path: r.get(3)?,
                    iv_b64: r.get(4)?,
                    key_alias: r.get(5)?,
                    mime_type: r.get(6)?,
                    byte_size: r.get::<_, i64>(7)? as u64,
                    created_at_epoch_ms: r.get(8)?,
                })
            })
            .map_err(|_| LedgerError::storage("q_wm"))?;
        rows.collect::<Result<Vec<_>, _>>()
            .map_err(|_| LedgerError::storage("r_wm"))
    }
}
