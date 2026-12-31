package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.backup.PortableWalletBundle
import com.subdebt.nativeapp.backup.PortableWalletBundleCodec
import com.subdebt.nativeapp.backup.PortableWalletEntry
import com.subdebt.nativeapp.backup.PortableWalletMediaEntry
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
import com.subdebt.nativeapp.security.WalletKeyUnavailableException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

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
    val revealedItemId: String? = null,
    val revealedPlaintext: String? = null,
    val revealedMediaBytes: Map<String, ByteArray> = emptyMap(),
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
    val cloudCapabilities = CloudProviderRegistry().listCapabilities()
    val backup = BackupController(securityRepo, backupPrefsStore, lockManager, scope, todayProvider, nowProvider, onDataRestored)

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
        _state.update {
            it.copy(
                showWalletSheet = open,
                revealedItemId = null,
                revealedPlaintext = null,
                revealedMediaBytes = emptyMap(),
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

    fun closeReminderComposer() {
        _state.update { it.copy(showReminderComposer = false) }
    }

    fun updateComposerDraft(text: String) {
        _state.update { it.copy(composerDraftText = text) }
    }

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
        _state.update { it.copy(revealedItemId = null, revealedPlaintext = null, revealedMediaBytes = emptyMap()) }
    }

    fun refreshWallet(search: String = _state.value.walletSearch) {
        scope.launch {
            securityRepo.listWalletItems(search.takeIf { it.isNotBlank() }, null, false).fold(
                onSuccess = { list ->
                    _state.update { it.copy(walletSearch = search, walletItems = list, walletError = null) }
                    val mediaMap = mutableMapOf<String, List<DomainWalletMedia>>()
                    list.forEach { item ->
                        securityRepo.listWalletMedia(item.id).onSuccess { mediaMap[item.id] = it }
                    }
                    _state.update { it.copy(walletMediaByItem = mediaMap) }
                },
                onFailure = { err -> _state.update { it.copy(walletError = err.message ?: "Could not load wallet.") } },
            )
        }
    }

    fun addWalletCard(
        nickname: String,
        issuer: String?,
        maskedLast4: String?,
        category: String,
        secretNote: String,
    ) {
        scope.launch {
            runCatching {
                val id = UUID.randomUUID().toString()
                val sealed = WalletCryptoStore.seal(secretNote.toByteArray(Charsets.UTF_8), "wallet:$id")
                securityRepo
                    .upsertWalletItem(
                        DomainUpsertWalletItemRequest(
                            id = id,
                            category = category,
                            nickname = nickname,
                            issuer = issuer?.takeIf { it.isNotBlank() },
                            maskedLast4 = maskedLast4?.takeLast(4)?.takeIf { it.isNotBlank() },
                            ciphertextB64 = sealed.ciphertextB64,
                            ivB64 = sealed.ivB64,
                            keyAlias = sealed.keyAlias,
                            aadVersion = sealed.aadVersion.toLong(),
                            timestampEpochMs = nowProvider(),
                        ),
                    ).getOrThrow()
            }.onSuccess {
                backupPrefsStore?.markWalletLocallyModified(nowProvider())
                refreshWallet()
            }.onFailure { err -> _state.update { it.copy(walletError = err.message ?: "Could not save encrypted item.") } }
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
                require(rawBytes.isNotEmpty() && rawBytes.size <= MAX_WALLET_MEDIA_BYTES) { "Image exceeds 10 MB safe limit." }
                mediaDir.mkdirs()
                val mediaId = UUID.randomUUID().toString()
                val sealed = WalletCryptoStore.seal(rawBytes, "wallet_media:$walletItemId:$slot", WalletCryptoStore.KEY_ALIAS_MEDIA)
                val relName = "$mediaId.enc"
                File(mediaDir, relName).writeText(sealed.ciphertextB64, Charsets.UTF_8)
                securityRepo
                    .addWalletMedia(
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
                        ),
                    ).getOrThrow()
            }.onSuccess {
                backupPrefsStore?.markWalletLocallyModified(nowProvider())
                refreshWallet()
            }.onFailure { err -> _state.update { it.copy(walletError = err.message ?: "Could not attach encrypted photo.") } }
        }
    }

    fun revealWalletItem(
        item: DomainWalletItem,
        mediaDir: File? = null,
    ) {
        try {
            val plain =
                WalletCryptoStore
                    .open(
                        SealedSecretEnvelope(item.ciphertextB64, item.ivB64, item.keyAlias, item.aadVersion.toInt()),
                        "wallet:${item.id}",
                    ).toString(Charsets.UTF_8)
            val decodedMedia = mutableMapOf<String, ByteArray>()
            if (mediaDir != null) {
                _state.value.walletMediaByItem[item.id].orEmpty().forEach { rec ->
                    val file = File(mediaDir, rec.relativePath)
                    if (file.exists()) {
                        runCatching {
                            val ctB64 = file.readText(Charsets.UTF_8)
                            WalletCryptoStore.open(
                                SealedSecretEnvelope(ctB64, rec.ivB64, rec.keyAlias, 1),
                                "wallet_media:${item.id}:${rec.slot}",
                            )
                        }.onSuccess { decodedMedia[rec.id] = it }
                    }
                }
            }
            _state.update {
                it.copy(
                    revealedItemId = item.id,
                    revealedPlaintext = plain,
                    revealedMediaBytes = decodedMedia,
                    walletError = null,
                )
            }
        } catch (ex: WalletKeyUnavailableException) {
            _state.update {
                it.copy(
                    revealedItemId = null,
                    revealedPlaintext = null,
                    revealedMediaBytes = emptyMap(),
                    walletError = ex.message,
                )
            }
        }
    }

    fun refreshPortableWalletBundle(
        mediaDir: File,
        outputFile: File,
    ) {
        if (lockManager.state.value.isLocked) {
            _state.update { it.copy(walletError = "Unlock SubDebt before refreshing wallet backup bundle.") }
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
                val items = securityRepo.listWalletItems(null, null, true).getOrThrow()
                val portableItems =
                    items.map { item ->
                        val plain =
                            WalletCryptoStore
                                .open(
                                    SealedSecretEnvelope(item.ciphertextB64, item.ivB64, item.keyAlias, item.aadVersion.toInt()),
                                    "wallet:${item.id}",
                                ).toString(Charsets.UTF_8)
                        PortableWalletEntry(
                            item.id,
                            item.category,
                            item.nickname,
                            item.issuer,
                            item.maskedLast4,
                            plain,
                            item.isArchived,
                            item.needsLegacyReview,
                            item.createdAtEpochMs,
                            item.updatedAtEpochMs,
                        )
                    }
                val portableMedia = mutableListOf<PortableWalletMediaEntry>()
                items.forEach { item ->
                    securityRepo.listWalletMedia(item.id).getOrDefault(emptyList()).forEach { rec ->
                        val f = File(mediaDir, rec.relativePath)
                        if (f.exists()) {
                            val raw =
                                WalletCryptoStore.open(
                                    SealedSecretEnvelope(f.readText(Charsets.UTF_8), rec.ivB64, rec.keyAlias, 1),
                                    "wallet_media:${item.id}:${rec.slot}",
                                )
                            portableMedia += PortableWalletMediaEntry(rec.id, item.id, rec.slot, rec.mimeType, raw, rec.createdAtEpochMs)
                        }
                    }
                }
                val now = nowProvider()
                val sealedB64 = PortableWalletBundleCodec.sealBundle(PortableWalletBundle(portableItems, portableMedia, now), setup)
                outputFile.parentFile?.mkdirs()
                outputFile.writeText(sealedB64, Charsets.UTF_8)
                backupPrefsStore?.recordWalletBundlePrepared(portableItems.size, now)
            }.onFailure { err ->
                _state.update { it.copy(walletError = err.message ?: "Could not prepare wallet backup bundle.") }
            }
        }
    }

    fun deleteWalletItem(id: String) {
        scope.launch {
            securityRepo.deleteWalletItem(id).onSuccess {
                backupPrefsStore?.markWalletLocallyModified(nowProvider())
                clearReveals()
                refreshWallet()
            }
        }
    }

    companion object {
        private const val MAX_WALLET_MEDIA_BYTES = 10 * 1024 * 1024
    }
}
