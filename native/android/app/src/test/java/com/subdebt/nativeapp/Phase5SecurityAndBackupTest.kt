package com.subdebt.nativeapp

import com.subdebt.nativeapp.cloud.CloudBackupProvider
import com.subdebt.nativeapp.cloud.CloudProviderCapability
import com.subdebt.nativeapp.cloud.CloudRemoteSnapshotMeta
import com.subdebt.nativeapp.security.AppLockManager
import com.subdebt.nativeapp.security.PinHasher
import com.subdebt.nativeapp.security.PortableArchiveCrypto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5SecurityAndBackupTest {
    @Test
    fun pinHasherVerifiesAndRejectsWrongPin() {
        val env = PinHasher.hashPin("4826", iterations = 60_000)
        assertTrue(PinHasher.verifyPin("4826", env))
        assertFalse(PinHasher.verifyPin("1111", env))
    }

    @Test
    fun appLockTimeoutCooldownAndStaleCallbackRejected() {
        var nowMs = 1_000L
        val mgr = AppLockManager { nowMs }
        mgr.configure(enabled = true, timeoutSeconds = 30, lockImmediately = false)
        val genBeforeBg = mgr.state.value.sessionGeneration

        mgr.onAppBackgrounded()
        nowMs += 31_000L
        mgr.onAppResumed()
        assertTrue(mgr.state.value.isLocked)
        assertFalse(mgr.unlockWithGeneration(genBeforeBg))

        mgr.recordFailedAttempt()
        mgr.recordFailedAttempt()
        mgr.recordFailedAttempt()
        assertTrue(mgr.isInCooldown())
        assertFalse(mgr.unlockWithGeneration(mgr.state.value.sessionGeneration))

        nowMs += 6_000L
        assertFalse(mgr.isInCooldown())
        assertTrue(mgr.unlockWithGeneration(mgr.state.value.sessionGeneration))
    }

    @Test
    fun portableArchiveRoundTripAndCorruptRejection() {
        val payload = "{\"synthetic\":true}".toByteArray(Charsets.UTF_8)
        val encrypted = PortableArchiveCrypto.encrypt(payload, "correct-horse-battery", iterations = 60_000)
        val decrypted = PortableArchiveCrypto.decrypt(encrypted, "correct-horse-battery")
        assertArrayEquals(payload, decrypted)

        val wrongPass = runCatching { PortableArchiveCrypto.decrypt(encrypted, "wrong-passphrase") }
        assertTrue(wrongPass.isFailure)

        val truncated = encrypted.copyOfRange(0, 12)
        assertTrue(runCatching { PortableArchiveCrypto.decrypt(truncated, "correct-horse-battery") }.isFailure)
    }

    @Test
    fun fakeCloudProviderHandlesOfflineAndDisconnectSafely() =
        runTest {
            val provider = FakeCloudProvider(offline = true)
            assertTrue(provider.uploadEncryptedSnapshot("b.sdbk", byteArrayOf(1, 2), 1L).isFailure)
            provider.offline = false
            val uploaded = provider.uploadEncryptedSnapshot("b.sdbk", byteArrayOf(1, 2), 5L).getOrThrow()
            assertEquals(5L, uploaded.revision)
            assertTrue(provider.disconnect().isSuccess)
            assertEquals(1, provider.remoteItems.size)
        }

    private class FakeCloudProvider(
        var offline: Boolean,
    ) : CloudBackupProvider {
        val remoteItems = mutableListOf<CloudRemoteSnapshotMeta>()
        override val capability = CloudProviderCapability("fake", "Fake Cloud", true)

        override suspend fun uploadEncryptedSnapshot(
            fileName: String,
            encryptedBytes: ByteArray,
            revision: Long,
        ): Result<CloudRemoteSnapshotMeta> =
            if (offline) {
                Result.failure(IllegalStateException("offline"))
            } else {
                val meta = CloudRemoteSnapshotMeta("id-${remoteItems.size + 1}", fileName, revision, 1L, encryptedBytes.size.toLong())
                remoteItems.add(meta)
                Result.success(meta)
            }

        override suspend fun listRemoteSnapshots(): Result<List<CloudRemoteSnapshotMeta>> = Result.success(remoteItems.toList())

        override suspend fun downloadSnapshot(snapshotId: String): Result<ByteArray> = Result.success(byteArrayOf())

        override suspend fun deleteRemoteSnapshot(snapshotId: String): Result<Unit> {
            remoteItems.removeAll { it.snapshotId == snapshotId }
            return Result.success(Unit)
        }

        override suspend fun disconnect(): Result<Unit> = Result.success(Unit)
    }
}
