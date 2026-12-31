package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.backup.BackupStepStatus
import com.subdebt.nativeapp.backup.PortableRecoveryArchive
import com.subdebt.nativeapp.cloud.CloudRemoteSnapshotMeta
import com.subdebt.nativeapp.cloud.GoogleDriveAppDataProvider
import com.subdebt.nativeapp.data.BackupAndLockPreferences
import com.subdebt.nativeapp.data.BackupPreferencesStore
import com.subdebt.nativeapp.data.DomainAutoBackupRun
import com.subdebt.nativeapp.data.DomainBackupSnapshot
import com.subdebt.nativeapp.data.DomainLegacyImportPreview
import com.subdebt.nativeapp.data.DomainLegacyImportResult
import com.subdebt.nativeapp.data.DomainNativeBackupPreview
import com.subdebt.nativeapp.data.DomainNativeRestoreResult
import com.subdebt.nativeapp.data.DriveAutoFrequency
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.security.AppLockManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class BackupCenterState(
    val prefs: BackupAndLockPreferences = BackupAndLockPreferences(),
    val snapshots: List<DomainBackupSnapshot> = emptyList(),
    val folderRuns: List<DomainAutoBackupRun> = emptyList(),
    val driveRuns: List<DomainAutoBackupRun> = emptyList(),
    val driveRemoteSnapshots: List<CloudRemoteSnapshotMeta> = emptyList(),
    val driveAccessToken: String? = null,
    val driveBusy: Boolean = false,
    val overallStatus: String? = null,
    val errorMessage: String? = null,
    val pendingPortableBytes: ByteArray? = null,
    val pendingPortableName: String = "subdebt-backup.sdbk",
    val includeWallet: Boolean = false,
    val restoreCandidateBytes: ByteArray? = null,
    val restoreCandidateFormat: String? = null,
    val restorePassphrase: String = "",
    val unlockedRestorePassphrase: String? = null,
    val restorePreview: DomainNativeBackupPreview? = null,
    val restoreRawJson: String? = null,
    val restoreResult: DomainNativeRestoreResult? = null,
    val needsRestorePassphrase: Boolean = false,
    val legacySdabBytes: ByteArray? = null,
    val legacyPreview: DomainLegacyImportPreview? = null,
    val importingExpo: Boolean = false,
    val legacyResult: DomainLegacyImportResult? = null,
)

class BackupController(
    private val securityRepo: SecurityRepository,
    private val prefsStore: BackupPreferencesStore?,
    private val lockManager: AppLockManager,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataRestored: () -> Unit,
) {
    private val _state = MutableStateFlow(BackupCenterState())
    val state: StateFlow<BackupCenterState> = _state.asStateFlow()

    init {
        prefsStore?.let { store ->
            scope.launch { store.flow.collect { p -> _state.update { it.copy(prefs = p) } } }
        }
    }

    fun refreshAll() {
        scope.launch {
            securityRepo.listBackupSnapshots().onSuccess { list -> _state.update { it.copy(snapshots = list) } }
            securityRepo.listAutoBackupRuns("folder").onSuccess { list -> _state.update { it.copy(folderRuns = list) } }
            securityRepo
                .listAutoBackupRuns("google_drive")
                .onSuccess { list -> _state.update { it.copy(driveRuns = list) } }
        }
    }

    fun setIncludeWallet(include: Boolean) {
        _state.update { it.copy(includeWallet = include, errorMessage = null) }
    }

    fun updateRestorePassphrase(pass: String) {
        _state.update { it.copy(restorePassphrase = pass, errorMessage = null) }
    }

    fun setupRecoveryPassphrase(
        passphrase: String,
        confirm: String,
    ) {
        if (passphrase.length <
            8
        ) {
            _state.update { it.copy(errorMessage = "Recovery passphrase must be at least 8 characters.") }
            return
        }
        if (passphrase != confirm) {
            _state.update { it.copy(errorMessage = "Passphrases do not match.") }
            return
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.Default) {
                    PortableRecoveryArchive.createRecoverySetup(passphrase, nowProvider())
                }
            }.onSuccess { setup ->
                prefsStore?.saveRecoverySetup(setup)
                val updated =
                    prefsStore?.snapshot() ?: _state.value.prefs.copy(
                        recoveryPublicKeySpkiB64 = setup.publicKeySpkiB64,
                        recoveryKeyEnvelopeB64 = setup.recoveryKeyEnvelopeB64,
                        recoveryProtectionVersion = setup.protectionVersion,
                        recoverySetupEpochMs = setup.createdAtEpochMs,
                    )
                _state.update {
                    it.copy(
                        prefs = updated,
                        overallStatus = "Recovery ready. Automatic backups are recoverable on another phone.",
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Could not initialize recovery keys.") }
            }
        }
    }

    fun rotateRecoveryPassphrase(
        oldPass: String,
        newPass: String,
        confirmNew: String,
    ) {
        val current =
            _state.value.prefs.toRecoverySetup() ?: run {
                setupRecoveryPassphrase(newPass, confirmNew)
                return
            }
        if (newPass.length < 8) {
            _state.update { it.copy(errorMessage = "New passphrase must be at least 8 characters.") }
            return
        }
        if (newPass != confirmNew) {
            _state.update { it.copy(errorMessage = "New passphrases do not match.") }
            return
        }
        scope.launch {
            runCatching {
                withContext(
                    Dispatchers.Default,
                ) { PortableRecoveryArchive.rotateRecoveryPassphrase(current, oldPass, newPass, nowProvider()) }
            }.onSuccess { rotated ->
                prefsStore?.saveRecoverySetup(rotated)
                val updated =
                    prefsStore?.snapshot() ?: _state.value.prefs.copy(
                        recoveryKeyEnvelopeB64 = rotated.recoveryKeyEnvelopeB64,
                        recoveryProtectionVersion = rotated.protectionVersion,
                        recoverySetupEpochMs = rotated.createdAtEpochMs,
                    )
                _state.update {
                    it.copy(
                        prefs = updated,
                        overallStatus =
                            "Recovery passphrase updated. Next Drive run will upload a fresh copy.",
                        errorMessage = null,
                    )
                }
            }.onFailure {
                _state.update { it.copy(errorMessage = "Current passphrase did not unlock the recovery key.") }
            }
        }
    }

    fun onFolderSelected(
        uriStr: String,
        displayName: String,
        providerLabel: String,
        onScheduled: (BackupAndLockPreferences) -> Unit,
    ) {
        scope.launch {
            prefsStore?.setFolderDestination(uriStr, displayName, providerLabel)
            val updated =
                prefsStore?.snapshot()
                    ?: _state.value.prefs.copy(
                        folderTreeUri = uriStr,
                        folderDisplayName = displayName,
                        folderProviderLabel = providerLabel,
                    )
            _state.update {
                it.copy(
                    prefs = updated,
                    overallStatus = "Backup folder selected: $displayName",
                    errorMessage = null,
                )
            }
            onScheduled(updated)
        }
    }

    fun updateFolderSchedule(
        enabled: Boolean,
        hour: Int,
        minute: Int,
        retention: Int,
        includeWallet: Boolean,
        onScheduled: (BackupAndLockPreferences) -> Unit,
    ) {
        scope.launch {
            prefsStore?.setFolderSchedule(enabled, hour, minute, retention, includeWallet)
            val updated =
                prefsStore?.snapshot()
                    ?: _state.value.prefs.copy(
                        folderDailyEnabled = enabled,
                        folderHour = hour,
                        folderMinute = minute,
                        folderRetentionCount = retention,
                        folderIncludeWallet = includeWallet,
                    )
            _state.update { it.copy(prefs = updated) }
            onScheduled(updated)
        }
    }

    fun onFolderSelectionFailed(message: String) {
        _state.update { it.copy(overallStatus = null, errorMessage = message) }
    }

    fun onDriveAuthorized(
        token: String,
        accountIdentifier: String?,
        onRefreshNeeded: (BackupAndLockPreferences) -> Unit,
    ) {
        val resolvedId = accountIdentifier?.trim()?.takeIf { it.isNotBlank() }
        if (resolvedId == null || resolvedId.equals("Google account", ignoreCase = true)) {
            _state.update {
                it.copy(
                    driveAccessToken = null,
                    driveBusy = false,
                    overallStatus = null,
                    errorMessage =
                        "Could not verify which Google account was selected. " +
                            "Check your internet connection and reconnect Google Drive.",
                )
            }
            return
        }
        scope.launch {
            prefsStore?.setDriveAccount(resolvedId)
            val updated =
                prefsStore?.snapshot()
                    ?: _state.value.prefs.copy(driveAccountEmail = resolvedId, driveNeedsReconnect = false)
            _state.update {
                it.copy(
                    driveAccessToken = token,
                    prefs = updated,
                    overallStatus = "Connected. Checking existing backups…",
                    errorMessage = null,
                )
            }
            refreshDriveRemoteList(token)
            onRefreshNeeded(updated)
        }
    }

    fun refreshDriveRemoteList(token: String? = _state.value.driveAccessToken) {
        if (token.isNullOrBlank()) return
        scope.launch {
            _state.update { it.copy(driveBusy = true, errorMessage = null) }
            GoogleDriveAppDataProvider(oauthRegistered = true, tokenProvider = { token }).listRemoteSnapshots().fold(
                onSuccess = { list ->
                    _state.update {
                        it.copy(
                            driveBusy = false,
                            driveRemoteSnapshots = list,
                            overallStatus =
                                if (list.isEmpty()) {
                                    "No existing Drive backups found."
                                } else {
                                    "Found ${list.size} Drive backup(s)."
                                },
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            driveBusy = false,
                            errorMessage =
                                err.message ?: "Could not list Drive backups.",
                        )
                    }
                },
            )
        }
    }

    fun downloadDriveSnapshotForRestore(snapshotId: String) {
        val token =
            _state.value.driveAccessToken
                ?: run {
                    _state.update { it.copy(errorMessage = "Reconnect Google Drive to download backups.") }
                    return
                }
        scope.launch {
            _state.update {
                it.copy(
                    driveBusy = true,
                    overallStatus = BackupStepStatus.CHECKING_COPY.label,
                    errorMessage = null,
                )
            }
            GoogleDriveAppDataProvider(oauthRegistered = true, tokenProvider = { token })
                .downloadSnapshot(snapshotId)
                .fold(
                    onSuccess = { bytes ->
                        _state.update { it.copy(driveBusy = false) }
                        stageRestoreArchiveBytes(bytes)
                    },
                    onFailure = { err ->
                        _state.update {
                            it.copy(driveBusy = false, errorMessage = err.message ?: "Download failed.")
                        }
                    },
                )
        }
    }

    fun updateDriveSchedule(
        freq: DriveAutoFrequency,
        hour: Int,
        minute: Int,
        wifiOnly: Boolean,
        charging: Boolean,
        includeWallet: Boolean,
        onScheduled: (BackupAndLockPreferences) -> Unit,
    ) {
        scope.launch {
            prefsStore?.setDriveSchedule(freq, hour, minute, wifiOnly, charging, includeWallet)
            val updated =
                prefsStore?.snapshot()
                    ?: _state.value.prefs.copy(
                        driveAutoFrequency = freq,
                        driveHour = hour,
                        driveMinute = minute,
                        driveWifiOnly = wifiOnly,
                        driveRequireCharging = charging,
                        driveIncludeWallet = includeWallet,
                    )
            _state.update { it.copy(prefs = updated) }
            onScheduled(updated)
        }
    }

    fun disconnectDrive(onCancelWork: () -> Unit) {
        scope.launch {
            onCancelWork()
            prefsStore?.setDriveAccount(null)
            _state.update {
                it.copy(
                    driveAccessToken = null,
                    driveRemoteSnapshots = emptyList(),
                    prefs =
                        it.prefs.copy(
                            driveAccountEmail = null,
                            driveAutoFrequency = DriveAutoFrequency.OFF,
                            driveNeedsReconnect = false,
                        ),
                    overallStatus = "Google Drive disconnected. Remote backups were kept intact.",
                )
            }
        }
    }

    fun onDisconnectDriveError(message: String) {
        _state.update { it.copy(driveBusy = false, errorMessage = message) }
    }

    private val archiveOps =
        BackupArchiveOperations(
            securityRepo = securityRepo,
            lockManager = lockManager,
            state = _state,
            scope = scope,
            todayProvider = todayProvider,
            nowProvider = nowProvider,
            onDataRestored = onDataRestored,
            onRefreshAll = ::refreshAll,
        )

    fun createDeviceSnapshot(
        snapshotsDir: File? = null,
        label: String = "Local encrypted safety snapshot",
    ) = archiveOps.createDeviceSnapshot(snapshotsDir, label)

    fun restoreLocalSnapshotForPreview(
        snapshotId: String,
        expectedSha256: String?,
        snapshotsDir: File,
    ) = archiveOps.restoreLocalSnapshotForPreview(snapshotId, expectedSha256, snapshotsDir)

    fun preparePortableEncryptedBackup(
        receiptsDir: File,
        walletBundleFile: File,
    ) = archiveOps.preparePortableEncryptedBackup(receiptsDir, walletBundleFile)

    fun convertLegacySdabToPortable() = archiveOps.convertLegacySdabToPortable()

    fun consumePendingPortableBytes() = archiveOps.consumePendingPortableBytes()

    fun stageRestoreArchiveBytes(bytes: ByteArray) = archiveOps.stageRestoreArchiveBytes(bytes)

    fun decryptAndPreviewPortable() = archiveOps.decryptAndPreviewPortable()

    fun commitPortableRestore(
        mode: String,
        receiptsDir: File,
        walletMediaDir: File,
        snapshotsDir: File? = null,
    ) = archiveOps.commitPortableRestore(mode, receiptsDir, walletMediaDir, snapshotsDir)

    fun clearRestoreDraft() = archiveOps.clearRestoreDraft()

    fun inspectLegacyJson(rawJson: String) = archiveOps.inspectLegacyJson(rawJson)

    fun commitExpo(
        replace: Boolean,
        snapshots: File,
        receipts: File,
        wallet: File,
    ) = archiveOps.expo.commit(replace, snapshots, receipts, wallet)
}
