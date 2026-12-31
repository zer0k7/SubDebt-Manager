package com.subdebt.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainReceiptAttachment
import com.subdebt.nativeapp.export.ReceiptStorageHelper
import com.subdebt.nativeapp.state.EventDetailSheetState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun EventDetailSheet(
    state: EventDetailSheetState,
    attachments: List<DomainReceiptAttachment>,
    onAttachReceipt: (String, String, String, Long, String) -> Unit,
    onRemoveReceipt: (String, String) -> Unit,
    onRefund: () -> Unit,
    onReasonChange: (String) -> Unit,
    onRequestConfirmReverse: (Boolean) -> Unit,
    onConfirmReverse: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: (com.subdebt.nativeapp.data.DomainFinancialEvent) -> Unit,
) {
    val ev = state.event
    if (!state.isOpen || ev == null) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val ioScope = rememberCoroutineScope()
    var receiptError by remember(ev.id) { mutableStateOf<String?>(null) }

    val attachUri: (Uri) -> Unit = { uri ->
        receiptError = null
        ioScope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    ReceiptStorageHelper.copyFromPickerUri(context.applicationContext, uri, "Receipt_${ev.effectiveDate}")
                }
            result
                .onSuccess { stored ->
                    onAttachReceipt(ev.id, stored.relativePath, stored.mimeType, stored.byteSize, stored.displayName)
                }.onFailure { err ->
                    receiptError = err.message ?: "Could not attach receipt."
                }
        }
    }

    val photoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) attachUri(uri)
        }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) attachUri(uri)
        }

    if (state.showConfirmReverse) {
        AlertDialog(
            containerColor = palette.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(SubDebtThemeDefaults.metrics.radiusLarge),
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
            onDismissRequest = { onRequestConfirmReverse(false) },
            title = { Text("Reverse entry?") },
            text = { Text("This preserves the original row in history and reverses its effect on balances and budgets.") },
            confirmButton = { TextButton(onClick = onConfirmReverse) { Text("Reverse", color = palette.payable) } },
            dismissButton = { TextButton(onClick = { onRequestConfirmReverse(false) }) { Text("Cancel") } },
        )
        return
    }

    AdaptiveEditorScaffold(
        onDismissRequest = onDismiss,
        tabletopHeader = "${ev.kind.label} · ${DisplayFormatters.formatMinorDisplay(ev.grossAmountMinor, ev.currency)}",
    ) {
        Text(ev.kind.label, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "${DisplayFormatters.formatMinorDisplay(
                ev.grossAmountMinor,
                ev.currency,
            )} · ${DisplayFormatters.formatIsoDate(ev.effectiveDate)}",
            style = SubDebtType.summaryAmount,
            color = palette.textPrimary,
        )
        Text("Self-recorded offline entry. Not bank-verified.", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
        ev.merchant?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary) }
        if (ev.kind == com.subdebt.nativeapp.data.DomainEventKind.EXPENSE) {
            val source =
                when {
                    ev.accountDeltaMinor != null -> ev.primaryAccountName
                    ev.primaryAccountName != null -> "${ev.primaryAccountName} (historical, no deduction)"
                    else -> "Unlinked"
                }
            Text(listOfNotNull(source, ev.paymentMethod, ev.localTime, ev.category).joinToString(" · "), color = palette.textSecondary)
            if (!ev.isReversed && ev.refundedMinor == 0L && ev.splits.size <= 2) {
                TextButton(onClick = { onEdit(ev) }, enabled = !state.isSubmitting) { Text("Edit expense") }
            }
        }
        ev.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary) }

        if (ev.participants.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(
                            palette.surface,
                            RoundedCornerShape(metrics.radiusSmall),
                        ).border(BorderStroke(1.dp, palette.divider), RoundedCornerShape(metrics.radiusSmall))
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Shared participants", style = MaterialTheme.typography.labelLarge, color = palette.textPrimary)
                ev.participants.forEach { p ->
                    Text(
                        "${p.personName}: ${DisplayFormatters.formatMinorDisplay(p.amountMinor, ev.currency)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Receipts (${attachments.size})", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
        attachments.forEach { att ->
            val exists = ReceiptStorageHelper.resolveFile(context, att.relativePath) != null
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (exists) "${att.displayName} (${att.byteSize / 1024} KB)" else "${att.displayName} (file missing)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (exists) palette.textPrimary else palette.payable,
                    modifier = Modifier.weight(1f),
                )
                if (exists) TextButton(onClick = { ReceiptStorageHelper.share(context, att.relativePath, att.mimeType) }) { Text("Share") }
                TextButton(onClick = {
                    onRemoveReceipt(att.id, ev.id)
                }) { Text("Remove", color = palette.payable) }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton(
                text = "Pick photo",
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                text = "Attach file",
                onClick = { picker.launch(arrayOf("image/*", "application/pdf")) },
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton(
            text = "Share summary",
            onClick = {
                val summary =
                    "SubDebt record (self-recorded): ${ev.kind.label} ${DisplayFormatters.formatMinorDisplay(
                        ev.grossAmountMinor,
                        ev.currency,
                    )} on ${ev.effectiveDate}"
                val send =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, summary)
                    }
                context.startActivity(Intent.createChooser(send, "Share receipt summary"))
            },
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
        receiptError?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(msg, style = MaterialTheme.typography.bodySmall, color = palette.payable)
        }

        state.errorMessage?.takeIf { it.isNotBlank() }?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.payable)
        }
        if (!ev.isReversed && ev.refundableMinor > 0L) {
            Spacer(modifier = Modifier.height(12.dp))
            SubDebtButton(
                "Record refund (up to ${DisplayFormatters.formatMinorDisplay(ev.refundableMinor, ev.currency)})",
                onRefund,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!ev.isReversed) {
            Spacer(modifier = Modifier.height(10.dp))
            SubDebtTextField(state.reverseReason, onReasonChange, "Reversal reason (optional)")
            Spacer(modifier = Modifier.height(8.dp))
            SubDebtButton("Reverse entry", {
                onRequestConfirmReverse(true)
            }, variant = SubDebtButtonVariant.DESTRUCTIVE, loading = state.isSubmitting, modifier = Modifier.fillMaxWidth())
        }
        Spacer(modifier = Modifier.height(10.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
