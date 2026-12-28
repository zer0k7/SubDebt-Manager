package com.subdebt.nativeapp.updates

import android.app.Activity
import android.content.Context
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed class PlayCheckOutcome {
    data class Available(
        val versionCode: Int,
        val allowsFlexible: Boolean,
        val allowsImmediate: Boolean,
    ) : PlayCheckOutcome()

    data class DownloadedReady(
        val versionCode: Int,
    ) : PlayCheckOutcome()

    data object NoUpdate : PlayCheckOutcome()

    data class Unavailable(
        val reason: String,
    ) : PlayCheckOutcome()
}

class PlayInAppUpdatesAdapter(
    context: Context,
) {
    private val manager: AppUpdateManager? = runCatching { AppUpdateManagerFactory.create(context) }.getOrNull()
    private var lastInfo: AppUpdateInfo? = null
    private var listener: InstallStateUpdatedListener? = null

    suspend fun checkForUpdate(): PlayCheckOutcome {
        val mgr = manager ?: return PlayCheckOutcome.Unavailable("Google Play In-App Updates unavailable.")
        return suspendCancellableCoroutine { cont ->
            mgr.appUpdateInfo
                .addOnSuccessListener { info ->
                    lastInfo = info
                    val outcome =
                        when {
                            info.installStatus() == InstallStatus.DOWNLOADED ->
                                PlayCheckOutcome.DownloadedReady(
                                    info.availableVersionCode(),
                                )
                            info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE ||
                                info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS ->
                                PlayCheckOutcome.Available(
                                    versionCode = info.availableVersionCode(),
                                    allowsFlexible = info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE),
                                    allowsImmediate = info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE),
                                )
                            else -> PlayCheckOutcome.NoUpdate
                        }
                    if (cont.isActive) cont.resume(outcome)
                }.addOnFailureListener { err ->
                    val msg = err.message ?: "Google Play did not offer update info for this build."
                    if (cont.isActive) cont.resume(PlayCheckOutcome.Unavailable(msg))
                }
        }
    }

    fun startFlexibleUpdate(
        activity: Activity,
        requestCode: Int = REQUEST_CODE_PLAY_UPDATE,
    ): Boolean {
        val mgr = manager ?: return false
        val info = lastInfo ?: return false
        if (!info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE)) return false
        return runCatching {
            mgr.startUpdateFlowForResult(info, AppUpdateType.FLEXIBLE, activity, requestCode)
        }.getOrDefault(false)
    }

    fun registerListener(
        onProgress: (Float?) -> Unit,
        onDownloaded: () -> Unit,
        onCanceled: () -> Unit,
    ) {
        val mgr = manager ?: return
        unregisterListener()
        val l =
            InstallStateUpdatedListener { state ->
                when (state.installStatus()) {
                    InstallStatus.DOWNLOADING -> {
                        val total = state.totalBytesToDownload()
                        val done = state.bytesDownloaded()
                        onProgress(if (total > 0L) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null)
                    }
                    InstallStatus.DOWNLOADED -> onDownloaded()
                    InstallStatus.CANCELED -> onCanceled()
                    else -> Unit
                }
            }
        listener = l
        mgr.registerListener(l)
    }

    fun unregisterListener() {
        val l = listener ?: return
        runCatching { manager?.unregisterListener(l) }
        listener = null
    }

    fun completeUpdateIfSafe(isBusyWritingOrRestoring: Boolean): Boolean {
        if (isBusyWritingOrRestoring) return false
        return runCatching {
            manager?.completeUpdate()
            true
        }.getOrDefault(false)
    }

    companion object {
        const val REQUEST_CODE_PLAY_UPDATE = 4910
    }
}
