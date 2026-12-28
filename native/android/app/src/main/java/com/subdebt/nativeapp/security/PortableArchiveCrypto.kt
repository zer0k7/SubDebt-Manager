package com.subdebt.nativeapp.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object PortableArchiveCrypto {
    private val MAGIC = "SDBK".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val DEFAULT_ITERATIONS = 120_000
    private const val MAX_ARCHIVE_BYTES = 64 * 1024 * 1024
    private const val GCM_TAG_BITS = 128

    fun encrypt(
        plaintext: ByteArray,
        passphrase: String,
        iterations: Int = DEFAULT_ITERATIONS,
    ): ByteArray {
        require(passphrase.length >= 8) { "Passphrase must be at least 8 characters." }
        require(iterations in 60_000..500_000) { "KDF iterations out of safe bounds." }
        require(plaintext.size <= MAX_ARCHIVE_BYTES) { "Archive exceeds maximum safe size." }
        val salt = ByteArray(SALT_LEN).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val key = deriveAesKey(passphrase.toCharArray(), salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val header =
            ByteBuffer
                .allocate(MAGIC.size + 1 + 4 + SALT_LEN + IV_LEN)
                .apply {
                    put(MAGIC)
                    put(VERSION)
                    putInt(iterations)
                    put(salt)
                    put(iv)
                }.array()
        cipher.updateAAD(header)
        val ct = cipher.doFinal(plaintext)
        return header + ct
    }

    fun decrypt(
        archiveBytes: ByteArray,
        passphrase: String,
    ): ByteArray {
        require(archiveBytes.size <= MAX_ARCHIVE_BYTES) { "Archive exceeds maximum safe size." }
        val headerLen = MAGIC.size + 1 + 4 + SALT_LEN + IV_LEN
        require(archiveBytes.size > headerLen + 16) { "Archive is truncated or invalid." }
        val buf = ByteBuffer.wrap(archiveBytes)
        val magic = ByteArray(MAGIC.size).also { buf.get(it) }
        require(magic.contentEquals(MAGIC)) { "Unsupported backup file format." }
        val ver = buf.get()
        require(ver == VERSION) { "Unsupported backup version: $ver" }
        val iterations = buf.int
        require(iterations in 60_000..500_000) { "Backup KDF parameters are outside safe bounds." }
        val salt = ByteArray(SALT_LEN).also { buf.get(it) }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val ct = ByteArray(archiveBytes.size - headerLen).also { buf.get(it) }
        val header = archiveBytes.copyOfRange(0, headerLen)
        val key = deriveAesKey(passphrase.toCharArray(), salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        return cipher.doFinal(ct)
    }

    private fun deriveAesKey(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int,
    ): SecretKeySpec {
        val spec = PBEKeySpec(chars, salt, iterations, 256)
        try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
