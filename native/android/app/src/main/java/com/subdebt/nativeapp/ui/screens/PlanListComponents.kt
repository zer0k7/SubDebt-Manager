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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.GroupedInfoCard
import com.subdebt.nativeapp.ui.components.SwipeActionRow
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

internal enum class PlanFilter(
    val label: String,
) {
    ALL("All"),
    ACTIVE("Active"),
    DUE_SOON("Due soon"),
    TRIALS("Trials"),
    PAUSED("Paused"),
    ENDED("Ended"),
}

internal enum class PlanSort(
    val label: String,
) {
    DUE_DATE("Due date"),
    AMOUNT("Amount"),
    NAME("Name"),
}

internal fun monthlyEquivalentMinor(plan: DomainPlanRecord): Long {
    if (plan.isTrial || plan.status != DomainPlanStatus.ACTIVE) return 0L
    val base = if (plan.isShared && plan.payerMode == "other") plan.myShareMinor else plan.amountMinor
    return when (plan.scheduleKind) {
        DomainPlanScheduleKind.ONE_OFF -> 0L
        DomainPlanScheduleKind.WEEKLY -> (base * 52L) / 12L
        DomainPlanScheduleKind.MONTHLY -> base
        DomainPlanScheduleKind.YEARLY -> base / 12L
        DomainPlanScheduleKind.CUSTOM_DAYS -> {
            val days = (plan.customIntervalDays ?: 30).coerceAtLeast(1)
            (base * 30L) / days.toLong()
        }
    }
}

internal fun isDueSoon(
    plan: DomainPlanRecord,
    cutoffIso: String,
): Boolean =
    plan.status == DomainPlanStatus.ACTIVE &&
        (plan.isOverdue || plan.isDueToday || plan.nextDueDate <= cutoffIso)

@Composable
internal fun PlanCategoryBreakdownCard(
    totals: List<Triple<String, Int, Long>>,
    currency: String,
    yearlyMode: Boolean,
) {
    val palette = SubDebtThemeDefaults.palette
    GroupedInfoCard(verticalSpacing = 6.dp) {
        Text(
            text = "Categories (${if (yearlyMode) "yearly" else "monthly"})",
            style = MaterialTheme.typography.labelLarge,
            color = palette.textSecondary,
        )
        totals.take(6).forEach { (cat, count, total) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$cat ($count)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AmountText(
                    amountMinor = total,
                    currency = currency,
                    style = SubDebtType.rowAmount,
                    color = palette.textSecondary,
                )
            }
        }
    }
}

@Composable
internal fun PlanRowCard(
    plan: DomainPlanRecord,
    overrideBrandId: String?,
    onClick: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val planBrand =
        BrandResolver.resolve(
            overrideBrandId = overrideBrandId,
            displayName = plan.name,
            fallbackGenericId = "generic_plan",
        )
    SwipeActionRow(actionLabel = "Pay / Open", onAction = onClick) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = metrics.minTouchTarget)
                    .clip(shape)
                    .background(palette.surface, shape)
                    .border(BorderStroke(1.dp, if (plan.isOverdue) palette.payable else palette.divider), shape)
                    .clickable(onClick = onClick)
                    .padding(metrics.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BrandArtwork(brand = planBrand, size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DirectionBadge(
                        label = if (plan.isTrial) "Trial" else plan.kind.label,
                        tone = if (plan.isOverdue) BadgeTone.PAYABLE else BadgeTone.NEUTRAL,
                    )
                    DirectionBadge(label = plan.reminderMode.label, tone = BadgeTone.NEUTRAL)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    plan.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val dueText = DisplayFormatters.formatIsoDate(plan.nextDueDate)
                val payerText = if (plan.payerMode == "other") "Other pays" else "You pay"
                Text(
                    text = "$dueText · ${plan.scheduleKind.label} · $payerText",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AmountText(
                amountMinor = if (plan.remainingDueMinor > 0L) plan.remainingDueMinor else plan.myShareMinor,
                currency = plan.currency,
                style = SubDebtType.rowAmount,
                color = if (plan.isOverdue) palette.payable else palette.textPrimary,
            )
        }
    }
}
