package com.subdebt.nativeapp

import com.subdebt.nativeapp.backup.BackupSchedulePolicy
import com.subdebt.nativeapp.cloud.DriveAuthRequiredException
import com.subdebt.nativeapp.cloud.DriveHttpResponse
import com.subdebt.nativeapp.cloud.DriveHttpTransport
import com.subdebt.nativeapp.cloud.DriveQuotaExceededException
import com.subdebt.nativeapp.cloud.DriveRetryableException
import com.subdebt.nativeapp.cloud.GoogleDriveAppDataProvider
import com.subdebt.nativeapp.data.DomainAutoBackupRun
import com.subdebt.nativeapp.security.AppLockManager
import com.subdebt.nativeapp.security.PinHasher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class Phase51BackupAndDriveTest {
    @Test
    fun folderScheduleDefaultsToNextWindowAndIdempotency() {
        val zone = ZoneId.of("Asia/Kolkata")
        val before10Pm = ZonedDateTime.of(2027, 1, 10, 20, 0, 0, 0, zone).toInstant().toEpochMilli()
        val delay = BackupSchedulePolicy.nextTriggerDelayMs(before10Pm, 22, 0, zone, alreadyVerifiedToday = false)
        assertEquals(7_200_000L, delay)

        val after10PmUnverified = ZonedDateTime.of(2027, 1, 10, 23, 0, 0, 0, zone).toInstant().toEpochMilli()
        val catchUp = BackupSchedulePolicy.nextTriggerDelayMs(after10PmUnverified, 22, 0, zone, alreadyVerifiedToday = false)
        assertEquals(15_000L, catchUp)

        val after10PmVerified = BackupSchedulePolicy.nextTriggerDelayMs(after10PmUnverified, 22, 0, zone, alreadyVerifiedToday = true)
        assertTrue(after10PmVerified > 20L * 3_600_000L)

        val name = BackupSchedulePolicy.buildFileName(before10Pm, "ab12cd34", zone)
        assertEquals("SubDebt-2027-01-10-2000-ab12cd.sdbk", name)
    }

    @Test
    fun retentionPrunesOnlyOldVerifiedOwnedRuns() {
        val destId = "folder:1111111111111111"
        val runs =
            (1..5).map { d ->
                DomainAutoBackupRun(
                    id = "r$d",
                    destinationKind = "folder",
                    destinationId = destId,
                    scheduleDay = "2027-01-0$d",
                    scheduleGeneration = 1L,
                    isManual = false,
                    fileName = "SubDebt-2027-01-0$d-2200-x.sdbk",
                    docUriHash = "h$d",
                    remoteOrDocRef = "content://doc/$d",
                    manifestSha256 = "m$d",
                    dbRevision = d.toLong(),
                    byteSize = 100L,
                    status = "succeeded",
                    createdAtEpochMs = d * 1000L,
                )
            }
        val toPrune = BackupSchedulePolicy.selectRunsToPrune(runs, destId, retentionCount = 3, newestVerifiedId = "r5")
        assertEquals(listOf("r2", "r1"), toPrune.map { it.id })
        assertTrue(BackupSchedulePolicy.selectRunsToPrune(runs, destId, retentionCount = 0, newestVerifiedId = "r5").isEmpty())
        assertTrue(
            BackupSchedulePolicy.selectRunsToPrune(runs, "folder:2222222222222222", retentionCount = 1, newestVerifiedId = "r5").isEmpty(),
        )
    }

    @Test
    fun googleDriveProviderHandlesPagingAuthRetryAndDisconnect() =
        runTest {
            val calls = mutableListOf<String>()
            val fakeTransport =
                object : DriveHttpTransport {
                    override fun request(
                        method: String,
                        url: String,
                        headers: Map<String, String>,
                        body: ByteArray?,
                    ): DriveHttpResponse {
                        calls += "$method:$url"
                        return when {
                            method == "GET" && !url.contains("pageToken") ->
                                DriveHttpResponse(
                                    200,
                                    """{"nextPageToken":"p2","files":[{"id":"f1","name":"b1.sdbk","modifiedTime":"2027-01-10T10:00:00Z","size":"120","appProperties":{"subdebtRevision":"4"}}]}"""
                                        .toByteArray(),
                                )
                            method == "GET" && url.contains("pageToken=p2") ->
                                DriveHttpResponse(
                                    200,
                                    """{"files":[{"id":"f2","name":"b2.sdbk","modifiedTime":"2027-01-09T10:00:00Z","size":"110"}]}"""
                                        .toByteArray(),
                                )
                            else -> DriveHttpResponse(404, ByteArray(0))
                        }
                    }
                }
            var disconnected = false
            val provider =
                GoogleDriveAppDataProvider(
                    oauthRegistered = true,
                    tokenProvider = { "tok" },
                    transport = fakeTransport,
                    onDisconnect = { disconnected = true },
                )
            val list = provider.listRemoteSnapshots().getOrThrow()
            assertEquals(2, list.size)
            assertEquals(4L, list[0].revision)
            provider.disconnect().getOrThrow()
            assertTrue(disconnected)
            assertTrue(calls.none { it.startsWith("DELETE:") })

            val authFail =
                GoogleDriveAppDataProvider(
                    oauthRegistered = true,
                    tokenProvider = { "expired" },
                    transport =
                        object : DriveHttpTransport {
                            override fun request(
                                method: String,
                                url: String,
                                headers: Map<String, String>,
                                body: ByteArray?,
                            ) = DriveHttpResponse(401, """{"error":"invalid_token"}""".toByteArray())
                        },
                )
            assertTrue(authFail.listRemoteSnapshots().exceptionOrNull() is DriveAuthRequiredException)

            val quotaFail =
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
                            ) = DriveHttpResponse(403, """{"error":"storageQuotaExceeded"}""".toByteArray())
                        },
                )
            assertTrue(quotaFail.listRemoteSnapshots().exceptionOrNull() is DriveQuotaExceededException)

            val retryFail =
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
                            ) = DriveHttpResponse(429, ByteArray(0))
                        },
                )
            assertTrue(retryFail.listRemoteSnapshots().exceptionOrNull() is DriveRetryableException)
        }

    @Test
    fun pinEnvelopeSurvivesProcessRecreationFailLocked() {
        val env = PinHasher.hashPin("4826", iterations = 60_000)
        assertTrue(PinHasher.verifyPin("4826", env))
        assertFalse(PinHasher.verifyPin("0000", env))

        val recreated = AppLockManager()
        recreated.configure(enabled = true, timeoutSeconds = 0, lockImmediately = true)
        assertTrue(recreated.state.value.isLocked)
        val gen = recreated.state.value.sessionGeneration
        assertTrue(recreated.unlockWithGeneration(gen))
        assertFalse(recreated.state.value.isLocked)
    }
}
