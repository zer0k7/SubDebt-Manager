package com.subdebt.nativeapp.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

object ContrastUtils {
    private val DarkInk = Color(0xFF111113)
    private val LightInk = Color(0xFFFFFFFF)

    fun relativeLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble().coerceIn(0.0, 1.0)
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    fun contrastRatio(
        first: Color,
        second: Color,
    ): Double {
        val l1 = relativeLuminance(first)
        val l2 = relativeLuminance(second)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    fun bestForegroundOn(background: Color): Color {
        val onDark = contrastRatio(DarkInk, background)
        val onLight = contrastRatio(LightInk, background)
        return if (onDark >= onLight) DarkInk else LightInk
    }
}
