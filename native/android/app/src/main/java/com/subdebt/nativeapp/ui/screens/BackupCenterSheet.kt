package com.subdebt.nativeapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.backup.ExpoVault
import com.subdebt.nativeapp.data.DriveAutoFrequency
import com.subdebt.nativeapp.state.BackupCenterState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SNAPSHOT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())

@Composable
fun BackupCenterSheet(
    isOpen: Boolean,
    state: BackupCenterState,
    onSetupRecovery: (String, String) -> Unit,
    onRotatePassphrase: (String, String, String) -> Unit,
    onRefreshWalletBundle: () -> Unit,
    onConnectDrive: () -> Unit,
    onDriveBackUpNow: () -> Unit,
    onRefreshDrive: () -> Unit,
    onUpdateDriveSchedule: (DriveAutoFrequency, Int, Int, Boolean, Boolean, Boolean) -> Unit,
    onRestoreDriveSnapshot: (String) -> Unit,
    onDisconnectDrive: () -> Unit,
    onChooseFolder: () -> Unit,
    onFolderBackUpNow: () -> Unit,
    onUpdateFolderSchedule: (Boolean, Int, Int, Int, Boolean) -> Unit,
    onSetIncludeWallet: (Boolean) -> Unit,
    onCreateDeviceSnapshot: () -> Unit,
    onPreparePortable: () -> Unit,
    onConvertLegacySdab: () -> Unit,
    onStageRestoreBytes: (ByteArray) -> Unit,
    onUpdateRestorePassphrase: (String) -> Unit,
    onDecryptRestore: () -> Unit,
    onCommitRestore: (String) -> Unit,
    onClearRestore: () -> Unit,
    onCommitExpo: (Boolean) -> Unit,
    onSnapshotPreview: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val context = LocalContext.current

    val scope = rememberCoroutineScope()
    var importingError by remember { mutableStateOf<String?>(null) }
    var replace by remember { mutableStateOf<Boolean?>(null) }
    val restorePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                onClearRestore()
                replace = null
                importingError = null
                scope.launch {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                                val out = java.io.ByteArrayOutputStream()
                                val buf = ByteArray(32768)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    require(out.size() + n <= ExpoVault.MAX_BYTES)
                                    out.write(buf, 0, n)
                                }
                                out.toByteArray()
                            }
                        }
                    }.onSuccess(
                        onStageRestoreBytes,
                    ).onFailure { importingError = "Could not read backup. Select a readable file up to 64 MB." }
                }
            }
        }

    AdaptiveEditorScaffold(isPrivate = true, onDismissRequest = {
        if (!state.importingExpo) onDismiss()
    }, tabletopHeader = "Backups & restore") {
        Text("Backups & restore", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "One encrypted recovery format across Google Drive, daily folder backups, and manual exports.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        RecoverySetupCard(
            prefs = state.prefs,
            onSetupRecovery = onSetupRecovery,
            onRotatePassphrase = onRotatePassphrase,
            onRefreshWalletBundle = onRefreshWalletBundle,
        )
        Spacer(modifier = Modifier.height(10.dp))

        GoogleDriveBackupCard(
            state = state,
            onConnectDrive = onConnectDrive,
            onBackUpNow = onDriveBackUpNow,
            onRefreshList = onRefreshDrive,
            onUpdateSchedule = onUpdateDriveSchedule,
            onRestoreSnapshot = onRestoreDriveSnapshot,
            onDisconnect = onDisconnectDrive,
        )
        Spacer(modifier = Modifier.height(10.dp))

        FolderBackupCard(
            prefs = state.prefs,
            folderRuns = state.folderRuns,
            onChooseFolder = onChooseFolder,
            onBackUpNow = onFolderBackUpNow,
            onUpdateSchedule = onUpdateFolderSchedule,
        )
        Spacer(modifier = Modifier.height(10.dp))

        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "Manual export & local safety copy",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Include prepared wallet backup",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Switch(state.includeWallet, onSetIncludeWallet)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Export backup", onPreparePortable, modifier = Modifier.weight(1f))
            SubDebtButton(
                "Safety copy",
                onCreateDeviceSnapshot,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "Local safety copies stay on this device only (${state.snapshots.size} saved).",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Restore or import backup", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        SubDebtButton("Choose backup file (.sdbk / .json)", {
            restorePicker.launch(arrayOf("*/*"))
        }, enabled = !state.importingExpo, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())

        state.snapshots
            .filter { it.targetKind == "device" && it.id.startsWith("pre-expo-") }
            .take(5)
            .forEach { snapshot ->
                val labelTime =
                    runCatching {
                        Instant
                            .ofEpochMilli(snapshot.createdAtEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .format(SNAPSHOT_DATE_FMT)
                    }.getOrDefault("Saved copy")
                TextButton(
                    onClick = { onSnapshotPreview(snapshot.id, snapshot.manifestSha256) },
                    enabled = !state.importingExpo,
                ) {
                    Text("Preview pre-import copy · $labelTime")
                }
            }
        if (state.needsRestorePassphrase) {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                state.restorePassphrase,
                onUpdateRestorePassphrase,
                if (state.restoreCandidateFormat == ExpoVault.TYPE) {
                    "Original app backup password"
                } else {
                    "Enter recovery passphrase"
                },
                visualTransformation = PasswordVisualTransformation(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Unlock & preview", onDecryptRestore, modifier = Modifier.weight(1f))
                SubDebtButton(
                    "Cancel",
                    onClearRestore,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(0.7f),
                )
            }
        }

        if (state.legacySdabBytes != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Older device-only backup detected. Convert it to a portable encrypted " +
                    "backup for recovery on another phone.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.payable,
            )
            SubDebtButton(
                "Convert to portable backup",
                onConvertLegacySdab,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        state.restorePreview?.let { prev ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "${prev.peopleCount} people, ${prev.accountsCount} accounts, ${prev.eventsCount} entries, " +
                    "${prev.plansCount} plans, ${prev.receiptsCount} receipts, " +
                        "${prev.walletItemsCount} wallet items. " +
                    "Conflicts: ${prev.conflictCount}.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
            prev.warnings.forEach { w ->
                Text("• $w", style = MaterialTheme.typography.labelSmall, color = palette.payable)
            }
            if (prev.hasFullTables) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubDebtButton("Merge safely", { onCommitRestore("merge") }, modifier = Modifier.weight(1f))
                    SubDebtButton(
                        "Replace all",
                        { onCommitRestore("replace") },
                        variant = SubDebtButtonVariant.DESTRUCTIVE,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SubDebtButton(
                "Cancel restore",
                onClearRestore,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        importingError?.let { Text(it, color = palette.payable) }
        state.legacyPreview?.let { p ->
            Text(
                "Previous app backup ${p.sourceVersion}",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Text(
                "${p.accountsCount} accounts · ${p.passbookCount} passbook movements · " +
                    "${p.expensesCount} expenses · ${p.incomesCount} income records",
                color = palette.textPrimary,
            )
            Text(
                "${p.debtsCount} debts · ${p.creditsCount} credits · ${p.embeddedPaymentsCount} repayments · " +
                    "${p.subscriptionsCount} plans · ${p.walletItemsCount} wallet items · " +
                        "${p.customCategoriesCount} categories",
                color = palette.textSecondary,
            )
            p.warnings.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary) }
            Text(
                "A verified encrypted safety copy is saved first. Wallet and device security are kept.",
                color = palette.textSecondary,
            )
            SubDebtButton(
                "Merge with my ledger",
                { replace = false },
                Modifier.fillMaxWidth(),
                enabled = !state.importingExpo,
            )
            SubDebtButton("Replace ledger…", {
                replace = true
            }, Modifier.fillMaxWidth(), SubDebtButtonVariant.DESTRUCTIVE, enabled = !state.importingExpo)
            SubDebtButton("Cancel", onClearRestore, variant = SubDebtButtonVariant.TEXT, enabled = !state.importingExpo)
            replace?.let { destructive ->
                AlertDialog(
                    onDismissRequest = { replace = null },
                    title = { Text(if (destructive) "Replace the current ledger?" else "Merge this export?") },
                    text = {
                        Text(
                            if (destructive) {
                                "This replaces accounts, spending, plans, people, budgets and history. " +
                                    "Missing sections will be empty."
                            } else {
                                "Keep existing entries. Matching imports are skipped. " +
                                    "Changed records stop the import for review."
                            },
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            replace = null
                            onCommitExpo(destructive)
                        }) { Text(if (destructive) "Replace ledger" else "Merge") }
                    },
                    dismissButton = { TextButton(onClick = { replace = null }) { Text("Cancel") } },
                )
            }
        }
        state.legacyResult?.let { r ->
            Text(
                "Wallet items needing original device keys: ${r.unreadableWalletCount}. " +
                    "Attachments restored: ${r.installedFiles.size}.",
                color = palette.textPrimary,
            )
            r.warnings.forEach { Text(it, color = palette.textSecondary) }
        }
        state.overallStatus?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
        state.errorMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable) }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
