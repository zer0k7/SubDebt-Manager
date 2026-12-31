package com.subdebt.nativeapp.backup

import com.subdebt.nativeapp.data.DomainAutoBackupRun
import java.security.MessageDigest
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object BackupSchedulePolicy {
    private val DAY_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun folderDestinationId(treeUriStr: String): String = "folder:${sha256Hex(treeUriStr.trim()).take(16)}"

    fun driveDestinationId(accountEmail: String): String =
        "drive:${sha256Hex(accountEmail.trim().lowercase()).take(16)}"

    fun formatLocalDay(
        epochMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String =
        Instant
            .ofEpochMilli(epochMs)
            .atZone(zoneId)
            .toLocalDate()
            .format(DAY_FMT)

    fun buildFileName(
        epochMs: Long,
        shortId: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dt = Instant.ofEpochMilli(epochMs).atZone(zoneId)
        val date = dt.toLocalDate().format(DAY_FMT)
        val hh = dt.hour.toString().padStart(2, '0')
        val mm = dt.minute.toString().padStart(2, '0')
        val cleanId = shortId.filter { it.isLetterOrDigit() }.take(6).ifEmpty { "bak" }
        return "SubDebt-$date-$hh$mm-$cleanId.sdbk"
    }

    fun nextTriggerDelayMs(
        nowEpochMs: Long,
        preferredHour: Int,
        preferredMinute: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        alreadyVerifiedToday: Boolean = false,
    ): Long =
        nextScheduledTriggerDelayMs(
            nowEpochMs = nowEpochMs,
            preferredHour = preferredHour,
            preferredMinute = preferredMinute,
            intervalDays = 1,
            zoneId = zoneId,
            alreadyVerifiedToday = alreadyVerifiedToday,
        )

    fun nextScheduledTriggerDelayMs(
        nowEpochMs: Long,
        preferredHour: Int,
        preferredMinute: Int,
        intervalDays: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
        alreadyVerifiedToday: Boolean = false,
    ): Long {
        val nowZdt = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val targetTime = LocalTime.of(preferredHour.coerceIn(0, 23), preferredMinute.coerceIn(0, 59))
        val todayCandidate = ZonedDateTime.of(nowZdt.toLocalDate(), targetTime, zoneId)
        val stepDays = intervalDays.coerceAtLeast(1).toLong()
        val next =
            when {
                !alreadyVerifiedToday && nowZdt.isBefore(todayCandidate) -> todayCandidate
                !alreadyVerifiedToday && !nowZdt.isBefore(todayCandidate) -> return 15_000L
                else -> ZonedDateTime.of(nowZdt.toLocalDate().plusDays(stepDays), targetTime, zoneId)
            }
        return Duration.between(nowZdt, next).toMillis().coerceAtLeast(15_000L)
    }

    fun shouldRunForDestinationDay(
        runsForDestination: List<DomainAutoBackupRun>,
        destinationId: String,
        localDay: String,
    ): Boolean =
        runsForDestination.none {
            it.destinationId == destinationId &&
                !it.isManual &&
                it.scheduleDay == localDay &&
                (it.status == "succeeded" || it.status == "verified")
        }

    fun shouldSkipDriveUpload(
        lastVerifiedRev: Long?,
        currentDbRev: Long,
        lastArchiveFormat: String?,
        currentArchiveFormat: String,
        lastProtectionVersion: Int,
        currentProtectionVersion: Int,
        lastIncludesWallet: Boolean,
        currentIncludesWallet: Boolean,
        lastWalletBundleRev: Long,
        currentWalletBundleRev: Long,
        lastReceiptRev: Long,
        currentReceiptRev: Long,
        remoteCopyStillExists: Boolean,
    ): Boolean {
        if (!remoteCopyStillExists) return false
        if (lastVerifiedRev == null || lastVerifiedRev != currentDbRev) return false
        if (lastArchiveFormat != currentArchiveFormat) return false
        if (lastProtectionVersion != currentProtectionVersion) return false
        if (lastIncludesWallet != currentIncludesWallet) return false
        if (lastWalletBundleRev != currentWalletBundleRev) return false
        if (lastReceiptRev != currentReceiptRev) return false
        return true
    }

    fun selectRunsToPrune(
        runsForDestination: List<DomainAutoBackupRun>,
        destinationId: String,
        retentionCount: Int,
        newestVerifiedId: String,
    ): List<DomainAutoBackupRun> {
        if (retentionCount <= 0) return emptyList()
        val verifiedOwned =
            runsForDestination
                .filter {
                    it.destinationId == destinationId &&
                        !it.isManual &&
                        (it.status == "succeeded" || it.status == "verified") &&
                        !it.remoteOrDocRef.isNullOrBlank()
                }.sortedWith(
                    compareByDescending<DomainAutoBackupRun> { it.scheduleDay }
                        .thenByDescending { it.createdAtEpochMs },
                )
        if (verifiedOwned.size <= retentionCount) return emptyList()
        if (verifiedOwned.none { it.id == newestVerifiedId }) return emptyList()
        return verifiedOwned.drop(retentionCount).filter { it.id != newestVerifiedId }
    }

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun friendlyProviderLabel(authority: String?): String =
        when {
            authority == null -> "Device storage"
            authority.contains("externalstorage") -> "Internal or SD storage"
            authority.contains("downloads") -> "Downloads provider"
            authority.contains("googledrive") || authority.contains("docs") -> "Cloud provider (not offline)"
            authority.contains("onedrive") || authority.contains("dropbox") -> "Cloud provider (not offline)"
            else -> authority
        }

    fun isValidScheduleDay(day: String): Boolean = runCatching { LocalDate.parse(day, DAY_FMT) }.isSuccess
}
