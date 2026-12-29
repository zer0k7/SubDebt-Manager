package com.subdebt.nativeapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import com.subdebt.nativeapp.data.AccentOption

@Immutable
data class SubDebtPalette(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val background: Color,
    val backgroundAccent: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val glassTint: Color,
    val glassFallback: Color,
    val glassHighlightStart: Color,
    val glassHighlightMid: Color,
    val glassHighlightEnd: Color,
    val glassInnerTop: Color,
    val glassInnerBottom: Color,
    val glassBorder: Color,
    val glassShadow: Color,
    val heroTintTop: Color,
    val heroTintBottom: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val receivable: Color,
    val onReceivable: Color,
    val receivableSoft: Color,
    val payable: Color,
    val onPayable: Color,
    val payableSoft: Color,
    val overdue: Color,
    val onOverdue: Color,
    val overdueSoft: Color,
    val neutralBadgeBg: Color,
    val neutralBadgeText: Color,
    val scrim: Color,
)

object SubDebtColors {
    fun swatchColor(
        option: AccentOption,
        isDark: Boolean,
        dynamicFallback: Color? = null,
    ): Color =
        when (option) {
            AccentOption.DYNAMIC -> dynamicFallback ?: if (isDark) Color(0xFF4ED2C3) else Color(0xFF0A6B62)
            AccentOption.TEAL -> if (isDark) Color(0xFF4ED2C3) else Color(0xFF0A6B62)
            AccentOption.BLUE -> if (isDark) Color(0xFF5CAEFF) else Color(0xFF005CB8)
            AccentOption.INDIGO -> if (isDark) Color(0xFF9DA2FF) else Color(0xFF4F46E5)
            AccentOption.EMERALD -> if (isDark) Color(0xFF4ADE9F) else Color(0xFF006344)
            AccentOption.PURPLE -> if (isDark) Color(0xFFC4A2FF) else Color(0xFF7C3AED)
            AccentOption.ORANGE -> if (isDark) Color(0xFFFF9F66) else Color(0xFFAD390E)
            AccentOption.ROSE -> if (isDark) Color(0xFFFF8FA8) else Color(0xFFBE123C)
            AccentOption.SLATE -> if (isDark) Color(0xFFD4D7DD) else Color(0xFF2C2E33)
            AccentOption.AMBER -> if (isDark) Color(0xFFF5C451) else Color(0xFF8E5000)
        }

    fun readableAccent(
        option: AccentOption,
        isDark: Boolean,
        dynamic: Color? = null,
    ): Color {
        val source = swatchColor(option, isDark, dynamic)
        val canvas = if (isDark) Color(0xFF232428) else Color(0xFFEEEEF2)
        val ink = if (isDark) Color.White else Color.Black
        for (step in 0..20) {
            val candidate = lerp(source, ink, step / 20f)
            val tonal = candidate.copy(alpha = if (isDark) 0.14f else 0.10f).compositeOver(canvas)
            if (ContrastUtils.contrastRatio(candidate, tonal) >= 4.5) return candidate
        }
        return ink
    }

    fun light(
        accentOption: AccentOption,
        dynamicAccent: Color? = null,
    ): SubDebtPalette {
        val accent = readableAccent(accentOption, false, dynamicAccent)
        val onAccent = ContrastUtils.bestForegroundOn(accent)
        val receivable = Color(0xFF096943)
        val payable = Color(0xFFB02232)
        val overdue = Color(0xFFA03C04)
        return SubDebtPalette(
            isDark = false,
            isAmoled = false,
            background = Color(0xFFF5F5F7),
            backgroundAccent = Color(0xFFECECF1),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFFBFBFC),
            surfaceSubtle = Color(0xFFEEEEF2),
            glassTint = Color(0x9EFFFFFF),
            glassFallback = Color(0xF5FFFFFF),
            glassHighlightStart = Color(0xF5FFFFFF),
            glassHighlightMid = Color(0x66FFFFFF),
            glassHighlightEnd = Color(0x24111113),
            glassInnerTop = Color(0x38FFFFFF),
            glassInnerBottom = Color(0x0AFFFFFF),
            glassBorder = Color(0x1A111113),
            glassShadow = Color(0x20111113),
            heroTintTop = accent.copy(alpha = 0.09f),
            heroTintBottom = Color(0xFFFFFFFF),
            divider = Color(0xFFE5E5EA),
            textPrimary = Color(0xFF111113),
            textSecondary = Color(0xFF5A5A62),
            textTertiary = Color(0xFF64646E),
            accent = accent,
            onAccent = onAccent,
            accentSoft = accent.copy(alpha = 0.10f),
            receivable = receivable,
            onReceivable = ContrastUtils.bestForegroundOn(receivable),
            receivableSoft = Color(0xFFE6F5EE),
            payable = payable,
            onPayable = ContrastUtils.bestForegroundOn(payable),
            payableSoft = Color(0xFFFCECEE),
            overdue = overdue,
            onOverdue = ContrastUtils.bestForegroundOn(overdue),
            overdueSoft = Color(0xFFFFF1E4),
            neutralBadgeBg = Color(0xFFECECF0),
            neutralBadgeText = Color(0xFF3A3A40),
            scrim = Color(0x66111113),
        )
    }

    fun dark(
        accentOption: AccentOption,
        amoled: Boolean = false,
        dynamicAccent: Color? = null,
    ): SubDebtPalette {
        val accent = readableAccent(accentOption, true, dynamicAccent)
        val onAccent = ContrastUtils.bestForegroundOn(accent)
        val receivable = Color(0xFF4CD9A4)
        val payable = Color(0xFFFF8892)
        val overdue = Color(0xFFF9A84D)
        val bg = if (amoled) Color(0xFF000000) else Color(0xFF0F1012)
        val bgAccent = if (amoled) Color(0xFF0B0C0E) else Color(0xFF16171A)
        val surface = if (amoled) Color(0xFF0E0F11) else Color(0xFF191A1D)
        val elevated = if (amoled) Color(0xFF17181B) else Color(0xFF232428)
        val subtle = if (amoled) Color(0xFF141518) else Color(0xFF202126)
        val div = if (amoled) Color(0xFF222328) else Color(0xFF2D2E34)
        return SubDebtPalette(
            isDark = true,
            isAmoled = amoled,
            background = bg,
            backgroundAccent = bgAccent,
            surface = surface,
            surfaceElevated = elevated,
            surfaceSubtle = subtle,
            glassTint = if (amoled) Color(0xB5111215) else Color(0xB5191A1D),
            glassFallback = if (amoled) Color(0xF5141518) else Color(0xF51E2025),
            glassHighlightStart = Color(0x52FFFFFF),
            glassHighlightMid = Color(0x1FFFFFFF),
            glassHighlightEnd = Color(0x14000000),
            glassInnerTop = Color(0x16FFFFFF),
            glassInnerBottom = Color(0x0A000000),
            glassBorder = Color(0x16FFFFFF),
            glassShadow = Color(0x66000000),
            heroTintTop = accent.copy(alpha = 0.13f),
            heroTintBottom = surface,
            divider = div,
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFC2C2CA),
            textTertiary = Color(0xFFABABB4),
            accent = accent,
            onAccent = onAccent,
            accentSoft = accent.copy(alpha = 0.14f),
            receivable = receivable,
            onReceivable = ContrastUtils.bestForegroundOn(receivable),
            receivableSoft = Color(0x2434D399),
            payable = payable,
            onPayable = ContrastUtils.bestForegroundOn(payable),
            payableSoft = Color(0x26FF5A67),
            overdue = overdue,
            onOverdue = ContrastUtils.bestForegroundOn(overdue),
            overdueSoft = Color(0x26F59E0B),
            neutralBadgeBg = if (amoled) Color(0xFF1D1E22) else Color(0xFF2A2B31),
            neutralBadgeText = Color(0xFFD6D6DC),
            scrim = Color(0xB3000000),
        )
    }
}
