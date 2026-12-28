# SubDebt Native Rewrite — Phase 6 Verification Checklist

> Do **not** start Phase 6, dispatch CI, or replace any installed app until explicitly authorized.

## 1. Authorized GitHub Actions CI Run (`.github/workflows/native-phase1-test.yml`)
- [ ] Run `python scripts/check_source_sizes.py --self-test` and `python scripts/check_source_sizes.py`
- [ ] Run `python scripts/check_brand_catalog.py`
- [ ] Run `ktlint --relative "native/android/app/src/**/*.kt"` (zero `|| true`)
- [ ] Run `cargo fmt --all -- --check`, `cargo clippy --workspace --all-targets -- -D warnings`, `cargo test --workspace` (schemas v1–v7, khata, money, plans, reminders, reports, `phase5_1_backup_restore`, `phase5_2_portability`)
- [ ] Build Android ABIs (`armeabi-v7a`, `arm64-v8a`, `x86_64`, API 26, `-Wl,-z,max-page-size=16384`) and verify ELF `LOAD 0x4000` + `zipalign -c -P 16 -v 4`
- [ ] Generate UniFFI Kotlin bindings (`uniffi-bindgen`) and confirm resolved dependencies (`Backdrop 1.0.6`, `Kotlin 2.2.21`, `Compose BOM 2025.12.00`, `play-services-auth:21.3.0`, `play-app-update-ktx:2.1.0`, `documentfile:1.0.1`)
- [ ] Run `gradle testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`
- [ ] Inspect `apk-identity.txt` (`com.subdebt.app.phase1test`, SHA-1 / SHA-256 fingerprints)

## 2. External Registration & Stable Signing
- [ ] Optional: configure `TEST_DEBUG_KEYSTORE_B64`, `TEST_DEBUG_KEYSTORE_PASS`, `TEST_DEBUG_KEY_ALIAS`, `TEST_DEBUG_KEY_PASS` so CI emits a stable test-only SHA-1
- [ ] Register `(com.subdebt.app.phase1test, SHA-1)` in Google Cloud project `1039262657006` with `drive.appdata` scope
- [ ] Confirm Play App Signing vs upload certificate separation before any Play release

## 3. Emulator & Physical Device Matrix
- [ ] Side-by-side install alongside legacy `com.subdebt.app` (`noBackupFilesDir/subdebt_ledger_v1.db`, schema v7)
- [ ] Lost Phone A → clean Phone B: set recovery passphrase once, run unattended 10 PM folder backup and Drive backup, restore on clean install with zero manual export
- [ ] `SDLS` v1 local encrypted snapshot write, SHA-256 tamper rejection, and pre-restore rollback guard
- [ ] Drive v3 resumable upload (> 5 MB, `308` offset recovery), `403 rateLimitExceeded` vs `storageQuotaExceeded` vs `Reconnect Google`, exact `appProperties` dedup query
- [ ] `FragmentActivity` biometric prompt, fail-locked persisted PIN, encrypted wallet front/back photo attach/reveal/`PinchZoomImage`
- [ ] Android 13+ `POST_NOTIFICATIONS` prompt, reboot/timezone repair, IANA DST reminders, cold notification tap routing
- [ ] Telegram `@subdebtapp` (`https://t.me/subdebtapp`) Home dismissal, About & updates copy fallback, zero `"Joined"` claim, relock on return
- [ ] Open UI adaptations: `SpendInsightsChart` drag scrub vs vertical scroll & `AdaptiveScaffold` dock drag scrub cancellation
- [ ] Updates: `AboutUpdatesSheet` manual check, ETag `304`, rate limit, offline fallback, skip version, test-build safety guard, Play In-App Updates on eligible Play build
- [ ] Device sizes & perf: 280–320dp narrow, Lenovo K6 Power (Android 11 / 32-bit / **Lightweight glass** zero-blur path), tall S26 Ultra-class (**Live glass** API 31+ w/ Backdrop), foldable book/tabletop, tablet, landscape, IME, RTL, 200% font, TalkBack, APK size & startup frame timing
- [ ] Phase 5.5 visual capture matrix (Light + Dark × Live / Lightweight / Solid): first launch, onboarding, Home hero, narrow dock + Add, daily Spend + glass date strip, Insights chart scrub, Accounts, People, Plans hero, expense entry with IME, Wallet locked/opaque, backup failure, restore confirmation, Customize glass preview tile, and About & updates
- [ ] Confirm zero private pixel bleed or decrypted content leakage into task switcher / captures across `LockScreen` and `WalletSheet` (`isPrivate = true`)

## 4. Separate Future Same-Package Cutover Rehearsal
- [ ] Signed same-package upgrade rehearsal (`com.subdebt.app`) with synthetic Expo schema 7 data, wallet review flags, and legacy alarm cleanup
- [ ] Rollback rehearsal before any production push, tag, release, or connecting live GitHub update feed
