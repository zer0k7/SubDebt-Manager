# SubDebt Data Protection, Key Boundaries & Backup Reference (Phase 5)

## Sensitive-Data Protection Table
| Data Category | Who Needs It | Protection / Key Ownership | While Locked | Backup Inclusion | Lost-Key Behavior |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Ledger records (people, accounts, events, plans, budgets) | Rust core, UI, local reminder engine | App-private `noBackupFilesDir/subdebt_ledger_v1.db` (schema v5). **Not whole-DB encrypted** so background alarm checks can evaluate due balances without unlocking wallet | Hidden behind neutral `LockScreen` UI | Included in device & portable archives | Readable with DB/portable archive |
| UI preferences & privacy mask | Kotlin DataStore | App-private `subdebt_native_prefs` | Only theme/lock state hydrated | Selected prefs only; excludes PIN & timeouts | Defaults safely |
| Receipt attachments | Entry detail & statements | Private `noBackupFilesDir/receipts/` (10 MB cap, SAF picker) | Hidden behind lock screen | Included by metadata/opt-in | Missing-file recovery notice shown |
| Wallet secret payloads | Authenticated owner only | **Android Keystore AES-256-GCM** (`subdebt_wallet_v1`), fresh random IV, AAD `wallet:<id>|v1`. Zero raw keys passed to Rust | Sealed ciphertext only; zero plaintext in state/search | Explicit owner opt-in required; excluded if locked | Ciphertext preserved; never wiped; restore from portable archive |
| Wallet front/back media | Authenticated owner only | Separate **Android Keystore AES-256-GCM** (`subdebt_wallet_media_v1`) | Opaque encrypted files | Explicit opt-in only | Preserved; recovery message |
| Portable encrypted archive (`.sdbk`) | Cross-device restore | **PBKDF2WithHmacSHA256** (120,000 iter, fresh 16-byte salt) + **AES-256-GCM** (`SDBK` v1 header authenticated as AAD) | Always encrypted | Owner-saved via SAF | Cannot be decrypted if passphrase is lost |
| App unlock PIN verifier | App lock gate only | **PBKDF2WithHmacSHA256** (100,000 iter, fresh salt, constant-time verify). Never cleartext, never sole wallet protection | Verified on unlock with cooldown throttling | **Excluded** | Resetting PIN never unlocks wallet |
| Cloud credentials & OAuth tokens | Opt-in cloud upload only | Kept separate from backups; HTTPS WebDAV requires TLS | Never active without opt-in | **Excluded** | Re-authenticate manually |

## Backup Center Coverage & Exclusions
- **On this device:** Private verified snapshot metadata (`backup_snapshots`, non-portable when referencing device-bound wallet keys).
- **Saved to a folder (SAF):** Portable encrypted `.sdbk` archive written through `ActivityResultContracts.CreateDocument`.
- **Cloud backup (optional, opt-in only):** `android.permission.INTERNET` added in Phase 5 strictly for user-initiated cloud providers.
  - **HTTPS WebDAV:** Implemented (`WebDavBackupProvider.kt`) with HTTPS-only enforcement and standard TLS validation.
  - **Google Drive (`appDataFolder`):** Interface & capability notice implemented (`GoogleDriveAppDataProvider.kt`). Debug package OAuth client registration is **not embedded** — remains unconfigured until registered in Google Cloud Console.
  - **Dropbox & OneDrive:** Marked honestly as unconfigured in this build (zero fake Connect controls).

## Legacy Expo Migration Paths
- **Supported now (test app):** User-selected read-only **Expo `v2.24.0` schema 7 JSON** import via `legacy_adapter.rs` (`Merge`, idempotent via `legacy_import_ledger`).
  - Does **not** infer account withdrawal links by `(account, amount, date)` alone (`34` expenses and `22` passbook records remain distinct until reviewed).
  - Preserves `settled` flags as review evidence without inventing synthetic payments.
  - Flags legacy `enc_v1:` / `enc_v2:` wallet items as `unreadable_legacy_cipher` without displaying "No number stored".
  - Excludes legacy `securityPinCode` from import and export.
- **Deferred to Phase 6:** Same-package signed upgrade bridge (only possible when production signing matches), physical device Keystore/backup/cloud end-to-end tests, and final cutover checklist.
