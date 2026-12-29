package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.state.CorrectionFormState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun EntryDetailSheet(
    form: CorrectionFormState,
    onAmountChange: (String) -> Unit,
    onDateChange: (String) -> Unit,
    onDueDateChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onReasonChange: (String) -> Unit,
    onSaveCorrection: () -> Unit,
    onRequestConfirmReverse: (Boolean) -> Unit,
    onConfirmReverse: () -> Unit,
    onDismiss: () -> Unit,
) {
    val item = form.item
    if (!form.isOpen || item == null) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val isPayment = item.entityType == "payment"
    val inactive = item.isReversed || item.isVoided

    if (form.showConfirmReverse) {
        AlertDialog(
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(SubDebtThemeDefaults.metrics.radiusLarge),
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            onDismissRequest = { onRequestConfirmReverse(false) },
            title = { Text(if (isPayment) "Reverse payment?" else "Void entry?") },
            text = {
                Text(
                    if (isPayment) {
                        "This marks the payment reversed, keeps it in history, and restores the linked balance."
                    } else {
                        "This voids the entry while keeping an audit record. Entries with active repayments cannot be voided until reversed."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = onConfirmReverse) {
                    Text(if (isPayment) "Reverse" else "Void", color = palette.payable)
                }
            },
            dismissButton = {
                TextButton(onClick = { onRequestConfirmReverse(false) }) {
                    Text("Cancel")
                }
            },
        )
        return
    }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(
            text = if (isPayment) "Payment trail" else "Entry details",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "This entry: ${DisplayFormatters.formatMinorDisplay(
                item.amountMinor,
                item.currency,
            )} · ${DisplayFormatters.formatIsoDate(item.effectiveDate)}",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        item.lifetimeRepaidMinor?.let { repaid ->
            if (isPayment && repaid > item.amountMinor) {
                Text(
                    text = "Lifetime repaid on linked entry: ${DisplayFormatters.formatMinorDisplay(repaid, item.currency)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                )
            }
        }

        if (item.allocations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surface, RoundedCornerShape(metrics.radiusSmall))
                        .border(BorderStroke(1.dp, palette.divider), RoundedCornerShape(metrics.radiusSmall))
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Linked allocations",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
                item.allocations.forEach { alloc ->
                    Text(
                        text = "${DisplayFormatters.formatMinorDisplay(
                            alloc.amountMinor,
                            item.currency,
                        )} → ${alloc.obligationNote ?: DisplayFormatters.formatIsoDate(
                            alloc.obligationEffectiveDate,
                        )}${if (!alloc.isActive) " (reversed)" else ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (alloc.isActive) palette.textSecondary else palette.textTertiary,
                    )
                }
            }
        }

        if (!form.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = form.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.payable,
            )
        }

        if (!inactive && !isPayment) {
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Correct entry",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtTextField(
                value = form.newAmountInput,
                onValueChange = onAmountChange,
                label = "Corrected amount (${item.currency})",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SubDebtTextField(
                    value = form.newEffectiveDate,
                    onValueChange = onDateChange,
                    label = "Date (YYYY-MM-DD)",
                    modifier = Modifier.weight(1f),
                )
                SubDebtTextField(
                    value = form.newDueDate,
                    onValueChange = onDueDateChange,
                    label = "Due date",
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtTextField(
                value = form.newNote,
                onValueChange = onNoteChange,
                label = "Note",
            )
            Spacer(modifier = Modifier.height(14.dp))
            SubDebtButton(
                text = "Save correction",
                onClick = onSaveCorrection,
                loading = form.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!inactive) {
            Spacer(modifier = Modifier.height(14.dp))
            SubDebtTextField(
                value = form.reverseReason,
                onValueChange = onReasonChange,
                label = "Reason (optional)",
            )
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtButton(
                text = if (isPayment) "Reverse payment" else "Void entry",
                onClick = { onRequestConfirmReverse(true) },
                variant = SubDebtButtonVariant.DESTRUCTIVE,
                enabled = !form.isSubmitting,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        SubDebtButton(
            text = "Close",
            onClick = onDismiss,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
