package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.surface)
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
                .background(palette.surface, shape),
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
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget)) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = palette.accent)
            }
        }
    }
}
