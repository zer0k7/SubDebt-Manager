# SubDebt Phase 6B — Authorized CI & Physical Device Verification Plan

> Stop point: Phase 6A prepared code and tests only. Do **not** dispatch GitHub Actions until explicitly authorized.

## 1. Fast Representative CI Set (`.github/workflows/native-phase1-test.yml`)
1. Guards: `check_source_sizes.py --self-test`, `check_source_sizes.py`, `check_brand_catalog.py`, `check_route_inventory.py`, `ktlint` (failing on error).
2. Rust: `cargo fmt --check`, `cargo clippy -- -D warnings`, `cargo test --workspace` (schemas v1–v7, khata, money, plans, reminders, reports, `phase5_1_backup_restore`, `phase5_2_portability`).
3. Native build: `armeabi-v7a`, `arm64-v8a`, `x86_64`, API 26 minSdk, 16 KB ELF + `zipalign -c -P 16 -v 4`, UniFFI bindings, `testDebugUnitTest` (including `Phase6AAdaptivePolicyMatrixTest`, `Phase5_5GlassPolicyTest`, `Phase5_4UpdatesAndChartsTest`, `Phase5_3TelegramBrandsAndFixesTest`, `Phase5_2RecoveryEndToEndTest`), `lintDebug`, `assembleDebug`, `assembleDebugAndroidTest`.
4. Identity artifact: inspect `apk-identity.txt` (`com.subdebt.app.phase1test`, public SHA-1/SHA-256).

## 2. Emulator Matrix
- **API 34 `x86_64` Pixel 6 (`google_apis`)**: primary CI automated run.
- **API 30 (pre-RenderEffect)**: verify `LIGHTWEIGHT_GLASS` (`reason = API_BELOW_31`) with zero blur crashes.
- **Resizable desktop / foldable**: verify cover (`320–400dp`) → unfold (`740–840dp`) → `1280×800` transition preserves active draft, selected person, and Back stack.

## 3. Physical-Device & Hardware-Only Checks (Cannot Be Proven by Emulator)
- **Constrained Android 11 (e.g. Lenovo K6 Power class)**: startup time, `LIGHTWEIGHT_GLASS` look & scroll smoothness, 32-bit `armeabi-v7a` APK install, low memory.
- **Modern API 33+ tall phone (e.g. Galaxy S26 Ultra class)**: `LIVE_GLASS` blur + refraction, 120 Hz frame budget (`< 8.3 ms`), gesture nav & cutout insets.
- **Jank / Frame timing (release-like build, synthetic data):** first frame, ledger scroll beneath dock, tab drag scrub, `SpendInsightsChart` scrub, IME open/close, repeated sheet open/dismiss.
- **Privacy & OS integrations:** task switcher screenshot blanking (`FLAG_SECURE`), `BiometricPrompt`, `POST_NOTIFICATIONS` prompt & alarm delivery across reboot/Doze, SAF `OpenDocumentTree` 10 PM folder backup, Drive OAuth registration (`1039262657006`), `SDAR` v2 lost-phone recovery, and signed same-package upgrade rehearsal (separately authorized).

## 4. Required Screenshot Captures (Light + Dark, Synthetic Data Only)
First launch, onboarding, Home hero, compact `More` dock + Add, daily Spend + glass date strip, `SpendInsightsChart` scrub, Accounts, People, Plans hero, ₹50 expense with IME open, Wallet locked (`SOLID`), backup failure, restore confirmation, Customize glass preview tile, About & updates.
