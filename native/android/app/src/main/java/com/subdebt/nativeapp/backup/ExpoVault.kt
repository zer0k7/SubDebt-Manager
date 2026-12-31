package com.subdebt.nativeapp.backup

import org.json.JSONObject
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object ExpoVault {
    const val TYPE = "subdebt_encrypted_vault"
    const val MAX_BYTES = 64 * 1024 * 1024

    fun text(bytes: ByteArray): String {
        require(bytes.size in 1..MAX_BYTES) { "Select a non-empty backup up to 64 MB." }
        return bytes.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF").trim()
    }

    fun decrypt(
        envelope: JSONObject,
        password: String,
    ): String {
        require(envelope.getString("type") == TYPE && envelope.getInt("version") == 1 && envelope.getString("kdf") == "PBKDF2-SHA256") {
            "Unsupported Expo vault format."
        }
        val iterations = envelope.getInt("iterations")
        require(iterations == 100_000) { "Unsupported Expo key settings." }
        val salt = hex(envelope.getString("salt"), 16)
        val iv = hex(envelope.getString("iv"), 12)
        val cipherBytes = Base64.getMimeDecoder().decode(envelope.getString("ciphertext"))
        require(cipherBytes.size in 17..MAX_BYTES) { "Incomplete encrypted file." }
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        val key =
            try {
                SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val bytes = cipher.doFinal(cipherBytes)
            return try {
                text(bytes)
            } finally {
                bytes.fill(0)
            }
        } finally {
            key.fill(0)
        }
    }

    private fun hex(
        s: String,
        n: Int,
    ): ByteArray {
        require(s.length == n * 2 && s.all { it.digitToIntOrNull(16) != null })
        return ByteArray(n) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }
}
