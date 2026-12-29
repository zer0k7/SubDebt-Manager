package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val palette = SubDebtThemeDefaults.palette
    val glassMode = SubDebtThemeDefaults.glassRenderMode
    val showWash = glassMode != GlassRenderMode.SOLID && intensity > 0f
    val topAlpha =
        when {
            palette.isAmoled -> 0.08f * intensity
            palette.isDark -> 0.14f * intensity
            else -> 0.09f * intensity
        }
    val secondaryAlpha =
        when {
            palette.isAmoled -> 0.04f * intensity
            palette.isDark -> 0.07f * intensity
            else -> 0.05f * intensity
        }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = palette.background)
        if (!showWash) return@Canvas
        val w = size.width
        val h = size.height
        val primaryCenter = Offset(w * 0.22f, -h * 0.04f)
        val primaryRadius = (w.coerceAtLeast(h)) * 0.68f
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(palette.accent.copy(alpha = topAlpha), Color.Transparent),
                    center = primaryCenter,
                    radius = primaryRadius,
                ),
        )
        val coolCenter = Offset(w * 0.88f, h * 0.12f)
        val coolRadius = (w.coerceAtLeast(h)) * 0.52f
        val secondaryTint = if (palette.isDark) palette.surfaceElevated else palette.backgroundAccent
        drawRect(
            brush =
                Brush.radialGradient(
                    colors = listOf(secondaryTint.copy(alpha = secondaryAlpha * 4f), Color.Transparent),
                    center = coolCenter,
                    radius = coolRadius,
                ),
        )
    }
}
