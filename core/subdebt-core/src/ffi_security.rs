use std::sync::Mutex;

use crate::error::LedgerError;
use crate::legacy_adapter::inspect_legacy_expo_json;
use crate::security_model::{
    AutoBackupRunRecord, BackupBundlePayload, BackupSnapshotRecord, CloudSyncStateRecord,
    LegacyImportPreview, LegacyImportResult, NativeBackupPreview, NativeRestoreResult,
    UpsertWalletItemCommand, WalletItemRecord, WalletMediaRecord,
};
use crate::store::LedgerStore;

fn lock_mut<'a>(
    store: &'a Mutex<LedgerStore>,
) -> Result<std::sync::MutexGuard<'a, LedgerStore>, LedgerError> {
    store.lock().map_err(|_| LedgerError::InternalError)
}

pub(crate) fn upsert_wallet_item(
    store: &Mutex<LedgerStore>,
    cmd: UpsertWalletItemCommand,
) -> Result<WalletItemRecord, LedgerError> {
    lock_mut(store)?.upsert_wallet_item(&cmd)
}

pub(crate) fn list_wallet_items(
    store: &Mutex<LedgerStore>,
    search: Option<String>,
    category: Option<String>,
    include_archived: bool,
) -> Result<Vec<WalletItemRecord>, LedgerError> {
    lock_mut(store)?.list_wallet_items(search.as_deref(), category.as_deref(), include_archived)
}

pub(crate) fn set_wallet_item_archived(
    store: &Mutex<LedgerStore>,
    id: String,
    archived: bool,
    ts: i64,
) -> Result<(), LedgerError> {
    lock_mut(store)?.set_wallet_item_archived(&id, archived, ts)
}

pub(crate) fn delete_wallet_item(
    store: &Mutex<LedgerStore>,
    id: String,
) -> Result<(), LedgerError> {
    lock_mut(store)?.delete_wallet_item(&id)
}

pub(crate) fn add_wallet_media(
    store: &Mutex<LedgerStore>,
    rec: WalletMediaRecord,
) -> Result<(), LedgerError> {
    lock_mut(store)?.add_wallet_media(&rec)
}

pub(crate) fn list_wallet_media(
    store: &Mutex<LedgerStore>,
    wallet_item_id: String,
) -> Result<Vec<WalletMediaRecord>, LedgerError> {
    lock_mut(store)?.list_wallet_media(&wallet_item_id)
}

pub(crate) fn build_backup_bundle(
    store: &Mutex<LedgerStore>,
    includes_wallet: bool,
    today_date: String,
) -> Result<BackupBundlePayload, LedgerError> {
    lock_mut(store)?.build_backup_bundle(includes_wallet, &today_date)
}

pub(crate) fn record_backup_snapshot(
    store: &Mutex<LedgerStore>,
    rec: BackupSnapshotRecord,
) -> Result<(), LedgerError> {
    lock_mut(store)?.record_backup_snapshot(&rec)
}

pub(crate) fn list_backup_snapshots(
    store: &Mutex<LedgerStore>,
) -> Result<Vec<BackupSnapshotRecord>, LedgerError> {
    lock_mut(store)?.list_backup_snapshots()
}

pub(crate) fn upsert_cloud_sync_state(
    store: &Mutex<LedgerStore>,
    rec: CloudSyncStateRecord,
) -> Result<(), LedgerError> {
    lock_mut(store)?.upsert_cloud_sync_state(&rec)
}

pub(crate) fn list_cloud_sync_states(
    store: &Mutex<LedgerStore>,
) -> Result<Vec<CloudSyncStateRecord>, LedgerError> {
    lock_mut(store)?.list_cloud_sync_states()
}

pub(crate) fn preview_legacy_expo(raw_json: String) -> Result<LegacyImportPreview, LedgerError> {
    inspect_legacy_expo_json(&raw_json)
}

pub(crate) fn import_legacy_expo_merge(
    store: &Mutex<LedgerStore>,
    raw_json: String,
    ts: i64,
) -> Result<LegacyImportResult, LedgerError> {
    lock_mut(store)?.import_legacy_expo_merge(&raw_json, ts)
}

pub(crate) fn preview_native_backup(
    store: &Mutex<LedgerStore>,
    raw_json: String,
) -> Result<NativeBackupPreview, LedgerError> {
    lock_mut(store)?.preview_native_backup_bundle(&raw_json)
}

pub(crate) fn restore_native_backup(
    store: &Mutex<LedgerStore>,
    raw_json: String,
    mode: String,
    ts: i64,
) -> Result<NativeRestoreResult, LedgerError> {
    lock_mut(store)?.restore_native_backup_bundle(&raw_json, &mode, ts)
}

pub(crate) fn record_auto_backup_run(
    store: &Mutex<LedgerStore>,
    rec: AutoBackupRunRecord,
) -> Result<(), LedgerError> {
    lock_mut(store)?.record_auto_backup_run(&rec)
}

pub(crate) fn list_auto_backup_runs(
    store: &Mutex<LedgerStore>,
    destination_kind: String,
) -> Result<Vec<AutoBackupRunRecord>, LedgerError> {
    lock_mut(store)?.list_auto_backup_runs(&destination_kind)
}

pub(crate) fn list_auto_backup_runs_for_destination(
    store: &Mutex<LedgerStore>,
    destination_id: String,
) -> Result<Vec<AutoBackupRunRecord>, LedgerError> {
    lock_mut(store)?.list_auto_backup_runs_for_destination(&destination_id)
}

pub(crate) fn mark_interrupted_auto_backup_runs(
    store: &Mutex<LedgerStore>,
    older_than_epoch_ms: i64,
) -> Result<u32, LedgerError> {
    lock_mut(store)?.mark_interrupted_auto_backup_runs(older_than_epoch_ms)
}

pub(crate) fn mark_auto_backup_pruned(
    store: &Mutex<LedgerStore>,
    id: String,
) -> Result<(), LedgerError> {
    lock_mut(store)?.mark_auto_backup_pruned(&id)
}
