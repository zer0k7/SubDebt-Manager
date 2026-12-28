package com.subdebt.nativeapp.ui.motion

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

data class SubDebtMotionConfig(
    val reduceMotion: Boolean = false,
)

val LocalMotionConfig = staticCompositionLocalOf { SubDebtMotionConfig() }

object SubDebtMotion {
    const val PRESS_MS = 110
    const val SMALL_STATE_MS = 180
    const val SPATIAL_MS = 260
    const val SWIPE_REVEAL_THRESHOLD_FRACTION = 0.42f
    const val PRESS_SCALE = 0.975f

    fun pressTween(reduceMotion: Boolean): TweenSpec<Float> =
        tween(durationMillis = if (reduceMotion) 0 else PRESS_MS, easing = FastOutSlowInEasing)

    fun stateTween(reduceMotion: Boolean): TweenSpec<Float> =
        tween(durationMillis = if (reduceMotion) 60 else SMALL_STATE_MS, easing = FastOutSlowInEasing)

    fun spatialTween(reduceMotion: Boolean): TweenSpec<Float> =
        tween(durationMillis = if (reduceMotion) 60 else SPATIAL_MS, easing = FastOutSlowInEasing)

    fun settleSpring(reduceMotion: Boolean): SpringSpec<Float> =
        if (reduceMotion) {
            spring(stiffness = Spring.StiffnessHigh, dampingRatio = Spring.DampingRatioNoBouncy)
        } else {
            spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
        }

    fun tickOnce(
        haptics: HapticFeedback,
        reduceMotion: Boolean,
    ) {
        if (!reduceMotion) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}
