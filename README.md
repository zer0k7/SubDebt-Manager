<p align="center">
  <img src="docs/media/subdebt.png" width="100%" alt="SubDebt Manager — Offline-first personal finance for Android">
</p>

<p align="center">
  <a href="https://github.com/zer0k7/SubDebt-Manager/releases/latest"><img src="docs/media/stable.png" height="42" alt="Download stable APK"></a>
  &nbsp;
  <a href="https://github.com/zer0k7/SubDebt-Manager/releases"><img src="docs/media/tests.png" height="42" alt="Find test builds marked Pre-release"></a>
  &nbsp;
  <a href="https://t.me/subdebtapp"><img src="docs/media/channel.png" height="42" alt="Join SubDebt Manager on Telegram"></a>
</p>

<p align="center">
  <a href="https://github.com/zer0k7/SubDebt-Manager/actions/workflows/ci.yml"><img alt="CI on main" src="https://github.com/zer0k7/SubDebt-Manager/actions/workflows/ci.yml/badge.svg?branch=main"></a>
  <a href="https://github.com/zer0k7/SubDebt-Manager/releases/latest"><img alt="Stable release" src="https://img.shields.io/github/v/release/zer0k7/SubDebt-Manager?label=stable&amp;color=108671"></a>
  <a href="https://play.google.com/store/apps/details?id=com.subdebt.app"><img alt="Google Play" src="https://img.shields.io/badge/Google%20Play-com.subdebt.app-108671"></a>
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-455675"></a>
</p>

**SubDebt Manager** keeps your daily spending, bank balances, subscriptions and personal loans together on Android. Record expenses offline, see what is due next and keep a history of repayments.

[Install](#install) · [Website](https://subdebt.zer0k7lab.tech) · [Privacy](PRIVACY.md) · [Build & test](docs/DEVELOPMENT.md) · [Contribute](CONTRIBUTING.md) · [Report a bug](https://github.com/zer0k7/SubDebt-Manager/issues/new/choose)

## A day in the ledger

You spend ₹40 on tea, ₹60 on the bus and ₹150 on lunch. Later you transfer ₹1,000 from your bank to cash.

| Today's spending | Movement between accounts | After a ₹50 lunch refund tomorrow |
| :--- | :--- | :--- |
| **₹250** across three purchases | **₹1,000** moved, ₹0 spent | **₹200** net across both days |

The transfer changes where your money sits. The refund belongs to the day you receive it. That keeps each day's history intact.

## What you can track

| | What you can do |
| --- | --- |
| **Daily spending** | Review purchases by day, check category totals and follow a monthly budget. |
| **Accounts** | Keep a passbook for each bank account and cash wallet. Record transfers between them. |
| **People** | Separate money you owe from money owed to you. Record partial payments and check the remaining balance. |
| **Plans** | Track subscriptions, free trials, bills and recharge dates. Set local reminders for upcoming payments. |
| **Receipts & reports** | Keep supporting receipts and export records for review. |

## Install

**For everyday use**, install from [Google Play](https://play.google.com/store/apps/details?id=com.subdebt.app) or open the [latest stable release](https://github.com/zer0k7/SubDebt-Manager/releases/latest) and choose the Android APK under **Assets**. The source archives and Android App Bundle are for other uses. Follow the release notes for supported devices.

**For testing**, look for a [release marked Pre-release](https://github.com/zer0k7/SubDebt-Manager/releases) with a tag starting with `test-`. If none appears, there is no public preview yet.

> [!WARNING]
> Preview builds use a separate app ID (`com.subdebt.app.preview`). Try them with sample data. Keep the stable app installed and preserve a backup before testing any migration.

<details>
<summary><strong>Use Obtainium or verify a download</strong></summary>

Add SubDebt Manager in [Obtainium](https://github.com/ImranR98/Obtainium) using the [one-tap Obtainium link](https://apps.obtainium.imranr.dev/redirect.html?r=obtainium://add/https://github.com/zer0k7/SubDebt-Manager), or add the repository URL below manually and leave prereleases disabled for the stable channel.

```text
https://github.com/zer0k7/SubDebt-Manager
```

If a release includes `SHA256SUMS.txt`, compare the APK's SHA-256 with the listed value. In Windows Command Prompt, replace the example filename with your download.

```cmd
certutil -hashfile "SubDebt-preview-12.apk" SHA256
```

A matching checksum helps spot a damaged download. Get the APK from the official release page.

</details>

## Your data

Everyday tracking works offline. Checking for releases, connecting a cloud backup or opening an external link uses a network connection. Available options depend on your build. [Read the data guide](PRIVACY.md) before exporting or sharing files.

## Inside the repository

Two Android implementations share this repository while the native app is being tested.

| Channel | Code | How it ships |
| --- | --- | --- |
| Stable | [React Native and Expo](app/) · TypeScript | [Production workflow](.github/workflows/build.yml) |
| Native preview | [Kotlin and Compose](native/android/) · [Rust](core/) · UniFFI | [Test APK workflow](.github/workflows/test-apk.yml) |

A push to `main` starts [CI](.github/workflows/ci.yml). A green run means the configured checks passed for that commit. Device coverage and migration still need separate review. [See how verification works](docs/DEVELOPMENT.md).

## Help improve SubDebt

[Report a problem](https://github.com/zer0k7/SubDebt-Manager/issues/new/choose) with a small example using invented amounts and names. Keep real statements, backup files and credentials private. For sensitive issues, read the [security policy](SECURITY.md).

[Website](https://subdebt.zer0k7lab.tech) · [Contributing](CONTRIBUTING.md) · [Community standards](CODE_OF_CONDUCT.md) · [MIT license](LICENSE) · [Third-party notices](docs/THIRD_PARTY.md)
