package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainTimelineItem
import com.subdebt.nativeapp.data.DomainTimelineKind
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun TimelineRow(
    item: DomainTimelineItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val inactive = item.isReversed || item.isVoided
    val isUnpaidObligation =
        !inactive && item.entityType == "obligation" && (item.remainingMinor == null || item.remainingMinor > 0L)
    val showDueDate = isUnpaidObligation && !item.dueDate.isNullOrBlank()

    val kindLabel =
        when (item.kind) {
            DomainTimelineKind.OBLIGATION_GAVE -> if (item.isOpeningBalance) "Opening gave" else "You gave"
            DomainTimelineKind.OBLIGATION_GOT -> if (item.isOpeningBalance) "Opening got" else "You got"
            DomainTimelineKind.PAYMENT_GAVE -> "Paid back"
            DomainTimelineKind.PAYMENT_GOT -> "Collected"
            DomainTimelineKind.REVERSAL -> "Reversed payment"
        }

    val badgeTone =
        when {
            inactive -> BadgeTone.NEUTRAL
            item.isOverdue -> BadgeTone.OVERDUE
            item.direction == DomainDirection.GAVE -> BadgeTone.RECEIVABLE
            else -> BadgeTone.PAYABLE
        }

    val amountColor =
        when {
            inactive -> palette.textTertiary
            item.direction == DomainDirection.GAVE -> palette.receivable
            else -> palette.payable
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clip(shape)
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .clickable(onClick = onClick)
                .padding(
                    horizontal = metrics.rowHorizontalPadding,
                    vertical = metrics.rowVerticalPadding,
                ),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DirectionBadge(label = kindLabel, tone = badgeTone)
                if (item.isVoided) {
                    DirectionBadge(label = "Voided", tone = BadgeTone.NEUTRAL)
                } else if (item.isOverdue) {
                    DirectionBadge(label = "Overdue", tone = BadgeTone.OVERDUE)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.note ?: if (item.entityType == "payment") "Ledger repayment" else "Ledger entry",
                style = MaterialTheme.typography.bodyLarge,
                color = if (inactive) palette.textTertiary else palette.textPrimary,
                textDecoration = if (inactive) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = DisplayFormatters.formatIsoDate(item.effectiveDate),
                style = MaterialTheme.typography.labelMedium,
                color = palette.textTertiary,
            )
            if (showDueDate) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Due ${DisplayFormatters.formatIsoDate(item.dueDate)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.isOverdue) palette.overdue else palette.textSecondary,
                )
            }
            if (!inactive &&
                item.entityType == "obligation" &&
                item.remainingMinor != null &&
                item.remainingMinor < item.amountMinor
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text =
                        if (item.remainingMinor == 0L) {
                            "Settled in full"
                        } else {
                            "${DisplayFormatters.formatMinorDisplay(item.remainingMinor, item.currency)} left"
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            AmountText(
                amountMinor = item.amountMinor,
                currency = item.currency,
                style =
                    SubDebtType.rowAmount.copy(
                        textDecoration = if (inactive) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                color = amountColor,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Bal ${DisplayFormatters.formatMinorDisplay(item.runningBalanceAfterMinor, item.currency)}",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
            )
        }
    }
}
