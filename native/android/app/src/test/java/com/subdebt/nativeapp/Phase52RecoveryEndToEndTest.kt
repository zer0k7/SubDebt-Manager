package com.subdebt.nativeapp

import com.subdebt.nativeapp.backup.BackupSchedulePolicy
import com.subdebt.nativeapp.backup.PortableBackupWriter
import com.subdebt.nativeapp.backup.PortableBuildResult
import com.subdebt.nativeapp.backup.PortableRecoveryArchive
import com.subdebt.nativeapp.backup.PortableRestoreApplier
import com.subdebt.nativeapp.backup.PortableWalletBundle
import com.subdebt.nativeapp.backup.PortableWalletBundleCodec
import com.subdebt.nativeapp.backup.PortableWalletEntry
import com.subdebt.nativeapp.backup.PortableWalletMediaEntry
import com.subdebt.nativeapp.cloud.DriveAuthRequiredException
import com.subdebt.nativeapp.cloud.DriveHttpResponse
import com.subdebt.nativeapp.cloud.DriveHttpTransport
import com.subdebt.nativeapp.cloud.DriveQuotaExceededException
import com.subdebt.nativeapp.cloud.DriveRetryableException
import com.subdebt.nativeapp.cloud.GoogleDriveAppDataProvider
import com.subdebt.nativeapp.data.DomainUpsertWalletItemRequest
import com.subdebt.nativeapp.data.DomainWalletMedia
import com.subdebt.nativeapp.security.SealedSecretEnvelope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64

class Phase52RecoveryEndToEndTest {
    @Test
    fun lostPhoneARecoversCompleteDataReceiptsAndWalletOnCleanPhoneB() {
        val phoneAReceipts = Files.createTempDirectory("phoneA_rcpt").toFile()
        val phoneAMedia = Files.createTempDirectory("phoneA_wm").toFile()
        val phoneBReceipts = Files.createTempDirectory("phoneB_rcpt").toFile()
        val phoneBMedia = Files.createTempDirectory("phoneB_wm").toFile()

        try {
            val passphrase = "correct-horse-battery-staple"
            val setupA = PortableRecoveryArchive.createRecoverySetup(passphrase, nowMs = 1000L, kdfIterations = 60_000)

            val receiptBytes = "synthetic-receipt-png-bytes".toByteArray()
            File(phoneAReceipts, "rcpt1.bin").writeBytes(receiptBytes)

            val walletPhotoBytes = "synthetic-front-card-photo".toByteArray()
            val walletBundle =
                PortableWalletBundle(
                    items =
                        listOf(
                            PortableWalletEntry("w1", "card", "Salary Debit", "HDFC", "4321", "ref-only-note", false, false, 100L, 200L),
                        ),
                    media =
                        listOf(
                            PortableWalletMediaEntry("m1", "w1", "front", "image/jpeg", walletPhotoBytes, 200L),
                        ),
                    preparedAtEpochMs = 200L,
                )
            val walletFileA = File(phoneAMedia, PortableBackupWriter.WALLET_BUNDLE_FILE_NAME)
            walletFileA.writeText(PortableWalletBundleCodec.sealBundle(walletBundle, setupA), Charsets.UTF_8)

            val basePayload =
                """
                {
                  "format": "subdebt_native_backup_v2",
                  "schema_version": 7,
                  "db_revision": 12,
                  "raw_tables": {
                    "receipt_attachments": [["rcpt1", "evt1", "receipts/rcpt1.bin", "image/png", ${receiptBytes.size}, "Dinner", 500]]
                  }
                }
                """.trimIndent()

            val built =
                PortableBackupWriter.buildPortableArchiveWithSetup(
                    baseJsonPayload = basePayload,
                    dbRevision = 12L,
                    setup = setupA,
                    includeWalletRequested = true,
                    walletBundleFile = walletFileA,
                    walletBundleRev = 3L,
                    walletBundleItemCount = 1,
                    walletBundleUpdatedMs = 200L,
                    walletBundleStale = false,
                    receiptsDir = phoneAReceipts,
                ) as PortableBuildResult.Ready

            assertTrue(PortableRecoveryArchive.isSdarV2Archive(built.archiveBytes))
            assertTrue(built.includesWallet)
            assertFalse(built.isPartialWallet)

            val wireBytesCopy = built.archiveBytes.copyOf()
            phoneAReceipts.deleteRecursively()
            phoneAMedia.deleteRecursively()

            val wrong = runCatching { PortableRecoveryArchive.decryptWithPassphrase(wireBytesCopy, "wrong-passphrase") }
            assertTrue(wrong.isFailure)

            val tampered = wireBytesCopy.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
            assertTrue(runCatching { PortableRecoveryArchive.decryptWithPassphrase(tampered, passphrase) }.isFailure)

            val recoveredJson = PortableRecoveryArchive.decryptWithPassphrase(wireBytesCopy, passphrase).toString(Charsets.UTF_8)
            val restoredReceipts = PortableRestoreApplier.restoreEmbeddedReceipts(recoveredJson, phoneBReceipts)
            assertEquals(1, restoredReceipts)
            assertArrayEquals(receiptBytes, File(phoneBReceipts, "rcpt1.bin").readBytes())

            val recoveredWallet = PortableRestoreApplier.extractPortableWalletBundle(recoveredJson, passphrase)!!
            val savedItems = mutableListOf<DomainUpsertWalletItemRequest>()
            val savedMedia = mutableListOf<DomainWalletMedia>()
            val pair =
                PortableRestoreApplier.reprotectAndStoreWallet(
                    bundle = recoveredWallet,
                    walletMediaDir = phoneBMedia,
                    sealField = { bytes, aad ->
                        SealedSecretEnvelope(
                            Base64.getEncoder().encodeToString(bytes),
                            "ivB",
                            "phoneB_key_v1",
                            aad.hashCode().coerceAtLeast(1),
                        )
                    },
                    sealMedia = { bytes, _ ->
                        SealedSecretEnvelope(Base64.getEncoder().encodeToString(bytes), "ivBm", "phoneB_media_v1", 1)
                    },
                    upsertItem = { savedItems += it },
                    insertMedia = { savedMedia += it },
                )
            assertEquals(1 to 1, pair)
            assertEquals("phoneB_key_v1", savedItems[0].keyAlias)
            val reprotectedMedia = Base64.getDecoder().decode(File(phoneBMedia, savedMedia[0].relativePath).readText(Charsets.UTF_8))
            assertArrayEquals(walletPhotoBytes, reprotectedMedia)

            val rotated =
                PortableRecoveryArchive.rotateRecoveryPassphrase(
                    setupA,
                    passphrase,
                    "new-recovery-secret",
                    3000L,
                    kdfIterations = 60_000,
                )
            assertEquals(setupA.protectionVersion + 1, rotated.protectionVersion)
            assertFalse(
                BackupSchedulePolicy.shouldSkipDriveUpload(
                    lastVerifiedRev = 12L,
                    currentDbRev = 12L,
                    lastArchiveFormat = "SDAR_V2",
                    currentArchiveFormat = "SDAR_V2",
                    lastProtectionVersion = setupA.protectionVersion,
                    currentProtectionVersion = rotated.protectionVersion,
                    lastIncludesWallet = true,
                    currentIncludesWallet = true,
                    lastWalletBundleRev = 3L,
                    currentWalletBundleRev = 3L,
                    lastReceiptRev = built.receiptRev,
                    currentReceiptRev = built.receiptRev,
                    remoteCopyStillExists = true,
                ),
            )
            assertFalse(
                BackupSchedulePolicy.shouldSkipDriveUpload(
                    lastVerifiedRev = 12L,
                    currentDbRev = 12L,
                    lastArchiveFormat = "SDAB_V1",
                    currentArchiveFormat = "SDAR_V2",
                    lastProtectionVersion = 2,
                    currentProtectionVersion = 2,
                    lastIncludesWallet = true,
                    currentIncludesWallet = true,
                    lastWalletBundleRev = 3L,
                    currentWalletBundleRev = 3L,
                    lastReceiptRev = built.receiptRev,
                    currentReceiptRev = built.receiptRev,
                    remoteCopyStillExists = true,
                ),
            )
        } finally {
            phoneAReceipts.deleteRecursively()
            phoneAMedia.deleteRecursively()
            phoneBReceipts.deleteRecursively()
            phoneBMedia.deleteRecursively()
        }
    }

    @Test
    fun staleWalletProducesPartialStatusWithoutDroppingSafeDefaults() {
        val setup = PortableRecoveryArchive.createRecoverySetup("strong-passphrase", 1000L, kdfIterations = 60_000)
        val res =
            PortableBackupWriter.buildPortableArchiveWithSetup(
                baseJsonPayload = """{"format":"subdebt_native_backup_v2","schema_version":7,"db_revision":1,"raw_tables":{}}""",
                dbRevision = 1L,
                setup = setup,
                includeWalletRequested = true,
                walletBundleFile = null,
                walletBundleRev = 0L,
                walletBundleItemCount = 0,
                walletBundleUpdatedMs = null,
                walletBundleStale = true,
                receiptsDir = null,
            ) as PortableBuildResult.Ready
        assertFalse(res.includesWallet)
        assertTrue(res.isPartialWallet)
        assertTrue(res.statusNote?.contains("Unlock to refresh wallet backup") == true)
    }

    @Test
    fun driveResumableUploadHandles308RateLimitQuotaAndReadBackVerification() =
        runTest {
            val payload = ByteArray(12_000) { (it % 251).toByte() }
            val sha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
            var step = 0
            val resumableProvider =
                GoogleDriveAppDataProvider(
                    oauthRegistered = true,
                    tokenProvider = { "tok" },
                    resumableThresholdBytes = 4_000,
                    chunkSizeBytes = 5_000,
                    transport =
                        object : DriveHttpTransport {
                            override fun request(
                                method: String,
                                url: String,
                                headers: Map<String, String>,
                                body: ByteArray?,
                            ): DriveHttpResponse =
                                when {
                                    method == "GET" && url.contains("spaces=appDataFolder") ->
                                        DriveHttpResponse(200, """{"files":[]}""".toByteArray())
                                    method == "POST" && url.contains("uploadType=resumable") ->
                                        DriveHttpResponse(200, ByteArray(0), mapOf("Location" to "https://upload.test/session/secret1"))
                                    method == "PUT" && step == 0 -> {
                                        step = 1
                                        DriveHttpResponse(308, ByteArray(0), mapOf("Range" to "bytes=0-4999"))
                                    }
                                    method == "PUT" && step == 1 -> {
                                        step = 2
                                        DriveHttpResponse(308, ByteArray(0), mapOf("Range" to "bytes=0-9999"))
                                    }
                                    method == "PUT" && step == 2 -> {
                                        DriveHttpResponse(
                                            200,
                                            """{"id":"drv-1","name":"b.sdbk","size":"${payload.size}","sha256Checksum":"$sha"}"""
                                                .toByteArray(),
                                        )
                                    }
                                    else -> DriveHttpResponse(500, ByteArray(0))
                                }
                        },
                )
            val meta = resumableProvider.uploadWithOperationId("b.sdbk", payload, 5L, "op-resumable").getOrThrow()
            assertEquals("drv-1", meta.snapshotId)
            assertEquals(2, step)

            val rateLimit403 =
                GoogleDriveAppDataProvider(
                    oauthRegistered = true,
                    tokenProvider = { "tok" },
                    transport =
                        object : DriveHttpTransport {
                            override fun request(
                                method: String,
                                url: String,
                                headers: Map<String, String>,
                                body: ByteArray?,
                            ) = DriveHttpResponse(403, """{"error":{"errors":[{"reason":"rateLimitExceeded"}]}}""".toByteArray())
                        },
                )
            assertTrue(rateLimit403.listRemoteSnapshots().exceptionOrNull() is DriveRetryableException)

            val quota403 =
                GoogleDriveAppDataProvider(
                    oauthRegistered = true,
                    tokenProvider = { "tok" },
                    transport =
                        object : DriveHttpTransport {
                            override fun request(
                                method: String,
                                url: String,
                                headers: Map<String, String>,
                                body: ByteArray?,
                            ) = DriveHttpResponse(403, """{"error":{"errors":[{"reason":"storageQuotaExceeded"}]}}""".toByteArray())
                        },
                )
            assertTrue(quota403.listRemoteSnapshots().exceptionOrNull() is DriveQuotaExceededException)

            val consent403 =
                GoogleDriveAppDataProvider(
                    oauthRegistered = true,
                    tokenProvider = { "tok" },
                    transport =
                        object : DriveHttpTransport {
                            override fun request(
                                method: String,
                                url: String,
                                headers: Map<String, String>,
                                body: ByteArray?,
                            ) = DriveHttpResponse(403, """{"error":{"errors":[{"reason":"insufficientPermissions"}]}}""".toByteArray())
                        },
                )
            assertTrue(consent403.listRemoteSnapshots().exceptionOrNull() is DriveAuthRequiredException)
        }
}
