package com.subdebt.nativeapp.ui.adaptive

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

private fun destinationIcon(
    destination: AppDestination,
    selected: Boolean,
): ImageVector =
    when (destination) {
        AppDestination.OVERVIEW -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
        AppDestination.ACCOUNTS -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
        AppDestination.ACTIVITY -> if (selected) Icons.Filled.ReceiptLong else Icons.Outlined.ReceiptLong
        AppDestination.PEOPLE -> if (selected) Icons.Filled.People else Icons.Outlined.People
        AppDestination.PLANS -> if (selected) Icons.Filled.EventRepeat else Icons.Outlined.EventRepeat
    }

@Composable
fun AdaptiveAppScaffold(
    activeDestination: AppDestination,
    onSelectDestination: (AppDestination) -> Unit,
    onQuickAdd: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenCustomize: () -> Unit,
    showGlobalAdd: Boolean = true,
    isAddSheetOpen: Boolean = false,
    foldPostureOverride: FoldPosture? = null,
    content: @Composable (AdaptiveLayoutSpec) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val detectedPosture = rememberFoldPosture()
    val posture = foldPostureOverride ?: detectedPosture
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.background)) {
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val spec = AdaptiveLayoutSpec.fromBounds(maxWidth, maxHeight, posture, fontScale)
        val backdrop =
            rememberLayerBackdrop {
                drawRect(palette.background)
                drawContent()
            }
        val narrowFallback = spec.useCompactMoreDock

        CompositionLocalProvider(LocalAdaptiveSpec provides spec) {
            if (spec.useNavigationRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = palette.surface,
                        contentColor = palette.textPrimary,
                        modifier = Modifier.fillMaxHeight().padding(top = statusTop, bottom = navBottom),
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))
                        if (showGlobalAdd) {
                            IconButton(
                                onClick = onQuickAdd,
                                modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                            ) {
                                Icon(
                                    if (isAddSheetOpen) Icons.Outlined.Close else Icons.Outlined.Add,
                                    contentDescription = "Add entry",
                                    tint = palette.accent,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        AppDestination.entries.forEach { dest ->
                            val selected = activeDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onSelectDestination(dest) },
                                icon = { Icon(destinationIcon(dest, selected), contentDescription = dest.label) },
                                label =
                                    if (spec.isCompactHeight) {
                                        null
                                    } else {
                                        { Text(dest.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    },
                                colors =
                                    NavigationRailItemDefaults.colors(
                                        selectedIconColor = palette.accent,
                                        selectedTextColor = palette.accent,
                                        indicatorColor = palette.accentSoft,
                                    ),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = onOpenCustomize,
                            modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                        ) {
                            Icon(Icons.Outlined.Tune, contentDescription = "Settings", tint = palette.textSecondary)
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        val mod =
                            if (spec.maxContentWidth !=
                                Dp.Unspecified
                            ) {
                                Modifier.fillMaxHeight().widthIn(max = spec.maxContentWidth).fillMaxWidth()
                            } else {
                                Modifier.fillMaxSize()
                            }
                        Box(modifier = mod) { content(spec) }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) { content(spec) }

                    Row(
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = navBottom + 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GlassSurface(
                            backdrop = backdrop,
                            shape = RoundedCornerShape(30.dp),
                            modifier = Modifier.weight(1f).height(60.dp),
                        ) {
                            val motion = LocalMotionConfig.current
                            val haptics = LocalHapticFeedback.current
                            var dragPreviewDest by remember { mutableStateOf<AppDestination?>(null) }
                            val displayActive = dragPreviewDest ?: activeDestination
                            val destinations = AppDestination.entries
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp)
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
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (narrowFallback) {
                                    DockTabItem(AppDestination.OVERVIEW, displayActive == AppDestination.OVERVIEW, true, {
                                        onSelectDestination(AppDestination.OVERVIEW)
                                    }, Modifier.weight(1f))
                                    DockTabItem(AppDestination.ACTIVITY, displayActive == AppDestination.ACTIVITY, true, {
                                        onSelectDestination(AppDestination.ACTIVITY)
                                    }, Modifier.weight(1f))
                                    DockTabItem(AppDestination.PEOPLE, displayActive == AppDestination.PEOPLE, true, {
                                        onSelectDestination(AppDestination.PEOPLE)
                                    }, Modifier.weight(1f))
                                    val moreActive = displayActive == AppDestination.ACCOUNTS || displayActive == AppDestination.PLANS
                                    Column(
                                        modifier =
                                            Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = metrics.minTouchTarget)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(if (moreActive) palette.accentSoft else Color.Transparent)
                                                .clickable(role = Role.Tab, onClick = onOpenMore)
                                                .semantics { contentDescription = "More destinations" }
                                                .padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Icon(
                                            Icons.Filled.MoreHoriz,
                                            contentDescription = null,
                                            tint = if (moreActive) palette.accent else palette.textSecondary,
                                        )
                                        Text(
                                            "More",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (moreActive) palette.accent else palette.textSecondary,
                                            maxLines = 1,
                                        )
                                    }
                                } else {
                                    destinations.forEach { dest ->
                                        DockTabItem(dest, displayActive == dest, true, { onSelectDestination(dest) }, Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (showGlobalAdd) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent)
                                        .clickable(onClick = onQuickAdd)
                                        .semantics { contentDescription = if (isAddSheetOpen) "Close add menu" else "Add entry" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isAddSheetOpen) Icons.Outlined.Close else Icons.Outlined.Add,
                                    contentDescription = null,
                                    tint = palette.onAccent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DockTabItem(
    dest: AppDestination,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val bg by animateColorAsState(if (selected) palette.accentSoft else Color.Transparent, label = "dockPill")
    val tint by animateColorAsState(if (selected) palette.accent else palette.textSecondary, label = "dockTint")

    Column(
        modifier =
            modifier
                .defaultMinSize(minHeight = metrics.minTouchTarget)
                .clip(RoundedCornerShape(22.dp))
                .background(bg)
                .clickable(role = Role.Tab, onClick = onClick)
                .semantics { contentDescription = dest.label }
                .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(destinationIcon(dest, selected), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        if (showLabel) {
            Text(
                text = dest.label,
                style = MaterialTheme.typography.labelSmall,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
