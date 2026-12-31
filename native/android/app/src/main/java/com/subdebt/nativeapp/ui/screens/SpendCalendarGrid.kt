package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainDailySeriesPoint
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun SpendCalendarGrid(
    monthKey: String,
    selectedDate: String,
    currency: String,
    dailySeries: List<DomainDailySeriesPoint>,
    weekStartsMonday: Boolean = true,
    onShiftMonth: (Long) -> Unit,
    onSelectDate: (String) -> Unit,
    onJumpToday: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val ym = runCatching { YearMonth.parse(monthKey) }.getOrElse { YearMonth.now() }
    val peak = (dailySeries.maxOfOrNull { it.netSpentMinor } ?: 0L).coerceAtLeast(1L)

    fun heat(amount: Long) =
        when {
            amount < 0 ->
                androidx.compose.ui.graphics
                    .lerp(palette.surface, palette.receivable, 0.16f)
            amount == 0L -> palette.surface
            else ->
                androidx.compose.ui.graphics.lerp(
                    palette.surface,
                    palette.payable,
                    0.08f + 0.32f * kotlin.math.sqrt(amount.toFloat() / peak),
                )
        }
    val seriesByDate = dailySeries.associateBy { it.date }
    val fontScale = LocalDensity.current.fontScale

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SubDebtButton("Prev", { onShiftMonth(-1) }, variant = SubDebtButtonVariant.SECONDARY)
            Text(
                text = "${ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${ym.year}",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton("Next", { onShiftMonth(1) }, variant = SubDebtButtonVariant.SECONDARY)
        }
        SubDebtButton("Jump to Today", onJumpToday, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val gridWidth = maxWidth
            val useGrid = gridWidth >= 248.dp && fontScale <= 1.4f
            if (!useGrid) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dailySeries.isEmpty()) {
                        Text("No expenses recorded this month.", style = MaterialTheme.typography.bodyMedium, color = palette.textTertiary)
                    } else {
                        dailySeries.reversed().forEach { pt ->
                            val shape = RoundedCornerShape(metrics.radiusMedium)
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = metrics.minTouchTarget)
                                        .background(heat(pt.netSpentMinor), shape)
                                        .border(BorderStroke(1.dp, if (pt.date == selectedDate) palette.accent else palette.divider), shape)
                                        .clickable { onSelectDate(pt.date) }
                                        .padding(metrics.cardPadding),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    DisplayFormatters.formatIsoDate(pt.date),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = DisplayFormatters.formatMinorDisplay(kotlin.math.abs(pt.netSpentMinor), currency),
                                    style = SubDebtType.rowAmount,
                                    color = if (pt.netSpentMinor < 0) palette.receivable else palette.payable,
                                )
                            }
                        }
                    }
                }
            } else {
                val labels = if (weekStartsMonday) listOf("M", "T", "W", "T", "F", "S", "S") else listOf("S", "M", "T", "W", "T", "F", "S")
                val firstDayDow = ym.atDay(1).dayOfWeek.value
                val leadingBlanks = if (weekStartsMonday) firstDayDow - 1 else firstDayDow % 7
                val totalDays = ym.lengthOfMonth()
                val cells = List(leadingBlanks) { null } + (1..totalDays).toList()
                val rows = cells.chunked(7)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        labels.forEach { lbl ->
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textTertiary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    rows.forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 0 until 7) {
                                val day = week.getOrNull(i)
                                if (day == null) {
                                    Spacer(modifier = Modifier.weight(1f).height(48.dp))
                                } else {
                                    val iso = ym.atDay(day).toString()
                                    val pt = seriesByDate[iso]
                                    val isSel = iso == selectedDate
                                    val shape = RoundedCornerShape(10.dp)
                                    val spokenAmt =
                                        pt?.let { DisplayFormatters.formatMinorDisplay(kotlin.math.abs(it.netSpentMinor), currency) }
                                            ?: "No expenses"
                                    Box(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(shape)
                                                .background(heat(pt?.netSpentMinor ?: 0L), shape)
                                                .border(BorderStroke(1.dp, if (isSel) palette.accent else palette.divider), shape)
                                                .clickable { onSelectDate(iso) }
                                                .semantics { contentDescription = "$iso, $spokenAmt" }
                                                .padding(2.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                day.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.textPrimary,
                                                maxLines = 1,
                                            )
                                            if (pt != null && gridWidth >= 360.dp && fontScale <= 1.1f && currency == "INR") {
                                                val short =
                                                    if (kotlin.math.abs(pt.netSpentMinor) >=
                                                        100_000L
                                                    ) {
                                                        "${kotlin.math.abs(pt.netSpentMinor) / 100_000L}k"
                                                    } else {
                                                        "${kotlin.math.abs(pt.netSpentMinor) / 100L}"
                                                    }
                                                Text(
                                                    text = if (pt.netSpentMinor < 0) "+$short" else "₹$short",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (pt.netSpentMinor < 0) palette.receivable else palette.payable,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Clip,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
