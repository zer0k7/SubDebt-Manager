## SubDebt Manager v2.24.0

![Platform](https://img.shields.io/badge/Platform-Android_ARM64-0D9488?style=flat-square&logo=android&logoColor=white)
![Version](https://img.shields.io/badge/Release-v2.24.0-0284C7?style=flat-square)
![Vault](https://img.shields.io/badge/Security-AES_256_GCM-10B981?style=flat-square&logo=shield&logoColor=white)
![Ledger](https://img.shields.io/badge/Ledger-People_Passbook-8B5CF6?style=flat-square)

> [!IMPORTANT]
> Introduces unified People Ledger passbooks with running balance graphs, atomic FIFO settlements, and fixes the floating bottom tab bar capsule alignment.

### What Changed

1. **People Ledger Passbooks:** Added a People mode in the Owed tab that groups Borrowed and Lent records per contact with net receivable or payable balances and a complete chronological passbook view.
2. **Interactive Balance Timeline & Quick Actions:** Added a touchable running balance graph, direct You Gave and You Got entry sheets with FIFO debt or credit settlement, direct reminder date pickers, and recent contact autofill.
3. **Floating Navigation Bar Fix:** Fixed sliding capsule width and offset caused by hidden tab routes and upgraded active tab transitions with exact slot measurements.
4. **Persistence & Sync Reliability:** Awaited disk writes across debt and credit mutations and kept full historical records available for contact graphs across local and cloud backups.

> [!TIP]
> Open the **Owed** tab and tap any contact to view their balance graph, transaction history, and quick settlement actions.
