package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.data.RowDensity
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
internal fun AppearanceSettingsSection(
    preferences: AppPreferences,
    onAppearanceChange: (AppearanceMode) -> Unit,
    onAccentChange: (AccentOption) -> Unit,
    onDensityChange: (RowDensity) -> Unit,
    onReduceMotionChange: (Boolean) -> Unit,
    onGlassRenderModeChange: (GlassRenderMode) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader("Appearance")
        AppearancePreviews(preferences, onAppearanceChange)
        GroupedSection {
            Column(Modifier.padding(metrics.cardPadding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                AccentPalette(preferences.accentOption, onAccentChange)
                HorizontalDivider(color = palette.divider)
                Text("Row density", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                SegmentedBar(RowDensity.entries, preferences.rowDensity, { it.label }, onDensityChange)
                HorizontalDivider(color = palette.divider)
                Text("Glass style", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                SegmentedBar(GlassRenderMode.entries, preferences.glassRenderMode, { it.label }, onGlassRenderModeChange)
                MaterialPreview()
            }
            HorizontalDivider(color = palette.divider)
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(preferences.reduceMotion, role = Role.Switch, onValueChange = onReduceMotionChange)
                    .padding(horizontal = metrics.cardPadding, vertical = metrics.rowVerticalPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Reduce motion", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                Switch(checked = preferences.reduceMotion, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun <T> SegmentedBar(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    AdaptiveGroup(
        columns = options.size,
        minCell = 92.dp,
        modifier =
            Modifier
                .selectableGroup()
                .clip(RoundedCornerShape(metrics.radiusSmall))
                .background(palette.surfaceSubtle)
                .padding(4.dp),
        gap = 2.dp,
    ) {
        options.forEach { item ->
            val active = item == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = metrics.minTouchTarget)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (active) palette.accent else Color.Transparent)
                        .selectable(active, role = Role.RadioButton) { onSelect(item) }
                        .padding(4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    labelFor(item),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) palette.onAccent else palette.textPrimary,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
