package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.AccountIdentity
import com.subdebt.nativeapp.brands.BrandRole
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

internal val LocalAccountBrands = staticCompositionLocalOf { emptyMap<String, String>() }
internal val LocalBalanceMask = staticCompositionLocalOf { false }

@Composable
internal fun AccountRow(
    account: DomainAccountSummary,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    showBalance: Boolean = true,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val masked = LocalBalanceMask.current
    val manualBrandId = LocalAccountBrands.current[account.id]
    val brand =
        remember(account.name, account.accountType, manualBrandId) {
            AccountIdentity.resolve(account.accountType, account.name, manualBrandId)
        }
    val suffix = AccountIdentity.mask(account.maskedIdentifier)
    val details =
        buildList {
            if (brand.role != BrandRole.GENERIC && (brand.parentIssuerId != null || !brand.displayName.equals(account.name, true))) {
                add(AccountIdentity.description(brand))
            }
            add(account.accountType.label)
            add(account.currency)
            if (suffix.isNotBlank() && !masked) add("•••• $suffix")
            if (account.isArchived) add("Archived")
        }
    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected) palette.accentSoft else palette.surface)
            .padding(horizontal = metrics.rowHorizontalPadding, vertical = metrics.rowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandArtwork(brand, size = 40.dp)
        val label: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(details.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            }
        }
        if (showBalance) {
            AdaptiveValueRow(
                modifier = Modifier.weight(1f),
                label = label,
                value = {
                    Text(
                        if (masked) "••••" else DisplayFormatters.formatMinorDisplay(account.currentBalanceMinor, account.currency),
                        style = SubDebtType.rowAmount,
                        color = if (!masked && account.currentBalanceMinor < 0) palette.payable else palette.textPrimary,
                    )
                },
            )
        } else {
            label()
        }
    }
}
