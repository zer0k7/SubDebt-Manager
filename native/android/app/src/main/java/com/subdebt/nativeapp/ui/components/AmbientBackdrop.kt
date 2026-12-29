package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val palette = SubDebtThemeDefaults.palette
    val showWash = !palette.isAmoled && !SubDebtThemeDefaults.reducedEffects && intensity > 0f
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = palette.background)
        if (!showWash) return@Canvas
        drawRect(
            brush =
                Brush.verticalGradient(
                    colors = listOf(palette.backgroundAccent.copy(alpha = (intensity * 0.65f).coerceIn(0f, 1f)), Color.Transparent),
                    endY = size.height * 0.4f,
                ),
        )
    }
}
