package com.subdebt.nativeapp.data

data class WhatsNewEntry(
    val versionCode: Long,
    val versionName: String,
    val highlights: List<String>,
)

object WhatsNewRegistry {
    val entries: List<WhatsNewEntry> =
        listOf(
            WhatsNewEntry(
                versionCode = 1L,
                versionName = "0.2.0-phase2",
                highlights =
                    listOf(
                        "Offline INR ledger powered by Rust SQLite (schema v7) with exact integer math.",
                        "Portable SDAR v2 encrypted recovery across Google Drive, daily 10 PM folder backups, and manual exports.",
                        "Local encrypted safety snapshots with SHA-256 verification and pre-restore rollback protection.",
                        "Official @subdebtapp Telegram release channel, offline brand catalog, and adaptive Liquid Glass navigation.",
                    ),
            ),
        )

    fun currentFor(versionName: String): WhatsNewEntry = entries.firstOrNull { it.versionName == versionName } ?: entries.first()
}
