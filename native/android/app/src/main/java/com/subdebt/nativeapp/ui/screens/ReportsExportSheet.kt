package com.subdebt.nativeapp.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainAccountStatement
import com.subdebt.nativeapp.data.DomainPersonStatement
import com.subdebt.nativeapp.data.DomainTimelineKind
import com.subdebt.nativeapp.state.ReportsExportUiState
import com.subdebt.nativeapp.ui.components.AdaptiveEditorScaffold
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.util.DisplayFormatters

private const val MAX_PREVIEW_LINES = 15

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
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val hasStatementToShare = state.personStatement != null || state.accountStatement != null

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
                value = state.dateFrom,
                onValueChange = { v -> onChange { it.copy(dateFrom = v) } },
                label = "From (YYYY-MM-DD)",
                modifier = Modifier.weight(1f),
            )
            SubDebtTextField(
                value = state.dateTo,
                onValueChange = { v -> onChange { it.copy(dateTo = v) } },
                label = "To (YYYY-MM-DD)",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        state.filters?.let { filter ->
            Text(
                text =
                    listOfNotNull(
                        filter.kindFilter?.label,
                        filter.category,
                        filter.search,
                        if (filter.accountId != null) "Selected account" else null,
                    ).joinToString(" · "),
                color = palette.textSecondary,
            )
        }
        SubDebtButton(
            text = "Refresh preview",
            onClick = onRefreshPreview,
            variant = SubDebtButtonVariant.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Mask sensitive names & notes",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Switch(state.includeMasked, { m -> onChange { it.copy(includeMasked = m) } })
        }

        state.preview?.let { p ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Rev ${p.revision} · ${p.events.size} entries",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textSecondary,
            )
            Text(
                text =
                    "Income: ${DisplayFormatters.formatMinorDisplay(p.incomeMinor, p.currency)} · " +
                        "Net spent: ${DisplayFormatters.formatMinorDisplay(p.netSpentMinor, p.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textPrimary,
            )
            Text(
                text =
                    "Opening: ${DisplayFormatters.formatMinorDisplay(p.openingBalanceMinor, p.currency)} · " +
                        "Closing: ${DisplayFormatters.formatMinorDisplay(p.closingBalanceMinor, p.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }
        state.personStatement?.let { ps ->
            Spacer(modifier = Modifier.height(10.dp))
            val shape = RoundedCornerShape(metrics.radiusSmall)
            val shownName = if (state.includeMasked) "Masked contact" else ps.displayName
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .background(palette.surface, shape)
                        .border(BorderStroke(1.dp, palette.divider), shape)
                        .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Statement: $shownName (${ps.dateFrom}–${ps.dateTo})",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
                Text(
                    text =
                        "Opening: ${DisplayFormatters.formatMinorDisplay(ps.openingNetMinor, ps.currency)} · " +
                            "Closing net: ${DisplayFormatters.formatMinorDisplay(ps.closingNetMinor, ps.currency)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Text(
                    text =
                        "Recv: ${DisplayFormatters.formatMinorDisplay(ps.openReceivableMinor, ps.currency)} · " +
                            "Pay: ${DisplayFormatters.formatMinorDisplay(ps.openPayableMinor, ps.currency)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                if (ps.timeline.isNotEmpty()) {
                    HorizontalDivider(color = palette.divider)
                    Text(
                        text = "Timeline (${ps.timeline.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary,
                    )
                    ps.timeline.take(MAX_PREVIEW_LINES).forEach { entry ->
                        val noteText =
                            when {
                                state.includeMasked -> "Masked entry"
                                !entry.note.isNullOrBlank() -> entry.note
                                entry.entityType == "payment" -> "Repayment"
                                else -> "Ledger entry"
                            }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text =
                                        "${DisplayFormatters.formatIsoDate(entry.effectiveDate)} · " +
                                            timelineKindLabel(entry.kind),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                )
                                Text(
                                    text = noteText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = DisplayFormatters.formatMinorDisplay(entry.amountMinor, entry.currency),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text =
                                        "Bal " +
                                            DisplayFormatters.formatMinorDisplay(
                                                entry.runningBalanceAfterMinor,
                                                entry.currency,
                                            ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.textTertiary,
                                )
                            }
                        }
                    }
                    if (ps.timeline.size > MAX_PREVIEW_LINES) {
                        Text(
                            text = "and ${ps.timeline.size - MAX_PREVIEW_LINES} more entries",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                }
            }
        }
        state.accountStatement?.let { st ->
            Spacer(modifier = Modifier.height(8.dp))
            val accountLabel = if (state.includeMasked) "Masked account" else st.account.name
            Text(
                text = "Account: $accountLabel · ${st.events.size} events",
                style = MaterialTheme.typography.labelLarge,
                color = palette.textPrimary,
            )
            Text(
                text =
                    "Opening: ${DisplayFormatters.formatMinorDisplay(st.openingBalanceMinor, st.account.currency)} · " +
                        "Closing: ${DisplayFormatters.formatMinorDisplay(st.closingBalanceMinor, st.account.currency)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }

        state.statusMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
        state.errorMessage?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = palette.payable) }
        Spacer(modifier = Modifier.height(12.dp))
        if (hasStatementToShare) {
            SubDebtButton(
                text = "Share text",
                onClick = {
                    val text =
                        buildSharedStatementText(
                            state.personStatement,
                            state.accountStatement,
                            state.includeMasked,
                        )
                    val send =
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                    runCatching {
                        context.startActivity(Intent.createChooser(send, "Share statement"))
                    }
                },
                variant = SubDebtButtonVariant.TONAL,
                leadingIcon = Icons.Outlined.Share,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubDebtButton("Export CSV", onExportCsv, loading = state.isBusy, modifier = Modifier.weight(1f))
            SubDebtButton(
                text = "Save A4 PDF",
                onClick = onSavePdf,
                variant = SubDebtButtonVariant.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        SubDebtButton("Close", onDismiss, variant = SubDebtButtonVariant.SECONDARY, modifier = Modifier.fillMaxWidth())
    }
}

private fun timelineKindLabel(kind: DomainTimelineKind): String =
    when (kind) {
        DomainTimelineKind.OBLIGATION_GAVE -> "You gave"
        DomainTimelineKind.OBLIGATION_GOT -> "You got"
        DomainTimelineKind.PAYMENT_GAVE -> "Paid back"
        DomainTimelineKind.PAYMENT_GOT -> "Collected"
        DomainTimelineKind.REVERSAL -> "Reversed"
    }

private fun buildSharedStatementText(
    personStatement: DomainPersonStatement?,
    accountStatement: DomainAccountStatement?,
    masked: Boolean,
): String {
    val lines = mutableListOf<String>()
    if (personStatement != null) {
        val label = if (masked) "Masked contact" else personStatement.displayName
        val cur = personStatement.currency
        lines.add("Khata Statement: $label (${personStatement.dateFrom} to ${personStatement.dateTo})")
        lines.add("Currency: $cur")
        lines.add("Opening net: ${DisplayFormatters.formatMinorDisplay(personStatement.openingNetMinor, cur)}")
        lines.add("Closing net: ${DisplayFormatters.formatMinorDisplay(personStatement.closingNetMinor, cur)}")
        lines.add("Open to collect: ${DisplayFormatters.formatMinorDisplay(personStatement.openReceivableMinor, cur)}")
        lines.add("Open to pay: ${DisplayFormatters.formatMinorDisplay(personStatement.openPayableMinor, cur)}")
        if (personStatement.timeline.isNotEmpty()) {
            lines.add("")
            lines.add("Entries (${personStatement.timeline.size}):")
            personStatement.timeline.take(30).forEach { entry ->
                val note = if (masked) "Masked" else entry.note.orEmpty().ifBlank { timelineKindLabel(entry.kind) }
                lines.add(
                    "- ${entry.effectiveDate} ${timelineKindLabel(entry.kind)} " +
                        "${DisplayFormatters.formatMinorDisplay(entry.amountMinor, cur)} ($note) " +
                        "Bal ${DisplayFormatters.formatMinorDisplay(entry.runningBalanceAfterMinor, cur)}",
                )
            }
        }
    }
    if (accountStatement != null) {
        if (lines.isNotEmpty()) lines.add("")
        val accName = if (masked) "Masked account" else accountStatement.account.name
        val cur = accountStatement.account.currency
        lines.add("Account Statement: $accName (${accountStatement.dateFrom} to ${accountStatement.dateTo})")
        lines.add("Opening: ${DisplayFormatters.formatMinorDisplay(accountStatement.openingBalanceMinor, cur)}")
        lines.add("Closing: ${DisplayFormatters.formatMinorDisplay(accountStatement.closingBalanceMinor, cur)}")
        lines.add("Deposits: ${DisplayFormatters.formatMinorDisplay(accountStatement.depositsMinor, cur)}")
        lines.add("Withdrawals: ${DisplayFormatters.formatMinorDisplay(accountStatement.withdrawalsMinor, cur)}")
        lines.add("Fees: ${DisplayFormatters.formatMinorDisplay(accountStatement.feesMinor, cur)}")
        lines.add("Events: ${accountStatement.events.size}")
    }
    lines.add("")
    lines.add("Self-recorded offline statement.")
    return lines.joinToString("\n")
}
