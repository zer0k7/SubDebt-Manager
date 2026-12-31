package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.ui.components.AdaptiveValueRow
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.LocalBalanceMask
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun FinancialEventRow(
    event: DomainFinancialEvent,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val delta =
        event.accountDeltaMinor
            ?: if (event.kind == com.subdebt.nativeapp.data.DomainEventKind.EXPENSE) -event.grossAmountMinor else event.grossAmountMinor
    val isPositive = delta > 0L

    AdaptiveValueRow(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clip(shape)
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .clickable(onClick = onClick)
                .padding(horizontal = metrics.rowHorizontalPadding, vertical = metrics.rowVerticalPadding),
        label = {
            Column {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DirectionBadge(
                        label = event.kind.label,
                        tone =
                            when {
                                event.isReversed -> BadgeTone.NEUTRAL
                                isPositive -> BadgeTone.RECEIVABLE
                                else -> BadgeTone.PAYABLE
                            },
                    )
                    if (event.isReversed) {
                        DirectionBadge(label = "Reversed", tone = BadgeTone.NEUTRAL)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = event.merchant ?: event.note ?: event.category ?: event.kind.label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (event.isReversed) palette.textTertiary else palette.textPrimary,
                    textDecoration = if (event.isReversed) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text =
                        buildString {
                            append(DisplayFormatters.formatIsoDate(event.effectiveDate))
                            event.localTime?.let { append(" · $it") }
                            event.primaryAccountName?.let { append(" · $it") }
                            event.targetAccountName?.let { append(" → $it") }
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textTertiary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        value = {
            if (LocalBalanceMask.current) {
                Text("••••", style = SubDebtType.rowAmount, color = palette.textPrimary)
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    AmountText(
                        amountMinor = delta,
                        maxLines = Int.MAX_VALUE,
                        currency = event.currency,
                        style =
                            SubDebtType.rowAmount.copy(
                                textDecoration = if (event.isReversed) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                        color =
                            when {
                                event.isReversed -> palette.textTertiary
                                isPositive -> palette.receivable
                                else -> palette.payable
                            },
                    )
                    event.runningBalanceAfterMinor?.let { bal ->
                        Text(
                            text = "Bal ${DisplayFormatters.formatMinorDisplay(bal, event.currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        },
    )
}
