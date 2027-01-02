## SubDebt Manager v2.26.0

![Platform](https://img.shields.io/badge/Platform-Android_ARM64-0D9488?style=flat-square&logo=android&logoColor=white)
![Version](https://img.shields.io/badge/Release-v2.26.0-0284C7?style=flat-square)
![Theme](https://img.shields.io/badge/Theme-Material_You-6366F1?style=flat-square)
![Security](https://img.shields.io/badge/App_Lock-PIN_and_Biometrics-16A34A?style=flat-square)

> [!IMPORTANT]
> Introduces Material You dynamic wallpaper theming, working PIN and biometric App Lock with auto-lock delay controls, dynamic offline notifications, and a cleaner responsive redesign across phones and tablets.

### What Changed

1. **Navigation, Home, and Settings Redesign:** Added a floating navigation bar with horizontal scroll collapse and detached Quick Add button, unified Home cards, compact Settings controls, and responsive portrait and landscape tablet layouts.
2. **Material You Dynamic Color:** Added an Android 12+ native color bridge that follows your wallpaper palette across Light and Dark AMOLED modes, with automatic refresh on app resume.
3. **Working App Lock:** Replaced the disabled lock beta and duplicate layout auth checks with a single lock controller using salted SHA-256 PIN hashing in SecureStore, biometric unlock, shake feedback, cooldown protection, and configurable timeout options.
4. **Dynamic Offline Reminders:** Enabled item names, amounts, and due dates by default, lowered recurring pre-scheduling to stop slot starvation, added lead-day selection and same-day catch-up slots, enforced honest OS permission status, and added stale alarm cleanup.
5. **Compact Ledger and Person Khata:** Simplified the main Ledger screen, contact rows, segmented switches, and Person Ledger detail with a compact balance summary, 96dp trend chart, and tonal action buttons.
6. **Responsive Onboarding:** Rebuilt onboarding with flex safe-area layout, back navigation, dynamic theming, and tablet landscape support.

> [!TIP]
> After updating, open **Settings > Reminders & Alerts > Status & cleanup** once and tap **Rebuild & clean** to remove any old repeating alarms.
