package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
    val innerSheen =
        remember(palette.glassInnerTop, palette.glassInnerBottom) {
            Brush.verticalGradient(listOf(palette.glassInnerTop, palette.glassInnerBottom))
        }
    val rimBrush =
        remember(palette.glassHighlightStart, palette.glassHighlightMid, palette.glassHighlightEnd) {
            Brush.linearGradient(listOf(palette.glassHighlightStart, palette.glassHighlightMid, palette.glassHighlightEnd))
        }
    val borderStroke =
        if (treatment == EffectiveGlassTreatment.SOLID) {
            BorderStroke(0.75.dp, palette.divider)
        } else {
            BorderStroke(1.dp, rimBrush)
        }
    val shadowMod =
        if (treatment != EffectiveGlassTreatment.SOLID && !palette.isAmoled) {
            Modifier.shadow(
                elevation = 8.dp,
                shape = shape,
                ambientColor = palette.glassShadow,
                spotColor = palette.glassShadow,
            )
        } else {
            Modifier
        }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .then(shadowMod)
                .clip(shape)
                .background(if (treatment == EffectiveGlassTreatment.SOLID) palette.surface else palette.surfaceElevated, shape)
                .then(if (treatment != EffectiveGlassTreatment.SOLID) Modifier.background(bgBrush, shape) else Modifier)
                .then(if (treatment != EffectiveGlassTreatment.SOLID) Modifier.background(innerSheen, shape) else Modifier)
                .border(borderStroke, shape)
                .padding(horizontal = 20.dp, vertical = 20.dp),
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
                .border(BorderStroke(0.75.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
        content = content,
    )
}

@Composable
fun GroupedSection(
    modifier: Modifier = Modifier,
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
                .border(BorderStroke(0.75.dp, palette.divider), shape),
        content = content,
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        if (actionLabel != null && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent,
                modifier =
                    Modifier
                        .defaultMinSize(minHeight = metrics.minTouchTarget / 1.5f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}
