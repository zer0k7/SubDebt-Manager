package com.subdebt.nativeapp.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.subdebt.nativeapp.SubDebtApplication
import com.subdebt.nativeapp.backup.BackupSchedulePolicy
import com.subdebt.nativeapp.backup.BackupScheduler
import com.subdebt.nativeapp.backup.BackupStepStatus
import com.subdebt.nativeapp.backup.PortableBackupWriter
import com.subdebt.nativeapp.backup.PortableBuildResult
import com.subdebt.nativeapp.backup.PortableRecoveryArchive
import com.subdebt.nativeapp.data.DomainAutoBackupRun
import com.subdebt.nativeapp.data.DriveAutoFrequency
import java.io.File
import java.util.UUID

class DriveBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SubDebtApplication
        val prefs = app.backupPreferencesStore.snapshot()
        val isManual = inputData.getBoolean(KEY_IS_MANUAL, false)
        val expectedEmail = inputData.getString(KEY_ACCOUNT_EMAIL)
        val expectedGen = inputData.getLong(KEY_SCHEDULE_GEN, prefs.driveScheduleGeneration)

        val accountEmail = prefs.driveAccountEmail ?: return Result.success()
        if (!expectedEmail.isNullOrBlank() && expectedEmail != accountEmail) return Result.success()
        if (!isManual && (prefs.driveAutoFrequency == DriveAutoFrequency.OFF || expectedGen != prefs.driveScheduleGeneration)) {
            return Result.success()
        }

        val nowMs = System.currentTimeMillis()
        if (!prefs.isRecoveryReady) {
            app.backupPreferencesStore.recordDriveOutcome(
                BackupStepStatus.FINISH_SETUP.label,
                "Set up a recovery passphrase first.",
                false,
                null,
                null,
            )
            return Result.failure()
        }

        val token = GoogleDriveAuthHelper.trySilentToken(applicationContext)
        if (token.isNullOrBlank()) {
            app.backupPreferencesStore.recordDriveOutcome(
                BackupStepStatus.RECONNECT_GOOGLE.label,
                "Google authorization expired. Open Backups to reconnect.",
                true,
                null,
                null,
            )
            return Result.failure()
        }

        val destId = BackupSchedulePolicy.driveDestinationId(accountEmail)
        val localDay = BackupSchedulePolicy.formatLocalDay(nowMs)
        app.securityRepository.markInterruptedAutoBackupRuns(nowMs - 30 * 60_000L)

        app.backupPreferencesStore.recordDriveOutcome(BackupStepStatus.PREPARING.label, null, false, null, null)
        val bundle =
            app.securityRepository.buildBackupBundle(false, localDay).getOrElse { err ->
                app.backupPreferencesStore.recordDriveOutcome(BackupStepStatus.FAILED.label, err.message, false, null, null)
                return Result.retry()
            }

        val receiptsDir = File(applicationContext.noBackupFilesDir, "receipts")
        val walletBundleFile = File(applicationContext.noBackupFilesDir, PortableBackupWriter.WALLET_BUNDLE_FILE_NAME)
        val built =
            when (
                val res =
                    PortableBackupWriter.buildPortableArchive(
                        bundle.jsonPayload,
                        bundle.dbRevision,
                        prefs,
                        prefs.driveIncludeWallet,
                        receiptsDir,
                        walletBundleFile,
                    )
            ) {
                is PortableBuildResult.SetupRequired -> {
                    app.backupPreferencesStore.recordDriveOutcome(BackupStepStatus.FINISH_SETUP.label, res.reason, false, null, null)
                    return Result.failure()
                }
                is PortableBuildResult.Ready -> res
            }

        val provider = GoogleDriveAppDataProvider(oauthRegistered = true, tokenProvider = { token })
        val remoteList = provider.listRemoteSnapshots().getOrNull()
        val remoteExists =
            prefs.driveLastRemoteSnapshotId != null &&
                remoteList?.any { it.snapshotId == prefs.driveLastRemoteSnapshotId } == true

        if (!isManual &&
            BackupSchedulePolicy.shouldSkipDriveUpload(
                lastVerifiedRev = prefs.driveLastVerifiedRevision,
                currentDbRev = built.dbRevision,
                lastArchiveFormat = prefs.driveLastArchiveFormat,
                currentArchiveFormat = PortableRecoveryArchive.FORMAT_TAG,
                lastProtectionVersion = prefs.driveLastProtectionVersion,
                currentProtectionVersion = built.protectionVersion,
                lastIncludesWallet = prefs.driveLastIncludesWallet,
                currentIncludesWallet = built.includesWallet,
                lastWalletBundleRev = prefs.driveLastWalletBundleRev,
                currentWalletBundleRev = built.walletBundleRev,
                lastReceiptRev = prefs.driveLastReceiptRev,
                currentReceiptRev = built.receiptRev,
                remoteCopyStillExists = remoteExists,
            )
        ) {
            app.backupPreferencesStore.recordDriveOutcome(BackupStepStatus.NO_CHANGES.label, null, false, null, built.dbRevision)
            BackupScheduler.scheduleDriveAuto(applicationContext, prefs, alreadyVerifiedToday = true)
            return Result.success()
        }

        val runId = UUID.randomUUID().toString()
        val opId = "drv-${built.dbRevision}-${built.manifestSha256.take(10)}"
        val fileName = BackupSchedulePolicy.buildFileName(nowMs, opId.takeLast(6))
        app.securityRepository.recordAutoBackupRun(
            DomainAutoBackupRun(
                id = runId,
                destinationKind = DEST_DRIVE,
                destinationId = destId,
                scheduleDay = localDay,
                scheduleGeneration = expectedGen,
                isManual = isManual,
                fileName = fileName,
                docUriHash = BackupSchedulePolicy.sha256Hex(destId),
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

        app.backupPreferencesStore.recordDriveOutcome(BackupStepStatus.UPLOADING.label, null, false, null, null)
        return provider.uploadWithOperationId(fileName, built.archiveBytes, built.dbRevision, opId).fold(
            onSuccess = { meta ->
                app.securityRepository.recordAutoBackupRun(
                    DomainAutoBackupRun(
                        id = runId,
                        destinationKind = DEST_DRIVE,
                        destinationId = destId,
                        scheduleDay = localDay,
                        scheduleGeneration = expectedGen,
                        isManual = isManual,
                        fileName = meta.fileName,
                        docUriHash = BackupSchedulePolicy.sha256Hex(meta.snapshotId),
                        remoteOrDocRef = meta.snapshotId,
                        manifestSha256 = built.manifestSha256,
                        archiveFormat = built.archiveFormat,
                        protectionVersion = built.protectionVersion.toLong(),
                        includesWallet = built.includesWallet,
                        walletBundleRev = built.walletBundleRev,
                        receiptRev = built.receiptRev,
                        dbRevision = built.dbRevision,
                        byteSize = meta.byteSize,
                        status = "succeeded",
                        createdAtEpochMs = nowMs,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
                val statusLabel = if (built.isPartialWallet) BackupStepStatus.PARTIAL.label else BackupStepStatus.RECOVERABLE.label
                app.backupPreferencesStore.recordDriveOutcome(
                    status = statusLabel,
                    error = built.statusNote,
                    needsReconnect = false,
                    uploadedMs = nowMs,
                    verifiedRev = built.dbRevision,
                    archiveFormat = built.archiveFormat,
                    protectionVersion = built.protectionVersion,
                    includesWallet = built.includesWallet,
                    walletBundleRev = built.walletBundleRev,
                    receiptRev = built.receiptRev,
                    remoteSnapshotId = meta.snapshotId,
                )
                if (prefs.driveAutoFrequency != DriveAutoFrequency.OFF) {
                    BackupScheduler.scheduleDriveAuto(applicationContext, prefs, alreadyVerifiedToday = true)
                }
                Result.success()
            },
            onFailure = { err ->
                when (err) {
                    is DriveAuthRequiredException -> {
                        app.backupPreferencesStore.recordDriveOutcome(
                            BackupStepStatus.RECONNECT_GOOGLE.label,
                            err.message,
                            true,
                            null,
                            null,
                        )
                        Result.failure()
                    }
                    is DriveQuotaExceededException -> {
                        app.backupPreferencesStore.recordDriveOutcome(BackupStepStatus.QUOTA_FULL.label, err.message, false, null, null)
                        Result.failure()
                    }
                    else -> {
                        app.backupPreferencesStore.recordDriveOutcome(
                            BackupStepStatus.FAILED.label,
                            err.message ?: "Upload failed.",
                            false,
                            null,
                            null,
                        )
                        Result.retry()
                    }
                }
            },
        )
    }

    companion object {
        const val DEST_DRIVE = "google_drive"
        const val KEY_IS_MANUAL = "drive_is_manual"
        const val KEY_ACCOUNT_EMAIL = "drive_account_email"
        const val KEY_SCHEDULE_GEN = "drive_schedule_gen"
    }
}
