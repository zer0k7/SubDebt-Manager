## SubDebt Manager v2.25.0

![Platform](https://img.shields.io/badge/Platform-Android_ARM64-0D9488?style=flat-square&logo=android&logoColor=white)
![Version](https://img.shields.io/badge/Release-v2.25.0-0284C7?style=flat-square)
![Reminders](https://img.shields.io/badge/Reminders-Offline_Event_Based-10B981?style=flat-square)
![Privacy](https://img.shields.io/badge/Privacy-Redacted_Previews-8B5CF6?style=flat-square)

> [!IMPORTANT]
> Rebuilds offline reminders with one-shot event scheduling and removes daily repeating alarms, duplicate bursts, spending prompts, account pulses, and backup completion alerts.

### What Changed

1. **Serialized Local Scheduler:** Replaced overlapping daily repeating triggers with a single locked, diff-based scheduler using stable identifiers and one-shot DATE triggers.
2. **Bills, Recharges, and Item Controls:** Added Bill and Recharge item types with 28-day custom validity support, one-off completion, cutoff times, and explicit Off, Same day, Advance, Both, and Custom options.
3. **Reliable Off and Legacy Migration:** Enforced master switch overrides across scheduled and budget alerts, cleaned up legacy daily alarms while keeping unrelated schedules intact, and prevented restores from re-enabling disabled notifications.
4. **Event-Based Budget Alerts:** Triggered monthly alerts only once per threshold at 80% and 100%, added optional category budget alerts off by default, and established silent baselines on edits and restores.
5. **Private Previews and Diagnostics:** Redacted names and amounts by default, added lock-aware tap routing, and added upcoming reminders, test reminder, channel status, and repair actions inside Settings.
6. **Contacts and Motion Polish:** Added phonebook contact selection, People Ledger summary enhancements, and refined motion sheets across forms and tabs.

> [!TIP]
> Open **Settings > Reminders & Alerts** to verify phone permissions, preview upcoming schedules, send a 5-second test reminder, or run **Repair reminders**.
