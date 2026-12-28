package com.subdebt.nativeapp.updates

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateHttpResponse(
    val code: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap(),
) {
    fun headerIgnoreCase(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

interface UpdateHttpTransport {
    fun get(
        url: String,
        headers: Map<String, String>,
    ): UpdateHttpResponse
}

class UrlConnectionUpdateTransport : UpdateHttpTransport {
    override fun get(
        url: String,
        headers: Map<String, String>,
    ): UpdateHttpResponse {
        val conn =
            (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 12_000
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text =
                stream?.bufferedReader()?.use { reader ->
                    val buf = CharArray(MAX_RESPONSE_BYTES + 1)
                    val read = reader.read(buf)
                    if (read <= 0) "" else String(buf, 0, minOf(read, MAX_RESPONSE_BYTES))
                } ?: ""
            val map = mutableMapOf<String, String>()
            conn.headerFields.forEach { (k, v) ->
                if (k != null && v.isNotEmpty()) map[k] = v.first()
            }
            return UpdateHttpResponse(code, text, map)
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        const val MAX_RESPONSE_BYTES = 256 * 1024
    }
}

sealed class GitHubCheckOutcome {
    data class Fresh(
        val candidate: ReleaseCandidate,
        val etag: String?,
        val rawJson: String,
    ) : GitHubCheckOutcome()

    data class NotModified(
        val etag: String?,
    ) : GitHubCheckOutcome()

    data class RateLimited(
        val retryAfterSeconds: Long?,
    ) : GitHubCheckOutcome()

    data class Failure(
        val message: String,
        val isOfflineOrNetwork: Boolean = false,
    ) : GitHubCheckOutcome()
}

class GitHubReleasesProvider(
    private val transport: UpdateHttpTransport = UrlConnectionUpdateTransport(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun fetchLatest(
        installedPackage: String,
        installedVersionName: String,
        installedVersionCode: Long,
        distribution: UpdateDistribution,
        previousEtag: String?,
    ): GitHubCheckOutcome =
        withContext(ioDispatcher) {
            val headers =
                mutableMapOf(
                    "Accept" to "application/vnd.github+json",
                    "User-Agent" to "SubDebt-Android",
                )
            if (!previousEtag.isNullOrBlank()) headers["If-None-Match"] = previousEtag

            val resp =
                runCatching {
                    transport.get(UpdateVersionPolicy.GITHUB_LATEST_API_URL, headers)
                }.getOrElse {
                    return@withContext GitHubCheckOutcome.Failure("Unable to reach GitHub Releases.", isOfflineOrNetwork = true)
                }

            when {
                resp.code == 304 -> GitHubCheckOutcome.NotModified(resp.headerIgnoreCase("ETag") ?: previousEtag)
                resp.code == 429 || (resp.code == 403 && resp.headerIgnoreCase("X-RateLimit-Remaining") == "0") -> {
                    val retryAfter = resp.headerIgnoreCase("Retry-After")?.toLongOrNull()
                    GitHubCheckOutcome.RateLimited(retryAfter)
                }
                resp.code == 404 -> GitHubCheckOutcome.Failure("No published release found yet.")
                resp.code !in 200..299 -> GitHubCheckOutcome.Failure("GitHub returned HTTP ${resp.code}.")
                resp.body.length >= UrlConnectionUpdateTransport.MAX_RESPONSE_BYTES -> {
                    GitHubCheckOutcome.Failure("Release response exceeded safe size limit.")
                }
                else ->
                    parseReleaseJson(
                        resp.body,
                        resp.headerIgnoreCase("ETag"),
                        installedPackage,
                        installedVersionName,
                        installedVersionCode,
                        distribution,
                    )
            }
        }

    fun parseReleaseJson(
        rawJson: String,
        etag: String?,
        installedPackage: String,
        installedVersionName: String,
        installedVersionCode: Long,
        distribution: UpdateDistribution,
    ): GitHubCheckOutcome {
        return runCatching {
            val obj = JSONObject(rawJson)
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
                return GitHubCheckOutcome.Failure("Latest entry is a draft or prerelease.")
            }
            val tag = obj.optString("tag_name")
            if (UpdateVersionPolicy.parseStrictSemVer(tag) == null) {
                return GitHubCheckOutcome.Failure("Release tag is not valid SemVer.")
            }
            val htmlUrl =
                obj.optString("html_url").takeIf { UpdateVersionPolicy.isSafeGitHubReleaseUrl(it) }
                    ?: return GitHubCheckOutcome.Failure("Release URL failed origin check.")

            var apkUrl: String? = null
            var metaPackage: String? = null
            var metaVersionCode: Long? = null
            val assets = obj.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    val dlUrl = a.optString("browser_download_url")
                    if (apkUrl == null &&
                        UpdateVersionPolicy.isDistributableReleaseApkAsset(name, a.optString("content_type")) &&
                        UpdateVersionPolicy.isSafeGitHubReleaseUrl(dlUrl)
                    ) {
                        apkUrl = dlUrl
                    }
                }
            }

            val installable =
                apkUrl != null &&
                    DistributionPolicy.canOfferDirectApkHandoff(distribution) &&
                    DistributionPolicy.canOfferInPlaceProductionUpdate(installedPackage, metaPackage) &&
                    (metaVersionCode != null && metaVersionCode > installedVersionCode)

            val candidate =
                ReleaseCandidate(
                    source = UpdateSource.GITHUB_RELEASES,
                    releaseId = obj.optString("id", tag),
                    versionName = tag.removePrefix("v").removePrefix("V"),
                    versionCode = metaVersionCode,
                    applicationId = metaPackage,
                    distribution = "direct_github",
                    releasePageUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    plainNotes = UpdateVersionPolicy.sanitizePlainReleaseNotes(obj.optString("body")),
                    publishedAtIso = obj.optString("published_at").takeIf { it.isNotBlank() },
                    isInstallableForThisBuild = installable,
                )
            GitHubCheckOutcome.Fresh(candidate, etag, rawJson)
        }.getOrElse {
            GitHubCheckOutcome.Failure("Release metadata could not be parsed.")
        }
    }
}
