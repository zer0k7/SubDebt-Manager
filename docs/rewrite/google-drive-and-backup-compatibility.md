# SubDebt Phase 5.2 — Recoverable Backups, Google Drive & Compatibility

Status: **Implemented locally (uncompiled / unexecuted pending Phase 6 CI & device verification).**  
Database schema: **v7** (`core/subdebt-core/src/schema/v7.rs`, forward-only from v6).  
Archive format: **`SDAR` v2** (RSA-3072 OAEP-SHA256 + AES-256-GCM DEK + embedded `SDBK` v1 passphrase-wrapped recovery key envelope). Legacy `SDBK` v1 reader preserved; legacy `SDAB` v1 restricted to same-installation read/convert only.

---

## 1. Recovery Path Evidence Table (Source-Verified; Runtime Pending)

| Path | Worker / Caller | Writer Symbol | Archive Header / Version | Recovery Material | Original Phone Required? | Included Media | Restore Reader | Test Name |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Automatic Google Drive** | `DriveBackupWorker.kt` | `PortableBackupWriter.buildPortableArchive` → `GoogleDriveAppDataProvider.uploadWithOperationId` | `SDAR` v2 (`subdebt_native_backup_v2`) | User recovery passphrase (unlocks embedded `SDBK` v1 RSA-3072 private key envelope) | **No** | Embedded receipts + nested `SDAR` v2 wallet bundle (when prepared while unlocked) | `PortableRecoveryArchive.decryptWithPassphrase` → `restoreNativeBackupBundle` + `PortableRestoreApplier` | `Phase5_2RecoveryEndToEndTest.lostPhoneARecoversCompleteDataReceiptsAndWalletOnCleanPhoneB` + `driveResumableUploadHandles308RateLimitQuotaAndReadBackVerification` |
| **Automatic Daily Folder (10 PM)** | `DailyFolderBackupWorker.kt` | `PortableBackupWriter.buildPortableArchive` → SAF `DocumentFile` + read-back check | `SDAR` v2 (`subdebt_native_backup_v2`) | Same user recovery passphrase (no passphrase stored on disk) | **No** | Embedded receipts + nested `SDAR` v2 wallet bundle (when prepared while unlocked) | Same `PortableRecoveryArchive.decryptWithPassphrase` → `restoreNativeBackupBundle` + `PortableRestoreApplier` | `Phase5_2RecoveryEndToEndTest.lostPhoneARecoversCompleteDataReceiptsAndWalletOnCleanPhoneB` + `phase5_2_portability.rs` |
| **Manual Portable Export** | `BackupCenterSheet.kt` → `BackupController.preparePortableEncryptedBackup` | `PortableBackupWriter.buildPortableArchive` → `CreateDocument` | `SDAR` v2 (`subdebt_native_backup_v2`) | Same user recovery passphrase | **No** | Embedded receipts + nested `SDAR` v2 wallet bundle | Same `PortableRecoveryArchive.decryptWithPassphrase` (legacy `SDBK` v1 reader also preserved) | `Phase5_2RecoveryEndToEndTest.lostPhoneARecoversCompleteDataReceiptsAndWalletOnCleanPhoneB` |
| **Private Device Snapshot** | `BackupCenterSheet.kt` → `BackupController.createDeviceSnapshot` | `LedgerStore.record_backup_snapshot` | SQLite metadata row (`backup_snapshots`) | Local device install only | **Yes** | None (audit record only) | Local snapshot history list only | `phase5_1_backup_restore.rs` |

---

## 2. Key Phase 5.2 Engineering Changes

- **Destination uniqueness (Schema v7):** Rebuilt `auto_backup_runs` with `destination_id` (`folder:<sha256[:16]>` or `drive:<sha256[:16]>`) and partial unique index `UNIQUE (destination_id, schedule_day) WHERE is_manual = 0`. Legacy v6 rows are preserved under `'legacy:' || destination_kind` without guessing current destination ownership. Manual writes do not consume automatic slots. Interrupted claims (`claimed`, `preparing`, `writing`, `verifying`) can be marked `interrupted` and retried safely.
- **Allowlisted portability:** Export includes `people`, `obligations`, `payments`, `allocations`, `accounts`, `financial_events`, `postings`, `category_splits`, `shared_bill_participants`, `budgets`, `person_ledger_links`, `plans`, `plan_occurrences`, `plan_payment_links`, `plan_lifecycle_events`, `receipt_attachments`, `manual_fx_rates`, `report_presets`, and `operations` (dedup history). Excludes `auto_backup_runs`, `cloud_sync_state`, `backup_snapshots`, `reminder_registry`, `reminder_outbox`, `reminder_deliveries`, `budget_alert_state`, `legacy_import_ledger`, PIN verifiers, unlock state, Keystore keys, OAuth tokens, provider grants, absolute paths, and device-bound wallet ciphertext. Restore preserves local `master_enabled = 0`.
- **Drive transport & error reasons:** Files ≥ 5 MB use Drive v3 `uploadType=resumable` with bounded 2 MB chunks, `308 Resume Incomplete` `Range` offset recovery, `404`/`410` session expiry recovery, and independent size + SHA-256 (or streaming `GET ?alt=media` read-back) verification. HTTP `403` parses `error.errors[0].reason`: `storageQuotaExceeded`/`quotaExceeded` → `QUOTA_FULL`, `rateLimitExceeded`/`userRateLimitExceeded`/`backendError`/`internalError` → `DriveRetryableException` (bounded backoff, NOT `Reconnect Google`), consent/auth errors → `DriveAuthRequiredException` (`Reconnect Google`).
- **Drive skip check:** Skips only when `remoteCopyStillExists == true` AND all of `(dbRevision, archiveFormat, protectionVersion, includesWallet, walletBundleRev, receiptRev)` match. Passphrase rotation, `SDAB_V1` → `SDAR_V2` upgrade, media edits, wallet refresh, or deleted remote copy invalidate the skip.
- **Stable CI test signing readiness:** `.github/workflows/native-phase1-test.yml` now supports optional owner-supplied test-only secrets (`TEST_DEBUG_KEYSTORE_B64`, `TEST_DEBUG_KEYSTORE_PASS`, `TEST_DEBUG_KEY_ALIAS`, `TEST_DEBUG_KEY_PASS`) without touching production signing or committing any keystore. Public package ID and SHA-1/SHA-256 fingerprints are exported in `apk-identity.txt`.

---

## 3. Redacted Google Setup & Permissions Summary

| Variant | Application ID | Cloud Project (Public) | Signer Source | Remaining External Action |
| :--- | :--- | :--- | :--- | :--- |
| Legacy Expo production | `com.subdebt.app` | `1039262657006` | Legacy release secrets | Unchanged; console status unverified from checkout |
| Native debug test build | `com.subdebt.app.phase1test` | `1039262657006` (recommended) | Optional `TEST_DEBUG_KEYSTORE_B64` secret or ephemeral runner debug cert | Register `(com.subdebt.app.phase1test, SHA-1)` from `apk-identity.txt` in Google Cloud Console |

Permissions in `native/android/app/src/main/AndroidManifest.xml`: `POST_NOTIFICATIONS` (runtime Android 13+), `RECEIVE_BOOT_COMPLETED`, `INTERNET`, `ACCESS_NETWORK_STATE`. No broad storage, exact alarm, or install-packages permissions declared.
