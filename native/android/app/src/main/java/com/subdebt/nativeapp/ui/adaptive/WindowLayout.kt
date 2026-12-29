package com.subdebt.nativeapp.ui.adaptive

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
internal fun WindowLayout(
    postureOverride: FoldPosture?,
    content: @Composable () -> Unit,
) {
    val posture = postureOverride ?: rememberFoldPosture()
    BoxWithConstraints(Modifier.fillMaxSize().background(SubDebtThemeDefaults.palette.background)) {
        val spec = AdaptiveLayoutSpec.fromBounds(maxWidth, maxHeight, posture, LocalDensity.current.fontScale)
        CompositionLocalProvider(LocalAdaptiveSpec provides spec, content = content)
    }
}

internal fun AdaptiveLayoutSpec.singlePanePadding(): PaddingValues {
    val fold = foldPosture
    if (!fold.isSeparatingOrOccluding || fold.hingeStartDp <= 0.dp) return PaddingValues()
    val start = fold.hingeStartDp
    val end = fold.hingeEndDp.coerceAtLeast(start + fold.hingeThicknessDp)
    return when {
        fold.orientation == HingeOrientation.HORIZONTAL && end < heightDp ->
            if (heightDp - end >= start) PaddingValues(top = end) else PaddingValues(bottom = heightDp - start)
        fold.orientation == HingeOrientation.VERTICAL && end < widthDp ->
            if (widthDp - end >= start) PaddingValues.Absolute(left = end) else PaddingValues.Absolute(right = widthDp - start)
        else -> PaddingValues()
    }
}

@Composable
internal fun Modifier.destinationEntry(key: Any): Modifier {
    val reduced = LocalMotionConfig.current.reduceMotion
    val progress = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(key) }
    LaunchedEffect(key, reduced) {
        if (key != previous && !reduced) {
            previous = key
            progress.snapTo(0f)
            progress.animateTo(1f, SubDebtMotion.stateTween(false))
        } else {
            previous = key
            progress.snapTo(1f)
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 8.dp.toPx()
    }
}

@Composable
internal fun SplitContent(
    primary: @Composable () -> Unit,
    secondary: @Composable () -> Unit,
) {
    val spec = LocalAdaptiveSpec.current
    val hinge = spec.foldPosture
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var left by remember { mutableStateOf(0.dp) }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned {
            left = with(density) { it.positionInWindow().x.toDp() }
        },
    ) {
        val book = hinge.orientation == HingeOrientation.VERTICAL && hinge.hingeStartDp > left
        val gap = if (book) hinge.hingeThicknessDp.coerceAtLeast(1.dp) else 1.dp
        val start = if (rtl) maxWidth + left - hinge.hingeStartDp - gap else hinge.hingeStartDp - left
        val width = if (book) start.coerceIn(0.dp, maxWidth) else maxWidth * 0.45f
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(width).fillMaxHeight(), contentAlignment = Alignment.Center, content = { primary() })
            Box(Modifier.width(gap).fillMaxHeight().background(SubDebtThemeDefaults.palette.divider))
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center, content = { secondary() })
        }
    }
}
