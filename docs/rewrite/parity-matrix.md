# SubDebt Existing App Audit & Parity Matrix

Audit baseline: repository `HEAD` `686d828afde36f9a1a11aa2af62484781f6bc9b2` (`v2.25.0`, `app.json` `versionCode: 52`, `package.json` `version: 2.25.0`).
Note: Original user backup JSON, PDF statement, and screenshots were not present in this checkout. Every code finding below cites the inspected file and symbol. Supplied regression observations are preserved as test expectations.

Permanent Android design requirement (Phases 2–6): see [design-system-and-devices.md](design-system-and-devices.md) for the adaptive design system, device matrix, Phase 1 component audit, and acceptance criteria applying to every subsequent phase.

Architecture and source-size rules (Phase 3A onward): see [architecture-and-size-rules.md](architecture-and-size-rules.md). Google Drive, daily folder backups, restore, and permissions (Phase 5.1–5.2): see [google-drive-and-backup-compatibility.md](google-drive-and-backup-compatibility.md). Telegram, brand provenance/gallery, and motion matrix (Phase 5.3–5.4): see [motion-and-interaction-matrix.md](motion-and-interaction-matrix.md), [brand-provenance-manifest.json](brand-provenance-manifest.json), and [brand-gallery.html](brand-gallery.html). Release metadata schema, Liquid Glass surface inventory & Phase 6 checklist (Phase 5.4–5.5): see [release-metadata.schema.json](release-metadata.schema.json), [liquid-glass-surface-inventory.md](liquid-glass-surface-inventory.md), [phase6-verification-checklist.md](phase6-verification-checklist.md), and [owner-test-guide.md](owner-test-guide.md).

## Confirmed Source-Level Findings

| Area | File & Symbol | Confirmed Behavior | Divergence / Risk |
| :--- | :--- | :--- | :--- |
| Storage wrapper | `storage/mmkv.ts` (`storage`) | Wraps `@react-native-async-storage/async-storage` (`AsyncStorage`), not MMKV | `rules.md` claims MMKV; writes are uncoordinated per-key JSON blobs with no cross-store transactions |
| Authoritative debt/credit state | `hooks/useDebts.ts`, `hooks/useCredits.ts` | Separate `debts_v1` and `credits_v1` JSON arrays using JS floating-point `amount` and mutable `isPaid` / `isReturned` flags | Each hook instance holds separate React state; `addPayment` and `deletePayment` do not `await saveDebts`/`saveCredits`; `autoArchiveSetting` filters rows inside hook |
| Payment allocation & settlement | `useDebts.ts` (`addPayment`, `settlePersonDebtsFifo`), `useCredits.ts` (`addPayment`, `settlePersonCreditsFifo`) | `addPayment` checks `remaining <= 0`; FIFO checks `remainingAfter <= 0.01`, skips `remainingInBase <= 0.005`, rounds via `toFixed(2)` | Divergent thresholds; silent float rounding; matches people by `normalizePersonKey(personName)` (duplicate names merge) |
| Ledger replay | `utils/personLedger.ts` (`buildPersonLedgers`) | Groups by normalized name; synthesizes `cr-settle-*` / `db-settle-*` event when `isReturned`/`isPaid` is true and recorded payments sum `< amount - 0.01` | Explains ₹4,200 credit with ₹2,200 paid showing settled before final ₹2,000; `rawEvents.sort` has no same-day tie-breaker |
| Due card amounts | `components/DebtCard.tsx:81`, `components/CreditCard.tsx:68`, `app/(tabs)/home.tsx:229`, `utils/cashflowForecast.ts:74` | Renders `debt.amount` and `credit.amount` (original principal) | Home, due cards, and forecast display ₹5,000 while ledger calculates ₹2,450 outstanding |
| Home totals & currency | `app/(tabs)/home.tsx:161-163` | Calls `getDebtTotal()` and `getCreditTotal()` with no `convertAmount` argument | Mixed currencies summed raw into one total |
| Subscription outflow | `app/(tabs)/home.tsx:163`, `hooks/useSubscriptions.ts` (`getTotalAmount`, `getMonthlyBurnRate`) | Home calls `getTotalAmount()` summing sticker prices of active non-expired plans including trials | Explains ₹5,546 vs ₹1,622 normalized monthly paid-plan equivalent (and ₹1,123 after pausing ₹499 plan) |
| Empty history forecast | `utils/cashflowForecast.ts:50` | Returns `dailyBurnRate = 0` when no spending entries exist | Cannot distinguish unknown/empty history from confirmed zero spend |
| Accounts vs spending | `hooks/useAccounts.ts`, `hooks/useDailySpending.ts` | Separate `accounts_v1`, `account_transactions_v1`, and `daily_spending_v1` arrays | Account reference string alone cannot prove withdrawal; no FK or atomic cross-table write |
| Backup & export security | `utils/exportData.ts:218-219, 300, 328, 346-352` | Calls `unsealWalletItems()` and puts plaintext `walletItems` and `securityPinCode` into export object; encrypts only if master password is enabled | Standard JSON export writes card details, CVV, PIN, and app PIN in readable JSON |
| Wallet at-rest cipher | `utils/walletSecurity.ts` (`sealSecretValue`, `generateKeystream`, `computeMac`) | Custom SHA-256 counter-XOR stream and truncated SHA-256 MAC keyed by `SecureStore` (`subdebt_wallet_master_key_v1`) | Not standard AEAD (AES-GCM); unsealed values pass through silently |
| Backup encryption | `utils/cryptoVault.ts` (`encryptVaultData`, `decryptVaultData`) | Uses PBKDF2-SHA256 (100,000 iterations) + AES-256-GCM via WebCrypto or `@noble/ciphers` | Strong envelope format when enabled; must be preserved for Phase 5 migration |
| Android permissions | `app.json` | Declares `CAMERA`, `INTERNET`, `READ_CONTACTS` | Contradicts `AGENTS.md` rule limiting permissions to `CAMERA`, `INTERNET` |
| Entry form persistence | `app/modals/add-debt.tsx`, `app/modals/add-credit.tsx` | Calls `addDebt`/`addCredit` without `await` and navigates back; mixes `toDateKey` with `new Date().toISOString()` in `person-ledger.tsx` | Race on rapid exit; inconsistent date representations |

## Transaction Trace (Existing App)

1. Input forms (`add-debt.tsx`, `add-credit.tsx`, `person-ledger.tsx`) collect float `Number(amount)` and call `addDebt`/`addCredit` or `settlePerson*Fifo`.
2. `useDebts.ts` / `useCredits.ts` mutate a hook-local array and call `storage.set` on AsyncStorage (`debts_v1` / `credits_v1`), firing `syncNotifications` without waiting.
3. Readers diverge: `DebtCard`/`CreditCard`/`home.tsx` upcoming alerts/`cashflowForecast.ts` read original `amount`; `useDebts.getTotalPendingAmount` reads `amount - sum(payments)` filtered by `isPaid` and `autoArchiveSetting`; `personLedger.ts` reads `rawDebts`/`rawCredits` and invents settlement events from boolean flags; `pdfExporter.ts` / `pdf/sections.ts` reads caller-supplied snapshot totals.

## Feature Parity Matrix (Phases 1 to 6)

| Feature | Existing Stored Fields / Keys | Working Behavior | Known Issues | Decision | Target Phase |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Launch & splash | `has_seen_onboarding`, `default_launch_tab` | Fast launch routing in `app/index.tsx` | Native logo flash risk noted in rules | Preserve fast launch, native splash | 1 (base) / 4 |
| Onboarding | `has_seen_onboarding` | First-run walkthrough (`app/onboarding.tsx`) | Must not show demo balances | Redesign concise opt-in intro | 4 |
| Appearance | `app_theme`, `app_accent_color`, `card_density_mode` | Dark/light theme, accent, density | Inert or inconsistent controls across views | Redesign with live DataStore-backed controls + reduced effects | 1 |
| Privacy | `privacy_mode_enabled`, `privacy_screen_enabled`, `is_biometric_auth_enabled`, `security_pin_code` | Amount masking, lock context | Plaintext PIN in unencrypted JSON export | Redesign with Android Keystore + FLAG_SECURE | 5 |
| Regional preferences | `user_currency`, `week_start_day`, `number_format`, `date_format` | INR & multi-currency, Indian grouping | Mixed currencies summed raw on Home | Preserve; enforce currency identity in Rust core | 1 (INR & currency model) / 4 |
| Contacts | `personName`, `phoneNumber` on debts/credits; `READ_CONTACTS` | Picker in add forms | Duplicate names merge by `normalizePersonKey` | Redesign with stable `person_id` UUID; optional phone, no contact permission in Phase 1 | 1 |
| Debts | `debts_v1` (`id`, `personName`, `amount`, `currency`, `purpose`, `takenDate`, `dueDate`, `isPaid`, `paidDate`, `payments[]`, reminders) | CRUD, partial payments, FIFO settle | Principal shown on card; float math; flag drift; unawaited writes | Redesign as immutable obligation + payment + allocation tables in Rust/SQLite | 1 |
| Credits | `credits_v1` (`id`, `personName`, `amount`, `currency`, `purpose`, `lentDate`, `expectedReturnDate`, `isReturned`, `returnedDate`, `payments[]`, reminders) | CRUD, partial returns, FIFO settle | Synthetic settle event hides missing ₹2,000; name merging | Redesign unified in Rust/SQLite ledger | 1 |
| Accounts | `accounts_v1` (`id`, `name`, `accountType`, `initialBalance`, `currentBalance`, `currency`, `color`, `isArchived`) | Balance display, CRUD | Separate mutable `currentBalance` vs passbook replay | Redesign with derived replay + reconciliation | 2 |
| Transfers & passbook | `account_transactions_v1` (`accountId`, `toAccountId`, `type`, `amount`, `balanceAfter`, `date`, `category`, `reasonNotes`) | Deposits, withdrawals, transfers | No link to spending/ledger events | Redesign with double-entry/linked event IDs | 2 |
| Spending | `daily_spending_v1` (`id`, `title`, `amount`, `currency`, `category`, `spentAt`, `notes`, `receiptImage`, `paidFromAccountId`) | Daily logging, filters, splits | Reference name/id does not prove withdrawal | Preserve history; explicit reconciliation | 2 |
| Income | `income_entries_v1` | Income logging & recurring flag | Monthly totals disconnected from passbook | Redesign linked cashflow events | 2 |
| Budgets | `monthly_budget` (global + `categoryLimits`) | Monthly and category progress bars | Forecasts assume zero spend = 0 burn | Preserve; distinguish unknown vs zero | 2 |
| Receipts | Local files under `receipts/`, base64 map in JSON export | Attach/view photo receipts | Base64 JSON bloat; verify Photo Picker | Preserve SAF/Photo Picker + file manifest | 2 / 4 |
| Wallet | `wallet_items_v1`, `wallet_photos/` | Card details, custom fields, photos | Custom non-AEAD cipher; plaintext in standard JSON export | Redesign with standard AEAD + exclude from ordinary exports | 5 |
| Subscriptions | `subscriptions_v1` (`billingCycle`, `customCycleDays`, `anchorDay`, `isShared`, `myShareAmount`, `isActive`, `status`) | CRUD, renewals, burn rate helper | Home sums raw sticker prices (₹5,546 vs ₹1,622) | Redesign separating debits, normalized run rate, calendar charges | 3 |
| Trials | `isTrial`, `trialEndDate`, `trialAutoCharge` | Trial badge & conversion | Included in raw dashboard outflow | Separate conditional trial exposure from paid run rate | 3 |
| Bills & recharges | `kind`: `bill` / `recharge`, `isOneOff`, `isCompleted` | Added in v2.25.0 | Verify renewal vs one-off completion | Preserve distinct kinds & calendar rules | 3 |
| Reminders | `notif_preferences_v2`, `notif_registry_v2`, per-item `reminderDaysBefore` / `reminderEnabled` | Event-based offline planner (`utils/notificationEngine.ts`) | Must read remaining balance, not principal | Rebuild on WorkManager / AlarmManager reading Rust queries | 3 |
| Utilities / tools | `app/modals/tool-*.tsx` (8 calculators/tools) | EMI, payoff, converter, forecast, audit, calendar, reminder gen, vault | 12-tool grid crowds Home | Keep reachable from Tools drawer later, not on Home | 4 |
| Imports | `utils/csvImporter.ts`, `utils/importData.ts` | CSV & JSON merge/replace import | Non-atomic writes; unverified restore | Redesign with dry-run preview & atomic transaction | 2 / 5 |
| Reports & exports | `utils/pdfExporter.ts`, `utils/csvExporter.ts`, `utils/accountStatementExporter.ts` | PDF/CSV/statement export | Must distinguish last payment vs lifetime repaid | Redesign reading single Rust query revision | 4 |
| Local snapshots | `utils/vaultSnapshots.ts` | Auto/manual snapshots in SAF folder | Same plaintext wallet risk when unencrypted | Redesign encrypted-by-default snapshots | 5 |
| Cloud providers | `services/cloudBackup/providers/{googleDrive,dropbox,oneDrive,webdav}.ts` | Optional cloud sync | Keep optional; never default-on | Preserve as opt-in encrypted sync | 5 |
| User manual & updates | `app/modals/user-manual.tsx`, `utils/updateChecker.ts` | Static guide, Play Store redirect | Must avoid self-update APK downloads | Preserve Play Store link & concise guide | 6 |

## Remaining Work After Phase 4 (Phases 5–6)
- **Phase 4 Status (Written, Uncompiled):**
  - Navigation: Floating capsule (`Home · Accounts · Spend · People · Plans`) + separate trailing round Add button; narrow fallback (`Home · Spend · People · More`); rail on medium/compact-height/tablet.
  - Home (`OverviewScreen.kt`): Balance privacy mask (not app lock), Available funds, Spent today, This month, Needs attention, Tools & Statements shortcuts, Recent activity, hideable secondary sections.
  - Spend (`SpendScreen.kt` reusing `AppDestination.ACTIVITY` key): Daily spending diary (default), Calendar, Insights + 12-month anchored forecast, All transactions (previous Activity).
  - Tools (`ToolsScreen.kt` + `tools_engine.rs`): EMI calculator, Payoff planner, Manual offline FX converter with saved rate & date, Reminders shortcut, Statements shortcut. Legacy `tool-*.tsx` health score/streak claims replaced by explainable indicators.
  - Portability (`PdfReportGenerator.kt`, `CsvImportParser.kt`, `ReceiptStorageHelper.kt`, `portability_repo.rs`, `reports_repo.rs`): A4 PDF export (SAF), formula-safe CSV export, idempotent CSV batch import, private scoped receipt attachment metadata/storage, person & account statements.
  - Carryovers fixed: Full offline IANA timezones via `chrono-tz` (DST gap/overlap handling), automatic multi-category partial refund cap allocation, shared `AdaptiveEditorScaffold` tabletop layout, and removed `|| true` from CI `ktlint`.
- **Phase 5 Status (Written, Uncompiled):** See [data-protection-and-backup.md](data-protection-and-backup.md) for full sensitive-data protection table, key boundaries, backup coverage, cloud prerequisites, and legacy migration matrix.
  - Phase 4 gaps closed: 7-column `SpendCalendarGrid` (with narrow/large-font list fallback), `EventDetailSheet` receipt picker/preview/remove/missing-file recovery/share summary, direct `You gave` / `You got` in `QuickAddChooserSheet` on People & Home, and `ReminderComposerSheet`.
  - Schema v5 (`wallet_items`, `wallet_media`, `backup_snapshots`, `legacy_import_ledger`, `cloud_sync_state`), Android Keystore AES-256-GCM (`WalletCryptoStore`), PBKDF2+AES-256-GCM portable archives (`PortableArchiveCrypto`), App lock (`AppLockManager`, `PinHasher`, `BiometricAuthHelper`, `SecureWindowEffect`), `LockScreen`, `PrivacySettingsSheet`, `WalletSheet`, `BackupCenterSheet`, opt-in HTTPS WebDAV + Google Drive capability provider, and read-only Expo schema 7 `legacy_adapter.rs`.
  - `android.permission.INTERNET` added to manifest in Phase 5 strictly for opt-in cloud backup.
- **Phase 6 (Pending):** Full CI compilation/test run across Phases 1–5, physical-device verification (K6 Power Android 11, tall flagship, foldables, tablets), same-package signed upgrade rehearsal, Drive OAuth registration if desired, legacy alarm cleanup, and separately authorized cutover.

## Migration Baseline Test Expectations (For Phase 5 Only)

Do not prepopulate any normal install with these values. Keep as synthetic migration verification expectations for Phase 5:
- Record counts: 6 plans, 4 debts, 5 credits, 9 embedded payments, 34 expenses, 5 incomes, 5 accounts, 22 passbook records, 4 wallet items, 2 custom categories.
- Totals: all-time spending ₹50,305, December spending ₹29,488, December income ₹80,550, monthly budget ₹35,000, total account balance ₹2,64,262.
- Subscription checks: ₹5,546 raw sticker sum across cycles plus trial; ₹1,622 normalized monthly paid-plan equivalent (₹2,100 yearly / 12 included); ₹1,999 conditional trial; ₹1,123 after pausing ₹499 plan.
- Account reconciliation: 34 spending rows reference accounts, only 4 match a withdrawal on identical account, amount, and date; all 22 passbook records replay to the 5 saved balances.
