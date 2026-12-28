package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.BackupAndLockPreferences
import com.subdebt.nativeapp.data.DriveAutoFrequency
import com.subdebt.nativeapp.state.BackupCenterState
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
internal fun GoogleDriveBackupCard(
    state: BackupCenterState,
    onConnectDrive: () -> Unit,
    onBackUpNow: () -> Unit,
    onRefreshList: () -> Unit,
    onUpdateSchedule: (DriveAutoFrequency, Int, Int, Boolean, Boolean, Boolean) -> Unit,
    onRestoreSnapshot: (String) -> Unit,
    onDisconnect: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val p = state.prefs
    val connected = !p.driveAccountEmail.isNullOrBlank()
    val shape = RoundedCornerShape(metrics.radiusMedium)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    palette.surface,
                    shape,
                ).border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Google Drive (appDataFolder)", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        if (!connected) {
            Text(
                "Connect your Google account to discover prior backups or run opt-in encrypted backups.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            SubDebtButton("Connect Google Drive", onConnectDrive, modifier = Modifier.fillMaxWidth())
        } else {
            Text("Account: ${p.driveAccountEmail}", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
            val statusText =
                when {
                    p.driveNeedsReconnect -> "Reconnect Google required"
                    !p.driveLastStatus.isNullOrBlank() -> p.driveLastStatus
                    else -> "Ready"
                }
            Text(
                "Status: $statusText",
                style = MaterialTheme.typography.labelMedium,
                color = if (p.driveNeedsReconnect) palette.payable else palette.accent,
            )
            p.driveLastError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = palette.payable) }
            p.driveLastVerifiedRevision?.let {
                Text("Last verified revision: rev $it", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.driveNeedsReconnect || state.driveAccessToken == null) {
                    SubDebtButton("Reconnect", onConnectDrive, modifier = Modifier.weight(1f))
                } else {
                    SubDebtButton("Back up now", onBackUpNow, modifier = Modifier.weight(1f))
                }
                SubDebtButton("Check backups", onRefreshList, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Auto backup: ${p.driveAutoFrequency.label}", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                val nextFreq = DriveAutoFrequency.entries[(p.driveAutoFrequency.ordinal + 1) % DriveAutoFrequency.entries.size]
                SubDebtButton("Cycle", {
                    onUpdateSchedule(nextFreq, p.driveHour, p.driveMinute, p.driveWifiOnly, p.driveRequireCharging, p.driveIncludeWallet)
                }, variant = SubDebtButtonVariant.SECONDARY)
            }
            BackupToggleRow("Wi-Fi only", p.driveWifiOnly) { wifi ->
                onUpdateSchedule(p.driveAutoFrequency, p.driveHour, p.driveMinute, wifi, p.driveRequireCharging, p.driveIncludeWallet)
            }

            if (state.driveRemoteSnapshots.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "Found ${state.driveRemoteSnapshots.size} remote backup(s)",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                state.driveRemoteSnapshots.take(3).forEach { snap ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(snap.fileName, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                            Text(
                                "${snap.byteSize / 1024} KB · rev ${snap.revision}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                            )
                        }
                        SubDebtButton("Restore", { onRestoreSnapshot(snap.snapshotId) }, variant = SubDebtButtonVariant.SECONDARY)
                    }
                }
            }
            SubDebtButton(
                "Disconnect (keeps remote files)",
                onDisconnect,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun FolderBackupCard(
    prefs: BackupAndLockPreferences,
    verifiedRunCount: Int,
    onChooseFolder: () -> Unit,
    onBackUpNow: () -> Unit,
    onUpdateSchedule: (Boolean, Int, Int, Int, Boolean) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val hasFolder = !prefs.folderTreeUri.isNullOrBlank()

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(
                    palette.surface,
                    shape,
                ).border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Folder on this device", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        if (!hasFolder) {
            Text(
                "Choose a dedicated writable folder (e.g. Documents/SubDebt) for daily automatic encrypted backups.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            SubDebtButton("Choose folder", onChooseFolder, modifier = Modifier.fillMaxWidth())
        } else {
            Text(
                "Location: ${prefs.folderDisplayName ?: "Selected folder"} (${prefs.folderProviderLabel ?: "Device storage"})",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
            prefs.folderLastStatus?.let { Text("Status: $it", style = MaterialTheme.typography.labelMedium, color = palette.accent) }
            prefs.folderLastError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = palette.payable) }
            prefs.folderLastWrittenFile?.let {
                Text(
                    "Last file: $it ($verifiedRunCount verified)",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Back up now", onBackUpNow, modifier = Modifier.weight(1f))
                SubDebtButton("Change folder", onChooseFolder, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            }
            BackupToggleRow("Daily automatic backup", prefs.folderDailyEnabled) { en ->
                onUpdateSchedule(en, prefs.folderHour, prefs.folderMinute, prefs.folderRetentionCount, prefs.folderIncludeWallet)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Around ${prefs.folderHour.toString().padStart(2, '0')}:${prefs.folderMinute.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubDebtButton("-1h", {
                        onUpdateSchedule(
                            prefs.folderDailyEnabled,
                            (prefs.folderHour + 23) % 24,
                            prefs.folderMinute,
                            prefs.folderRetentionCount,
                            prefs.folderIncludeWallet,
                        )
                    }, variant = SubDebtButtonVariant.SECONDARY)
                    SubDebtButton("+1h", {
                        onUpdateSchedule(
                            prefs.folderDailyEnabled,
                            (prefs.folderHour + 1) % 24,
                            prefs.folderMinute,
                            prefs.folderRetentionCount,
                            prefs.folderIncludeWallet,
                        )
                    }, variant = SubDebtButtonVariant.SECONDARY)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val retLabel = if (prefs.folderRetentionCount <= 0) "Keep ALL" else "Keep ${prefs.folderRetentionCount} days"
                Text("Retention: $retLabel", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                val nextRet =
                    when (prefs.folderRetentionCount) {
                        7 -> 14
                        14 -> 30
                        30 -> 0
                        else -> 7
                    }
                SubDebtButton("Change", {
                    onUpdateSchedule(prefs.folderDailyEnabled, prefs.folderHour, prefs.folderMinute, nextRet, prefs.folderIncludeWallet)
                }, variant = SubDebtButtonVariant.SECONDARY)
            }
        }
        Text(
            text =
                if (prefs.isRecoveryReady) {
                    "Uses your SDAR v2 public recovery key — recoverable on a new phone with your passphrase."
                } else {
                    "Finish backup setup above before daily automatic backups can run."
                },
            style = MaterialTheme.typography.labelSmall,
            color = if (prefs.isRecoveryReady) palette.textTertiary else palette.payable,
        )
    }
}

@Composable
private fun BackupToggleRow(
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
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
