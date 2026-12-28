# Data and privacy guide

SubDebt is an offline-first ledger. Tracking an expense or recording a repayment can work without a network connection. Features and storage formats differ between the stable and native apps.

| Action | What to consider |
| --- | --- |
| Record a transaction | The app stores the record on the device. A name, note or receipt can contain private information. |
| Check for updates | A check contacts a release service such as GitHub or Google Play. Network providers can receive normal request metadata. |
| Enable a cloud backup | The connected service receives backup files. Confirm the destination, last successful backup and recovery requirements before changing devices. |
| Save to a folder | The folder provider may sync files elsewhere. Access and retention depend on the provider you select. |
| Share a report | Recipients can retain a copy. Review all pages for names, account references and notes before sending. |
| Open a community or store link | The external app or website handles the visit under its own policies. |

Keep recovery information separate from backup files. Verify recovery with synthetic records before relying on a preview. A CSV or PDF may omit data required for a full restore.

This guide covers user-visible data flows. It is not an independent privacy audit. Review the shipped dependencies and network behavior for each release before making broader claims. [Report concerns privately](SECURITY.md).
