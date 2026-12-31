package com.subdebt.nativeapp.updates

import java.net.URI

data class SemVer(
    val major: Long,
    val minor: Long,
    val patch: Long,
    val preRelease: String? = null,
) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int {
        val core = compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)
        if (core != 0) return core
        return comparePreRelease(this.preRelease, other.preRelease)
    }

    private fun comparePreRelease(
        a: String?,
        b: String?,
    ): Int {
        if (a == b) return 0
        if (a == null) return 1
        if (b == null) return -1
        val aParts = a.split(".")
        val bParts = b.split(".")
        val minLen = minOf(aParts.size, bParts.size)
        for (idx in 0 until minLen) {
            val ap = aParts[idx]
            val bp = bParts[idx]
            if (ap == bp) continue
            val aNum = ap.toLongOrNull()
            val bNum = bp.toLongOrNull()
            val cmp =
                when {
                    aNum != null && bNum != null -> aNum.compareTo(bNum)
                    aNum != null -> -1
                    bNum != null -> 1
                    else -> ap.compareTo(bp)
                }
            if (cmp != 0) return cmp
        }
        return aParts.size.compareTo(bParts.size)
    }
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
        return parseCoreVersion(cleaned)
    }

    fun parseSemVer(raw: String): SemVer? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val withoutBuild = cleaned.substringBefore("+")
        val dashIdx = withoutBuild.indexOf('-')
        val corePart = if (dashIdx >= 0) withoutBuild.substring(0, dashIdx) else withoutBuild
        val preRelease =
            if (dashIdx >= 0) {
                val suffix = withoutBuild.substring(dashIdx + 1)
                if (!isValidPreRelease(suffix)) return null
                suffix
            } else {
                null
            }
        val core = parseCoreVersion(corePart) ?: return null
        return core.copy(preRelease = preRelease)
    }

    fun compareVersionNames(
        candidate: String,
        installed: String,
    ): Int? {
        val c = parseSemVer(candidate) ?: return null
        val i = parseSemVer(installed) ?: return null
        return c.compareTo(i)
    }

    private fun parseCoreVersion(core: String): SemVer? {
        val parts = core.split(".")
        if (parts.size != 3) return null
        val nums =
            parts.map { p ->
                if (p.isEmpty() || p.any { !it.isDigit() }) return null
                p.toLongOrNull() ?: return null
            }
        return SemVer(nums[0], nums[1], nums[2])
    }

    private fun isValidPreRelease(suffix: String): Boolean {
        if (suffix.isEmpty()) return false
        return suffix.split(".").all { id ->
            id.isNotEmpty() && id.all { it.isLetterOrDigit() || it == '-' }
        }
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
