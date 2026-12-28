package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

enum class BadgeTone {
    RECEIVABLE,
    PAYABLE,
    OVERDUE,
    NEUTRAL,
}

@Composable
fun DirectionBadge(
    label: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val (bg: Color, fg: Color) =
        when (tone) {
            BadgeTone.RECEIVABLE -> palette.receivableSoft to palette.receivable
            BadgeTone.PAYABLE -> palette.payableSoft to palette.payable
            BadgeTone.OVERDUE -> palette.overdueSoft to palette.overdue
            BadgeTone.NEUTRAL -> palette.neutralBadgeBg to palette.neutralBadgeText
        }
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier =
            modifier
                .background(bg, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
