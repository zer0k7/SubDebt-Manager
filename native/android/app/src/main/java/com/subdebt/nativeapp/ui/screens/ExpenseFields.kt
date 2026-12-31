package com.subdebt.nativeapp.ui.screens

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.export.ReceiptStorageHelper
import com.subdebt.nativeapp.state.MoneyEventFormState
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

private typealias ChangeExpense = ((MoneyEventFormState) -> MoneyEventFormState) -> Unit

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpenseSource(
    form: MoneyEventFormState,
    onChange: ChangeExpense,
    source: String?,
    choose: () -> Unit,
) {
    SubDebtTextField(form.merchant, { v -> onChange { it.copy(merchant = v) } }, "Merchant or title")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(form.unlinked && form.accountId.isEmpty(), {
            onChange { it.copy(unlinked = true, accountId = "", paymentMethod = null) }
        }, { Text("Unlinked cash") })
        FilterChip(!form.unlinked, choose, { Text("Bank, cash or wallet") })
    }
    val hint =
        when {
            form.unlinked && form.accountId.isNotEmpty() -> "Historical source · ${source ?: "Archived account"}. No new deduction."
            form.unlinked -> "Record spending without changing any account balance."
            else -> "Deduct once from this account. No payment will be sent."
        }
    Text(hint, color = SubDebtThemeDefaults.palette.textSecondary)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExpenseOptions(
    form: MoneyEventFormState,
    categories: List<String>,
    onChange: ChangeExpense,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    val result = withContext(Dispatchers.IO) { ReceiptStorageHelper.copyFromPickerUri(context, uri, "Receipt") }
                    result
                        .onSuccess { receipt -> onChange { it.copy(receipt = receipt) } }
                        .onFailure {
                            Toast
                                .makeText(
                                    context,
                                    "Could not attach image. Choose a file up to 10 MB.",
                                    Toast.LENGTH_SHORT,
                                ).show()
                        }
                }
            }
        }
    Text("Payment method (optional)", color = SubDebtThemeDefaults.palette.textSecondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Cash", "UPI", "Debit card", "Other").forEach { method ->
            FilterChip(form.paymentMethod == method, {
                onChange {
                    it.copy(
                        paymentMethod =
                            if (it.paymentMethod ==
                                method
                            ) {
                                null
                            } else {
                                method
                            },
                    )
                }
            }, { Text(method) })
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        TextButton(onClick = {
            val time = form.localTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: LocalTime.now()
            TimePickerDialog(context, { _, hour, minute ->
                onChange {
                    it.copy(localTime = LocalTime.of(hour, minute).toString())
                }
            }, time.hour, time.minute, true).show()
        }) { Text(form.localTime ?: "Add time") }
        if (form.localTime != null) TextButton(onClick = { onChange { it.copy(localTime = null) } }) { Text("Clear time") }
        TextButton(enabled = !form.isSubmitting, onClick = {
            val receipt = form.receipt
            if (receipt == null) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } else {
                ReceiptStorageHelper.deleteFile(context, receipt.relativePath)
                onChange { it.copy(receipt = null) }
            }
        }) { Text(if (form.receipt == null) "Add receipt" else "Remove receipt") }
    }
    if (categories.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { name -> FilterChip(form.category == name, { onChange { it.copy(category = name) } }, { Text(name) }) }
        }
    }
}
