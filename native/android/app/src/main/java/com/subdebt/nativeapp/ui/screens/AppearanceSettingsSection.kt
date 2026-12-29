package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.data.RowDensity
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.theme.ContrastUtils
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtColors
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader("Appearance")
        GroupedSection {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Theme", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    SegmentedBar(AppearanceMode.entries, preferences.appearanceMode, { it.label }, onAppearanceChange)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Accent", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        Text(preferences.accentOption.label, style = MaterialTheme.typography.labelSmall, color = palette.accent)
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(AccentOption.entries, key = { it.key }) { option ->
                            val selected = preferences.accentOption == option
                            val swatch = SubDebtColors.swatchColor(option, isDark = palette.isDark)
                            val checkTint = ContrastUtils.bestForegroundOn(swatch)
                            Box(
                                modifier =
                                    Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .then(
                                            if (selected) {
                                                Modifier.border(2.5.dp, palette.textPrimary, CircleShape)
                                            } else {
                                                Modifier.border(1.dp, palette.glassBorder, CircleShape)
                                            },
                                        ).clickable { onAccentChange(option) }
                                        .semantics { contentDescription = "${option.label} accent" },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = checkTint,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Row density", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    SegmentedBar(RowDensity.entries, preferences.rowDensity, { it.label }, onDensityChange)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val activeTreatment =
                        SubDebtThemeDefaults.resolveGlassTreatment(
                            GlassSurfaceRole.FLOATING_CONTROL,
                            hasBackdropSource = false,
                        )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Glass style", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        Text(activeTreatment.label, style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                    }
                    SegmentedBar(GlassRenderMode.entries, preferences.glassRenderMode, { it.label }, onGlassRenderModeChange)
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            palette.accent.copy(alpha = 0.28f),
                                            palette.receivable.copy(alpha = 0.16f),
                                            palette.surfaceSubtle,
                                        ),
                                    ),
                                ).padding(10.dp),
                    ) {
                        GlassSurface(
                            backdrop = null,
                            role = GlassSurfaceRole.FLOATING_CONTROL,
                            shape = RoundedCornerShape(12.dp),
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Sample balance", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                                Text("₹1,250", style = SubDebtType.rowAmount, color = palette.textPrimary)
                            }
                        }
                    }
                }
            }
            HorizontalDivider(color = palette.divider, thickness = 0.75.dp)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = metrics.minTouchTarget + 4.dp)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reduce motion", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                    Text(
                        "Calmer transitions and animations",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
                Switch(checked = preferences.reduceMotion, onCheckedChange = onReduceMotionChange)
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
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surfaceSubtle)
                .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { item ->
            val isSelected = item == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = metrics.minTouchTarget - 8.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isSelected) palette.surface else Color.Transparent)
                        .clickable { onSelect(item) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelFor(item),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) palette.textPrimary else palette.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
