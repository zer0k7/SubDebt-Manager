package com.subdebt.nativeapp.backup

import com.subdebt.nativeapp.security.WalletCryptoStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID

internal class ExpoMedia(
    private val receipts: File,
    private val walletDir: File,
) {
    private val created = mutableListOf<File>()
    private val warnings = mutableListOf<String>()
    private val wallet = JSONObject()
    private val images = JSONObject()

    fun prepare(root: JSONObject): String {
        root.optJSONArray("dailySpending")?.each { row ->
            image(row, "receiptImage", root.optJSONObject("receiptImages"))?.let { bytes ->
                val mime = type(bytes)
                val file = write(receipts, mime.substringAfter('/'), bytes)
                images.put(row.getString("id"), JSONObject().put("file", file).put("size", bytes.size).put("mime", mime))
            }
        }
        root.optJSONArray("walletItems")?.each { row ->
            if (!row.keys().asSequence().any { row.optString(it).startsWith("enc_v") }) seal(row, root.optJSONObject("walletImages"))
        }
        return JSONObject()
            .put(
                "timezone",
                java.util.TimeZone
                    .getDefault()
                    .id,
            ).put("receipts", images)
            .put("wallet", wallet)
            .toString()
    }

    fun finish(used: List<String>): List<String> {
        val retained = used.toHashSet()
        created.filterNot { it.name in retained }.forEach {
            if (it.exists() &&
                !it.delete()
            ) {
                warnings.add("An unused private attachment could not be removed.")
            }
        }
        return warnings.toList()
    }

    private fun seal(
        row: JSONObject,
        media: JSONObject?,
    ) {
        val src = row.getString("id")
        val id = MessageDigest.getInstance("SHA-256").digest("expo-wallet:$src".toByteArray()).joinToString("") { "%02x".format(it) }
        val secret = row.toString().toByteArray()
        val encrypted =
            try {
                WalletCryptoStore.seal(secret, "wallet:$id")
            } finally {
                secret.fill(0)
            }
        val card = row.optString("cardNumber", "").filter(Char::isDigit)
        val label = row.optString("label", "").takeIf { it.isNotBlank() } ?: "Imported wallet item"
        val entry =
            JSONObject()
                .put("id", id)
                .put("label", label)
                .put("issuer", row.optString("issuerName", ""))
                .put("category", if (card.isNotEmpty()) "card" else "custom")
                .put("suffix", card.takeLast(4))
                .put("cipher", encrypted.ciphertextB64)
                .put("iv", encrypted.ivB64)
        val attachments = JSONArray()
        for (slot in listOf("front", "back")) {
            val field = "${slot}ImageUri"
            val bytes = image(row, field, media)
            if (bytes == null) {
                if (!row.isNull(field) && row.optString(field).isNotBlank()) {
                    warnings.add("Wallet $src has no embedded $slot image.")
                }
                continue
            }
            val mime = type(bytes)
            val sealed = WalletCryptoStore.seal(bytes, "wallet_media:$id:$slot", WalletCryptoStore.KEY_ALIAS_MEDIA)
            val file = write(walletDir, "enc", sealed.ciphertextB64.toByteArray())
            attachments.put(
                JSONObject()
                    .put("slot", slot)
                    .put("file", file)
                    .put("iv", sealed.ivB64)
                    .put("mime", mime)
                    .put("size", bytes.size),
            )
            bytes.fill(0)
        }
        wallet.put(src, entry.put("media", attachments))
    }

    private fun write(
        directory: File,
        extension: String,
        bytes: ByteArray,
    ): String {
        directory.mkdirs()
        val file = File(directory, "${UUID.randomUUID()}.$extension")
        check(file.createNewFile())
        created.add(file)
        file.outputStream().use {
            it.write(bytes)
            it.fd.sync()
        }
        return file.name
    }

    private fun image(
        r: JSONObject,
        field: String,
        source: JSONObject?,
    ): ByteArray? {
        if (r.isNull(field) || source == null) return null
        val leaf = r.optString(field).substringAfterLast('/').substringAfterLast('\\')
        val key = if (source.has(leaf)) leaf else leaf.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        if (!source.has(key)) return null
        val data = source.getString(key).substringAfter("base64,")
        return Base64.getMimeDecoder().decode(data).also {
            require(it.size in 1..10 * 1024 * 1024) { "Invalid or oversized embedded image." }
        }
    }

    private fun type(data: ByteArray): String {
        val head = data.take(12).toByteArray().toString(Charsets.ISO_8859_1)
        val heifBrand = if (head.length >= 12 && head.substring(4, 8) == "ftyp") head.substring(8, 12) else ""
        return when {
            head.startsWith("\u00ff\u00d8\u00ff") -> "image/jpeg"
            head.startsWith("\u0089PNG") -> "image/png"
            head.length >= 12 && head.startsWith("RIFF") && head.substring(8, 12) == "WEBP" -> "image/webp"
            head.startsWith("GIF8") -> "image/gif"
            heifBrand in setOf("heic", "heix", "hevc", "mif1", "msf1") -> "image/heic"
            else -> error("An embedded attachment is not a supported image.")
        }
    }

    private fun JSONArray.each(block: (JSONObject) -> Unit) {
        for (i in 0 until length())block(getJSONObject(i))
    }
}
