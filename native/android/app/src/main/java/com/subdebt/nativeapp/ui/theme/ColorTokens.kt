package com.subdebt.nativeapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.subdebt.nativeapp.data.AccentOption

@Immutable
data class SubDebtPalette(
    val isDark: Boolean,
    val background: Color,
    val backgroundAccent: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val glassTint: Color,
    val glassFallback: Color,
    val glassHighlightStart: Color,
    val glassHighlightEnd: Color,
    val glassInnerTop: Color,
    val glassInnerBottom: Color,
    val glassBorder: Color,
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
    val receivableSoft: Color,
    val payable: Color,
    val payableSoft: Color,
    val overdue: Color,
    val overdueSoft: Color,
    val neutralBadgeBg: Color,
    val neutralBadgeText: Color,
    val scrim: Color,
)

object SubDebtColors {
    private fun accentColor(
        option: AccentOption,
        isDark: Boolean,
    ): Pair<Color, Color> =
        when (option) {
            AccentOption.TEAL -> if (isDark) Color(0xFF68E0C1) to Color(0xFF06211B) else Color(0xFF006B5B) to Color(0xFFFFFFFF)
            AccentOption.INDIGO -> if (isDark) Color(0xFFA5B4FC) to Color(0xFF1E1B4B) else Color(0xFF4338CA) to Color(0xFFFFFFFF)
            AccentOption.SLATE -> if (isDark) Color(0xFFCBD5E1) to Color(0xFF0F172A) else Color(0xFF334155) to Color(0xFFFFFFFF)
            AccentOption.AMBER -> if (isDark) Color(0xFFFCD34D) to Color(0xFF451A03) else Color(0xFFB45309) to Color(0xFFFFFFFF)
        }

    fun light(accentOption: AccentOption): SubDebtPalette {
        val (accent, onAccent) = accentColor(accentOption, isDark = false)
        return SubDebtPalette(
            isDark = false,
            background = Color(0xFFF3F7F7),
            backgroundAccent = Color(0xFFE2EEEC),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFFAFDFD),
            glassTint = Color(0xBAFFFFFF),
            glassFallback = Color(0xF0FBFDFD),
            glassHighlightStart = Color(0xE6FFFFFF),
            glassHighlightEnd = Color(0x28102624),
            glassInnerTop = Color(0x66FFFFFF),
            glassInnerBottom = Color(0x0F102624),
            glassBorder = Color(0x24102624),
            heroTintTop = accent.copy(alpha = 0.08f),
            heroTintBottom = Color(0xFFFFFFFF),
            divider = Color(0x16102624),
            textPrimary = Color(0xFF102624),
            textSecondary = Color(0xFF3F5956),
            textTertiary = Color(0xFF5D7673),
            accent = accent,
            onAccent = onAccent,
            accentSoft = accent.copy(alpha = 0.12f),
            receivable = Color(0xFF047857),
            receivableSoft = Color(0xFFE4F4EE),
            payable = Color(0xFFB91C1C),
            payableSoft = Color(0xFFFCEBEB),
            overdue = Color(0xFF9A3412),
            overdueSoft = Color(0xFFFFF1E6),
            neutralBadgeBg = Color(0xFFE6EEEE),
            neutralBadgeText = Color(0xFF28413E),
            scrim = Color(0x66102624),
        )
    }

    fun dark(accentOption: AccentOption): SubDebtPalette {
        val (accent, onAccent) = accentColor(accentOption, isDark = true)
        return SubDebtPalette(
            isDark = true,
            background = Color(0xFF0D1517),
            backgroundAccent = Color(0xFF132224),
            surface = Color(0xFF162224),
            surfaceElevated = Color(0xFF1C2B2E),
            glassTint = Color(0xAE162224),
            glassFallback = Color(0xF01A282B),
            glassHighlightStart = Color(0x47EFF8F6),
            glassHighlightEnd = Color(0x12000000),
            glassInnerTop = Color(0x1CEFF8F6),
            glassInnerBottom = Color(0x1A000000),
            glassBorder = Color(0x2AEFF8F6),
            heroTintTop = accent.copy(alpha = 0.12f),
            heroTintBottom = Color(0xFF162224),
            divider = Color(0x1FEFF8F6),
            textPrimary = Color(0xFFEFF8F6),
            textSecondary = Color(0xFFAEC4C0),
            textTertiary = Color(0xFF7F9995),
            accent = accent,
            onAccent = onAccent,
            accentSoft = accent.copy(alpha = 0.18f),
            receivable = Color(0xFF68E0C1),
            receivableSoft = Color(0x2410B981),
            payable = Color(0xFFFCA5A5),
            payableSoft = Color(0x29EF4444),
            overdue = Color(0xFFFDBA74),
            overdueSoft = Color(0x2BF97316),
            neutralBadgeBg = Color(0xFF223336),
            neutralBadgeText = Color(0xFFD0E3DF),
            scrim = Color(0x99000000),
        )
    }
}
