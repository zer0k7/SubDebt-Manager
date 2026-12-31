package com.subdebt.nativeapp.data

import com.subdebt.core.AutoBackupRunRecord
import com.subdebt.core.BackupSnapshotRecord
import com.subdebt.core.CloudSyncStateRecord
import com.subdebt.core.LedgerEngine
import com.subdebt.core.UpsertWalletItemCommand
import com.subdebt.core.WalletMediaRecord
import com.subdebt.core.previewLegacyExpoBackup as corePreviewLegacy

internal class UniFfiSecurityAdapter(
    private val engine: LedgerEngine,
) : SecurityEnginePort {
    override fun upsertWalletItem(request: DomainUpsertWalletItemRequest): DomainWalletItem =
        runCoreSafe {
            engine
                .upsertWalletItem(
                    UpsertWalletItemCommand(
                        request.id,
                        request.category,
                        request.nickname,
                        request.issuer,
                        request.maskedLast4,
                        request.ciphertextB64,
                        request.ivB64,
                        request.keyAlias,
                        request.aadVersion,
                        request.needsLegacyReview,
                        request.timestampEpochMs,
                    ),
                ).toDomain()
        }

    override fun listWalletItems(
        search: String?,
        category: String?,
        includeArchived: Boolean,
    ): List<DomainWalletItem> =
        runCoreSafe {
            engine.listWalletItems(search, category, includeArchived).map { it.toDomain() }
        }

    override fun setWalletItemArchived(
        id: String,
        archived: Boolean,
        ts: Long,
    ) = runCoreSafe {
        engine.setWalletItemArchived(id, archived, ts)
    }

    override fun deleteWalletItem(id: String) =
        runCoreSafe {
            engine.deleteWalletItem(id)
        }

    override fun addWalletMedia(record: DomainWalletMedia) =
        runCoreSafe {
            engine.addWalletMedia(
                WalletMediaRecord(
                    record.id,
                    record.walletItemId,
                    record.slot,
                    record.relativePath,
                    record.ivB64,
                    record.keyAlias,
                    record.mimeType,
                    record.byteSize.coerceAtLeast(0).toULong(),
                    record.createdAtEpochMs,
                ),
            )
        }

    override fun listWalletMedia(walletItemId: String): List<DomainWalletMedia> =
        runCoreSafe {
            engine.listWalletMedia(walletItemId).map {
                DomainWalletMedia(
                    it.id,
                    it.walletItemId,
                    it.slot,
                    it.relativePath,
                    it.ivB64,
                    it.keyAlias,
                    it.mimeType,
                    it.byteSize.toLong(),
                    it.createdAtEpochMs,
                )
            }
        }

    override fun buildBackupBundle(
        includesWallet: Boolean,
        todayDate: String,
    ): DomainBackupBundle =
        runCoreSafe {
            engine.buildBackupBundle(includesWallet, todayDate).let {
                DomainBackupBundle(it.jsonPayload, it.manifestSha256, it.schemaVersion, it.dbRevision.toLong(), it.recordCount.toInt())
            }
        }

    override fun recordBackupSnapshot(record: DomainBackupSnapshot) =
        runCoreSafe {
            engine.recordBackupSnapshot(
                BackupSnapshotRecord(
                    record.id,
                    record.targetKind,
                    record.destinationLabel,
                    record.isPortable,
                    record.includesWallet,
                    record.manifestSha256,
                    record.schemaVersion,
                    record.dbRevision.coerceAtLeast(0).toULong(),
                    record.status,
                    record.errorMessage,
                    record.createdAtEpochMs,
                ),
            )
        }

    override fun listBackupSnapshots(): List<DomainBackupSnapshot> =
        runCoreSafe {
            engine.listBackupSnapshots().map {
                DomainBackupSnapshot(
                    it.id,
                    it.targetKind,
                    it.destinationLabel,
                    it.isPortable,
                    it.includesWallet,
                    it.manifestSha256,
                    it.schemaVersion,
                    it.dbRevision.toLong(),
                    it.status,
                    it.errorMessage,
                    it.createdAtEpochMs,
                )
            }
        }

    override fun upsertCloudSyncState(record: DomainCloudSyncState) =
        runCoreSafe {
            engine.upsertCloudSyncState(
                CloudSyncStateRecord(
                    record.providerId,
                    record.remoteSnapshotId,
                    record.remoteRevision?.coerceAtLeast(0)?.toULong(),
                    record.lastUploadedAtEpochMs,
                    record.lastStatus,
                    record.lastError,
                ),
            )
        }

    override fun listCloudSyncStates(): List<DomainCloudSyncState> =
        runCoreSafe {
            engine.listCloudSyncStates().map {
                DomainCloudSyncState(
                    it.providerId,
                    it.remoteSnapshotId,
                    it.remoteRevision?.toLong(),
                    it.lastUploadedAtEpochMs,
                    it.lastStatus,
                    it.lastError,
                )
            }
        }

    override fun previewLegacyExpoBackup(rawJson: String): DomainLegacyImportPreview =
        runCoreSafe {
            corePreviewLegacy(rawJson).let {
                DomainLegacyImportPreview(
                    it.sourceVersion,
                    it.sourceSchemaVersion,
                    it.subscriptionsCount.toInt(),
                    it.debtsCount.toInt(),
                    it.creditsCount.toInt(),
                    it.embeddedPaymentsCount.toInt(),
                    it.expensesCount.toInt(),
                    it.incomesCount.toInt(),
                    it.accountsCount.toInt(),
                    it.passbookCount.toInt(),
                    it.walletItemsCount.toInt(),
                    it.customCategoriesCount.toInt(),
                    it.warnings,
                    it.hasPlaintextWallet,
                )
            }
        }

    override fun importLegacyExpoMerge(
        rawJson: String,
        ts: Long,
    ): DomainLegacyImportResult =
        runCoreSafe {
            engine.importLegacyExpoMerge(rawJson, ts).let {
                DomainLegacyImportResult(
                    it.importedCount.toInt(),
                    it.skippedCount.toInt(),
                    it.flaggedForReviewCount.toInt(),
                    it.unreadableWalletCount.toInt(),
                    it.warnings,
                )
            }
        }

    override fun restoreExpo(
        rawJson: String,
        ts: Long,
        replace: Boolean,
        revision: Long,
        media: String,
    ): DomainLegacyImportResult =
        runCoreSafe {
            engine.restoreExpo(rawJson, ts, replace, revision.toULong(), media).let {
                DomainLegacyImportResult(
                    it.importedCount.toInt(),
                    it.skippedCount.toInt(),
                    it.flaggedForReviewCount.toInt(),
                    it.unreadableWalletCount.toInt(),
                    it.warnings,
                    it.installedFiles,
                )
            }
        }

    override fun previewNativeBackupBundle(rawJson: String): DomainNativeBackupPreview =
        runCoreSafe {
            engine.previewNativeBackupBundle(rawJson).let {
                DomainNativeBackupPreview(
                    it.format,
                    it.schemaVersion,
                    it.dbRevision.toLong(),
                    it.includesWallet,
                    it.hasFullTables,
                    it.peopleCount.toInt(),
                    it.accountsCount.toInt(),
                    it.eventsCount.toInt(),
                    it.plansCount.toInt(),
                    it.walletItemsCount.toInt(),
                    it.receiptsCount.toInt(),
                    it.operationsCount.toInt(),
                    it.conflictCount.toInt(),
                    it.warnings,
                )
            }
        }

    override fun restoreNativeBackupBundle(
        rawJson: String,
        mode: String,
        ts: Long,
    ): DomainNativeRestoreResult =
        runCoreSafe {
            engine.restoreNativeBackupBundle(rawJson, mode, ts).let {
                DomainNativeRestoreResult(
                    it.mode,
                    it.insertedRows.toInt(),
                    it.skippedRows.toInt(),
                    it.replacedTables.toInt(),
                    it.restoredRevision.toLong(),
                    it.warnings,
                )
            }
        }

    override fun recordAutoBackupRun(record: DomainAutoBackupRun) =
        runCoreSafe {
            engine.recordAutoBackupRun(
                AutoBackupRunRecord(
                    record.id,
                    record.destinationKind,
                    record.destinationId,
                    record.scheduleDay,
                    record.scheduleGeneration,
                    record.isManual,
                    record.fileName,
                    record.docUriHash,
                    record.remoteOrDocRef,
                    record.manifestSha256,
                    record.archiveFormat,
                    record.protectionVersion,
                    record.includesWallet,
                    record.walletBundleRev,
                    record.receiptRev,
                    record.dbRevision.coerceAtLeast(0).toULong(),
                    record.byteSize.coerceAtLeast(0).toULong(),
                    record.status,
                    record.createdAtEpochMs,
                    record.updatedAtEpochMs,
                ),
            )
        }

    override fun listAutoBackupRuns(destinationKind: String): List<DomainAutoBackupRun> =
        runCoreSafe {
            engine.listAutoBackupRuns(destinationKind).map { it.toDomain() }
        }

    override fun listAutoBackupRunsForDestination(destinationId: String): List<DomainAutoBackupRun> =
        runCoreSafe {
            engine.listAutoBackupRunsForDestination(destinationId).map { it.toDomain() }
        }

    override fun markInterruptedAutoBackupRuns(olderThanEpochMs: Long): Int =
        runCoreSafe {
            engine.markInterruptedAutoBackupRuns(olderThanEpochMs).toInt()
        }

    override fun markAutoBackupPruned(id: String) =
        runCoreSafe {
            engine.markAutoBackupPruned(id)
        }
}

private fun AutoBackupRunRecord.toDomain(): DomainAutoBackupRun =
    DomainAutoBackupRun(
        id,
        destinationKind,
        destinationId,
        scheduleDay,
        scheduleGeneration,
        isManual,
        fileName,
        docUriHash,
        remoteOrDocRef,
        manifestSha256,
        archiveFormat,
        protectionVersion,
        includesWallet,
        walletBundleRev,
        receiptRev,
        dbRevision.toLong(),
        byteSize.toLong(),
        status,
        createdAtEpochMs,
        updatedAtEpochMs,
    )

private fun com.subdebt.core.WalletItemRecord.toDomain(): DomainWalletItem =
    DomainWalletItem(
        id,
        category,
        nickname,
        issuer,
        maskedLast4,
        ciphertextB64,
        ivB64,
        keyAlias,
        aadVersion,
        isArchived,
        needsLegacyReview,
        createdAtEpochMs,
        updatedAtEpochMs,
    )
