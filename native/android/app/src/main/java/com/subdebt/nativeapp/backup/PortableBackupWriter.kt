package com.subdebt.nativeapp.backup

import com.subdebt.nativeapp.data.BackupAndLockPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Base64

sealed class PortableBuildResult {
    data class Ready(
        val archiveBytes: ByteArray,
        val manifestSha256: String,
        val archiveFormat: String,
        val protectionVersion: Int,
        val dbRevision: Long,
        val includesWallet: Boolean,
        val walletBundleRev: Long,
        val receiptRev: Long,
        val isPartialWallet: Boolean,
        val statusNote: String?,
    ) : PortableBuildResult()

    data class SetupRequired(
        val reason: String,
    ) : PortableBuildResult()
}

object PortableBackupWriter {
    const val WALLET_BUNDLE_FILE_NAME = "wallet_portable_bundle.sdar"
    private const val MAX_SINGLE_RECEIPT_BYTES = 10 * 1024 * 1024
    private const val MAX_TOTAL_MEDIA_BYTES = 48 * 1024 * 1024

    fun buildPortableArchive(
        baseJsonPayload: String,
        dbRevision: Long,
        prefs: BackupAndLockPreferences,
        includeWalletRequested: Boolean,
        receiptsDir: File?,
        walletBundleFile: File?,
    ): PortableBuildResult {
        val setup =
            prefs.toRecoverySetup()
                ?: return PortableBuildResult.SetupRequired("Finish backup setup before automatic or portable backups can run.")
        return buildPortableArchiveWithSetup(
            baseJsonPayload = baseJsonPayload,
            dbRevision = dbRevision,
            setup = setup,
            includeWalletRequested = includeWalletRequested,
            walletBundleFile = walletBundleFile,
            walletBundleRev = prefs.walletBundleRev,
            walletBundleItemCount = prefs.walletBundleItemCount,
            walletBundleUpdatedMs = prefs.walletBundleUpdatedEpochMs,
            walletBundleStale = prefs.isWalletBundleStale,
            receiptsDir = receiptsDir,
        )
    }

    fun buildPortableArchiveWithSetup(
        baseJsonPayload: String,
        dbRevision: Long,
        setup: RecoverySetupMaterial,
        includeWalletRequested: Boolean,
        walletBundleFile: File?,
        walletBundleRev: Long,
        walletBundleItemCount: Int,
        walletBundleUpdatedMs: Long?,
        walletBundleStale: Boolean,
        receiptsDir: File?,
    ): PortableBuildResult {
        val root = JSONObject(baseJsonPayload)
        var totalEmbeddedBytes = 0L

        val receiptsEmbedded = JSONArray()
        val receiptDigest = MessageDigest.getInstance("SHA-256")
        if (receiptsDir != null && receiptsDir.exists()) {
            val rawTables = root.optJSONObject("raw_tables")
            val receiptRows = rawTables?.optJSONArray("receipt_attachments") ?: JSONArray()
            for (i in 0 until receiptRows.length()) {
                val row = receiptRows.optJSONArray(i) ?: continue
                val id = row.optString(0)
                val relPath = row.optString(2)
                if (id.isBlank() || relPath.isBlank() || relPath.contains("..")) continue
                val f = File(receiptsDir, File(relPath).name)
                if (!f.exists() || f.length() > MAX_SINGLE_RECEIPT_BYTES) continue
                if (totalEmbeddedBytes + f.length() > MAX_TOTAL_MEDIA_BYTES) continue
                val bytes = f.readBytes()
                totalEmbeddedBytes += bytes.size
                receiptDigest.update(id.toByteArray(Charsets.UTF_8))
                receiptDigest.update(bytes)
                receiptsEmbedded.put(
                    JSONObject().apply {
                        put("id", id)
                        put("file_name", f.name)
                        put("mime_type", row.optString(3, "application/octet-stream"))
                        put("bytes_b64", Base64.getEncoder().encodeToString(bytes))
                    },
                )
            }
        }
        val receiptRevLong = bytesToPositiveLong(receiptDigest.digest())
        root.put("embedded_receipts", receiptsEmbedded)

        var includesWallet = false
        var isPartialWallet = false
        var note: String? = null
        if (includeWalletRequested) {
            if (walletBundleFile != null && walletBundleFile.exists() && walletBundleFile.length() > 0L) {
                val sealedB64 = walletBundleFile.readText(Charsets.UTF_8).trim()
                if (sealedB64.isNotBlank()) {
                    root.put("portable_wallet_bundle_b64", sealedB64)
                    root.put("includes_portable_wallet", true)
                    root.put("portable_wallet_count", walletBundleItemCount)
                    root.put("wallet_bundle_prepared_ms", walletBundleUpdatedMs ?: 0L)
                    includesWallet = true
                    if (walletBundleStale) {
                        isPartialWallet = true
                        note = "Unlock to refresh wallet backup (older wallet snapshot included)."
                    }
                } else {
                    isPartialWallet = true
                    note = "Unlock to refresh wallet backup."
                }
            } else {
                isPartialWallet = true
                note = "Unlock to refresh wallet backup."
            }
        } else {
            root.put("includes_portable_wallet", false)
        }

        val finalBytes = root.toString().toByteArray(Charsets.UTF_8)
        val archiveBytes =
            PortableRecoveryArchive.encryptWithPublicKey(
                plaintext = finalBytes,
                publicKeySpkiB64 = setup.publicKeySpkiB64,
                recoveryKeyEnvelopeB64 = setup.recoveryKeyEnvelopeB64,
            )
        val manifestSha = MessageDigest.getInstance("SHA-256").digest(archiveBytes).joinToString("") { "%02x".format(it) }
        return PortableBuildResult.Ready(
            archiveBytes = archiveBytes,
            manifestSha256 = manifestSha,
            archiveFormat = PortableRecoveryArchive.FORMAT_TAG,
            protectionVersion = setup.protectionVersion,
            dbRevision = dbRevision,
            includesWallet = includesWallet,
            walletBundleRev = if (includesWallet) walletBundleRev else 0L,
            receiptRev = receiptRevLong,
            isPartialWallet = isPartialWallet,
            statusNote = note,
        )
    }

    fun convertLegacySdabToPortable(
        sdabBytes: ByteArray,
        setup: RecoverySetupMaterial,
    ): ByteArray {
        require(BackupKeyEnvelope.isDeviceBoundAutoArchive(sdabBytes)) { "File is not a legacy SDAB archive." }
        val plaintext = BackupKeyEnvelope.decryptUnattended(sdabBytes)
        return PortableRecoveryArchive.encryptWithPublicKey(
            plaintext = plaintext,
            publicKeySpkiB64 = setup.publicKeySpkiB64,
            recoveryKeyEnvelopeB64 = setup.recoveryKeyEnvelopeB64,
        )
    }

    private fun bytesToPositiveLong(digest: ByteArray): Long {
        var value = 0L
        for (i in 0 until minOf(7, digest.size)) {
            value = (value shl 8) or (digest[i].toLong() and 0xFFL)
        }
        return value and Long.MAX_VALUE
    }
}
