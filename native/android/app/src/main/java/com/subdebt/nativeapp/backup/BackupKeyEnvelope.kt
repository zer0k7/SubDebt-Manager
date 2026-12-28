package com.subdebt.nativeapp.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object BackupKeyEnvelope {
    val MAGIC_AUTO: ByteArray = "SDAB".toByteArray(Charsets.US_ASCII)
    const val AUTO_VERSION: Byte = 1
    const val KEY_ALIAS_AUTO_BACKUP = "subdebt_backup_auto_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val MAX_ARCHIVE_BYTES = 64 * 1024 * 1024

    fun isDeviceBoundAutoArchive(bytes: ByteArray): Boolean =
        bytes.size > MAGIC_AUTO.size + 1 + IV_LEN + 16 &&
            bytes.copyOfRange(0, MAGIC_AUTO.size).contentEquals(MAGIC_AUTO)

    fun isPortablePassphraseArchive(bytes: ByteArray): Boolean =
        bytes.size > 4 && bytes.copyOfRange(0, 4).contentEquals("SDBK".toByteArray(Charsets.US_ASCII))

    fun encryptUnattended(plaintext: ByteArray): ByteArray {
        require(plaintext.size <= MAX_ARCHIVE_BYTES) { "Backup exceeds safe size limit." }
        val key = getOrCreateAutoKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val header =
            ByteBuffer
                .allocate(MAGIC_AUTO.size + 1 + iv.size)
                .apply {
                    put(MAGIC_AUTO)
                    put(AUTO_VERSION)
                    put(iv)
                }.array()
        cipher.updateAAD(header)
        return header + cipher.doFinal(plaintext)
    }

    fun decryptUnattended(archiveBytes: ByteArray): ByteArray {
        require(archiveBytes.size <= MAX_ARCHIVE_BYTES) { "Backup exceeds safe size limit." }
        val headerLen = MAGIC_AUTO.size + 1 + IV_LEN
        require(archiveBytes.size > headerLen + 16) { "Automatic backup file is truncated." }
        val buf = ByteBuffer.wrap(archiveBytes)
        val magic = ByteArray(MAGIC_AUTO.size).also { buf.get(it) }
        require(magic.contentEquals(MAGIC_AUTO)) { "Not a SubDebt automatic backup." }
        val version = buf.get()
        require(version == AUTO_VERSION) { "Unsupported automatic backup version: $version" }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val ct = ByteArray(archiveBytes.size - headerLen).also { buf.get(it) }
        val header = archiveBytes.copyOfRange(0, headerLen)
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val key =
            keyStore.getKey(KEY_ALIAS_AUTO_BACKUP, null) as? SecretKey
                ?: throw IllegalStateException(
                    "This device's automatic backup key is unavailable. Use a passphrase-protected portable backup to restore on a new phone.",
                )
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        return cipher.doFinal(ct)
    }

    fun verifyHeaderAndSize(bytes: ByteArray): Boolean {
        val minLen = MAGIC_AUTO.size + 1 + IV_LEN + 16
        return bytes.size > minLen && isDeviceBoundAutoArchive(bytes)
    }

    private fun getOrCreateAutoKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS_AUTO_BACKUP, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec =
            KeyGenParameterSpec
                .Builder(
                    KEY_ALIAS_AUTO_BACKUP,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false)
                .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }
}
