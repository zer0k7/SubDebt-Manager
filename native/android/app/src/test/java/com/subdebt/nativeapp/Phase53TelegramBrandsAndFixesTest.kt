package com.subdebt.nativeapp

import com.subdebt.nativeapp.backup.LocalSnapshotStore
import com.subdebt.nativeapp.brands.BrandCatalog
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.brands.BrandRole
import com.subdebt.nativeapp.cloud.DriveAmbiguousMatchException
import com.subdebt.nativeapp.cloud.DriveHttpResponse
import com.subdebt.nativeapp.cloud.DriveHttpTransport
import com.subdebt.nativeapp.cloud.GoogleDriveAppDataProvider
import com.subdebt.nativeapp.data.OfficialLinks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class Phase53TelegramBrandsAndFixesTest {
    @Test
    fun officialTelegramConfigMatchesOwnerIdentity() {
        assertEquals("SubDebt Manager", OfficialLinks.TELEGRAM_CHANNEL_NAME)
        assertEquals("@subdebtapp", OfficialLinks.TELEGRAM_HANDLE)
        assertEquals("https://t.me/subdebtapp", OfficialLinks.TELEGRAM_PUBLIC_URL)
    }

    @Test
    fun brandCatalogHasUniqueIdsAndNoExactAliasCollisions() {
        val ids = BrandCatalog.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)

        val seenAliases = mutableMapOf<String, String>()
        BrandCatalog.entries.forEach { entry ->
            entry.exactAliases.forEach { raw ->
                val norm = BrandResolver.normalize(raw)
                val existing = seenAliases.put(norm, entry.id)
                assertNull("Alias collision for '$norm' between $existing and ${entry.id}", existing)
            }
        }
    }

    @Test
    fun brandResolverKeepsIssuerProductNetworkAndServiceSeparate() {
        assertEquals("bank_jk", BrandResolver.resolve(displayName = "Jammu and Kashmir Bank").id)
        assertEquals("bank_jk", BrandResolver.resolve(displayName = "J&K Bank").id)
        assertEquals("generic_bank", BrandResolver.resolve(displayName = "JK Traders").id)
        assertEquals("generic_bank", BrandResolver.resolve(displayName = "My Bank").id)

        val kotak811 = BrandResolver.resolve(displayName = "Kotak 811")
        assertEquals("prod_kotak_811", kotak811.id)
        assertEquals(BrandRole.PRODUCT, kotak811.role)
        assertEquals("bank_kotak", kotak811.parentIssuerId)

        assertEquals("bank_sbi", BrandResolver.resolve(displayName = "SBI").id)
        assertEquals("issuer_sbi_card", BrandResolver.resolve(displayName = "SBI Card").id)

        val hdfcMaster = BrandResolver.resolveCard(issuerName = "HDFC Bank", networkName = "Mastercard")
        assertEquals("bank_hdfc", hdfcMaster.issuer.id)
        assertEquals("net_mastercard", hdfcMaster.network?.id)

        val hdfcNoNet = BrandResolver.resolveCard(issuerName = "HDFC Bank", networkName = null)
        assertEquals("bank_hdfc", hdfcNoNet.issuer.id)
        assertNull(hdfcNoNet.network)

        val rupayOnly = BrandResolver.resolveCard(issuerName = null, networkName = "RuPay")
        assertEquals("generic_card", rupayOnly.issuer.id)
        assertEquals("net_rupay", rupayOnly.network?.id)

        assertEquals("prod_chatgpt_plus", BrandResolver.resolve(displayName = "ChatGPT Plus").id)
        assertEquals("prod_google_one", BrandResolver.resolve(displayName = "Google One").id)
        assertEquals("prod_youtube_premium", BrandResolver.resolve(displayName = "YouTube Premium").id)
        assertEquals("prod_amazon_prime", BrandResolver.resolve(displayName = "Amazon Prime").id)
        assertEquals("bank_slice_sfb", BrandResolver.resolve(overrideBrandId = "bank_slice_sfb", displayName = "Custom Name").id)
    }

    @Test
    fun localSnapshotStoreWritesVerifiesAndDetectsTamper() {
        val dir = Files.createTempDirectory("local_snap_test").toFile()
        try {
            val payload = "snapshot-payload-v7".toByteArray()
            val meta =
                LocalSnapshotStore.writeEncryptedSnapshot(
                    snapshotsDir = dir,
                    snapshotId = "s1",
                    plaintextPayload = payload,
                    dbRevision = 9L,
                    createdAtEpochMs = 1000L,
                    retentionCount = 2,
                    sealOverride = { b, _ -> ByteArray(40) { 1 } + b },
                )
            val restored =
                LocalSnapshotStore.readEncryptedSnapshot(
                    snapshotsDir = dir,
                    snapshotId = "s1",
                    expectedSha256Hex = meta.sha256Hex,
                    openOverride = { raw, _ -> raw.copyOfRange(40, raw.size) },
                )
            assertEquals(String(payload), String(restored))
            assertTrue(
                runCatching {
                    LocalSnapshotStore.readEncryptedSnapshot(dir, "s1", "deadbeef", { r, _ -> r })
                }.isFailure,
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun driveExactAppPropertiesDistinguishesSameSuffixAndRejectsAmbiguity() =
        runTest {
            val opA = "op-alpha-123456"
            val opB = "op-beta-123456"
            val queries = mutableListOf<String>()

            val distinctProvider =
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
                            ): DriveHttpResponse {
                                queries += url
                                if (method == "GET" && url.contains("subdebtOpId")) {
                                    return DriveHttpResponse(
                                        200,
                                        """{"files":[{"id":"id-beta","name":"b-123456.sdbk","size":"10","appProperties":{"subdebtOpId":"$opB","subdebtRevision":"2"}}]}"""
                                            .toByteArray(),
                                    )
                                }
                                return DriveHttpResponse(
                                    200,
                                    """{"id":"id-alpha","name":"a-123456.sdbk","size":"4","sha256Checksum":"9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08"}"""
                                        .toByteArray(),
                                )
                            }
                        },
                )
            val res = distinctProvider.uploadWithOperationId("a-123456.sdbk", "test".toByteArray(), 3L, opA).getOrThrow()
            assertEquals("id-alpha", res.snapshotId)
            assertTrue(queries.first().contains("appProperties"))

            val ambiguousProvider =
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
                            ) = DriveHttpResponse(
                                200,
                                """{"files":[{"id":"d1","name":"x.sdbk","appProperties":{"subdebtOpId":"$opA"}},{"id":"d2","name":"y.sdbk","appProperties":{"subdebtOpId":"$opA"}}]}"""
                                    .toByteArray(),
                            )
                        },
                )
            assertTrue(
                ambiguousProvider
                    .uploadWithOperationId(
                        "x.sdbk",
                        "test".toByteArray(),
                        3L,
                        opA,
                    ).exceptionOrNull() is DriveAmbiguousMatchException,
            )
        }
}
