# SubDebt Phase 5.3 — Motion & Interaction Matrix

Shared tokens live in [SubDebtMotion.kt](../../native/android/app/src/main/java/com/subdebt/nativeapp/ui/motion/SubDebtMotion.kt) and are provided globally by `SubDebtTheme.kt` via `LocalMotionConfig(reduceMotion = preferences.reduceMotion)`.

- **Press feedback:** `110 ms` (`PRESS_SCALE = 0.975f`), fast-out-slow-in easing; disabled (`0 ms`) under Reduce Motion.
- **Small state transitions:** `180 ms` (collapses to `60 ms` under Reduce Motion).
- **Spatial transitions:** `260 ms` (collapses to `60 ms` under Reduce Motion).
- **Spring settling:** medium-low stiffness, `DampingRatioNoBouncy` (no gratuitous bounce loops).
- **Haptics:** single threshold tick (`HapticFeedbackType.TextHandleMove`), suppressed when `reduceMotion` is enabled.

| Surface / Interaction | Implementation | Visible Response | Interruption / Cancel Behavior | Non-Gesture Alternative | Reduce Motion Behavior |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Buttons & CTAs** | `SubDebtButton.kt` | Restrained `0.975f` press scale (110 ms) | Immediately returns to `1.0f` on release/cancel | Standard click / keyboard Enter / TalkBack activate | Scale animation disabled (`1.0f`) |
| **Plans rows** | `PlansScreen.kt` → `SwipeActionRow.kt` | Horizontal drag reveals `Pay / Open` button (`42%` threshold, RTL-aware) | Cancelling mid-drag springs cleanly back to `0px`; **never** auto-pays or deletes | Row tap + explicit TalkBack `CustomAccessibilityAction("Pay / Open")` | Snaps cleanly with high-stiffness no-bounce spring, no haptic tick |
| **Wallet revealed media** | `WalletSheet.kt` → `PinchZoomImage.kt` | Pinch zoom (`1x–4x`), double-tap zoom (`2.2x`), pan | Resets cleanly on relock/hide (`clearReveals()`); never reveals on swipe | Visible `Zoom -`, `Zoom +`, and `Reset` text buttons | Instant scale/offset updates |
| **Home Telegram card** | `OverviewScreen.kt` → `TelegramHomeUpdateCard` | Dismiss button hides card and persists preference | External `ACTION_VIEW` preserves screen & honors app relock on return | Separate ≥48dp dismiss button + `Copy link` fallback if no handler | Immediate removal |
| **Brand logo picker** | `AccountFormSheet.kt` → `BrandLogoPickerSheet.kt` | Live preview + searchable offline picker | Closing picker leaves existing name/override unchanged | Tapping row, `Reset to automatic`, or `Use generic symbol` | Immediate selection |
| **Backup / Restore** | `BackupCenterSheet.kt` | Real progress state labels (`Preparing`, `Encrypting`, `Writing file`, `Uploading`, `Checking copy`, `Partial`, `Recoverable`) | Dismissing sheet never cancels running worker or implies completion | Explicit Cancel / Retry / Reconnect buttons | Immediate state label update |
| **App lock & secrets** | `LockScreen.kt`, `WalletSheet.kt` | Zero transition animation over decrypted secrets; `FLAG_SECURE` enforced | Old auth callback generation rejected on relock | App PIN + `FragmentActivity` biometric/device credential | Always immediate |
| **Spend Insights scrub chart** (`open-ui 1864182538` guide) | `SpendScreen.kt` → `SpendInsightsChart.kt` | Tap or horizontal drag snaps marker to nearest prefetched point, previews date + exact amount in fixed frame | Drag cancel clears preview and keeps committed date; never queries DB per pixel | Visible `Prev` / `Next` buttons + spoken TalkBack summary | Instant marker jump, no haptic tick |
| **Floating dock drag selection** (`open-ui 1966347403` guide) | `AdaptiveScaffold.kt` | Horizontal drag across 5-tab capsule moves preview glass pill, commits once on release | Cancel or release on current tab causes zero navigation or recreation; `Add` button excluded from drag area | Normal tab taps + keyboard / TalkBack tab semantics | Instant pill swap, no haptic tick |
| **About & updates** | `CustomizeSheet.kt` → `AboutUpdatesSheet.kt` | Explicit source chips, busy spinner during active check, collapsible `What's new` & details | Switching source or dismissing sheet cancels stale responses cleanly | Explicit `Check for updates`, `Skip version`, `Copy link` buttons | Immediate state text updates |

> External reference note: `21ar/open-ui` guides `1864182538` and `1966347403` were referenced by documented behavior (`DESIGN.md` pattern summaries). Source video clips could not be directly inspected in this environment. No Open UI code, runtime, tooling, or media was imported or bundled.
