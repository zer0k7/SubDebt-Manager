package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.backup.BackupKeyEnvelope
import com.subdebt.nativeapp.backup.BackupStepStatus
import com.subdebt.nativeapp.backup.LocalSnapshotStore
import com.subdebt.nativeapp.backup.PortableBackupWriter
import com.subdebt.nativeapp.backup.PortableBuildResult
import com.subdebt.nativeapp.backup.PortableRecoveryArchive
import com.subdebt.nativeapp.backup.PortableRestoreApplier
import com.subdebt.nativeapp.data.DomainBackupSnapshot
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.security.AppLockManager
import com.subdebt.nativeapp.security.PortableArchiveCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal class BackupArchiveOperations(
    private val securityRepo: SecurityRepository,
    private val lockManager: AppLockManager,
    private val state: MutableStateFlow<BackupCenterState>,
    private val scope: CoroutineScope,
    private val todayProvider: () -> String,
    private val nowProvider: () -> Long,
    private val onDataRestored: () -> Unit,
    private val onRefreshAll: () -> Unit,
) {
    fun createDeviceSnapshot(
        snapshotsDir: File? = null,
        label: String = "Local encrypted safety snapshot",
    ) {
        scope.launch {
            val incWallet = state.value.includeWallet && !lockManager.state.value.isLocked
            securityRepo.buildBackupBundle(incWallet, todayProvider()).fold(
                onSuccess = { b ->
                    val snapId = UUID.randomUUID().toString()
                    if (snapshotsDir == null) {
                        state.update {
                            it.copy(
                                errorMessage = "Snapshot directory unavailable; metadata-only rows cannot count as backups.",
                            )
                        }
                        return@fold
                    }
                    runCatching {
                        LocalSnapshotStore.writeEncryptedSnapshot(
                            snapshotsDir = snapshotsDir,
                            snapshotId = snapId,
                            plaintextPayload = b.jsonPayload.toByteArray(Charsets.UTF_8),
                            dbRevision = b.dbRevision,
                            createdAtEpochMs = nowProvider(),
                        )
                    }.onSuccess { meta ->
                        securityRepo.recordBackupSnapshot(
                            DomainBackupSnapshot(
                                meta.id,
                                "device",
                                label,
                                false,
                                incWallet,
                                meta.sha256Hex,
                                b.schemaVersion,
                                meta.dbRevision,
                                "verified",
                                null,
                                meta.createdAtEpochMs,
                            ),
                        )
                        state.update {
                            it.copy(
                                overallStatus =
                                    "Local encrypted snapshot verified " +
                                        "(${meta.byteSize / 1024} KB, rev ${meta.dbRevision}). " +
                                        "Only on this installation.",
                                errorMessage = null,
                            )
                        }
                        onRefreshAll()
                    }.onFailure { err ->
                        state.update { it.copy(errorMessage = err.message ?: "Local snapshot write failed.") }
                    }
                },
                onFailure = { err -> state.update { it.copy(errorMessage = err.message ?: "Snapshot failed.") } },
            )
        }
    }

    fun restoreLocalSnapshotForPreview(
        snapshotId: String,
        expectedSha256: String?,
        snapshotsDir: File,
    ) {
        scope.launch {
            runCatching {
                LocalSnapshotStore.readEncryptedSnapshot(snapshotsDir, snapshotId, expectedSha256).toString(Charsets.UTF_8)
            }.fold(
                onSuccess = { json -> previewRestoreJson(json, null) },
                onFailure = { err ->
                    state.update {
                        it.copy(
                            errorMessage =
                                err.message ?: "Local snapshot bytes unavailable (metadata history only).",
                        )
                    }
                },
            )
        }
    }

    fun preparePortableEncryptedBackup(
        receiptsDir: File,
        walletBundleFile: File,
    ) {
        val prefs = state.value.prefs
        if (!prefs.isRecoveryReady) {
            state.update { it.copy(errorMessage = "Finish backup setup (recovery passphrase) first.") }
            return
        }
        scope.launch {
            state.update { it.copy(overallStatus = BackupStepStatus.ENCRYPTING.label, errorMessage = null) }
            securityRepo.buildBackupBundle(false, todayProvider()).fold(
                onSuccess = { b ->
                    when (
                        val res =
                            withContext(Dispatchers.Default) {
                                PortableBackupWriter.buildPortableArchive(
                                    b.jsonPayload,
                                    b.dbRevision,
                                    prefs,
                                    state.value.includeWallet,
                                    receiptsDir,
                                    walletBundleFile,
                                )
                            }
                    ) {
                        is PortableBuildResult.SetupRequired -> state.update { it.copy(errorMessage = res.reason) }
                        is PortableBuildResult.Ready -> {
                            securityRepo.recordBackupSnapshot(
                                DomainBackupSnapshot(
                                    UUID.randomUUID().toString(),
                                    "folder",
                                    "Portable SDAR v2 archive",
                                    true,
                                    res.includesWallet,
                                    res.manifestSha256,
                                    b.schemaVersion,
                                    res.dbRevision,
                                    "verified",
                                    res.statusNote,
                                    nowProvider(),
                                ),
                            )
                            state.update {
                                it.copy(
                                    pendingPortableBytes = res.archiveBytes,
                                    pendingPortableName = "subdebt-portable-${todayProvider()}.sdbk",
                                    overallStatus =
                                        res.statusNote ?: BackupStepStatus.RECOVERABLE.label,
                                    errorMessage = null,
                                )
                            }
                            onRefreshAll()
                        }
                    }
                },
                onFailure = { err -> state.update { it.copy(errorMessage = err.message ?: "Could not assemble backup.") } },
            )
        }
    }

    fun convertLegacySdabToPortable() {
        val bytes = state.value.legacySdabBytes ?: return
        val setup =
            state.value.prefs.toRecoverySetup()
                ?: run {
                    state.update { it.copy(errorMessage = "Finish backup setup before converting.") }
                    return
                }
        runCatching { PortableBackupWriter.convertLegacySdabToPortable(bytes, setup) }.fold(
            onSuccess = { converted ->
                state.update {
                    it.copy(
                        pendingPortableBytes = converted,
                        pendingPortableName = "subdebt-converted-${todayProvider()}.sdbk",
                        legacySdabBytes = null,
                        overallStatus = "Converted copy ready to save. Original file left untouched.",
                    )
                }
            },
            onFailure = { err ->
                state.update {
                    it.copy(
                        errorMessage =
                            err.message ?: "Device key unavailable; cannot convert on this phone.",
                    )
                }
            },
        )
    }

    fun consumePendingPortableBytes() {
        state.update { it.copy(pendingPortableBytes = null) }
    }

    fun stageRestoreArchiveBytes(bytes: ByteArray) {
        when {
            PortableRecoveryArchive.isSdarV2Archive(bytes) ->
                state.update {
                    it.copy(
                        restoreCandidateBytes = bytes,
                        restoreCandidateFormat = "SDAR_V2",
                        needsRestorePassphrase = true,
                        legacySdabBytes = null,
                        restorePreview = null,
                        restoreRawJson = null,
                        errorMessage = null,
                    )
                }
            BackupKeyEnvelope.isPortablePassphraseArchive(bytes) ->
                state.update {
                    it.copy(
                        restoreCandidateBytes = bytes,
                        restoreCandidateFormat = "SDBK_V1",
                        needsRestorePassphrase = true,
                        legacySdabBytes = null,
                        restorePreview = null,
                        restoreRawJson = null,
                        errorMessage = null,
                    )
                }
            BackupKeyEnvelope.isDeviceBoundAutoArchive(bytes) -> {
                val decoded = runCatching { BackupKeyEnvelope.decryptUnattended(bytes).toString(Charsets.UTF_8) }
                decoded.fold(
                    onSuccess = { json ->
                        state.update {
                            it.copy(
                                legacySdabBytes = bytes,
                                overallStatus = "Legacy device-only SDAB detected. You can restore or convert it on this phone.",
                            )
                        }
                        previewRestoreJson(json, null)
                    },
                    onFailure = {
                        state.update {
                            it.copy(
                                errorMessage =
                                    "Legacy SDAB backup only opens on the original installation. " +
                                        "Pick a portable SDAR/SDBK archive instead.",
                            )
                        }
                    },
                )
            }
            else -> {
                val asText = runCatching { bytes.toString(Charsets.UTF_8) }.getOrDefault("")
                if (asText.trimStart().startsWith("{")) {
                    inspectLegacyJson(asText)
                } else {
                    state.update {
                        it.copy(errorMessage = "Unsupported backup file format.")
                    }
                }
            }
        }
    }

    fun decryptAndPreviewPortable() {
        val bytes = state.value.restoreCandidateBytes ?: return
        val pass = state.value.restorePassphrase
        if (pass.length < 8) {
            state.update { it.copy(errorMessage = "Enter the recovery passphrase (8+ chars).") }
            return
        }
        val decoded =
            runCatching {
                if (state.value.restoreCandidateFormat ==
                    "SDAR_V2"
                ) {
                    PortableRecoveryArchive.decryptWithPassphrase(bytes, pass).toString(Charsets.UTF_8)
                } else {
                    PortableArchiveCrypto.decrypt(bytes, pass).toString(Charsets.UTF_8)
                }
            }
        decoded.fold(
            onSuccess = { json ->
                state.update { it.copy(needsRestorePassphrase = false, restorePassphrase = "") }
                previewRestoreJson(json, pass)
            },
            onFailure = { state.update { it.copy(errorMessage = "Incorrect recovery passphrase or corrupted archive.") } },
        )
    }

    private fun previewRestoreJson(
        json: String,
        unlockedPassphrase: String?,
    ) {
        scope.launch {
            securityRepo.previewNativeBackupBundle(json).fold(
                onSuccess = { prev ->
                    state.update {
                        it.copy(
                            restorePreview = prev,
                            restoreRawJson = json,
                            unlockedRestorePassphrase = unlockedPassphrase,
                            restoreResult = null,
                            errorMessage = null,
                        )
                    }
                },
                onFailure = { err -> state.update { it.copy(errorMessage = err.message ?: "Invalid SubDebt backup archive.") } },
            )
        }
    }

    fun commitPortableRestore(
        mode: String,
        receiptsDir: File,
        walletMediaDir: File,
        snapshotsDir: File? = null,
    ) {
        val raw = state.value.restoreRawJson ?: return
        val pass = state.value.unlockedRestorePassphrase
        scope.launch {
            if (mode == "replace") {
                if (snapshotsDir == null) {
                    state.update { it.copy(errorMessage = "Rollback snapshot unavailable; Replace blocked for safety.") }
                    return@launch
                }
                val pre = securityRepo.buildBackupBundle(false, todayProvider()).getOrNull()
                if (pre == null) {
                    state.update { it.copy(errorMessage = "Could not build rollback snapshot; Replace blocked.") }
                    return@launch
                }
                val snapOk =
                    runCatching {
                        val meta =
                            LocalSnapshotStore.writeEncryptedSnapshot(
                                snapshotsDir,
                                "prerestore-${UUID.randomUUID().toString().take(8)}",
                                pre.jsonPayload.toByteArray(Charsets.UTF_8),
                                pre.dbRevision,
                                nowProvider(),
                            )
                        securityRepo.recordBackupSnapshot(
                            DomainBackupSnapshot(
                                meta.id,
                                "device",
                                "Pre-restore rollback snapshot",
                                false,
                                false,
                                meta.sha256Hex,
                                pre.schemaVersion,
                                meta.dbRevision,
                                "verified",
                                null,
                                meta.createdAtEpochMs,
                            ),
                        )
                    }.isSuccess
                if (!snapOk) {
                    state.update { it.copy(errorMessage = "Failed to save verified rollback snapshot; Replace blocked.") }
                    return@launch
                }
            }
            securityRepo.restoreNativeBackupBundle(raw, mode, nowProvider()).fold(
                onSuccess = { res ->
                    val receiptsRestored = runCatching { PortableRestoreApplier.restoreEmbeddedReceipts(raw, receiptsDir) }.getOrDefault(0)
                    var walletRestored = 0
                    if (pass != null && PortableRestoreApplier.hasPortableWalletBundle(raw)) {
                        runCatching { PortableRestoreApplier.extractPortableWalletBundle(raw, pass) }.getOrNull()?.let { wBundle ->
                            val pair =
                                PortableRestoreApplier.reprotectAndStoreWallet(
                                    bundle = wBundle,
                                    walletMediaDir = walletMediaDir,
                                    upsertItem = { req -> kotlinx.coroutines.runBlocking { securityRepo.upsertWalletItem(req) } },
                                    insertMedia = { rec -> kotlinx.coroutines.runBlocking { securityRepo.addWalletMedia(rec) } },
                                )
                            walletRestored = pair.first
                        }
                    }
                    state.update {
                        it.copy(
                            restoreResult = res,
                            restorePreview = null,
                            restoreRawJson = null,
                            restoreCandidateBytes = null,
                            unlockedRestorePassphrase = null,
                            overallStatus =
                                "Restored (${res.mode}): ${res.insertedRows} rows, " +
                                    "$receiptsRestored receipts, $walletRestored wallet items.",
                            errorMessage = null,
                        )
                    }
                    onDataRestored()
                    onRefreshAll()
                },
                onFailure = { err -> state.update { it.copy(errorMessage = err.message ?: "Restore failed; live data untouched.") } },
            )
        }
    }

    fun clearRestoreDraft() {
        state.update {
            it.copy(
                restoreCandidateBytes = null,
                restoreCandidateFormat = null,
                restorePassphrase = "",
                unlockedRestorePassphrase = null,
                restorePreview = null,
                restoreRawJson = null,
                needsRestorePassphrase = false,
                legacySdabBytes = null,
                restoreResult = null,
            )
        }
    }

    fun inspectLegacyJson(rawJson: String) {
        scope.launch {
            securityRepo.previewLegacyExpo(rawJson).fold(
                onSuccess = { p ->
                    state.update { it.copy(legacyPreview = p, legacyRawJson = rawJson, legacyResult = null, errorMessage = null) }
                },
                onFailure = { err -> state.update { it.copy(errorMessage = err.message ?: "Unsupported or invalid legacy JSON.") } },
            )
        }
    }

    fun commitLegacyMerge() {
        val raw = state.value.legacyRawJson ?: return
        scope.launch {
            securityRepo.importLegacyExpoMerge(raw, nowProvider()).fold(
                onSuccess = { r ->
                    state.update {
                        it.copy(
                            legacyResult = r,
                            legacyPreview = null,
                            legacyRawJson = null,
                            overallStatus = "Imported ${r.importedCount}, skipped ${r.skippedCount}, flagged ${r.flaggedForReviewCount}.",
                        )
                    }
                    onDataRestored()
                },
                onFailure = { err -> state.update { it.copy(errorMessage = err.message ?: "Legacy import failed.") } },
            )
        }
    }
}
