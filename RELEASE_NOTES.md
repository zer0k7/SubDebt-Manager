## SubDebt Manager v2.23.0

![Platform](https://img.shields.io/badge/Platform-Android_ARM64-0D9488?style=flat-square&logo=android&logoColor=white)
![Version](https://img.shields.io/badge/Release-v2.23.0-0284C7?style=flat-square)
![Vault](https://img.shields.io/badge/Security-AES_256_GCM-10B981?style=flat-square&logo=shield&logoColor=white)
![Cloud](https://img.shields.io/badge/Sync-Google_Drive_%7C_WebDAV-6366F1?style=flat-square&logo=googledrive&logoColor=white)

> [!IMPORTANT]
> Fixes Google Drive backup issues, redesigns cloud backup logic with incremental sync and retention cleanup, and adds Home shortcuts plus a sliding tab capsule.

### What Changed

1. **Google Drive & Cloud Backup:** Fixed Google Drive sync and restore issues, then redesigned backup logic to upload only new or changed data. Receipt and card photos sync incrementally, old automatic backups and unused media are removed, and scheduled backups can run in the background.
2. **Card & ID Wallet:** Fixed card image corruption, refreshed card themes and bank network marks, improved swipe actions, and completed masked secret sharing.
3. **PDF Reports:** Fixed right side clipping and blank pages, added per section pagination, and improved contrast across Light, Dark, and Emerald themes.
4. **Home & Navigation:** Added live Card Wallet and Settings shortcut cards on Home, placed a Settings button in every tab header, and added a sliding active tab capsule in the bottom bar.

> [!TIP]
> Open **Settings > Cloud Backup** to connect Google Drive or WebDAV and keep your encrypted vault synced across devices.
