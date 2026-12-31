package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.ActivityFilter
import com.subdebt.nativeapp.data.DomainAccountSummary
import com.subdebt.nativeapp.data.DomainReportSnapshot
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpendPeriodControls(
    day: String,
    report: DomainReportSnapshot?,
    onRange: (String, String) -> Unit,
) {
    val date = LocalDate.parse(day.ifBlank { LocalDate.now().toString() })
    val monday = date.minusDays(date.dayOfWeek.value - 1L)
    val periods =
        listOf(
            Triple("Week", monday, monday.plusDays(6)),
            Triple("Month", date.withDayOfMonth(1), date.withDayOfMonth(date.lengthOfMonth())),
            Triple("Year", date.withDayOfYear(1), date.withDayOfYear(date.lengthOfYear())),
        )
    var custom by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableStateOf(date.withDayOfMonth(1).toString()) }
    var to by rememberSaveable { mutableStateOf(date.toString()) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        periods.forEach { (name, start, end) ->
            FilterChip(!custom && start.toString() == report?.dateFrom && end.toString() == report?.dateTo, {
                custom = false
                onRange(start.toString(), end.toString())
            }, { Text(name) })
        }
        FilterChip(custom, { custom = !custom }, { Text("Custom") })
    }
    if (custom) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EntryDateField(from, { from = it }, Modifier.weight(1f))
            EntryDateField(to, { to = it }, Modifier.weight(1f))
        }
        TextButton(
            onClick = { onRange(from, to) },
            enabled = from <= to,
        ) { Text(if (from <= to) "Apply dates" else "End must follow start") }
    }
    if (report != null && report.categories.isNotEmpty()) {
        val total = DisplayFormatters.formatMinorDisplay(report.netSpentMinor, report.currency)
        val peak = report.dailySeries.maxByOrNull { it.netSpentMinor }?.takeIf { it.netSpentMinor > 0 }
        Text("Net spending · $total", color = SubDebtThemeDefaults.palette.textPrimary)
        if (peak !=
            null
        ) {
            Text(
                "Highest day · ${peak.date} · ${DisplayFormatters.formatMinorDisplay(peak.netSpentMinor,report.currency)}",
                color = SubDebtThemeDefaults.palette.textSecondary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CombinedFilters(
    filter: ActivityFilter,
    accounts: List<DomainAccountSummary>,
    change: ((ActivityFilter) -> ActivityFilter) -> Unit,
    reset: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row {
        TextButton(onClick = { open = !open }) { Text(if (open) "Hide filters" else "More filters") }
        TextButton(onClick = reset) { Text("Reset filters") }
    }
    if (!open) return
    SubDebtTextField(filter.category.orEmpty(), { q -> change { it.copy(category = q.ifBlank { null }) } }, "Category")
    val month =
        java.time.YearMonth.parse(
            filter.monthKey.ifBlank {
                java.time.YearMonth
                    .now()
                    .toString()
            },
        )
    Text("From and through", color = SubDebtThemeDefaults.palette.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EntryDateField(filter.dateFrom ?: month.atDay(1).toString(), { date ->
            change {
                it.copy(dateFrom = date, monthKey = date.take(7))
            }
        }, Modifier.weight(1f))
        EntryDateField(filter.dateTo ?: month.atEndOfMonth().toString(), { date -> change { it.copy(dateTo = date) } }, Modifier.weight(1f))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(filter.accountId == null, { change { it.copy(accountId = null) } }, { Text("All accounts") })
        accounts.filter { it.currency == filter.currency }.forEach { account ->
            FilterChip(filter.accountId == account.id, { change { it.copy(accountId = account.id) } }, { Text(account.name) })
        }
    }
}
