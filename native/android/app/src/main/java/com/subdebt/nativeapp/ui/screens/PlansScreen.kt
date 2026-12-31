package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.data.DomainPlanStatus
import com.subdebt.nativeapp.state.PlansUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.HeroCardSurface
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.LocalDate

@Composable
fun PlansScreen(
    state: PlansUiState,
    onSearchChange: (String) -> Unit,
    onAddPlanPreset: (DomainPlanKind) -> Unit,
    onOpenPlan: (String) -> Unit,
    onOpenReminders: () -> Unit,
    planBrandOverrides: Map<String, String> = emptyMap(),
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val snap = state.snapshot
    val q = state.searchQuery.trim().lowercase()
    val soonCutoff = remember { LocalDate.now().plusDays(7).toString() }

    var yearlyMode by rememberSaveable { mutableStateOf(false) }
    var calendarMode by rememberSaveable { mutableStateOf(false) }
    var activeFilter by rememberSaveable { mutableStateOf(PlanFilter.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(PlanSort.DUE_DATE) }
    var sortExpanded by remember { mutableStateOf(false) }

    fun matchesSearch(p: DomainPlanRecord): Boolean {
        if (q.isEmpty()) return true
        return p.name
            .lowercase()
            .contains(q) ||
            p.category
                .lowercase()
                .contains(q) ||
            p.note
                .orEmpty()
                .lowercase()
                .contains(q) ||
            p.payerMode
                .lowercase()
                .contains(q)
    }

    fun matchesFilter(p: DomainPlanRecord): Boolean =
        when (activeFilter) {
            PlanFilter.ALL -> true
            PlanFilter.ACTIVE -> p.status == DomainPlanStatus.ACTIVE
            PlanFilter.DUE_SOON -> isDueSoon(p, soonCutoff)
            PlanFilter.TRIALS -> p.isTrial
            PlanFilter.PAUSED -> p.status == DomainPlanStatus.PAUSED
            PlanFilter.ENDED ->
                p.status == DomainPlanStatus.ENDED || p.status == DomainPlanStatus.ARCHIVED
        }

    fun sortPlans(list: List<DomainPlanRecord>): List<DomainPlanRecord> =
        when (sortMode) {
            PlanSort.DUE_DATE -> list.sortedWith(compareBy({ it.nextDueDate }, { it.name.lowercase() }))
            PlanSort.AMOUNT ->
                list.sortedByDescending {
                    if (it.remainingDueMinor > 0L) it.remainingDueMinor else it.myShareMinor
                }
            PlanSort.NAME -> list.sortedBy { it.name.lowercase() }
        }

    val allPlans =
        remember(snap) {
            snap?.let { it.overdue + it.dueToday + it.upcoming + it.inactive }.orEmpty()
        }
    val filteredAll = allPlans.filter { matchesSearch(it) && matchesFilter(it) }
    val primaryCurrency = snap?.metrics?.firstOrNull()?.currency ?: allPlans.firstOrNull()?.currency ?: "INR"
    val categoryTotals =
        remember(allPlans, primaryCurrency, yearlyMode) {
            allPlans
                .filter { it.status == DomainPlanStatus.ACTIVE && it.currency == primaryCurrency }
                .groupBy { it.category.ifBlank { "Other" } }
                .map { (cat, items) ->
                    val monthly = items.sumOf(::monthlyEquivalentMinor)
                    val total = if (yearlyMode) monthly * 12L else monthly
                    Triple(cat, items.size, total)
                }.sortedByDescending { it.third }
        }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = if (spec.isCompactHeight) 8.dp else 16.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Plans", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                IconButton(
                    onClick = onOpenReminders,
                    modifier =
                        Modifier.defaultMinSize(
                            minWidth = metrics.minTouchTarget,
                            minHeight = metrics.minTouchTarget,
                        ),
                ) {
                    Icon(
                        Icons.Outlined.Notifications,
                        contentDescription = "Reminder settings",
                        tint = palette.textPrimary,
                    )
                }
            }
        }

        if (snap != null && snap.metrics.isNotEmpty()) {
            item(key = "metrics_strip") {
                HeroCardSurface {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (yearlyMode) "Yearly commitment" else "Monthly equivalent",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !yearlyMode,
                                onClick = { yearlyMode = false },
                                label = { Text("Monthly") },
                                modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                            )
                            FilterChip(
                                selected = yearlyMode,
                                onClick = { yearlyMode = true },
                                label = { Text("Yearly") },
                                modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                            )
                        }
                    }
                    snap.metrics.forEachIndexed { idx, m ->
                        if (idx > 0) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = palette.divider)
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        val displayTotal =
                            if (yearlyMode) m.paidMonthlyEquivalentMinor * 12L else m.paidMonthlyEquivalentMinor
                        AmountText(
                            amountMinor = displayTotal,
                            currency = m.currency,
                            style = if (idx == 0) SubDebtType.displayAmount else SubDebtType.summaryAmount,
                            color = palette.textPrimary,
                        )
                        if (m.activeTrialCount > 0) {
                            val trialFmt =
                                DisplayFormatters.formatMinorDisplay(m.conditionalTrialTotalMinor, m.currency)
                            Text(
                                text = "Free trials (${m.activeTrialCount}): $trialFmt if converted",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textTertiary,
                            )
                        }
                        val due30Fmt =
                            DisplayFormatters.formatMinorDisplay(
                                m.upcoming30dMinor + m.dueTodayMinor + m.overdueMinor,
                                m.currency,
                            )
                        Text(
                            text = "Due next 30d (${m.currency}): $due30Fmt",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        if (categoryTotals.isNotEmpty()) {
            item(key = "category_breakdown") {
                PlanCategoryBreakdownCard(categoryTotals, primaryCurrency, yearlyMode)
            }
        }

        item(key = "presets") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        false,
                        { onAddPlanPreset(DomainPlanKind.RECHARGE) },
                        { Text("+ 28d recharge") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
                item {
                    FilterChip(
                        false,
                        { onAddPlanPreset(DomainPlanKind.BILL) },
                        { Text("+ One-off bill") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
                item {
                    FilterChip(
                        false,
                        { onAddPlanPreset(DomainPlanKind.SUBSCRIPTION) },
                        { Text("+ Monthly plan") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
                item {
                    FilterChip(
                        false,
                        { onAddPlanPreset(DomainPlanKind.TRIAL) },
                        { Text("+ Free trial") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
        }

        item(key = "search") {
            SubDebtTextField(
                state.searchQuery,
                onSearchChange,
                "Search plans",
                placeholder = "Name, category, or note",
            )
        }

        item(key = "filter_chips") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PlanFilter.entries, key = { it.name }) { filter ->
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
        }

        item(key = "view_sort_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !calendarMode,
                        onClick = { calendarMode = false },
                        label = { Text("List") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                    FilterChip(
                        selected = calendarMode,
                        onClick = { calendarMode = true },
                        label = { Text("Calendar") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
                Box {
                    FilterChip(
                        selected = sortExpanded,
                        onClick = { sortExpanded = true },
                        label = { Text("Sort: ${sortMode.label}") },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                    DropdownMenu(
                        expanded = sortExpanded,
                        onDismissRequest = { sortExpanded = false },
                    ) {
                        PlanSort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    sortMode = option
                                    sortExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (calendarMode) {
            item(key = "renewal_calendar") {
                PlanRenewalCalendar(
                    plans = filteredAll,
                    brandOverrides = planBrandOverrides,
                    onOpenPlan = onOpenPlan,
                )
            }
        } else {
            val overdue = sortPlans(snap?.overdue.orEmpty().filter { matchesSearch(it) && matchesFilter(it) })
            val today = sortPlans(snap?.dueToday.orEmpty().filter { matchesSearch(it) && matchesFilter(it) })
            val upcoming = sortPlans(snap?.upcoming.orEmpty().filter { matchesSearch(it) && matchesFilter(it) })
            val inactive = sortPlans(snap?.inactive.orEmpty().filter { matchesSearch(it) && matchesFilter(it) })

            if (overdue.isEmpty() && today.isEmpty() && upcoming.isEmpty() && inactive.isEmpty()) {
                item(key = "empty") {
                    EmptyStateView(
                        title = if (allPlans.isEmpty()) "No plans yet" else "No matching plans",
                        body =
                            if (allPlans.isEmpty()) {
                                "Track prepaid recharges, one-time bills, monthly subscriptions, and free trials."
                            } else {
                                "Try clearing your search or choosing another filter."
                            },
                        actionLabel = "Add monthly plan",
                        onAction = { onAddPlanPreset(DomainPlanKind.SUBSCRIPTION) },
                    )
                }
            } else {
                if (overdue.isNotEmpty()) {
                    item(key = "sec_overdue") {
                        Text("Overdue", style = MaterialTheme.typography.labelLarge, color = palette.payable)
                    }
                    items(overdue, key = { "ov_${it.id}" }) {
                        PlanRowCard(it, planBrandOverrides[it.id]) { onOpenPlan(it.id) }
                    }
                }
                if (today.isNotEmpty()) {
                    item(key = "sec_today") {
                        Text("Due today", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                    }
                    items(today, key = { "td_${it.id}" }) {
                        PlanRowCard(it, planBrandOverrides[it.id]) { onOpenPlan(it.id) }
                    }
                }
                if (upcoming.isNotEmpty()) {
                    item(key = "sec_upcoming") {
                        Text("Upcoming", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                    }
                    items(upcoming, key = { "up_${it.id}" }) {
                        PlanRowCard(it, planBrandOverrides[it.id]) { onOpenPlan(it.id) }
                    }
                }
                if (inactive.isNotEmpty()) {
                    item(key = "sec_inactive") {
                        Text(
                            "Paused or ended",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.textTertiary,
                        )
                    }
                    items(inactive, key = { "in_${it.id}" }) {
                        PlanRowCard(it, planBrandOverrides[it.id]) { onOpenPlan(it.id) }
                    }
                }
                item(key = "add_footer") {
                    Spacer(modifier = Modifier.height(4.dp))
                    SubDebtButton("Manage reminders", onOpenReminders, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
