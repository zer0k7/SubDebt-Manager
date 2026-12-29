package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainFinancialEvent
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.ui.components.AdaptiveValueRow
import com.subdebt.nativeapp.ui.components.GroupedSection
import com.subdebt.nativeapp.ui.components.SectionHeader
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import kotlin.math.abs

@Composable
internal fun HomeQuickAction(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            modifier
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.background(palette.accentSoft, CircleShape).padding(11.dp).size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun HomeAttentionSection(
    plans: List<DomainPlanRecord>,
    fmt: (Long, String) -> String,
    onOpenPlan: (String) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val shown = plans.take(4)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Coming up")
        GroupedSection {
            shown.forEachIndexed { idx, p ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlan(p.id) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(36.dp)
                                .background(
                                    if (p.isOverdue) palette.overdueSoft else palette.accentSoft,
                                    RoundedCornerShape(10.dp),
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.EventRepeat,
                            contentDescription = null,
                            tint = if (p.isOverdue) palette.overdue else palette.accent,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    AdaptiveValueRow(
                        modifier = Modifier.weight(1f),
                        label = {
                            Column {
                                Text(
                                    p.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${if (p.isOverdue) "Overdue" else "Due"} ${DisplayFormatters.formatIsoDate(p.nextDueDate)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (p.isOverdue) palette.overdue else palette.textSecondary,
                                )
                            }
                        },
                        value = {
                            Text(
                                fmt(if (p.remainingDueMinor > 0) p.remainingDueMinor else p.myShareMinor, p.currency),
                                style = SubDebtType.rowAmount,
                                color = if (p.isOverdue) palette.overdue else palette.textPrimary,
                            )
                        },
                    )
                }
                if (idx < shown.lastIndex) {
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(start = 62.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeRecentActivitySection(
    events: List<DomainFinancialEvent>,
    privacyMasked: Boolean,
    onOpenAllActivity: () -> Unit,
    onOpenEvent: (DomainFinancialEvent) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Recent activity", actionLabel = "See all", onActionClick = onOpenAllActivity)
        GroupedSection {
            events.forEachIndexed { idx, ev ->
                CompactActivityRow(
                    event = ev,
                    privacyMasked = privacyMasked,
                    onClick = { onOpenEvent(ev) },
                )
                if (idx < events.lastIndex) {
                    HorizontalDivider(
                        color = palette.divider,
                        thickness = 0.75.dp,
                        modifier = Modifier.padding(start = 62.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactActivityRow(
    event: DomainFinancialEvent,
    privacyMasked: Boolean,
    onClick: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val delta = event.accountDeltaMinor ?: event.grossAmountMinor
    val isPositive = delta > 0L
    val isTransfer = event.targetAccountName != null
    val icon =
        when {
            isTransfer -> Icons.Outlined.SwapHoriz
            isPositive -> Icons.Outlined.ArrowDownward
            else -> Icons.Outlined.ArrowUpward
        }
    val iconTint =
        when {
            event.isReversed -> palette.textTertiary
            isTransfer -> palette.accent
            isPositive -> palette.receivable
            else -> palette.payable
        }
    val iconBg =
        when {
            event.isReversed -> palette.neutralBadgeBg
            isTransfer -> palette.accentSoft
            isPositive -> palette.receivableSoft
            else -> palette.payableSoft
        }
    val title = event.note?.takeIf { it.isNotBlank() } ?: event.category ?: event.kind.label
    val subtitle =
        buildString {
            append(DisplayFormatters.formatIsoDate(event.effectiveDate))
            event.primaryAccountName?.let { append(" · $it") }
            if (event.isReversed) append(" · Reversed")
        }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(36.dp).background(iconBg, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        }
        AdaptiveValueRow(
            modifier = Modifier.weight(1f),
            label = {
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (event.isReversed) palette.textTertiary else palette.textPrimary,
                        textDecoration = if (event.isReversed) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            value = {
                val amtColor =
                    when {
                        event.isReversed -> palette.textTertiary
                        isPositive -> palette.receivable
                        else -> palette.textPrimary
                    }
                if (privacyMasked) {
                    Text("••••", style = SubDebtType.rowAmount, color = amtColor)
                } else {
                    val formatted = DisplayFormatters.formatMinorDisplay(abs(delta), event.currency)
                    val prefix =
                        if (isPositive) {
                            "+"
                        } else if (!isTransfer && delta < 0L) {
                            "-"
                        } else {
                            ""
                        }
                    Text(
                        text = "$prefix$formatted",
                        style =
                            SubDebtType.rowAmount.copy(
                                textDecoration = if (event.isReversed) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                        color = amtColor,
                    )
                }
            },
        )
    }
}
