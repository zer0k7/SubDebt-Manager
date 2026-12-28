package com.subdebt.nativeapp.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SealedSecretEnvelope(
    val ciphertextB64: String,
    val ivB64: String,
    val keyAlias: String,
    val aadVersion: Int,
)

class WalletKeyUnavailableException(
    message: String,
) : Exception(message)

object WalletCryptoStore {
    const val KEY_ALIAS_FIELDS = "subdebt_wallet_v1"
    const val KEY_ALIAS_MEDIA = "subdebt_wallet_media_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    fun seal(
        plaintext: ByteArray,
        aadContext: String,
        keyAlias: String = KEY_ALIAS_FIELDS,
        aadVersion: Int = 1,
    ): SealedSecretEnvelope {
        val key = getOrCreateKey(keyAlias)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD("$aadContext|v$aadVersion".toByteArray(Charsets.UTF_8))
        val ciphertext = cipher.doFinal(plaintext)
        return SealedSecretEnvelope(
            ciphertextB64 = Base64.getEncoder().encodeToString(ciphertext),
            ivB64 = Base64.getEncoder().encodeToString(cipher.iv),
            keyAlias = keyAlias,
            aadVersion = aadVersion,
        )
    }

    fun open(
        envelope: SealedSecretEnvelope,
        aadContext: String,
    ): ByteArray {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val key =
            keyStore.getKey(envelope.keyAlias, null) as? SecretKey
                ?: throw WalletKeyUnavailableException("Device key is missing. Ciphertext preserved safely.")
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = Base64.getDecoder().decode(envelope.ivB64)
            val ciphertext = Base64.getDecoder().decode(envelope.ciphertextB64)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD("$aadContext|v${envelope.aadVersion}".toByteArray(Charsets.UTF_8))
            return cipher.doFinal(ciphertext)
        } catch (_: KeyPermanentlyInvalidatedException) {
            throw WalletKeyUnavailableException("Device key was invalidated. Restore from a portable encrypted backup.")
        } catch (_: AEADBadTagException) {
            throw WalletKeyUnavailableException("Encrypted record integrity check failed.")
        }
    }

    private fun getOrCreateKey(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec =
            KeyGenParameterSpec
                .Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
