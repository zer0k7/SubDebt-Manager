package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.AccountIdentity
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.state.DEFAULT_CURRENCY
import com.subdebt.nativeapp.state.EntryAccountSlot
import com.subdebt.nativeapp.ui.components.AccountRow
import com.subdebt.nativeapp.ui.components.EditorWindow
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.LocalAccountBrands
import com.subdebt.nativeapp.ui.components.LocalBalanceMask
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

internal fun currencyPrefix(code: String): String = if (code == DEFAULT_CURRENCY) "₹" else code

@Composable
internal fun EntryAccountField(
    slot: EntryAccountSlot,
    transfer: Boolean,
    account: DomainAccountSummary?,
    empty: Boolean,
    choose: () -> Unit,
    create: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val destination = slot == EntryAccountSlot.DESTINATION
    val (label, description) =
        when {
            destination -> "To account" to "Choose destination account"
            transfer -> "From account" to "Choose source account"
            else -> "Account" to "Choose account"
        }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        if (empty) {
            SubDebtButton("Add account", create, Modifier.testTag("create_${slot.name}").fillMaxWidth(), SubDebtButtonVariant.TONAL)
        } else {
            GroupedSection(Modifier.clickable(onClick = choose).semantics { contentDescription = description }) {
                Row(Modifier.fillMaxWidth().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (account == null) {
                        Text("Choose an account", Modifier.weight(1f).padding(16.dp), color = palette.accent)
                    } else {
                        AccountRow(account, Modifier.weight(1f))
                    }
                    Icon(Icons.Outlined.ExpandMore, contentDescription = null, tint = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
internal fun EntryAccountPicker(
    choices: List<DomainAccountSummary>,
    selectedId: String,
    onSelect: (DomainAccountSummary) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val brands = LocalAccountBrands.current
    val masked = LocalBalanceMask.current
    var query by remember { mutableStateOf("") }
    val matches =
        remember(choices, query, brands, masked) {
            val key = query.trim()
            choices.filter { account ->
                val provider = AccountIdentity.resolve(account.accountType, account.name, brands[account.id])
                val suffix = if (masked) "" else AccountIdentity.mask(account.maskedIdentifier)
                val text = listOf(account.name, account.accountType.label, account.currency, AccountIdentity.description(provider), suffix)
                text.any { it.contains(key, ignoreCase = true) } ||
                    provider.exactAliases.any { it.contains(key, ignoreCase = true) }
            }
        }
    EditorWindow(onDismissRequest = onDismiss, isPrivate = false, compactActions = true, actions = {
        SubDebtButton("Cancel", onDismiss, Modifier.fillMaxWidth(), SubDebtButtonVariant.SECONDARY)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Choose account", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
            SubDebtTextField(query, { query = it }, "Search accounts")
            if (matches.isEmpty()) Text("No matching accounts", color = palette.textSecondary)
            GroupedSection {
                matches.forEachIndexed { index, account ->
                    if (index > 0) HorizontalDivider(color = palette.divider)
                    val selected = selectedId == account.id
                    AccountRow(account, Modifier.testTag("pick_${account.id}").selectable(selected) { onSelect(account) }, selected)
                }
            }
            SubDebtButton("Add account", onCreate, Modifier.fillMaxWidth(), SubDebtButtonVariant.TONAL)
        }
    }
}
