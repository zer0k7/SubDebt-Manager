package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainOverpaymentChoice
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.state.EntryFormState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun EntrySheet(
    form: EntryFormState,
    accounts: List<DomainAccountSummary>,
    hasOpenOppositeObligations: Boolean,
    onDirectionChange: (DomainDirection) -> Unit,
    onAmountChange: (String) -> Unit,
    onLinkedAccountChange: (String?) -> Unit,
    onModeChange: (DomainSettlementMode) -> Unit,
    onDateChange: (String) -> Unit,
    onDueDateChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onSubmit: (DomainOverpaymentChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val focusRequester = remember { FocusRequester() }
    val activeAccounts = accounts.filter { !it.isArchived && it.currency == form.currency }

    LaunchedEffect(form.isOpen) {
        runCatching { focusRequester.requestFocus() }
    }

    val saveLabel =
        when {
            form.settlementMode == DomainSettlementMode.TARGET_OBLIGATION -> "Save repayment"
            form.settlementMode == DomainSettlementMode.FIFO_OLDEST_FIRST -> "Save settlement"
            form.direction == DomainDirection.GAVE -> "Save gave"
            else -> "Save got"
        }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(
            text = form.personName,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Text(
            text =
                if (form.linkedAccountId == null) {
                    "Ledger-only entry. No account balance changes."
                } else {
                    "Linked to account. Principal never counts as income or spending."
                },
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val gaveSelected = form.direction == DomainDirection.GAVE
            FilterChip(
                selected = gaveSelected,
                onClick = { onDirectionChange(DomainDirection.GAVE) },
                label = { Text("You gave") },
                colors =
                    FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.receivableSoft,
                        selectedLabelColor = palette.receivable,
                    ),
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = metrics.minTouchTarget),
            )
            FilterChip(
                selected = !gaveSelected,
                onClick = { onDirectionChange(DomainDirection.GOT) },
                label = { Text("You got") },
                colors =
                    FilterChipDefaults.filterChipColors(
                        selectedContainerColor = palette.payableSoft,
                        selectedLabelColor = palette.payable,
                    ),
                modifier =
                    Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = metrics.minTouchTarget),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        SubDebtTextField(
            value = form.amountInput,
            onValueChange = onAmountChange,
            label = "Amount (${form.currency})",
            placeholder = "0",
            leadingText = if (form.currency == "INR") "₹" else null,
            textStyle = SubDebtType.inputAmount,
            error = form.errorMessage,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.focusRequester(focusRequester),
        )

        if (activeAccounts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Account link (optional)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "ledger_only") {
                    FilterChip(
                        selected = form.linkedAccountId == null,
                        onClick = { onLinkedAccountChange(null) },
                        label = { Text("Ledger only") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
                items(activeAccounts, key = { it.id }) { acc ->
                    FilterChip(
                        selected = form.linkedAccountId == acc.id,
                        onClick = { onLinkedAccountChange(acc.id) },
                        label = { Text(acc.name) },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
        }

        if (hasOpenOppositeObligations && form.settlementMode != DomainSettlementMode.TARGET_OBLIGATION) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = form.settlementMode == DomainSettlementMode.FIFO_OLDEST_FIRST,
                    onClick = { onModeChange(DomainSettlementMode.FIFO_OLDEST_FIRST) },
                    label = { Text("Settle oldest first") },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
                FilterChip(
                    selected = form.settlementMode == DomainSettlementMode.NEW_OBLIGATION,
                    onClick = { onModeChange(DomainSettlementMode.NEW_OBLIGATION) },
                    label = { Text("Separate entry") },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }

        form.preview?.let { preview ->
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.accentSoft, RoundedCornerShape(metrics.radiusSmall))
                        .border(BorderStroke(1.dp, palette.accent.copy(alpha = 0.25f)), RoundedCornerShape(metrics.radiusSmall))
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = preview.summaryMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Projected balance: ${DisplayFormatters.formatMinorDisplay(preview.projectedNetMinor, preview.currency)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
            }
        }

        form.pendingOverpaymentExcessMinor?.let { excessMinor ->
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.overdueSoft, RoundedCornerShape(metrics.radiusSmall))
                        .border(BorderStroke(1.dp, palette.overdue.copy(alpha = 0.3f)), RoundedCornerShape(metrics.radiusSmall))
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Extra ${DisplayFormatters.formatMinorDisplay(excessMinor, form.currency)} remains after clearing open entries.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                SubDebtButton(
                    text =
                        if (form.direction == DomainDirection.GOT) {
                            "Record extra as new borrowing"
                        } else {
                            "Record extra as new loan"
                        },
                    onClick = { onSubmit(DomainOverpaymentChoice.CREATE_OPPOSITE_OBLIGATION) },
                    loading = form.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubDebtTextField(
                value = form.effectiveDate,
                onValueChange = onDateChange,
                label = "Date (YYYY-MM-DD)",
                placeholder = "2026-12-28",
                modifier = Modifier.weight(1f),
            )
            if (form.settlementMode == DomainSettlementMode.NEW_OBLIGATION) {
                SubDebtTextField(
                    value = form.dueDate,
                    onValueChange = onDueDateChange,
                    label = "Due date",
                    placeholder = "Optional",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtTextField(
            value = form.note,
            onValueChange = onNoteChange,
            label = "Note (optional)",
            placeholder = "Purpose or short reminder",
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubDebtButton(
                text = "Cancel",
                onClick = onDismiss,
                variant = SubDebtButtonVariant.SECONDARY,
                enabled = !form.isSubmitting,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                text = saveLabel,
                onClick = { onSubmit(DomainOverpaymentChoice.REJECT) },
                variant = if (form.direction == DomainDirection.GAVE) SubDebtButtonVariant.GAVE else SubDebtButtonVariant.GOT,
                loading = form.isSubmitting,
                modifier = Modifier.weight(1.5f),
            )
        }
    }
}
