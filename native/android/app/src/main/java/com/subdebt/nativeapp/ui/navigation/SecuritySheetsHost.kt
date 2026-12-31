package com.subdebt.nativeapp.ui.navigation

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.subdebt.nativeapp.backup.BackupSchedulePolicy
import com.subdebt.nativeapp.backup.BackupScheduler
import com.subdebt.nativeapp.backup.DailyFolderBackupWorker
import com.subdebt.nativeapp.backup.PortableBackupWriter
import com.subdebt.nativeapp.cloud.DriveAuthOutcome
import com.subdebt.nativeapp.cloud.GoogleDriveAuthHelper
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.state.AppShellViewModel
import com.subdebt.nativeapp.ui.screens.BackupCenterSheet
import com.subdebt.nativeapp.ui.screens.PrivacySettingsSheet
import com.subdebt.nativeapp.ui.screens.ReminderComposerSheet
import com.subdebt.nativeapp.ui.screens.WalletSheet
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SecuritySheetsHost(
    viewModel: AppShellViewModel,
    preferences: AppPreferences,
) {
    val sec = viewModel.security ?: return
    val secState by sec.state.collectAsStateWithLifecycle()
    val backupState by sec.backup.state.collectAsStateWithLifecycle()
    val lockState by sec.lockManager.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val receiptsDir = remember(context) { File(context.noBackupFilesDir, "receipts") }
    val walletMediaDir = remember(context) { File(context.noBackupFilesDir, "wallet_media") }
    val localSnapshotsDir = remember(context) { File(context.noBackupFilesDir, "local_snapshots") }
    val walletBundleFile =
        remember(context) {
            File(context.noBackupFilesDir, PortableBackupWriter.WALLET_BUNDLE_FILE_NAME)
        }

    val archiveSaveLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri ->
            val bytes = backupState.pendingPortableBytes ?: return@rememberLauncherForActivityResult
            if (uri != null) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } }
            }
            sec.backup.consumePendingPortableBytes()
        }

    val folderTreeLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                val persisted =
                    runCatching {
                        context.contentResolver.takePersistableUriPermission(uri, DailyFolderBackupWorker.WRITE_FLAGS)
                    }
                if (persisted.isFailure) {
                    sec.backup.onFolderSelectionFailed(
                        "Could not keep ongoing access to that folder. Choose a folder on device storage instead.",
                    )
                    return@rememberLauncherForActivityResult
                }
                val doc = DocumentFile.fromTreeUri(context, uri)
                if (doc == null || !doc.exists() || !doc.canWrite()) {
                    sec.backup.onFolderSelectionFailed(
                        "The selected folder cannot be written to. Choose another writable folder.",
                    )
                    return@rememberLauncherForActivityResult
                }
                val displayName = doc.name?.takeIf { it.isNotBlank() } ?: "SubDebt backup folder"
                val provider = BackupSchedulePolicy.friendlyProviderLabel(uri.authority)
                sec.backup.onFolderSelected(uri.toString(), displayName, provider) { updated ->
                    BackupScheduler.scheduleDailyFolder(context, updated)
                }
            }
        }

    val completeDriveAuth: (String) -> Unit = { token ->
        scope.launch {
            val info = GoogleDriveAuthHelper.fetchAccountInfo(token)
            val resolvedId = info?.stableIdentifier()
            sec.backup.onDriveAuthorized(token, resolvedId) { updated ->
                BackupScheduler.scheduleDriveAuto(context, updated)
            }
        }
    }

    val driveAuthLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                when (val outcome = GoogleDriveAuthHelper.parseAuthorizationResult(context, result.data)) {
                    is DriveAuthOutcome.Authorized -> completeDriveAuth(outcome.accessToken)
                    is DriveAuthOutcome.Failed -> sec.backup.onDisconnectDriveError(outcome.message)
                    else -> Unit
                }
            }
        }

    val launchDriveConnect: () -> Unit = {
        scope.launch {
            when (val outcome = GoogleDriveAuthHelper.authorizeAppData(context)) {
                is DriveAuthOutcome.Authorized -> completeDriveAuth(outcome.accessToken)
                is DriveAuthOutcome.ResolutionRequired ->
                    driveAuthLauncher.launch(
                        IntentSenderRequest.Builder(outcome.pendingIntent).build(),
                    )
                is DriveAuthOutcome.Failed -> sec.backup.onDisconnectDriveError(outcome.message)
            }
        }
    }

    LaunchedEffect(backupState.pendingPortableBytes) {
        if (backupState.pendingPortableBytes != null) {
            archiveSaveLauncher.launch(backupState.pendingPortableName)
        }
    }

    PrivacySettingsSheet(
        isOpen = secState.showPrivacySheet,
        lockState = lockState,
        privacyMaskEnabled = preferences.privacyMaskEnabled,
        onToggleMask = viewModel::updatePrivacyMask,
        onEnablePin = { pin, timeout -> sec.enablePinLock(pin, timeout) },
        onUpdateTimeout = sec::updateLockTimeout,
        onDisablePin = sec::disablePinLock,
        onLockNow = {
            sec.setPrivacySheetOpen(false)
            sec.lockManager.lockNow()
        },
        onOpenWallet = {
            sec.setPrivacySheetOpen(false)
            sec.setWalletSheetOpen(true)
        },
        onOpenBackups = {
            sec.setPrivacySheetOpen(false)
            sec.setBackupSheetOpen(true)
        },
        onDismiss = { sec.setPrivacySheetOpen(false) },
    )

    WalletSheet(
        state = secState,
        onSearchChange = { sec.refreshWallet(it) },
        onToggleShowArchived = sec::setShowArchivedWallet,
        onAddCard = sec::addWalletCard,
        onUpdateCard = sec::updateWalletItem,
        onSetArchived = sec::setWalletArchived,
        onAttachMedia = sec::attachWalletMedia,
        onReveal = sec::revealWalletItem,
        onHideReveal = sec::clearReveals,
        onDelete = { id -> sec.deleteWalletItem(id, walletMediaDir) },
        onDismiss = { sec.setWalletSheetOpen(false) },
    )

    BackupCenterSheet(
        isOpen = secState.showBackupSheet,
        state = backupState,
        onSetupRecovery = sec.backup::setupRecoveryPassphrase,
        onRotatePassphrase = sec.backup::rotateRecoveryPassphrase,
        onRefreshWalletBundle = { sec.refreshPortableWalletBundle(walletMediaDir, walletBundleFile) },
        onConnectDrive = launchDriveConnect,
        onDriveBackUpNow = { BackupScheduler.runDriveBackupNow(context, backupState.prefs) },
        onRefreshDrive = { sec.backup.refreshDriveRemoteList() },
        onUpdateDriveSchedule = { freq, h, m, wifi, chg, wal ->
            sec.backup.updateDriveSchedule(freq, h, m, wifi, chg, wal) { updated ->
                BackupScheduler.scheduleDriveAuto(context, updated)
            }
        },
        onRestoreDriveSnapshot = sec.backup::downloadDriveSnapshotForRestore,
        onDisconnectDrive = { sec.backup.disconnectDrive { BackupScheduler.cancelDriveWork(context) } },
        onChooseFolder = { folderTreeLauncher.launch(null) },
        onFolderBackUpNow = { BackupScheduler.runFolderBackupNow(context, backupState.prefs) },
        onUpdateFolderSchedule = { en, h, m, ret, wal ->
            sec.backup.updateFolderSchedule(en, h, m, ret, wal) { updated ->
                BackupScheduler.scheduleDailyFolder(context, updated)
            }
        },
        onSetIncludeWallet = sec.backup::setIncludeWallet,
        onCreateDeviceSnapshot = { sec.backup.createDeviceSnapshot(localSnapshotsDir) },
        onPreparePortable = { sec.backup.preparePortableEncryptedBackup(receiptsDir, walletBundleFile) },
        onConvertLegacySdab = sec.backup::convertLegacySdabToPortable,
        onStageRestoreBytes = sec.backup::stageRestoreArchiveBytes,
        onUpdateRestorePassphrase = sec.backup::updateRestorePassphrase,
        onDecryptRestore = sec.backup::decryptAndPreviewPortable,
        onCommitRestore = { mode ->
            sec.backup.commitPortableRestore(mode, receiptsDir, walletMediaDir, localSnapshotsDir)
        },
        onClearRestore = sec.backup::clearRestoreDraft,
        onSnapshotPreview = {
            id,
            sha,
            ->
            sec.backup.clearRestoreDraft()
            sec.backup.restoreLocalSnapshotForPreview(id, sha, localSnapshotsDir)
        },
        onCommitExpo = { replace -> sec.backup.commitExpo(replace, localSnapshotsDir, receiptsDir, walletMediaDir) },
        onDismiss = { sec.setBackupSheetOpen(false) },
    )

    ReminderComposerSheet(
        isOpen = secState.showReminderComposer,
        draftText = secState.composerDraftText,
        onDraftChange = sec::updateComposerDraft,
        onDismiss = sec::closeReminderComposer,
    )
}
