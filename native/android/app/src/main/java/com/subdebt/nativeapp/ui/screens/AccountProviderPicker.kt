package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.AccountIdentity
import com.subdebt.nativeapp.brands.BrandCatalog
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.EditorWindow
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
internal fun AccountProviderPicker(
    type: DomainAccountType,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val palette = SubDebtThemeDefaults.palette
    val candidates =
        remember(query) {
            AccountIdentity.providers(query)
        }
    EditorWindow(onDismissRequest = onDismiss, isPrivate = false, compactActions = true, actions = {
        SubDebtButton("Cancel", onDismiss, Modifier.fillMaxWidth(), SubDebtButtonVariant.SECONDARY)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Provider and logo", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
            SubDebtTextField(query, { query = it }, "Search banks and products")
            AdaptiveGroup(columns = 2, minCell = 130.dp) {
                SubDebtButton("Automatic", { onSelect(null) }, Modifier.weight(1f), SubDebtButtonVariant.TONAL)
                SubDebtButton("Generic", { onSelect(AccountIdentity.genericId(type)) }, Modifier.weight(1f), SubDebtButtonVariant.SECONDARY)
            }
            if (candidates.isEmpty()) Text("No match. Use Generic and enter your own account name.", color = palette.textSecondary)
            GroupedSection {
                candidates.forEach { brand ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("provider_${brand.id}")
                            .selectable(brand.id == selectedId) { onSelect(brand.id) }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BrandArtwork(brand)
                        Column(Modifier.weight(1f)) {
                            Text(brand.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            val parent = brand.parentIssuerId?.let { BrandCatalog.byId[it] }
                            val role = if (parent == null) brand.role.label else "${brand.role.label} · ${parent.displayName}"
                            Text(role, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                        if (brand.id == selectedId) Icon(Icons.Outlined.Check, "Selected", tint = palette.accent)
                    }
                }
            }
        }
    }
}
