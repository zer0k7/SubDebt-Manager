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
                        "Fast offline ledger with exact currency math and multi-currency tools.",
                        "Portable encrypted backups across Google Drive, daily folder saves, and manual files.",
                        "Automatic safety snapshots with integrity checks and rollback protection before restore.",
                        "Official @subdebtapp Telegram release channel, offline brand icons, and adaptive glass UI.",
                    ),
            ),
        )

    fun currentFor(versionName: String): WhatsNewEntry = entries.firstOrNull { it.versionName == versionName } ?: entries.first()
}
