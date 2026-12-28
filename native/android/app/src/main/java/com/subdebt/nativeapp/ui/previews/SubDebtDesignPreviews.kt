package com.subdebt.nativeapp.ui.previews

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.components.GroupedInfoCard
import com.subdebt.nativeapp.ui.components.HeroCardSurface
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtTheme
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
private fun SyntheticShowcase(
    mode: GlassRenderMode,
    dark: Boolean,
    label: String,
) {
    SubDebtTheme(
        preferences =
            AppPreferences(
                appearanceMode = if (dark) AppearanceMode.DARK else AppearanceMode.LIGHT,
                glassRenderMode = mode,
            ),
    ) {
        val palette = SubDebtThemeDefaults.palette
        val metrics = SubDebtThemeDefaults.metrics
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            HeroCardSurface {
                Text("Available funds (synthetic)", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Text("₹12,34,56,789.05", style = SubDebtType.displayAmount, color = palette.textPrimary)
                Text("Tabular INR formatting sample", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
            }
            GlassSurface(
                backdrop = null,
                role = GlassSurfaceRole.FLOATING_CONTROL,
                shape = RoundedCornerShape(metrics.radiusLarge),
                treatmentOverride =
                    when (mode) {
                        GlassRenderMode.SOLID -> EffectiveGlassTreatment.SOLID
                        else -> EffectiveGlassTreatment.LIGHTWEIGHT_GLASS
                    },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Date strip / floating control", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text("₹50.00", style = SubDebtType.rowAmount, color = palette.payable)
                }
            }
            GroupedInfoCard {
                Text("Private / Information group", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    "Always high contrast and readable in both themes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Preview(name = "Light Lightweight (K6 Power)", showBackground = true, widthDp = 360)
@Composable
private fun PreviewLightLightweight() = SyntheticShowcase(GlassRenderMode.LIGHTWEIGHT, false, "Light · Lightweight (API 30 / K6 Power)")

@Preview(name = "Dark Lightweight (K6 Power)", showBackground = true, widthDp = 360)
@Composable
private fun PreviewDarkLightweight() = SyntheticShowcase(GlassRenderMode.LIGHTWEIGHT, true, "Dark · Lightweight (API 30 / K6 Power)")

@Preview(name = "Light Solid (Private / Reduced)", showBackground = true, widthDp = 360)
@Composable
private fun PreviewLightSolid() = SyntheticShowcase(GlassRenderMode.SOLID, false, "Light · Solid (Private / Reduced)")

@Preview(name = "Dark Solid (Private / Reduced)", showBackground = true, widthDp = 360)
@Composable
private fun PreviewDarkSolid() = SyntheticShowcase(GlassRenderMode.SOLID, true, "Dark · Solid (Private / Reduced)")
