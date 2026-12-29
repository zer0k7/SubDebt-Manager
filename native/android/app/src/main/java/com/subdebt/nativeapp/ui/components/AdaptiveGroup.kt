package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdaptiveGroup(
    columns: Int,
    minCell: Dp,
    modifier: Modifier = Modifier,
    gap: Dp = 8.dp,
    content: @Composable FlowRowScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val count =
            when {
                maxWidth >= (minCell * scale + gap) * columns - gap -> columns
                columns % 2 == 0 && maxWidth >= minCell * (2f * scale) + gap -> 2
                else -> 1
            }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            maxItemsInEachRow = count,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            content = content,
        )
    }
}
