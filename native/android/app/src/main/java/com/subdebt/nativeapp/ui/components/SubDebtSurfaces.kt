package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun HeroCardSurface(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusLarge)
    val treatment = SubDebtThemeDefaults.resolveGlassTreatment(GlassSurfaceRole.HERO_HEADER, hasBackdropSource = false)
    val bgBrush =
        remember(palette.heroTintTop, palette.heroTintBottom) {
            Brush.verticalGradient(listOf(palette.heroTintTop, palette.heroTintBottom))
        }
    val rimBrush =
        remember(palette.glassHighlightStart, palette.glassHighlightEnd) {
            Brush.linearGradient(listOf(palette.glassHighlightStart, palette.glassHighlightEnd))
        }
    val borderStroke =
        if (treatment == EffectiveGlassTreatment.SOLID) {
            BorderStroke(1.dp, palette.divider)
        } else {
            BorderStroke(1.dp, rimBrush)
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (treatment == EffectiveGlassTreatment.SOLID) palette.surface else palette.surfaceElevated, shape)
                .then(if (treatment != EffectiveGlassTreatment.SOLID) Modifier.background(bgBrush, shape) else Modifier)
                .border(borderStroke, shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        content = content,
    )
}

@Composable
fun GroupedInfoCard(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        content = content,
    )
}
