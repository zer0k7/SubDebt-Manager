package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.security.LockSessionState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

private val AUTO_LOCK_OPTIONS: List<Pair<Int, String>> =
    listOf(
        0 to "Immediate",
        60 to "1 min",
        300 to "5 min",
        900 to "15 min",
    )

@Composable
fun PrivacySettingsSheet(
    isOpen: Boolean,
    lockState: LockSessionState,
    privacyMaskEnabled: Boolean,
    onToggleMask: (Boolean) -> Unit,
    onEnablePin: (String, Int) -> Unit,
    onUpdateTimeout: (Int) -> Unit,
    onDisablePin: () -> Unit,
    onLockNow: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenBackups: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }
    var pendingTimeoutSec by remember(lockState.timeoutSeconds) {
        mutableIntStateOf(lockState.timeoutSeconds)
    }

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
            "Hides amounts on screen only. It does not change how your data is protected.",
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
        Spacer(modifier = Modifier.height(8.dp))
        Text("Auto-lock after leaving app", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AUTO_LOCK_OPTIONS.forEach { (seconds, label) ->
                val selected =
                    if (lockState.isLockEnabled) {
                        lockState.timeoutSeconds == seconds
                    } else {
                        pendingTimeoutSec == seconds
                    }
                val shape = RoundedCornerShape(metrics.radiusSmall)
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                            .clip(shape)
                            .background(if (selected) palette.accentSoft else palette.surfaceSubtle)
                            .border(
                                BorderStroke(1.dp, if (selected) palette.accent else palette.divider),
                                shape,
                            ).clickable {
                                pendingTimeoutSec = seconds
                                if (lockState.isLockEnabled) {
                                    onUpdateTimeout(seconds)
                                }
                            }.padding(horizontal = 4.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) palette.accent else palette.textPrimary,
                        maxLines = 1,
                    )
                }
            }
        }

        if (!lockState.isLockEnabled) {
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtTextField(
                newPin,
                {
                    if (it.length <= 12) {
                        newPin = it
                    }
                },
                "Set 4–12 digit PIN",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            SubDebtTextField(
                confirmPin,
                {
                    if (it.length <= 12) {
                        confirmPin = it
                    }
                },
                "Confirm PIN",
                error = pinErr,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtButton("Enable app lock", {
                if (newPin.length < 4 || newPin != confirmPin) {
                    pinErr = "Enter matching 4–12 digit PINs."
                } else {
                    pinErr = null
                    onEnablePin(newPin, pendingTimeoutSec)
                    newPin = ""
                    confirmPin = ""
                }
            }, modifier = Modifier.fillMaxWidth())
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SubDebtButton("Lock now", onLockNow, modifier = Modifier.weight(1f))
                SubDebtButton(
                    "Disable lock",
                    onDisablePin,
                    variant = SubDebtButtonVariant.DESTRUCTIVE,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Your PIN controls access to the app. Saved cards and documents stay encrypted " +
                "on this device, and portable backups use a separate passphrase of 8+ characters.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = palette.divider)
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton(
                "Protected Wallet",
                onOpenWallet,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                "Backups & restore",
                onOpenBackups,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
