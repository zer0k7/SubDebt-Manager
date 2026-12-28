package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAccountType
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.state.AccountsUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun AccountsScreen(
    state: AccountsUiState,
    onAddAccount: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onBackFromPassbook: () -> Unit,
    onPassbookSearchChange: (String) -> Unit,
    onEditAccount: (DomainAccountSummary) -> Unit,
    onToggleArchive: (DomainAccountSummary) -> Unit,
    onAddTransfer: () -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
    onLoadMorePassbook: (String) -> Unit,
) {
    val spec = LocalAdaptiveSpec.current
    val palette = SubDebtThemeDefaults.palette

    if (spec.useTwoPane) {
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(0.45f).fillMaxHeight()) {
                AccountsListPane(state, onAddAccount, onSelectAccount, onAddTransfer)
            }
            Box(
                modifier =
                    Modifier
                        .width(if (spec.foldPosture.isBookMode) spec.foldPosture.hingeThicknessDp.coerceAtLeast(16.dp) else 1.dp)
                        .fillMaxHeight()
                        .background(palette.divider),
            )
            Box(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                val pb = state.passbook
                if (pb == null) {
                    EmptyStateView(
                        "Select an account",
                        "Choose a bank, cash, wallet, or savings account to inspect its passbook.",
                        "Add account",
                        onAddAccount,
                    )
                } else {
                    AccountPassbookPane(pb, state.passbookSearch, false, onBackFromPassbook, onPassbookSearchChange, {
                        onEditAccount(pb.account)
                    }, { onToggleArchive(pb.account) }, onOpenEvent, { onLoadMorePassbook(pb.account.id) })
                }
            }
        }
    } else if (state.selectedAccountId != null && state.passbook != null) {
        AccountPassbookPane(state.passbook, state.passbookSearch, true, onBackFromPassbook, onPassbookSearchChange, {
            onEditAccount(state.passbook.account)
        }, { onToggleArchive(state.passbook.account) }, onOpenEvent, { onLoadMorePassbook(state.passbook.account.id) })
    } else {
        AccountsListPane(state, onAddAccount, onSelectAccount, onAddTransfer)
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
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved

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
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Accounts", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                if (state.accounts.count { !it.isArchived } >= 2) {
                    SubDebtButton("Transfer", onAddTransfer, variant = SubDebtButtonVariant.SECONDARY)
                }
            }
        }
        if (state.accounts.isEmpty()) {
            item(key = "empty_accounts") {
                EmptyStateView(
                    "No accounts yet",
                    "Add a bank, cash, digital wallet, or savings account to start tracking balances.",
                    "Add account",
                    onAddAccount,
                )
            }
        } else {
            items(state.accounts, key = { it.id }) { acc ->
                val selected = state.selectedAccountId == acc.id
                val shape = RoundedCornerShape(metrics.radiusMedium)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .clip(shape)
                            .background(if (selected) palette.accentSoft else palette.surface, shape)
                            .border(BorderStroke(1.dp, if (selected) palette.accent else palette.divider), shape)
                            .clickable { onSelectAccount(acc.id) }
                            .padding(metrics.cardPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val accBrand =
                        BrandResolver.resolve(
                            displayName = acc.name,
                            fallbackGenericId =
                                when (acc.accountType) {
                                    DomainAccountType.CASH -> "generic_cash"
                                    DomainAccountType.WALLET -> "generic_wallet"
                                    else -> "generic_bank"
                                },
                        )
                    BrandArtwork(brand = accBrand, size = 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                acc.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (acc.isArchived) DirectionBadge("Archived", BadgeTone.NEUTRAL)
                        }
                        Text(
                            text =
                                buildString {
                                    append(acc.accountType.label)
                                    if (!acc.maskedIdentifier.isNullOrBlank()) append(" · ${acc.maskedIdentifier}")
                                },
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                    AmountText(
                        acc.currentBalanceMinor,
                        acc.currency,
                        SubDebtType.rowAmount,
                        if (acc.currentBalanceMinor <
                            0L
                        ) {
                            palette.payable
                        } else {
                            palette.textPrimary
                        },
                    )
                }
            }
            item(key = "add_more") {
                Spacer(modifier = Modifier.height(4.dp))
                SubDebtButton("Add account", onAddAccount, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
