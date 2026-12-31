package com.subdebt.nativeapp.ui.screens

import android.app.DatePickerDialog
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.LocalDate

@Composable
internal fun EntryDueDateField(
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Due date",
) {
    val context = LocalContext.current
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    var expanded by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    GroupedSection(
        modifier =
            modifier.clickable {
                focus.clearFocus()
                expanded = true
            },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = metrics.minTouchTarget)
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = if (value.isNotBlank()) 0.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Event,
                contentDescription = null,
                tint = if (value.isNotBlank()) palette.accent else palette.textTertiary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                Text(
                    text = if (value.isNotBlank()) DisplayFormatters.formatIsoDate(value) else "Optional",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (value.isNotBlank()) palette.textPrimary else palette.textTertiary,
                )
            }
            if (value.isNotBlank()) {
                IconButton(
                    onClick = { onChange("") },
                    modifier =
                        Modifier.defaultMinSize(
                            minWidth = metrics.minTouchTarget,
                            minHeight = metrics.minTouchTarget,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear due date",
                        tint = palette.textSecondary,
                    )
                }
            }
        }
    }

    if (expanded) {
        DisposableEffect(context, value) {
            val date = runCatching { LocalDate.parse(value) }.getOrElse { LocalDate.now() }
            val picker =
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        onChange(LocalDate.of(year, month + 1, day).toString())
                        expanded = false
                    },
                    date.year,
                    date.monthValue - 1,
                    date.dayOfMonth,
                )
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
