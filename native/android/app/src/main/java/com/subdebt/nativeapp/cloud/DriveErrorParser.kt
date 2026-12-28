package com.subdebt.nativeapp.cloud

import org.json.JSONObject

class DriveAuthRequiredException(
    message: String,
) : Exception(message)

class DriveRetryableException(
    message: String,
) : Exception(message)

class DriveQuotaExceededException(
    message: String,
) : Exception(message)

class DriveSessionExpiredException(
    message: String,
) : Exception(message)

class DriveAmbiguousMatchException(
    message: String,
) : Exception(message)

internal object DriveErrorParser {
    fun ensureSuccess(resp: DriveHttpResponse) {
        if (resp.code in 200..299) return
        val reason = parseGoogleErrorReason(resp.body.toString(Charsets.UTF_8))
        when {
            resp.code == 401 -> throw DriveAuthRequiredException("Reconnect Google Drive to continue.")
            resp.code == 429 || resp.code >= 500 -> throw DriveRetryableException(
                "Google Drive temporarily unavailable (HTTP ${resp.code}).",
            )
            resp.code == 403 ->
                when (reason) {
                    "storageQuotaExceeded", "quotaExceeded" -> throw DriveQuotaExceededException("Google Drive storage quota is full.")
                    "rateLimitExceeded", "userRateLimitExceeded", "backendError", "internalError" ->
                        throw DriveRetryableException("Google Drive rate limit hit ($reason). Retrying later.")
                    else -> throw DriveAuthRequiredException("Reconnect Google Drive to continue.")
                }
            else -> throw IllegalStateException("Google Drive error (HTTP ${resp.code}).")
        }
    }

    fun parseGoogleErrorReason(bodyText: String): String {
        val json = runCatching { JSONObject(bodyText) }.getOrNull() ?: return ""
        val err = json.optJSONObject("error") ?: return json.opt("error") as? String ?: ""
        val errors = err.optJSONArray("errors")
        if (errors != null && errors.length() > 0) {
            return errors.getJSONObject(0).optString("reason")
        }
        return err.optString("status")
    }

    fun escapeQueryValue(value: String): String = value.replace("\\", "\\\\").replace("'", "\\'")
}
