package com.subdebt.nativeapp.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DriveAutoFrequency
import com.subdebt.nativeapp.state.BackupCenterState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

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
    onCommitLegacyMerge: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val context = LocalContext.current

    val restorePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()?.let { onStageRestoreBytes(it) }
            }
        }

    AdaptiveEditorScaffold(onDismissRequest = onDismiss, tabletopHeader = "Backups & restore") {
        Text("Backups & restore", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "One portable SDAR v2 recovery path across Drive, daily folder backups, and manual exports.",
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
            verifiedRunCount = state.folderRuns.count { it.status == "succeeded" || it.status == "verified" },
            onChooseFolder = onChooseFolder,
            onBackUpNow = onFolderBackUpNow,
            onUpdateSchedule = onUpdateFolderSchedule,
        )
        Spacer(modifier = Modifier.height(10.dp))

        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Manual portable export & local safety copy", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Include prepared wallet bundle", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Switch(state.includeWallet, onSetIncludeWallet)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Export SDAR v2", onPreparePortable, modifier = Modifier.weight(1f))
            SubDebtButton(
                "Private snapshot",
                onCreateDeviceSnapshot,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            "Private snapshots stay on this installation only (${state.snapshots.size} recorded).",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Restore or import legacy backup", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
        SubDebtButton("Choose backup file (.sdbk / .json)", {
            restorePicker.launch(arrayOf("*/*"))
        }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())

        if (state.needsRestorePassphrase) {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                state.restorePassphrase,
                onUpdateRestorePassphrase,
                "Enter recovery passphrase",
                visualTransformation = PasswordVisualTransformation(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Unlock & preview", onDecryptRestore, modifier = Modifier.weight(1f))
                SubDebtButton("Cancel", onClearRestore, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(0.7f))
            }
        }

        if (state.legacySdabBytes != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Legacy SDAB file detected (Only on this installation).",
                style = MaterialTheme.typography.labelSmall,
                color = palette.payable,
            )
            SubDebtButton(
                "Convert copy to portable SDAR v2",
                onConvertLegacySdab,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        state.restorePreview?.let { prev ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Schema v${prev.schemaVersion} (rev ${prev.dbRevision}): ${prev.peopleCount} people, ${prev.accountsCount} accounts, ${prev.eventsCount} events, ${prev.plansCount} plans, ${prev.receiptsCount} receipts, ${prev.walletItemsCount} wallet, ${prev.operationsCount} ops. Conflicts: ${prev.conflictCount}.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
            prev.warnings.forEach { w -> Text("• $w", style = MaterialTheme.typography.labelSmall, color = palette.payable) }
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
            SubDebtButton("Cancel restore", onClearRestore, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
        }

        state.legacyPreview?.let { p ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Legacy Expo v${p.sourceVersion}: ${p.accountsCount} accounts, ${p.expensesCount} expenses, ${p.debtsCount} debts, ${p.creditsCount} credits, ${p.subscriptionsCount} plans, ${p.walletItemsCount} wallet.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textPrimary,
            )
            p.warnings.forEach { w -> Text("• $w", style = MaterialTheme.typography.labelSmall, color = palette.payable) }
            SubDebtButton("Merge legacy backup", onCommitLegacyMerge, modifier = Modifier.fillMaxWidth())
        }

        state.overallStatus?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
        state.errorMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable) }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
