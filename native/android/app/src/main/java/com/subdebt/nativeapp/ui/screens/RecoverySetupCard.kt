package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.BackupAndLockPreferences
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
internal fun RecoverySetupCard(
    prefs: BackupAndLockPreferences,
    onSetupRecovery: (String, String) -> Unit,
    onRotatePassphrase: (String, String, String) -> Unit,
    onRefreshWalletBundle: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    var showChange by remember { mutableStateOf(false) }
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, if (prefs.isRecoveryReady) palette.divider else palette.payable), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!prefs.isRecoveryReady) {
            Text("Finish backup setup", style = MaterialTheme.typography.titleMedium, color = palette.payable)
            Text(
                "Set a recovery passphrase once so automatic Drive and folder backups can be restored " +
                    "on a new phone. SubDebt never stores this passphrase. If lost, backups cannot be unlocked.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            SubDebtTextField(
                newPass,
                { newPass = it },
                "Recovery passphrase (8+ chars)",
                visualTransformation = PasswordVisualTransformation(),
            )
            SubDebtTextField(
                confirmPass,
                { confirmPass = it },
                "Confirm passphrase",
                visualTransformation = PasswordVisualTransformation(),
            )
            SubDebtButton("Save recovery key", {
                onSetupRecovery(newPass, confirmPass)
                newPass = ""
                confirmPass = ""
            }, modifier = Modifier.fillMaxWidth())
        } else {
            Text("Recoverable on another phone", style = MaterialTheme.typography.titleMedium, color = palette.accent)
            Text(
                "Encrypted backups are locked for your passphrase only. Your passphrase is never saved on this device.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
            val walletStatus =
                when {
                    prefs.walletBundleUpdatedEpochMs == null -> "Wallet backup copy not prepared yet"
                    prefs.isWalletBundleStale -> "Unlock to refresh wallet backup copy"
                    else -> "Wallet backup ready (${prefs.walletBundleItemCount} item(s))"
                }
            Text(
                walletStatus,
                style = MaterialTheme.typography.labelSmall,
                color = if (prefs.isWalletBundleStale) palette.payable else palette.textTertiary,
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton(
                    "Refresh wallet copy",
                    onRefreshWalletBundle,
                    variant = SubDebtButtonVariant.SECONDARY,
                    modifier = Modifier.weight(1f),
                )
                SubDebtButton(if (showChange) "Hide" else "Change passphrase", {
                    showChange = !showChange
                }, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            }
            if (showChange) {
                SubDebtTextField(
                    oldPass,
                    { oldPass = it },
                    "Current passphrase",
                    visualTransformation = PasswordVisualTransformation(),
                )
                SubDebtTextField(
                    newPass,
                    { newPass = it },
                    "New passphrase (8+ chars)",
                    visualTransformation = PasswordVisualTransformation(),
                )
                SubDebtTextField(
                    confirmPass,
                    { confirmPass = it },
                    "Confirm new passphrase",
                    visualTransformation = PasswordVisualTransformation(),
                )
                SubDebtButton("Update passphrase", {
                    onRotatePassphrase(oldPass, newPass, confirmPass)
                    oldPass = ""
                    newPass = ""
                    confirmPass = ""
                    showChange = false
                }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
