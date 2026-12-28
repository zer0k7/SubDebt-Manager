package com.subdebt.nativeapp.cloud

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class DriveAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val grantedScopes: List<String>,
    ) : DriveAuthOutcome()

    data class ResolutionRequired(
        val pendingIntent: PendingIntent,
    ) : DriveAuthOutcome()

    data class Failed(
        val message: String,
        val isConfigurationMissing: Boolean = false,
    ) : DriveAuthOutcome()
}

object GoogleDriveAuthHelper {
    const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"

    suspend fun authorizeAppData(context: Context): DriveAuthOutcome {
        val request =
            AuthorizationRequest
                .builder()
                .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
                .build()
        return runCatching {
            val result = awaitAuthorization(context, request)
            when {
                result.hasResolution() && result.pendingIntent != null -> {
                    DriveAuthOutcome.ResolutionRequired(result.pendingIntent!!)
                }
                !result.accessToken.isNullOrBlank() -> {
                    DriveAuthOutcome.Authorized(result.accessToken!!, result.grantedScopes)
                }
                else -> DriveAuthOutcome.Failed("Google Drive did not return an authorization token.")
            }
        }.getOrElse { err ->
            val msg = err.message ?: "Google authorization failed."
            val configIssue = msg.contains("10") || msg.contains("DEVELOPER_ERROR") || msg.contains("not registered")
            DriveAuthOutcome.Failed(
                if (configIssue) "This build's package and signing fingerprint are not registered in Google Cloud yet." else msg,
                isConfigurationMissing = configIssue,
            )
        }
    }

    suspend fun trySilentToken(context: Context): String? =
        when (val outcome = authorizeAppData(context)) {
            is DriveAuthOutcome.Authorized -> outcome.accessToken
            else -> null
        }

    fun parseAuthorizationResult(
        context: Context,
        data: Intent?,
    ): DriveAuthOutcome {
        if (data == null) return DriveAuthOutcome.Failed("Authorization cancelled.")
        return runCatching {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveAuthOutcome.Authorized(token, result.grantedScopes)
            } else {
                DriveAuthOutcome.Failed("Authorization completed without a Drive token.")
            }
        }.getOrElse { err ->
            DriveAuthOutcome.Failed(err.message ?: "Could not complete Google authorization.")
        }
    }

    private suspend fun awaitAuthorization(
        context: Context,
        request: AuthorizationRequest,
    ): AuthorizationResult =
        suspendCancellableCoroutine { cont ->
            Identity
                .getAuthorizationClient(context)
                .authorize(request)
                .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
                .addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
        }
}
