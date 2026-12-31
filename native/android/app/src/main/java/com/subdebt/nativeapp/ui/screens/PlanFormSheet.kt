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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainItemReminderMode
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanScheduleKind
import com.subdebt.nativeapp.state.PlanFormState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType

@Composable
fun PlanFormSheet(
    form: PlanFormState,
    accounts: List<DomainAccountSummary>,
    onChange: ((PlanFormState) -> PlanFormState) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
    selectedBrandId: String? = null,
    onBrandPick: (() -> Unit)? = null,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val headerAmount = form.amountInput.ifBlank { "0" }
    val previewBrand =
        remember(selectedBrandId, form.name) {
            BrandResolver.resolve(
                overrideBrandId = selectedBrandId,
                displayName = form.name,
                fallbackGenericId = "generic_plan",
            )
        }
    val showLeadDaysCsv =
        form.reminderMode == DomainItemReminderMode.ADVANCE ||
            form.reminderMode == DomainItemReminderMode.CUSTOM

    AdaptiveEditorScaffold(
        onDismissRequest = onDismiss,
        tabletopHeader =
            if (form.editingPlanId == null) {
                "New plan · ₹$headerAmount"
            } else {
                "${form.name} · ₹$headerAmount"
            },
    ) {
        Text(
            text = if (form.editingPlanId == null) "New plan or bill" else "Edit plan",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        if (form.editingPlanId == null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Quick presets", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PlanPresets.common, key = { it.id }) { preset ->
                    FilterChip(
                        selected = form.name.equals(preset.name, ignoreCase = true),
                        onClick = { onChange { PlanPresets.applyTo(it, preset) } },
                        label = { Text(preset.label) },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BrandArtwork(brand = previewBrand, size = 40.dp)
            SubDebtTextField(
                form.name,
                { v -> onChange { it.copy(name = v) } },
                "Name",
                placeholder = "Mobile recharge, Rent, Streaming",
                error = form.errorMessage,
                modifier = Modifier.weight(1f),
            )
            if (onBrandPick != null) {
                SubDebtButton(
                    text = "Logo",
                    onClick = onBrandPick,
                    variant = SubDebtButtonVariant.SECONDARY,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DomainPlanKind.entries, key = { it.name }) { kind ->
                FilterChip(
                    form.kind == kind,
                    { onChange { it.copy(kind = kind, isTrial = kind == DomainPlanKind.TRIAL) } },
                    { Text(kind.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(
            form.amountInput,
            { v -> onChange { it.copy(amountInput = v) } },
            "Amount (INR)",
            leadingText = "₹",
            textStyle = SubDebtType.inputAmount,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Spacer(modifier = Modifier.height(10.dp))
        if (form.editingPlanId == null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DomainPlanScheduleKind.entries, key = { it.name }) { s ->
                    FilterChip(
                        form.scheduleKind == s,
                        { onChange { it.copy(scheduleKind = s) } },
                        { Text(s.label) },
                        modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                    )
                }
            }
            if (form.scheduleKind == DomainPlanScheduleKind.CUSTOM_DAYS) {
                Spacer(modifier = Modifier.height(8.dp))
                SubDebtTextField(
                    form.customIntervalDays,
                    { v -> onChange { it.copy(customIntervalDays = v) } },
                    "Interval days (e.g. 28)",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubDebtTextField(
                form.firstDueDate,
                { v -> onChange { it.copy(firstDueDate = v) } },
                if (form.isTrial) "Trial end date" else "Due / expiry date",
                placeholder = "YYYY-MM-DD",
                modifier = Modifier.weight(1f),
            )
            SubDebtTextField(
                form.cutoffLocalTime,
                { v -> onChange { it.copy(cutoffLocalTime = v) } },
                "Cutoff HH:MM",
                placeholder = "Optional",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Shared cost", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Switch(form.isShared, { en -> onChange { it.copy(isShared = en) } })
        }
        if (form.isShared) {
            SubDebtTextField(
                form.myShareInput,
                { v -> onChange { it.copy(myShareInput = v) } },
                "Your share (INR)",
                leadingText = "₹",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text("Who pays the provider?", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.payerMode != "other",
                    onClick = { onChange { it.copy(payerMode = "self") } },
                    label = { Text("Self") },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
                FilterChip(
                    selected = form.payerMode == "other",
                    onClick = { onChange { it.copy(payerMode = "other") } },
                    label = { Text("Someone else") },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Auto-renew expected", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Switch(form.autoRenewExpected, { en -> onChange { it.copy(autoRenewExpected = en) } })
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Default account (optional)", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    form.accountId == null,
                    { onChange { it.copy(accountId = null) } },
                    { Text("None") },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
            items(accounts.filter { !it.isArchived }, key = { it.id }) { acc ->
                FilterChip(
                    form.accountId == acc.id,
                    { onChange { it.copy(accountId = acc.id) } },
                    { Text(acc.name) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Reminder", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DomainItemReminderMode.entries, key = { it.name }) { mode ->
                FilterChip(
                    form.reminderMode == mode,
                    { onChange { it.copy(reminderMode = mode) } },
                    { Text(mode.label) },
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
        if (showLeadDaysCsv) {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                form.reminderLeadDaysInput,
                { v -> onChange { it.copy(reminderLeadDaysInput = v) } },
                "Lead days CSV (0 = due day)",
                placeholder = "0,1,3",
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtTextField(form.category, { v -> onChange { it.copy(category = v) } }, "Category")
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtTextField(
            form.note,
            { v -> onChange { it.copy(note = v) } },
            "Note (optional)",
            placeholder = "Account email, plan tier, or details",
            singleLine = false,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Forecast dates never move money automatically. Confirm payments explicitly when paid.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SubDebtButton("Cancel", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton("Save plan", onSubmit, loading = form.isSubmitting, modifier = Modifier.weight(1.4f))
        }
    }
}
