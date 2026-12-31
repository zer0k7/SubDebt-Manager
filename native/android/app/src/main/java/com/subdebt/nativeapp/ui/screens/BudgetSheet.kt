package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.state.BudgetFormState
import com.subdebt.nativeapp.state.DEFAULT_CURRENCY
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun BudgetSheet(
    form: BudgetFormState,
    onCategoryChange: (String) -> Unit,
    onCapChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onDrillDown: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val isCategory = form.category != null
    val currency = DEFAULT_CURRENCY
    val symbol = DisplayFormatters.currencySymbol(currency)

    val headerLabel = if (isCategory) form.category else "Monthly"
    AdaptiveEditorScaffold(
        onDismissRequest = onDismiss,
        tabletopHeader = "$headerLabel cap · $symbol${form.capInput.ifBlank { "0" }}",
    ) {
        Text(
            text = if (isCategory) "Category cap (${form.monthKey})" else "Monthly cap (${form.monthKey})",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Text(
            text = "Leave removed to keep unconfigured, or enter 0 for a strict ${symbol}0 cap.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (isCategory) {
            SubDebtTextField(
                value = form.category.orEmpty(),
                onValueChange = onCategoryChange,
                label = "Category name",
                placeholder = "Groceries, Rent, Food",
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        SubDebtTextField(
            value = form.capInput,
            onValueChange = onCapChange,
            label = "Cap amount ($currency)",
            leadingText = symbol,
            textStyle = SubDebtType.inputAmount,
            error = form.errorMessage,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        if (!form.category.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtButton(
                text = "View matching spending",
                onClick = { onDrillDown(form.category) },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubDebtButton("Remove", onClear, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton("Save cap", onSubmit, loading = form.isSubmitting, modifier = Modifier.weight(1.4f))
        }
    }
}
