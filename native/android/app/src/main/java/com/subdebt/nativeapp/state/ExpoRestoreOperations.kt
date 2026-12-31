package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.backup.ExpoMedia
import com.subdebt.nativeapp.backup.ExpoVault
import com.subdebt.nativeapp.backup.LocalSnapshotStore
import com.subdebt.nativeapp.data.DomainBackupSnapshot
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.security.AppLockManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal class ExpoRestoreOperations(
    private val repo: SecurityRepository,
    private val lock: AppLockManager,
    private val state: MutableStateFlow<BackupCenterState>,
    private val scope: CoroutineScope,
    private val today: () -> String,
    private val now: () -> Long,
    private val restored: () -> Unit,
    private val refresh: () -> Unit,
) {
    private var candidate: String? = null
    private var preview: Job? = null

    fun clear() {
        candidate = null
        preview?.cancel()
    }

    fun stage(
        bytes: ByteArray,
        password: String? = null,
    ) {
        if (state.value.importingExpo) return
        clear()
        state.update { it.copy(legacyPreview = null, legacyResult = null, errorMessage = null, overallStatus = null) }
        preview =
            scope.launch {
                try {
                    val raw =
                        withContext(Dispatchers.Default) {
                            val text = ExpoVault.text(bytes)
                            require(text.startsWith("{")) { "Select an original SubDebt JSON export or encrypted vault." }
                            val obj = JSONObject(text)
                            if (obj.optString("type") == ExpoVault.TYPE) {
                                if (password == null) null else ExpoVault.decrypt(obj, password)
                            } else {
                                text
                            }
                        }
                    if (raw == null) {
                        state.update {
                            it.copy(
                                restoreCandidateBytes = bytes,
                                restoreCandidateFormat = ExpoVault.TYPE,
                                needsRestorePassphrase = true,
                            )
                        }
                        return@launch
                    }
                    val summary = repo.previewLegacyExpo(raw).getOrThrow()
                    candidate = raw
                    state.update {
                        it.copy(
                            legacyPreview =
                                summary.copy(
                                    warnings =
                                        summary.warnings +
                                            "UTC times use ${java.util.TimeZone.getDefault().id}. Date-only entries keep their day.",
                                ),
                            needsRestorePassphrase = false,
                            restorePassphrase = "",
                            restoreCandidateBytes = null,
                            restoreCandidateFormat = null,
                        )
                    }
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    val message =
                        when (error) {
                            is java.security.GeneralSecurityException -> "Check the original password and vault integrity."
                            is org.json.JSONException, is IllegalArgumentException -> "Invalid JSON or vault format."
                            else -> "Cannot preview this file. ${error.message.orEmpty().take(180)}"
                        }
                    state.update { it.copy(errorMessage = message, restorePassphrase = "") }
                }
            }
    }

    fun commit(
        replace: Boolean,
        snapshots: File,
        receipts: File,
        wallet: File,
    ) {
        val raw = candidate ?: return
        val before = state.value
        if (before.importingExpo || before.legacyPreview == null) return
        if (!state.compareAndSet(
                before,
                before.copy(importingExpo=true, errorMessage=null, overallStatus="Checking safety snapshot…"),
            )
        ) {
            return
        }
        scope.launch {
            withContext(NonCancellable) {
                val media = ExpoMedia(receipts, wallet)
                val result =
                    runCatching {
                        withContext(Dispatchers.IO) {
                            check(!lock.state.value.isLocked) { "Unlock SubDebt before importing." }
                            val generation = lock.state.value.sessionGeneration
                            val revision = snapshot(snapshots)
                            val manifest = media.prepare(JSONObject(raw))
                            check(
                                !lock.state.value.isLocked && generation == lock.state.value.sessionGeneration,
                            ) { "Unlock again to confirm this import." }
                            repo.restoreExpo(raw, now(), replace, revision, manifest)
                        }
                    }
                val warnings = media.finish(result.getOrNull()?.installedFiles.orEmpty())
                result.fold(onSuccess = { r ->
                    candidate = null
                    state.update {
                        it.copy(
                            importingExpo = false,
                            legacyPreview = null,
                            legacyResult = r.copy(warnings = r.warnings + warnings),
                            overallStatus = "Imported ${r.importedCount} · Skipped ${r.skippedCount} · Review ${r.flaggedForReviewCount}",
                        )
                    }
                    restored()
                }, onFailure = { error ->
                    state.update {
                        it.copy(
                            importingExpo = false,
                            overallStatus = null,
                            errorMessage = "Import stopped. Existing ledger retained. ${error.message.orEmpty().take(180)}",
                        )
                    }
                })
                refresh()
            }
        }
    }

    private suspend fun snapshot(dir: File): Long {
        val pre = repo.buildBackupBundle(false, today()).getOrThrow()
        val bytes = pre.jsonPayload.toByteArray()
        require(bytes.size <= ExpoVault.MAX_BYTES) { "Safety snapshot exceeds the restore limit." }
        val meta = LocalSnapshotStore.writeEncryptedSnapshot(dir, "pre-expo-${UUID.randomUUID()}", bytes, pre.dbRevision, now())
        val read = LocalSnapshotStore.readEncryptedSnapshot(dir, meta.id, meta.sha256Hex)
        check(read.contentEquals(bytes)) { "Safety snapshot verification failed." }
        repo.previewNativeBackupBundle(read.decodeToString()).getOrThrow()
        repo
            .recordBackupSnapshot(
                DomainBackupSnapshot(
                    meta.id,
                    "device",
                    "Before Expo import",
                    false,
                    false,
                    meta.sha256Hex,
                    pre.schemaVersion,
                    meta.dbRevision,
                    "verified",
                    null,
                    meta.createdAtEpochMs,
                ),
            ).getOrThrow()
        return pre.dbRevision
    }
}
