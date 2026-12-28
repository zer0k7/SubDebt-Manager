package com.subdebt.nativeapp.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import kotlin.math.roundToInt

@Composable
fun SwipeActionRow(
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val motion = LocalMotionConfig.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val revealWidthPx = with(density) { 108.dp.toPx() }
    val dirSign = if (isRtl) 1f else -1f

    var dragOffset by remember { mutableFloatStateOf(0f) }
    var isRevealed by remember { mutableStateOf(false) }
    val targetOffset = if (isRevealed) dirSign * revealWidthPx else 0f
    val animatedOffset by animateFloatAsState(
        targetValue = if (dragOffset != 0f) dragOffset else targetOffset,
        animationSpec = SubDebtMotion.settleSpring(motion.reduceMotion),
        label = "swipe_reveal",
    )

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics {
                    customActions =
                        listOf(
                            CustomAccessibilityAction(actionLabel) {
                                onAction()
                                true
                            },
                        )
                },
    ) {
        if (isRevealed || dragOffset != 0f) {
            Row(
                modifier =
                    Modifier
                        .align(if (isRtl) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        isRevealed = false
                        dragOffset = 0f
                        onAction()
                    },
                    modifier = Modifier.defaultMinSize(minWidth = metrics.minTouchTarget, minHeight = metrics.minTouchTarget),
                ) {
                    Text(actionLabel, color = palette.accent)
                }
            }
        }
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                    .pointerInput(isRtl, revealWidthPx) {
                        detectHorizontalDragGestures(
                            onDragCancel = {
                                dragOffset = 0f
                                isRevealed = false
                            },
                            onDragEnd = {
                                val progress = kotlin.math.abs(dragOffset) / revealWidthPx
                                val shouldReveal = progress >= SubDebtMotion.SWIPE_REVEAL_THRESHOLD_FRACTION
                                if (shouldReveal && !isRevealed) SubDebtMotion.tickOnce(haptics, motion.reduceMotion)
                                isRevealed = shouldReveal
                                dragOffset = 0f
                            },
                            onHorizontalDrag = { _, delta ->
                                val next = dragOffset + delta
                                dragOffset = if (isRtl) next.coerceIn(0f, revealWidthPx) else next.coerceIn(-revealWidthPx, 0f)
                            },
                        )
                    },
        ) {
            content()
        }
    }
}
