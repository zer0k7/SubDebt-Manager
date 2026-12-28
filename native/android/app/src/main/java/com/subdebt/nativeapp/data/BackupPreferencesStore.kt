package com.subdebt.nativeapp.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.subdebt.nativeapp.backup.RecoverySetupMaterial
import com.subdebt.nativeapp.security.PinHashEnvelope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class DriveAutoFrequency(
    val key: String,
    val label: String,
) {
    OFF("off", "Off"),
    DAILY("daily", "Daily"),
    WEEKLY("weekly", "Weekly"),
    MONTHLY("monthly", "Monthly"),
    ;

    companion object {
        fun fromKey(key: String?): DriveAutoFrequency = entries.firstOrNull { it.key == key } ?: OFF
    }
}

data class BackupAndLockPreferences(
    val folderTreeUri: String? = null,
    val folderDisplayName: String? = null,
    val folderProviderLabel: String? = null,
    val folderDailyEnabled: Boolean = false,
    val folderHour: Int = 22,
    val folderMinute: Int = 0,
    val folderRetentionCount: Int = 14,
    val folderIncludeWallet: Boolean = false,
    val folderScheduleGeneration: Long = 1L,
    val folderLastStatus: String? = null,
    val folderLastError: String? = null,
    val folderLastWrittenFile: String? = null,
    val folderLastRunEpochMs: Long? = null,
    val driveAccountEmail: String? = null,
    val driveAutoFrequency: DriveAutoFrequency = DriveAutoFrequency.OFF,
    val driveHour: Int = 22,
    val driveMinute: Int = 0,
    val driveWifiOnly: Boolean = true,
    val driveRequireCharging: Boolean = false,
    val driveIncludeWallet: Boolean = false,
    val driveScheduleGeneration: Long = 1L,
    val driveLastStatus: String? = null,
    val driveLastError: String? = null,
    val driveNeedsReconnect: Boolean = false,
    val driveLastUploadedEpochMs: Long? = null,
    val driveLastVerifiedRevision: Long? = null,
    val driveLastArchiveFormat: String? = null,
    val driveLastProtectionVersion: Int = 0,
    val driveLastIncludesWallet: Boolean = false,
    val driveLastWalletBundleRev: Long = 0L,
    val driveLastReceiptRev: Long = 0L,
    val driveLastRemoteSnapshotId: String? = null,
    val recoveryPublicKeySpkiB64: String? = null,
    val recoveryKeyEnvelopeB64: String? = null,
    val recoveryProtectionVersion: Int = 0,
    val recoverySetupEpochMs: Long? = null,
    val walletBundleRev: Long = 0L,
    val walletBundleUpdatedEpochMs: Long? = null,
    val walletBundleItemCount: Int = 0,
    val walletLocalModifiedEpochMs: Long? = null,
    val isLockEnabled: Boolean = false,
    val lockTimeoutSeconds: Int = 0,
    val pinSaltB64: String? = null,
    val pinHashB64: String? = null,
    val pinIterations: Int = 100_000,
) {
    val isRecoveryReady: Boolean
        get() = !recoveryPublicKeySpkiB64.isNullOrBlank() && !recoveryKeyEnvelopeB64.isNullOrBlank()

    val isWalletBundleStale: Boolean
        get() =
            walletLocalModifiedEpochMs != null &&
                (walletBundleUpdatedEpochMs == null || walletLocalModifiedEpochMs > walletBundleUpdatedEpochMs)

    fun toRecoverySetup(): RecoverySetupMaterial? {
        val pub = recoveryPublicKeySpkiB64 ?: return null
        val env = recoveryKeyEnvelopeB64 ?: return null
        return RecoverySetupMaterial(pub, env, recoveryProtectionVersion.coerceAtLeast(2), recoverySetupEpochMs ?: 0L)
    }

    fun toPinEnvelope(): PinHashEnvelope? {
        val salt = pinSaltB64 ?: return null
        val hash = pinHashB64 ?: return null
        return PinHashEnvelope(salt, hash, pinIterations)
    }
}

private val Context.backupLockDataStore: DataStore<Preferences> by preferencesDataStore(name = "subdebt_backup_lock_prefs")

class BackupPreferencesStore(
    private val context: Context,
) {
    private object Keys {
        val FOLDER_URI = stringPreferencesKey("folder_tree_uri")
        val FOLDER_NAME = stringPreferencesKey("folder_display_name")
        val FOLDER_PROVIDER = stringPreferencesKey("folder_provider_label")
        val FOLDER_DAILY = booleanPreferencesKey("folder_daily_enabled")
        val FOLDER_HOUR = intPreferencesKey("folder_hour")
        val FOLDER_MINUTE = intPreferencesKey("folder_minute")
        val FOLDER_RETENTION = intPreferencesKey("folder_retention_count")
        val FOLDER_WALLET = booleanPreferencesKey("folder_include_wallet")
        val FOLDER_GEN = longPreferencesKey("folder_schedule_gen")
        val FOLDER_LAST_STATUS = stringPreferencesKey("folder_last_status")
        val FOLDER_LAST_ERROR = stringPreferencesKey("folder_last_error")
        val FOLDER_LAST_FILE = stringPreferencesKey("folder_last_file")
        val FOLDER_LAST_RUN = longPreferencesKey("folder_last_run_ms")
        val DRIVE_EMAIL = stringPreferencesKey("drive_account_email")
        val DRIVE_FREQ = stringPreferencesKey("drive_auto_freq")
        val DRIVE_HOUR = intPreferencesKey("drive_hour")
        val DRIVE_MINUTE = intPreferencesKey("drive_minute")
        val DRIVE_WIFI_ONLY = booleanPreferencesKey("drive_wifi_only")
        val DRIVE_CHARGING = booleanPreferencesKey("drive_require_charging")
        val DRIVE_WALLET = booleanPreferencesKey("drive_include_wallet")
        val DRIVE_GEN = longPreferencesKey("drive_schedule_gen")
        val DRIVE_LAST_STATUS = stringPreferencesKey("drive_last_status")
        val DRIVE_LAST_ERROR = stringPreferencesKey("drive_last_error")
        val DRIVE_RECONNECT = booleanPreferencesKey("drive_needs_reconnect")
        val DRIVE_LAST_UPLOAD = longPreferencesKey("drive_last_upload_ms")
        val DRIVE_LAST_REV = longPreferencesKey("drive_last_verified_rev")
        val DRIVE_LAST_FMT = stringPreferencesKey("drive_last_archive_fmt")
        val DRIVE_LAST_PROT_VER = intPreferencesKey("drive_last_prot_ver")
        val DRIVE_LAST_INC_WALLET = booleanPreferencesKey("drive_last_inc_wallet")
        val DRIVE_LAST_WALLET_REV = longPreferencesKey("drive_last_wallet_rev")
        val DRIVE_LAST_RECEIPT_REV = longPreferencesKey("drive_last_receipt_rev")
        val DRIVE_LAST_REMOTE_ID = stringPreferencesKey("drive_last_remote_id")
        val REC_PUB = stringPreferencesKey("recovery_pub_spki_b64")
        val REC_ENV = stringPreferencesKey("recovery_key_env_b64")
        val REC_VER = intPreferencesKey("recovery_prot_ver")
        val REC_MS = longPreferencesKey("recovery_setup_ms")
        val W_BUNDLE_REV = longPreferencesKey("wallet_bundle_rev")
        val W_BUNDLE_MS = longPreferencesKey("wallet_bundle_ms")
        val W_BUNDLE_CNT = intPreferencesKey("wallet_bundle_cnt")
        val W_MOD_MS = longPreferencesKey("wallet_local_mod_ms")
        val LOCK_ENABLED = booleanPreferencesKey("lock_enabled")
        val LOCK_TIMEOUT = intPreferencesKey("lock_timeout_seconds")
        val PIN_SALT = stringPreferencesKey("pin_salt_b64")
        val PIN_HASH = stringPreferencesKey("pin_hash_b64")
        val PIN_ITER = intPreferencesKey("pin_iterations")
    }

    val flow: Flow<BackupAndLockPreferences> =
        context.backupLockDataStore.data.map { p ->
            BackupAndLockPreferences(
                folderTreeUri = p[Keys.FOLDER_URI],
                folderDisplayName = p[Keys.FOLDER_NAME],
                folderProviderLabel = p[Keys.FOLDER_PROVIDER],
                folderDailyEnabled = p[Keys.FOLDER_DAILY] ?: false,
                folderHour = (p[Keys.FOLDER_HOUR] ?: 22).coerceIn(0, 23),
                folderMinute = (p[Keys.FOLDER_MINUTE] ?: 0).coerceIn(0, 59),
                folderRetentionCount = p[Keys.FOLDER_RETENTION] ?: 14,
                folderIncludeWallet = p[Keys.FOLDER_WALLET] ?: false,
                folderScheduleGeneration = p[Keys.FOLDER_GEN] ?: 1L,
                folderLastStatus = p[Keys.FOLDER_LAST_STATUS],
                folderLastError = p[Keys.FOLDER_LAST_ERROR],
                folderLastWrittenFile = p[Keys.FOLDER_LAST_FILE],
                folderLastRunEpochMs = p[Keys.FOLDER_LAST_RUN],
                driveAccountEmail = p[Keys.DRIVE_EMAIL],
                driveAutoFrequency = DriveAutoFrequency.fromKey(p[Keys.DRIVE_FREQ]),
                driveHour = (p[Keys.DRIVE_HOUR] ?: 22).coerceIn(0, 23),
                driveMinute = (p[Keys.DRIVE_MINUTE] ?: 0).coerceIn(0, 59),
                driveWifiOnly = p[Keys.DRIVE_WIFI_ONLY] ?: true,
                driveRequireCharging = p[Keys.DRIVE_CHARGING] ?: false,
                driveIncludeWallet = p[Keys.DRIVE_WALLET] ?: false,
                driveScheduleGeneration = p[Keys.DRIVE_GEN] ?: 1L,
                driveLastStatus = p[Keys.DRIVE_LAST_STATUS],
                driveLastError = p[Keys.DRIVE_LAST_ERROR],
                driveNeedsReconnect = p[Keys.DRIVE_RECONNECT] ?: false,
                driveLastUploadedEpochMs = p[Keys.DRIVE_LAST_UPLOAD],
                driveLastVerifiedRevision = p[Keys.DRIVE_LAST_REV],
                driveLastArchiveFormat = p[Keys.DRIVE_LAST_FMT],
                driveLastProtectionVersion = p[Keys.DRIVE_LAST_PROT_VER] ?: 0,
                driveLastIncludesWallet = p[Keys.DRIVE_LAST_INC_WALLET] ?: false,
                driveLastWalletBundleRev = p[Keys.DRIVE_LAST_WALLET_REV] ?: 0L,
                driveLastReceiptRev = p[Keys.DRIVE_LAST_RECEIPT_REV] ?: 0L,
                driveLastRemoteSnapshotId = p[Keys.DRIVE_LAST_REMOTE_ID],
                recoveryPublicKeySpkiB64 = p[Keys.REC_PUB],
                recoveryKeyEnvelopeB64 = p[Keys.REC_ENV],
                recoveryProtectionVersion = p[Keys.REC_VER] ?: 0,
                recoverySetupEpochMs = p[Keys.REC_MS],
                walletBundleRev = p[Keys.W_BUNDLE_REV] ?: 0L,
                walletBundleUpdatedEpochMs = p[Keys.W_BUNDLE_MS],
                walletBundleItemCount = p[Keys.W_BUNDLE_CNT] ?: 0,
                walletLocalModifiedEpochMs = p[Keys.W_MOD_MS],
                isLockEnabled = p[Keys.LOCK_ENABLED] ?: false,
                lockTimeoutSeconds = p[Keys.LOCK_TIMEOUT] ?: 0,
                pinSaltB64 = p[Keys.PIN_SALT],
                pinHashB64 = p[Keys.PIN_HASH],
                pinIterations = p[Keys.PIN_ITER] ?: 100_000,
            )
        }

    suspend fun snapshot(): BackupAndLockPreferences = flow.first()

    suspend fun saveRecoverySetup(setup: RecoverySetupMaterial) {
        context.backupLockDataStore.edit {
            it[Keys.REC_PUB] = setup.publicKeySpkiB64
            it[Keys.REC_ENV] = setup.recoveryKeyEnvelopeB64
            it[Keys.REC_VER] = setup.protectionVersion
            it[Keys.REC_MS] = setup.createdAtEpochMs
        }
    }

    suspend fun recordWalletBundlePrepared(
        itemCount: Int,
        epochMs: Long,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.W_BUNDLE_REV] = (it[Keys.W_BUNDLE_REV] ?: 0L) + 1L
            it[Keys.W_BUNDLE_MS] = epochMs
            it[Keys.W_BUNDLE_CNT] = itemCount
        }
    }

    suspend fun markWalletLocallyModified(epochMs: Long) {
        context.backupLockDataStore.edit { it[Keys.W_MOD_MS] = epochMs }
    }

    suspend fun setFolderDestination(
        uri: String,
        displayName: String,
        providerLabel: String,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.FOLDER_URI] = uri
            it[Keys.FOLDER_NAME] = displayName
            it[Keys.FOLDER_PROVIDER] = providerLabel
            it[Keys.FOLDER_GEN] = (it[Keys.FOLDER_GEN] ?: 1L) + 1L
            it.remove(Keys.FOLDER_LAST_ERROR)
        }
    }

    suspend fun setFolderSchedule(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        retention: Int,
        includeWallet: Boolean,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.FOLDER_DAILY] = enabled
            it[Keys.FOLDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.FOLDER_MINUTE] = minute.coerceIn(0, 59)
            it[Keys.FOLDER_RETENTION] = retention
            it[Keys.FOLDER_WALLET] = includeWallet
            it[Keys.FOLDER_GEN] = (it[Keys.FOLDER_GEN] ?: 1L) + 1L
        }
    }

    suspend fun recordFolderOutcome(
        status: String,
        error: String?,
        fileName: String?,
        epochMs: Long,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.FOLDER_LAST_STATUS] = status
            if (error == null) it.remove(Keys.FOLDER_LAST_ERROR) else it[Keys.FOLDER_LAST_ERROR] = error
            if (fileName != null) it[Keys.FOLDER_LAST_FILE] = fileName
            it[Keys.FOLDER_LAST_RUN] = epochMs
        }
    }

    suspend fun setDriveAccount(email: String?) {
        context.backupLockDataStore.edit {
            val prev = it[Keys.DRIVE_EMAIL]
            if (email == null) {
                it.remove(Keys.DRIVE_EMAIL)
                it[Keys.DRIVE_FREQ] = DriveAutoFrequency.OFF.key
                it[Keys.DRIVE_RECONNECT] = false
                it.remove(Keys.DRIVE_LAST_REV)
                it.remove(Keys.DRIVE_LAST_REMOTE_ID)
            } else {
                it[Keys.DRIVE_EMAIL] = email
                if (prev != null && prev != email) {
                    it.remove(Keys.DRIVE_LAST_REV)
                    it.remove(Keys.DRIVE_LAST_UPLOAD)
                    it.remove(Keys.DRIVE_LAST_REMOTE_ID)
                    it.remove(Keys.DRIVE_LAST_FMT)
                    it.remove(Keys.DRIVE_LAST_PROT_VER)
                }
                it[Keys.DRIVE_RECONNECT] = false
                it.remove(Keys.DRIVE_LAST_ERROR)
            }
            it[Keys.DRIVE_GEN] = (it[Keys.DRIVE_GEN] ?: 1L) + 1L
        }
    }

    suspend fun setDriveSchedule(
        freq: DriveAutoFrequency,
        hour: Int,
        minute: Int,
        wifiOnly: Boolean,
        charging: Boolean,
        includeWallet: Boolean,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.DRIVE_FREQ] = freq.key
            it[Keys.DRIVE_HOUR] = hour.coerceIn(0, 23)
            it[Keys.DRIVE_MINUTE] = minute.coerceIn(0, 59)
            it[Keys.DRIVE_WIFI_ONLY] = wifiOnly
            it[Keys.DRIVE_CHARGING] = charging
            it[Keys.DRIVE_WALLET] = includeWallet
            it[Keys.DRIVE_GEN] = (it[Keys.DRIVE_GEN] ?: 1L) + 1L
        }
    }

    suspend fun recordDriveOutcome(
        status: String,
        error: String?,
        needsReconnect: Boolean,
        uploadedMs: Long?,
        verifiedRev: Long?,
        archiveFormat: String? = null,
        protectionVersion: Int? = null,
        includesWallet: Boolean? = null,
        walletBundleRev: Long? = null,
        receiptRev: Long? = null,
        remoteSnapshotId: String? = null,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.DRIVE_LAST_STATUS] = status
            if (error == null) it.remove(Keys.DRIVE_LAST_ERROR) else it[Keys.DRIVE_LAST_ERROR] = error
            it[Keys.DRIVE_RECONNECT] = needsReconnect
            if (uploadedMs != null) it[Keys.DRIVE_LAST_UPLOAD] = uploadedMs
            if (verifiedRev != null) it[Keys.DRIVE_LAST_REV] = verifiedRev
            if (archiveFormat != null) it[Keys.DRIVE_LAST_FMT] = archiveFormat
            if (protectionVersion != null) it[Keys.DRIVE_LAST_PROT_VER] = protectionVersion
            if (includesWallet != null) it[Keys.DRIVE_LAST_INC_WALLET] = includesWallet
            if (walletBundleRev != null) it[Keys.DRIVE_LAST_WALLET_REV] = walletBundleRev
            if (receiptRev != null) it[Keys.DRIVE_LAST_RECEIPT_REV] = receiptRev
            if (remoteSnapshotId != null) it[Keys.DRIVE_LAST_REMOTE_ID] = remoteSnapshotId
        }
    }

    suspend fun savePinLock(
        envelope: PinHashEnvelope,
        timeoutSeconds: Int,
    ) {
        context.backupLockDataStore.edit {
            it[Keys.LOCK_ENABLED] = true
            it[Keys.LOCK_TIMEOUT] = timeoutSeconds.coerceAtLeast(0)
            it[Keys.PIN_SALT] = envelope.saltB64
            it[Keys.PIN_HASH] = envelope.hashB64
            it[Keys.PIN_ITER] = envelope.iterations
        }
    }

    suspend fun clearPinLock() {
        context.backupLockDataStore.edit {
            it[Keys.LOCK_ENABLED] = false
            it[Keys.LOCK_TIMEOUT] = 0
            it.remove(Keys.PIN_SALT)
            it.remove(Keys.PIN_HASH)
            it.remove(Keys.PIN_ITER)
        }
    }
}
