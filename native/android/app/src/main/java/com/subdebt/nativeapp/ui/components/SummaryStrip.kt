package com.subdebt.nativeapp.ui.components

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
    val shape = RoundedCornerShape(metrics.radiusMedium)

    if (totals.isEmpty()) return

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        totals.forEachIndexed { index, total ->
            if (index > 0) {
                HorizontalDivider(color = palette.divider)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            text = "To collect",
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
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "To pay",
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
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary,
                        )
                    }
                }
                val byPersonDiffers =
                    total.personNetToCollectMinor != total.grossToCollectMinor ||
                        total.personNetToPayMinor != total.grossToPayMinor
                if (byPersonDiffers) {
                    Text(
                        text = "By person: ${DisplayFormatters.formatMinorDisplay(
                            total.personNetToCollectMinor,
                            total.currency,
                        )} to collect, ${DisplayFormatters.formatMinorDisplay(total.personNetToPayMinor, total.currency)} to pay",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
            }
        }
    }
}
