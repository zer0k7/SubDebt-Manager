package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.brands.BrandEntry
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.brands.BrandRole
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun BrandLogoPickerSheet(
    isOpen: Boolean,
    selectedBrandId: String?,
    roleFilter: BrandRole? = null,
    onSelect: (BrandEntry?) -> Unit,
    onDismiss: () -> Unit,
    fallbackGenericId: String? = null,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    var query by remember { mutableStateOf("") }
    val candidates = remember(query, roleFilter) { BrandResolver.suggestCandidates(query, roleFilter) }
    val resolvedGenericId =
        fallbackGenericId
            ?: when (roleFilter) {
                BrandRole.SERVICE, BrandRole.PRODUCT -> "generic_plan"
                BrandRole.NETWORK -> "generic_card"
                else -> "generic_bank"
            }

    AdaptiveEditorScaffold(
        onDismissRequest = onDismiss,
        tabletopHeader = stringResource(R.string.brand_change_logo),
    ) {
        Text(
            stringResource(R.string.brand_change_logo),
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Text(
            "Offline catalog only. Suggestions never auto-assign without your tap.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(8.dp))

        SubDebtTextField(query, { query = it }, "Search bank, network, or service")
        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton(stringResource(R.string.brand_reset_auto), {
                onSelect(null)
                onDismiss()
            }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton(stringResource(R.string.brand_generic_symbol), {
                onSelect(BrandResolver.resolve(canonicalId = resolvedGenericId, fallbackGenericId = resolvedGenericId))
                onDismiss()
            }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            candidates.take(80).forEach { entry ->
                val active = entry.id == selectedBrandId
                val shape = RoundedCornerShape(metrics.radiusMedium)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .background(if (active) palette.accentSoft else palette.surface, shape)
                            .border(
                                BorderStroke(
                                    if (active) 1.5.dp else 1.dp,
                                    if (active) palette.accent else palette.divider,
                                ),
                                shape,
                            )
                            .clickable {
                                onSelect(entry)
                                onDismiss()
                            }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BrandArtwork(brand = entry, size = 34.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            entry.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            entry.role.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
