package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.GroupedInfoCard
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun PlanRenewalCalendar(
    plans: List<DomainPlanRecord>,
    brandOverrides: Map<String, String> = emptyMap(),
    onOpenPlan: (String) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val today = remember { LocalDate.now() }
    var visibleMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf(today.toString()) }
    val plansByDate = remember(plans) { plans.groupBy { it.nextDueDate } }
    val fontScale = LocalDensity.current.fontScale

    GroupedInfoCard(verticalSpacing = 10.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubDebtButton(
                "Prev",
                { visibleMonth = visibleMonth.minusMonths(1) },
                variant = SubDebtButtonVariant.SECONDARY,
            )
            Text(
                text = "${visibleMonth.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${visibleMonth.year}",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                "Next",
                { visibleMonth = visibleMonth.plusMonths(1) },
                variant = SubDebtButtonVariant.SECONDARY,
            )
        }
        SubDebtButton(
            "Today",
            {
                visibleMonth = YearMonth.from(today)
                selectedDate = today.toString()
            },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val useGrid = maxWidth >= 260.dp && fontScale <= 1.4f
            if (!useGrid) {
                val monthPlans =
                    plans
                        .filter { it.nextDueDate.startsWith(visibleMonth.toString()) }
                        .sortedBy { it.nextDueDate }
                if (monthPlans.isEmpty()) {
                    Text(
                        "No renewals due in this month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textTertiary,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        monthPlans.forEach { plan ->
                            CalendarPlanItem(plan, brandOverrides[plan.id], onOpenPlan)
                        }
                    }
                }
            } else {
                val labels = listOf("M", "T", "W", "T", "F", "S", "S")
                val leadingBlanks = visibleMonth.atDay(1).dayOfWeek.value - 1
                val cells = List(leadingBlanks) { null } + (1..visibleMonth.lengthOfMonth()).toList()
                val rows = cells.chunked(7)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        labels.forEach { lbl ->
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    rows.forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 0 until 7) {
                                val day = week.getOrNull(i)
                                if (day == null) {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                } else {
                                    val iso = visibleMonth.atDay(day).toString()
                                    val duePlans = plansByDate[iso].orEmpty()
                                    val isSelected = iso == selectedDate
                                    val isToday = iso == today.toString()
                                    val hasOverdue = duePlans.any { it.isOverdue }
                                    val shape = RoundedCornerShape(10.dp)
                                    val bgColor =
                                        when {
                                            isSelected -> palette.accentSoft
                                            hasOverdue -> palette.payableSoft
                                            duePlans.isNotEmpty() -> palette.surfaceSubtle
                                            else -> palette.surface
                                        }
                                    val borderColor =
                                        when {
                                            isSelected -> palette.accent
                                            hasOverdue -> palette.payable
                                            isToday -> palette.accent
                                            else -> palette.divider
                                        }
                                    val desc =
                                        if (duePlans.isEmpty()) {
                                            "$iso, no renewals"
                                        } else {
                                            "$iso, ${duePlans.size} renewals due"
                                        }
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(shape)
                                                .background(bgColor, shape)
                                                .border(BorderStroke(1.dp, borderColor), shape)
                                                .clickable { selectedDate = iso }
                                                .semantics { contentDescription = desc },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = day.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSelected) palette.accent else palette.textPrimary,
                                                maxLines = 1,
                                            )
                                            if (duePlans.isNotEmpty()) {
                                                Box(
                                                    modifier =
                                                        Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(
                                                                if (hasOverdue) palette.payable else palette.accent,
                                                            ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val selectedPlans = plansByDate[selectedDate].orEmpty()
        Text(
            text = DisplayFormatters.formatIsoDate(selectedDate),
            style = MaterialTheme.typography.labelLarge,
            color = palette.textSecondary,
        )
        if (selectedPlans.isEmpty()) {
            Text(
                text = "No plans due on this date.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textTertiary,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selectedPlans.forEach { plan ->
                    CalendarPlanItem(plan, brandOverrides[plan.id], onOpenPlan)
                }
            }
        }
    }
}

@Composable
private fun CalendarPlanItem(
    plan: DomainPlanRecord,
    overrideBrandId: String?,
    onOpenPlan: (String) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusSmall)
    val brand =
        BrandResolver.resolve(
            overrideBrandId = overrideBrandId,
            displayName = plan.name,
            fallbackGenericId = "generic_plan",
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clip(shape)
                .background(palette.surfaceSubtle, shape)
                .clickable { onOpenPlan(plan.id) }
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BrandArtwork(brand = brand, size = 30.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = plan.name,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (plan.isTrial) "Trial" else plan.scheduleKind.label,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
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
