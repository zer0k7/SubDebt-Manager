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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.state.ActivityUiState
import com.subdebt.nativeapp.state.SpendDiaryUiState
import com.subdebt.nativeapp.state.SpendTab
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.components.HeroCardSurface
import com.subdebt.nativeapp.ui.components.SpendInsightsChart
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun SpendScreen(
    diaryState: SpendDiaryUiState,
    activityState: ActivityUiState,
    onSelectTab: (SpendTab) -> Unit,
    onShiftDay: (Long) -> Unit,
    onSelectDate: (String) -> Unit,
    onSelectToday: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
    onFilterChange: ((ActivityFilter) -> ActivityFilter) -> Unit,
    onResetFilters: () -> Unit,
    onEditMonthlyBudget: (Long?) -> Unit,
    onEditCategoryBudget: (String, Long?) -> Unit,
    onAddCategoryBudget: () -> Unit,
    onDrillDownCategory: (String) -> Unit,
    onLoadMoreAll: () -> Unit,
    onExportFiltered: () -> Unit,
    onRange: (String, String) -> Unit,
    accounts: List<com.subdebt.nativeapp.data.DomainAccountSummary>,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current

    if (diaryState.activeTab == SpendTab.ALL) {
        Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
            SpendTabBar(
                diaryState.activeTab,
                onSelectTab,
                modifier = Modifier.padding(top = 8.dp, start = metrics.screenHorizontal, end = metrics.screenHorizontal),
            )
            ActivityScreen(
                state = activityState,
                accounts = accounts,
                onFilterChange = onFilterChange,
                onResetFilters = onResetFilters,
                onEditMonthlyBudget = onEditMonthlyBudget,
                onEditCategoryBudget = onEditCategoryBudget,
                onAddCategoryBudget = onAddCategoryBudget,
                onDrillDownCategory = onDrillDownCategory,
                onAddExpense = onAddExpense,
                onOpenEvent = onOpenEvent,
                onLoadMore = onLoadMoreAll,
                onExport = onExportFiltered,
            )
        }
        return
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved + 12.dp

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = 12.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Daily spending", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                SubDebtButton("Export", onExportFiltered, variant = SubDebtButtonVariant.SECONDARY)
            }
        }
        item(key = "tabs") { SpendTabBar(diaryState.activeTab, onSelectTab) }

        when (diaryState.activeTab) {
            SpendTab.DAILY -> {
                item(key = "date_strip") {
                    GlassSurface(
                        backdrop = null,
                        role = GlassSurfaceRole.FLOATING_CONTROL,
                        shape = RoundedCornerShape(metrics.radiusLarge),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SubDebtButton("Prev", { onShiftDay(-1) }, variant = SubDebtButtonVariant.SECONDARY)
                            SubDebtButton(
                                DisplayFormatters.formatIsoDate(
                                    diaryState.selectedDate.ifBlank {
                                        "Today"
                                    },
                                ),
                                onSelectToday,
                                variant = SubDebtButtonVariant.SECONDARY,
                                modifier = Modifier.weight(1f),
                            )
                            SubDebtButton("Next", { onShiftDay(1) }, variant = SubDebtButtonVariant.SECONDARY)
                        }
                    }
                }
                item(key = "history_day") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        EntryDateField(diaryState.selectedDate, onSelectDate, Modifier.weight(1f))
                        androidx.compose.material3.TextButton(
                            onClick = {
                                onSelectDate(
                                    java.time.LocalDate
                                        .now()
                                        .minusDays(1)
                                        .toString(),
                                )
                            },
                        ) { Text("Yesterday") }
                        androidx.compose.material3.TextButton(onClick = onSelectToday) { Text("Today") }
                    }
                }
                val snap = diaryState.dailyDiary?.takeIf { it.date == diaryState.selectedDate }
                if (snap != null) {
                    item(key = "day_summary") {
                        HeroCardSurface(verticalSpacing = 4.dp) {
                            Text(
                                text =
                                    if (snap.netSpentMinor <
                                        0
                                    ) {
                                        "Net refunded"
                                    } else {
                                        "Spent on ${DisplayFormatters.formatIsoDate(snap.date)}"
                                    },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = DisplayFormatters.formatMinorDisplay(kotlin.math.abs(snap.netSpentMinor), snap.currency),
                                style = SubDebtType.displayAmount,
                                color = if (snap.netSpentMinor < 0) palette.receivable else palette.payable,
                            )
                            Text(
                                text =
                                    if (snap.refundsMinor > 0) {
                                        "Gross ${DisplayFormatters.formatMinorDisplay(
                                            snap.grossExpenseMinor,
                                            snap.currency,
                                        )} · Refunds ${DisplayFormatters.formatMinorDisplay(snap.refundsMinor, snap.currency)}"
                                    } else {
                                        "${snap.expenseCount} ${if (snap.expenseCount == 1) "expense" else "expenses"}"
                                    },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textTertiary,
                            )
                        }
                    }
                    if (snap.entries.isEmpty()) {
                        item(key = "empty_day") {
                            EmptyStateView(
                                "No expenses recorded",
                                "Nothing logged for this date. Missing history is distinct from a no-spend streak.",
                                "Add expense",
                                onAddExpense,
                            )
                        }
                    } else {
                        items(snap.entries, key = { it.id }) { ev ->
                            FinancialEventRow(event = ev, onClick = { onOpenEvent(ev) })
                        }
                    }
                }
            }
            SpendTab.CALENDAR -> {
                val rep = diaryState.report
                item(key = "cal_grid") {
                    SpendCalendarGrid(
                        monthKey =
                            diaryState.selectedDate.take(7).ifBlank {
                                java.time.LocalDate
                                    .now()
                                    .toString()
                                    .take(7)
                            },
                        selectedDate = diaryState.selectedDate,
                        currency = rep?.currency ?: com.subdebt.nativeapp.state.DEFAULT_CURRENCY,
                        dailySeries = rep?.dailySeries.orEmpty(),
                        onShiftMonth = { delta ->
                            val ym =
                                runCatching {
                                    java.time.YearMonth.parse(
                                        diaryState.selectedDate.take(7),
                                    )
                                }.getOrElse { java.time.YearMonth.now() }
                            onSelectDate(ym.plusMonths(delta).atDay(1).toString())
                        },
                        onSelectDate = { d ->
                            onSelectDate(d)
                            onSelectTab(SpendTab.DAILY)
                        },
                        onJumpToday = {
                            onSelectToday()
                            onSelectTab(SpendTab.DAILY)
                        },
                    )
                }
            }
            SpendTab.INSIGHTS -> {
                val rep = diaryState.report
                item(key = "period") { Column { SpendPeriodControls(diaryState.selectedDate, rep, onRange) } }
                if (rep == null || rep.categories.isEmpty()) {
                    item(key = "ins_empty") {
                        EmptyStateView(
                            "Not enough history yet",
                            "Record expenses to view ranked category breakdowns and 12-month forecasts.",
                            "Add expense",
                            onAddExpense,
                        )
                    }
                } else {
                    if (rep.dailySeries.isNotEmpty()) {
                        item(key = "insights_chart") {
                            SpendInsightsChart(
                                points = rep.dailySeries,
                                currency = rep.currency,
                                selectedDate = diaryState.selectedDate,
                                onCommitDate = {
                                    onSelectDate(it)
                                    onSelectTab(SpendTab.DAILY)
                                },
                            )
                        }
                    }
                    item(key = "cat_head") {
                        Text(
                            "Category breakdown (${rep.dateFrom} – ${rep.dateTo})",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                    }
                    items(rep.categories, key = { "cat_${it.category}" }) { row ->
                        val shape = RoundedCornerShape(metrics.radiusMedium)
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .background(
                                        palette.surface,
                                        shape,
                                    ).border(BorderStroke(1.dp, palette.divider), shape)
                                    .clickable {
                                        onFilterChange {
                                            it.copy(
                                                category = row.category,
                                                dateFrom = rep.dateFrom,
                                                dateTo = rep.dateTo,
                                                monthKey = rep.dateFrom.take(7),
                                                kindFilter = null,
                                                search = null,
                                                accountId = null,
                                            )
                                        }
                                        onSelectTab(SpendTab.ALL)
                                    }.padding(metrics.cardPadding),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.category, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                                Text(
                                    "${row.entryCount} entries · ${row.sharePercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textTertiary,
                                )
                            }
                            Text(
                                DisplayFormatters.formatMinorDisplay(row.netSpentMinor, rep.currency),
                                style = SubDebtType.rowAmount,
                                color = palette.textPrimary,
                            )
                        }
                    }
                    item(
                        key = "fc_head",
                    ) { Text("12-month plan forecast", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary) }
                    items(rep.forecast12m, key = { "fc_${it.monthKey}" }) { f ->
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(f.monthKey, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                            Text(
                                text = "${DisplayFormatters.formatMinorDisplay(
                                    f.knownChargesMinor,
                                    rep.currency,
                                )}${if (f.conditionalTrialMinor > 0) {
                                    " (+${DisplayFormatters.formatMinorDisplay(
                                        f.conditionalTrialMinor,
                                        rep.currency,
                                    )} trial)"
                                } else {
                                    ""
                                }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textPrimary,
                            )
                        }
                    }
                }
            }
            SpendTab.ALL -> Unit
        }
    }
}

@Composable
private fun SpendTabBar(
    active: SpendTab,
    onSelect: (SpendTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val metrics = SubDebtThemeDefaults.metrics
    LazyRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SpendTab.entries, key = { it.name }) { tab ->
            FilterChip(
                selected = active == tab,
                onClick = { onSelect(tab) },
                label = { Text(tab.label) },
                modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
            )
        }
    }
}
