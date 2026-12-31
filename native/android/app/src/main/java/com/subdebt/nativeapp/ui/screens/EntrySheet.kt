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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainOverpaymentChoice
import com.subdebt.nativeapp.data.DomainSettlementMode
import com.subdebt.nativeapp.state.EntryFormState
import com.subdebt.nativeapp.state.formatEditableAmount
import com.subdebt.nativeapp.ui.components.AccountRow
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.math.BigDecimal
import java.math.RoundingMode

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
    onOpeningBalanceChange: ((Boolean) -> Unit)? = null,
    onCreateAccount: (() -> Unit)? = null,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val focusRequester = remember { FocusRequester() }
    var showAccountPicker by remember { mutableStateOf(false) }

    val activeAccounts =
        remember(accounts, form.currency) {
            accounts.filter { !it.isArchived && it.currency == form.currency }
        }
    val hasOtherCurrencyAccounts =
        remember(accounts, form.currency) {
            accounts.any { !it.isArchived && it.currency != form.currency }
        }
    val selectedAccount =
        remember(activeAccounts, form.linkedAccountId) {
            activeAccounts.firstOrNull { it.id == form.linkedAccountId }
        }

    LaunchedEffect(form.isOpen) {
        showAccountPicker = false
        runCatching { focusRequester.requestFocus() }
    }

    if (showAccountPicker) {
        EntryAccountPicker(
            choices = activeAccounts,
            selectedId = form.linkedAccountId.orEmpty(),
            onSelect = { account ->
                onLinkedAccountChange(account.id)
                showAccountPicker = false
            },
            onCreate = {
                showAccountPicker = false
                onCreateAccount?.invoke()
            },
            onDismiss = { showAccountPicker = false },
        )
        return
    }

    val saveLabel =
        when {
            form.settlementMode == DomainSettlementMode.TARGET_OBLIGATION -> "Save repayment"
            form.settlementMode == DomainSettlementMode.FIFO_OLDEST_FIRST -> "Save settlement"
            form.direction == DomainDirection.GAVE -> "Save gave"
            else -> "Save got"
        }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = form.personName,
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (form.isOpeningBalance && onOpeningBalanceChange == null) {
                DirectionBadge(label = "Opening balance", tone = BadgeTone.NEUTRAL)
            }
        }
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
            leadingText = DisplayFormatters.currencySymbol(form.currency),
            textStyle = SubDebtType.inputAmount,
            error = form.errorMessage,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.focusRequester(focusRequester),
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Account link (optional)",
            style = MaterialTheme.typography.labelLarge,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        if (activeAccounts.isEmpty()) {
            val infoShape = RoundedCornerShape(metrics.radiusSmall)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceSubtle, infoShape)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "No active ${form.currency} accounts match this ledger.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text =
                        if (hasOtherCurrencyAccounts) {
                            "Existing accounts use another currency, so this entry saves as ledger-only."
                        } else {
                            "This entry saves as ledger-only without changing any account balance."
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
            }
        } else {
            GroupedSection(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { showAccountPicker = true }
                        .semantics { contentDescription = "Choose linked account" },
            ) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectedAccount == null) {
                        Column(
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = "Ledger only",
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                            )
                            Text(
                                text = "Tap to link a ${form.currency} account",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textTertiary,
                            )
                        }
                    } else {
                        AccountRow(selectedAccount, Modifier.weight(1f))
                        IconButton(
                            onClick = { onLinkedAccountChange(null) },
                            modifier =
                                Modifier.defaultMinSize(
                                    minWidth = metrics.minTouchTarget,
                                    minHeight = metrics.minTouchTarget,
                                ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Use ledger only",
                                tint = palette.textSecondary,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = palette.textSecondary,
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

        if (form.settlementMode == DomainSettlementMode.NEW_OBLIGATION && onOpeningBalanceChange != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = metrics.minTouchTarget),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Opening balance",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Mark as carried-forward balance from before today",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
                Switch(
                    checked = form.isOpeningBalance,
                    onCheckedChange = onOpeningBalanceChange,
                )
            }
        }

        form.preview?.let { preview ->
            Spacer(modifier = Modifier.height(12.dp))
            val previewShape = RoundedCornerShape(metrics.radiusSmall)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.accentSoft, previewShape)
                        .border(BorderStroke(1.dp, palette.accent.copy(alpha = 0.25f)), previewShape)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = preview.summaryMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Projected balance: ${
                        DisplayFormatters.formatMinorDisplay(preview.projectedNetMinor, preview.currency)
                    }",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
            }
        }

        form.pendingOverpaymentExcessMinor?.let { excessMinor ->
            val owedMinor =
                form.preview?.allocatedTotalMinor?.takeIf { it > 0L }
                    ?: computeOwedMinorFallback(form.amountInput, excessMinor, form.currency)
            Spacer(modifier = Modifier.height(12.dp))
            val warnShape = RoundedCornerShape(metrics.radiusSmall)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.overdueSoft, warnShape)
                        .border(BorderStroke(1.dp, palette.overdue.copy(alpha = 0.3f)), warnShape)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Extra ${
                        DisplayFormatters.formatMinorDisplay(excessMinor, form.currency)
                    } remains after clearing open entries.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                if (owedMinor != null && owedMinor > 0L) {
                    SubDebtButton(
                        text = "Cap to owed amount (${DisplayFormatters.formatMinorDisplay(owedMinor, form.currency)})",
                        onClick = { onAmountChange(formatEditableAmount(owedMinor, form.currency)) },
                        variant = SubDebtButtonVariant.SECONDARY,
                        enabled = !form.isSubmitting,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
        EntryDateField(
            value = form.effectiveDate,
            onChange = onDateChange,
            modifier = Modifier.fillMaxWidth(),
        )
        if (form.settlementMode == DomainSettlementMode.NEW_OBLIGATION) {
            Spacer(modifier = Modifier.height(10.dp))
            EntryDueDateField(
                value = form.dueDate,
                onChange = onDueDateChange,
                modifier = Modifier.fillMaxWidth(),
            )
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
                variant =
                    if (form.direction == DomainDirection.GAVE) {
                        SubDebtButtonVariant.GAVE
                    } else {
                        SubDebtButtonVariant.GOT
                    },
                loading = form.isSubmitting,
                modifier = Modifier.weight(1.5f),
            )
        }
    }
}

private fun computeOwedMinorFallback(
    amountInput: String,
    excessMinor: Long,
    currency: String,
): Long? {
    val scale =
        when (currency.uppercase()) {
            "JPY", "KRW", "VND" -> 0
            "BHD", "KWD", "OMR" -> 3
            else -> 2
        }
    return runCatching {
        val cleaned = amountInput.replace(",", "").trim()
        if (cleaned.isEmpty()) return null
        val requestedMinor =
            BigDecimal(cleaned)
                .movePointRight(scale)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        (requestedMinor - excessMinor).takeIf { it > 0L }
    }.getOrNull()
}
