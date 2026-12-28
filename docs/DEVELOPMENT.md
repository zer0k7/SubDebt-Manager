# Building and testing SubDebt

All commands below use GitHub CLI from an authenticated clone. The builds run on GitHub Actions. The desktop only sends a request.

| Workflow | Trigger | Output |
| --- | --- | --- |
| [CI](../.github/workflows/ci.yml) | Each push to main, manual rerun, or Test APK call | Source checks, Rust, Android and emulator results, debug artifacts and a readiness summary |
| [Test APK](../.github/workflows/test-apk.yml) | Manual on main | A development artifact by default. The explicit prerelease choice also builds, signs and publishes a separate preview. |
| [Production Release Build](../.github/workflows/build.yml) | Existing v-prefixed tags or manual dispatch | Existing Expo production pipeline for Android APK and AAB |

## Get an installable test build

A normal main push already produces a debug APK if Android assembly succeeds. Open the run and check **Build readiness**. Download the artifact named **subdebt-debug-** followed by the run ID. Unzip it and install **app-debug.apk** for a developer test. **app-debug-androidTest.apk** contains the instrumentation suite.

The test ID is `com.subdebt.app.phase1test`. The debug certificate can change between runners. Use fictional records. A new certificate can prevent an in-place update. Back up anything valuable before changing an installation. On a public repository, Actions artifacts can be accessible to signed-in readers.

To request a fresh test artifact, use the Actions page or these commands.

```cmd
gh workflow run test-apk.yml --ref main -f distribution=artifact
gh run list --workflow test-apk.yml --limit 3
```

To inspect a specific run, substitute the numeric run ID.

```cmd
gh run watch RUN_ID --exit-status
gh run view RUN_ID --log-failed
gh run download RUN_ID --name subdebt-debug-RUN_ID --dir test-output
```

## Understand the checks

- Stable checks install the locked npm dependencies, type-check the TypeScript project and run its test script when defined. They do not build or sign a stable release.
- Native checks inspect source, brands and routes, check Kotlin style, run Rust formatting, Clippy and workspace tests, generate UniFFI bindings, cross-compile three ABIs, run Android unit tests and lint, and package the app with its instrumentation tests.
- Android checks verify the APK identity, SHA-256, packaged Rust and JNA libraries, 64-bit ELF LOAD alignment, and ZIP alignment. Two emulator jobs target API 30 and 34. Both install the APK pair from that run and require a positive test count.
- The summary fails if a required job fails or is skipped. **Ready for testing** means the configured gates passed for this SHA. A canceled run may have no final summary. Review actual tests and skips. No automated result certifies all devices, real banking data, OAuth, Play eligibility or production migration.

For a clean-room build, follow the exact runner steps in [ci.yml](../.github/workflows/ci.yml) on a fork. No production signing keys or cloud credentials are needed for the default test build. Inspect the dependency report, SDK versions and lockfiles before claiming reproducible binaries.

## Preview distribution

The manual prerelease path prepares a non-debuggable app with package `com.subdebt.app.preview`. It uses a distinct signing key. Its version code is 1,000,000 plus the Test APK workflow number. Keep this workflow's identity and signing key consistent to preserve upgrades. A preview installs separately from the development and stable apps. Google services may need a separate registration for its package and signing certificate.

The preview build runs the shared CI suite against the same commit, with instrumented coverage on the debug variant. The preview receives its own lint, packaging, signature and launch checks. Run full device acceptance before considering a native production release.

Only the publication job has repository write permission. Preview tags begin with `test-` and never request Latest. Start a fresh run for a newer preview. Existing releases and tags are left intact. Never use production signing material to make a preview.

Stable releases follow the existing independent workflow. Its tag and manual paths can publish without checking CI. Confirm the exact stable revision and release notes separately. Never use the production workflow for a test.
