package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.state.MoneyEntryTab
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.components.SettingsRow
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun QuickAddChooserSheet(
    isOpen: Boolean,
    contextDestination: AppDestination,
    onAddAccount: () -> Unit,
    onAddMoneyEntry: (MoneyEntryTab) -> Unit,
    onAddPlanPreset: (DomainPlanKind) -> Unit,
    onAddPerson: () -> Unit,
    onQuickLedgerEntry: (DomainDirection) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    BottomSheetScaffold(
        onDismissRequest = onDismiss,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Add to ledger", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    Text(
                        "Pick what you want to record",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier
                            .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                            .background(palette.surfaceSubtle, CircleShape),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textPrimary)
                }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (contextDestination) {
                AppDestination.ACCOUNTS -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickActionTile("Expense", Icons.Outlined.ShoppingBag, palette.payable, palette.payableSoft, {
                            onAddMoneyEntry(MoneyEntryTab.EXPENSE)
                        }, Modifier.weight(1f))
                        QuickActionTile("Income", Icons.Outlined.Savings, palette.receivable, palette.receivableSoft, {
                            onAddMoneyEntry(MoneyEntryTab.INCOME)
                        }, Modifier.weight(1f))
                        QuickActionTile("Transfer", Icons.Outlined.SwapHoriz, palette.accent, palette.accentSoft, {
                            onAddMoneyEntry(MoneyEntryTab.TRANSFER)
                        }, Modifier.weight(1f))
                    }
                    GroupedSection {
                        SettingsRow(
                            title = "Add account",
                            subtitle = "Cash, bank, wallet, or card",
                            icon = Icons.Outlined.AccountBalanceWallet,
                            onClick = onAddAccount,
                        )
                    }
                }
                AppDestination.PEOPLE -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickActionTile("You gave", Icons.Outlined.ArrowUpward, palette.receivable, palette.receivableSoft, {
                            onQuickLedgerEntry(DomainDirection.GAVE)
                        }, Modifier.weight(1f))
                        QuickActionTile("You got", Icons.Outlined.ArrowDownward, palette.payable, palette.payableSoft, {
                            onQuickLedgerEntry(DomainDirection.GOT)
                        }, Modifier.weight(1f))
                        QuickActionTile("Split bill", Icons.Outlined.ReceiptLong, palette.accent, palette.accentSoft, {
                            onAddMoneyEntry(MoneyEntryTab.SHARED_BILL)
                        }, Modifier.weight(1f))
                    }
                    GroupedSection {
                        SettingsRow(
                            title = "Add person",
                            subtitle = "Start a private khata balance",
                            icon = Icons.Outlined.PersonAdd,
                            onClick = onAddPerson,
                        )
                    }
                }
                AppDestination.PLANS -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickActionTile("Bill", Icons.Outlined.ReceiptLong, palette.accent, palette.accentSoft, {
                            onAddPlanPreset(DomainPlanKind.BILL)
                        }, Modifier.weight(1f))
                        QuickActionTile("Recharge", Icons.Outlined.Bolt, palette.overdue, palette.overdueSoft, {
                            onAddPlanPreset(DomainPlanKind.RECHARGE)
                        }, Modifier.weight(1f))
                        QuickActionTile("Plan", Icons.Outlined.Subscriptions, palette.accent, palette.accentSoft, {
                            onAddPlanPreset(DomainPlanKind.SUBSCRIPTION)
                        }, Modifier.weight(1f))
                        QuickActionTile("Trial", Icons.Outlined.HourglassEmpty, palette.receivable, palette.receivableSoft, {
                            onAddPlanPreset(DomainPlanKind.TRIAL)
                        }, Modifier.weight(1f))
                    }
                }
                else -> {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickActionTile("Expense", Icons.Outlined.ShoppingBag, palette.payable, palette.payableSoft, {
                            onAddMoneyEntry(MoneyEntryTab.EXPENSE)
                        }, Modifier.weight(1f))
                        QuickActionTile("Income", Icons.Outlined.Savings, palette.receivable, palette.receivableSoft, {
                            onAddMoneyEntry(MoneyEntryTab.INCOME)
                        }, Modifier.weight(1f))
                        QuickActionTile("Transfer", Icons.Outlined.SwapHoriz, palette.accent, palette.accentSoft, {
                            onAddMoneyEntry(MoneyEntryTab.TRANSFER)
                        }, Modifier.weight(1f))
                        QuickActionTile("Split", Icons.Outlined.ReceiptLong, palette.overdue, palette.overdueSoft, {
                            onAddMoneyEntry(MoneyEntryTab.SHARED_BILL)
                        }, Modifier.weight(1f))
                    }
                    SectionHeader("More options")
                    GroupedSection {
                        SettingsRow(
                            title = "Khata entry (You gave)",
                            subtitle = "Track money lent to a person",
                            icon = Icons.Outlined.ArrowUpward,
                            iconTint = palette.receivable,
                            iconContainerColor = palette.receivableSoft,
                            showDivider = true,
                            onClick = { onQuickLedgerEntry(DomainDirection.GAVE) },
                        )
                        SettingsRow(
                            title = "Bill, recharge, or plan",
                            subtitle = "Schedule a due date or repeat",
                            icon = Icons.Outlined.EventRepeat,
                            showDivider = true,
                            onClick = { onAddPlanPreset(DomainPlanKind.BILL) },
                        )
                        SettingsRow(
                            title = "Add person",
                            subtitle = "Create a new khata contact",
                            icon = Icons.Outlined.PersonAdd,
                            showDivider = true,
                            onClick = onAddPerson,
                        )
                        SettingsRow(
                            title = "Add account",
                            subtitle = "Cash, bank, or wallet balance",
                            icon = Icons.Outlined.AccountBalanceWallet,
                            onClick = onAddAccount,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier =
            modifier
                .clip(shape)
                .background(palette.surface, shape)
                .clickable(onClick = onClick)
                .padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(42.dp)
                    .background(containerColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun MoreNavigationSheet(
    isOpen: Boolean,
    onOpenAccounts: () -> Unit,
    onOpenPlans: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenBackups: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    BottomSheetScaffold(
        onDismissRequest = onDismiss,
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("More", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier
                            .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                            .background(palette.surfaceSubtle, CircleShape),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = palette.textPrimary)
                }
            }
        },
    ) {
        GroupedSection {
            SettingsRow(
                title = "Accounts",
                subtitle = "Banks, cash, and wallets",
                icon = Icons.Outlined.AccountBalanceWallet,
                showDivider = true,
                onClick = onOpenAccounts,
            )
            SettingsRow(
                title = "Plans & bills",
                subtitle = "Recharges, trials, and repeats",
                icon = Icons.Outlined.EventRepeat,
                onClick = onOpenPlans,
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        GroupedSection {
            SettingsRow(
                title = "Protected Wallet",
                subtitle = "Cards and saved notes",
                icon = Icons.Outlined.Shield,
                showDivider = true,
                onClick = onOpenWallet,
            )
            SettingsRow(
                title = "Tools & calculators",
                subtitle = "EMI, payoff, and currency",
                icon = Icons.Outlined.Calculate,
                showDivider = true,
                onClick = onOpenTools,
            )
            SettingsRow(
                title = "Reports & statements",
                subtitle = "PDF and CSV exports",
                icon = Icons.Outlined.Assessment,
                onClick = onOpenReports,
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        GroupedSection {
            SettingsRow(
                title = "Backups & restore",
                subtitle = "Local, folder, and Drive copies",
                icon = Icons.Outlined.CloudDone,
                showDivider = true,
                onClick = onOpenBackups,
            )
            SettingsRow(
                title = "Settings & privacy",
                subtitle = "Appearance, lock, and updates",
                icon = Icons.Outlined.Settings,
                onClick = onOpenSettings,
            )
        }
    }
}
