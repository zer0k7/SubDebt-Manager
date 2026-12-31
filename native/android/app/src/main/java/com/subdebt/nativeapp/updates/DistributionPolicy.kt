package com.subdebt.nativeapp.updates

object DistributionPolicy {
    private val SIDELOAD_INSTALLER_MARKERS =
        listOf(
            "packageinstaller",
            "chrome",
            "documentsui",
            "files",
            "telegram",
        )

    fun detectDistribution(
        packageName: String,
        isDebugBuild: Boolean,
        installerPackage: String?,
    ): UpdateDistribution {
        val normalizedInstaller = installerPackage?.trim()?.lowercase().orEmpty()
        return when {
            packageName.endsWith(".preview") -> UpdateDistribution.PREVIEW
            isDebugBuild || packageName.endsWith(".phase1test") -> UpdateDistribution.TEST_DEBUG
            normalizedInstaller == "com.android.vending" -> UpdateDistribution.GOOGLE_PLAY
            normalizedInstaller.isNotEmpty() &&
                SIDELOAD_INSTALLER_MARKERS.any { normalizedInstaller.contains(it) } ->
                UpdateDistribution.DIRECT_GITHUB
            else -> UpdateDistribution.UNKNOWN
        }
    }

    fun eligibleSources(distribution: UpdateDistribution): List<UpdateSource> =
        when (distribution) {
            UpdateDistribution.GOOGLE_PLAY -> listOf(UpdateSource.GOOGLE_PLAY)
            UpdateDistribution.DIRECT_GITHUB -> listOf(UpdateSource.GITHUB_RELEASES, UpdateSource.GOOGLE_PLAY)
            UpdateDistribution.TEST_DEBUG -> listOf(UpdateSource.GITHUB_RELEASES)
            UpdateDistribution.PREVIEW -> listOf(UpdateSource.GITHUB_RELEASES)
            UpdateDistribution.UNKNOWN -> listOf(UpdateSource.GITHUB_RELEASES)
        }

    fun canOfferDirectApkHandoff(distribution: UpdateDistribution): Boolean = distribution == UpdateDistribution.DIRECT_GITHUB

    fun canOfferInPlaceProductionUpdate(
        installedPackage: String,
        candidatePackage: String?,
    ): Boolean {
        if (installedPackage.endsWith(".phase1test") || installedPackage.endsWith(".preview")) return false
        if (candidatePackage.isNullOrBlank()) return false
        return installedPackage == candidatePackage
    }

    fun resolveEffectiveSource(
        distribution: UpdateDistribution,
        preferred: UpdateSource,
    ): UpdateSource {
        val allowed = eligibleSources(distribution)
        return if (preferred in allowed) preferred else allowed.first()
    }
}
