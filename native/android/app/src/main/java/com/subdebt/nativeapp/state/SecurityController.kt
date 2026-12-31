package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.backup.PortableWalletExporter
import com.subdebt.nativeapp.cloud.CloudProviderRegistry
import com.subdebt.nativeapp.data.BackupAndLockPreferences
import com.subdebt.nativeapp.data.BackupPreferencesStore
import com.subdebt.nativeapp.data.DomainUpsertWalletItemRequest
import com.subdebt.nativeapp.data.DomainWalletItem
import com.subdebt.nativeapp.data.DomainWalletMedia
import com.subdebt.nativeapp.data.SecurityRepository
import com.subdebt.nativeapp.security.AppLockManager
import com.subdebt.nativeapp.security.PinHashEnvelope
import com.subdebt.nativeapp.security.PinHasher
import com.subdebt.nativeapp.security.SealedSecretEnvelope
import com.subdebt.nativeapp.security.WalletCryptoStore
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
import java.util.concurrent.atomic.AtomicLong

data class SecurityUiState(
    val showPrivacySheet: Boolean = false,
    val showWalletSheet: Boolean = false,
    val showBackupSheet: Boolean = false,
    val showReminderComposer: Boolean = false,
    val composerDraftText: String = "",
    val pinEnvelope: PinHashEnvelope? = null,
    val walletItems: List<DomainWalletItem> = emptyList(),
    val walletMediaByItem: Map<String, List<DomainWalletMedia>> = emptyMap(),
    val walletSearch: String = "",
    val showArchivedWallet: Boolean = false,
    val revealedItemId: String? = null,
    val revealedPlaintext: String? = null,
    val revealedMediaBytes: Map<String, ByteArray> = emptyMap(),
    val walletRevealing: Boolean = false,
    val walletError: String? = null,
)

class SecurityController(
    private val securityRepo: SecurityRepository,
    val lockManager: AppLockManager,
    private val scope: CoroutineScope,
    todayProvider: () -> String,
    private val nowProvider: () -> Long,
    onDataRestored: () -> Unit,
    private val backupPrefsStore: BackupPreferencesStore? = null,
) {
    private val _state = MutableStateFlow(SecurityUiState())
    val state: StateFlow<SecurityUiState> = _state.asStateFlow()
    private val revealGeneration = AtomicLong(0L)
    val cloudCapabilities = CloudProviderRegistry().listCapabilities()
    val backup =
        BackupController(
            securityRepo,
            backupPrefsStore,
            lockManager,
            scope,
            todayProvider,
            nowProvider,
            onDataRestored,
        )

    fun hydrateBackupAndLockPrefs(prefs: BackupAndLockPreferences) {
        val env = prefs.toPinEnvelope()
        _state.update { it.copy(pinEnvelope = env) }
        if (prefs.isLockEnabled && env != null) {
            lockManager.configure(enabled = true, timeoutSeconds = prefs.lockTimeoutSeconds, lockImmediately = true)
        }
    }

    fun setPrivacySheetOpen(open: Boolean) {
        _state.update { it.copy(showPrivacySheet = open) }
    }

    fun setWalletSheetOpen(open: Boolean) {
        revealGeneration.incrementAndGet()
        _state.update {
            it.copy(
                showWalletSheet = open,
                revealedItemId = null,
                revealedPlaintext = null,
                revealedMediaBytes = emptyMap(),
                walletRevealing = false,
                walletError = null,
            )
        }
        if (open) refreshWallet()
    }

    fun setBackupSheetOpen(open: Boolean) {
        _state.update { it.copy(showBackupSheet = open) }
        if (open) backup.refreshAll() else backup.clearRestoreDraft()
    }

    fun openReminderComposer(
        personOrItem: String,
        formattedRemaining: String,
        directionText: String,
    ) {
        val draft = "Hi $personOrItem, a quick reminder regarding $directionText $formattedRemaining in SubDebt."
        _state.update { it.copy(showReminderComposer = true, composerDraftText = draft) }
    }

    fun closeReminderComposer() = _state.update { it.copy(showReminderComposer = false) }

    fun updateComposerDraft(text: String) = _state.update { it.copy(composerDraftText = text) }

    fun enablePinLock(
        pin: String,
        timeoutSeconds: Int,
    ): Result<Unit> =
        runCatching {
            val envelope = PinHasher.hashPin(pin)
            _state.update { it.copy(pinEnvelope = envelope) }
            lockManager.configure(enabled = true, timeoutSeconds = timeoutSeconds, lockImmediately = false)
            scope.launch { backupPrefsStore?.savePinLock(envelope, timeoutSeconds) }
        }

    fun updateLockTimeout(timeoutSeconds: Int) {
        val env = _state.value.pinEnvelope ?: return
        val safeTimeout = timeoutSeconds.coerceAtLeast(0)
        lockManager.configure(enabled = true, timeoutSeconds = safeTimeout, lockImmediately = false)
        scope.launch { backupPrefsStore?.savePinLock(env, safeTimeout) }
    }

    fun disablePinLock() {
        _state.update { it.copy(pinEnvelope = null) }
        lockManager.configure(enabled = false, timeoutSeconds = 0, lockImmediately = false)
        scope.launch { backupPrefsStore?.clearPinLock() }
    }

    fun tryUnlockWithPin(pin: String): Boolean {
        if (lockManager.isInCooldown()) return false
        val env = _state.value.pinEnvelope ?: return false
        val gen = lockManager.state.value.sessionGeneration
        return if (PinHasher.verifyPin(pin, env)) {
            lockManager.unlockWithGeneration(gen)
        } else {
            lockManager.recordFailedAttempt()
            false
        }
    }

    fun clearReveals() {
        revealGeneration.incrementAndGet()
        _state.update {
            it.copy(
                revealedItemId = null,
                revealedPlaintext = null,
                revealedMediaBytes = emptyMap(),
                walletRevealing = false,
            )
        }
    }

    fun refreshWallet(
        search: String = _state.value.walletSearch,
        includeArchived: Boolean = _state.value.showArchivedWallet,
    ) {
        scope.launch {
            securityRepo.listWalletItems(search.takeIf { it.isNotBlank() }, null, includeArchived).fold(
                onSuccess = { list ->
                    val mediaMap =
                        list.associate { item ->
                            val recs = securityRepo.listWalletMedia(item.id).getOrDefault(emptyList())
                            item.id to PortableWalletExporter.latestMediaBySlot(recs)
                        }
                    _state.update {
                        it.copy(
                            walletSearch = search,
                            showArchivedWallet = includeArchived,
                            walletItems = list,
                            walletMediaByItem = mediaMap,
                            walletError = null,
                        )
                    }
                },
                onFailure = { err ->
                    _state.update { it.copy(walletError = err.message ?: "Could not load wallet.") }
                },
            )
        }
    }

    fun setShowArchivedWallet(show: Boolean) = refreshWallet(_state.value.walletSearch, show)

    fun addWalletCard(
        nickname: String,
        issuer: String?,
        maskedLast4: String?,
        category: String,
        secretNote: String,
    ) = upsertItem(null, nickname, issuer, maskedLast4, category, secretNote, false)

    fun updateWalletItem(
        existing: DomainWalletItem,
        nickname: String,
        issuer: String?,
        maskedLast4: String?,
        category: String,
        newSecretNote: String?,
    ) = upsertItem(existing, nickname, issuer, maskedLast4, category, newSecretNote, existing.needsLegacyReview)

    private fun upsertItem(
        existing: DomainWalletItem?,
        nickname: String,
        issuer: String?,
        maskedLast4: String?,
        category: String,
        secretNote: String?,
        needsLegacyReview: Boolean,
    ) {
        scope.launch {
            runCatching {
                val id = existing?.id ?: UUID.randomUUID().toString()
                val cleanNote = secretNote?.takeIf { it.isNotBlank() }
                val sealed =
                    if (cleanNote != null || existing == null) {
                        val bytes = (cleanNote ?: "").toByteArray(Charsets.UTF_8)
                        withContext(Dispatchers.IO) { WalletCryptoStore.seal(bytes, "wallet:$id") }
                    } else {
                        SealedSecretEnvelope(
                            existing.ciphertextB64,
                            existing.ivB64,
                            existing.keyAlias,
                            existing.aadVersion.toInt(),
                        )
                    }
                val req =
                    DomainUpsertWalletItemRequest(
                        id = id,
                        category = category,
                        nickname = nickname.trim(),
                        issuer = issuer?.trim()?.takeIf { it.isNotBlank() },
                        maskedLast4 = maskedLast4?.filter(Char::isDigit)?.takeLast(4)?.takeIf { it.isNotBlank() },
                        ciphertextB64 = sealed.ciphertextB64,
                        ivB64 = sealed.ivB64,
                        keyAlias = sealed.keyAlias,
                        aadVersion = sealed.aadVersion.toLong(),
                        needsLegacyReview = needsLegacyReview,
                        timestampEpochMs = nowProvider(),
                    )
                securityRepo.upsertWalletItem(req).getOrThrow()
                if (existing != null && cleanNote != null && _state.value.revealedItemId == id) {
                    _state.update { it.copy(revealedPlaintext = cleanNote) }
                }
            }.onSuccess {
                backupPrefsStore?.markWalletLocallyModified(nowProvider())
                refreshWallet()
            }.onFailure { err ->
                _state.update { it.copy(walletError = err.message ?: "Could not save item.") }
            }
        }
    }

    fun setWalletArchived(
        id: String,
        archived: Boolean,
    ) {
        scope.launch {
            securityRepo
                .setWalletArchived(id, archived, nowProvider())
                .onSuccess {
                    if (archived && _state.value.revealedItemId == id) clearReveals()
                    backupPrefsStore?.markWalletLocallyModified(nowProvider())
                    refreshWallet()
                }.onFailure { err ->
                    _state.update { it.copy(walletError = err.message ?: "Could not update archive status.") }
                }
        }
    }

    fun attachWalletMedia(
        walletItemId: String,
        slot: String,
        rawBytes: ByteArray,
        mimeType: String,
        mediaDir: File,
    ) {
        scope.launch {
            runCatching {
                require(rawBytes.isNotEmpty() && rawBytes.size <= MAX_WALLET_MEDIA_BYTES) {
                    "Image exceeds 10 MB safe limit."
                }
                val previousRecords =
                    securityRepo.listWalletMedia(walletItemId).getOrDefault(emptyList()).filter { it.slot == slot }
                val mediaId = UUID.randomUUID().toString()
                val relName = "$mediaId.enc"
                val sealed =
                    withContext(Dispatchers.IO) {
                        mediaDir.mkdirs()
                        val aad = "wallet_media:$walletItemId:$slot"
                        val encrypted = WalletCryptoStore.seal(rawBytes, aad, WalletCryptoStore.KEY_ALIAS_MEDIA)
                        File(mediaDir, relName).writeText(encrypted.ciphertextB64, Charsets.UTF_8)
                        encrypted
                    }
                val record =
                    DomainWalletMedia(
                        mediaId,
                        walletItemId,
                        slot,
                        relName,
                        sealed.ivB64,
                        sealed.keyAlias,
                        mimeType,
                        rawBytes.size.toLong(),
                        nowProvider(),
                    )
                val addResult = securityRepo.addWalletMedia(record)
                if (addResult.isFailure) {
                    withContext(Dispatchers.IO) { PortableWalletExporter.deleteSafeMediaFile(mediaDir, relName) }
                    addResult.getOrThrow()
                }
                withContext(Dispatchers.IO) {
                    previousRecords.forEach { old ->
                        PortableWalletExporter.deleteSafeMediaFile(mediaDir, old.relativePath)
                    }
                }
                record
            }.onSuccess { record ->
                backupPrefsStore?.markWalletLocallyModified(nowProvider())
                if (_state.value.revealedItemId == walletItemId) {
                    val staleIds =
                        _state.value.walletMediaByItem[walletItemId]
                            .orEmpty()
                            .filter { it.slot == slot }
                            .map { it.id }
                            .toSet()
                    _state.update { cur ->
                        val next = cur.revealedMediaBytes.filterKeys { it !in staleIds } + (record.id to rawBytes)
                        cur.copy(revealedMediaBytes = next, walletError = null)
                    }
                }
                refreshWallet()
            }.onFailure { err ->
                _state.update { it.copy(walletError = err.message ?: "Could not attach photo.") }
            }
        }
    }

    fun revealWalletItem(
        item: DomainWalletItem,
        mediaDir: File? = null,
    ) {
        val gen = revealGeneration.incrementAndGet()
        _state.update {
            it.copy(
                revealedItemId = null,
                revealedPlaintext = null,
                revealedMediaBytes = emptyMap(),
                walletRevealing = true,
                walletError = null,
            )
        }
        val mediaRecords = _state.value.walletMediaByItem[item.id].orEmpty()
        scope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    runCatching {
                        val plain = PortableWalletExporter.openItemPlaintext(item)
                        val decodedMedia =
                            if (mediaDir == null) {
                                emptyMap()
                            } else {
                                mediaRecords
                                    .mapNotNull { rec ->
                                        PortableWalletExporter.openMediaBytes(mediaDir, item.id, rec)?.let {
                                            rec.id to it
                                        }
                                    }.toMap()
                            }
                        plain to decodedMedia
                    }
                }
            if (revealGeneration.get() != gen) return@launch
            result.fold(
                onSuccess = { (plain, decodedMedia) ->
                    _state.update {
                        it.copy(
                            revealedItemId = item.id,
                            revealedPlaintext = plain,
                            revealedMediaBytes = decodedMedia,
                            walletRevealing = false,
                            walletError = null,
                        )
                    }
                },
                onFailure = { err ->
                    _state.update {
                        it.copy(
                            revealedItemId = null,
                            revealedPlaintext = null,
                            revealedMediaBytes = emptyMap(),
                            walletRevealing = false,
                            walletError = err.message ?: "Could not unlock this item on this device.",
                        )
                    }
                },
            )
        }
    }

    fun refreshPortableWalletBundle(
        mediaDir: File,
        outputFile: File,
    ) {
        if (lockManager.state.value.isLocked) {
            _state.update { it.copy(walletError = "Unlock SubDebt before refreshing wallet backup copy.") }
            return
        }
        val setup =
            backup.state.value.prefs
                .toRecoverySetup() ?: run {
                _state.update { it.copy(walletError = "Finish backup setup (recovery passphrase) first.") }
                return
            }
        scope.launch {
            runCatching {
                val now = nowProvider()
                val count = PortableWalletExporter.exportBundle(securityRepo, mediaDir, outputFile, setup, now)
                backupPrefsStore?.recordWalletBundlePrepared(count, now)
            }.onFailure { err ->
                _state.update { it.copy(walletError = err.message ?: "Could not prepare wallet backup copy.") }
            }
        }
    }

    fun deleteWalletItem(
        id: String,
        mediaDir: File? = null,
    ) {
        scope.launch {
            val existingMedia =
                securityRepo.listWalletMedia(id).getOrDefault(emptyList()) +
                    _state.value.walletMediaByItem[id].orEmpty()
            val mediaRecords = existingMedia.distinctBy { it.relativePath }
            securityRepo.deleteWalletItem(id).onSuccess {
                if (mediaDir != null && mediaRecords.isNotEmpty()) {
                    withContext(Dispatchers.IO) {
                        mediaRecords.forEach { rec ->
                            PortableWalletExporter.deleteSafeMediaFile(mediaDir, rec.relativePath)
                        }
                    }
                }
                backupPrefsStore?.markWalletLocallyModified(nowProvider())
                if (_state.value.revealedItemId == id) clearReveals()
                refreshWallet()
            }
        }
    }

    companion object {
        private const val MAX_WALLET_MEDIA_BYTES = 10 * 1024 * 1024
    }
}
