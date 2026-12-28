package com.subdebt.nativeapp.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainReminderPreferences
import com.subdebt.nativeapp.state.RemindersUiState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun RemindersSettingsSheet(
    isOpen: Boolean,
    state: RemindersUiState,
    onUpdatePrefs: ((DomainReminderPreferences) -> DomainReminderPreferences) -> Unit,
    onRepair: () -> Unit,
    onSendTest: () -> Unit,
    onCancelTest: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val context = LocalContext.current
    val p = state.preferences
    val notifPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) onRepair()
        }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text("Offline reminders", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "One-shot local alarms. No exact alarm permission or internet required.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (!state.notificationsAllowed) {
            Text("Notifications are blocked by phone settings.", style = MaterialTheme.typography.bodyMedium, color = palette.payable)
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SubDebtButton(
                        text = "Allow notifications",
                        onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        modifier = Modifier.weight(1f),
                    )
                }
                SubDebtButton(
                    text = "Open settings",
                    onClick = {
                        val intent =
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            }
                        context.startActivity(intent)
                    },
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (state.mutedChannels.isNotEmpty()) {
            Text(
                "Muted channels: ${state.mutedChannels.joinToString(", ")}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.payable,
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        ToggleRow("Master switch", p.masterEnabled) { en -> onUpdatePrefs { it.copy(masterEnabled = en) } }
        ToggleRow("Bills & recharges", p.billsRechargesEnabled) { en -> onUpdatePrefs { it.copy(billsRechargesEnabled = en) } }
        ToggleRow(
            "Subscriptions & trials",
            p.subscriptionsTrialsEnabled,
        ) { en -> onUpdatePrefs { it.copy(subscriptionsTrialsEnabled = en) } }
        ToggleRow("Money I owe", p.debtsIOweEnabled) { en -> onUpdatePrefs { it.copy(debtsIOweEnabled = en) } }
        ToggleRow("Money owed to me", p.creditsOwedToMeEnabled) { en -> onUpdatePrefs { it.copy(creditsOwedToMeEnabled = en) } }
        ToggleRow("Monthly budget (80% / 100%)", p.monthlyBudgetEnabled) { en -> onUpdatePrefs { it.copy(monthlyBudgetEnabled = en) } }
        ToggleRow("Category budgets (80% / 100%)", p.categoryBudgetEnabled) { en -> onUpdatePrefs { it.copy(categoryBudgetEnabled = en) } }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Preferred time: ${p.preferredHour.toString().padStart(2, '0')}:${p.preferredMinute.toString().padStart(2, '0')}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton(
                    "-",
                    { onUpdatePrefs { it.copy(preferredHour = (it.preferredHour + 23) % 24) } },
                    variant = SubDebtButtonVariant.SECONDARY,
                )
                SubDebtButton(
                    "+",
                    { onUpdatePrefs { it.copy(preferredHour = (it.preferredHour + 1) % 24) } },
                    variant = SubDebtButtonVariant.SECONDARY,
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Upcoming planned (${state.upcoming.size})", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        if (state.upcoming.isEmpty()) {
            Text("No eligible upcoming reminders.", style = MaterialTheme.typography.labelMedium, color = palette.textTertiary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.upcoming.take(5).forEach { item ->
                    Text("${item.fireDate} · ${item.title}", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
            }
        }
        state.lastSyncSummary?.let {
            Spacer(modifier = Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Repair alarms", onRepair, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            if (state.testReminderActive) {
                SubDebtButton("Clear test", onCancelTest, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            } else {
                SubDebtButton("Test alert", onSendTest, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            }
        }
        Text(
            "Private preview hides amounts on the lock screen. Battery restrictions may delay alarms.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtButton("Done", onDismiss, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    Row(
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = metrics.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
