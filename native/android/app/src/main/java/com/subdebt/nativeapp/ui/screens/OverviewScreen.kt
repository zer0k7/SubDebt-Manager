package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.state.OverviewUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.adaptive.SplitContent
import com.subdebt.nativeapp.ui.adaptive.singlePanePadding
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SummaryStrip
import com.subdebt.nativeapp.ui.components.TelegramHomeUpdateCard
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun OverviewScreen(
    state: OverviewUiState,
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
    onTransfer: () -> Unit,
    onOpenAllPlans: () -> Unit,
    onRecordPayment: () -> Unit,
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
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = navBottom + if (spec.useNavigationRail) metrics.sectionGap else metrics.bottomBarReserved
    val snap = state.snapshot
    val empty = snap == null || (snap.activeAccountsCount == 0 && snap.recentEvents.isEmpty() && snap.ledgerTotals.isEmpty())
    val fmt = { minor: Long, cur: String -> if (privacyMasked) "••••" else DisplayFormatters.formatMinorDisplay(minor, cur) }
    val showAttention = attentionPlans.isNotEmpty() && "attention" !in hiddenSections
    val showKhata = snap != null && snap.ledgerTotals.isNotEmpty() && !privacyMasked && "khata" !in hiddenSections
    val showRecent = snap != null && snap.recentEvents.isNotEmpty() && "recent" !in hiddenSections
    val split = spec.useTwoPane && !empty && (showAttention || showKhata || showRecent)
    val urgentFirst = !split && showAttention && spec.heightDp < 760.dp
    val feed: @Composable () -> Unit = {
        if (showAttention && !urgentFirst) HomeAttentionSection(attentionPlans, fmt, onOpenPlan)
        if (showKhata && snap != null) {
            Column {
                SectionHeader("Khata", actionLabel = "Open", onActionClick = onOpenPeople)
                SummaryStrip(totals = snap.ledgerTotals, modifier = Modifier.clickable(onClick = onOpenPeople))
            }
        }
        if (showRecent && snap != null) {
            HomeRecentActivitySection(snap.recentEvents, privacyMasked, onOpenAllActivity, onOpenEvent)
        }
        if (showTelegramCard) TelegramHomeUpdateCard(onOpened = onTelegramOpened, onDismiss = onDismissTelegramCard)
    }
    val overview: @Composable () -> Unit = {
        Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = metrics.screenHorizontal)) {
            Box(Modifier.padding(top = if (spec.isCompactHeight) 0.dp else 8.dp, bottom = 8.dp)) {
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
                        if (spec.widthDp >= 350.dp && spec.fontScale < 1.4f) SubDebtBrandMark(size = 32.dp)
                        Text("Home", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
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
                                modifier = Modifier.size(22.dp),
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
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag("home_scroll")
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (empty || snap == null) {
                    EmptyStateView(
                        title = "Start your ledger",
                        body = "Add a bank or cash account to track spending, bills, and khata balances offline.",
                        actionLabel = "Add account",
                        onAction = onAddAccount,
                        secondaryActionLabel = "Restore a backup",
                        onSecondaryAction = onRestoreBackup,
                    )
                    if (showTelegramCard) TelegramHomeUpdateCard(onOpened = onTelegramOpened, onDismiss = onDismissTelegramCard)
                } else {
                    HomeBalance(
                        snap,
                        state.todaySpentMinor,
                        state.todayExpenseCount,
                        fmt,
                        "month" !in hiddenSections,
                        onOpenAccounts,
                        onOpenSpentToday,
                        onOpenMonthSpend,
                    )
                    if (urgentFirst) HomeAttentionSection(attentionPlans, fmt, onOpenPlan)
                    AdaptiveGroup(columns = 4, minCell = 68.dp, gap = 4.dp) {
                        if (spec.useCompactMoreDock) {
                            HomeQuickAction("Accounts", Icons.Outlined.AccountBalanceWallet, onOpenAccounts, Modifier.weight(1f))
                            HomeQuickAction("Plans", Icons.Outlined.EventRepeat, onOpenAllPlans, Modifier.weight(1f))
                        } else {
                            HomeQuickAction("Transfer", Icons.Outlined.SwapHoriz, onTransfer, Modifier.weight(1f))
                            HomeQuickAction("Record expense", Icons.Outlined.Payments, onRecordPayment, Modifier.weight(1f))
                        }
                        HomeQuickAction("Tools", Icons.Outlined.Calculate, onOpenTools, Modifier.weight(1f))
                        HomeQuickAction("Reports", Icons.Outlined.Assessment, onOpenReports, Modifier.weight(1f))
                    }
                    if (!split) feed()
                }
            }
        }
    }
    if (split) {
        SplitContent(primary = overview, secondary = {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = metrics.sectionGap)
                        .padding(top = metrics.sectionGap, bottom = bottomPad),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { feed() }
        })
    } else {
        Box(
            Modifier.fillMaxSize().padding(if (spec.useTwoPane) spec.singlePanePadding() else PaddingValues()),
            contentAlignment = Alignment.TopCenter,
        ) {
            overview()
        }
    }
}
