package com.subdebt.nativeapp.updates

enum class UpdateDistribution(
    val key: String,
    val label: String,
) {
    TEST_DEBUG("test_debug", "Test / Debug build"),
    PREVIEW("preview", "Preview build"),
    DIRECT_GITHUB("direct_github", "Direct GitHub release"),
    GOOGLE_PLAY("google_play", "Google Play"),
    UNKNOWN("unknown", "Unknown distribution"),
}

enum class UpdateSource(
    val key: String,
    val label: String,
) {
    GITHUB_RELEASES("github", "GitHub Releases"),
    GOOGLE_PLAY("play", "Google Play"),
    ;

    companion object {
        fun fromKey(key: String?): UpdateSource = entries.firstOrNull { it.key == key } ?: GITHUB_RELEASES
    }
}

enum class UpdateStatus(
    val label: String,
) {
    NEVER_CHECKED("Not checked yet"),
    CHECKING("Checking for updates…"),
    AVAILABLE_INSTALLABLE("Update available"),
    RELEASE_PUBLISHED_INFO_ONLY("New release published"),
    NO_ELIGIBLE_UPDATE("No eligible update"),
    ALREADY_NEWER("Installed version is newer"),
    LAST_KNOWN_OFFLINE("Offline — showing last check"),
    UNAVAILABLE_HERE("Unavailable for this build"),
    INCOMPATIBLE("Incompatible release"),
    RATE_LIMITED("Rate limited — try later"),
    FAILED("Update check failed"),
    USER_CANCELED("Update canceled"),
    PLAY_DOWNLOADING("Downloading via Google Play"),
    PLAY_READY_TO_RESTART("Restart to finish update"),
    UPGRADE_CONFIRMED("Upgrade confirmed"),
}

data class ReleaseCandidate(
    val source: UpdateSource,
    val releaseId: String,
    val versionName: String,
    val versionCode: Long?,
    val applicationId: String?,
    val distribution: String?,
    val releasePageUrl: String?,
    val apkDownloadUrl: String?,
    val plainNotes: String,
    val publishedAtIso: String?,
    val isInstallableForThisBuild: Boolean,
)

data class UpdateCheckState(
    val distribution: UpdateDistribution = UpdateDistribution.TEST_DEBUG,
    val installedPackage: String = "",
    val installedVersionName: String = "",
    val installedVersionCode: Long = 0L,
    val effectiveSource: UpdateSource = UpdateSource.GITHUB_RELEASES,
    val autoCheckEnabled: Boolean = false,
    val status: UpdateStatus = UpdateStatus.NEVER_CHECKED,
    val message: String? = null,
    val candidate: ReleaseCandidate? = null,
    val lastAttemptEpochMs: Long? = null,
    val lastSuccessEpochMs: Long? = null,
    val downloadProgressFraction: Float? = null,
    val skippedReleaseKey: String? = null,
    val showWhatsNewBadge: Boolean = false,
    val isBusy: Boolean = false,
)

sealed class UpdateEffect {
    data class OpenExternalUrl(
        val url: String,
    ) : UpdateEffect()

    data class LaunchPlayFlexible(
        val versionCode: Int,
    ) : UpdateEffect()

    data object CompletePlayUpdate : UpdateEffect()
}
