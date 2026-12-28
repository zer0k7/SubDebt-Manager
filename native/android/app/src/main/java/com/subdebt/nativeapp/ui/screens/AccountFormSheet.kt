package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.state.AccountFormState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.BrandArtwork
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
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    var showLogoPicker by remember { mutableStateOf(false) }
    var selectedBrandOverride by remember { mutableStateOf<String?>(null) }
    val resolvedBrand =
        remember(form.name, form.accountType, selectedBrandOverride) {
            val fallback =
                when (form.accountType) {
                    DomainAccountType.CASH -> "generic_cash"
                    DomainAccountType.WALLET -> "generic_wallet"
                    else -> "generic_bank"
                }
            BrandResolver.resolve(overrideBrandId = selectedBrandOverride, displayName = form.name, fallbackGenericId = fallback)
        }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(
            text = if (form.editingAccountId == null) "New account" else "Edit account",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BrandArtwork(brand = resolvedBrand, size = 40.dp)
            Text(
                resolvedBrand.displayName,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(stringResource(R.string.brand_change_logo), { showLogoPicker = true }, variant = SubDebtButtonVariant.SECONDARY)
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(
            value = form.name,
            onValueChange = onNameChange,
            label = "Account name",
            placeholder = "Bank, Cash, or Wallet",
            error = form.errorMessage,
        )
        if (form.editingAccountId == null) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DomainAccountType.entries, key = { it.name }) { type ->
                    FilterChip(
                        selected = form.accountType == type,
                        onClick = { onTypeChange(type) },
                        label = { Text(type.label) },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtTextField(
                value = form.openingBalanceInput,
                onValueChange = onOpeningChange,
                label = "Opening balance (INR)",
                leadingText = "₹",
                textStyle = SubDebtType.inputAmount,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Text(
                text = "Opening money is neither income nor spending.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textTertiary,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(
            value = form.maskedIdentifier,
            onValueChange = onMaskedIdChange,
            label = "Masked identifier (optional)",
            placeholder = "Last 4 digits only",
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Allow negative balance", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Switch(checked = form.allowOverdraft, onCheckedChange = onOverdraftChange)
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubDebtButton("Cancel", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton("Save account", onSubmit, loading = form.isSubmitting, modifier = Modifier.weight(1.4f))
        }
    }

    BrandLogoPickerSheet(
        isOpen = showLogoPicker,
        selectedBrandId = selectedBrandOverride ?: resolvedBrand.id,
        onSelect = { entry -> selectedBrandOverride = entry?.id },
        onDismiss = { showLogoPicker = false },
    )
}
