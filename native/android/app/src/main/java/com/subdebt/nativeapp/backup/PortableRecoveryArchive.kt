package com.subdebt.nativeapp.backup

import com.subdebt.nativeapp.security.PortableArchiveCrypto
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

data class RecoverySetupMaterial(
    val publicKeySpkiB64: String,
    val recoveryKeyEnvelopeB64: String,
    val protectionVersion: Int,
    val createdAtEpochMs: Long,
)

object PortableRecoveryArchive {
    val MAGIC_SDAR: ByteArray = "SDAR".toByteArray(Charsets.US_ASCII)
    const val VERSION_V2: Byte = 2
    const val FORMAT_TAG = "SDAR_V2"
    private const val RSA_KEY_BITS = 3072
    private const val DEK_BYTES = 32
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val MAX_ARCHIVE_BYTES = 64 * 1024 * 1024
    private const val MAX_ENVELOPE_BYTES = 16 * 1024
    private const val MAX_WRAPPED_DEK_BYTES = 2 * 1024
    private val OAEP_SPEC =
        OAEPParameterSpec(
            "SHA-256",
            "MGF1",
            MGF1ParameterSpec.SHA256,
            PSource.PSpecified.DEFAULT,
        )

    fun isSdarV2Archive(bytes: ByteArray): Boolean =
        bytes.size > MAGIC_SDAR.size + 1 + 4 + 4 + IV_LEN + 16 &&
            bytes.copyOfRange(0, MAGIC_SDAR.size).contentEquals(MAGIC_SDAR) &&
            bytes[MAGIC_SDAR.size] == VERSION_V2

    fun createRecoverySetup(
        passphrase: String,
        nowMs: Long = System.currentTimeMillis(),
        protectionVersion: Int = 2,
        kdfIterations: Int = 120_000,
    ): RecoverySetupMaterial {
        require(passphrase.length >= 8) { "Recovery passphrase must be at least 8 characters." }
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(RSA_KEY_BITS, SecureRandom())
        val pair = kpg.generateKeyPair()
        val wrappedPriv = PortableArchiveCrypto.encrypt(pair.private.encoded, passphrase, kdfIterations)
        return RecoverySetupMaterial(
            publicKeySpkiB64 = Base64.getEncoder().encodeToString(pair.public.encoded),
            recoveryKeyEnvelopeB64 = Base64.getEncoder().encodeToString(wrappedPriv),
            protectionVersion = protectionVersion,
            createdAtEpochMs = nowMs,
        )
    }

    fun rotateRecoveryPassphrase(
        current: RecoverySetupMaterial,
        oldPassphrase: String,
        newPassphrase: String,
        nowMs: Long = System.currentTimeMillis(),
        kdfIterations: Int = 120_000,
    ): RecoverySetupMaterial {
        require(newPassphrase.length >= 8) { "New passphrase must be at least 8 characters." }
        val oldEnv = Base64.getDecoder().decode(current.recoveryKeyEnvelopeB64)
        val privBytes = PortableArchiveCrypto.decrypt(oldEnv, oldPassphrase)
        val rewrapped = PortableArchiveCrypto.encrypt(privBytes, newPassphrase, kdfIterations)
        privBytes.fill(0)
        return current.copy(
            recoveryKeyEnvelopeB64 = Base64.getEncoder().encodeToString(rewrapped),
            protectionVersion = current.protectionVersion + 1,
            createdAtEpochMs = nowMs,
        )
    }

    fun encryptWithPublicKey(
        plaintext: ByteArray,
        publicKeySpkiB64: String,
        recoveryKeyEnvelopeB64: String,
    ): ByteArray {
        require(plaintext.size <= MAX_ARCHIVE_BYTES) { "Backup payload exceeds maximum safe size." }
        val pubBytes = Base64.getDecoder().decode(publicKeySpkiB64)
        val envBytes = Base64.getDecoder().decode(recoveryKeyEnvelopeB64)
        require(envBytes.size in 32..MAX_ENVELOPE_BYTES) { "Recovery key envelope is invalid." }
        val pubKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(pubBytes))

        val dek = ByteArray(DEK_BYTES).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val rsaCipher = Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsaCipher.init(Cipher.ENCRYPT_MODE, pubKey, OAEP_SPEC)
        val wrappedDek = rsaCipher.doFinal(dek)

        val headerLen = MAGIC_SDAR.size + 1 + 4 + envBytes.size + 4 + wrappedDek.size + IV_LEN
        val header =
            ByteBuffer
                .allocate(headerLen)
                .apply {
                    put(MAGIC_SDAR)
                    put(VERSION_V2)
                    putInt(envBytes.size)
                    put(envBytes)
                    putInt(wrappedDek.size)
                    put(wrappedDek)
                    put(iv)
                }.array()

        val aesCipher = Cipher.getInstance("AES/GCM/NoPadding")
        aesCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        aesCipher.updateAAD(header)
        val ciphertext = aesCipher.doFinal(plaintext)
        dek.fill(0)
        return header + ciphertext
    }

    fun decryptWithPassphrase(
        archiveBytes: ByteArray,
        passphrase: String,
    ): ByteArray {
        require(archiveBytes.size <= MAX_ARCHIVE_BYTES) { "Backup archive exceeds maximum safe size." }
        val minHeader = MAGIC_SDAR.size + 1 + 4 + 4 + IV_LEN + 16
        require(archiveBytes.size > minHeader) { "Backup archive is truncated or invalid." }
        val buf = ByteBuffer.wrap(archiveBytes)
        val magic = ByteArray(MAGIC_SDAR.size).also { buf.get(it) }
        require(magic.contentEquals(MAGIC_SDAR)) { "Not a portable SDAR recovery archive." }
        val version = buf.get()
        require(version == VERSION_V2) { "Unsupported SDAR archive version: $version" }

        val envLen = buf.int
        require(envLen in 32..MAX_ENVELOPE_BYTES && envLen < buf.remaining()) { "Invalid recovery envelope length." }
        val envBytes = ByteArray(envLen).also { buf.get(it) }

        val wrappedLen = buf.int
        require(wrappedLen in 64..MAX_WRAPPED_DEK_BYTES && wrappedLen < buf.remaining()) { "Invalid wrapped key length." }
        val wrappedDek = ByteArray(wrappedLen).also { buf.get(it) }

        require(buf.remaining() > IV_LEN + 16) { "Archive ciphertext is truncated." }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val headerEnd = buf.position()
        val ciphertext = ByteArray(buf.remaining()).also { buf.get(it) }
        val header = archiveBytes.copyOfRange(0, headerEnd)

        val privBytes = PortableArchiveCrypto.decrypt(envBytes, passphrase)
        val privKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(privBytes))
        privBytes.fill(0)

        val rsaCipher = Cipher.getInstance("RSA/ECB/OAEPPadding")
        rsaCipher.init(Cipher.DECRYPT_MODE, privKey, OAEP_SPEC)
        val dek = rsaCipher.doFinal(wrappedDek)

        val aesCipher = Cipher.getInstance("AES/GCM/NoPadding")
        aesCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        aesCipher.updateAAD(header)
        val plaintext = aesCipher.doFinal(ciphertext)
        dek.fill(0)
        return plaintext
    }
}
