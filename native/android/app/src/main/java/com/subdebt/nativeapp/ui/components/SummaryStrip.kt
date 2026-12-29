package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainCurrencyTotal
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun SummaryStrip(
    totals: List<DomainCurrencyTotal>,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics

    if (totals.isEmpty()) return

    GroupedSection(modifier = modifier) {
        totals.forEachIndexed { index, total ->
            if (index > 0) {
                HorizontalDivider(color = palette.divider, thickness = 0.75.dp)
            }
            Column(
                modifier = Modifier.padding(metrics.cardPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (totals.size > 1) {
                    Text(
                        text = total.currency,
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textTertiary,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "You will get",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        AmountText(
                            amountMinor = total.grossToCollectMinor,
                            currency = total.currency,
                            style = SubDebtType.summaryAmount,
                            color = palette.receivable,
                        )
                        Text(
                            text = "${total.openReceivableCount} open",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                    VerticalDivider(
                        modifier = Modifier.height(48.dp),
                        thickness = 0.75.dp,
                        color = palette.divider,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "You will give",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        AmountText(
                            amountMinor = total.grossToPayMinor,
                            currency = total.currency,
                            style = SubDebtType.summaryAmount,
                            color = palette.payable,
                        )
                        Text(
                            text = "${total.openPayableCount} open",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                    }
                }
                val byPersonDiffers =
                    total.personNetToCollectMinor != total.grossToCollectMinor ||
                        total.personNetToPayMinor != total.grossToPayMinor
                if (byPersonDiffers) {
                    Text(
                        text =
                            "Net by person: ${DisplayFormatters.formatMinorDisplay(
                                total.personNetToCollectMinor,
                                total.currency,
                            )} in · ${DisplayFormatters.formatMinorDisplay(total.personNetToPayMinor, total.currency)} out",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
            }
        }
    }
}
