package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun SubDebtBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val palette = SubDebtThemeDefaults.palette
    Canvas(
        modifier =
            modifier
                .size(size)
                .semantics { contentDescription = "SubDebt mark" },
    ) {
        val w = this.size.width
        val h = this.size.height
        val corner = CornerRadius(w * 0.24f, h * 0.24f)
        drawRoundRect(
            color = palette.accent,
            size = this.size,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = Color(0xFFF5F7F6),
            topLeft = Offset(w * 0.2f, h * 0.22f),
            size = Size(w * 0.6f, h * 0.56f),
            cornerRadius = CornerRadius(w * 0.1f, h * 0.1f),
        )
        drawRoundRect(
            color = palette.accent,
            topLeft = Offset(w * 0.5f, h * 0.41f),
            size = Size(w * 0.34f, h * 0.18f),
            cornerRadius = CornerRadius(w * 0.09f, h * 0.09f),
        )
        drawCircle(
            color = Color(0xFFF5F7F6),
            radius = w * 0.045f,
            center = Offset(w * 0.58f, h * 0.5f),
        )
    }
}
