package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainAdjustmentDirection
import com.subdebt.nativeapp.data.DomainPersonListItem
import com.subdebt.nativeapp.state.MoneyEntryTab
import com.subdebt.nativeapp.state.MoneyEventFormState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.AdaptiveGroup
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun MoneyEventSheet(
    form: MoneyEventFormState,
    accounts: List<DomainAccountSummary>,
    people: List<DomainPersonListItem>,
    onChange: ((MoneyEventFormState) -> MoneyEventFormState) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onPreviewEvenSplit: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!form.isOpen) return
    val activeAccounts = accounts.filter { !it.isArchived }
    AdaptiveEditorScaffold(
        onDismissRequest = onDismiss,
        actions = {
            AdaptiveGroup(columns = 2, minCell = 114.dp) {
                SubDebtButton(
                    "Cancel",
                    onDismiss,
                    variant = SubDebtButtonVariant.SECONDARY,
                    enabled = !form.isSubmitting,
                    modifier = Modifier.weight(1f),
                )
                SubDebtButton("Save", onSubmit, loading = form.isSubmitting, modifier = Modifier.weight(1.5f))
            }
        },
        tabletopHeader = "${form.activeTab.label} · ₹${form.amountInput.ifBlank { "0" }}",
    ) {
        MoneyEventFormContent(form, activeAccounts, people, onChange, onToggleParticipant, onPreviewEvenSplit)
    }
}

@Composable
private fun MoneyEventFormContent(
    form: MoneyEventFormState,
    accounts: List<DomainAccountSummary>,
    people: List<DomainPersonListItem>,
    onChange: ((MoneyEventFormState) -> MoneyEventFormState) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onPreviewEvenSplit: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    Text("New entry (INR)", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
    Spacer(modifier = Modifier.height(10.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(MoneyEntryTab.entries, key = { it.name }) { tab ->
            FilterChip(
                selected = form.activeTab == tab,
                onClick = { onChange { it.copy(activeTab = tab) } },
                label = { Text(tab.label) },
                modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
            )
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
    SubDebtTextField(
        value = form.amountInput,
        onValueChange = { v -> onChange { it.copy(amountInput = v) } },
        label = if (form.activeTab == MoneyEntryTab.SHARED_BILL) "Total bill (INR)" else "Amount (INR)",
        leadingText = "₹",
        textStyle = SubDebtType.inputAmount,
        error = form.errorMessage,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = if (form.activeTab == MoneyEntryTab.TRANSFER) "From account" else "Account",
        style = MaterialTheme.typography.labelLarge,
        color = palette.textSecondary,
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(accounts, key = { it.id }) { acc ->
            FilterChip(
                selected = form.accountId == acc.id,
                onClick = { onChange { it.copy(accountId = acc.id) } },
                label = { Text("${acc.name} (${DisplayFormatters.formatMinorDisplay(acc.currentBalanceMinor, acc.currency)})") },
                modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
            )
        }
    }
    MoneyEventTabExtras(form, accounts, people, onChange, onToggleParticipant, onPreviewEvenSplit)
    Spacer(modifier = Modifier.height(10.dp))
    AdaptiveGroup(columns = 2, minCell = 168.dp) {
        SubDebtTextField(
            form.effectiveDate,
            { v -> onChange { it.copy(effectiveDate = v) } },
            "Date (YYYY-MM-DD)",
            modifier = Modifier.weight(1f),
        )
        SubDebtTextField(form.note, { v -> onChange { it.copy(note = v) } }, "Note (optional)", modifier = Modifier.weight(1f))
    }
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun MoneyEventTabExtras(
    form: MoneyEventFormState,
    accounts: List<DomainAccountSummary>,
    people: List<DomainPersonListItem>,
    onChange: ((MoneyEventFormState) -> MoneyEventFormState) -> Unit,
    onToggleParticipant: (String) -> Unit,
    onPreviewEvenSplit: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    if (form.activeTab == MoneyEntryTab.TRANSFER) {
        Spacer(modifier = Modifier.height(10.dp))
        Text("To account", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(accounts.filter { it.id != form.accountId }, key = { "to_${it.id}" }) { acc ->
                FilterChip(form.toAccountId == acc.id, {
                    onChange { it.copy(toAccountId = acc.id) }
                }, { Text(acc.name) }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtTextField(form.feeInput, { v ->
            onChange {
                it.copy(feeInput = v)
            }
        }, "Transfer fee (optional)", leadingText = "₹", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    }
    if (form.activeTab == MoneyEntryTab.ADJUSTMENT) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    "${form.category} ₹",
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
            SubDebtTextField(form.secondSplitAmount, { v ->
                onChange {
                    it.copy(secondSplitAmount = v)
                }
            }, "${form.secondSplitCategory} ₹", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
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
            }, "Your spending share (INR)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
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
                }, "$name owes (INR)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        }
    }
}
