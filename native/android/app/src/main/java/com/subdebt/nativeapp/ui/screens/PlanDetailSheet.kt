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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.state.PlanDetailSheetState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun PlanDetailSheet(
    state: PlanDetailSheetState,
    accounts: List<DomainAccountSummary>,
    onChange: ((PlanDetailSheetState) -> PlanDetailSheetState) -> Unit,
    onEdit: (DomainPlanRecord) -> Unit,
    onSetStatus: (String, DomainPlanStatus) -> Unit,
    onSkipOccurrence: (String, String) -> Unit,
    onPay: () -> Unit,
    onLinkExpense: (String, String) -> Unit,
    onUnlinkExpense: (String, String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val det = state.detail
    if (!state.isOpen || det == null) return
    val plan = det.plan
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(plan.name, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            text = "${plan.kind.label} · ${plan.scheduleKind.label} · Next ${DisplayFormatters.formatIsoDate(plan.nextDueDate)}",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Remaining due: ${DisplayFormatters.formatMinorDisplay(plan.remainingDueMinor, plan.currency)}",
            style = SubDebtType.summaryAmount,
            color = if (plan.isOverdue) palette.payable else palette.textPrimary,
        )

        if (plan.status == DomainPlanStatus.ACTIVE && plan.activeOccurrenceId != null && plan.remainingDueMinor > 0L) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Record payment or recharge", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                state.payAmountInput,
                { v ->
                    onChange {
                        it.copy(payAmountInput = v)
                    }
                },
                "Payment amount (INR)",
                leadingText = "₹",
                error = state.errorMessage,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                    ),
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(accounts.filter { !it.isArchived }, key = { it.id }) { acc ->
                    FilterChip(state.payAccountId == acc.id, {
                        onChange { it.copy(payAccountId = acc.id) }
                    }, { Text(acc.name) }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtTextField(state.payEffectiveDate, { v -> onChange { it.copy(payEffectiveDate = v) } }, "Payment date (YYYY-MM-DD)")
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Skip", {
                    onSkipOccurrence(plan.activeOccurrenceId, plan.id)
                }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
                SubDebtButton("Confirm pay", onPay, loading = state.isSubmitting, modifier = Modifier.weight(1.5f))
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Link existing expense (no extra debit)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(state.linkEventIdInput, { v -> onChange { it.copy(linkEventIdInput = v) } }, "Event ID")
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtButton("Link expense", {
                onLinkExpense(plan.activeOccurrenceId, plan.id)
            }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        }

        val linked =
            det.occurrences
                .firstOrNull { it.id == plan.activeOccurrenceId }
                ?.linkedEventIds
                .orEmpty()
        if (linked.isNotEmpty() && plan.activeOccurrenceId != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Linked expenses", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            linked.forEach { eid ->
                Spacer(modifier = Modifier.height(4.dp))
                SubDebtButton("Unlink $eid", {
                    onUnlinkExpense(plan.activeOccurrenceId, eid, plan.id)
                }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Edit", { onEdit(plan) }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            if (plan.status == DomainPlanStatus.ACTIVE) {
                SubDebtButton("Pause", {
                    onSetStatus(plan.id, DomainPlanStatus.PAUSED)
                }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            } else {
                SubDebtButton("Resume", {
                    onSetStatus(plan.id, DomainPlanStatus.ACTIVE)
                }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("End plan locally", {
            onSetStatus(plan.id, DomainPlanStatus.ENDED)
        }, variant = SubDebtButtonVariant.DESTRUCTIVE, modifier = Modifier.fillMaxWidth())
        Text(
            "Ending a plan here does not cancel any provider subscription.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
