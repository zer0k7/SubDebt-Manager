package com.subdebt.nativeapp.ui.screens

import android.app.DatePickerDialog
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.LocalDate

@Composable
internal fun EntryDateField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = SubDebtThemeDefaults.palette
    var expanded by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    GroupedSection(
        modifier.clickable {
            focus.clearFocus()
            expanded = true
        },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.DateRange, contentDescription = null, tint = palette.accent)
            Column {
                Text("Date", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                Text(DisplayFormatters.formatIsoDate(value), style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
            }
        }
    }
    if (expanded) {
        DisposableEffect(context, value) {
            val date = runCatching { LocalDate.parse(value) }.getOrElse { LocalDate.now() }
            val picker =
                DatePickerDialog(context, { _, year, month, day ->
                    onChange(LocalDate.of(year, month + 1, day).toString())
                    expanded = false
                }, date.year, date.monthValue - 1, date.dayOfMonth)
            picker.setOnDismissListener { expanded = false }
            picker.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            picker.show()
            onDispose {
                picker.setOnDismissListener(null)
                picker.dismiss()
            }
        }
    }
}
