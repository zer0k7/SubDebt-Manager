package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.state.MoneyEntryTab
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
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

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text("Add to ledger", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (contextDestination) {
                AppDestination.ACCOUNTS -> {
                    SubDebtButton("Record spending", { onAddMoneyEntry(MoneyEntryTab.EXPENSE) }, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Record deposit / income", {
                        onAddMoneyEntry(MoneyEntryTab.INCOME)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Transfer between accounts", {
                        onAddMoneyEntry(MoneyEntryTab.TRANSFER)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Add account", onAddAccount, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                }
                AppDestination.PEOPLE -> {
                    SubDebtButton(
                        "You gave (pick person)",
                        { onQuickLedgerEntry(DomainDirection.GAVE) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SubDebtButton("You got (pick person)", {
                        onQuickLedgerEntry(DomainDirection.GOT)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton(
                        "Add person (khata)",
                        onAddPerson,
                        variant = SubDebtButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SubDebtButton("Split a bill with people", {
                        onAddMoneyEntry(MoneyEntryTab.SHARED_BILL)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                }
                AppDestination.PLANS -> {
                    SubDebtButton("One-off bill", { onAddPlanPreset(DomainPlanKind.BILL) }, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("28-day recharge", {
                        onAddPlanPreset(DomainPlanKind.RECHARGE)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Monthly subscription", {
                        onAddPlanPreset(DomainPlanKind.SUBSCRIPTION)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Free trial", {
                        onAddPlanPreset(DomainPlanKind.TRIAL)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                }
                else -> {
                    SubDebtButton("Expense", { onAddMoneyEntry(MoneyEntryTab.EXPENSE) }, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Income", {
                        onAddMoneyEntry(MoneyEntryTab.INCOME)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Transfer", {
                        onAddMoneyEntry(MoneyEntryTab.TRANSFER)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Ledger entry (You gave)", {
                        onQuickLedgerEntry(DomainDirection.GAVE)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Split bill", {
                        onAddMoneyEntry(MoneyEntryTab.SHARED_BILL)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton("Bill, recharge, or plan", {
                        onAddPlanPreset(DomainPlanKind.BILL)
                    }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
                    SubDebtButton(
                        "Add person / account",
                        onAddPerson,
                        variant = SubDebtButtonVariant.SECONDARY,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        }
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

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text("More", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Accounts", onOpenAccounts, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            SubDebtButton("Plans & bills", onOpenPlans, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            SubDebtButton("Protected Wallet", onOpenWallet, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            SubDebtButton("Tools & calculators", onOpenTools, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            SubDebtButton(
                "Reports & statements",
                onOpenReports,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
            SubDebtButton("Backups & restore", onOpenBackups, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            SubDebtButton(
                "Settings & privacy",
                onOpenSettings,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
