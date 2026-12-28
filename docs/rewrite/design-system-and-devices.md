# SubDebt Permanent Design System & Adaptive Device Matrix (Phases 2–6)

## Permanent Requirement

Every Phase 2–6 Android screen must use one cohesive, original, offline-first adaptive design system starting from the launcher icon and first visible frame:

- Launcher icon (`mipmap-anydpi-v26/ic_launcher*.xml`) with safe-area foreground, layered teal background, and Android 13+ monochrome asset.
- AndroidX `SplashScreen` (`androidx.core:core-splashscreen:1.2.0`) installed before draw with matching light (`#F5F6F4`) and dark (`#0B0F10`) themes — zero white flash, zero artificial delay, zero second logo activity.
- Explicit startup state machine (`STARTING` → `LOADING_PREFS` → `OPENING_DB` → `ONBOARDING` / `READY` / `RECOVERABLE_ERROR`) keeping financial content hidden until route and state are known.
- One shared adaptive scaffold (`AdaptiveAppScaffold`), shared tokens (`ColorTokens`, `SpacingTokens`, `SubDebtType`, `SubDebtTheme`), and one glass adapter (`GlassSurface` wrapping `io.github.kyant0:backdrop:1.0.6`).
- Zero blur/glass pass per scrolling list row. Cheap opaque/tinted fallback on API < 31 (Android 11 K6 Power class) and when **Reduced effects** is enabled.
- Respects system font scale (up to 200%), RTL, 48dp minimum touch targets, TalkBack labels, **Reduce motion**, keyboard/IME insets, and color-independent direction labels.
- Never lock orientation, aspect ratio, or `resizeableActivity`. Never render demo balances as real funds or unconfigured history as zero spend.

## Phase 1 Component Audit Decisions

| Component | Decision | Rationale |
| :--- | :--- | :--- |
| `PeopleScreen.kt` | Redesign | Dropped duplicate floating Add pill; now hosted inside shared `AdaptiveAppScaffold` with rail/bottom-bar awareness and two-pane mode on `>= 840dp` / book fold. |
| `PersonDetailScreen.kt` | Redesign | Placed `You gave` / `You got` cleanly inside the balance header for reachability in both single-pane and two-pane modes; removed duplicate bottom `GlassSurface`. |
| `EntrySheet.kt` | Keep & Extend | Preserved immediate focus, FIFO preview, overpayment guard; added optional linked account chips (default `Ledger only`). |
| `NewPersonSheet.kt` | Keep | Clean accessible single-purpose sheet matching shared tokens. |
| `EntryDetailSheet.kt` | Keep | Preserved linked allocation trail, backdated correction, and reversal confirmation dialog. |
| `CustomizeSheet.kt` | Keep & Extend | Added working **Reduce motion** toggle and **Show introduction again** action (never deletes data). |
| `GlassSurface.kt` | Keep (Updated Dep) | Retained single `backdrop` adapter; downgraded dependency from `2.0.2` (Compose 1.13/Kotlin 2.4) to `1.0.6` (Android Compose compatible line). |
| `PersonRow`, `TimelineRow`, `SummaryStrip`, `AmountText`, `DirectionBadge`, `SubDebtButton`, `SubDebtTextField`, `EmptyStateView`, `BottomSheetScaffold` | Keep | Calm high-contrast surfaces, tabular Indian-grouped figures, 48dp targets. |

## Dependency Compatibility Decisions (Phase 2A)

- `io.github.kyant0:backdrop`: `1.0.6` (Apache-2.0) — replaces `2.0.2` whose root POM targets Kotlin 2.4 / Compose 1.13.
- Kotlin `2.2.21`, Compose BOM `2025.12.00` (Compose 1.10 / Material 3 1.4), AGP `8.9.2`, Gradle `8.11.1`, JDK `17`, `compileSdk 36`, `targetSdk 36`, `minSdk 26`.
- `net.java.dev.jna:jna:5.18.0@aar` — 16 KB page-aligned `libjnidispatch.so`.
- `useLegacyPackaging = false` + NDK `28.0.13004108` + `-Wl,-z,max-page-size=16384` + `armeabi-v7a`, `arm64-v8a`, `x86_64`.
- CI prints resolved Android variant dependencies (`resolved-deps.txt`) and verifies `0x4000` LOAD alignment on `arm64-v8a` and `x86_64`.

## Adaptive Window & Device Matrix

| Target Class | Window Size / Posture (dp) | Status | Verification Tier |
| :--- | :--- | :--- | :--- |
| Very narrow phone | `280×560`, `320×480` | Implemented + unit tested in `AdaptiveLayoutMatrixTest` | Simulated geometry |
| Low-memory Android 11 phone (K6 Power class, 32-bit `armeabi-v7a` possible) | `360×640` (API 30, opaque fallback path) | Implemented (`armeabi-v7a` added, `minSdk 26`) | Physical device pending |
| Tall flagship phone (S26 Ultra class) | `412×915` (API 36, liquid glass path) | Implemented + emulator journey test written | Emulator & physical pending |
| Small landscape / compact height | `480×320`, `740×360` (rail + full-screen editor dialog) | Implemented + unit tested | Emulator & physical pending |
| Foldable cover / medium width | `600×960` (navigation rail) | Implemented + unit tested | Physical device pending |
| Foldable inner book mode | `840×900` + vertical separating hinge | Implemented (two-pane with hinge spacer) | Physical device pending |
| Foldable tabletop | `700×780` + horizontal half-open hinge | Posture detected; full top/bottom split refinement scheduled | Physical device pending |
| Tablet / expanded desktop | `1024×768`, `1280×800`, `1600×1000` | Implemented (bounded width + two-pane) | Physical device pending |
| Font scale `100%`, `130%`, `200%`, RTL, dark/light, reduced effects | Cross-matrix | Tokens use `sp`, `supportsRtl="true"`, no fixed text clipping | Emulator & physical pending |

## Acceptance Criteria for Phases 3–6

Every future screen (Subscriptions/Bills/Reminders in Phase 3, Home/Exports/Tools in Phase 4, Privacy/Wallet/Backup/Migration in Phase 5, Cutover in Phase 6) must:
1. Render inside `AdaptiveAppScaffold` with zero custom navigation bars or orientation locks.
2. Derive all financial numbers from Rust queries through `LedgerEnginePort` — zero duplicate UI math.
3. Preserve drafts, filters, selected IDs, and pending `operation_id` across rotation, resize, and fold/unfold.
4. Provide opaque fallback styling automatically for API < 31 and **Reduced effects**, plus respect **Reduce motion**.
5. Ship parameterized unit/integration tests and record actual emulator/physical-device results separately from source inspection.
