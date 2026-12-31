package com.subdebt.nativeapp.backup

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.subdebt.nativeapp.cloud.DriveBackupWorker
import com.subdebt.nativeapp.data.BackupAndLockPreferences
import com.subdebt.nativeapp.data.DriveAutoFrequency
import java.util.concurrent.TimeUnit

object BackupScheduler {
    private const val UNIQUE_FOLDER_AUTO = "subdebt_daily_folder_backup"
    private const val UNIQUE_FOLDER_NOW = "subdebt_folder_backup_now"
    private const val UNIQUE_DRIVE_AUTO = "subdebt_drive_auto_backup"
    private const val UNIQUE_DRIVE_NOW = "subdebt_drive_backup_now"

    fun scheduleDailyFolder(
        context: Context,
        prefs: BackupAndLockPreferences,
        alreadyVerifiedToday: Boolean = false,
    ) {
        val wm = WorkManager.getInstance(context)
        if (!prefs.folderDailyEnabled || prefs.folderTreeUri.isNullOrBlank()) {
            wm.cancelUniqueWork(UNIQUE_FOLDER_AUTO)
            return
        }
        val delayMs =
            BackupSchedulePolicy.nextTriggerDelayMs(
                nowEpochMs = System.currentTimeMillis(),
                preferredHour = prefs.folderHour,
                preferredMinute = prefs.folderMinute,
                alreadyVerifiedToday = alreadyVerifiedToday,
            )
        val req =
            OneTimeWorkRequestBuilder<DailyFolderBackupWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .setInputData(
                    workDataOf(
                        DailyFolderBackupWorker.KEY_IS_MANUAL to false,
                        DailyFolderBackupWorker.KEY_SCHEDULE_GEN to prefs.folderScheduleGeneration,
                    ),
                ).build()
        wm.enqueueUniqueWork(UNIQUE_FOLDER_AUTO, ExistingWorkPolicy.REPLACE, req)
    }

    fun runFolderBackupNow(
        context: Context,
        prefs: BackupAndLockPreferences,
    ) {
        val req =
            OneTimeWorkRequestBuilder<DailyFolderBackupWorker>()
                .setInputData(
                    workDataOf(
                        DailyFolderBackupWorker.KEY_IS_MANUAL to true,
                        DailyFolderBackupWorker.KEY_SCHEDULE_GEN to prefs.folderScheduleGeneration,
                    ),
                ).build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_FOLDER_NOW, ExistingWorkPolicy.KEEP, req)
    }

    fun scheduleDriveAuto(
        context: Context,
        prefs: BackupAndLockPreferences,
        alreadyVerifiedToday: Boolean = false,
    ) {
        val wm = WorkManager.getInstance(context)
        val noDriveTarget =
            prefs.driveAutoFrequency == DriveAutoFrequency.OFF ||
                prefs.driveAccountEmail.isNullOrBlank() ||
                prefs.driveNeedsReconnect
        if (noDriveTarget) {
            wm.cancelUniqueWork(UNIQUE_DRIVE_AUTO)
            return
        }
        val intervalDays =
            when (prefs.driveAutoFrequency) {
                DriveAutoFrequency.DAILY -> 1
                DriveAutoFrequency.WEEKLY -> 7
                DriveAutoFrequency.MONTHLY -> 30
                DriveAutoFrequency.OFF -> return
            }
        val delayMs =
            BackupSchedulePolicy.nextScheduledTriggerDelayMs(
                nowEpochMs = System.currentTimeMillis(),
                preferredHour = prefs.driveHour,
                preferredMinute = prefs.driveMinute,
                intervalDays = intervalDays,
                alreadyVerifiedToday = alreadyVerifiedToday,
            )
        val constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(if (prefs.driveWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(prefs.driveRequireCharging)
                .build()
        val req =
            OneTimeWorkRequestBuilder<DriveBackupWorker>()
                .setConstraints(constraints)
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .setInputData(
                    workDataOf(
                        DriveBackupWorker.KEY_IS_MANUAL to false,
                        DriveBackupWorker.KEY_ACCOUNT_EMAIL to prefs.driveAccountEmail,
                        DriveBackupWorker.KEY_SCHEDULE_GEN to prefs.driveScheduleGeneration,
                    ),
                ).build()
        wm.enqueueUniqueWork(UNIQUE_DRIVE_AUTO, ExistingWorkPolicy.REPLACE, req)
    }

    fun runDriveBackupNow(
        context: Context,
        prefs: BackupAndLockPreferences,
    ) {
        val constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(if (prefs.driveWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
        val req =
            OneTimeWorkRequestBuilder<DriveBackupWorker>()
                .setConstraints(constraints)
                .setInputData(
                    workDataOf(
                        DriveBackupWorker.KEY_IS_MANUAL to true,
                        DriveBackupWorker.KEY_ACCOUNT_EMAIL to (prefs.driveAccountEmail ?: ""),
                        DriveBackupWorker.KEY_SCHEDULE_GEN to prefs.driveScheduleGeneration,
                    ),
                ).build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_DRIVE_NOW, ExistingWorkPolicy.KEEP, req)
    }

    fun cancelDriveWork(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(UNIQUE_DRIVE_AUTO)
        wm.cancelUniqueWork(UNIQUE_DRIVE_NOW)
    }
}
