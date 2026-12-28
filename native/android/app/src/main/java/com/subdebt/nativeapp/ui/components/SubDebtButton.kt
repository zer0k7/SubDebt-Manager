package com.subdebt.nativeapp.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

enum class SubDebtButtonVariant {
    PRIMARY,
    SECONDARY,
    GAVE,
    GOT,
    DESTRUCTIVE,
}

@Composable
fun SubDebtButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: SubDebtButtonVariant = SubDebtButtonVariant.PRIMARY,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val motion = LocalMotionConfig.current
    val shape = RoundedCornerShape(metrics.radiusMedium)
    val interactive = enabled && !loading
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && interactive && !motion.reduceMotion) SubDebtMotion.PRESS_SCALE else 1f,
        animationSpec = SubDebtMotion.pressTween(motion.reduceMotion),
        label = "btn_press_scale",
    )

    if (variant == SubDebtButtonVariant.SECONDARY) {
        OutlinedButton(
            onClick = onClick,
            enabled = interactive,
            shape = shape,
            interactionSource = interactionSource,
            border = BorderStroke(1.dp, palette.glassBorder),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier =
                modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }.defaultMinSize(minHeight = metrics.minTouchTarget),
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (interactive) palette.textPrimary else palette.textTertiary,
            )
        }
        return
    }

    val (container: Color, content: Color) =
        when (variant) {
            SubDebtButtonVariant.PRIMARY -> palette.accent to palette.onAccent
            SubDebtButtonVariant.GAVE -> palette.receivable to Color.White
            SubDebtButtonVariant.GOT -> palette.payable to Color.White
            SubDebtButtonVariant.DESTRUCTIVE -> palette.payable to Color.White
            SubDebtButtonVariant.SECONDARY -> palette.surface to palette.textPrimary
        }

    Button(
        onClick = onClick,
        enabled = interactive,
        shape = shape,
        interactionSource = interactionSource,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = palette.neutralBadgeBg,
                disabledContentColor = palette.textTertiary,
            ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier =
            modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }.defaultMinSize(minHeight = metrics.minTouchTarget),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = content,
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}
