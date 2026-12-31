package com.subdebt.nativeapp.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.subdebt.nativeapp.SubDebtApplication
import com.subdebt.nativeapp.data.DomainAutoBackupRun
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class DailyFolderBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SubDebtApplication
        val prefs = app.backupPreferencesStore.snapshot()
        val isManual = inputData.getBoolean(KEY_IS_MANUAL, false)
        val expectedGen = inputData.getLong(KEY_SCHEDULE_GEN, prefs.folderScheduleGeneration)
        if (!isManual && (!prefs.folderDailyEnabled || expectedGen != prefs.folderScheduleGeneration)) {
            return Result.success()
        }

        val nowMs = System.currentTimeMillis()
        if (!prefs.isRecoveryReady) {
            app.backupPreferencesStore.recordFolderOutcome(
                BackupStepStatus.FINISH_SETUP.label,
                "Set up a recovery passphrase first.",
                null,
                nowMs,
            )
            return Result.failure()
        }

        val uriStr =
            prefs.folderTreeUri ?: run {
                app.backupPreferencesStore.recordFolderOutcome(
                    BackupStepStatus.FOLDER_ACCESS_LOST.label,
                    "No backup folder selected.",
                    null,
                    nowMs,
                )
                return Result.failure()
            }
        val treeUri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return Result.failure()
        val hasGrant =
            applicationContext.contentResolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isReadPermission && it.isWritePermission
            }
        val treeDir = DocumentFile.fromTreeUri(applicationContext, treeUri)
        if (!hasGrant || treeDir == null || !treeDir.exists() || !treeDir.canWrite()) {
            app.backupPreferencesStore.recordFolderOutcome(
                BackupStepStatus.FOLDER_ACCESS_LOST.label,
                "Folder access lost. Choose folder again.",
                null,
                nowMs,
            )
            return Result.failure()
        }

        val destId = BackupSchedulePolicy.folderDestinationId(uriStr)
        val localDay = BackupSchedulePolicy.formatLocalDay(nowMs)
        app.securityRepository.markInterruptedAutoBackupRuns(nowMs - 30 * 60_000L)
        val destRuns = app.securityRepository.listAutoBackupRunsForDestination(destId).getOrDefault(emptyList())
        if (!isManual && !BackupSchedulePolicy.shouldRunForDestinationDay(destRuns, destId, localDay)) {
            BackupScheduler.scheduleDailyFolder(applicationContext, prefs, alreadyVerifiedToday = true)
            return Result.success()
        }

        val runId = UUID.randomUUID().toString()
        val shortId = runId.take(6)
        val fileName = BackupSchedulePolicy.buildFileName(nowMs, shortId)

        app.backupPreferencesStore.recordFolderOutcome(BackupStepStatus.PREPARING.label, null, null, nowMs)
        val bundle =
            app.securityRepository.buildBackupBundle(false, localDay).getOrElse { err ->
                app.backupPreferencesStore.recordFolderOutcome(
                    BackupStepStatus.FAILED.label,
                    err.message ?: "Could not prepare backup.",
                    null,
                    nowMs,
                )
                return Result.retry()
            }

        app.backupPreferencesStore.recordFolderOutcome(BackupStepStatus.ENCRYPTING.label, null, null, nowMs)
        val receiptsDir = File(applicationContext.noBackupFilesDir, "receipts")
        val walletBundleFile = File(applicationContext.noBackupFilesDir, PortableBackupWriter.WALLET_BUNDLE_FILE_NAME)
        val built =
            when (
                val res =
                    PortableBackupWriter.buildPortableArchive(
                        bundle.jsonPayload,
                        bundle.dbRevision,
                        prefs,
                        prefs.folderIncludeWallet,
                        receiptsDir,
                        walletBundleFile,
                    )
            ) {
                is PortableBuildResult.SetupRequired -> {
                    app.backupPreferencesStore.recordFolderOutcome(
                        BackupStepStatus.FINISH_SETUP.label,
                        res.reason,
                        null,
                        nowMs,
                    )
                    return Result.failure()
                }
                is PortableBuildResult.Ready -> res
            }

        app.securityRepository.recordAutoBackupRun(
            DomainAutoBackupRun(
                id = runId,
                destinationKind = DEST_FOLDER,
                destinationId = destId,
                scheduleDay = localDay,
                scheduleGeneration = expectedGen,
                isManual = isManual,
                fileName = fileName,
                docUriHash = BackupSchedulePolicy.sha256Hex(uriStr),
                remoteOrDocRef = null,
                manifestSha256 = built.manifestSha256,
                archiveFormat = built.archiveFormat,
                protectionVersion = built.protectionVersion.toLong(),
                includesWallet = built.includesWallet,
                walletBundleRev = built.walletBundleRev,
                receiptRev = built.receiptRev,
                dbRevision = built.dbRevision,
                byteSize = built.archiveBytes.size.toLong(),
                status = "writing",
                createdAtEpochMs = nowMs,
                updatedAtEpochMs = nowMs,
            ),
        )

        app.backupPreferencesStore.recordFolderOutcome(BackupStepStatus.WRITING_FILE.label, null, null, nowMs)
        val targetDoc =
            treeDir.createFile("application/octet-stream", fileName) ?: run {
                app.backupPreferencesStore.recordFolderOutcome(
                    BackupStepStatus.FAILED.label,
                    "Could not create file in chosen folder.",
                    null,
                    nowMs,
                )
                return Result.retry()
            }

        val writtenOk =
            runCatching {
                applicationContext.contentResolver.openOutputStream(targetDoc.uri, "wt")?.use { out ->
                    out.write(built.archiveBytes)
                    out.flush()
                } ?: error("Output stream unavailable.")
            }.isSuccess
        if (!writtenOk) {
            runCatching { targetDoc.delete() }
            app.backupPreferencesStore.recordFolderOutcome(
                BackupStepStatus.FAILED.label,
                "Write interrupted or storage full.",
                null,
                nowMs,
            )
            return Result.retry()
        }

        app.backupPreferencesStore.recordFolderOutcome(BackupStepStatus.CHECKING_COPY.label, null, fileName, nowMs)
        val expectedSha256 = sha256Hex(built.archiveBytes)
        val verified =
            runCatching {
                verifyWrittenCopy(targetDoc.uri, built.archiveBytes.size.toLong(), expectedSha256)
            }.getOrDefault(false)
        if (!verified) {
            runCatching { targetDoc.delete() }
            app.backupPreferencesStore.recordFolderOutcome(
                BackupStepStatus.FAILED.label,
                "Read-back verification failed.",
                null,
                nowMs,
            )
            return Result.retry()
        }

        app.securityRepository.recordAutoBackupRun(
            DomainAutoBackupRun(
                id = runId,
                destinationKind = DEST_FOLDER,
                destinationId = destId,
                scheduleDay = localDay,
                scheduleGeneration = expectedGen,
                isManual = isManual,
                fileName = fileName,
                docUriHash = BackupSchedulePolicy.sha256Hex(targetDoc.uri.toString()),
                remoteOrDocRef = targetDoc.uri.toString(),
                manifestSha256 = built.manifestSha256,
                archiveFormat = built.archiveFormat,
                protectionVersion = built.protectionVersion.toLong(),
                includesWallet = built.includesWallet,
                walletBundleRev = built.walletBundleRev,
                receiptRev = built.receiptRev,
                dbRevision = built.dbRevision,
                byteSize = built.archiveBytes.size.toLong(),
                status = "succeeded",
                createdAtEpochMs = nowMs,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )

        if (!built.isPartialWallet) {
            val updatedRuns = app.securityRepository.listAutoBackupRunsForDestination(destId).getOrDefault(emptyList())
            BackupSchedulePolicy
                .selectRunsToPrune(updatedRuns, destId, prefs.folderRetentionCount, runId)
                .forEach { oldRun ->
                    val oldUri = oldRun.remoteOrDocRef?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    if (oldUri != null) {
                        val doc = DocumentFile.fromSingleUri(applicationContext, oldUri)
                        if (doc != null && doc.exists()) runCatching { doc.delete() }
                    }
                    app.securityRepository.markAutoBackupPruned(oldRun.id)
                }
        }

        val statusLabel =
            if (built.isPartialWallet) {
                BackupStepStatus.PARTIAL.label
            } else {
                BackupStepStatus.RECOVERABLE.label
            }
        app.backupPreferencesStore.recordFolderOutcome(statusLabel, built.statusNote, fileName, nowMs)
        if (prefs.folderDailyEnabled) {
            BackupScheduler.scheduleDailyFolder(applicationContext, prefs, alreadyVerifiedToday = true)
        }
        return Result.success()
    }

    private fun verifyWrittenCopy(
        uri: Uri,
        expectedSize: Long,
        expectedSha256: String,
    ): Boolean {
        val stream = applicationContext.contentResolver.openInputStream(uri) ?: return false
        val digest = MessageDigest.getInstance("SHA-256")
        val header = ByteArray(16)
        var headerFilled = 0
        var totalBytes = 0L
        val buffer = ByteArray(32_768)
        stream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (headerFilled < header.size) {
                    val copyCount = minOf(read, header.size - headerFilled)
                    System.arraycopy(buffer, 0, header, headerFilled, copyCount)
                    headerFilled += copyCount
                }
                digest.update(buffer, 0, read)
                totalBytes += read
            }
        }
        if (totalBytes != expectedSize) return false
        if (!PortableRecoveryArchive.isSdarV2Archive(header.copyOf(headerFilled))) return false
        val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
        return actualSha256.equals(expectedSha256, ignoreCase = true)
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val DEST_FOLDER = "folder"
        const val KEY_IS_MANUAL = "is_manual"
        const val KEY_SCHEDULE_GEN = "schedule_gen"
        const val WRITE_FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
