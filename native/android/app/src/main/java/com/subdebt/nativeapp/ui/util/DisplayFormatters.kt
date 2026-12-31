package com.subdebt.nativeapp.ui.util

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object DisplayFormatters {
    private val displayDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val monthNameFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

    fun currencySymbol(currency: String): String {
        val code = currency.trim().uppercase(Locale.US)
        return when (code) {
            "INR" -> "₹"
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "JPY" -> "¥"
            else -> "$code "
        }
    }

    fun formatMinorDisplay(
        amountMinor: Long,
        currency: String,
    ): String {
        val code = currency.trim().uppercase(Locale.US)
        val scale =
            when (code) {
                "JPY", "KRW", "VND" -> 0
                "BHD", "KWD", "OMR" -> 3
                else -> 2
            }
        val divisor =
            when (scale) {
                0 -> 1L
                3 -> 1000L
                else -> 100L
            }
        val negative = amountMinor < 0
        val whole = (amountMinor / divisor).toString().removePrefix("-")
        val frac = kotlin.math.abs(amountMinor % divisor)
        val grouped = if (code == "INR") groupIndian(whole) else groupInternational(whole)
        val symbol = currencySymbol(code)
        val sign = if (negative) "-" else ""
        return if (scale == 0 || frac == 0L) {
            "$sign$symbol$grouped"
        } else {
            "$sign$symbol$grouped.${frac.toString().padStart(scale, '0')}"
        }
    }

    fun formatIsoDate(isoDate: String?): String {
        if (isoDate.isNullOrBlank()) return ""
        return runCatching {
            LocalDate.parse(isoDate).format(displayDateFormatter)
        }.getOrDefault(isoDate)
    }

    fun formatMonthKey(
        monthKey: String?,
        includeYear: Boolean = false,
    ): String {
        if (monthKey.isNullOrBlank()) return "This month"
        return runCatching {
            val ym = YearMonth.parse(monthKey.trim())
            ym.format(if (includeYear) monthYearFormatter else monthNameFormatter)
        }.getOrDefault(monthKey)
    }

    private fun groupIndian(s: String): String {
        if (s.length <= 3) return s
        val lastThree = s.takeLast(3)
        var rest = s.dropLast(3)
        val parts = mutableListOf<String>()
        while (rest.length > 2) {
            parts.add(rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) parts.add(rest)
        parts.reverse()
        return "${parts.joinToString(",")},$lastThree"
    }

    private fun groupInternational(s: String): String {
        if (s.length <= 3) return s
        var rest = s
        val parts = mutableListOf<String>()
        while (rest.length > 3) {
            parts.add(rest.takeLast(3))
            rest = rest.dropLast(3)
        }
        if (rest.isNotEmpty()) parts.add(rest)
        parts.reverse()
        return parts.joinToString(",")
    }
}
