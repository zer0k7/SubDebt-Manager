package com.subdebt.nativeapp.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VerifiedLocalSnapshotMeta(
    val id: String,
    val fileName: String,
    val byteSize: Long,
    val sha256Hex: String,
    val dbRevision: Long,
    val createdAtEpochMs: Long,
)

object LocalSnapshotStore {
    const val KEY_ALIAS_LOCAL_SNAPSHOT = "subdebt_local_snap_v1"
    private val MAGIC = "SDLS".toByteArray(Charsets.US_ASCII)
    private const val VERSION: Byte = 1
    private const val IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun writeEncryptedSnapshot(
        snapshotsDir: File,
        snapshotId: String,
        plaintextPayload: ByteArray,
        dbRevision: Long,
        createdAtEpochMs: Long,
        retentionCount: Int = 5,
        sealOverride: ((ByteArray, String) -> ByteArray)? = null,
    ): VerifiedLocalSnapshotMeta {
        snapshotsDir.mkdirs()
        val fileName = "$snapshotId.snap"
        val sealed = sealOverride?.invoke(plaintextPayload, snapshotId) ?: sealWithKeystore(plaintextPayload, snapshotId)
        val tmpFile = File(snapshotsDir, "$fileName.tmp")
        val targetFile = File(snapshotsDir, fileName)
        tmpFile.writeBytes(sealed)
        val sha = sha256Hex(sealed)
        if (!tmpFile.renameTo(targetFile)) {
            targetFile.writeBytes(sealed)
            tmpFile.delete()
        }
        val readBack = targetFile.readBytes()
        require(readBack.size == sealed.size && sha256Hex(readBack) == sha) { "Local snapshot integrity check failed." }
        pruneOldSnapshots(snapshotsDir, retentionCount, fileName)
        return VerifiedLocalSnapshotMeta(snapshotId, fileName, readBack.size.toLong(), sha, dbRevision, createdAtEpochMs)
    }

    fun readEncryptedSnapshot(
        snapshotsDir: File,
        snapshotId: String,
        expectedSha256Hex: String? = null,
        openOverride: ((ByteArray, String) -> ByteArray)? = null,
    ): ByteArray {
        val safeName = "$snapshotId.snap"
        require(!safeName.contains("..")) { "Invalid snapshot ID." }
        val file = File(snapshotsDir, safeName)
        require(file.exists() && file.length() > 0L) { "Local snapshot bytes are missing on disk." }
        val raw = file.readBytes()
        if (expectedSha256Hex != null) {
            require(sha256Hex(raw).equals(expectedSha256Hex, ignoreCase = true)) { "Local snapshot checksum mismatch." }
        }
        return openOverride?.invoke(raw, snapshotId) ?: openWithKeystore(raw, snapshotId)
    }

    fun hasRecoverableSnapshotBytes(
        snapshotsDir: File,
        snapshotId: String,
    ): Boolean {
        val file = File(snapshotsDir, "$snapshotId.snap")
        return file.exists() && file.length() > 32L
    }

    private fun pruneOldSnapshots(
        dir: File,
        keepCount: Int,
        newestFileName: String,
    ) {
        if (keepCount <= 0) return
        val files =
            dir
                .listFiles { f -> f.isFile && f.name.endsWith(".snap") }
                ?.sortedByDescending { it.lastModified() }
                ?: return
        files.drop(keepCount).forEach { old ->
            if (old.name != newestFileName) old.delete()
        }
    }

    private fun sealWithKeystore(
        plaintext: ByteArray,
        snapshotId: String,
    ): ByteArray {
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val header =
            ByteBuffer
                .allocate(MAGIC.size + 1 + iv.size)
                .apply {
                    put(MAGIC)
                    put(VERSION)
                    put(iv)
                }.array()
        cipher.updateAAD(header + snapshotId.toByteArray(Charsets.UTF_8))
        return header + cipher.doFinal(plaintext)
    }

    private fun openWithKeystore(
        raw: ByteArray,
        snapshotId: String,
    ): ByteArray {
        val headerLen = MAGIC.size + 1 + IV_LEN
        require(raw.size > headerLen + 16) { "Local snapshot file is truncated." }
        val buf = ByteBuffer.wrap(raw)
        val magic = ByteArray(MAGIC.size).also { buf.get(it) }
        require(magic.contentEquals(MAGIC)) { "Unsupported local snapshot format." }
        require(buf.get() == VERSION) { "Unsupported local snapshot version." }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val ct = ByteArray(buf.remaining()).also { buf.get(it) }
        val header = raw.copyOfRange(0, headerLen)
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val key =
            ks.getKey(KEY_ALIAS_LOCAL_SNAPSHOT, null) as? SecretKey
                ?: throw IllegalStateException("Local snapshot key unavailable on this installation.")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header + snapshotId.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(ct)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS_LOCAL_SNAPSHOT, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        kg.init(
            KeyGenParameterSpec
                .Builder(
                    KEY_ALIAS_LOCAL_SNAPSHOT,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return kg.generateKey()
    }

    fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
