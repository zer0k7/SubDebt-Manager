package com.subdebt.nativeapp.cloud

data class CloudProviderCapability(
    val providerId: String,
    val displayName: String,
    val isConfigured: Boolean,
    val unavailableReason: String? = null,
)

data class CloudRemoteSnapshotMeta(
    val snapshotId: String,
    val fileName: String,
    val revision: Long,
    val uploadedAtEpochMs: Long,
    val byteSize: Long,
)

interface CloudBackupProvider {
    val capability: CloudProviderCapability

    suspend fun uploadEncryptedSnapshot(
        fileName: String,
        encryptedBytes: ByteArray,
        revision: Long,
    ): Result<CloudRemoteSnapshotMeta>

    suspend fun listRemoteSnapshots(): Result<List<CloudRemoteSnapshotMeta>>

    suspend fun downloadSnapshot(snapshotId: String): Result<ByteArray>

    suspend fun deleteRemoteSnapshot(snapshotId: String): Result<Unit>

    suspend fun disconnect(): Result<Unit>
}
