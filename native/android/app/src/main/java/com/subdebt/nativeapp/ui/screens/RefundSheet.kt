package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.state.RefundFormState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RefundSheet(
    form: RefundFormState,
    accounts: List<DomainAccountSummary>,
    onChange: ((RefundFormState) -> RefundFormState) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val orig = form.originalEvent
    if (!form.isOpen || orig == null) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val symbol = DisplayFormatters.currencySymbol(orig.currency)

    AdaptiveEditorScaffold(
        onDismissRequest = onDismiss,
        tabletopHeader = "Refund · $symbol${form.amountInput.ifBlank { "0" }}",
    ) {
        Text("Record refund", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Refunds reduce net spending and are never booked as income.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtTextField(
            value = form.amountInput,
            onValueChange = { v -> onChange { it.copy(amountInput = v) } },
            label = "Refund amount (max ${DisplayFormatters.formatMinorDisplay(orig.refundableMinor, orig.currency)})",
            leadingText = symbol,
            error = form.errorMessage,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )

        if (orig.refundableCategories.size > 1) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Allocate refund by category",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Text(
                "Leave blank to apply automatically within remaining category caps.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textTertiary,
            )
            orig.refundableCategories.forEach { catBal ->
                Spacer(modifier = Modifier.height(8.dp))
                SubDebtTextField(
                    value = form.categoryAllocations[catBal.category].orEmpty(),
                    onValueChange = { v ->
                        onChange { it.copy(categoryAllocations = it.categoryAllocations + (catBal.category to v)) }
                    },
                    label =
                        "${catBal.category} (left ${
                            DisplayFormatters.formatMinorDisplay(catBal.refundableMinor, orig.currency)
                        })",
                    leadingText = symbol,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = form.targetAccountId.isEmpty(),
                onClick = { onChange { it.copy(targetAccountId = "") } },
                label = { Text("Unlinked cash") },
                modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
            )
            accounts.filter { !it.isArchived && it.currency == orig.currency }.forEach { acc ->
                FilterChip(
                    selected = form.targetAccountId == acc.id,
                    onClick = { onChange { it.copy(targetAccountId = acc.id) } },
                    label = { Text(acc.name) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        EntryDateField(form.effectiveDate, { v -> onChange { it.copy(effectiveDate = v) } }, Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(
            value = form.note,
            onValueChange = { v -> onChange { it.copy(note = v) } },
            label = "Note (optional)",
        )
        Spacer(modifier = Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubDebtButton("Cancel", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton("Save refund", onSubmit, loading = form.isSubmitting, modifier = Modifier.weight(1.4f))
        }
    }
}
