package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.AccountIdentity
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.state.AccountFormState
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.EditorWindow
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun AccountFormSheet(
    form: AccountFormState,
    onNameChange: (String) -> Unit,
    onTypeChange: (DomainAccountType) -> Unit,
    onMaskedIdChange: (String) -> Unit,
    onOpeningChange: (String) -> Unit,
    onOverdraftChange: (Boolean) -> Unit,
    onBrandChange: (String?) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    var picking by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val create = form.editingAccountId == null
    val brand =
        remember(form.name, form.accountType, form.brandId) {
            AccountIdentity.resolve(form.accountType, form.name, form.brandId)
        }
    if (picking) {
        AccountProviderPicker(form.accountType, form.brandId, {
            onBrandChange(it)
            picking = false
        }, { picking = false })
        return
    }
    EditorWindow(
        onDismissRequest = onDismiss,
        isPrivate = false,
        compactActions = true,
        actions = {
            AdaptiveGroup(columns = 2, minCell = 120.dp) {
                SubDebtButton("Cancel", onDismiss, Modifier.weight(1f), SubDebtButtonVariant.SECONDARY, enabled = !form.isSubmitting)
                SubDebtButton("Save account", onSubmit, Modifier.weight(1.5f), loading = form.isSubmitting)
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                if (create) "New account" else "Edit account",
                style = MaterialTheme.typography.headlineMedium,
                color = palette.textPrimary,
            )
            if (create) {
                Text("Account type", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                AdaptiveGroup(columns = 2, minCell = 116.dp, modifier = Modifier.selectableGroup()) {
                    DomainAccountType.entries.forEach { type ->
                        val active = form.accountType == type
                        SubDebtButton(
                            type.label,
                            { onTypeChange(type) },
                            Modifier.weight(1f).semantics { selected = active },
                            if (active) SubDebtButtonVariant.PRIMARY else SubDebtButtonVariant.SECONDARY,
                        )
                    }
                }
            }
            GroupedSection {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { picking = true }.padding(metrics.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BrandArtwork(brand, size = 40.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Provider and logo", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                        Text(AccountIdentity.description(brand), style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = palette.textSecondary)
                }
            }
            SubDebtTextField(
                form.name,
                onNameChange,
                "Account name",
                placeholder = if (form.accountType == DomainAccountType.CASH) "Cash on hand" else "My account",
                error = form.errorMessage,
            )
            if (create) {
                SubDebtTextField(
                    value = form.openingBalanceInput,
                    onValueChange = onOpeningChange,
                    label = "Opening balance (${form.currency})",
                    placeholder = "0",
                    leadingText = currencyPrefix(form.currency),
                    textStyle = SubDebtType.inputAmount,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Text(
                    "Opening balances do not count as income or spending.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            SubDebtButton(
                if (advanced) "Hide optional details" else "Optional details",
                { advanced = !advanced },
                variant = SubDebtButtonVariant.TEXT,
            )
            if (advanced) {
                SubDebtTextField(
                    AccountIdentity.mask(form.maskedIdentifier),
                    onMaskedIdChange,
                    "Last 4 digits",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Row(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Allow negative balance",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary,
                    )
                    Switch(checked = form.allowOverdraft, onCheckedChange = onOverdraftChange)
                }
            }
        }
    }
}
