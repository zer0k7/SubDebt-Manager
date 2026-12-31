package com.subdebt.nativeapp.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SecurityRepository(
    private val portFactory: () -> SecurityEnginePort,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun upsertWalletItem(req: DomainUpsertWalletItemRequest): Result<DomainWalletItem> =
        withContext(ioDispatcher) {
            runCatching { portFactory().upsertWalletItem(req) }
        }

    suspend fun listWalletItems(
        search: String? = null,
        category: String? = null,
        includeArchived: Boolean = false,
    ): Result<List<DomainWalletItem>> =
        withContext(ioDispatcher) {
            runCatching { portFactory().listWalletItems(search, category, includeArchived) }
        }

    suspend fun setWalletArchived(
        id: String,
        archived: Boolean,
        ts: Long,
    ): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().setWalletItemArchived(id, archived, ts) }
        }

    suspend fun deleteWalletItem(id: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().deleteWalletItem(id) }
        }

    suspend fun addWalletMedia(rec: DomainWalletMedia): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().addWalletMedia(rec) }
        }

    suspend fun listWalletMedia(walletItemId: String): Result<List<DomainWalletMedia>> =
        withContext(ioDispatcher) {
            runCatching { portFactory().listWalletMedia(walletItemId) }
        }

    suspend fun buildBackupBundle(
        includesWallet: Boolean,
        todayDate: String,
    ): Result<DomainBackupBundle> =
        withContext(ioDispatcher) {
            runCatching { portFactory().buildBackupBundle(includesWallet, todayDate) }
        }

    suspend fun recordBackupSnapshot(rec: DomainBackupSnapshot): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().recordBackupSnapshot(rec) }
        }

    suspend fun listBackupSnapshots(): Result<List<DomainBackupSnapshot>> =
        withContext(ioDispatcher) {
            runCatching { portFactory().listBackupSnapshots() }
        }

    suspend fun upsertCloudSyncState(rec: DomainCloudSyncState): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().upsertCloudSyncState(rec) }
        }

    suspend fun listCloudSyncStates(): Result<List<DomainCloudSyncState>> =
        withContext(ioDispatcher) {
            runCatching { portFactory().listCloudSyncStates() }
        }

    suspend fun restoreExpo(
        rawJson: String,
        ts: Long,
        replace: Boolean,
        revision: Long,
        media: String,
    ): DomainLegacyImportResult =
        withContext(ioDispatcher) {
            portFactory().restoreExpo(rawJson, ts, replace, revision, media)
        }

    suspend fun previewLegacyExpo(rawJson: String): Result<DomainLegacyImportPreview> =
        withContext(ioDispatcher) {
            runCatching { portFactory().previewLegacyExpoBackup(rawJson) }
        }

    suspend fun importLegacyExpoMerge(
        rawJson: String,
        ts: Long,
    ): Result<DomainLegacyImportResult> =
        withContext(ioDispatcher) {
            runCatching { portFactory().importLegacyExpoMerge(rawJson, ts) }
        }

    suspend fun previewNativeBackupBundle(rawJson: String): Result<DomainNativeBackupPreview> =
        withContext(ioDispatcher) {
            runCatching { portFactory().previewNativeBackupBundle(rawJson) }
        }

    suspend fun restoreNativeBackupBundle(
        rawJson: String,
        mode: String,
        ts: Long,
    ): Result<DomainNativeRestoreResult> =
        withContext(ioDispatcher) {
            runCatching { portFactory().restoreNativeBackupBundle(rawJson, mode, ts) }
        }

    suspend fun recordAutoBackupRun(rec: DomainAutoBackupRun): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().recordAutoBackupRun(rec) }
        }

    suspend fun listAutoBackupRuns(destinationKind: String): Result<List<DomainAutoBackupRun>> =
        withContext(ioDispatcher) {
            runCatching { portFactory().listAutoBackupRuns(destinationKind) }
        }

    suspend fun listAutoBackupRunsForDestination(destinationId: String): Result<List<DomainAutoBackupRun>> =
        withContext(ioDispatcher) {
            runCatching { portFactory().listAutoBackupRunsForDestination(destinationId) }
        }

    suspend fun markInterruptedAutoBackupRuns(olderThanEpochMs: Long): Result<Int> =
        withContext(ioDispatcher) {
            runCatching { portFactory().markInterruptedAutoBackupRuns(olderThanEpochMs) }
        }

    suspend fun markAutoBackupPruned(id: String): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching { portFactory().markAutoBackupPruned(id) }
        }
}
