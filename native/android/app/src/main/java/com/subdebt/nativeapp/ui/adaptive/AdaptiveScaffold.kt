package com.subdebt.nativeapp.ui.adaptive

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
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
    privateDock: Boolean = false,
    foldPostureOverride: FoldPosture? = null,
    content: @Composable (AdaptiveLayoutSpec) -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val motion = LocalMotionConfig.current
    val density = LocalDensity.current
    val posture = foldPostureOverride ?: rememberFoldPosture()
    val window = LocalAdaptiveSpec.current
    val split =
        window.useTwoPane &&
            posture.orientation == HingeOrientation.VERTICAL &&
            activeDestination in listOf(AppDestination.PEOPLE, AppDestination.ACCOUNTS, AppDestination.OVERVIEW)
    val area = if (split) Modifier else Modifier.padding(window.singlePanePadding())
    val haptics = LocalHapticFeedback.current
    val select: (AppDestination) -> Unit = {
        if (it != activeDestination) SubDebtMotion.tickOnce(haptics, motion.reduceMotion)
        onSelectDestination(it)
    }
    val add: () -> Unit = {
        SubDebtMotion.tickOnce(haptics, motion.reduceMotion)
        onQuickAdd()
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeVisible = WindowInsets.ime.getBottom(density) > 0

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(
                    palette.background,
                ).then(area)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val spec = AdaptiveLayoutSpec.fromBounds(maxWidth, maxHeight, posture, density.fontScale)
        val role = if (privateDock) GlassSurfaceRole.PRIVATE_SURFACE else GlassSurfaceRole.FLOATING_CONTROL
        val treatment = SubDebtThemeDefaults.resolveGlassTreatment(role, hasBackdropSource = !spec.useNavigationRail)
        val live = treatment == EffectiveGlassTreatment.LIVE_GLASS
        val supportsLiveLayer =
            !spec.useNavigationRail &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !SubDebtThemeDefaults.isLowRamDevice &&
                LocalView.current.isHardwareAccelerated
        val layerBackdrop = if (supportsLiveLayer) rememberLayerBackdrop { drawContent() } else null
        val backdrop = if (live) layerBackdrop else null
        val narrowFallback = spec.useCompactMoreDock

        CompositionLocalProvider(LocalAdaptiveSpec provides spec) {
            if (spec.useNavigationRail) {
                Row(modifier = Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = palette.surface,
                        contentColor = palette.textPrimary,
                        modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))
                        if (showGlobalAdd) {
                            IconButton(
                                onClick = add,
                                modifier =
                                    Modifier
                                        .defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget)
                                        .background(palette.accent, CircleShape),
                            ) {
                                val rot by animateFloatAsState(
                                    targetValue = if (isAddSheetOpen && !motion.reduceMotion) 45f else 0f,
                                    animationSpec = SubDebtMotion.stateTween(motion.reduceMotion),
                                    label = "rail_add_rot",
                                )
                                Icon(
                                    Icons.Outlined.Add,
                                    contentDescription = if (isAddSheetOpen) "Close add menu" else "Add entry",
                                    tint = palette.onAccent,
                                    modifier = Modifier.graphicsLayer { rotationZ = rot },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        AppDestination.entries.forEach { dest ->
                            val selected = activeDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { select(dest) },
                                icon = { Icon(destinationIcon(dest, selected), contentDescription = dest.label) },
                                label =
                                    if (spec.isCompactHeight || spec.fontScale > 1.2f) {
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
                        Spacer(modifier = Modifier.height(12.dp))
                        if (activeDestination != AppDestination.OVERVIEW) {
                            IconButton(
                                onClick = onOpenCustomize,
                                modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                            ) {
                                Icon(Icons.Outlined.Tune, contentDescription = "Settings", tint = palette.textSecondary)
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        AmbientBackdrop()
                        val mod =
                            if (!split && spec.maxContentWidth != Dp.Unspecified) {
                                Modifier.fillMaxHeight().widthIn(max = spec.maxContentWidth).fillMaxWidth()
                            } else {
                                Modifier.fillMaxSize()
                            }
                        Box(modifier = mod) { content(spec) }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    val backdropModifier =
                        if (layerBackdrop != null) {
                            Modifier.layerBackdrop(layerBackdrop)
                        } else {
                            Modifier
                        }
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .then(backdropModifier),
                    ) {
                        AmbientBackdrop()
                        content(spec)
                    }

                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(navBottom + if (imeVisible) 0.dp else metrics.bottomBarReserved)
                            .background(
                                Brush.verticalGradient(
                                    0f to palette.background.copy(alpha = 0f),
                                    0.32f to palette.background.copy(alpha = 0.65f),
                                    0.72f to palette.background,
                                ),
                            ),
                    )
                    AnimatedVisibility(
                        visible = !imeVisible,
                        enter = fadeIn(SubDebtMotion.stateTween(motion.reduceMotion)),
                        exit = fadeOut(SubDebtMotion.stateTween(motion.reduceMotion)),
                        modifier =
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = if (spec.widthDp < 360.dp) 8.dp else 14.dp)
                                .padding(bottom = navBottom + 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GlassSurface(
                                backdrop = backdrop,
                                role = role,
                                shape = RoundedCornerShape(32.dp),
                                shadowElevation = 8.dp,
                                modifier =
                                    Modifier.weight(1f).height(66.dp).testTag("navigation_dock").semantics {
                                        stateDescription =
                                            treatment.label
                                    },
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
                                    targetValue = if (isAddSheetOpen && !motion.reduceMotion) 45f else 0f,
                                    animationSpec = SubDebtMotion.stateTween(motion.reduceMotion),
                                    label = "dock_add_rot",
                                )
                                Box(
                                    modifier =
                                        Modifier
                                            .size(if (spec.widthDp < 300.dp) 54.dp else 62.dp)
                                            .then(
                                                if (!palette.isAmoled) {
                                                    Modifier.shadow(
                                                        elevation = 6.dp,
                                                        shape = CircleShape,
                                                        ambientColor = palette.accent.copy(alpha = 0.35f),
                                                        spotColor = palette.accent.copy(alpha = 0.35f),
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ).clip(CircleShape)
                                            .background(palette.accent)
                                            .border(1.dp, palette.glassHighlightStart, CircleShape)
                                            .clickable(onClick = add)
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
