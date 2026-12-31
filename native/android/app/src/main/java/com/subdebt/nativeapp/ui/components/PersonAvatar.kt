package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.ui.theme.ContrastUtils
import com.subdebt.nativeapp.ui.theme.SubDebtColors
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import java.util.Locale

private val avatarAccents =
    listOf(
        AccentOption.TEAL,
        AccentOption.BLUE,
        AccentOption.INDIGO,
        AccentOption.EMERALD,
        AccentOption.PURPLE,
        AccentOption.ORANGE,
        AccentOption.ROSE,
        AccentOption.AMBER,
    )

@Composable
fun PersonAvatar(
    name: String,
    seed: String = name,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val initials = remember(name) { extractInitials(name) }
    val index = remember(seed) { (seed.hashCode() and Int.MAX_VALUE) % avatarAccents.size }
    val option = avatarAccents[index]
    val candidateFg = SubDebtColors.readableAccent(option, palette.isDark)
    val bgAlpha = if (palette.isDark) 0.22f else 0.13f
    val bgColor = candidateFg.copy(alpha = bgAlpha).compositeOver(palette.surface)
    val fgColor =
        if (ContrastUtils.contrastRatio(candidateFg, bgColor) >= 4.5) {
            candidateFg
        } else {
            ContrastUtils.bestForegroundOn(bgColor)
        }
    val fontSize = if (size >= 44.dp) 15.sp else 13.sp

    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(bgColor, CircleShape)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = fontSize, fontWeight = FontWeight.SemiBold),
            color = fgColor,
            maxLines = 1,
        )
    }
}

@Composable
fun SettlementRatioBar(
    receivableMinor: Long,
    payableMinor: Long,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
) {
    val palette = SubDebtThemeDefaults.palette
    val recv = receivableMinor.coerceAtLeast(0L)
    val pay = payableMinor.coerceAtLeast(0L)
    val total = recv + pay
    if (total <= 0L) return
    val shape = RoundedCornerShape(999.dp)

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clip(shape)
                .background(palette.surfaceSubtle, shape),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (recv > 0L) {
            Box(
                modifier =
                    Modifier
                        .weight(recv.toFloat() / total.toFloat())
                        .fillMaxHeight()
                        .clip(shape)
                        .background(palette.receivable),
            )
        }
        if (pay > 0L) {
            Box(
                modifier =
                    Modifier
                        .weight(pay.toFloat() / total.toFloat())
                        .fillMaxHeight()
                        .clip(shape)
                        .background(palette.payable),
            )
        }
    }
}

private fun extractInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val raw =
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}"
            parts.size == 1 -> parts[0].take(2)
            else -> "?"
        }
    return raw.uppercase(Locale.getDefault())
}
