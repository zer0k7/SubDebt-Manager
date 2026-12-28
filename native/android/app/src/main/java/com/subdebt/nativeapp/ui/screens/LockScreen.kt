package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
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
import com.subdebt.nativeapp.security.SecureWindowEffect
import com.subdebt.nativeapp.ui.components.SubDebtBrandMark
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun LockScreen(
    lockState: LockSessionState,
    canUseBiometrics: Boolean,
    onUnlockPin: (String) -> Boolean,
    onRequestBiometrics: () -> Unit,
) {
    SecureWindowEffect(enabled = true)
    val palette = SubDebtThemeDefaults.palette
    var pinInput by remember { mutableStateOf("") }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background)
                .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        SubDebtBrandMark(size = 56.dp)
        Spacer(modifier = Modifier.height(16.dp))
        Text("SubDebt is locked", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
        Text(
            "Unlock to view balances, ledger entries, and wallet items.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(20.dp))
        SubDebtTextField(
            value = pinInput,
            onValueChange = { if (it.length <= 12) pinInput = it },
            label = "App PIN",
            error = lockState.errorMessage,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
        )
        Spacer(modifier = Modifier.height(14.dp))
        SubDebtButton(
            text = "Unlock",
            onClick = {
                val ok = onUnlockPin(pinInput)
                if (!ok) pinInput = ""
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (canUseBiometrics) {
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtButton(
                text = "Use biometric / device credential",
                onClick = onRequestBiometrics,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Resetting an app PIN never grants access to encrypted wallet items.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
    }
}
