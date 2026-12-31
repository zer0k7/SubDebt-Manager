package com.subdebt.nativeapp.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainTimelineItem
import com.subdebt.nativeapp.data.DomainTimelineKind
import com.subdebt.nativeapp.state.CorrectionFormState
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.DirectionBadge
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
    onOpenAllocation: ((String) -> Unit)? = null,
) {
    val item = form.item
    if (!form.isOpen || item == null) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val isPayment = item.entityType == "payment"
    val inactive = item.isReversed || item.isVoided

    if (form.showConfirmReverse) {
        AlertDialog(
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(metrics.radiusLarge),
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            onDismissRequest = { onRequestConfirmReverse(false) },
            title = { Text(if (isPayment) "Reverse payment?" else "Void entry?") },
            text = {
                Text(
                    if (isPayment) {
                        "This marks the payment reversed, keeps it in history, and restores the linked balance."
                    } else {
                        "This voids the entry while keeping an audit record. " +
                            "Entries with active repayments cannot be voided until reversed."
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (isPayment) "Payment trail" else "Entry details",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
            when {
                item.isVoided -> DirectionBadge(label = "Voided", tone = BadgeTone.NEUTRAL)
                item.isReversed -> DirectionBadge(label = "Reversed", tone = BadgeTone.NEUTRAL)
                item.isOverdue -> DirectionBadge(label = "Overdue", tone = BadgeTone.OVERDUE)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text =
                "This entry: ${
                    DisplayFormatters.formatMinorDisplay(item.amountMinor, item.currency)
                } · ${DisplayFormatters.formatIsoDate(item.effectiveDate)}",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        if (!item.dueDate.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Due date: ${DisplayFormatters.formatIsoDate(item.dueDate)}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.isOverdue && !inactive) palette.overdue else palette.textSecondary,
            )
        }
        item.note?.takeIf { it.isNotBlank() }?.let { noteText ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Note: $noteText",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
        }
        item.lifetimeRepaidMinor?.let { repaid ->
            if (isPayment && repaid > item.amountMinor) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        "Lifetime repaid on linked entry: " +
                            DisplayFormatters.formatMinorDisplay(repaid, item.currency),
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SubDebtButton(
            text = "Share receipt summary",
            onClick = {
                val summary = buildReceiptSummaryText(item)
                val send =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, summary)
                    }
                runCatching {
                    context.startActivity(Intent.createChooser(send, "Share receipt summary"))
                }
            },
            variant = SubDebtButtonVariant.TONAL,
            leadingIcon = Icons.Outlined.Share,
            modifier = Modifier.fillMaxWidth(),
        )

        if (item.allocations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            val trailShape = RoundedCornerShape(metrics.radiusSmall)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surface, trailShape)
                        .border(BorderStroke(1.dp, palette.divider), trailShape)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Linked allocations (${item.allocations.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
                item.allocations.forEachIndexed { idx, alloc ->
                    if (idx > 0) HorizontalDivider(color = palette.divider)
                    val rowMod =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .let { base ->
                                if (onOpenAllocation != null) {
                                    base.clickable { onOpenAllocation(alloc.obligationId) }
                                } else {
                                    base
                                }
                            }.padding(vertical = 4.dp)
                    Row(
                        modifier = rowMod,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text =
                                    "${DisplayFormatters.formatMinorDisplay(alloc.amountMinor, item.currency)} → " +
                                        (
                                            alloc.obligationNote
                                                ?: DisplayFormatters.formatIsoDate(alloc.obligationEffectiveDate)
                                        ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (alloc.isActive) palette.textPrimary else palette.textTertiary,
                            )
                            Text(
                                text =
                                    if (!alloc.isActive) {
                                        "Reversed allocation"
                                    } else {
                                        "Remaining on entry: " +
                                            DisplayFormatters.formatMinorDisplay(
                                                alloc.obligationRemainingMinor,
                                                item.currency,
                                            )
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                        if (onOpenAllocation != null) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Open linked entry",
                                tint = palette.textSecondary,
                            )
                        }
                    }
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
                leadingText = DisplayFormatters.currencySymbol(item.currency),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(modifier = Modifier.height(10.dp))
            EntryDateField(
                value = form.newEffectiveDate,
                onChange = onDateChange,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            EntryDueDateField(
                value = form.newDueDate,
                onChange = onDueDateChange,
                modifier = Modifier.fillMaxWidth(),
            )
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

private fun buildReceiptSummaryText(item: DomainTimelineItem): String {
    val kindLabel =
        when (item.kind) {
            DomainTimelineKind.OBLIGATION_GAVE -> if (item.isOpeningBalance) "Opening gave" else "You gave"
            DomainTimelineKind.OBLIGATION_GOT -> if (item.isOpeningBalance) "Opening got" else "You got"
            DomainTimelineKind.PAYMENT_GAVE -> "Paid back"
            DomainTimelineKind.PAYMENT_GOT -> "Collected"
            DomainTimelineKind.REVERSAL -> "Reversed payment"
        }
    val status =
        when {
            item.isVoided -> "Voided"
            item.isReversed -> "Reversed"
            item.isOverdue -> "Overdue"
            else -> "Recorded"
        }
    val lines = mutableListOf<String>()
    lines.add("Self-recorded ledger entry (not a bank receipt)")
    lines.add("Type: $kindLabel ($status)")
    lines.add("Amount: ${DisplayFormatters.formatMinorDisplay(item.amountMinor, item.currency)}")
    lines.add("Date: ${DisplayFormatters.formatIsoDate(item.effectiveDate)}")
    item.dueDate?.takeIf { it.isNotBlank() }?.let {
        lines.add("Due date: ${DisplayFormatters.formatIsoDate(it)}")
    }
    item.note?.takeIf { it.isNotBlank() }?.let {
        lines.add("Note: $it")
    }
    if (item.allocations.isNotEmpty()) {
        lines.add("Linked allocations:")
        item.allocations.forEach { alloc ->
            val state = if (alloc.isActive) "" else " [reversed]"
            val ref = alloc.obligationNote ?: DisplayFormatters.formatIsoDate(alloc.obligationEffectiveDate)
            lines.add("- ${DisplayFormatters.formatMinorDisplay(alloc.amountMinor, item.currency)} to $ref$state")
        }
    }
    return lines.joinToString("\n")
}
