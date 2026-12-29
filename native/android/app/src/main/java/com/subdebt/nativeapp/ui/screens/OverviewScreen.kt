package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.People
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.state.OverviewUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.HeroCardSurface
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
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
    onRestoreBackup: () -> Unit = {},
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 28.dp else navBottom + metrics.bottomBarReserved + 16.dp
    val snap = state.snapshot
    val fmt = { minor: Long, cur: String -> if (privacyMasked) "••••" else DisplayFormatters.formatMinorDisplay(minor, cur) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = metrics.screenHorizontal,
                    end = metrics.screenHorizontal,
                    top = statusTop + if (spec.isCompactHeight) 8.dp else 14.dp,
                    bottom = bottomPad,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                        SubDebtBrandMark(size = 34.dp)
                        Column {
                            Text(
                                "Home",
                                style = MaterialTheme.typography.headlineMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "Local & private",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onTogglePrivacyMask,
                            modifier =
                                Modifier
                                    .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                                    .background(palette.surface, CircleShape),
                        ) {
                            Icon(
                                if (privacyMasked) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (privacyMasked) "Show balances" else "Hide balances",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier =
                                Modifier
                                    .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                                    .background(palette.surface, CircleShape),
                        ) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = "Settings",
                                tint = palette.textPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (snap == null || (snap.activeAccountsCount == 0 && snap.recentEvents.isEmpty() && snap.ledgerTotals.isEmpty())) {
                item(key = "empty_home") {
                    GroupedSection {
                        EmptyStateView(
                            title = "Start your ledger",
                            body = "Add a bank or cash account to track spending, bills, and khata balances offline.",
                            actionLabel = "Add account",
                            onAction = onAddAccount,
                            secondaryActionLabel = "Restore a backup",
                            onSecondaryAction = onRestoreBackup,
                        )
                    }
                }
                if (showTelegramCard) {
                    item(key = "telegram_updates_empty") {
                        TelegramHomeUpdateCard(
                            onOpened = onTelegramOpened,
                            onDismiss = onDismissTelegramCard,
                        )
                    }
                }
            } else {
                item(key = "funds_card") {
                    HeroCardSurface(
                        verticalSpacing = 8.dp,
                        modifier = Modifier.clickable(onClick = onOpenAccounts),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Total balance",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textSecondary,
                            )
                            Text(
                                if (snap.activeAccountsCount == 1) "1 account" else "${snap.activeAccountsCount} accounts",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.accent,
                            )
                        }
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
                    }
                }

                item(key = "quick_stats") {
                    val monthName = DisplayFormatters.formatMonthKey(snap.monthKey)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GroupedSection(modifier = Modifier.weight(1f).clickable(onClick = onOpenSpentToday)) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text("Spent today", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                                Text(
                                    fmt(todaySpentMinor, snap.currency),
                                    style = SubDebtType.summaryAmount,
                                    color = if (todaySpentMinor > 0L) palette.payable else palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (todayExpenseCount == 0) {
                                        "Quiet day"
                                    } else {
                                        "$todayExpenseCount ${if (todayExpenseCount == 1) "entry" else "entries"}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                )
                            }
                        }

                        if ("month" !in hiddenSections) {
                            GroupedSection(modifier = Modifier.weight(1f).clickable(onClick = onOpenMonthSpend)) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(monthName, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                                    Text(
                                        if (snap.hasSpendingHistory) fmt(snap.monthNetSpentMinor, snap.currency) else "₹0",
                                        style = SubDebtType.summaryAmount,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "In ${fmt(snap.monthIncomeMinor, snap.currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.receivable,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                if ("month" !in hiddenSections && snap.monthlyBudget.isConfigured) {
                    item(key = "budget_bar") {
                        val b = snap.monthlyBudget
                        GroupedSection(modifier = Modifier.clickable(onClick = onOpenMonthSpend)) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Monthly budget", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                                    Text(
                                        if (b.overByMinor > 0L) {
                                            "Over ${fmt(b.overByMinor, b.currency)}"
                                        } else {
                                            "${b.percentUsed}% used"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (b.overByMinor > 0L) palette.payable else palette.textSecondary,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (b.percentUsed.coerceIn(0, 100)) / 100f },
                                    color = if (b.overByMinor > 0L) palette.payable else palette.accent,
                                    trackColor = palette.surfaceSubtle,
                                    gapSize = 0.dp,
                                    drawStopIndicator = {},
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                                )
                            }
                        }
                    }
                }

                item(key = "quick_actions") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HomeQuickAction("Accounts", Icons.Outlined.AccountBalanceWallet, onOpenAccounts, Modifier.weight(1f))
                        HomeQuickAction("People", Icons.Outlined.People, onOpenPeople, Modifier.weight(1f))
                        HomeQuickAction("Tools", Icons.Outlined.Calculate, onOpenTools, Modifier.weight(1f))
                        HomeQuickAction("Reports", Icons.Outlined.Assessment, onOpenReports, Modifier.weight(1f))
                    }
                }

                if (attentionPlans.isNotEmpty() && "attention" !in hiddenSections) {
                    item(key = "attention_group") {
                        HomeAttentionSection(attentionPlans, fmt, onOpenPlan)
                    }
                }

                if (snap.ledgerTotals.isNotEmpty() && !privacyMasked && "khata" !in hiddenSections) {
                    item(key = "khata_summary") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader("Khata", actionLabel = "Open", onActionClick = onOpenPeople)
                            Box(modifier = Modifier.clickable(onClick = onOpenPeople)) {
                                SummaryStrip(totals = snap.ledgerTotals)
                            }
                        }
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
                    item(key = "recent_group") {
                        HomeRecentActivitySection(snap.recentEvents, privacyMasked, onOpenAllActivity, onOpenEvent)
                    }
                }
            }
            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(statusTop + 14.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(palette.background, palette.background.copy(alpha = 0.88f), Color.Transparent),
                        ),
                    ),
        )
    }
}
