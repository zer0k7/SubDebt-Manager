package com.subdebt.nativeapp.ui.components

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassRenderingPolicy
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun GlassSurface(
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    role: GlassSurfaceRole = GlassSurfaceRole.FLOATING_CONTROL,
    shape: Shape = RoundedCornerShape(SubDebtThemeDefaults.metrics.radiusLarge),
    shadowElevation: Dp = if (role == GlassSurfaceRole.FLOATING_CONTROL) 10.dp else 2.dp,
    treatmentOverride: EffectiveGlassTreatment? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val view = LocalView.current
    val decision =
        GlassRenderingPolicy.decide(
            role = role,
            userMode = SubDebtThemeDefaults.glassRenderMode,
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = SubDebtThemeDefaults.isLowRamDevice,
            isHardwareAccelerated = view.isHardwareAccelerated,
            hasBackdropSource = backdrop != null,
            legacyReducedEffects = SubDebtThemeDefaults.reducedEffects,
        )
    val resolved = if (role == GlassSurfaceRole.PRIVATE_SURFACE) decision.treatment else treatmentOverride ?: decision.treatment
    val rimBrush =
        remember(palette.glassHighlightStart, palette.glassHighlightMid, palette.glassHighlightEnd) {
            Brush.linearGradient(
                listOf(palette.glassHighlightStart, palette.glassHighlightMid, palette.glassHighlightEnd),
            )
        }
    val innerBrush =
        remember(palette.glassInnerTop, palette.glassInnerBottom) {
            Brush.verticalGradient(listOf(palette.glassInnerTop, palette.glassInnerBottom))
        }
    val shadowMod =
        if (shadowElevation > 0.dp && !palette.isAmoled) {
            Modifier.shadow(
                elevation = shadowElevation,
                clip = false,
                shape = shape,
                ambientColor = palette.glassShadow,
                spotColor = palette.glassShadow,
            )
        } else {
            Modifier
        }

    when {
        resolved == EffectiveGlassTreatment.LIVE_GLASS && backdrop != null -> {
            val allowRefraction = decision.allowRefraction
            val allowBlur = decision.allowBlur
            Box(
                modifier =
                    modifier
                        .then(shadowMod)
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                vibrancy()
                                if (allowBlur) blur(metrics.glassBlurRadius.toPx())
                                if (allowRefraction) lens(metrics.glassLensHeight.toPx(), metrics.glassLensAmount.toPx())
                            },
                            onDrawSurface = {
                                drawRect(palette.glassTint)
                                drawRect(innerBrush)
                            },
                        ).border(BorderStroke(1.dp, rimBrush), shape)
                        .clip(shape),
                content = content,
            )
        }
        resolved == EffectiveGlassTreatment.LIGHTWEIGHT_GLASS -> {
            Box(
                modifier =
                    modifier
                        .then(shadowMod)
                        .clip(shape)
                        .background(palette.glassFallback, shape)
                        .background(innerBrush, shape)
                        .border(BorderStroke(1.dp, rimBrush), shape),
                content = content,
            )
        }
        else -> {
            Box(
                modifier =
                    modifier
                        .clip(shape)
                        .background(palette.surface, shape)
                        .border(BorderStroke(0.75.dp, palette.divider), shape),
                content = content,
            )
        }
    }
}
