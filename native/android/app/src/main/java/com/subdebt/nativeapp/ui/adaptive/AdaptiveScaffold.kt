package com.subdebt.nativeapp.ui.adaptive

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.subdebt.nativeapp.state.AppDestination
import com.subdebt.nativeapp.ui.components.AmbientBackdrop
import com.subdebt.nativeapp.ui.components.GlassSurface
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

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
    val motion = LocalMotionConfig.current
    val density = LocalDensity.current
    val detectedPosture = rememberFoldPosture()
    val posture = foldPostureOverride ?: detectedPosture
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(palette.background)) {
        val spec = AdaptiveLayoutSpec.fromBounds(maxWidth, maxHeight, posture, density.fontScale)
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
                                modifier =
                                    Modifier
                                        .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                                        .background(palette.accentSoft, CircleShape),
                            ) {
                                val rot by animateFloatAsState(
                                    targetValue = if (isAddSheetOpen) 45f else 0f,
                                    animationSpec = SubDebtMotion.stateTween(motion.reduceMotion),
                                    label = "rail_add_rot",
                                )
                                Icon(
                                    Icons.Outlined.Add,
                                    contentDescription = if (isAddSheetOpen) "Close add menu" else "Add entry",
                                    tint = palette.accent,
                                    modifier = Modifier.graphicsLayer { rotationZ = rot },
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
                        AmbientBackdrop()
                        val mod =
                            if (spec.maxContentWidth != Dp.Unspecified) {
                                Modifier.fillMaxHeight().widthIn(max = spec.maxContentWidth).fillMaxWidth()
                            } else {
                                Modifier.fillMaxSize()
                            }
                        Box(modifier = mod) { content(spec) }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                        AmbientBackdrop()
                        content(spec)
                    }

                    AnimatedVisibility(
                        visible = !imeVisible,
                        enter = fadeIn(SubDebtMotion.stateTween(motion.reduceMotion)) + slideInVertically { it / 2 },
                        exit = fadeOut(SubDebtMotion.stateTween(motion.reduceMotion)) + slideOutVertically { it / 2 },
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = navBottom + 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GlassSurface(
                                backdrop = backdrop,
                                shape = RoundedCornerShape(32.dp),
                                shadowElevation = 14.dp,
                                modifier = Modifier.weight(1f).height(64.dp),
                            ) {
                                FloatingDockContent(
                                    activeDestination = activeDestination,
                                    narrowFallback = narrowFallback,
                                    onSelectDestination = onSelectDestination,
                                    onOpenMore = onOpenMore,
                                )
                            }

                            if (showGlobalAdd) {
                                val rot by animateFloatAsState(
                                    targetValue = if (isAddSheetOpen) 45f else 0f,
                                    animationSpec = SubDebtMotion.stateTween(motion.reduceMotion),
                                    label = "dock_add_rot",
                                )
                                Box(
                                    modifier =
                                        Modifier
                                            .size(56.dp)
                                            .then(
                                                if (!palette.isAmoled) {
                                                    Modifier.shadow(
                                                        elevation = 10.dp,
                                                        shape = CircleShape,
                                                        ambientColor = palette.accent.copy(alpha = 0.35f),
                                                        spotColor = palette.accent.copy(alpha = 0.35f),
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ).clip(CircleShape)
                                            .background(palette.accent)
                                            .clickable(onClick = onQuickAdd)
                                            .semantics {
                                                contentDescription = if (isAddSheetOpen) "Close add menu" else "Add entry"
                                            },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = null,
                                        tint = palette.onAccent,
                                        modifier =
                                            Modifier
                                                .size(26.dp)
                                                .graphicsLayer { rotationZ = rot },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
