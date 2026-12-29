package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun SubDebtTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    singleLine: Boolean = true,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingText: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val palette = SubDebtThemeDefaults.palette
    val shape = RoundedCornerShape(SubDebtThemeDefaults.metrics.radiusSmall)

    Column(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it, color = palette.textTertiary) } },
            leadingIcon =
                leadingText?.let {
                    {
                        Text(
                            text = it,
                            style = textStyle,
                            color = palette.textSecondary,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                },
            isError = !error.isNullOrBlank(),
            singleLine = singleLine,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation,
            shape = shape,
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surfaceSubtle,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.divider,
                    focusedLabelColor = palette.accent,
                    unfocusedLabelColor = palette.textSecondary,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    errorBorderColor = palette.payable,
                    errorLabelColor = palette.payable,
                    cursorColor = palette.accent,
                ),
            modifier = Modifier.fillMaxWidth(),
        )
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                color = palette.payable,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )
        }
    }
}
