package com.subdebt.nativeapp.backup

import com.subdebt.nativeapp.data.DomainUpsertWalletItemRequest
import com.subdebt.nativeapp.data.DomainWalletMedia
import com.subdebt.nativeapp.security.WalletCryptoStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Base64

data class RestoredMediaSummary(
    val receiptsRestored: Int,
    val walletItemsRestored: Int,
    val walletMediaRestored: Int,
    val skippedWalletPartial: Boolean,
)

object PortableRestoreApplier {
    fun restoreEmbeddedReceipts(
        rawJson: String,
        receiptsDir: File,
    ): Int {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("embedded_receipts") ?: return 0
        receiptsDir.mkdirs()
        var restored = 0
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val rawName = item.optString("file_name")
            val safeName = File(rawName).name
            if (safeName.isBlank() || safeName.contains("..")) continue
            val bytesB64 = item.optString("bytes_b64")
            if (bytesB64.isBlank()) continue
            val bytes = runCatching { Base64.getDecoder().decode(bytesB64) }.getOrNull() ?: continue
            val temp = File(receiptsDir, "$safeName.tmp")
            val target = File(receiptsDir, safeName)
            temp.writeBytes(bytes)
            if (!temp.renameTo(target)) {
                target.writeBytes(bytes)
                temp.delete()
            }
            restored += 1
        }
        return restored
    }

    fun extractPortableWalletBundle(
        rawJson: String,
        passphrase: String,
    ): PortableWalletBundle? {
        val root = JSONObject(rawJson)
        if (!root.optBoolean("includes_portable_wallet", false)) return null
        val sealedB64 = root.optString("portable_wallet_bundle_b64")
        if (sealedB64.isBlank()) return null
        return PortableWalletBundleCodec.openBundle(sealedB64, passphrase)
    }

    fun reprotectAndStoreWallet(
        bundle: PortableWalletBundle,
        walletMediaDir: File,
        sealField: (ByteArray, String) -> com.subdebt.nativeapp.security.SealedSecretEnvelope = { bytes, aad ->
            WalletCryptoStore.seal(bytes, aad, WalletCryptoStore.KEY_ALIAS_FIELDS)
        },
        sealMedia: (ByteArray, String) -> com.subdebt.nativeapp.security.SealedSecretEnvelope = { bytes, aad ->
            WalletCryptoStore.seal(bytes, aad, WalletCryptoStore.KEY_ALIAS_MEDIA)
        },
        upsertItem: (DomainUpsertWalletItemRequest) -> Unit,
        insertMedia: (DomainWalletMedia) -> Unit,
    ): Pair<Int, Int> {
        walletMediaDir.mkdirs()
        var itemsCount = 0
        bundle.items.forEach { entry ->
            val sealed = sealField(entry.plaintextSecret.toByteArray(Charsets.UTF_8), "wallet:${entry.id}")
            upsertItem(
                DomainUpsertWalletItemRequest(
                    id = entry.id,
                    category = entry.category,
                    nickname = entry.nickname,
                    issuer = entry.issuer,
                    maskedLast4 = entry.maskedLast4,
                    ciphertextB64 = sealed.ciphertextB64,
                    ivB64 = sealed.ivB64,
                    keyAlias = sealed.keyAlias,
                    aadVersion = sealed.aadVersion.toLong(),
                    needsLegacyReview = entry.needsLegacyReview,
                    timestampEpochMs = entry.updatedAtEpochMs,
                ),
            )
            itemsCount += 1
        }
        var mediaCount = 0
        bundle.media.forEach { media ->
            val sealed = sealMedia(media.rawBytes, "wallet_media:${media.walletItemId}:${media.slot}")
            val relName = "${media.id}.enc"
            val temp = File(walletMediaDir, "$relName.tmp")
            val target = File(walletMediaDir, relName)
            temp.writeText(sealed.ciphertextB64, Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                target.writeText(sealed.ciphertextB64, Charsets.UTF_8)
                temp.delete()
            }
            insertMedia(
                DomainWalletMedia(
                    id = media.id,
                    walletItemId = media.walletItemId,
                    slot = media.slot,
                    relativePath = relName,
                    ivB64 = sealed.ivB64,
                    keyAlias = sealed.keyAlias,
                    mimeType = media.mimeType,
                    byteSize = media.rawBytes.size.toLong(),
                    createdAtEpochMs = media.createdAtEpochMs,
                ),
            )
            mediaCount += 1
        }
        return itemsCount to mediaCount
    }

    fun hasPortableWalletBundle(rawJson: String): Boolean {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return false
        return root.optBoolean("includes_portable_wallet", false) &&
            root.optString("portable_wallet_bundle_b64").isNotBlank()
    }

    fun countEmbeddedReceipts(rawJson: String): Int {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return 0
        return (root.optJSONArray("embedded_receipts") ?: JSONArray()).length()
    }
}
