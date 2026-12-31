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
import com.subdebt.nativeapp.data.DomainAutoBackupRun
import com.subdebt.nativeapp.data.DriveAutoFrequency
import com.subdebt.nativeapp.state.BackupCenterState
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RUN_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())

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
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Google Drive (private app storage)",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        if (!connected) {
            Text(
                "Connect your Google account to find earlier backups or run encrypted automatic backups.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            SubDebtButton("Connect Google Drive", onConnectDrive, modifier = Modifier.fillMaxWidth())
        } else {
            Text(
                "Account: ${formatDriveAccountLabel(p.driveAccountEmail)}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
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
            p.driveLastUploadedEpochMs?.let { uploadedMs ->
                Text(
                    "Last saved: ${formatRunTime(uploadedMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.driveNeedsReconnect || state.driveAccessToken == null) {
                    SubDebtButton("Reconnect", onConnectDrive, modifier = Modifier.weight(1f))
                } else {
                    SubDebtButton("Back up now", onBackUpNow, modifier = Modifier.weight(1f))
                }
                SubDebtButton(
                    "Check backups",
                    onRefreshList,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Auto backup: ${p.driveAutoFrequency.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textPrimary,
                )
                val freqEntries = DriveAutoFrequency.entries
                val nextFreq = freqEntries[(p.driveAutoFrequency.ordinal + 1) % freqEntries.size]
                SubDebtButton("Cycle", {
                    onUpdateSchedule(
                        nextFreq,
                        p.driveHour,
                        p.driveMinute,
                        p.driveWifiOnly,
                        p.driveRequireCharging,
                        p.driveIncludeWallet,
                    )
                }, variant = SubDebtButtonVariant.SECONDARY)
            }
            if (p.driveAutoFrequency != DriveAutoFrequency.OFF) {
                ScheduleTimeRow(
                    hour = p.driveHour,
                    minute = p.driveMinute,
                    onTimeChange = { h, m ->
                        onUpdateSchedule(
                            p.driveAutoFrequency,
                            h,
                            m,
                            p.driveWifiOnly,
                            p.driveRequireCharging,
                            p.driveIncludeWallet,
                        )
                    },
                )
            }
            BackupToggleRow("Wi-Fi only", p.driveWifiOnly) { wifi ->
                onUpdateSchedule(
                    p.driveAutoFrequency,
                    p.driveHour,
                    p.driveMinute,
                    wifi,
                    p.driveRequireCharging,
                    p.driveIncludeWallet,
                )
            }

            if (state.driveRemoteSnapshots.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    "Found ${state.driveRemoteSnapshots.size} cloud backup(s)",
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
                            Text(
                                snap.fileName,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                            )
                            Text(
                                "${formatRunTime(snap.uploadedAtEpochMs)} · ${formatByteSize(snap.byteSize)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                            )
                        }
                        SubDebtButton(
                            "Restore",
                            { onRestoreSnapshot(snap.snapshotId) },
                            variant = SubDebtButtonVariant.SECONDARY,
                        )
                    }
                }
            }
            RecentBackupHistorySection(runs = state.driveRuns)
            SubDebtButton(
                "Disconnect (keeps cloud files)",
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
    folderRuns: List<DomainAutoBackupRun>,
    onChooseFolder: () -> Unit,
    onBackUpNow: () -> Unit,
    onUpdateSchedule: (Boolean, Int, Int, Int, Boolean) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val hasFolder = !prefs.folderTreeUri.isNullOrBlank()
    val verifiedRunCount = folderRuns.count { it.status == "succeeded" || it.status == "verified" }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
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
                "Location: ${prefs.folderDisplayName ?: "Selected folder"} " +
                    "(${prefs.folderProviderLabel ?: "Device storage"})",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
            prefs.folderLastStatus?.let {
                Text("Status: $it", style = MaterialTheme.typography.labelMedium, color = palette.accent)
            }
            prefs.folderLastError?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = palette.payable)
            }
            prefs.folderLastWrittenFile?.let {
                Text(
                    "Last file: $it ($verifiedRunCount verified)",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Back up now", onBackUpNow, modifier = Modifier.weight(1f))
                SubDebtButton(
                    "Change folder",
                    onChooseFolder,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
            }
            BackupToggleRow("Daily automatic backup", prefs.folderDailyEnabled) { en ->
                onUpdateSchedule(
                    en,
                    prefs.folderHour,
                    prefs.folderMinute,
                    prefs.folderRetentionCount,
                    prefs.folderIncludeWallet,
                )
            }
            ScheduleTimeRow(
                hour = prefs.folderHour,
                minute = prefs.folderMinute,
                onTimeChange = { h, m ->
                    onUpdateSchedule(
                        prefs.folderDailyEnabled,
                        h,
                        m,
                        prefs.folderRetentionCount,
                        prefs.folderIncludeWallet,
                    )
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val retLabel =
                    if (prefs.folderRetentionCount <= 0) {
                        "Keep all"
                    } else {
                        "Keep ${prefs.folderRetentionCount} days"
                    }
                Text("Retention: $retLabel", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                val nextRet =
                    when (prefs.folderRetentionCount) {
                        7 -> 14
                        14 -> 30
                        30 -> 0
                        else -> 7
                    }
                SubDebtButton("Change", {
                    onUpdateSchedule(
                        prefs.folderDailyEnabled,
                        prefs.folderHour,
                        prefs.folderMinute,
                        nextRet,
                        prefs.folderIncludeWallet,
                    )
                }, variant = SubDebtButtonVariant.SECONDARY)
            }
            RecentBackupHistorySection(runs = folderRuns)
        }
        Text(
            text =
                if (prefs.isRecoveryReady) {
                    "Encrypted backups can be restored on another phone using your passphrase."
                } else {
                    "Finish backup setup above before daily automatic backups can run."
                },
            style = MaterialTheme.typography.labelSmall,
            color = if (prefs.isRecoveryReady) palette.textTertiary else palette.payable,
        )
    }
}

@Composable
private fun ScheduleTimeRow(
    hour: Int,
    minute: Int,
    onTimeChange: (Int, Int) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val formatted = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Preferred time: $formatted", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubDebtButton(
                "-1h",
                { onTimeChange((hour + 23) % 24, minute) },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                "+1h",
                { onTimeChange((hour + 1) % 24, minute) },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                "-15m",
                {
                    val total = (hour * 60 + minute + 1440 - 15) % 1440
                    onTimeChange(total / 60, (total % 60 / 15) * 15)
                },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                "+15m",
                {
                    val total = (hour * 60 + minute + 15) % 1440
                    onTimeChange(total / 60, (total % 60 / 15) * 15)
                },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun RecentBackupHistorySection(runs: List<DomainAutoBackupRun>) {
    if (runs.isEmpty()) return
    val palette = SubDebtThemeDefaults.palette
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Recent runs", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        runs.take(5).forEach { run ->
            val label = friendlyRunStatus(run.status)
            val isFailure = run.status == "failed" || run.status == "interrupted"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatRunTime(run.updatedAtEpochMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textTertiary,
                )
                Text(
                    text = "$label · ${formatByteSize(run.byteSize)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFailure) palette.payable else palette.textSecondary,
                )
            }
        }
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

private fun formatDriveAccountLabel(accountId: String?): String =
    when {
        accountId.isNullOrBlank() -> "Not connected"
        accountId.startsWith("drive-id-") -> "Connected Google account"
        else -> accountId
    }

private fun friendlyRunStatus(status: String): String =
    when (status.lowercase()) {
        "succeeded", "verified" -> "Saved"
        "writing" -> "In progress"
        "interrupted" -> "Interrupted"
        "pruned" -> "Cleaned up"
        "failed" -> "Failed"
        else -> status.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

private fun formatRunTime(epochMs: Long): String =
    runCatching {
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(RUN_TIME_FMT)
    }.getOrDefault("Recent")

private fun formatByteSize(bytes: Long): String =
    when {
        bytes >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }
