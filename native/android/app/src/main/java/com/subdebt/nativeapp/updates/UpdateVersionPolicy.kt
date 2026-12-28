package com.subdebt.nativeapp.updates

import java.net.URI

data class SemVer(
    val major: Long,
    val minor: Long,
    val patch: Long,
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int = compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)
}

object UpdateVersionPolicy {
    const val CANONICAL_OWNER = "zer0k7"
    const val CANONICAL_REPO = "SubDebt-Manager"
    const val GITHUB_LATEST_API_URL = "https://api.github.com/repos/$CANONICAL_OWNER/$CANONICAL_REPO/releases/latest"
    const val GITHUB_RELEASES_WEB_URL = "https://github.com/$CANONICAL_OWNER/$CANONICAL_REPO/releases"
    const val MAX_NOTES_CHARS = 1600

    fun parseStrictSemVer(raw: String): SemVer? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.contains("-") || cleaned.contains("+")) return null
        val parts = cleaned.split(".")
        if (parts.size != 3) return null
        val nums =
            parts.map { p ->
                if (p.isEmpty() || p.any { !it.isDigit() }) return null
                p.toLongOrNull() ?: return null
            }
        return SemVer(nums[0], nums[1], nums[2])
    }

    fun compareVersionNames(
        candidate: String,
        installed: String,
    ): Int? {
        val c = parseStrictSemVer(candidate) ?: return null
        val i = parseStrictSemVer(installed) ?: return null
        return c.compareTo(i)
    }

    fun isSafeGitHubReleaseUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.host.equals("github.com", ignoreCase = true)) return false
        val path = uri.path.orEmpty()
        return path.startsWith("/$CANONICAL_OWNER/$CANONICAL_REPO/releases") && !path.contains("..")
    }

    fun isDistributableReleaseApkAsset(
        fileName: String,
        contentType: String?,
    ): Boolean {
        val lower = fileName.lowercase()
        if (!lower.endsWith(".apk")) return false
        if (lower.contains("androidtest") ||
            lower.contains("phase1test") ||
            lower.contains("preview") ||
            lower.contains("debug") ||
            lower.contains("unsigned")
        ) {
            return false
        }
        if (contentType != null && contentType.contains("html", ignoreCase = true)) return false
        return true
    }

    fun sanitizePlainReleaseNotes(raw: String?): String {
        if (raw.isNullOrBlank()) return "No release notes provided."
        val noHtml =
            raw
                .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""<[^>]+>"""), "")
                .replace(Regex("""!\[[^\]]*]\([^)]*\)"""), "")
                .replace(Regex("""\[([^]]+)]\([^)]*\)"""), "$1")
                .trim()
        return if (noHtml.length > MAX_NOTES_CHARS) noHtml.take(MAX_NOTES_CHARS).trimEnd() + "…" else noHtml
    }

    fun skippedKey(
        source: UpdateSource,
        releaseId: String,
    ): String = "${source.key}:$releaseId"
}
