package com.subdebt.nativeapp.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.brands.BrandResolver
import com.subdebt.nativeapp.data.DomainPlanKind
import com.subdebt.nativeapp.data.DomainPlanRecord
import com.subdebt.nativeapp.state.PlansUiState
import com.subdebt.nativeapp.ui.adaptive.LocalAdaptiveSpec
import com.subdebt.nativeapp.ui.components.AmountText
import com.subdebt.nativeapp.ui.components.BadgeTone
import com.subdebt.nativeapp.ui.components.BrandArtwork
import com.subdebt.nativeapp.ui.components.DirectionBadge
import com.subdebt.nativeapp.ui.components.EmptyStateView
import com.subdebt.nativeapp.ui.components.HeroCardSurface
import com.subdebt.nativeapp.ui.components.SubDebtButton
import com.subdebt.nativeapp.ui.components.SubDebtTextField
import com.subdebt.nativeapp.ui.components.SwipeActionRow
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters

@Composable
fun PlansScreen(
    state: PlansUiState,
    onSearchChange: (String) -> Unit,
    onAddPlanPreset: (DomainPlanKind) -> Unit,
    onOpenPlan: (String) -> Unit,
    onOpenReminders: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val spec = LocalAdaptiveSpec.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomPad = if (spec.useNavigationRail) navBottom + 24.dp else navBottom + metrics.bottomBarReserved
    val snap = state.snapshot
    val q = state.searchQuery.trim().lowercase()

    fun matches(p: DomainPlanRecord) = q.isEmpty() || p.name.lowercase().contains(q) || p.category.lowercase().contains(q)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding =
            PaddingValues(
                start = metrics.screenHorizontal,
                end = metrics.screenHorizontal,
                top =
                    statusTop + if (spec.isCompactHeight) 8.dp else 16.dp,
                bottom = bottomPad,
            ),
        verticalArrangement = Arrangement.spacedBy(metrics.rowGap),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Plans", style = MaterialTheme.typography.headlineMedium, color = palette.textPrimary)
                IconButton(
                    onClick = onOpenReminders,
                    modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.Notifications, contentDescription = "Reminder settings", tint = palette.textPrimary)
                }
            }
        }

        if (snap != null && snap.metrics.isNotEmpty()) {
            val m = snap.metrics.first()
            item(key = "metrics_strip") {
                HeroCardSurface {
                    Text("Paid-plan monthly equivalent", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
                    AmountText(
                        amountMinor = m.paidMonthlyEquivalentMinor,
                        currency = m.currency,
                        style = SubDebtType.displayAmount,
                        color = palette.textPrimary,
                    )
                    if (m.activeTrialCount > 0) {
                        Text(
                            text = "Free trials (${m.activeTrialCount}): ${DisplayFormatters.formatMinorDisplay(
                                m.conditionalTrialTotalMinor,
                                m.currency,
                            )} if converted",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textTertiary,
                        )
                    }
                    Text(
                        text = "Due next 30d: ${DisplayFormatters.formatMinorDisplay(
                            m.upcoming30dMinor + m.dueTodayMinor + m.overdueMinor,
                            m.currency,
                        )}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textSecondary,
                    )
                }
            }
        }

        item(key = "presets") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(false, {
                        onAddPlanPreset(DomainPlanKind.RECHARGE)
                    }, { Text("+ 28-day recharge") }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                }
                item {
                    FilterChip(false, {
                        onAddPlanPreset(DomainPlanKind.BILL)
                    }, { Text("+ One-off bill") }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                }
                item {
                    FilterChip(false, {
                        onAddPlanPreset(DomainPlanKind.SUBSCRIPTION)
                    }, { Text("+ Monthly plan") }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                }
                item {
                    FilterChip(false, {
                        onAddPlanPreset(DomainPlanKind.TRIAL)
                    }, { Text("+ Free trial") }, modifier = Modifier.defaultMinSize(minHeight = metrics.minTouchTarget))
                }
            }
        }

        item(key = "search") {
            SubDebtTextField(state.searchQuery, onSearchChange, "Search plans", placeholder = "Name or category")
        }

        val overdue = snap?.overdue.orEmpty().filter(::matches)
        val today = snap?.dueToday.orEmpty().filter(::matches)
        val upcoming = snap?.upcoming.orEmpty().filter(::matches)
        val inactive = snap?.inactive.orEmpty().filter(::matches)

        if (overdue.isEmpty() && today.isEmpty() && upcoming.isEmpty() && inactive.isEmpty()) {
            item(key = "empty") {
                EmptyStateView(
                    title = "No plans yet",
                    body = "Track prepaid recharges, one-time bills, monthly subscriptions, and free trials offline.",
                    actionLabel = "Add monthly plan",
                    onAction = { onAddPlanPreset(DomainPlanKind.SUBSCRIPTION) },
                )
            }
        } else {
            if (overdue.isNotEmpty()) {
                item(key = "sec_overdue") { Text("Overdue", style = MaterialTheme.typography.labelLarge, color = palette.payable) }
                items(overdue, key = { "ov_${it.id}" }) { PlanRowCard(it) { onOpenPlan(it.id) } }
            }
            if (today.isNotEmpty()) {
                item(key = "sec_today") { Text("Due today", style = MaterialTheme.typography.labelLarge, color = palette.accent) }
                items(today, key = { "td_${it.id}" }) { PlanRowCard(it) { onOpenPlan(it.id) } }
            }
            if (upcoming.isNotEmpty()) {
                item(key = "sec_upcoming") { Text("Upcoming", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary) }
                items(upcoming, key = { "up_${it.id}" }) { PlanRowCard(it) { onOpenPlan(it.id) } }
            }
            if (inactive.isNotEmpty()) {
                item(
                    key = "sec_inactive",
                ) { Text("Paused or ended", style = MaterialTheme.typography.labelLarge, color = palette.textTertiary) }
                items(inactive, key = { "in_${it.id}" }) { PlanRowCard(it) { onOpenPlan(it.id) } }
            }
            item(key = "add_footer") {
                Spacer(modifier = Modifier.height(4.dp))
                SubDebtButton("Manage reminders", onOpenReminders, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PlanRowCard(
    plan: DomainPlanRecord,
    onClick: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val planBrand = BrandResolver.resolve(displayName = plan.name, fallbackGenericId = "generic_plan")
    SwipeActionRow(actionLabel = "Pay / Open", onAction = onClick) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = metrics.minTouchTarget)
                    .clip(shape)
                    .background(palette.surface, shape)
                    .border(BorderStroke(1.dp, if (plan.isOverdue) palette.payable else palette.divider), shape)
                    .clickable(onClick = onClick)
                    .padding(metrics.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BrandArtwork(brand = planBrand, size = 36.dp)
            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DirectionBadge(
                        label = if (plan.isTrial) "Trial" else plan.kind.label,
                        tone = if (plan.isOverdue) BadgeTone.PAYABLE else BadgeTone.NEUTRAL,
                    )
                    DirectionBadge(label = plan.reminderMode.label, tone = BadgeTone.NEUTRAL)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    plan.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${DisplayFormatters.formatIsoDate(
                        plan.nextDueDate,
                    )} · ${plan.scheduleKind.label} · ${if (plan.payerMode == "other") "Other pays" else "You pay"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AmountText(
                amountMinor = if (plan.remainingDueMinor > 0L) plan.remainingDueMinor else plan.myShareMinor,
                currency = plan.currency,
                style = SubDebtType.rowAmount,
                color = if (plan.isOverdue) palette.payable else palette.textPrimary,
            )
        }
    }
}
