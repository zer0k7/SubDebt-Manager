package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.state.AccountsUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.adaptive.SplitContent
import com.subdebt.nativeapp.ui.components.AccountRow
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.GroupedInfoCard
import com.subdebt.nativeapp.ui.components.LocalBalanceMask
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun AccountsScreen(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onBackFromPassbook: () -> Unit,
    onPassbookSearchChange: (String) -> Unit,
    onEditAccount: (DomainAccountSummary) -> Unit,
    onToggleArchive: (DomainAccountSummary) -> Unit,
    onAddTransfer: (String?) -> Unit,
    onExpense: (String) -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
    onLoadMorePassbook: (String) -> Unit,
) {
    val spec = LocalAdaptiveSpec.current
    val book = state.passbook?.takeIf { it.account.id == state.selectedAccountId }
    val list: @Composable () -> Unit = {
        AccountsListPane(state, onAddAccount, onSelectAccount) { onAddTransfer(null) }
    }
    val detail: @Composable () -> Unit = {
        if (book == null) {
            EmptyStateView("Select an account", "Choose an account to see its balance and recent entries.")
        } else {
            val account = book.account
            AccountPassbookPane(
                book,
                state.passbookSearch,
                !spec.useTwoPane,
                onBackFromPassbook,
                onPassbookSearchChange,
                { onEditAccount(account) },
                { onToggleArchive(account) },
                onOpenEvent,
                { onLoadMorePassbook(account.id) },
                { onAddTransfer(account.id) },
                { onExpense(account.id) },
            )
        }
    }
    when {
        spec.useTwoPane -> SplitContent(list, detail)
        book != null -> detail()
        else -> list()
    }
}

@Composable
private fun AccountsListPane(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onAddTransfer: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved

    LazyColumn(
        modifier = Modifier.testTag("account_list").fillMaxSize().background(palette.background),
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
            Text("Accounts", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
        }
        state.errorMessage?.let { error ->
            item { Text(error, color = palette.payable) }
        }
        if (state.accounts.isEmpty() && !state.isLoading) {
            item(key = "empty_accounts") {
                EmptyStateView("No accounts yet", "Start with a bank, cash, wallet or savings account.", "Add account", onAddAccount)
            }
        } else {
            items(state.totals.filter { it.activeAccountsCount > 0 }, key = { "total_${it.currency}" }) { total ->
                GroupedInfoCard {
                    Text("Active balance · ${total.currency}", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                    val mask = LocalBalanceMask.current
                    Text(
                        if (mask) "••••" else DisplayFormatters.formatMinorDisplay(total.totalBalanceMinor, total.currency),
                        style = SubDebtType.summaryAmount,
                        color = if (!mask && total.totalBalanceMinor < 0) palette.payable else palette.textPrimary,
                    )
                }
            }
            item(key = "actions") {
                AdaptiveGroup(columns = 2, minCell = 144.dp) {
                    SubDebtButton("Add account", onAddAccount, modifier = Modifier.weight(1f))
                    if (state.accounts.any { !it.isArchived }) {
                        SubDebtButton("Transfer", onAddTransfer, variant = SubDebtButtonVariant.TONAL, modifier = Modifier.weight(1f))
                    }
                }
            }
            for (archived in listOf(false, true)) {
                val rows = state.accounts.filter { it.isArchived == archived }
                if (rows.isEmpty()) continue
                item { SectionHeader(if (archived) "Archived" else "Active accounts") }
                items(rows, key = { "account_${it.id}" }) { account ->
                    AccountRow(
                        account,
                        modifier =
                            Modifier.testTag("account_${account.id}").clip(RoundedCornerShape(metrics.radiusMedium)).clickable {
                                onSelectAccount(account.id)
                            },
                        selected = state.selectedAccountId == account.id,
                    )
                }
            }
        }
    }
}
