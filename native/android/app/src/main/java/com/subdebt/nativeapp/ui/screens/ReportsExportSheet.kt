package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.state.ReportsExportUiState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun ReportsExportSheet(
    state: ReportsExportUiState,
    onChange: ((ReportsExportUiState) -> ReportsExportUiState) -> Unit,
    onRefreshPreview: () -> Unit,
    onExportCsv: () -> Unit,
    onSavePdf: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (!state.isOpen) return
    val palette = SubDebtThemeDefaults.palette

    AdaptiveEditorScaffold(onDismissRequest = onDismiss, tabletopHeader = "Statements & export") {
        Text("Reports & statements", style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
        Text(
            "Exports exactly the displayed revision and scope. Offline only.",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textTertiary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtTextField(
                state.dateFrom,
                { v -> onChange { it.copy(dateFrom = v) } },
                "From (YYYY-MM-DD)",
                modifier = Modifier.weight(1f),
            )
            SubDebtTextField(state.dateTo, { v -> onChange { it.copy(dateTo = v) } }, "To (YYYY-MM-DD)", modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(6.dp))
        state.filters?.let { filter ->
            Text(
                listOfNotNull(
                    filter.kindFilter?.label,
                    filter.category,
                    filter.search,
                    if (filter.accountId !=
                        null
                    ) {
                        "Selected account"
                    } else {
                        null
                    },
                ).joinToString(" · "),
                color = palette.textSecondary,
            )
        }
        SubDebtButton("Refresh preview", onRefreshPreview, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Mask sensitive names & notes", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Switch(state.includeMasked, { m -> onChange { it.copy(includeMasked = m) } })
        }

        state.preview?.let { p ->
            Spacer(modifier = Modifier.height(6.dp))
            Text("Rev ${p.revision} · ${p.events.size} entries", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
            Text(
                "Income: ${DisplayFormatters.formatMinorDisplay(
                    p.incomeMinor,
                    p.currency,
                )} · Net spent: ${DisplayFormatters.formatMinorDisplay(p.netSpentMinor, p.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Text(
                "Opening: ${DisplayFormatters.formatMinorDisplay(
                    p.openingBalanceMinor,
                    p.currency,
                )} · Closing: ${DisplayFormatters.formatMinorDisplay(p.closingBalanceMinor, p.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
        state.personStatement?.let { ps ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Statement: ${ps.displayName} (${ps.dateFrom}–${ps.dateTo})",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
            )
            Text(
                "Closing net: ${DisplayFormatters.formatMinorDisplay(
                    ps.closingNetMinor,
                    ps.currency,
                )} · Recv: ${DisplayFormatters.formatMinorDisplay(
                    ps.openReceivableMinor,
                    ps.currency,
                )} · Pay: ${DisplayFormatters.formatMinorDisplay(ps.openPayableMinor, ps.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
        state.accountStatement?.let { st ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Account: ${st.account.name} · ${st.events.size} events",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
            )
            Text(
                "Opening: ${DisplayFormatters.formatMinorDisplay(
                    st.openingBalanceMinor,
                    st.account.currency,
                )} · Closing: ${DisplayFormatters.formatMinorDisplay(st.closingBalanceMinor, st.account.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }

        state.statusMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
        state.errorMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable) }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Export CSV", onExportCsv, loading = state.isBusy, modifier = Modifier.weight(1f))
            SubDebtButton("Save A4 PDF", onSavePdf, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}
