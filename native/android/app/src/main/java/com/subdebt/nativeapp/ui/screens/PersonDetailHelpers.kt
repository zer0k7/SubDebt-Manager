package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainBalanceStatus
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainPersonDetail
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import java.time.LocalDate
import kotlin.math.abs

internal enum class TimelineDirectionFilter(
    val label: String,
) {
    ALL("All"),
    GAVE("Gave"),
    GOT("Got"),
}

internal enum class TimelineDateFilter(
    val label: String,
) {
    ALL("All dates"),
    THIS_MONTH("This month"),
    LAST_30_DAYS("Last 30 days"),
}

@Composable
internal fun TimelineFilterStrip(
    directionFilter: TimelineDirectionFilter,
    dateFilter: TimelineDateFilter,
    onDirectionChange: (TimelineDirectionFilter) -> Unit,
    onDateChange: (TimelineDateFilter) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(
                count = TimelineDirectionFilter.entries.size,
                key = { "dir_${TimelineDirectionFilter.entries[it].name}" },
            ) { idx ->
                val option = TimelineDirectionFilter.entries[idx]
                val selected = directionFilter == option
                FilterChip(
                    selected = selected,
                    onClick = { onDirectionChange(option) },
                    label = { Text(option.label) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.accentSoft,
                            selectedLabelColor = palette.accent,
                        ),
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
            items(
                count = TimelineDateFilter.entries.size,
                key = { "date_${TimelineDateFilter.entries[it].name}" },
            ) { idx ->
                val option = TimelineDateFilter.entries[idx]
                val selected = dateFilter == option
                FilterChip(
                    selected = selected,
                    onClick = { onDateChange(option) },
                    label = { Text(option.label) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.surfaceSubtle,
                            selectedLabelColor = palette.textPrimary,
                        ),
                    modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget),
                )
            }
        }
    }
}

internal fun buildLocalPersonStatement(detail: DomainPersonDetail): String {
    val primary = detail.balances.firstOrNull()
    val currency = primary?.currency ?: "INR"
    val today = LocalDate.now().toString()
    val lines = mutableListOf<String>()
    lines.add("Khata Statement: ${detail.person.displayName}")
    lines.add("Generated: ${DisplayFormatters.formatIsoDate(today)}")
    lines.add("Currency: $currency")
    lines.add("Net status: ${primary?.statusLabel ?: "Settled"}")
    if (primary != null) {
        lines.add(
            "Open to collect: ${DisplayFormatters.formatMinorDisplay(primary.openReceivableMinor, currency)}",
        )
        lines.add(
            "Open to pay: ${DisplayFormatters.formatMinorDisplay(primary.openPayableMinor, currency)}",
        )
    }
    if (detail.openObligations.isNotEmpty()) {
        lines.add("")
        lines.add("Open entries (${detail.openObligations.size}):")
        detail.openObligations.take(10).forEach { ob ->
            val dir = if (ob.direction == DomainDirection.GAVE) "Collect" else "Pay"
            val note = ob.note?.let { " - $it" }.orEmpty()
            val due = ob.dueDate?.let { " (Due ${DisplayFormatters.formatIsoDate(it)})" }.orEmpty()
            lines.add(
                "- ${DisplayFormatters.formatIsoDate(ob.effectiveDate)} $dir " +
                    "${DisplayFormatters.formatMinorDisplay(ob.remainingMinor, ob.currency)} left$due$note",
            )
        }
    }
    lines.add("")
    lines.add("Self-recorded offline ledger summary.")
    return lines.joinToString("\n")
}

internal fun buildReminderDraft(detail: DomainPersonDetail): String {
    val primary = detail.balances.firstOrNull()
    val name = detail.person.displayName
    if (primary == null || primary.status != DomainBalanceStatus.YOU_WILL_GET || primary.netMinor <= 0L) {
        return "Hi $name, sharing a quick update from my personal ledger. " +
            "Please let me know when you would like to review."
    }
    val amount = DisplayFormatters.formatMinorDisplay(abs(primary.netMinor), primary.currency)
    val dueLine =
        primary.nextDueDate?.let { " (due ${DisplayFormatters.formatIsoDate(it)})" }.orEmpty()
    return "Hi $name, friendly reminder regarding the pending balance of $amount$dueLine. " +
        "Please share an update whenever convenient."
}
