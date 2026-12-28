package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.security.LockSessionState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun PrivacySettingsSheet(
    isOpen: Boolean,
    lockState: LockSessionState,
    privacyMaskEnabled: Boolean,
    onToggleMask: (Boolean) -> Unit,
    onEnablePin: (String, Int) -> Unit,
    onDisablePin: () -> Unit,
    onLockNow: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenBackups: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }

    AdaptiveEditorScaffold(onDismissRequest = onDismiss, tabletopHeader = "Privacy & security") {
        Text("Privacy & security", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Hide balances on screen", style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            Switch(privacyMaskEnabled, onToggleMask)
        }
        Text(
            "Visual mask only. Does not encrypt the SQLite database.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "App access lock: ${if (lockState.isLockEnabled) "Enabled" else "Off"}",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary,
        )
        if (!lockState.isLockEnabled) {
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                newPin,
                {
                    if (it.length <=
                        12
                    ) {
                        newPin = it
                    }
                },
                "Set 4–12 digit PIN",
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                    ),
                visualTransformation = PasswordVisualTransformation(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                confirmPin,
                {
                    if (it.length <=
                        12
                    ) {
                        confirmPin = it
                    }
                },
                "Confirm PIN",
                error = pinErr,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                    ),
                visualTransformation = PasswordVisualTransformation(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtButton("Enable app lock", {
                if (newPin.length < 4 || newPin != confirmPin) {
                    pinErr = "Enter matching 4–12 digit PINs."
                } else {
                    pinErr = null
                    onEnablePin(newPin, 0)
                    newPin = ""
                    confirmPin = ""
                }
            }, modifier = Modifier.fillMaxWidth())
        } else {
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Lock now", onLockNow, modifier = Modifier.weight(1f))
                SubDebtButton("Disable lock", onDisablePin, variant = SubDebtButtonVariant.DESTRUCTIVE, modifier = Modifier.weight(1f))
            }
        }
        Text(
            "Short PINs protect app access only. Wallet uses Android Keystore AES-256-GCM; portable archives require an 8+ character passphrase.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Protected Wallet", onOpenWallet, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
            SubDebtButton("Backups & restore", onOpenBackups, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
