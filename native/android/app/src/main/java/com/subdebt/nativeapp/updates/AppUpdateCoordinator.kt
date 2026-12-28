package com.subdebt.nativeapp.updates

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AppUpdateCoordinator(
    private val installedPackage: String,
    private val installedVersionName: String,
    private val installedVersionCode: Long,
    private val distribution: UpdateDistribution,
    private val prefsStore: UpdatePreferencesStore?,
    private val githubProvider: GitHubReleasesProvider = GitHubReleasesProvider(),
    private val playAdapter: PlayInAppUpdatesAdapter? = null,
    private val scope: CoroutineScope,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    private val _state =
        MutableStateFlow(
            UpdateCheckState(
                distribution = distribution,
                installedPackage = installedPackage,
                installedVersionName = installedVersionName,
                installedVersionCode = installedVersionCode,
                effectiveSource = DistributionPolicy.resolveEffectiveSource(distribution, UpdateSource.GITHUB_RELEASES),
            ),
        )
    val state: StateFlow<UpdateCheckState> = _state.asStateFlow()
    private var inFlight = false
    private var requestGeneration = 0L

    fun hydrate() {
        val store = prefsStore ?: return
        scope.launch {
            val prefs = store.snapshot()
            val effective = DistributionPolicy.resolveEffectiveSource(distribution, prefs.preferredSource)
            val upgraded = prefs.lastSeenVersionCode in 1L until installedVersionCode
            if (prefs.lastSeenVersionCode == 0L) {
                store.setLastSeenVersionCode(installedVersionCode)
            }
            _state.update {
                it.copy(
                    effectiveSource = effective,
                    autoCheckEnabled = prefs.autoCheckEnabled,
                    lastAttemptEpochMs = prefs.lastAttemptEpochMs,
                    lastSuccessEpochMs = prefs.lastSuccessEpochMs,
                    skippedReleaseKey = prefs.skippedReleaseKey,
                    showWhatsNewBadge = upgraded,
                )
            }
        }
    }

    fun markWhatsNewSeen() {
        _state.update { it.copy(showWhatsNewBadge = false) }
        scope.launch { prefsStore?.setLastSeenVersionCode(installedVersionCode) }
    }

    fun setAutoCheckEnabled(enabled: Boolean) {
        _state.update { it.copy(autoCheckEnabled = enabled) }
        scope.launch { prefsStore?.setAutoCheckEnabled(enabled) }
    }

    fun selectSource(source: UpdateSource) {
        val effective = DistributionPolicy.resolveEffectiveSource(distribution, source)
        requestGeneration += 1L
        _state.update { it.copy(effectiveSource = effective, status = UpdateStatus.NEVER_CHECKED, message = null, candidate = null) }
        scope.launch { prefsStore?.setPreferredSource(effective) }
    }

    fun skipCandidate() {
        val c = _state.value.candidate ?: return
        val key = UpdateVersionPolicy.skippedKey(c.source, c.releaseId)
        _state.update { it.copy(skippedReleaseKey = key, status = UpdateStatus.NO_ELIGIBLE_UPDATE, message = "Skipped ${c.versionName}.") }
        scope.launch { prefsStore?.setSkippedReleaseKey(key) }
    }

    fun maybeAutoCheckOnForeground() {
        val s = _state.value
        if (!s.autoCheckEnabled) return
        val last = s.lastAttemptEpochMs ?: 0L
        if (nowProvider() - last < AUTO_CHECK_INTERVAL_MS) return
        checkNow(manual = false)
    }

    fun checkNow(manual: Boolean = true) {
        if (inFlight) return
        inFlight = true
        val gen = ++requestGeneration
        val source = _state.value.effectiveSource
        val now = nowProvider()
        _state.update { it.copy(status = UpdateStatus.CHECKING, isBusy = true, lastAttemptEpochMs = now, message = null) }

        scope.launch {
            prefsStore?.recordAttempt(now)
            try {
                if (source == UpdateSource.GOOGLE_PLAY) {
                    val outcome =
                        playAdapter?.checkForUpdate()
                            ?: PlayCheckOutcome.Unavailable("Google Play is unavailable on this build.")
                    if (gen != requestGeneration) return@launch
                    applyPlayOutcome(outcome, now)
                } else {
                    val cached = prefsStore?.snapshot()
                    val outcome =
                        githubProvider.fetchLatest(
                            installedPackage = installedPackage,
                            installedVersionName = installedVersionName,
                            installedVersionCode = installedVersionCode,
                            distribution = distribution,
                            previousEtag = cached?.githubEtag,
                        )
                    if (gen != requestGeneration) return@launch
                    applyGitHubOutcome(outcome, cached?.cachedReleaseJson, manual, now)
                }
            } finally {
                if (gen == requestGeneration) inFlight = false
            }
        }
    }

    private suspend fun applyPlayOutcome(
        outcome: PlayCheckOutcome,
        now: Long,
    ) {
        when (outcome) {
            is PlayCheckOutcome.Available -> {
                prefsStore?.recordSuccess(now, null, null)
                _state.update {
                    it.copy(
                        status = UpdateStatus.AVAILABLE_INSTALLABLE,
                        isBusy = false,
                        lastSuccessEpochMs = now,
                        message = "Google Play update available (code ${outcome.versionCode}).",
                    )
                }
            }
            is PlayCheckOutcome.DownloadedReady -> {
                _state.update {
                    it.copy(
                        status = UpdateStatus.PLAY_READY_TO_RESTART,
                        isBusy = false,
                        message = "Update downloaded. Restart when no save or restore is running.",
                    )
                }
            }
            PlayCheckOutcome.NoUpdate -> {
                prefsStore?.recordSuccess(now, null, null)
                _state.update {
                    it.copy(
                        status = UpdateStatus.NO_ELIGIBLE_UPDATE,
                        isBusy = false,
                        lastSuccessEpochMs = now,
                        message = "No update offered by Google Play.",
                    )
                }
            }
            is PlayCheckOutcome.Unavailable -> {
                _state.update { it.copy(status = UpdateStatus.UNAVAILABLE_HERE, isBusy = false, message = outcome.reason) }
            }
        }
    }

    private suspend fun applyGitHubOutcome(
        outcome: GitHubCheckOutcome,
        cachedJson: String?,
        manual: Boolean,
        now: Long,
    ) {
        when (outcome) {
            is GitHubCheckOutcome.Fresh -> {
                prefsStore?.recordSuccess(now, outcome.etag, outcome.rawJson)
                presentCandidate(outcome.candidate, manual, now)
            }
            is GitHubCheckOutcome.NotModified -> {
                if (!cachedJson.isNullOrBlank()) {
                    val reparsed =
                        githubProvider.parseReleaseJson(
                            cachedJson,
                            outcome.etag,
                            installedPackage,
                            installedVersionName,
                            installedVersionCode,
                            distribution,
                        )
                    if (reparsed is GitHubCheckOutcome.Fresh) {
                        prefsStore?.recordSuccess(now, outcome.etag, cachedJson)
                        presentCandidate(reparsed.candidate, manual, now)
                        return
                    }
                }
                _state.update {
                    it.copy(
                        status = UpdateStatus.FAILED,
                        isBusy = false,
                        message = "Cached release missing; tap Check again.",
                    )
                }
            }
            is GitHubCheckOutcome.RateLimited -> {
                val hint = outcome.retryAfterSeconds?.let { " Retry after ${it}s." } ?: ""
                _state.update { it.copy(status = UpdateStatus.RATE_LIMITED, isBusy = false, message = "GitHub rate limit reached.$hint") }
            }
            is GitHubCheckOutcome.Failure -> {
                val st =
                    if (outcome.isOfflineOrNetwork &&
                        _state.value.lastSuccessEpochMs != null
                    ) {
                        UpdateStatus.LAST_KNOWN_OFFLINE
                    } else {
                        UpdateStatus.FAILED
                    }
                _state.update { it.copy(status = st, isBusy = false, message = outcome.message) }
            }
        }
    }

    private fun presentCandidate(
        c: ReleaseCandidate,
        manual: Boolean,
        now: Long,
    ) {
        val cmp = UpdateVersionPolicy.compareVersionNames(c.versionName, installedVersionName)
        val key = UpdateVersionPolicy.skippedKey(c.source, c.releaseId)
        val skipped = !manual && _state.value.skippedReleaseKey == key
        val (status, msg) =
            when {
                skipped -> UpdateStatus.NO_ELIGIBLE_UPDATE to "Skipped ${c.versionName}."
                (distribution == UpdateDistribution.TEST_DEBUG || distribution == UpdateDistribution.PREVIEW) && cmp != null && cmp > 0 ->
                    UpdateStatus.RELEASE_PUBLISHED_INFO_ONLY to
                        "Test/preview build ($installedPackage): production v${c.versionName} cannot replace it in place."
                cmp == null -> UpdateStatus.INCOMPATIBLE to "Release version format is unrecognized."
                cmp > 0 && c.isInstallableForThisBuild -> UpdateStatus.AVAILABLE_INSTALLABLE to "Version ${c.versionName} is available."
                cmp > 0 -> UpdateStatus.RELEASE_PUBLISHED_INFO_ONLY to "New release v${c.versionName} published on GitHub."
                cmp < 0 -> UpdateStatus.ALREADY_NEWER to "Installed version is newer than v${c.versionName}."
                else -> UpdateStatus.NO_ELIGIBLE_UPDATE to "You are on v$installedVersionName."
            }
        _state.update { it.copy(status = status, isBusy = false, lastSuccessEpochMs = now, candidate = c, message = msg) }
    }

    companion object {
        const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
