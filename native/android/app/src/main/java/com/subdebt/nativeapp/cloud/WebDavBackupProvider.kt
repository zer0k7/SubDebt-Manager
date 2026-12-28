package com.subdebt.nativeapp.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

class WebDavBackupProvider(
    private val baseUrl: String,
    private val username: String,
    private val secretToken: String,
) : CloudBackupProvider {
    override val capability: CloudProviderCapability =
        CloudProviderCapability(
            providerId = "webdav",
            displayName = "HTTPS WebDAV",
            isConfigured = baseUrl.startsWith("https://") && username.isNotBlank() && secretToken.isNotBlank(),
            unavailableReason = if (!baseUrl.startsWith("https://")) "HTTPS URL required for WebDAV backup." else null,
        )

    override suspend fun uploadEncryptedSnapshot(
        fileName: String,
        encryptedBytes: ByteArray,
        revision: Long,
    ): Result<CloudRemoteSnapshotMeta> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(capability.isConfigured) { capability.unavailableReason ?: "WebDAV not configured." }
                val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val targetUrl = "${baseUrl.trimEnd('/')}/$safeName"
                val conn =
                    (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "PUT"
                        doOutput = true
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("Authorization", basicAuthHeader())
                        setRequestProperty("Content-Type", "application/octet-stream")
                    }
                conn.outputStream.use { it.write(encryptedBytes) }
                val code = conn.responseCode
                conn.disconnect()
                check(code in 200..299) { "WebDAV upload failed with HTTP $code." }
                CloudRemoteSnapshotMeta(safeName, safeName, revision, System.currentTimeMillis(), encryptedBytes.size.toLong())
            }
        }

    override suspend fun listRemoteSnapshots(): Result<List<CloudRemoteSnapshotMeta>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(capability.isConfigured) { "WebDAV not configured." }
                emptyList()
            }
        }

    override suspend fun downloadSnapshot(snapshotId: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(capability.isConfigured) { "WebDAV not configured." }
                val safeName = snapshotId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val conn =
                    (URL("${baseUrl.trimEnd('/')}/$safeName").openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("Authorization", basicAuthHeader())
                    }
                val code = conn.responseCode
                check(code in 200..299) { "WebDAV download failed with HTTP $code." }
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                bytes
            }
        }

    override suspend fun deleteRemoteSnapshot(snapshotId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(capability.isConfigured) { "WebDAV not configured." }
                val safeName = snapshotId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val conn =
                    (URL("${baseUrl.trimEnd('/')}/$safeName").openConnection() as HttpURLConnection).apply {
                        requestMethod = "DELETE"
                        connectTimeout = 15_000
                        setRequestProperty("Authorization", basicAuthHeader())
                    }
                val code = conn.responseCode
                conn.disconnect()
                check(code in 200..299 || code == 404) { "WebDAV delete failed with HTTP $code." }
            }
        }

    override suspend fun disconnect(): Result<Unit> = Result.success(Unit)

    private fun basicAuthHeader(): String =
        "Basic " + Base64.getEncoder().encodeToString("$username:$secretToken".toByteArray(Charsets.UTF_8))
}
