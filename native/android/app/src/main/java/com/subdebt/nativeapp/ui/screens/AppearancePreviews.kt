package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.theme.ContrastUtils
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtColors
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.systemAccent

@Composable
internal fun AppearancePreviews(
    preferences: AppPreferences,
    onSelect: (AppearanceMode) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val systemDark = isSystemInDarkTheme()
    val dynamic = preferences.accentOption == AccentOption.DYNAMIC
    val darkAccent = if (dynamic) systemAccent(true) else null
    val lightAccent = if (dynamic) systemAccent(false) else null
    AdaptiveGroup(columns = 4, minCell = 66.dp, modifier = Modifier.selectableGroup()) {
        AppearanceMode.entries.forEach { mode ->
            val selected = preferences.appearanceMode == mode
            val dark = mode == AppearanceMode.DARK || mode == AppearanceMode.AMOLED || (mode == AppearanceMode.SYSTEM && systemDark)
            val sample =
                remember(mode, dark, preferences.accentOption, darkAccent, lightAccent) {
                    if (dark) {
                        SubDebtColors.dark(preferences.accentOption, mode == AppearanceMode.AMOLED, darkAccent)
                    } else {
                        SubDebtColors.light(preferences.accentOption, lightAccent)
                    }
                }
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier.weight(1f).clip(shape).selectable(selected, role = Role.RadioButton) { onSelect(mode) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(sample.background)
                        .border(if (selected) 2.dp else 1.dp, if (selected) palette.accent else palette.divider, shape)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(Modifier.fillMaxWidth(0.42f).height(5.dp).background(sample.textPrimary, CircleShape))
                    Column(
                        Modifier.fillMaxWidth().background(sample.surface, RoundedCornerShape(6.dp)).padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(Modifier.fillMaxWidth(0.68f).height(6.dp).background(sample.textPrimary, CircleShape))
                        Box(Modifier.fillMaxWidth().height(3.dp).background(sample.accent, CircleShape))
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f).height(10.dp).background(sample.surfaceSubtle, CircleShape))
                        Box(Modifier.size(16.dp).background(sample.accent, CircleShape), contentAlignment = Alignment.Center) {
                            if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(12.dp), tint = sample.onAccent)
                        }
                    }
                }
                Text(
                    mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) palette.accent else palette.textSecondary,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AccentPalette(
    selected: AccentOption,
    onSelect: (AccentOption) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val dynamic = systemAccent(palette.isDark)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Accent", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(selected.label, style = MaterialTheme.typography.labelLarge, color = palette.accent)
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val diameter = SubDebtThemeDefaults.metrics.minTouchTarget
            FlowRow(
                modifier = Modifier.selectableGroup().fillMaxWidth(),
                maxItemsInEachRow = if (maxWidth >= diameter * 10) 10 else 5,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AccentOption.entries.forEach { option ->
                    val active = option == selected
                    val swatch =
                        remember(option, palette.isDark, dynamic) {
                            SubDebtColors.readableAccent(option, palette.isDark, dynamic)
                        }
                    Box(
                        Modifier
                            .size(diameter)
                            .clip(CircleShape)
                            .selectable(active, role = Role.RadioButton) { onSelect(option) }
                            .semantics { contentDescription = "${option.label} accent" }
                            .padding(2.dp)
                            .then(if (active) Modifier.border(2.dp, palette.textPrimary, CircleShape) else Modifier)
                            .padding(5.dp)
                            .background(swatch, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active || option == AccentOption.DYNAMIC) {
                            Icon(
                                if (active) Icons.Outlined.Check else Icons.Outlined.Palette,
                                null,
                                Modifier.size(20.dp),
                                tint = ContrastUtils.bestForegroundOn(swatch),
                            )
                        }
                    }
                }
            }
        }
        if (selected == AccentOption.DYNAMIC && dynamic == null) {
            Text(
                "System color is unavailable. Using SubDebt teal.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
    }
}

@Composable
internal fun MaterialPreview() {
    val palette = SubDebtThemeDefaults.palette
    val treatment = SubDebtThemeDefaults.resolveGlassTreatment(GlassSurfaceRole.FLOATING_CONTROL, hasBackdropSource = true)
    val backdrop = if (treatment == EffectiveGlassTreatment.LIVE_GLASS) rememberLayerBackdrop { drawContent() } else null
    val heights = remember { floatArrayOf(0.42f, 0.68f, 0.28f, 0.78f, 0.56f, 0.88f, 0.38f, 0.7f) }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize().then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)) {
            drawRect(palette.surfaceSubtle)
            val bar = size.width / 11
            heights.forEachIndexed { index, height ->
                drawRoundRect(
                    color = palette.accent.copy(alpha = 0.58f),
                    topLeft = Offset(bar * (index * 1.35f + 0.25f), size.height * (1 - height)),
                    size = Size(bar, size.height * height + bar),
                    cornerRadius = CornerRadius(bar / 2),
                )
            }
        }
        GlassSurface(backdrop, Modifier.padding(16.dp), shape = CircleShape, shadowElevation = 4.dp) {
            Text(
                treatment.label,
                Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
