package com.subdebt.nativeapp.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainBalanceStatus
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainObligation
import com.subdebt.nativeapp.data.DomainPersonBalance
import com.subdebt.nativeapp.data.DomainPersonDetail
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.SettlementRatioBar
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import kotlin.math.abs

@Composable
internal fun PersonBalanceCard(
    detail: DomainPersonDetail,
    primaryBalance: DomainPersonBalance?,
    activeCurrency: String,
    showOpenBreakdown: Boolean,
    onToggleOpenBreakdown: () -> Unit,
    onYouGave: (String, String) -> Unit,
    onYouGot: (String, String) -> Unit,
    onSettleObligation: (DomainObligation, String) -> Unit,
    onShareStatement: () -> Unit,
    onComposeReminder: () -> Unit,
    onOpenReminderSettings: (() -> Unit)?,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val context = LocalContext.current
    val shape = RoundedCornerShape(metrics.radiusLarge)
    val statusColor =
        when (primaryBalance?.status) {
            DomainBalanceStatus.YOU_WILL_GET -> palette.receivable
            DomainBalanceStatus.YOU_WILL_PAY -> palette.payable
            else -> palette.textPrimary
        }
    val explanation =
        when (primaryBalance?.status) {
            DomainBalanceStatus.YOU_WILL_GET ->
                "${detail.person.displayName} owes you net ${
                    DisplayFormatters.formatMinorDisplay(abs(primaryBalance.netMinor), primaryBalance.currency)
                }."
            DomainBalanceStatus.YOU_WILL_PAY ->
                "You owe ${detail.person.displayName} net ${
                    DisplayFormatters.formatMinorDisplay(abs(primaryBalance.netMinor), primaryBalance.currency)
                }."
            DomainBalanceStatus.BALANCED_WITH_OPEN_ENTRIES ->
                "Open receivable and payable entries cancel out right now."
            DomainBalanceStatus.SETTLED, null ->
                "No open balance with ${detail.person.displayName}."
        }
    val hasGaveGotStrip =
        primaryBalance != null &&
            (primaryBalance.openReceivableMinor > 0L || primaryBalance.openPayableMinor > 0L)
    val phone = detail.person.phone?.takeIf { it.isNotBlank() }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = primaryBalance?.statusLabel ?: "Settled",
                style = SubDebtType.displayAmount,
                color = statusColor,
            )
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
            )
        }

        if (hasGaveGotStrip && primaryBalance != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "To collect",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                        AmountText(
                            amountMinor = primaryBalance.openReceivableMinor,
                            currency = primaryBalance.currency,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.receivable,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "To pay",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textTertiary,
                        )
                        AmountText(
                            amountMinor = primaryBalance.openPayableMinor,
                            currency = primaryBalance.currency,
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.payable,
                        )
                    }
                }
                SettlementRatioBar(
                    receivableMinor = primaryBalance.openReceivableMinor,
                    payableMinor = primaryBalance.openPayableMinor,
                    height = 6.dp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SubDebtButton(
                text = "You gave",
                onClick = { onYouGave(detail.person.displayName, activeCurrency) },
                variant = SubDebtButtonVariant.GAVE,
                modifier = Modifier.weight(1f),
            )
            SubDebtButton(
                text = "You got",
                onClick = { onYouGot(detail.person.displayName, activeCurrency) },
                variant = SubDebtButtonVariant.GOT,
                modifier = Modifier.weight(1f),
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
        ) {
            if (phone != null) {
                item(key = "call") {
                    PersonActionChip(
                        label = "Call",
                        icon = Icons.Outlined.Call,
                        onClick = {
                            val dial = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null))
                            runCatching { context.startActivity(dial) }
                        },
                    )
                }
            }
            item(key = "statement") {
                PersonActionChip(
                    label = "Statement",
                    icon = Icons.Outlined.Share,
                    onClick = onShareStatement,
                )
            }
            item(key = "remind") {
                PersonActionChip(
                    label = "Remind",
                    icon = Icons.Outlined.Notifications,
                    onClick = onComposeReminder,
                )
            }
            if (onOpenReminderSettings != null) {
                item(key = "alerts") {
                    PersonActionChip(
                        label = "Alerts",
                        icon = Icons.Outlined.Notifications,
                        onClick = onOpenReminderSettings,
                    )
                }
            }
        }

        if (detail.balances.size > 1) {
            HorizontalDivider(color = palette.divider)
            detail.balances.drop(1).forEach { bal ->
                Text(
                    text = "${bal.currency}: ${bal.statusLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        if (detail.openObligations.isNotEmpty()) {
            HorizontalDivider(color = palette.divider)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = metrics.minTouchTarget)
                        .clickable(onClick = onToggleOpenBreakdown),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Open entries (${detail.openObligations.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
                Icon(
                    imageVector = if (showOpenBreakdown) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (showOpenBreakdown) "Collapse open entries" else "Expand open entries",
                    tint = palette.textSecondary,
                )
            }
            if (showOpenBreakdown) {
                detail.openObligations.forEach { ob ->
                    OpenObligationRow(
                        obligation = ob,
                        onClick = { onSettleObligation(ob, detail.person.displayName) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusSmall)
    Row(
        modifier =
            Modifier
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clip(shape)
                .background(palette.surfaceSubtle, shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = palette.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun OpenObligationRow(
    obligation: DomainObligation,
    onClick: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val tone =
        when {
            obligation.isOverdue -> BadgeTone.OVERDUE
            obligation.direction == DomainDirection.GAVE -> BadgeTone.RECEIVABLE
            else -> BadgeTone.PAYABLE
        }
    val progressColor =
        when {
            obligation.isOverdue -> palette.overdue
            obligation.direction == DomainDirection.GAVE -> palette.receivable
            else -> palette.payable
        }
    val ratio =
        if (obligation.principalMinor > 0L) {
            (obligation.allocatedMinor.toFloat() / obligation.principalMinor.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    val barShape = RoundedCornerShape(999.dp)

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DirectionBadge(
                        label = if (obligation.direction == DomainDirection.GAVE) "Collect" else "Pay",
                        tone = tone,
                    )
                    if (obligation.isOverdue) {
                        DirectionBadge(label = "Overdue", tone = BadgeTone.OVERDUE)
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = obligation.note ?: DisplayFormatters.formatIsoDate(obligation.effectiveDate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val dueInfo =
                    if (!obligation.dueDate.isNullOrBlank()) {
                        " · Due ${DisplayFormatters.formatIsoDate(obligation.dueDate)}"
                    } else {
                        ""
                    }
                Text(
                    text =
                        "Paid ${
                            DisplayFormatters.formatMinorDisplay(obligation.allocatedMinor, obligation.currency)
                        } of ${
                            DisplayFormatters.formatMinorDisplay(obligation.principalMinor, obligation.currency)
                        }$dueInfo",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (obligation.isOverdue) palette.overdue else palette.textTertiary,
                    maxLines = 2,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                AmountText(
                    amountMinor = obligation.remainingMinor,
                    currency = obligation.currency,
                    style = SubDebtType.rowAmount,
                    color = progressColor,
                )
                Text(
                    text = "left · settle",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(barShape)
                    .background(palette.surfaceSubtle, barShape),
        ) {
            if (ratio > 0f) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(ratio)
                            .fillMaxHeight()
                            .clip(barShape)
                            .background(progressColor),
                )
            }
        }
    }
}
