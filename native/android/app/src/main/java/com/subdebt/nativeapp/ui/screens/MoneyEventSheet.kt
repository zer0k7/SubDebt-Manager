package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAdjustmentDirection
import com.subdebt.nativeapp.data.DomainPersonListItem
import com.subdebt.nativeapp.state.EntryAccountSlot
import com.subdebt.nativeapp.state.MoneyEntryTab
import com.subdebt.nativeapp.state.MoneyEventFormState
import com.subdebt.nativeapp.state.accountIssue
import com.subdebt.nativeapp.state.selectAccount
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.EditorWindow
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun MoneyEventSheet(
    form: MoneyEventFormState,
    accounts: List<DomainAccountSummary>,
    people: List<DomainPersonListItem>,
    onChange: ((MoneyEventFormState) -> MoneyEventFormState) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onPreviewEvenSplit: () -> Unit,
    onCreateAccount: (EntryAccountSlot) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    importedCategories: List<String> = emptyList(),
) {
    if (!form.isOpen) return
    val activeAccounts = remember(accounts) { accounts.filterNot { it.isArchived } }
    val source = activeAccounts.firstOrNull { it.id == form.accountId }
    val targets = activeAccounts.filter { it.currency == form.currency && it.id != form.accountId }
    var slot by rememberSaveable { mutableStateOf<EntryAccountSlot?>(null) }
    val picker = slot
    if (picker != null) {
        val from = picker == EntryAccountSlot.SOURCE
        EntryAccountPicker(
            choices = if (from) activeAccounts else targets,
            selectedId = if (from) form.accountId else form.toAccountId,
            onSelect = { account ->
                onChange { it.selectAccount(account.id, account.currency, picker, activeAccounts) }
                slot = null
            },
            onCreate = {
                slot = null
                onCreateAccount(picker)
            },
            onDismiss = { slot = null },
        )
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val cancel: () -> Unit = {
        if (!form.isSubmitting) {
            form.receipt?.let {
                com.subdebt.nativeapp.export.ReceiptStorageHelper
                    .deleteFile(context, it.relativePath)
            }
            onDismiss()
        }
    }
    EditorWindow(
        isPrivate = false,
        compactActions = true,
        onDismissRequest = cancel,
        actions = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton(
                    "Cancel",
                    cancel,
                    variant = SubDebtButtonVariant.SECONDARY,
                    enabled = !form.isSubmitting,
                    modifier = Modifier.weight(1f),
                )
                SubDebtButton(
                    "Save",
                    onSubmit,
                    loading = form.isSubmitting,
                    modifier = Modifier.weight(1f),
                    enabled = form.accountIssue(activeAccounts) == null,
                )
            }
        },
    ) {
        MoneyEventFormContent(form, people, onChange, onToggleParticipant, onPreviewEvenSplit) {
            val transfer = form.activeTab == MoneyEntryTab.TRANSFER
            if (form.activeTab == MoneyEntryTab.EXPENSE) {
                ExpenseSource(form, onChange, source?.name) {
                    if (activeAccounts.isEmpty()) onCreateAccount(EntryAccountSlot.SOURCE) else slot = EntryAccountSlot.SOURCE
                }
            }
            if (form.activeTab != MoneyEntryTab.EXPENSE || !form.unlinked || activeAccounts.isEmpty()) {
                EntryAccountField(
                    EntryAccountSlot.SOURCE,
                    transfer,
                    source,
                    activeAccounts.isEmpty(),
                    { slot = EntryAccountSlot.SOURCE },
                    { onCreateAccount(EntryAccountSlot.SOURCE) },
                )
            }
            if (form.activeTab == MoneyEntryTab.EXPENSE) ExpenseOptions(form, importedCategories, onChange)
            if (transfer && source != null) {
                Spacer(Modifier.height(12.dp))
                EntryAccountField(
                    EntryAccountSlot.DESTINATION,
                    transfer,
                    targets.firstOrNull { it.id == form.toAccountId },
                    targets.isEmpty(),
                    { slot = EntryAccountSlot.DESTINATION },
                    { onCreateAccount(EntryAccountSlot.DESTINATION) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoneyEventFormContent(
    form: MoneyEventFormState,
    people: List<DomainPersonListItem>,
    onChange: ((MoneyEventFormState) -> MoneyEventFormState) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onPreviewEvenSplit: () -> Unit,
    accountFields: @Composable () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    Text(
        if (form.editingId ==
            null
        ) {
            "New entry (${form.currency})"
        } else {
            "Edit expense (${form.currency})"
        },
        style = MaterialTheme.typography.headlineMedium,
        color = palette.textPrimary,
    )
    Spacer(modifier = Modifier.height(10.dp))
    if (form.editingId == null && form.receipt == null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyEntryTab.entries.forEach { tab ->
                FilterChip(
                    selected = form.activeTab == tab,
                    onClick = { onChange { it.copy(activeTab = tab) } },
                    label = { Text(tab.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    SubDebtTextField(
        value = form.amountInput,
        onValueChange = { v -> onChange { it.copy(amountInput = v) } },
        label = if (form.activeTab == MoneyEntryTab.SHARED_BILL) "Total bill (${form.currency})" else "Amount (${form.currency})",
        leadingText = currencyPrefix(form.currency),
        textStyle = SubDebtType.inputAmount,
        error = form.errorMessage,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    Spacer(modifier = Modifier.height(10.dp))
    accountFields()
    MoneyEventTabExtras(form, people, onChange, onToggleParticipant, onPreviewEvenSplit)
    Spacer(modifier = Modifier.height(10.dp))
    AdaptiveGroup(columns = 2, minCell = 168.dp) {
        EntryDateField(form.effectiveDate, { date -> onChange { it.copy(effectiveDate = date) } }, Modifier.weight(1f))
        SubDebtTextField(form.note, { v -> onChange { it.copy(note = v) } }, "Note (optional)", modifier = Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun MoneyEventTabExtras(
    form: MoneyEventFormState,
    people: List<DomainPersonListItem>,
    onChange: ((MoneyEventFormState) -> MoneyEventFormState) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onPreviewEvenSplit: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    if (form.activeTab == MoneyEntryTab.TRANSFER) {
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(
            form.feeInput,
            { v ->
                onChange {
                    it.copy(feeInput = v)
                }
            },
            "Transfer fee (optional)",
            leadingText =
                currencyPrefix(form.currency),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }
    if (form.activeTab == MoneyEntryTab.ADJUSTMENT) {
        Spacer(modifier = Modifier.height(10.dp))
        AdaptiveGroup(columns = 2, minCell = 110.dp) {
            DomainAdjustmentDirection.entries.forEach { dir ->
                FilterChip(form.adjustmentDirection == dir, {
                    onChange {
                        it.copy(adjustmentDirection = dir)
                    }
                }, { Text(dir.label) }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
            }
        }
        Text("Adjustments never count as income or spending.", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
    }
    if (form.activeTab == MoneyEntryTab.EXPENSE || form.activeTab == MoneyEntryTab.INCOME || form.activeTab == MoneyEntryTab.SHARED_BILL) {
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(form.category, { v -> onChange { it.copy(category = v) } }, "Category")
    }
    if (form.activeTab == MoneyEntryTab.EXPENSE) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Split across two categories",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Switch(form.enableCategorySplit, { en -> onChange { it.copy(enableCategorySplit = en) } })
        }
        if (form.enableCategorySplit) {
            AdaptiveGroup(columns = 2, minCell = 148.dp) {
                SubDebtTextField(
                    form.firstSplitAmount,
                    { v ->
                        onChange {
                            it.copy(firstSplitAmount = v)
                        }
                    },
                    "${form.category} ${currencyPrefix(form.currency)}",
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                        ),
                    modifier = Modifier.weight(1f),
                )
                SubDebtTextField(form.secondSplitCategory, { v ->
                    onChange {
                        it.copy(secondSplitCategory = v)
                    }
                }, "2nd category", modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                form.secondSplitAmount,
                { v ->
                    onChange {
                        it.copy(secondSplitAmount = v)
                    }
                },
                "${form.secondSplitCategory} ${currencyPrefix(form.currency)}",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        }
    }
    if (form.activeTab == MoneyEntryTab.SHARED_BILL) {
        Spacer(modifier = Modifier.height(10.dp))
        Text("Split with people", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(people, key = { it.person.id }) { p ->
                FilterChip(p.person.id in form.selectedParticipantIds, {
                    onToggleParticipant(p.person.id)
                }, { Text(p.person.displayName) }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
            }
        }
        if (form.selectedParticipantIds.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtButton(
                "Split evenly (${form.selectedParticipantIds.size + 1} people)",
                onPreviewEvenSplit,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
            form.evenSplitPreview?.let { Text(it.summaryMessage, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtTextField(form.userShareInput, { v ->
                onChange {
                    it.copy(userShareInput = v)
                }
            }, "Your spending share (${form.currency})", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            form.selectedParticipantIds.forEach { pid ->
                val name = people.firstOrNull { it.person.id == pid }?.person?.displayName ?: "Person"
                Spacer(modifier = Modifier.height(6.dp))
                SubDebtTextField(form.participantAmounts[pid].orEmpty(), { v ->
                    onChange {
                        it.copy(
                            participantAmounts =
                                it.participantAmounts + (pid to v),
                        )
                    }
                }, "$name owes (${form.currency})", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
    }
}
