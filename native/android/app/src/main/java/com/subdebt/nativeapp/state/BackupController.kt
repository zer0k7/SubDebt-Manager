package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.backup.BackupKeyEnvelope
import com.subdebt.nativeapp.backup.BackupStepStatus
import com.subdebt.nativeapp.backup.LocalSnapshotStore
import com.subdebt.nativeapp.backup.PortableBackupWriter
import com.subdebt.nativeapp.backup.PortableBuildResult
import com.subdebt.nativeapp.backup.PortableRecoveryArchive
import com.subdebt.nativeapp.backup.PortableRestoreApplier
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
import com.subdebt.nativeapp.security.PortableArchiveCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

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
    val legacyRawJson: String? = null,
    val legacyResult: DomainLegacyImportResult? = null
)

class BackupController(
    private val securityRepo: SecurityRepository,
    private val prefsStore: BackupPreferencesStore?,
    private val lockManager: AppLockManager,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataRestored: () -> Unit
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
            securityRepo.listAutoBackupRuns("google_drive").onSuccess { list -> _state.update { it.copy(driveRuns = list) } }
        }
    }

    fun setIncludeWallet(include: Boolean) { _state.update { it.copy(includeWallet = include, errorMessage = null) } }
    fun updateRestorePassphrase(pass: String) { _state.update { it.copy(restorePassphrase = pass, errorMessage = null) } }

    fun setupRecoveryPassphrase(passphrase: String, confirm: String) {
        if (passphrase.length < 8) { _state.update { it.copy(errorMessage = "Recovery passphrase must be at least 8 characters.") }; return }
        if (passphrase != confirm) { _state.update { it.copy(errorMessage = "Passphrases do not match.") }; return }
        scope.launch {
            runCatching {
                withContext(Dispatchers.Default) { PortableRecoveryArchive.createRecoverySetup(passphrase, nowProvider()) }
            }.onSuccess { setup ->
                prefsStore?.saveRecoverySetup(setup)
                val updated = prefsStore?.snapshot() ?: _state.value.prefs.copy(
                    recoveryPublicKeySpkiB64 = setup.publicKeySpkiB64,
                    recoveryKeyEnvelopeB64 = setup.recoveryKeyEnvelopeB64,
                    recoveryProtectionVersion = setup.protectionVersion,
                    recoverySetupEpochMs = setup.createdAtEpochMs
                )
                _state.update { it.copy(prefs = updated, overallStatus = "Recovery ready. Automatic backups are recoverable on another phone.", errorMessage = null) }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Could not initialize recovery keys.") }
            }
        }
    }

    fun rotateRecoveryPassphrase(oldPass: String, newPass: String, confirmNew: String) {
        val current = _state.value.prefs.toRecoverySetup() ?: run { setupRecoveryPassphrase(newPass, confirmNew); return }
        if (newPass.length < 8) { _state.update { it.copy(errorMessage = "New passphrase must be at least 8 characters.") }; return }
        if (newPass != confirmNew) { _state.update { it.copy(errorMessage = "New passphrases do not match.") }; return }
        scope.launch {
            runCatching {
                withContext(Dispatchers.Default) { PortableRecoveryArchive.rotateRecoveryPassphrase(current, oldPass, newPass, nowProvider()) }
            }.onSuccess { rotated ->
                prefsStore?.saveRecoverySetup(rotated)
                val updated = prefsStore?.snapshot() ?: _state.value.prefs.copy(
                    recoveryKeyEnvelopeB64 = rotated.recoveryKeyEnvelopeB64,
                    recoveryProtectionVersion = rotated.protectionVersion,
                    recoverySetupEpochMs = rotated.createdAtEpochMs
                )
                _state.update { it.copy(prefs = updated, overallStatus = "Recovery passphrase updated (v${rotated.protectionVersion}). Next Drive run will upload a fresh copy.", errorMessage = null) }
            }.onFailure {
                _state.update { it.copy(errorMessage = "Current passphrase did not unlock the recovery key.") }
            }
        }
    }

    fun onFolderSelected(uriStr: String, displayName: String, providerLabel: String, onScheduled: (BackupAndLockPreferences) -> Unit) {
        scope.launch {
            prefsStore?.setFolderDestination(uriStr, displayName, providerLabel)
            val updated = prefsStore?.snapshot() ?: _state.value.prefs.copy(folderTreeUri = uriStr, folderDisplayName = displayName, folderProviderLabel = providerLabel)
            _state.update { it.copy(prefs = updated, overallStatus = "Backup folder selected: $displayName", errorMessage = null) }
            onScheduled(updated)
        }
    }

    fun updateFolderSchedule(enabled: Boolean, hour: Int, minute: Int, retention: Int, includeWallet: Boolean, onScheduled: (BackupAndLockPreferences) -> Unit) {
        scope.launch {
            prefsStore?.setFolderSchedule(enabled, hour, minute, retention, includeWallet)
            val updated = prefsStore?.snapshot() ?: _state.value.prefs.copy(folderDailyEnabled = enabled, folderHour = hour, folderMinute = minute, folderRetentionCount = retention, folderIncludeWallet = includeWallet)
            _state.update { it.copy(prefs = updated) }
            onScheduled(updated)
        }
    }

    fun onDriveAuthorized(token: String, email: String?, onRefreshNeeded: (BackupAndLockPreferences) -> Unit) {
        scope.launch {
            val resolvedEmail = email?.takeIf { it.isNotBlank() } ?: "Google account"
            prefsStore?.setDriveAccount(resolvedEmail)
            val updated = prefsStore?.snapshot() ?: _state.value.prefs.copy(driveAccountEmail = resolvedEmail, driveNeedsReconnect = false)
            _state.update { it.copy(driveAccessToken = token, prefs = updated, overallStatus = "Connected. Checking existing backups…", errorMessage = null) }
            refreshDriveRemoteList(token)
            onRefreshNeeded(updated)
        }
    }

    fun refreshDriveRemoteList(token: String? = _state.value.driveAccessToken) {
        if (token.isNullOrBlank()) return
        scope.launch {
            _state.update { it.copy(driveBusy = true, errorMessage = null) }
            GoogleDriveAppDataProvider(oauthRegistered = true, tokenProvider = { token }).listRemoteSnapshots().fold(
                onSuccess = { list -> _state.update { it.copy(driveBusy = false, driveRemoteSnapshots = list, overallStatus = if (list.isEmpty()) "No existing Drive backups found." else "Found ${list.size} Drive backup(s).") } },
                onFailure = { err -> _state.update { it.copy(driveBusy = false, errorMessage = err.message ?: "Could not list Drive backups.") } }
            )
        }
    }

    fun downloadDriveSnapshotForRestore(snapshotId: String) {
        val token = _state.value.driveAccessToken ?: run { _state.update { it.copy(errorMessage = "Reconnect Google Drive to download backups.") }; return }
        scope.launch {
            _state.update { it.copy(driveBusy = true, overallStatus = BackupStepStatus.CHECKING_COPY.label, errorMessage = null) }
            GoogleDriveAppDataProvider(oauthRegistered = true, tokenProvider = { token }).downloadSnapshot(snapshotId).fold(
                onSuccess = { bytes -> _state.update { it.copy(driveBusy = false) }; stageRestoreArchiveBytes(bytes) },
                onFailure = { err -> _state.update { it.copy(driveBusy = false, errorMessage = err.message ?: "Download failed.") } }
            )
        }
    }

    fun updateDriveSchedule(freq: DriveAutoFrequency, hour: Int, minute: Int, wifiOnly: Boolean, charging: Boolean, includeWallet: Boolean, onScheduled: (BackupAndLockPreferences) -> Unit) {
        scope.launch {
            prefsStore?.setDriveSchedule(freq, hour, minute, wifiOnly, charging, includeWallet)
            val updated = prefsStore?.snapshot() ?: _state.value.prefs.copy(driveAutoFrequency = freq, driveHour = hour, driveMinute = minute, driveWifiOnly = wifiOnly, driveRequireCharging = charging, driveIncludeWallet = includeWallet)
            _state.update { it.copy(prefs = updated) }
            onScheduled(updated)
        }
    }

    fun disconnectDrive(onCancelWork: () -> Unit) {
        scope.launch {
            onCancelWork()
            prefsStore?.setDriveAccount(null)
            _state.update {
                it.copy(driveAccessToken = null, driveRemoteSnapshots = emptyList(), prefs = it.prefs.copy(driveAccountEmail = null, driveAutoFrequency = DriveAutoFrequency.OFF, driveNeedsReconnect = false), overallStatus = "Google Drive disconnected. Remote backups were kept intact.")
            }
        }
    }

    fun onDisconnectDriveError(message: String) { _state.update { it.copy(driveBusy = false, errorMessage = message) } }

    fun createDeviceSnapshot(snapshotsDir: File? = null, label: String = "Local encrypted safety snapshot") {
        scope.launch {
            val incWallet = _state.value.includeWallet && !lockManager.state.value.isLocked
            securityRepo.buildBackupBundle(incWallet, todayProvider()).fold(
                onSuccess = { b ->
                    val snapId = UUID.randomUUID().toString()
                    if (snapshotsDir == null) {
                        _state.update { it.copy(errorMessage = "Snapshot directory unavailable; metadata-only rows cannot count as backups.") }
                        return@fold
                    }
                    runCatching {
                        LocalSnapshotStore.writeEncryptedSnapshot(
                            snapshotsDir = snapshotsDir,
                            snapshotId = snapId,
                            plaintextPayload = b.jsonPayload.toByteArray(Charsets.UTF_8),
                            dbRevision = b.dbRevision,
                            createdAtEpochMs = nowProvider()
                        )
                    }.onSuccess { meta ->
                        securityRepo.recordBackupSnapshot(DomainBackupSnapshot(meta.id, "device", label, false, incWallet, meta.sha256Hex, b.schemaVersion, meta.dbRevision, "verified", null, meta.createdAtEpochMs))
                        _state.update { it.copy(overallStatus = "Local encrypted snapshot verified (${meta.byteSize / 1024} KB, rev ${meta.dbRevision}). Only on this installation.", errorMessage = null) }
                        refreshAll()
                    }.onFailure { err ->
                        _state.update { it.copy(errorMessage = err.message ?: "Local snapshot write failed.") }
                    }
                },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Snapshot failed.") } }
            )
        }
    }

    fun restoreLocalSnapshotForPreview(snapshotId: String, expectedSha256: String?, snapshotsDir: File) {
        scope.launch {
            runCatching {
                LocalSnapshotStore.readEncryptedSnapshot(snapshotsDir, snapshotId, expectedSha256).toString(Charsets.UTF_8)
            }.fold(
                onSuccess = { json -> previewRestoreJson(json, null) },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Local snapshot bytes unavailable (metadata history only).") } }
            )
        }
    }

    fun preparePortableEncryptedBackup(receiptsDir: File, walletBundleFile: File) {
        val prefs = _state.value.prefs
        if (!prefs.isRecoveryReady) { _state.update { it.copy(errorMessage = "Finish backup setup (recovery passphrase) first.") }; return }
        scope.launch {
            _state.update { it.copy(overallStatus = BackupStepStatus.ENCRYPTING.label, errorMessage = null) }
            securityRepo.buildBackupBundle(false, todayProvider()).fold(
                onSuccess = { b ->
                    when (val res = withContext(Dispatchers.Default) { PortableBackupWriter.buildPortableArchive(b.jsonPayload, b.dbRevision, prefs, _state.value.includeWallet, receiptsDir, walletBundleFile) }) {
                        is PortableBuildResult.SetupRequired -> _state.update { it.copy(errorMessage = res.reason) }
                        is PortableBuildResult.Ready -> {
                            securityRepo.recordBackupSnapshot(DomainBackupSnapshot(UUID.randomUUID().toString(), "folder", "Portable SDAR v2 archive", true, res.includesWallet, res.manifestSha256, b.schemaVersion, res.dbRevision, "verified", res.statusNote, nowProvider()))
                            _state.update { it.copy(pendingPortableBytes = res.archiveBytes, pendingPortableName = "subdebt-portable-${todayProvider()}.sdbk", overallStatus = res.statusNote ?: BackupStepStatus.RECOVERABLE.label, errorMessage = null) }
                            refreshAll()
                        }
                    }
                },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Could not assemble backup.") } }
            )
        }
    }

    fun convertLegacySdabToPortable() {
        val bytes = _state.value.legacySdabBytes ?: return
        val setup = _state.value.prefs.toRecoverySetup() ?: run { _state.update { it.copy(errorMessage = "Finish backup setup before converting.") }; return }
        runCatching { PortableBackupWriter.convertLegacySdabToPortable(bytes, setup) }.fold(
            onSuccess = { converted -> _state.update { it.copy(pendingPortableBytes = converted, pendingPortableName = "subdebt-converted-${todayProvider()}.sdbk", legacySdabBytes = null, overallStatus = "Converted copy ready to save. Original file left untouched.") } },
            onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Device key unavailable; cannot convert on this phone.") } }
        )
    }

    fun consumePendingPortableBytes() { _state.update { it.copy(pendingPortableBytes = null) } }

    fun stageRestoreArchiveBytes(bytes: ByteArray) {
        when {
            PortableRecoveryArchive.isSdarV2Archive(bytes) -> _state.update { it.copy(restoreCandidateBytes = bytes, restoreCandidateFormat = "SDAR_V2", needsRestorePassphrase = true, legacySdabBytes = null, restorePreview = null, restoreRawJson = null, errorMessage = null) }
            BackupKeyEnvelope.isPortablePassphraseArchive(bytes) -> _state.update { it.copy(restoreCandidateBytes = bytes, restoreCandidateFormat = "SDBK_V1", needsRestorePassphrase = true, legacySdabBytes = null, restorePreview = null, restoreRawJson = null, errorMessage = null) }
            BackupKeyEnvelope.isDeviceBoundAutoArchive(bytes) -> {
                val decoded = runCatching { BackupKeyEnvelope.decryptUnattended(bytes).toString(Charsets.UTF_8) }
                decoded.fold(
                    onSuccess = { json -> _state.update { it.copy(legacySdabBytes = bytes, overallStatus = "Legacy device-only SDAB detected. You can restore or convert it on this phone.") }; previewRestoreJson(json, null) },
                    onFailure = { _state.update { it.copy(errorMessage = "Legacy SDAB backup only opens on the original installation. Pick a portable SDAR/SDBK archive instead.") } }
                )
            }
            else -> {
                val asText = runCatching { bytes.toString(Charsets.UTF_8) }.getOrDefault("")
                if (asText.trimStart().startsWith("{")) inspectLegacyJson(asText) else _state.update { it.copy(errorMessage = "Unsupported backup file format.") }
            }
        }
    }

    fun decryptAndPreviewPortable() {
        val bytes = _state.value.restoreCandidateBytes ?: return
        val pass = _state.value.restorePassphrase
        if (pass.length < 8) { _state.update { it.copy(errorMessage = "Enter the recovery passphrase (8+ chars).") }; return }
        val decoded = runCatching {
            if (_state.value.restoreCandidateFormat == "SDAR_V2") PortableRecoveryArchive.decryptWithPassphrase(bytes, pass).toString(Charsets.UTF_8)
            else PortableArchiveCrypto.decrypt(bytes, pass).toString(Charsets.UTF_8)
        }
        decoded.fold(
            onSuccess = { json -> _state.update { it.copy(needsRestorePassphrase = false, restorePassphrase = "") }; previewRestoreJson(json, pass) },
            onFailure = { _state.update { it.copy(errorMessage = "Incorrect recovery passphrase or corrupted archive.") } }
        )
    }

    private fun previewRestoreJson(json: String, unlockedPassphrase: String?) {
        scope.launch {
            securityRepo.previewNativeBackupBundle(json).fold(
                onSuccess = { prev -> _state.update { it.copy(restorePreview = prev, restoreRawJson = json, unlockedRestorePassphrase = unlockedPassphrase, restoreResult = null, errorMessage = null) } },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Invalid SubDebt backup archive.") } }
            )
        }
    }

    fun commitPortableRestore(mode: String, receiptsDir: File, walletMediaDir: File, snapshotsDir: File? = null) {
        val raw = _state.value.restoreRawJson ?: return
        val pass = _state.value.unlockedRestorePassphrase
        scope.launch {
            if (mode == "replace") {
                if (snapshotsDir == null) {
                    _state.update { it.copy(errorMessage = "Rollback snapshot unavailable; Replace blocked for safety.") }
                    return@launch
                }
                val pre = securityRepo.buildBackupBundle(false, todayProvider()).getOrNull()
                if (pre == null) {
                    _state.update { it.copy(errorMessage = "Could not build rollback snapshot; Replace blocked.") }
                    return@launch
                }
                val snapOk = runCatching {
                    val meta = LocalSnapshotStore.writeEncryptedSnapshot(snapshotsDir, "prerestore-${UUID.randomUUID().toString().take(8)}", pre.jsonPayload.toByteArray(Charsets.UTF_8), pre.dbRevision, nowProvider())
                    securityRepo.recordBackupSnapshot(DomainBackupSnapshot(meta.id, "device", "Pre-restore rollback snapshot", false, false, meta.sha256Hex, pre.schemaVersion, meta.dbRevision, "verified", null, meta.createdAtEpochMs))
                }.isSuccess
                if (!snapOk) {
                    _state.update { it.copy(errorMessage = "Failed to save verified rollback snapshot; Replace blocked.") }
                    return@launch
                }
            }
            securityRepo.restoreNativeBackupBundle(raw, mode, nowProvider()).fold(
                onSuccess = { res ->
                    val receiptsRestored = runCatching { PortableRestoreApplier.restoreEmbeddedReceipts(raw, receiptsDir) }.getOrDefault(0)
                    var walletRestored = 0
                    if (pass != null && PortableRestoreApplier.hasPortableWalletBundle(raw)) {
                        runCatching { PortableRestoreApplier.extractPortableWalletBundle(raw, pass) }.getOrNull()?.let { wBundle ->
                            val pair = PortableRestoreApplier.reprotectAndStoreWallet(
                                bundle = wBundle, walletMediaDir = walletMediaDir,
                                upsertItem = { req -> kotlinx.coroutines.runBlocking { securityRepo.upsertWalletItem(req) } },
                                insertMedia = { rec -> kotlinx.coroutines.runBlocking { securityRepo.addWalletMedia(rec) } }
                            )
                            walletRestored = pair.first
                        }
                    }
                    _state.update {
                        it.copy(
                            restoreResult = res, restorePreview = null, restoreRawJson = null, restoreCandidateBytes = null, unlockedRestorePassphrase = null,
                            overallStatus = "Restored (${res.mode}): ${res.insertedRows} rows, $receiptsRestored receipts, $walletRestored wallet items.",
                            errorMessage = null
                        )
                    }
                    onDataRestored()
                    refreshAll()
                },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Restore failed; live data untouched.") } }
            )
        }
    }

    fun clearRestoreDraft() {
        _state.update { it.copy(restoreCandidateBytes = null, restoreCandidateFormat = null, restorePassphrase = "", unlockedRestorePassphrase = null, restorePreview = null, restoreRawJson = null, needsRestorePassphrase = false, legacySdabBytes = null, restoreResult = null) }
    }

    fun inspectLegacyJson(rawJson: String) {
        scope.launch {
            securityRepo.previewLegacyExpo(rawJson).fold(
                onSuccess = { p -> _state.update { it.copy(legacyPreview = p, legacyRawJson = rawJson, legacyResult = null, errorMessage = null) } },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Unsupported or invalid legacy JSON.") } }
            )
        }
    }

    fun commitLegacyMerge() {
        val raw = _state.value.legacyRawJson ?: return
        scope.launch {
            securityRepo.importLegacyExpoMerge(raw, nowProvider()).fold(
                onSuccess = { r -> _state.update { it.copy(legacyResult = r, legacyPreview = null, legacyRawJson = null, overallStatus = "Imported ${r.importedCount}, skipped ${r.skippedCount}, flagged ${r.flaggedForReviewCount}.") }; onDataRestored() },
                onFailure = { err -> _state.update { it.copy(errorMessage = err.message ?: "Legacy import failed.") } }
            )
        }
    }
}
