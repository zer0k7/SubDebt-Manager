package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainOverviewSnapshot
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.AdaptiveValueRow
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
internal fun HomeBalance(
    snapshot: DomainOverviewSnapshot,
    todaySpent: Long?,
    expenseCount: Int?,
    format: (Long, String) -> String,
    showMonth: Boolean,
    openAccounts: () -> Unit,
    openToday: () -> Unit,
    openMonth: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val currency = snapshot.currency
    val accounts = snapshot.activeAccountsCount
    val budget = snapshot.monthlyBudget
    val inset = if (LocalAdaptiveSpec.current.heightDp < 760.dp) 12.dp else SubDebtThemeDefaults.metrics.cardPadding
    GroupedSection {
        Column(
            Modifier.fillMaxWidth().clickable(onClick = openAccounts).padding(inset),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AdaptiveValueRow(
                label = { Text("Total balance", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary) },
                value = {
                    val count = if (accounts == 1) "1 account" else "$accounts accounts"
                    Text(count, style = MaterialTheme.typography.labelMedium, color = palette.accent)
                },
            )
            Text(format(snapshot.totalFundsMinor, currency), style = SubDebtType.displayAmount, color = palette.textPrimary)
        }
        HorizontalDivider(Modifier.padding(horizontal = inset), color = palette.divider)
        AdaptiveGroup(columns = if (showMonth) 2 else 1, minCell = 140.dp, gap = 0.dp) {
            BalanceMetric(
                "Spent today",
                todaySpent?.let { format(it, currency) } ?: "—",
                when (expenseCount) {
                    null -> "Unavailable"
                    0 -> "Quiet day"
                    1 -> "1 entry"
                    else -> "$expenseCount entries"
                },
                openToday,
                Modifier.weight(1f),
            )
            if (showMonth) {
                BalanceMetric(
                    "Spent in ${DisplayFormatters.formatMonthKey(snapshot.monthKey, includeYear = true)}",
                    format(if (snapshot.hasSpendingHistory) snapshot.monthNetSpentMinor else 0L, currency),
                    "In ${format(snapshot.monthIncomeMinor, currency)}",
                    openMonth,
                    Modifier.weight(1f),
                    detailColor = palette.receivable,
                )
            }
        }
        if (showMonth && budget.isConfigured) {
            val over = budget.overByMinor > 0
            HorizontalDivider(Modifier.padding(horizontal = inset), color = palette.divider)
            Column(
                Modifier.fillMaxWidth().clickable(onClick = openMonth).padding(inset),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AdaptiveValueRow(
                    label = { Text("Monthly budget", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary) },
                    value = {
                        Text(
                            "${budget.percentUsed}% used",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (over) palette.payable else palette.textSecondary,
                        )
                    },
                )
                val spent = format(budget.netSpentMinor, budget.currency)
                val limit = format(budget.capMinor, budget.currency)
                val extra = if (over) " · ${format(budget.overByMinor, budget.currency)} over" else ""
                Text("$spent of $limit$extra", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                LinearProgressIndicator(
                    progress = { budget.percentUsed.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                    color = if (over) palette.payable else palette.accent,
                    trackColor = palette.surfaceSubtle,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun BalanceMetric(
    label: String,
    value: String,
    detail: String,
    onClick: () -> Unit,
    modifier: Modifier,
    detailColor: Color = SubDebtThemeDefaults.palette.textSecondary,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val short = LocalAdaptiveSpec.current.heightDp < 760.dp
    Column(
        modifier.clickable(onClick = onClick).padding(
            horizontal = if (short) 12.dp else metrics.cardPadding,
            vertical = if (short) 9.dp else metrics.rowVerticalPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        Text(value, style = SubDebtType.summaryAmount, color = palette.textPrimary)
        Text(detail, style = MaterialTheme.typography.labelSmall, color = detailColor)
    }
}
