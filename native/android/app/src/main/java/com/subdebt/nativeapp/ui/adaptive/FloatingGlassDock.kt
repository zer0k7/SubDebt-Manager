package com.subdebt.nativeapp.ui.adaptive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

internal fun destinationIcon(
    destination: AppDestination,
    selected: Boolean,
): ImageVector =
    when (destination) {
        AppDestination.OVERVIEW -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
        AppDestination.ACCOUNTS -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
        AppDestination.ACTIVITY -> if (selected) Icons.AutoMirrored.Filled.ReceiptLong else Icons.AutoMirrored.Outlined.ReceiptLong
        AppDestination.PEOPLE -> if (selected) Icons.Filled.People else Icons.Outlined.People
        AppDestination.PLANS -> if (selected) Icons.Filled.EventRepeat else Icons.Outlined.EventRepeat
    }

@Composable
internal fun FloatingDockContent(
    activeDestination: AppDestination,
    narrowFallback: Boolean,
    onSelectDestination: (AppDestination) -> Unit,
    onOpenMore: () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val motion = LocalMotionConfig.current
    val haptics = LocalHapticFeedback.current
    var dragPreviewDest by remember { mutableStateOf<AppDestination?>(null) }
    val displayActive = dragPreviewDest ?: activeDestination
    val destinations = AppDestination.entries
    val slotCount = if (narrowFallback) 4 else destinations.size
    val activeIndex =
        if (narrowFallback) {
            when (displayActive) {
                AppDestination.OVERVIEW -> 0
                AppDestination.ACTIVITY -> 1
                AppDestination.PEOPLE -> 2
                else -> 3
            }
        } else {
            destinations.indexOf(displayActive).coerceAtLeast(0)
        }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .then(
                    if (narrowFallback) {
                        Modifier
                    } else {
                        Modifier.pointerInput(destinations, activeDestination) {
                            detectHorizontalDragGestures(
                                onDragCancel = { dragPreviewDest = null },
                                onDragEnd = {
                                    val target = dragPreviewDest
                                    dragPreviewDest = null
                                    if (target != null && target != activeDestination) {
                                        onSelectDestination(target)
                                    }
                                },
                                onHorizontalDrag = { change, _ ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val idx =
                                        ((change.position.x / w) * destinations.size).toInt().coerceIn(
                                            0,
                                            destinations.lastIndex,
                                        )
                                    val hit = destinations[idx]
                                    if (hit != dragPreviewDest) {
                                        dragPreviewDest = hit
                                        SubDebtMotion.tickOnce(haptics, motion.reduceMotion)
                                    }
                                },
                            )
                        }
                    },
                ),
    ) {
        val tabWidth = maxWidth / slotCount
        val pillOffset by animateDpAsState(
            targetValue = tabWidth * activeIndex,
            animationSpec =
                if (motion.reduceMotion) {
                    spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
                } else {
                    spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
                },
            label = "dock_sliding_pill",
        )

        Box(
            modifier =
                Modifier
                    .offset(x = pillOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .background(palette.accentSoft, RoundedCornerShape(26.dp)),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (narrowFallback) {
                DockTabItem(
                    AppDestination.OVERVIEW,
                    displayActive == AppDestination.OVERVIEW,
                    { onSelectDestination(AppDestination.OVERVIEW) },
                    Modifier.weight(1f),
                )
                DockTabItem(
                    AppDestination.ACTIVITY,
                    displayActive == AppDestination.ACTIVITY,
                    { onSelectDestination(AppDestination.ACTIVITY) },
                    Modifier.weight(1f),
                )
                DockTabItem(
                    AppDestination.PEOPLE,
                    displayActive == AppDestination.PEOPLE,
                    { onSelectDestination(AppDestination.PEOPLE) },
                    Modifier.weight(1f),
                )
                val moreActive = displayActive == AppDestination.ACCOUNTS || displayActive == AppDestination.PLANS
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(26.dp))
                            .clickable(role = Role.Tab, onClick = onOpenMore)
                            .semantics { contentDescription = "More destinations" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        Icons.Filled.MoreHoriz,
                        contentDescription = null,
                        tint = if (moreActive) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                    Text(
                        "More",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (moreActive) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (moreActive) palette.accent else palette.textSecondary,
                        maxLines = 1,
                    )
                }
            } else {
                destinations.forEach { dest ->
                    DockTabItem(
                        dest,
                        displayActive == dest,
                        { onSelectDestination(dest) },
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    dest: AppDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val tint by animateColorAsState(if (selected) palette.accent else palette.textSecondary, label = "dockTint")

    Column(
        modifier =
            modifier
                .fillMaxHeight()
                .clip(RoundedCornerShape(26.dp))
                .clickable(role = Role.Tab, onClick = onClick)
                .semantics { contentDescription = dest.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            destinationIcon(dest, selected),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = dest.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
