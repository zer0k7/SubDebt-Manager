package com.subdebt.nativeapp.data

data class DomainWalletItem(
    val id: String,
    val category: String,
    val nickname: String,
    val issuer: String?,
    val maskedLast4: String?,
    val ciphertextB64: String,
    val ivB64: String,
    val keyAlias: String,
    val aadVersion: Long,
    val isArchived: Boolean,
    val needsLegacyReview: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

data class DomainUpsertWalletItemRequest(
    val id: String? = null,
    val category: String,
    val nickname: String,
    val issuer: String?,
    val maskedLast4: String?,
    val ciphertextB64: String,
    val ivB64: String,
    val keyAlias: String,
    val aadVersion: Long = 1L,
    val needsLegacyReview: Boolean = false,
    val timestampEpochMs: Long,
)

data class DomainWalletMedia(
    val id: String,
    val walletItemId: String,
    val slot: String,
    val relativePath: String,
    val ivB64: String,
    val keyAlias: String,
    val mimeType: String,
    val byteSize: Long,
    val createdAtEpochMs: Long,
)

data class DomainBackupSnapshot(
    val id: String,
    val targetKind: String,
    val destinationLabel: String,
    val isPortable: Boolean,
    val includesWallet: Boolean,
    val manifestSha256: String,
    val schemaVersion: Long,
    val dbRevision: Long,
    val status: String,
    val errorMessage: String?,
    val createdAtEpochMs: Long,
)

data class DomainCloudSyncState(
    val providerId: String,
    val remoteSnapshotId: String?,
    val remoteRevision: Long?,
    val lastUploadedAtEpochMs: Long?,
    val lastStatus: String,
    val lastError: String?,
)

data class DomainBackupBundle(
    val jsonPayload: String,
    val manifestSha256: String,
    val schemaVersion: Long,
    val dbRevision: Long,
    val recordCount: Int,
)

data class DomainLegacyImportPreview(
    val sourceVersion: String,
    val sourceSchemaVersion: Long,
    val subscriptionsCount: Int,
    val debtsCount: Int,
    val creditsCount: Int,
    val embeddedPaymentsCount: Int,
    val expensesCount: Int,
    val incomesCount: Int,
    val accountsCount: Int,
    val passbookCount: Int,
    val walletItemsCount: Int,
    val customCategoriesCount: Int,
    val warnings: List<String>,
    val hasPlaintextWallet: Boolean,
)

data class DomainLegacyImportResult(
    val importedCount: Int,
    val skippedCount: Int,
    val flaggedForReviewCount: Int,
    val unreadableWalletCount: Int,
    val warnings: List<String>,
    val installedFiles: List<String> = emptyList(),
)

data class DomainAutoBackupRun(
    val id: String,
    val destinationKind: String,
    val destinationId: String,
    val scheduleDay: String,
    val scheduleGeneration: Long = 1L,
    val isManual: Boolean = false,
    val fileName: String,
    val docUriHash: String,
    val remoteOrDocRef: String?,
    val manifestSha256: String,
    val archiveFormat: String = "SDAR_V2",
    val protectionVersion: Long = 2L,
    val includesWallet: Boolean = false,
    val walletBundleRev: Long = 0L,
    val receiptRev: Long = 0L,
    val dbRevision: Long,
    val byteSize: Long,
    val status: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long = createdAtEpochMs,
)

data class DomainNativeBackupPreview(
    val format: String,
    val schemaVersion: Long,
    val dbRevision: Long,
    val includesWallet: Boolean,
    val hasFullTables: Boolean,
    val peopleCount: Int,
    val accountsCount: Int,
    val eventsCount: Int,
    val plansCount: Int,
    val walletItemsCount: Int,
    val receiptsCount: Int = 0,
    val operationsCount: Int = 0,
    val conflictCount: Int,
    val warnings: List<String>,
)

data class DomainNativeRestoreResult(
    val mode: String,
    val insertedRows: Int,
    val skippedRows: Int,
    val replacedTables: Int,
    val restoredRevision: Long,
    val warnings: List<String>,
)
