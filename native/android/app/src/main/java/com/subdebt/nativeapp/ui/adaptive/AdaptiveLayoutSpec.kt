package com.subdebt.nativeapp.ui.adaptive

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

enum class WidthClass {
    VERY_NARROW,
    COMPACT,
    MEDIUM,
    EXPANDED,
    LARGE,
    EXTRA_LARGE,
}

enum class HingeOrientation {
    NONE,
    VERTICAL,
    HORIZONTAL,
}

@Immutable
data class FoldPosture(
    val isSeparatingOrOccluding: Boolean = false,
    val orientation: HingeOrientation = HingeOrientation.NONE,
    val isTabletop: Boolean = false,
    val isBookMode: Boolean = false,
    val hingeStartDp: Dp = 0.dp,
    val hingeEndDp: Dp = 0.dp,
    val hingeThicknessDp: Dp = 0.dp,
)

@Immutable
data class AdaptiveLayoutSpec(
    val widthDp: Dp,
    val heightDp: Dp,
    val fontScale: Float = 1f,
    val widthClass: WidthClass,
    val isCompactHeight: Boolean,
    val useNavigationRail: Boolean,
    val useCompactMoreDock: Boolean,
    val useTwoPane: Boolean,
    val useFullScreenEditor: Boolean,
    val maxContentWidth: Dp,
    val foldPosture: FoldPosture,
) {
    companion object {
        val DEFAULT = fromBounds(412.dp, 915.dp, FoldPosture(), 1f)

        fun fromBounds(
            widthDp: Dp,
            heightDp: Dp,
            foldPosture: FoldPosture = FoldPosture(),
            fontScale: Float = 1f,
        ): AdaptiveLayoutSpec {
            val widthClass =
                when {
                    widthDp < 360.dp -> WidthClass.VERY_NARROW
                    widthDp < 600.dp -> WidthClass.COMPACT
                    widthDp < 840.dp -> WidthClass.MEDIUM
                    widthDp < 1200.dp -> WidthClass.EXPANDED
                    widthDp < 1600.dp -> WidthClass.LARGE
                    else -> WidthClass.EXTRA_LARGE
                }
            val isCompactHeight = heightDp < 480.dp
            val useNavigationRail = widthClass >= WidthClass.MEDIUM || isCompactHeight
            val useCompactMoreDock = !useNavigationRail && (widthDp < 340.dp || (widthDp < 430.dp && fontScale >= 1.5f))
            val useTwoPane = (widthClass >= WidthClass.EXPANDED || foldPosture.isBookMode) && widthDp >= 720.dp
            val maxContentWidth =
                when (widthClass) {
                    WidthClass.LARGE -> 1120.dp
                    WidthClass.EXTRA_LARGE -> 1240.dp
                    WidthClass.EXPANDED -> 1040.dp
                    else -> Dp.Unspecified
                }
            return AdaptiveLayoutSpec(
                widthDp = widthDp,
                heightDp = heightDp,
                fontScale = fontScale,
                widthClass = widthClass,
                isCompactHeight = isCompactHeight,
                useNavigationRail = useNavigationRail,
                useCompactMoreDock = useCompactMoreDock,
                useTwoPane = useTwoPane,
                useFullScreenEditor = isCompactHeight,
                maxContentWidth = maxContentWidth,
                foldPosture = foldPosture,
            )
        }
    }
}

val LocalAdaptiveSpec = staticCompositionLocalOf { AdaptiveLayoutSpec.DEFAULT }

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

@Composable
fun rememberFoldPosture(): FoldPosture {
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = context.findActivity() ?: return FoldPosture()

    return produceState(initialValue = FoldPosture(), activity, density) {
        WindowInfoTracker
            .getOrCreate(activity)
            .windowLayoutInfo(activity)
            .collect { info ->
                val fold =
                    info.displayFeatures
                        .filterIsInstance<FoldingFeature>()
                        .firstOrNull { it.isSeparating || it.occlusionType != FoldingFeature.OcclusionType.NONE }
                value =
                    if (fold == null) {
                        FoldPosture()
                    } else {
                        val bounds = fold.bounds
                        val isVert = fold.orientation == FoldingFeature.Orientation.VERTICAL
                        val isHoriz = fold.orientation == FoldingFeature.Orientation.HORIZONTAL
                        val isHalfOpened = fold.state == FoldingFeature.State.HALF_OPENED
                        with(density) {
                            FoldPosture(
                                isSeparatingOrOccluding = true,
                                orientation = if (isVert) HingeOrientation.VERTICAL else HingeOrientation.HORIZONTAL,
                                isTabletop = isHoriz && isHalfOpened,
                                isBookMode = isVert && isHalfOpened,
                                hingeStartDp = (if (isVert) bounds.left else bounds.top).toDp(),
                                hingeEndDp = (if (isVert) bounds.right else bounds.bottom).toDp(),
                                hingeThicknessDp = (if (isVert) bounds.width() else bounds.height()).toDp(),
                            )
                        }
                    }
            }
    }.value
}
