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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.state.OverviewUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.HeroCardSurface
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SummaryStrip
import com.subdebt.nativeapp.ui.components.TelegramHomeUpdateCard
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun OverviewScreen(
    state: OverviewUiState,
    todaySpentMinor: Long,
    todayExpenseCount: Int,
    attentionPlans: List<DomainPlanRecord>,
    privacyMasked: Boolean,
    hiddenSections: Set<String>,
    onTogglePrivacyMask: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenSpentToday: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenMonthSpend: () -> Unit,
    onOpenAllActivity: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenPlan: (String) -> Unit,
    onOpenTools: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
    onOpenSettings: () -> Unit,
    showTelegramCard: Boolean = false,
    onTelegramOpened: () -> Unit = {},
    onDismissTelegramCard: () -> Unit = {},
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved + 12.dp
    val snap = state.snapshot
    val fmt = { minor: Long, cur: String -> if (privacyMasked) "••••" else DisplayFormatters.formatMinorDisplay(minor, cur) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top =
                    statusTop + if (spec.isCompactHeight) 8.dp else 16.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    SubDebtBrandMark(size = 32.dp)
                    Column {
                        Text(
                            "Home",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("Offline INR ledger", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    }
                }
                Row {
                    IconButton(
                        onClick = onTogglePrivacyMask,
                        modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                    ) {
                        Icon(
                            if (privacyMasked) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = if (privacyMasked) "Show balances" else "Hide balances",
                            tint = palette.textPrimary,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = palette.textPrimary)
                    }
                }
            }
        }

        if (snap == null || (snap.activeAccountsCount == 0 && snap.recentEvents.isEmpty() && snap.ledgerTotals.isEmpty())) {
            item(key = "empty_home") {
                EmptyStateView(
                    "Ready when you are",
                    "Add a bank or cash account to track real funds, daily spending, and splits offline.",
                    "Add account",
                    onAddAccount,
                )
            }
        } else {
            item(key = "funds_card") {
                HeroCardSurface(modifier = Modifier.clickable(onClick = onOpenAccounts)) {
                    Text(
                        "Available funds (${snap.activeAccountsCount} liquid accounts)",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                    if (privacyMasked) {
                        Text("••••••", style = SubDebtType.displayAmount, color = palette.textPrimary)
                    } else {
                        AmountText(
                            amountMinor = snap.totalFundsMinor,
                            currency = snap.currency,
                            style = SubDebtType.displayAmount,
                            color = palette.textPrimary,
                        )
                    }
                    Text(
                        "Receivables, debts, and forecasts stay excluded.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
            }

            item(key = "spent_today") {
                val shape = RoundedCornerShape(metrics.radiusMedium)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(
                                palette.surface,
                                shape,
                            ).border(BorderStroke(1.dp, palette.divider), shape)
                            .clickable(onClick = onOpenSpentToday)
                            .padding(metrics.cardPadding),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Spent today", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Text(
                            if (todayExpenseCount ==
                                0
                            ) {
                                "No expenses recorded"
                            } else {
                                "$todayExpenseCount ${if (todayExpenseCount == 1) "entry" else "entries"}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary,
                        )
                    }
                    Text(fmt(todaySpentMinor, snap.currency), style = SubDebtType.summaryAmount, color = palette.payable)
                }
            }

            if ("month" !in hiddenSections) {
                item(key = "month_card") {
                    val shape = RoundedCornerShape(metrics.radiusMedium)
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    palette.surface,
                                    shape,
                                ).border(
                                    BorderStroke(1.dp, palette.divider),
                                    shape,
                                ).clickable(onClick = onOpenMonthSpend)
                                .padding(metrics.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("This month (${snap.monthKey})", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Net spending", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                                Text(
                                    if (snap.hasSpendingHistory) fmt(snap.monthNetSpentMinor, snap.currency) else "No entries",
                                    style = SubDebtType.summaryAmount,
                                    color = palette.payable,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Income", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                                Text(
                                    fmt(snap.monthIncomeMinor, snap.currency),
                                    style = SubDebtType.summaryAmount,
                                    color = palette.receivable,
                                )
                            }
                        }
                        val b = snap.monthlyBudget
                        if (b.isConfigured) {
                            LinearProgressIndicator(
                                progress = { (b.percentUsed.coerceAtMost(100)) / 100f },
                                color =
                                    if (b.overByMinor >
                                        0L
                                    ) {
                                        palette.payable
                                    } else {
                                        palette.accent
                                    },
                                trackColor = palette.divider,
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                            )
                            Text(
                                text =
                                    if (b.overByMinor >
                                        0L
                                    ) {
                                        "Over budget by ${fmt(b.overByMinor, b.currency)}"
                                    } else {
                                        "${b.percentUsed}% used · ${fmt(b.remainingMinor, b.currency)} left"
                                    },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (b.overByMinor > 0L) palette.payable else palette.textSecondary,
                            )
                        } else {
                            Text("Set budget", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                        }
                    }
                }
            }

            if (attentionPlans.isNotEmpty() && "attention" !in hiddenSections) {
                item(key = "attention_header") {
                    Text("Needs attention", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                items(attentionPlans.take(4), key = { "att_${it.id}" }) { p ->
                    val shape = RoundedCornerShape(metrics.radiusMedium)
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .background(
                                    palette.surface,
                                    shape,
                                ).border(BorderStroke(1.dp, if (p.isOverdue) palette.payable else palette.divider), shape)
                                .clickable {
                                    onOpenPlan(p.id)
                                }.padding(metrics.cardPadding),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                p.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${if (p.isOverdue) "Overdue" else "Due"} ${DisplayFormatters.formatIsoDate(p.nextDueDate)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (p.isOverdue) palette.payable else palette.textSecondary,
                            )
                        }
                        Text(
                            fmt(
                                if (p.remainingDueMinor >
                                    0
                                ) {
                                    p.remainingDueMinor
                                } else {
                                    p.myShareMinor
                                },
                                p.currency,
                            ),
                            style = SubDebtType.rowAmount,
                            color = if (p.isOverdue) palette.payable else palette.textPrimary,
                        )
                    }
                }
            }

            if (snap.ledgerTotals.isNotEmpty() && !privacyMasked && "khata" !in hiddenSections) {
                item(key = "khata_summary") {
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPeople),
                    ) { SummaryStrip(totals = snap.ledgerTotals) }
                }
            }

            item(key = "tools_row") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SubDebtButton("Tools", onOpenTools, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
                    SubDebtButton("Statements", onOpenReports, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
                }
            }

            if (showTelegramCard) {
                item(key = "telegram_updates") {
                    TelegramHomeUpdateCard(
                        onOpened = onTelegramOpened,
                        onDismiss = onDismissTelegramCard,
                    )
                }
            }

            if (snap.recentEvents.isNotEmpty() && "recent" !in hiddenSections) {
                item(key = "recent_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Recent activity", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(
                            "View all",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent,
                            modifier = Modifier.clickable(onClick = onOpenAllActivity).padding(4.dp),
                        )
                    }
                }
                items(snap.recentEvents, key = { it.id }) { ev ->
                    FinancialEventRow(event = ev, onClick = { onOpenEvent(ev) })
                }
            }
        }
    }
}
