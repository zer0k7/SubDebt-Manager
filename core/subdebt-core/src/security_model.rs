use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct WalletItemRecord {
    pub id: String,
    pub category: String,
    pub nickname: String,
    pub issuer: Option<String>,
    pub masked_last4: Option<String>,
    pub ciphertext_b64: String,
    pub iv_b64: String,
    pub key_alias: String,
    pub aad_version: i64,
    pub is_archived: bool,
    pub needs_legacy_review: bool,
    pub created_at_epoch_ms: i64,
    pub updated_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct UpsertWalletItemCommand {
    pub id: Option<String>,
    pub category: String,
    pub nickname: String,
    pub issuer: Option<String>,
    pub masked_last4: Option<String>,
    pub ciphertext_b64: String,
    pub iv_b64: String,
    pub key_alias: String,
    pub aad_version: i64,
    pub needs_legacy_review: bool,
    pub timestamp_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct WalletMediaRecord {
    pub id: String,
    pub wallet_item_id: String,
    pub slot: String,
    pub relative_path: String,
    pub iv_b64: String,
    pub key_alias: String,
    pub mime_type: String,
    pub byte_size: u64,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BackupSnapshotRecord {
    pub id: String,
    pub target_kind: String,
    pub destination_label: String,
    pub is_portable: bool,
    pub includes_wallet: bool,
    pub manifest_sha256: String,
    pub schema_version: i64,
    pub db_revision: u64,
    pub status: String,
    pub error_message: Option<String>,
    pub created_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct CloudSyncStateRecord {
    pub provider_id: String,
    pub remote_snapshot_id: Option<String>,
    pub remote_revision: Option<u64>,
    pub last_uploaded_at_epoch_ms: Option<i64>,
    pub last_status: String,
    pub last_error: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct BackupBundlePayload {
    pub json_payload: String,
    pub manifest_sha256: String,
    pub schema_version: i64,
    pub db_revision: u64,
    pub record_count: u32,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LegacyImportPreview {
    pub source_version: String,
    pub source_schema_version: i64,
    pub subscriptions_count: u32,
    pub debts_count: u32,
    pub credits_count: u32,
    pub embedded_payments_count: u32,
    pub expenses_count: u32,
    pub incomes_count: u32,
    pub accounts_count: u32,
    pub passbook_count: u32,
    pub wallet_items_count: u32,
    pub custom_categories_count: u32,
    pub warnings: Vec<String>,
    pub has_plaintext_wallet: bool,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct LegacyImportResult {
    pub installed_files: Vec<String>,
    pub imported_count: u32,
    pub skipped_count: u32,
    pub flagged_for_review_count: u32,
    pub unreadable_wallet_count: u32,
    pub warnings: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct AutoBackupRunRecord {
    pub id: String,
    pub destination_kind: String,
    pub destination_id: String,
    pub schedule_day: String,
    pub schedule_generation: i64,
    pub is_manual: bool,
    pub file_name: String,
    pub doc_uri_hash: String,
    pub remote_or_doc_ref: Option<String>,
    pub manifest_sha256: String,
    pub archive_format: String,
    pub protection_version: i64,
    pub includes_wallet: bool,
    pub wallet_bundle_rev: i64,
    pub receipt_rev: i64,
    pub db_revision: u64,
    pub byte_size: u64,
    pub status: String,
    pub created_at_epoch_ms: i64,
    pub updated_at_epoch_ms: i64,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct NativeBackupPreview {
    pub format: String,
    pub schema_version: i64,
    pub db_revision: u64,
    pub includes_wallet: bool,
    pub has_full_tables: bool,
    pub people_count: u32,
    pub accounts_count: u32,
    pub events_count: u32,
    pub plans_count: u32,
    pub wallet_items_count: u32,
    pub receipts_count: u32,
    pub operations_count: u32,
    pub conflict_count: u32,
    pub warnings: Vec<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct NativeRestoreResult {
    pub mode: String,
    pub inserted_rows: u32,
    pub skipped_rows: u32,
    pub replaced_tables: u32,
    pub restored_revision: u64,
    pub warnings: Vec<String>,
}
