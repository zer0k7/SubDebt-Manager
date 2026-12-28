# SubDebt Phase 6A — Canonical Route & Surface Inventory

Reconciles Phase 5.5's overlapping counts by tracking **distinct destinations (`DST-*`)** separately from **reusable surfaces/components (`CMP-*`)**. Every `.kt` file path below is statically verified by `scripts/check_route_inventory.py`.

## Summary Counts
- **Distinct destinations (`DST-*`):** `26` (`100%` mapped to real callers; `0` dead ends; `0` model-specific branches)
- **Reusable surfaces/components (`CMP-*`):** `12`
- **Runtime verification status:** All `26` destinations and `12` components remain **pending Phase 6B CI / device execution**.

## Distinct Destinations (`DST-*`)

| ID | File | Entry Path | Adaptive Behavior | Visual Role | Opaque? | Sensitive? | Phase 6A Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `DST-START-LOAD` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/StartupScreen.kt` | App cold start (`STARTING`/`OPENING_DB`) | Centered bounded canvas | Background | Yes | No | Implemented (source) |
| `DST-START-ERR` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/StartupScreen.kt` | DB open/migration failure | Centered retry card | `CONTENT_GROUP` | Yes | No | Implemented (source) |
| `DST-ONBOARD` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/OnboardingScreen.kt` | First install (`onboardingDone == false`) | Bounded 560dp scroll + Restore backup | Quiet canvas | Yes | No | Implemented (source) |
| `DST-LOCK` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/LockScreen.kt` | Returning locked session | Centered PIN + biometric | `PRIVATE_SURFACE` | Yes (`SOLID`) | **Yes** | Implemented (source) |
| `DST-HOME` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/OverviewScreen.kt` | Dock `Home` | Single scroll / rail + hero | `HERO_HEADER` + groups | Mixed | Masked option | Implemented (source) |
| `DST-ACCOUNTS` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/AccountsScreen.kt` | Dock `Accounts` / `More` | Two-pane ≥720dp / single | `CONTENT_GROUP` + brand | Yes | Masked IDs | Implemented (source) |
| `DST-PASSBOOK` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/AccountPassbookPane.kt` | Tap account row | Right pane or push | `CONTENT_GROUP` | Yes | Masked IDs | Implemented (source) |
| `DST-SPEND` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/SpendScreen.kt` | Dock `Spend` / Home Spent today | Glass date bar + hero + tabs | `FLOATING_CONTROL` + `HERO_HEADER` | Mixed | No | Implemented (source) |
| `DST-ACTIVITY` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/ActivityScreen.kt` | Spend → `All transactions` | Filterable list + budgets | `CONTENT_GROUP` | Yes | No | Implemented (source) |
| `DST-PEOPLE` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/PeopleScreen.kt` | Dock `People` | Two-pane ≥720dp / single | `CONTENT_GROUP` | Yes | No | Implemented (source) |
| `DST-PERSON-DET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/PersonDetailScreen.kt` | Tap person / notification tap | Right pane or push (hides global Add) | `CONTENT_GROUP` | Yes | No | Implemented (source) |
| `DST-PLANS` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/PlansScreen.kt` | Dock `Plans` / `More` | Hero + swipe reveal rows | `HERO_HEADER` + `CONTENT_GROUP` | Mixed | No | Implemented (source) |
| `DST-MORE` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/QuickAddChooserSheet.kt` | Compact `More` tab (<340dp or high fontScale) | Modal sheet | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-QUICK-ADD` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/QuickAddChooserSheet.kt` | Global circular `Add` button | Context-aware sheet | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-ACCT-FORM` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/AccountFormSheet.kt` | Add/Edit account | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | Masked ID | Implemented (source) |
| `DST-MONEY-FORM` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/MoneyEventSheet.kt` | Expense/Income/Transfer/Split | Sheet / full editor + IME | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-EVENT-DET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/EventDetailSheet.kt` | Tap transaction row | Sheet / full editor + receipts | `SHEET_HEADER` | Yes/Elevated | Receipt file | Implemented (source) |
| `DST-REFUND` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/RefundSheet.kt` | Event detail → Refund | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-BUDGET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/BudgetSheet.kt` | Activity → Edit budget | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-PLAN-FORM` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/PlanFormSheet.kt` | Plans → Add/Edit plan | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-PLAN-DET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/PlanDetailSheet.kt` | Tap plan / Home attention / notif | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-PERSON-NEW` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/NewPersonSheet.kt` | People → Add person | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | Optional phone | Implemented (source) |
| `DST-ENTRY` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/EntrySheet.kt` | Person detail → You gave/got | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-ENTRY-DET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/EntryDetailSheet.kt` | Tap khata timeline item | Sheet / full editor | `SHEET_HEADER` | Yes/Elevated | No | Implemented (source) |
| `DST-WALLET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/WalletSheet.kt` | Settings / More → Wallet | `isPrivate = true` + `FLAG_SECURE` | `PRIVATE_SURFACE` | **Yes (`SOLID`)** | **Yes** | Implemented (source) |
| `DST-BACKUP` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/BackupCenterSheet.kt` | Settings / Onboarding / More | `SDAR` v2 + Drive + Folder + `SDLS` | `SHEET_HEADER` | Yes | Recovery secret | Implemented (source) |

Additional secondary sheets wired in `SubDebtAppRoot.kt` / `SecuritySheetsHost.kt` (also verified): `ToolsScreen.kt`, `ReportsExportSheet.kt`, `RemindersSettingsSheet.kt`, `PrivacySettingsSheet.kt`, `CustomizeSheet.kt`, `AboutUpdatesSheet.kt`, `BrandLogoPickerSheet.kt`, `ReminderComposerDialog.kt`.

## Reusable Surfaces & Components (`CMP-*`)

| ID | File | Purpose |
| :--- | :--- | :--- |
| `CMP-SCAFFOLD` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/adaptive/AdaptiveScaffold.kt` | Adaptive rail / 5-tab draggable glass dock / fontScale-aware `More` fallback |
| `CMP-LAYOUT` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/adaptive/AdaptiveLayoutSpec.kt` | Pure window/hinge/fontScale layout decision |
| `CMP-GLASS-POL` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/theme/GlassRenderingPolicy.kt` | Pure rendering capability decision (`allowBlur`, `allowRefraction`, `reason`) |
| `CMP-GLASS` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/GlassSurface.kt` | Three-treatment renderer (`LIVE_GLASS`, `LIGHTWEIGHT_GLASS`, `SOLID`) |
| `CMP-SURFACES` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/SubDebtSurfaces.kt` | `HeroCardSurface` and `GroupedInfoCard` |
| `CMP-SHEET` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/BottomSheetScaffold.kt` | Modal sheet with `isPrivate` opaque override |
| `CMP-EDITOR` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/AdaptiveEditorScaffold.kt` | Full-screen/tabletop/sheet editor container |
| `CMP-CHART` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/SpendInsightsChart.kt` | Prefetched scrubbable chart (`open-ui 1864182538`) |
| `CMP-CALENDAR` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/screens/SpendCalendarGrid.kt` | 7-col grid (`>=360dp && fontScale<=1.4`) / list fallback |
| `CMP-SWIPE` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/SwipeActionRow.kt` | Reveal-only RTL-aware swipe row |
| `CMP-ZOOM` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/PinchZoomImage.kt` | Pinch/double-tap zoom + button alternatives |
| `CMP-BRAND` | `native/android/app/src/main/java/com/subdebt/nativeapp/ui/components/BrandArtwork.kt` | Untinted offline brand/monogram renderer |
