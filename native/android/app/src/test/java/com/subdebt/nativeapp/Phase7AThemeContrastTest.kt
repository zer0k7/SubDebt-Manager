package com.subdebt.nativeapp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.ui.theme.ContrastUtils
import com.subdebt.nativeapp.ui.theme.SubDebtColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase7AThemeContrastTest {
    @Test
    fun allAccentsAndModesMeetMinimumTextContrast() {
        val modes = listOf(AppearanceMode.LIGHT, AppearanceMode.DARK, AppearanceMode.AMOLED)
        modes.forEach { mode ->
            AccentOption.entries.forEach { accent ->
                val palette =
                    when (mode) {
                        AppearanceMode.LIGHT -> SubDebtColors.light(accent)
                        AppearanceMode.DARK -> SubDebtColors.dark(accent, amoled = false)
                        AppearanceMode.AMOLED -> SubDebtColors.dark(accent, amoled = true)
                        AppearanceMode.SYSTEM -> SubDebtColors.light(accent)
                    }
                val label = "$mode/$accent"
                assertTrue(
                    "onAccent contrast failed for $label",
                    ContrastUtils.contrastRatio(palette.onAccent, palette.accent) >= 4.5,
                )
                assertTrue(
                    "textPrimary on background failed for $label",
                    ContrastUtils.contrastRatio(palette.textPrimary, palette.background) >= 4.5,
                )
                assertTrue(
                    "textPrimary on surface failed for $label",
                    ContrastUtils.contrastRatio(palette.textPrimary, palette.surface) >= 4.5,
                )
                assertTrue(
                    "textPrimary on surfaceElevated failed for $label",
                    ContrastUtils.contrastRatio(palette.textPrimary, palette.surfaceElevated) >= 4.5,
                )
                assertTrue(
                    "onReceivable contrast failed for $label",
                    ContrastUtils.contrastRatio(palette.onReceivable, palette.receivable) >= 4.5,
                )
                assertTrue(
                    "onPayable contrast failed for $label",
                    ContrastUtils.contrastRatio(palette.onPayable, palette.payable) >= 4.5,
                )
                assertTrue(
                    "onOverdue contrast failed for $label",
                    ContrastUtils.contrastRatio(palette.onOverdue, palette.overdue) >= 4.5,
                )
            }
        }
    }

    @Test
    fun amoledPaletteUsesTrueBlackCanvasAndNeutralDarkIsNotGreen() {
        val amoled = SubDebtColors.dark(AccentOption.TEAL, amoled = true)
        assertEquals(Color(0xFF000000), amoled.background)
        assertTrue(amoled.isAmoled)

        val dark = SubDebtColors.dark(AccentOption.TEAL, amoled = false)
        assertTrue("Dark background should stay neutral", dark.background.green - dark.background.red <= 0.02f)

        val light = SubDebtColors.light(AccentOption.TEAL)
        assertTrue("Light background should stay neutral", light.background.green - light.background.red <= 0.02f)
    }

    @Test
    fun accentOptionsIncludeTenEntriesAndBackwardsCompatibleParsing() {
        assertEquals(10, AccentOption.entries.size)
        assertEquals(AccentOption.TEAL, AccentOption.fromKey("teal"))
        assertEquals(AccentOption.SLATE, AccentOption.fromKey("slate"))
        assertEquals(AccentOption.DYNAMIC, AccentOption.fromKey("dynamic"))
        assertEquals(AppearanceMode.AMOLED, AppearanceMode.fromKey("amoled"))
    }

    @Test
    fun interactiveTextRemainsLegibleOnNeutralAndTintedSurfaces() {
        AccentOption.entries.forEach { option ->
            val palettes =
                listOf(
                    SubDebtColors.light(option, Color.White),
                    SubDebtColors.dark(option, dynamicAccent = Color.Black),
                    SubDebtColors.dark(option, amoled = true),
                )
            palettes.forEach { palette ->
                val surfaces = listOf(palette.background, palette.surface, palette.surfaceSubtle, palette.surfaceElevated)
                val inks =
                    listOf(
                        palette.textSecondary,
                        palette.textTertiary,
                        palette.payable,
                        palette.receivable,
                        palette.overdue,
                    )
                surfaces.forEach { surface ->
                    val accentSurface = palette.accentSoft.compositeOver(surface)
                    assertTrue(ContrastUtils.contrastRatio(palette.accent, accentSurface) >= 4.5)
                    inks.forEach { ink ->
                        assertTrue(ContrastUtils.contrastRatio(ink, surface) >= 4.5)
                    }
                }
                val backdrop = if (palette.isDark) Color.White else Color.Black
                val dock = palette.glassTint.compositeOver(backdrop)
                listOf(palette.glassInnerTop, palette.glassInnerBottom).forEach { sheen ->
                    assertTrue(ContrastUtils.contrastRatio(palette.textPrimary, sheen.compositeOver(dock)) >= 4.5)
                }
            }
        }
    }
}
