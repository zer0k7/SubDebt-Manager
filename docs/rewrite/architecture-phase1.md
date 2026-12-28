# SubDebt Native Rewrite — Phase 1 Architecture

## Module Separation

- `core/subdebt-core`: Pure Rust financial domain engine plus authoritative SQLite persistence (`rusqlite` `0.35.0` with `bundled` feature). Zero Android dependencies.
- UniFFI boundary (`uniffi` `0.29.3`, proc-macro mode, `net.java.dev.jna:jna:5.17.0@aar`): Minimal typed `LedgerEngine` API returning consistent snapshots bound to one database `revision`.
- `native/android`: Isolated Gradle root (`settings.gradle.kts`) avoiding collision with any future or legacy Expo `android/` output. Jetpack Compose + Material 3 + `io.github.kyant0:backdrop:2.0.2` (Apache-2.0).

## Single Writer & Data Model

- Rust owns the sole SQLite database (`subdebt_ledger_v1.db` inside app-private `noBackupFilesDir`/`filesDir`). No Room mirror exists.
- Schema version 1 enables `PRAGMA foreign_keys = ON`, `PRAGMA journal_mode = WAL`, `PRAGMA synchronous = FULL`, and `PRAGMA busy_timeout = 5000`.
- Tables:
  - `schema_migrations`: forward-only version tracking; migration failures abort without destructive fallback.
  - `people`: stable UUID `id`, `display_name`, optional `phone`, `created_at_epoch_ms`, `sort_order`. Duplicate names are never merged.
  - `obligations`: immutable initial loan records (`id`, `person_id`, `direction` in `gave`/`got`, `currency`, `amount_minor > 0`, `effective_date` `YYYY-MM-DD`, `due_date`, `note`, `is_opening_balance`, `created_at_epoch_ms`, `sort_order`, `is_voided`).
  - `payments`: cash-or-ledger payment events (`id`, `person_id`, `direction` in `gave`/`got`, `currency`, `amount_minor > 0`, `effective_date`, `note`, `is_reversed`, `reversed_by_operation_id`, `created_at_epoch_ms`, `sort_order`).
  - `allocations`: immutable link table (`id`, `payment_id`, `obligation_id`, `amount_minor > 0`, `is_active`). Foreign keys enforce referential integrity.
  - `revisions`: append-only entry/correction/reversal audit log referencing `operation_id`, `entity_type`, `entity_id`, `action`, `previous_json`, `new_json`, `created_at_epoch_ms`.
  - `operations`: idempotency table (`operation_id` PK, `command_kind`, `payload_hash`, `result_json`, `revision`, `created_at_epoch_ms`). Replaying same ID + payload returns original result; reusing same ID with different payload fails with `OperationIdConflict`.
  - `meta`: monotonic `db_revision` counter incremented atomically on every committed write.
- Pure math lives in `core/subdebt-core/src/engine.rs` and `money.rs`, completely decoupled from SQLite.
- Zero floating-point arithmetic anywhere in core money math. All amounts use checked `i64` minor units (paise for INR; currency-aware scale table).
- Multi-currency totals are grouped strictly by currency code and never summed across currencies.

## Command & Concurrency Model

- Every mutating command requires a caller-supplied `operation_id`.
- Inside `IMMEDIATE` SQLite transactions: check idempotency → validate domain invariants → execute inserts/updates → append audit revision → bump `db_revision` → store idempotent response → commit.
- Backdated obligation edits recompute deterministic chronological order (`effective_date`, `created_at_epoch_ms`, `sort_order`, `id`). If an edit reduces an obligation below its active allocated total, the edit is rejected atomically with `ReallocationRequired` rather than silently shifting prior payments.
- Kotlin calls Rust exclusively on `Dispatchers.IO` via `LedgerRepository`, guards UI submissions with single-flight state, preserves form inputs on failure, and refreshes snapshots after committed writes.

## Android Coexistence & Permissions

- Base `applicationId`: `com.subdebt.app` (retained for eventual release continuity).
- Phase 1 `debug` / testing builds add `applicationIdSuffix = ".phase1test"` (`com.subdebt.app.phase1test`) and an isolated private SQLite file so the testing APK installs alongside the production Expo app.
- Phase 1 `AndroidManifest.xml` declares zero dangerous or network permissions (no `CAMERA`, `INTERNET`, `READ_CONTACTS`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `REQUEST_INSTALL_PACKAGES`).

## Liquid Glass & Fallback Strategy

- Single glass dependency: `io.github.kyant0:backdrop:2.0.2` (Apache-2.0).
- One shared `rememberLayerBackdrop` wraps the scrolling content; only floating chrome (top bar, bottom action bar, sheets) samples it via `drawBackdrop`.
- Individual list rows (`PersonRow`, `TimelineRow`) sit on calm, high-contrast solid surfaces with zero per-row blur pass.
- `GlassSurface` automatically selects an intentional tinted opaque fallback with crisp hairline border when `Build.VERSION.SDK_INT < Build.VERSION_CODES.S` (API < 31) or when the user enables **Reduced effects**.

## Legacy Data Migration Plan (Phase 5 — Not Executed in Phase 1)

- Legacy AsyncStorage keys (`debts_v1`, `credits_v1`, `accounts_v1`, `account_transactions_v1`, `daily_spending_v1`, `income_entries_v1`, `subscriptions_v1`, `monthly_budget`, `wallet_items_v1`) cannot be read directly from a different `applicationId`.
- Phase 5 will handle migration via:
  1. Verified JSON/encrypted backup import through Android SAF (`expo-document-picker` equivalent `ActivityResultContracts.OpenDocument`).
  2. In-place upgrade testing only after signing key continuity is verified on the production `com.subdebt.app` package ID.
  3. Re-encrypting legacy `enc_v1:`/`enc_v2:` wallet secrets into Android Keystore-backed AEAD without printing or exposing `subdebt_wallet_master_key_v1`.
  4. Explicit reconciliation for legacy `isPaid`/`isReturned` flags without matching payment rows (creating marked legacy-settlement records rather than hiding balances).
  5. Explicit reconciliation for spending rows referencing accounts without matching withdrawals.
  6. Safe media import preserving original filenames and checksums via app-private storage.

## CI Binding & Native Packaging

- `.github/workflows/native-phase1-test.yml` is `workflow_dispatch`-only with `permissions: contents: read` and zero signing/release secrets.
- Steps:
  1. `cargo test --workspace` (runs `money`, `engine`, `store`, acceptance vectors A–F, invariant fuzz, and compile checks).
  2. `cargo ndk -t arm64-v8a -t x86_64 -o ../native/android/app/src/main/jniLibs build --release` compiles `libsubdebt_core.so` for physical ARM64 devices and x86_64 emulators.
  3. `cargo build --release --features cli --bin uniffi-bindgen` then runs `uniffi-bindgen generate --library target/release/libsubdebt_core.so --language kotlin --out-dir ../native/android/app/src/main/java`.
  4. Verifies `.so` presence per ABI and generated Kotlin files.
  5. Runs `./gradlew testDebugUnitTest lintDebug assembleDebug` and emulator `connectedDebugAndroidTest` when emulator step executes.

## Pending Verification (Not Executed Locally)

- Rust compilation, `cargo test`, clippy, and UniFFI binding generation (local builds prohibited).
- Gradle resolution of `io.github.kyant0:backdrop:2.0.2` against Compose BOM `2025.08.00` and Kotlin `2.1.20`.
- Android NDK cross-compilation via `cargo-ndk` and `libsubdebt_core.so` packaging check.
- Android lint, debug APK build, Kotlin unit tests, SQLite integration tests, and Compose UI journey tests.
- Physical device frame timing, blur/refraction rendering, battery/thermal behavior, TalkBack announcements, and 200% font scale verification.
