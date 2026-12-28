package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.state.NewPersonFormState
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun NewPersonSheet(
    form: NewPersonFormState,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!form.isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(form.isOpen) {
        runCatching { focusRequester.requestFocus() }
    }

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text(
            text = "New person",
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Duplicate names stay separate with unique ledger IDs.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        Spacer(modifier = Modifier.height(16.dp))
        SubDebtTextField(
            value = form.name,
            onValueChange = onNameChange,
            label = "Name",
            placeholder = "Full name or nickname",
            error = form.errorMessage,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.focusRequester(focusRequester),
        )
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtTextField(
            value = form.phone,
            onValueChange = onPhoneChange,
            label = "Phone (optional)",
            placeholder = "Kept on this device only",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubDebtButton(
                text = "Cancel",
                onClick = onDismiss,
                variant = SubDebtButtonVariant.SECONDARY,
                enabled = !form.isSubmitting,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                text = "Add person",
                onClick = onSubmit,
                loading = form.isSubmitting,
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}
