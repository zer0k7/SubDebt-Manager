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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainOccurrenceStatus
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.state.PlanDetailSheetState
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.DirectionBadge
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
    onChangeBrand: ((String) -> Unit)? = null,
    selectedBrandId: String? = null,
) {
    val det = state.detail
    if (!state.isOpen || det == null) return
    val plan = det.plan
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val brand =
        remember(selectedBrandId, plan.name) {
            BrandResolver.resolve(
                overrideBrandId = selectedBrandId,
                displayName = plan.name,
                fallbackGenericId = "generic_plan",
            )
        }
    val accountName =
        accounts.firstOrNull { it.id == plan.accountId }?.name
            ?: if (plan.accountId.isNullOrBlank()) "None (unlinked)" else "Archived / unknown"
    var cancelDialogOpen by remember(plan.id) { mutableStateOf(false) }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BrandArtwork(brand = brand, size = 44.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(plan.name, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                val nextFmt = DisplayFormatters.formatIsoDate(plan.nextDueDate)
                Text(
                    text = "${plan.kind.label} · ${plan.scheduleKind.label} · Next $nextFmt",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
            }
            if (onChangeBrand != null) {
                SubDebtButton(
                    text = "Logo",
                    onClick = { onChangeBrand(plan.id) },
                    variant = SubDebtButtonVariant.SECONDARY,
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Remaining due: ${DisplayFormatters.formatMinorDisplay(plan.remainingDueMinor, plan.currency)}",
            style = SubDebtType.summaryAmount,
            color = if (plan.isOverdue) palette.payable else palette.textPrimary,
        )

        Spacer(modifier = Modifier.height(10.dp))
        val infoShape = RoundedCornerShape(metrics.radiusMedium)
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceSubtle, infoShape)
                    .border(BorderStroke(1.dp, palette.divider), infoShape)
                    .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DetailMetaRow("Status", plan.status.label)
            DetailMetaRow("Category", plan.category.ifBlank { "General" })
            DetailMetaRow("Account", accountName)
            val payerLabel = if (plan.payerMode == "other") "Someone else pays" else "You pay"
            if (plan.isShared) {
                val shareFmt = DisplayFormatters.formatMinorDisplay(plan.myShareMinor, plan.currency)
                DetailMetaRow("Shared cost", "Your share $shareFmt · $payerLabel")
            } else {
                DetailMetaRow("Payer", payerLabel)
            }
            DetailMetaRow(
                "Renewal",
                if (plan.autoRenewExpected) "Auto-renew expected" else "Manual renewal",
            )
            if (!plan.cutoffLocalTime.isNullOrBlank()) {
                DetailMetaRow("Cutoff time", plan.cutoffLocalTime)
            }
            val leadText =
                if (plan.reminderLeadDays.isNotEmpty()) {
                    " (${plan.reminderLeadDays.joinToString(",")}d)"
                } else {
                    ""
                }
            DetailMetaRow("Reminder", "${plan.reminderMode.label}$leadText")
            if (!plan.note.isNullOrBlank()) {
                DetailMetaRow("Note", plan.note)
            }
        }

        val activeId = plan.activeOccurrenceId
        if (plan.status == DomainPlanStatus.ACTIVE && activeId != null && plan.remainingDueMinor > 0L) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Record payment or recharge", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                state.payAmountInput,
                { v -> onChange { it.copy(payAmountInput = v) } },
                "Payment amount (${plan.currency})",
                leadingText = DisplayFormatters.currencySymbol(plan.currency).trim(),
                error = state.errorMessage,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(accounts.filter { !it.isArchived }, key = { it.id }) { acc ->
                    FilterChip(
                        state.payAccountId == acc.id,
                        { onChange { it.copy(payAccountId = acc.id) } },
                        { Text(acc.name) },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtTextField(
                state.payEffectiveDate,
                { v -> onChange { it.copy(payEffectiveDate = v) } },
                "Payment date (YYYY-MM-DD)",
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton(
                    "Skip",
                    { onSkipOccurrence(activeId, plan.id) },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
                SubDebtButton(
                    "Confirm pay",
                    onPay,
                    loading = state.isSubmitting,
                    modifier = Modifier.weight(1.5f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Link existing expense (no extra debit)",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                state.linkEventIdInput,
                { v -> onChange { it.copy(linkEventIdInput = v) } },
                "Event ID",
            )
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtButton(
                "Link expense",
                { onLinkExpense(activeId, plan.id) },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (det.occurrences.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Payment & renewal history", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                det.occurrences.forEach { occ ->
                    val shape = RoundedCornerShape(metrics.radiusSmall)
                    val tone =
                        when (occ.status) {
                            DomainOccurrenceStatus.PAID -> BadgeTone.RECEIVABLE
                            DomainOccurrenceStatus.PARTIAL -> BadgeTone.OVERDUE
                            DomainOccurrenceStatus.OPEN -> BadgeTone.NEUTRAL
                            DomainOccurrenceStatus.SKIPPED, DomainOccurrenceStatus.CANCELLED -> BadgeTone.NEUTRAL
                        }
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(palette.surfaceSubtle, shape)
                                .border(BorderStroke(1.dp, palette.divider), shape)
                                .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = DisplayFormatters.formatIsoDate(occ.dueDate),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                            DirectionBadge(label = occ.status.label, tone = tone)
                        }
                        val expFmt = DisplayFormatters.formatMinorDisplay(occ.expectedAmountMinor, plan.currency)
                        val paidFmt = DisplayFormatters.formatMinorDisplay(occ.paidMinor, plan.currency)
                        Text(
                            text = "Expected $expFmt · Paid $paidFmt",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                        )
                        occ.linkedEventIds.forEach { eid ->
                            SubDebtButton(
                                text = "Unlink $eid",
                                onClick = { onUnlinkExpense(occ.id, eid, plan.id) },
                                variant = SubDebtButtonVariant.SECONDARY,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        if (det.lifecycleActions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = palette.divider)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Lifecycle log", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                det.lifecycleActions.forEach { entry ->
                    Text(
                        text = entry,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton(
                "Edit",
                { onEdit(plan) },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            if (plan.status == DomainPlanStatus.ACTIVE) {
                SubDebtButton(
                    "Pause",
                    { onSetStatus(plan.id, DomainPlanStatus.PAUSED) },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            } else {
                SubDebtButton(
                    "Resume",
                    { onSetStatus(plan.id, DomainPlanStatus.ACTIVE) },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Cancel assistant",
            onClick = { cancelDialogOpen = true },
            variant = SubDebtButtonVariant.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            "End plan locally",
            { onSetStatus(plan.id, DomainPlanStatus.ENDED) },
            variant = SubDebtButtonVariant.DESTRUCTIVE,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Ending a plan here does not cancel any provider subscription.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }

    PlanCancelDialog(
        isOpen = cancelDialogOpen,
        plan = plan,
        onMarkEnded = { onSetStatus(plan.id, DomainPlanStatus.ENDED) },
        onDismiss = { cancelDialogOpen = false },
    )
}

@Composable
private fun DetailMetaRow(
    label: String,
    value: String,
) {
    val palette = SubDebtThemeDefaults.palette
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
            modifier = Modifier.padding(end = 12.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = palette.textPrimary,
        )
    }
}
