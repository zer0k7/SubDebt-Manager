# SubDebt Native Rewrite — Deferred Verification Guide (Phases 1–5.2)

> Testing schedule unchanged: stop before Phase 6 cutover. Do not build, push, or trigger CI yet.

## Prepared Manual CI Workflow
- Path: `.github/workflows/native-phase1-test.yml` (**Native Phases 1 to 5.1 Test Build** — ready for Phases 1–5.2 verification)
- Artifact: `subdebt-phases1to5-1-debug-testing-apk` (includes `apk-identity.txt` with public package ID and SHA-1/SHA-256 signing fingerprints).
- Optional test signing secrets supported: `TEST_DEBUG_KEYSTORE_B64`, `TEST_DEBUG_KEYSTORE_PASS`, `TEST_DEBUG_KEY_ALIAS`, `TEST_DEBUG_KEY_PASS`.

## Combined Scenarios Prepared for Later Verification
1. **Side-by-side install:** `com.subdebt.app.phase1test`, `noBackupFilesDir`, `subdebt_ledger_v1.db` (schema v7, forward-only from v6).
2. **Lost Phone A → Clean Phone B (`SDAR` v2):** Set up recovery passphrase once on Phone A, run unattended daily folder backup and Drive backup, lose Phone A, restore on clean Phone B using only the automatic archive + recovery passphrase (zero manual export).
3. **Destination isolation & resumable Drive:** Switch folders A → B and accounts X → Y on the same day, test > 5 MB resumable `308` chunk recovery, `403 rateLimitExceeded` backoff vs `storageQuotaExceeded` vs `Reconnect Google`.
4. **Wallet & receipts portability:** Verify embedded receipts rebind paths on Phone B, stale wallet produces explicit `"Unlock to refresh wallet backup"` partial status, and restored wallet items/media re-seal under Phone B's Keystore keys.
5. **Security & Phases 1–4 regressions:** `FragmentActivity` biometrics, fail-locked persisted PIN, Android 13+ notification prompt, Dock/Add/More, Daily Spend diary, Home privacy/drill-downs, EMI/payoff/FX/CSV/PDF, and IANA timezone reminders.
