# SubDebt Phase 5.5 — Liquid Glass Surface & Route Inventory

Central policy: [GlassRenderingPolicy.kt](../../native/android/app/src/main/java/com/subdebt/nativeapp/ui/theme/GlassRenderingPolicy.kt) · Renderer: [GlassSurface.kt](../../native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/GlassSurface.kt) · Hero & grouped cards: [SubDebtSurfaces.kt](../../native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/SubDebtSurfaces.kt) · Tokens: [ColorTokens.kt](../../native/android/app/src/main/java/com/subdebt/nativeapp/ui/theme/ColorTokens.kt).

Default palette: Light `#F3F7F7` / `#FFFFFF` / `#102624` / `#006B5B` · Dark `#0D1517` / `#162224` / `#EFF8F6` / `#68E0C1`.  
Rendering modes: **Auto** (Live glass on API 31+ non-low-RAM with backdrop, Lightweight on API 26–30 / Lenovo K6 Power / low-RAM), **Lightweight** (zero blur, directional rim + cached vertical tint), **Solid** (opaque high-contrast foundation).

| Route / Surface | File & Symbol | Visual Role / Treatment | K6 Power (API 30) | Privacy Rule | Source Status | Runtime Verification |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Floating 5-tab Dock & Add** | `AdaptiveScaffold.kt` | `FLOATING_CONTROL` + `SELECTED_PILL` (Live glass w/ backdrop) | Lightweight glass (no blur) | Excludes private content | Updated (5.5) | Pending Phase 6 |
| **Home (`Overview`)** | `OverviewScreen.kt` | `HeroCardSurface` (funds) + grouped rows + Telegram card | Lightweight directional rim | Masked values supported | Updated (5.5) | Pending Phase 6 |
| **Spend (`Daily spending`)** | `SpendScreen.kt` | `GlassSurface` date strip + `HeroCardSurface` day total + grouped diary | Lightweight glass bar | No secrets sampled | Updated (5.5) | Pending Phase 6 |
| **Spend Insights Chart** | `SpendInsightsChart.kt` | High-contrast solid chart group + fixed preview callout | Solid | Excludes wallet data | Covered (5.4/5.5) | Pending Phase 6 |
| **Accounts & Passbook** | `AccountsScreen.kt`, `AccountPassbookPane.kt` | Grouped info rows + `BrandArtwork` | Solid / clean borders | Masked IDs only | Covered (5.3/5.5) | Pending Phase 6 |
| **People & Person Detail** | `PeopleScreen.kt`, `PersonDetailScreen.kt` | Grouped info rows + directional badges | Solid | Ledger-only clarity | Covered | Pending Phase 6 |
| **Plans (`Bills / Subs / Trials`)** | `PlansScreen.kt` | `HeroCardSurface` monthly equivalent + `SwipeActionRow` + `BrandArtwork` | Lightweight directional rim | No auto-pay on swipe | Updated (5.5) | Pending Phase 6 |
| **Modal Bottom Sheets & Editors** | `BottomSheetScaffold.kt`, `AdaptiveEditorScaffold.kt` | `SHEET_HEADER` (`surfaceElevated`, `radiusLarge`, concentric corners) | Solid/elevated | `isPrivate = true` forces opaque `SOLID` | Updated (5.5) | Pending Phase 6 |
| **Protected Wallet** | `WalletSheet.kt` | `PRIVATE_SURFACE` (`isPrivate = true`, opaque **SOLID** + `FLAG_SECURE`) | Solid opaque | Never sampled / cleared on background | Updated (5.5) | Pending Phase 6 |
| **App Lock Screen** | `LockScreen.kt` | Opaque `background` + `FLAG_SECURE` | Solid opaque | Zero bleed from underneath | Verified (opaque) | Pending Phase 6 |
| **Settings & Customize** | `CustomizeSheet.kt` | `Auto / Lightweight / Solid` chip selector + live synthetic `GlassSurface` preview | Shows active `Lightweight glass` | Synthetic `₹1,250.00` sample only | Updated (5.5) | Pending Phase 6 |
| **Backups & Restore** | `BackupCenterSheet.kt`, `RecoverySetupCard.kt` | High-contrast grouped cards + real progress labels | Solid | Passphrases never persisted | Covered (5.2/5.5) | Pending Phase 6 |
| **About & Updates** | `AboutUpdatesSheet.kt` | Grouped info + explicit source chips + collapsible `What's new` | Solid | No remote HTML/images | Covered (5.4/5.5) | Pending Phase 6 |
| **Onboarding & Startup** | `OnboardingScreen.kt`, `StartupScreen.kt` | Quiet canvas + coordinated splash theme | Solid | No fake balances / no flash | Covered | Pending Phase 6 |
| **Tools, Reports & Exports** | `ToolsScreen.kt`, `ReportsExportSheet.kt` | High-contrast readable outputs (no glass on PDF/CSV) | Solid | Print-friendly | Covered | Pending Phase 6 |
| **Reminders & Privacy** | `RemindersSettingsSheet.kt`, `PrivacySettingsSheet.kt` | Grouped switches + native Android prompts | Solid | Lock screen redaction | Covered | Pending Phase 6 |
| **Brand Logo Picker** | `BrandLogoPickerSheet.kt` | Offline searchable list + untinted `BrandArtwork` | Solid | No network lookup | Covered (5.3) | Pending Phase 6 |

## Reconciled Phase 5.5 Summary
- **Unique surfaces inventoried:** `17`
- **Updated in Phase 5.5:** `8` (`GlassSurface` + `SubDebtSurfaces`, `BottomSheetScaffold` + `AdaptiveEditorScaffold`, `OverviewScreen`, `SpendScreen`, `PlansScreen`, `WalletSheet`, `CustomizeSheet`, plus `ColorTokens` / `SubDebtTheme` / `GlassRenderingPolicy` core layer)
- **Already covered & intentionally solid:** `9` (lock, insights chart, accounts, people, backups, about/updates, onboarding, tools/reports, reminders/brand picker)
- **Unresolved brand artwork carried forward from Phase 5.4:** `35` (`UNRESOLVED_PENDING_PRESS_KIT` in `brand-provenance-manifest.json`, rendering clean untinted neutral monograms)
