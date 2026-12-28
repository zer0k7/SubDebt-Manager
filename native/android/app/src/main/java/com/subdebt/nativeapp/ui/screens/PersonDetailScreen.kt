package com.subdebt.nativeapp.ui.screens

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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainBalanceStatus
import com.subdebt.nativeapp.data.DomainDirection
import com.subdebt.nativeapp.data.DomainObligation
import com.subdebt.nativeapp.data.DomainTimelineItem
import com.subdebt.nativeapp.state.PersonDetailUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtButtonVariant
import com.subdebt.nativeapp.ui.components.TimelineRow
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun PersonDetailScreen(
    state: PersonDetailUiState,
    showBack: Boolean = true,
    onBack: () -> Unit,
    onToggleOpenBreakdown: () -> Unit,
    onYouGave: (String, String) -> Unit,
    onYouGot: (String, String) -> Unit,
    onSettleObligation: (DomainObligation, String) -> Unit,
    onOpenTimelineItem: (DomainTimelineItem) -> Unit,
    onLoadMoreTimeline: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val detail = state.detail
    val primaryBalance = detail?.balances?.firstOrNull()
    val activeCurrency = primaryBalance?.currency ?: "INR"

    LazyColumn(
        modifier =
            Modifier
                .fillMaxSize()
                .background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top = statusTop + 8.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "top_bar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showBack) {
                    IconButton(
                        onClick = onBack,
                        modifier =
                            Modifier.defaultMinSize(
                                minWidth = metrics.minTouchTarget,
                                minHeight = metrics.minTouchTarget,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to People",
                            tint = palette.textPrimary,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = detail?.person?.displayName ?: "Khata",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val phone = detail?.person?.phone
                    if (!phone.isNullOrBlank()) {
                        Text(
                            text = phone,
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
        }

        if (state.isLoading && detail == null) {
            item(key = "loading") {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = palette.accent)
                }
            }
        } else if (detail != null) {
            item(key = "balance_header") {
                val statusColor =
                    when (primaryBalance?.status) {
                        DomainBalanceStatus.YOU_WILL_GET -> palette.receivable
                        DomainBalanceStatus.YOU_WILL_PAY -> palette.payable
                        else -> palette.textPrimary
                    }
                val shape = RoundedCornerShape(metrics.radiusLarge)
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .background(palette.surface, shape)
                            .border(BorderStroke(1.dp, palette.divider), shape)
                            .padding(metrics.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = primaryBalance?.statusLabel ?: "Settled",
                        style = SubDebtType.displayAmount,
                        color = statusColor,
                    )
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
                                imageVector = if (state.showOpenBreakdown) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (state.showOpenBreakdown) "Collapse open entries" else "Expand open entries",
                                tint = palette.textSecondary,
                            )
                        }
                        if (state.showOpenBreakdown) {
                            detail.openObligations.forEach { ob ->
                                val tone =
                                    when {
                                        ob.isOverdue -> BadgeTone.OVERDUE
                                        ob.direction == DomainDirection.GAVE -> BadgeTone.RECEIVABLE
                                        else -> BadgeTone.PAYABLE
                                    }
                                Row(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = metrics.minTouchTarget)
                                            .clickable { onSettleObligation(ob, detail.person.displayName) }
                                            .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            DirectionBadge(
                                                label = if (ob.direction == DomainDirection.GAVE) "Collect" else "Pay",
                                                tone = tone,
                                            )
                                            if (ob.isOverdue) {
                                                DirectionBadge(label = "Overdue", tone = BadgeTone.OVERDUE)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = ob.note ?: DisplayFormatters.formatIsoDate(ob.effectiveDate),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = palette.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "Original ${DisplayFormatters.formatMinorDisplay(ob.principalMinor, ob.currency)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.textTertiary,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        AmountText(
                                            amountMinor = ob.remainingMinor,
                                            currency = ob.currency,
                                            style = SubDebtType.rowAmount,
                                            color = if (ob.direction == DomainDirection.GAVE) palette.receivable else palette.payable,
                                        )
                                        Text(
                                            text = "left · settle",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.accent,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "history_heading") {
                Text(
                    text = "History (${detail.totalTimelineCount})",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (detail.timeline.isEmpty()) {
                item(key = "empty_history") {
                    EmptyStateView(
                        title = "No entries yet",
                        body = "Use You gave or You got above to start this person's khata.",
                        actionLabel = "You gave",
                        onAction = { onYouGave(detail.person.displayName, activeCurrency) },
                    )
                }
            } else {
                items(detail.timeline, key = { it.id }) { item ->
                    TimelineRow(
                        item = item,
                        onClick = { onOpenTimelineItem(item) },
                    )
                }
                if (state.hasMoreTimeline) {
                    item(key = "load_more_timeline") {
                        SubDebtButton(
                            text = "Load older entries",
                            onClick = onLoadMoreTimeline,
                            variant = SubDebtButtonVariant.SECONDARY,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        } else if (!state.errorMessage.isNullOrBlank()) {
            item(key = "error") {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.payable,
                )
            }
        }
    }
}
