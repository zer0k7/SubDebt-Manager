package com.subdebt.nativeapp

import com.subdebt.nativeapp.data.WhatsNewRegistry
import com.subdebt.nativeapp.updates.AppUpdateCoordinator
import com.subdebt.nativeapp.updates.DistributionPolicy
import com.subdebt.nativeapp.updates.GitHubReleasesProvider
import com.subdebt.nativeapp.updates.UpdateDistribution
import com.subdebt.nativeapp.updates.UpdateHttpResponse
import com.subdebt.nativeapp.updates.UpdateHttpTransport
import com.subdebt.nativeapp.updates.UpdateSource
import com.subdebt.nativeapp.updates.UpdateStatus
import com.subdebt.nativeapp.updates.UpdateVersionPolicy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Phase54UpdatesAndChartsTest {
    @Test
    fun versionPolicyHandlesSemVerBoundsUrlsApkAssetsAndSanitization() {
        assertTrue(UpdateVersionPolicy.compareVersionNames("v2.10.0", "2.9.9")!! > 0)
        assertEquals(0, UpdateVersionPolicy.compareVersionNames("2.10.0", "v2.10.0"))
        assertTrue(UpdateVersionPolicy.compareVersionNames("2.9.8", "2.9.9")!! < 0)
        assertNull(UpdateVersionPolicy.parseStrictSemVer("2.10.0-beta.1"))
        assertNull(UpdateVersionPolicy.parseStrictSemVer("invalid"))
        assertNull(UpdateVersionPolicy.parseStrictSemVer("99999999999999999999999.0.0"))

        assertTrue(UpdateVersionPolicy.isSafeGitHubReleaseUrl("https://github.com/zer0k7/SubDebt-Manager/releases/tag/v3.0.0"))
        assertFalse(UpdateVersionPolicy.isSafeGitHubReleaseUrl("https://evil.example/zer0k7/SubDebt-Manager/releases/tag/v3.0.0"))
        assertFalse(UpdateVersionPolicy.isSafeGitHubReleaseUrl("http://github.com/zer0k7/SubDebt-Manager/releases/tag/v3.0.0"))

        assertTrue(UpdateVersionPolicy.isDistributableReleaseApkAsset("subdebt-3.0.0.apk", "application/vnd.android.package-archive"))
        assertFalse(UpdateVersionPolicy.isDistributableReleaseApkAsset("app-debug.apk", null))
        assertFalse(UpdateVersionPolicy.isDistributableReleaseApkAsset("app-phase1test.apk", null))
        assertFalse(UpdateVersionPolicy.isDistributableReleaseApkAsset("SubDebt-preview-12.apk", null))
        assertFalse(UpdateVersionPolicy.isDistributableReleaseApkAsset("app-release.aab", null))
        assertFalse(UpdateVersionPolicy.isDistributableReleaseApkAsset("source.zip", null))

        val clean =
            UpdateVersionPolicy.sanitizePlainReleaseNotes(
                "<b>Fix</b><script>alert(1)</script>![img](https://x/y.png)[Notes](https://t.me/subdebtapp)",
            )
        assertEquals("FixNotes", clean)
    }

    @Test
    fun distributionPolicyEnforcesPlayAndTestIsolation() {
        assertEquals(listOf(UpdateSource.GOOGLE_PLAY), DistributionPolicy.eligibleSources(UpdateDistribution.GOOGLE_PLAY))
        assertFalse(DistributionPolicy.canOfferDirectApkHandoff(UpdateDistribution.GOOGLE_PLAY))
        assertFalse(DistributionPolicy.canOfferDirectApkHandoff(UpdateDistribution.TEST_DEBUG))
        assertFalse(DistributionPolicy.canOfferDirectApkHandoff(UpdateDistribution.PREVIEW))
        assertTrue(DistributionPolicy.canOfferDirectApkHandoff(UpdateDistribution.DIRECT_GITHUB))

        assertEquals(UpdateDistribution.TEST_DEBUG, DistributionPolicy.detectDistribution("com.subdebt.app.phase1test", false, null))
        assertEquals(UpdateDistribution.PREVIEW, DistributionPolicy.detectDistribution("com.subdebt.app.preview", false, null))
        assertFalse(DistributionPolicy.canOfferInPlaceProductionUpdate("com.subdebt.app.phase1test", "com.subdebt.app"))
        assertFalse(DistributionPolicy.canOfferInPlaceProductionUpdate("com.subdebt.app.preview", "com.subdebt.app"))
        assertTrue(DistributionPolicy.canOfferInPlaceProductionUpdate("com.subdebt.app", "com.subdebt.app"))
    }

    @Test
    fun coordinatorHandlesAutoOffRateLimitOfflineSkipAndTestBuildSafety() =
        runTest {
            var calls = 0
            var mode = "fresh"
            val provider =
                GitHubReleasesProvider(
                    transport =
                        object : UpdateHttpTransport {
                            override fun get(
                                url: String,
                                headers: Map<String, String>,
                            ): UpdateHttpResponse {
                                calls += 1
                                return when (mode) {
                                    "fresh" ->
                                        UpdateHttpResponse(
                                            200,
                                            """{"id":99,"tag_name":"v3.0.0","html_url":"https://github.com/zer0k7/SubDebt-Manager/releases/tag/v3.0.0","body":"Stable release","draft":false,"prerelease":false,"assets":[]}""",
                                            mapOf("ETag" to "\"e1\""),
                                        )
                                    "rate" -> UpdateHttpResponse(429, "", mapOf("Retry-After" to "60"))
                                    "304" -> UpdateHttpResponse(304, "", mapOf("ETag" to "\"e1\""))
                                    else -> throw RuntimeException("offline")
                                }
                            }
                        },
                    ioDispatcher = StandardTestDispatcher(testScheduler),
                )
            val coord =
                AppUpdateCoordinator(
                    installedPackage = "com.subdebt.app.phase1test",
                    installedVersionName = "0.2.0",
                    installedVersionCode = 1L,
                    distribution = UpdateDistribution.TEST_DEBUG,
                    prefsStore = null,
                    githubProvider = provider,
                    scope = this,
                    nowProvider = { 10_000L },
                )

            coord.maybeAutoCheckOnForeground()
            advanceUntilIdle()
            assertEquals(0, calls)

            coord.checkNow(manual = true)
            advanceUntilIdle()
            assertEquals(UpdateStatus.RELEASE_PUBLISHED_INFO_ONLY, coord.state.value.status)
            assertTrue(
                coord.state.value.message
                    ?.contains("cannot replace it in place") == true,
            )

            coord.skipCandidate()
            assertEquals("github:99", coord.state.value.skippedReleaseKey)

            mode = "rate"
            coord.checkNow(manual = true)
            advanceUntilIdle()
            assertEquals(UpdateStatus.RATE_LIMITED, coord.state.value.status)

            mode = "offline"
            coord.checkNow(manual = true)
            advanceUntilIdle()
            assertEquals(UpdateStatus.LAST_KNOWN_OFFLINE, coord.state.value.status)

            mode = "304"
            coord.checkNow(manual = true)
            advanceUntilIdle()
            assertEquals(UpdateStatus.FAILED, coord.state.value.status)

            assertTrue(WhatsNewRegistry.currentFor("0.2.0-phase2").highlights.isNotEmpty())
        }
}
