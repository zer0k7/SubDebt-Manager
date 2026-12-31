package com.subdebt.nativeapp.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.components.BottomSheetScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun ReminderComposerSheet(
    isOpen: Boolean,
    draftText: String,
    onDraftChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!isOpen) return
    val palette = SubDebtThemeDefaults.palette
    val context = LocalContext.current

    BottomSheetScaffold(onDismissRequest = onDismiss) {
        Text("Compose payment reminder", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Nothing is sent automatically. Sharing opens Android's share chooser only when you tap Share.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtTextField(draftText, onDraftChange, "Reminder message", singleLine = false)
        Spacer(modifier = Modifier.height(12.dp))
        SubDebtButton(
            text = "Share reminder",
            onClick = {
                val send =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, draftText)
                    }
                runCatching {
                    context.startActivity(Intent.createChooser(send, "Share payment reminder"))
                }
            },
            enabled = draftText.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
