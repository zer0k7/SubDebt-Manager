package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountPassbook
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun AccountPassbookPane(
    passbook: DomainAccountPassbook,
    search: String,
    showBack: Boolean,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
    onLoadMore: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val acc = passbook.account

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = statusTop + 8.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "top_bar") {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (showBack) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to accounts", tint = palette.textPrimary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        acc.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(acc.accountType.label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit account", tint = palette.textPrimary)
                }
            }
        }

        item(key = "summary") {
            val shape = RoundedCornerShape(metrics.radiusLarge)
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surface, shape)
                        .border(BorderStroke(1.dp, palette.divider), shape)
                        .padding(metrics.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AmountText(
                    amountMinor = acc.currentBalanceMinor,
                    currency = acc.currency,
                    style = SubDebtType.displayAmount,
                    color = if (acc.currentBalanceMinor < 0L) palette.payable else palette.textPrimary,
                )
                HorizontalDivider(color = palette.divider)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opening", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                    Text(
                        DisplayFormatters.formatMinorDisplay(acc.openingBalanceMinor, acc.currency),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Inflow", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                    Text(
                        DisplayFormatters.formatMinorDisplay(acc.totalInflowMinor, acc.currency),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.receivable,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Outflow", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
                    Text(
                        DisplayFormatters.formatMinorDisplay(acc.totalOutflowMinor, acc.currency),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.payable,
                    )
                }
                SubDebtButton(
                    text = if (acc.isArchived) "Reopen account" else "Archive account",
                    onClick = onToggleArchive,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "search") {
            SubDebtTextField(search, onSearchChange, "Search passbook", placeholder = "Category or note")
        }

        items(passbook.events, key = { it.id }) { ev ->
            FinancialEventRow(event = ev, onClick = { onOpenEvent(ev) })
        }

        if (passbook.hasMore) {
            item(key = "load_more") {
                SubDebtButton(
                    "Load older entries",
                    onLoadMore,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
