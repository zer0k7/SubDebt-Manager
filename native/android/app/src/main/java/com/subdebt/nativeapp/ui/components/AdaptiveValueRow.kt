package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp

@Composable
internal fun AdaptiveValueRow(
    label: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        modifier = modifier,
        content = {
            Box { label() }
            Box { value() }
        },
    ) { children, constraints ->
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val number = children[1].measure(loose)
        val remaining = width - number.width - 12.dp.roundToPx()
        val stacked = remaining < (132.dp * fontScale).roundToPx()
        val description = children[0].measure(loose.copy(maxWidth = if (stacked) width else remaining))
        val height = if (stacked) description.height + 4.dp.roundToPx() + number.height else maxOf(number.height, description.height)
        layout(width, height) {
            description.placeRelative(0, if (stacked) 0 else (height - description.height) / 2)
            val x = if (stacked) 0 else width - number.width
            val y = if (stacked) height - number.height else (height - number.height) / 2
            number.placeRelative(x, y)
        }
    }
}
