package com.subdebt.nativeapp.state

import com.subdebt.nativeapp.data.LedgerFailure

internal const val DEFAULT_CURRENCY = "INR"

internal fun Throwable.toUserMessage(): String =
    (this as? LedgerFailure)?.userMessage ?: "Could not complete this action. Your input was kept."

internal fun formatEditableAmount(
    minor: Long,
    currency: String,
): String {
    val scale =
        when (currency.uppercase()) {
            "JPY", "KRW", "VND" -> 0
            "BHD", "KWD", "OMR" -> 3
            else -> 2
        }
    if (scale == 0) return minor.toString()
    val divisor = if (scale == 3) 1000L else 100L
    val whole = minor / divisor
    val frac = minor % divisor
    return if (frac == 0L) whole.toString() else "$whole.${frac.toString().padStart(scale, '0')}"
}
