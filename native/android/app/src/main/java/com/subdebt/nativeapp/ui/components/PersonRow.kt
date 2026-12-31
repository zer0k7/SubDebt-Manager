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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainBalanceStatus
import com.subdebt.nativeapp.data.DomainPersonListItem
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import kotlin.math.abs

@Composable
fun PersonRow(
    item: DomainPersonListItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val primaryBalance = item.balances.firstOrNull()

    val directionLabel =
        when (primaryBalance?.status) {
            DomainBalanceStatus.YOU_WILL_GET -> "You’ll get"
            DomainBalanceStatus.YOU_WILL_PAY -> "You’ll pay"
            DomainBalanceStatus.BALANCED_WITH_OPEN_ENTRIES -> primaryBalance.statusLabel
            DomainBalanceStatus.SETTLED, null -> "Settled"
        }

    val amountColor =
        when (primaryBalance?.status) {
            DomainBalanceStatus.YOU_WILL_GET -> palette.receivable
            DomainBalanceStatus.YOU_WILL_PAY -> palette.payable
            else -> palette.textSecondary
        }

    val dateLine =
        when {
            primaryBalance?.nextDueDate != null -> "Due ${DisplayFormatters.formatIsoDate(primaryBalance.nextDueDate)}"
            item.lastActivityDate != null -> DisplayFormatters.formatIsoDate(item.lastActivityDate)
            else -> "No entries yet"
        }

    val hasOpenRatio =
        primaryBalance != null &&
            (primaryBalance.openReceivableMinor > 0L || primaryBalance.openPayableMinor > 0L)

    val a11yAmount =
        primaryBalance?.let {
            DisplayFormatters.formatMinorDisplay(abs(it.netMinor), it.currency)
        } ?: ""

    val overdueNote = if (item.hasOverdue) ", overdue" else ""

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clip(shape)
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .clickable(onClick = onClick)
                .semantics {
                    contentDescription = "${item.person.displayName}, $directionLabel $a11yAmount$overdueNote"
                }.padding(
                    horizontal = metrics.rowHorizontalPadding,
                    vertical = metrics.rowVerticalPadding,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PersonAvatar(
            name = item.person.displayName,
            seed = item.person.id,
            size = 40.dp,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.person.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = dateLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.hasOverdue) palette.overdue else palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.hasOverdue) {
                    DirectionBadge(label = "Overdue", tone = BadgeTone.OVERDUE)
                }
            }
            if (hasOpenRatio && primaryBalance != null) {
                Spacer(modifier = Modifier.height(6.dp))
                SettlementRatioBar(
                    receivableMinor = primaryBalance.openReceivableMinor,
                    payableMinor = primaryBalance.openPayableMinor,
                    height = 4.dp,
                )
            }
            if (item.balances.size > 1) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${item.balances.size} currencies",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textTertiary,
                )
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            if (primaryBalance != null && primaryBalance.netMinor != 0L) {
                AmountText(
                    amountMinor = abs(primaryBalance.netMinor),
                    currency = primaryBalance.currency,
                    style = SubDebtType.rowAmount,
                    color = amountColor,
                )
            }
            Text(
                text = directionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (primaryBalance?.netMinor == 0L) palette.textTertiary else amountColor,
            )
        }
    }
}
