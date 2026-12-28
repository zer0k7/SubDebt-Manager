package com.subdebt.nativeapp.backup

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

data class PortableWalletEntry(
    val id: String,
    val category: String,
    val nickname: String,
    val issuer: String?,
    val maskedLast4: String?,
    val plaintextSecret: String,
    val isArchived: Boolean,
    val needsLegacyReview: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

data class PortableWalletMediaEntry(
    val id: String,
    val walletItemId: String,
    val slot: String,
    val mimeType: String,
    val rawBytes: ByteArray,
    val createdAtEpochMs: Long,
)

data class PortableWalletBundle(
    val items: List<PortableWalletEntry>,
    val media: List<PortableWalletMediaEntry>,
    val preparedAtEpochMs: Long,
)

object PortableWalletBundleCodec {
    private const val BUNDLE_FORMAT = "subdebt_portable_wallet_v1"

    fun sealBundle(
        bundle: PortableWalletBundle,
        setup: RecoverySetupMaterial,
    ): String {
        val itemsArr = JSONArray()
        bundle.items.forEach { it ->
            itemsArr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("category", it.category)
                    put("nickname", it.nickname)
                    put("issuer", it.issuer ?: JSONObject.NULL)
                    put("masked_last4", it.maskedLast4 ?: JSONObject.NULL)
                    put("secret", it.plaintextSecret)
                    put("is_archived", it.isArchived)
                    put("needs_legacy_review", it.needsLegacyReview)
                    put("created_at", it.createdAtEpochMs)
                    put("updated_at", it.updatedAtEpochMs)
                },
            )
        }
        val mediaArr = JSONArray()
        bundle.media.forEach { m ->
            mediaArr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("wallet_item_id", m.walletItemId)
                    put("slot", m.slot)
                    put("mime_type", m.mimeType)
                    put("bytes_b64", Base64.getEncoder().encodeToString(m.rawBytes))
                    put("created_at", m.createdAtEpochMs)
                },
            )
        }
        val raw =
            JSONObject()
                .apply {
                    put("format", BUNDLE_FORMAT)
                    put("prepared_at_epoch_ms", bundle.preparedAtEpochMs)
                    put("items", itemsArr)
                    put("media", mediaArr)
                }.toString()
                .toByteArray(Charsets.UTF_8)
        val sealed = PortableRecoveryArchive.encryptWithPublicKey(raw, setup.publicKeySpkiB64, setup.recoveryKeyEnvelopeB64)
        return Base64.getEncoder().encodeToString(sealed)
    }

    fun openBundle(
        sealedBundleB64: String,
        passphrase: String,
    ): PortableWalletBundle {
        val bytes = Base64.getDecoder().decode(sealedBundleB64)
        val json = JSONObject(PortableRecoveryArchive.decryptWithPassphrase(bytes, passphrase).toString(Charsets.UTF_8))
        require(json.optString("format") == BUNDLE_FORMAT) { "Unsupported wallet bundle format." }
        val items = mutableListOf<PortableWalletEntry>()
        val itemsArr = json.optJSONArray("items") ?: JSONArray()
        for (i in 0 until itemsArr.length()) {
            val o = itemsArr.getJSONObject(i)
            items +=
                PortableWalletEntry(
                    id = o.getString("id"),
                    category = o.getString("category"),
                    nickname = o.getString("nickname"),
                    issuer = if (o.isNull("issuer")) null else o.optString("issuer"),
                    maskedLast4 = if (o.isNull("masked_last4")) null else o.optString("masked_last4"),
                    plaintextSecret = o.getString("secret"),
                    isArchived = o.optBoolean("is_archived", false),
                    needsLegacyReview = o.optBoolean("needs_legacy_review", false),
                    createdAtEpochMs = o.optLong("created_at", 0L),
                    updatedAtEpochMs = o.optLong("updated_at", 0L),
                )
        }
        val media = mutableListOf<PortableWalletMediaEntry>()
        val mediaArr = json.optJSONArray("media") ?: JSONArray()
        for (i in 0 until mediaArr.length()) {
            val o = mediaArr.getJSONObject(i)
            media +=
                PortableWalletMediaEntry(
                    id = o.getString("id"),
                    walletItemId = o.getString("wallet_item_id"),
                    slot = o.getString("slot"),
                    mimeType = o.optString("mime_type", "image/jpeg"),
                    rawBytes = Base64.getDecoder().decode(o.getString("bytes_b64")),
                    createdAtEpochMs = o.optLong("created_at", 0L),
                )
        }
        return PortableWalletBundle(items, media, json.optLong("prepared_at_epoch_ms", 0L))
    }
}
