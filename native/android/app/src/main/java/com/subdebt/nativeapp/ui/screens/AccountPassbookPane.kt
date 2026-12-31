package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountPassbook
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AccountRow
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.AdaptiveValueRow
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.LocalBalanceMask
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
    onTransfer: () -> Unit,
    onExpense: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val acc = passbook.account

    LazyColumn(
        modifier =
            Modifier
                .testTag("passbook_list")
                .fillMaxSize()
                .background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = 8.dp,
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
                Text("Passbook", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                AccountMenu(acc.isArchived, onEdit, onToggleArchive)
            }
        }
        item(key = "summary") {
            val masked = LocalBalanceMask.current
            GroupedSection {
                AccountRow(acc, showBalance = false)
                Column(
                    Modifier.padding(horizontal = metrics.cardPadding).padding(bottom = metrics.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Current balance", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    Text(
                        if (masked) "••••" else DisplayFormatters.formatMinorDisplay(acc.currentBalanceMinor, acc.currency),
                        modifier = Modifier.testTag("passbook_balance"),
                        style = SubDebtType.displayAmount,
                        color = if (!masked && acc.currentBalanceMinor < 0) palette.payable else palette.textPrimary,
                    )
                    HorizontalDivider(color = palette.divider)
                    listOf("Opening" to acc.openingBalanceMinor, "Inflow" to acc.totalInflowMinor, "Outflow" to acc.totalOutflowMinor)
                        .forEach { (title, value) ->
                            AdaptiveValueRow(
                                label = { Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary) },
                                value = {
                                    Text(
                                        if (masked) "••••" else DisplayFormatters.formatMinorDisplay(value, acc.currency),
                                        style = SubDebtType.rowAmount,
                                        color = palette.textPrimary,
                                    )
                                },
                            )
                        }
                }
            }
        }
        if (!acc.isArchived) {
            item(key = "actions") {
                AdaptiveGroup(columns = 2, minCell = 126.dp) {
                    SubDebtButton("Expense", onExpense, Modifier.weight(1f).testTag("account_expense"))
                    SubDebtButton(
                        "Transfer",
                        onTransfer,
                        Modifier.weight(1f).testTag("account_transfer"),
                        variant = SubDebtButtonVariant.TONAL,
                    )
                }
            }
        }

        item(key = "search") {
            SubDebtTextField(search, onSearchChange, "Search passbook", placeholder = "Category or note")
        }

        if (passbook.events.isEmpty()) {
            item { Text(if (search.isBlank()) "No entries yet" else "No matches", color = palette.textSecondary) }
        }
        items(passbook.events, key = { it.id }) { ev ->
            FinancialEventRow(event = ev, onClick = { onOpenEvent(ev) }, modifier = Modifier.testTag("passbook_${ev.id}"))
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

@Composable
private fun AccountMenu(
    archived: Boolean,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    var open by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val action = if (archived) "Reopen account" else "Archive account"
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, "Manage account", tint = palette.textPrimary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Edit account") }, onClick = {
                open = false
                onEdit()
            })
            DropdownMenuItem(text = { Text(action) }, onClick = {
                open = false
                confirming = true
            })
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text("$action?") },
            text = {
                Text(
                    if (archived) {
                        "Include this balance in active accounts again."
                    } else {
                        "Keep the history and exclude this account from active balances."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onArchive()
                }) { Text(action) }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } },
        )
    }
}
