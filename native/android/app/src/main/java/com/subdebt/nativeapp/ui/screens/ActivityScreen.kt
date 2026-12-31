package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.DomainEventKind
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.state.ActivityUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

private val kindFilters =
    listOf(
        null to "All",
        DomainEventKind.EXPENSE to "Spending",
        DomainEventKind.INCOME to "Income",
        DomainEventKind.TRANSFER to "Transfers",
        DomainEventKind.REFUND to "Refunds",
        DomainEventKind.SHARED_BILL to "Splits",
    )

@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onFilterChange: ((ActivityFilter) -> ActivityFilter) -> Unit,
    onResetFilters: () -> Unit,
    onEditMonthlyBudget: (Long?) -> Unit,
    onEditCategoryBudget: (String, Long?) -> Unit,
    onAddCategoryBudget: () -> Unit,
    onDrillDownCategory: (String) -> Unit,
    onAddExpense: () -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
    onLoadMore: () -> Unit,
    onExport: (() -> Unit)? = null,
    accounts: List<com.subdebt.nativeapp.data.DomainAccountSummary> = emptyList(),
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val snap = state.snapshot

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top =
                    if (spec.isCompactHeight) 8.dp else 16.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "header") {
            Text("Activity", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
            Text(
                "Refunds reduce net spending in the month received.",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textTertiary,
            )
        }

        if (snap != null) {
            item(key = "budget_card") {
                ActivityBudgetCard(
                    snap = snap,
                    activeCategoryFilter = state.filter.category,
                    onEditMonthlyBudget = onEditMonthlyBudget,
                    onEditCategoryBudget = onEditCategoryBudget,
                    onAddCategoryBudget = onAddCategoryBudget,
                    onDrillDownCategory = onDrillDownCategory,
                    onClearCategoryFilter = { onFilterChange { it.copy(category = null) } },
                )
            }
        }

        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtTextField(state.filter.search.orEmpty(), { q ->
                    onFilterChange {
                        it.copy(search = q)
                    }
                }, "Search activity", placeholder = "Merchant, note, category, payment or account")
                CombinedFilters(state.filter, accounts, onFilterChange, onResetFilters)
                if (onExport != null) androidx.compose.material3.TextButton(onClick = onExport) { Text("Export matching entries") }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(kindFilters, key = { it.second }) { (kind, label) ->
                        FilterChip(state.filter.kindFilter == kind, {
                            onFilterChange { it.copy(kindFilter = kind) }
                        }, { Text(label) }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                    }
                    item(key = "toggle_reversed") {
                        FilterChip(state.filter.includeReversed, {
                            onFilterChange {
                                it.copy(includeReversed = !it.includeReversed)
                            }
                        }, { Text("Reversed") }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                    }
                }
            }
        }

        if (snap == null || snap.events.isEmpty()) {
            val hasFilters =
                state.filter.accountId != null ||
                    state.filter.dateFrom != null ||
                    state.filter.dateTo != null ||
                    !state.filter.search.isNullOrBlank() ||
                    state.filter.kindFilter != null ||
                    state.filter.includeReversed ||
                    !state.filter.category.isNullOrBlank()
            item(key = "empty_activity") {
                if (hasFilters) {
                    EmptyStateView("No matching entries", "Clear your filters to inspect all activity.", "Reset filters", onResetFilters)
                } else {
                    EmptyStateView(
                        "No activity yet",
                        "Record spending, income, transfers, or split bills to see your history here.",
                        "Record spend",
                        onAddExpense,
                    )
                }
            }
        } else {
            items(snap.events, key = { it.id }) { ev ->
                FinancialEventRow(event = ev, onClick = { onOpenEvent(ev) })
            }
            if (snap.hasMore) {
                item(key = "load_more") {
                    SubDebtButton(
                        "Load older activity",
                        onLoadMore,
                        variant = SubDebtButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityBudgetCard(
    snap: com.subdebt.nativeapp.data.DomainActivitySnapshot,
    activeCategoryFilter: String?,
    onEditMonthlyBudget: (Long?) -> Unit,
    onEditCategoryBudget: (String, Long?) -> Unit,
    onAddCategoryBudget: () -> Unit,
    onDrillDownCategory: (String) -> Unit,
    onClearCategoryFilter: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val b = snap.monthlyBudget
    val shape = RoundedCornerShape(metrics.radiusLarge)
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .clickable { onEditMonthlyBudget(if (b.isConfigured) b.capMinor else null) }
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Month ${snap.monthKey}", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(if (b.isConfigured) "Edit cap" else "Set cap", style = MaterialTheme.typography.labelLarge, color = palette.accent)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Net spent", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                Text(
                    if (snap.hasSpendingHistory) DisplayFormatters.formatMinorDisplay(snap.netSpentMinor, snap.currency) else "No entries",
                    style = SubDebtType.summaryAmount,
                    color = palette.payable,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Income", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                Text(
                    DisplayFormatters.formatMinorDisplay(snap.incomeMinor, snap.currency),
                    style = SubDebtType.summaryAmount,
                    color = palette.receivable,
                )
            }
        }
        if (b.isConfigured) {
            LinearProgressIndicator(
                progress = { (b.percentUsed.coerceAtMost(100)) / 100f },
                color = if (b.overByMinor > 0L) palette.payable else palette.accent,
                trackColor = palette.divider,
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Text(
                text =
                    if (b.overByMinor > 0L) {
                        "Over ${DisplayFormatters.formatMinorDisplay(
                            b.capMinor,
                            b.currency,
                        )} cap by ${DisplayFormatters.formatMinorDisplay(b.overByMinor, b.currency)}"
                    } else {
                        "${b.percentUsed}% of ${DisplayFormatters.formatMinorDisplay(
                            b.capMinor,
                            b.currency,
                        )} · ${DisplayFormatters.formatMinorDisplay(b.remainingMinor, b.currency)} left"
                    },
                style = MaterialTheme.typography.labelMedium,
                color = if (b.overByMinor > 0L) palette.payable else palette.textSecondary,
            )
        } else {
            Text("Cap not configured (distinct from ₹0).", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
        }
        snap.categoryBudgets.forEach { cb ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onEditCategoryBudget(cb.category, cb.capMinor) }.padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${cb.category} (${cb.percentUsed}%)",
                    style = MaterialTheme.typography.labelLarge,
                    color =
                        if (cb.overByMinor >
                            0L
                        ) {
                            palette.payable
                        } else {
                            palette.textPrimary
                        },
                )
                Text(
                    "${DisplayFormatters.formatMinorDisplay(
                        cb.netSpentMinor,
                        cb.currency,
                    )} / ${DisplayFormatters.formatMinorDisplay(cb.capMinor, cb.currency)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Add category cap", onAddCategoryBudget, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            if (!activeCategoryFilter.isNullOrBlank()) {
                SubDebtButton(
                    "All categories",
                    onClearCategoryFilter,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            } else if (snap.categoryBudgets.isNotEmpty()) {
                SubDebtButton("View ${snap.categoryBudgets.first().category}", {
                    onDrillDownCategory(snap.categoryBudgets.first().category)
                }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            }
        }
    }
}
