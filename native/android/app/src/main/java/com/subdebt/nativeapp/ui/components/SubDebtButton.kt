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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

enum class SubDebtButtonVariant {
    PRIMARY,
    SECONDARY,
    TONAL,
    TEXT,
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
    leadingIcon: ImageVector? = null,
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
    val scaleMod =
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }.defaultMinSize(minHeight = metrics.minTouchTarget)

    if (variant == SubDebtButtonVariant.TEXT) {
        TextButton(
            onClick = onClick,
            enabled = interactive,
            shape = shape,
            interactionSource = interactionSource,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = modifier.then(scaleMod),
        ) {
            ButtonInnerContent(
                text = text,
                loading = loading,
                leadingIcon = leadingIcon,
                tint = if (interactive) palette.accent else palette.textTertiary,
            )
        }
        return
    }

    val (container: Color, content: Color) =
        when (variant) {
            SubDebtButtonVariant.PRIMARY -> palette.accent to palette.onAccent
            SubDebtButtonVariant.SECONDARY -> palette.surfaceSubtle to palette.textPrimary
            SubDebtButtonVariant.TONAL -> palette.accentSoft to palette.accent
            SubDebtButtonVariant.GAVE -> palette.receivable to palette.onReceivable
            SubDebtButtonVariant.GOT -> palette.payable to palette.onPayable
            SubDebtButtonVariant.DESTRUCTIVE -> palette.payable to palette.onPayable
            SubDebtButtonVariant.TEXT -> Color.Transparent to palette.accent
        }
    val border =
        if (variant == SubDebtButtonVariant.SECONDARY) {
            BorderStroke(0.75.dp, palette.glassBorder)
        } else {
            null
        }

    Button(
        onClick = onClick,
        enabled = interactive,
        shape = shape,
        border = border,
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        interactionSource = interactionSource,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = content,
                disabledContainerColor = palette.neutralBadgeBg,
                disabledContentColor = palette.textTertiary,
            ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.then(scaleMod),
    ) {
        ButtonInnerContent(
            text = text,
            loading = loading,
            leadingIcon = leadingIcon,
            tint = if (interactive) content else palette.textTertiary,
        )
    }
}

@Composable
private fun ButtonInnerContent(
    text: String,
    loading: Boolean,
    leadingIcon: ImageVector?,
    tint: Color,
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = tint,
        )
        Spacer(modifier = Modifier.width(8.dp))
    } else if (leadingIcon != null) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
