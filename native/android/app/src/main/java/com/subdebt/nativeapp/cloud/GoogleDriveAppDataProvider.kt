package com.subdebt.nativeapp.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.Instant

interface DriveHttpTransport {
    fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray? = null,
    ): DriveHttpResponse
}

data class DriveHttpResponse(
    val code: Int,
    val body: ByteArray,
    val headers: Map<String, String> = emptyMap(),
) {
    fun headerIgnoreCase(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

class UrlConnectionDriveTransport : DriveHttpTransport {
    override fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
    ): DriveHttpResponse {
        val conn =
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 20_000
                readTimeout = 60_000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    setFixedLengthStreamingMode(body.size)
                }
            }
        try {
            if (body != null) conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            val respHeaders = mutableMapOf<String, String>()
            conn.headerFields.forEach { (k, v) ->
                if (k != null && v.isNotEmpty()) respHeaders[k] = v.first()
            }
            return DriveHttpResponse(code, bytes, respHeaders)
        } finally {
            conn.disconnect()
        }
    }
}

class GoogleDriveAppDataProvider(
    private val oauthRegistered: Boolean = true,
    private val tokenProvider: suspend () -> String? = { null },
    private val transport: DriveHttpTransport = UrlConnectionDriveTransport(),
    private val resumableThresholdBytes: Int = RESUMABLE_THRESHOLD_BYTES,
    private val chunkSizeBytes: Int = DEFAULT_CHUNK_BYTES,
    private val onDisconnect: suspend () -> Unit = {},
) : CloudBackupProvider {
    override val capability: CloudProviderCapability =
        CloudProviderCapability(
            providerId = "google_drive",
            displayName = "Google Drive (private app storage)",
            isConfigured = oauthRegistered,
            unavailableReason =
                if (!oauthRegistered) {
                    "Connect Google Drive or register this test build's signing fingerprint in Google Cloud."
                } else {
                    null
                },
        )

    override suspend fun uploadEncryptedSnapshot(
        fileName: String,
        encryptedBytes: ByteArray,
        revision: Long,
    ): Result<CloudRemoteSnapshotMeta> =
        uploadWithOperationId(
            fileName = fileName,
            encryptedBytes = encryptedBytes,
            revision = revision,
            operationId = "rev-$revision-${sha256Hex(encryptedBytes).take(12)}",
        )

    suspend fun uploadWithOperationId(
        fileName: String,
        encryptedBytes: ByteArray,
        revision: Long,
        operationId: String,
    ): Result<CloudRemoteSnapshotMeta> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = requireToken()
                findByOperationId(token, operationId)?.let { return@runCatching it }
                val meta =
                    if (encryptedBytes.size >= resumableThresholdBytes) {
                        uploadResumable(token, fileName, encryptedBytes, revision, operationId)
                    } else {
                        uploadMultipart(token, fileName, encryptedBytes, revision, operationId)
                    }
                meta
            }
        }

    private suspend fun uploadMultipart(
        token: String,
        fileName: String,
        encryptedBytes: ByteArray,
        revision: Long,
        operationId: String,
    ): CloudRemoteSnapshotMeta {
        val boundary = "subdebt_${System.nanoTime()}"
        val metadata = buildMetadataJson(fileName, revision, operationId)
        val payload =
            ByteArrayOutputStream()
                .apply {
                    val metaPart = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n"
                    write(metaPart.toByteArray(Charsets.UTF_8))
                    write("--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n".toByteArray(Charsets.UTF_8))
                    write(encryptedBytes)
                    write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
                }.toByteArray()
        val url = "$UPLOAD_BASE?uploadType=multipart&fields=id,name,modifiedTime,size,sha256Checksum"
        val resp =
            transport.request(
                method = "POST",
                url = url,
                headers =
                    mapOf(
                        "Authorization" to "Bearer $token",
                        "Content-Type" to "multipart/related; boundary=$boundary",
                    ),
                body = payload,
            )
        ensureSuccess(resp)
        return verifyUploadedResponse(token, resp.body, fileName, revision, encryptedBytes)
    }

    private suspend fun uploadResumable(
        token: String,
        fileName: String,
        encryptedBytes: ByteArray,
        revision: Long,
        operationId: String,
    ): CloudRemoteSnapshotMeta {
        val metadata = buildMetadataJson(fileName, revision, operationId).toByteArray(Charsets.UTF_8)
        val initUrl = "$UPLOAD_BASE?uploadType=resumable&fields=id,name,modifiedTime,size,sha256Checksum"
        val initResp =
            transport.request(
                method = "POST",
                url = initUrl,
                headers =
                    mapOf(
                        "Authorization" to "Bearer $token",
                        "Content-Type" to "application/json; charset=UTF-8",
                        "X-Upload-Content-Type" to "application/octet-stream",
                        "X-Upload-Content-Length" to encryptedBytes.size.toString(),
                    ),
                body = metadata,
            )
        ensureSuccess(initResp)
        val sessionUrl =
            initResp.headerIgnoreCase("Location")?.takeIf { it.isNotBlank() }
                ?: throw DriveRetryableException("Google Drive did not return a resumable upload session.")

        var offset = 0
        val total = encryptedBytes.size
        while (offset < total) {
            val endExclusive = minOf(offset + chunkSizeBytes, total)
            val chunk = encryptedBytes.copyOfRange(offset, endExclusive)
            val putResp =
                transport.request(
                    method = "PUT",
                    url = sessionUrl,
                    headers =
                        mapOf(
                            "Authorization" to "Bearer $token",
                            "Content-Type" to "application/octet-stream",
                            "Content-Range" to "bytes $offset-${endExclusive - 1}/$total",
                        ),
                    body = chunk,
                )
            when {
                putResp.code in 200..299 -> {
                    return verifyUploadedResponse(token, putResp.body, fileName, revision, encryptedBytes)
                }
                putResp.code == 308 -> {
                    val range = putResp.headerIgnoreCase("Range")
                    offset = parseNextOffset(range, endExclusive)
                }
                putResp.code == 404 || putResp.code == 410 -> {
                    findByOperationId(token, operationId)?.let { return it }
                    throw DriveSessionExpiredException("Upload session expired. Retry to resume safely.")
                }
                else -> ensureSuccess(putResp)
            }
        }
        throw DriveRetryableException("Resumable upload ended without completion confirmation.")
    }

    private suspend fun verifyUploadedResponse(
        token: String,
        respBody: ByteArray,
        fileName: String,
        revision: Long,
        expectedBytes: ByteArray,
    ): CloudRemoteSnapshotMeta {
        val json = JSONObject(respBody.toString(Charsets.UTF_8))
        val fileId = json.getString("id")
        val remoteSize = json.optString("size").toLongOrNull() ?: -1L
        if (remoteSize >= 0L && remoteSize != expectedBytes.size.toLong()) {
            throw DriveRetryableException("Uploaded size mismatch ($remoteSize vs ${expectedBytes.size}).")
        }
        val expectedHex = sha256Hex(expectedBytes)
        val remoteSha = json.optString("sha256Checksum").takeIf { it.isNotBlank() }
        if (remoteSha != null) {
            if (!remoteSha.equals(expectedHex, ignoreCase = true)) {
                throw DriveRetryableException("Uploaded digest verification failed.")
            }
        } else {
            val safeId = URLEncoder.encode(fileId, "UTF-8")
            val readBack =
                transport.request(
                    method = "GET",
                    url = "$FILES_BASE/$safeId?alt=media",
                    headers = mapOf("Authorization" to "Bearer $token"),
                )
            ensureSuccess(readBack)
            val hashMatches = sha256Hex(readBack.body).equals(expectedHex, ignoreCase = true)
            if (readBack.body.size != expectedBytes.size || !hashMatches) {
                throw DriveRetryableException("Independent read-back verification failed.")
            }
        }
        return CloudRemoteSnapshotMeta(
            snapshotId = fileId,
            fileName = json.optString("name", fileName),
            revision = revision,
            uploadedAtEpochMs = parseModifiedMs(json.optString("modifiedTime")),
            byteSize = expectedBytes.size.toLong(),
        )
    }

    override suspend fun listRemoteSnapshots(): Result<List<CloudRemoteSnapshotMeta>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = requireToken()
                val out = mutableListOf<CloudRemoteSnapshotMeta>()
                var pageToken: String? = null
                do {
                    val query =
                        buildString {
                            append("$FILES_BASE?spaces=appDataFolder&pageSize=100")
                            append("&fields=nextPageToken,files(id,name,modifiedTime,size,appProperties)")
                            append("&orderBy=modifiedTime%20desc")
                            if (!pageToken.isNullOrBlank()) {
                                append("&pageToken=")
                                append(URLEncoder.encode(pageToken, "UTF-8"))
                            }
                        }
                    val resp = transport.request("GET", query, mapOf("Authorization" to "Bearer $token"))
                    ensureSuccess(resp)
                    val root = JSONObject(resp.body.toString(Charsets.UTF_8))
                    val files = root.optJSONArray("files")
                    if (files != null) {
                        for (i in 0 until files.length()) {
                            val f = files.getJSONObject(i)
                            val props = f.optJSONObject("appProperties")
                            out +=
                                CloudRemoteSnapshotMeta(
                                    snapshotId = f.getString("id"),
                                    fileName = f.optString("name", "backup.sdbk"),
                                    revision = props?.optString("subdebtRevision")?.toLongOrNull() ?: 0L,
                                    uploadedAtEpochMs = parseModifiedMs(f.optString("modifiedTime")),
                                    byteSize = f.optString("size").toLongOrNull() ?: 0L,
                                )
                        }
                    }
                    pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
                } while (pageToken != null)
                out
            }
        }

    override suspend fun downloadSnapshot(snapshotId: String): Result<ByteArray> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = requireToken()
                val safeId = URLEncoder.encode(snapshotId, "UTF-8")
                val resp =
                    transport.request(
                        method = "GET",
                        url = "$FILES_BASE/$safeId?alt=media",
                        headers = mapOf("Authorization" to "Bearer $token"),
                    )
                ensureSuccess(resp)
                resp.body
            }
        }

    override suspend fun deleteRemoteSnapshot(snapshotId: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = requireToken()
                val safeId = URLEncoder.encode(snapshotId, "UTF-8")
                val resp =
                    transport.request(
                        method = "DELETE",
                        url = "$FILES_BASE/$safeId",
                        headers = mapOf("Authorization" to "Bearer $token"),
                    )
                if (resp.code !in 200..299 && resp.code != 404) ensureSuccess(resp)
            }
        }

    override suspend fun disconnect(): Result<Unit> = runCatching { onDisconnect() }

    private suspend fun findByOperationId(
        token: String,
        operationId: String,
    ): CloudRemoteSnapshotMeta? {
        val escaped = DriveErrorParser.escapeQueryValue(operationId)
        val rawFilter = "appProperties has { key='subdebtOpId' and value='$escaped' } and trashed=false"
        val encodedQ = URLEncoder.encode(rawFilter, "UTF-8")
        val matches = mutableListOf<CloudRemoteSnapshotMeta>()
        var pageToken: String? = null
        do {
            val query =
                buildString {
                    append("$FILES_BASE?spaces=appDataFolder&pageSize=100")
                    append("&q=$encodedQ")
                    append("&fields=nextPageToken,files(id,name,modifiedTime,size,sha256Checksum,appProperties)")
                    if (!pageToken.isNullOrBlank()) {
                        append("&pageToken=")
                        append(URLEncoder.encode(pageToken, "UTF-8"))
                    }
                }
            val resp = transport.request("GET", query, mapOf("Authorization" to "Bearer $token"))
            ensureSuccess(resp)
            val root = JSONObject(resp.body.toString(Charsets.UTF_8))
            val files = root.optJSONArray("files")
            if (files != null) {
                for (i in 0 until files.length()) {
                    val f = files.getJSONObject(i)
                    val props = f.optJSONObject("appProperties") ?: continue
                    if (props.optString("subdebtOpId") != operationId) continue
                    matches +=
                        CloudRemoteSnapshotMeta(
                            snapshotId = f.getString("id"),
                            fileName = f.optString("name", "backup.sdbk"),
                            revision = props.optString("subdebtRevision").toLongOrNull() ?: 0L,
                            uploadedAtEpochMs = parseModifiedMs(f.optString("modifiedTime")),
                            byteSize = f.optString("size").toLongOrNull() ?: 0L,
                        )
                }
            }
            pageToken = root.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)
        if (matches.size > 1) {
            throw DriveAmbiguousMatchException("Multiple remote files matched operation ID; manual review required.")
        }
        return matches.singleOrNull()
    }

    private fun buildMetadataJson(
        fileName: String,
        revision: Long,
        operationId: String,
    ): String =
        JSONObject()
            .apply {
                put("name", fileName)
                put("parents", JSONArray().put("appDataFolder"))
                put("mimeType", "application/octet-stream")
                put(
                    "appProperties",
                    JSONObject().apply {
                        put("subdebtOpId", operationId)
                        put("subdebtRevision", revision.toString())
                    },
                )
            }.toString()

    private fun parseNextOffset(
        rangeHeader: String?,
        fallback: Int,
    ): Int {
        if (rangeHeader.isNullOrBlank()) return fallback
        val endStr = rangeHeader.substringAfter("-", "").trim()
        val endInclusive = endStr.toIntOrNull() ?: return fallback
        return (endInclusive + 1).coerceAtLeast(0)
    }

    private suspend fun requireToken(): String =
        tokenProvider() ?: throw DriveAuthRequiredException("Reconnect Google Drive to continue.")

    private fun ensureSuccess(resp: DriveHttpResponse) = DriveErrorParser.ensureSuccess(resp)

    private fun parseModifiedMs(raw: String): Long =
        runCatching { Instant.parse(raw).toEpochMilli() }.getOrDefault(System.currentTimeMillis())

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        const val RESUMABLE_THRESHOLD_BYTES = 5 * 1024 * 1024
        const val DEFAULT_CHUNK_BYTES = 2 * 1024 * 1024
        private const val FILES_BASE = "https://www.googleapis.com/drive/v3/files"
        private const val UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3/files"
    }
}

class CloudProviderRegistry {
    fun listCapabilities(): List<CloudProviderCapability> =
        listOf(
            GoogleDriveAppDataProvider(oauthRegistered = true).capability,
            CloudProviderCapability(
                "webdav",
                "HTTPS WebDAV",
                isConfigured = false,
                unavailableReason = "Enter HTTPS server URL and credentials when opting in.",
            ),
            CloudProviderCapability(
                "dropbox",
                "Dropbox",
                isConfigured = false,
                unavailableReason = "Legacy client ID not embedded in debug build.",
            ),
            CloudProviderCapability(
                "onedrive",
                "OneDrive",
                isConfigured = false,
                unavailableReason = "Legacy client ID not embedded in debug build.",
            ),
        )
}
