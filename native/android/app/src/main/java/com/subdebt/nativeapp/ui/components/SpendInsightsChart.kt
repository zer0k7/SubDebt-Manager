package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.DomainDailySeriesPoint
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotion
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults
import com.subdebt.nativeapp.ui.theme.SubDebtType
import com.subdebt.nativeapp.ui.util.DisplayFormatters
import kotlin.math.roundToInt

@Composable
fun SpendInsightsChart(
    points: List<DomainDailySeriesPoint>,
    currency: String,
    selectedDate: String,
    onCommitDate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return
    val palette = SubDebtThemeDefaults.palette
    val metrics = SubDebtThemeDefaults.metrics
    val motion = LocalMotionConfig.current
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(metrics.radiusLarge)

    val committedIndex =
        remember(points, selectedDate) {
            points.indexOfFirst { it.date == selectedDate }.takeIf { it >= 0 } ?: points.lastIndex
        }
    var previewIndex by remember { mutableStateOf<Int?>(null) }
    val activeIdx = (previewIndex ?: committedIndex).coerceIn(0, points.lastIndex)
    val activePoint = points[activeIdx]
    val maxVal = remember(points) { points.maxOfOrNull { it.netSpentMinor.coerceAtLeast(0L) }?.coerceAtLeast(1L) ?: 1L }

    fun indexForX(
        x: Float,
        widthPx: Float,
    ): Int {
        if (points.size <= 1 || widthPx <= 0f) return 0
        return ((x / widthPx) * (points.size - 1)).roundToInt().coerceIn(0, points.size - 1)
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(palette.surface, shape)
                .border(BorderStroke(1.dp, palette.divider), shape)
                .padding(metrics.cardPadding)
                .semantics {
                    contentDescription =
                        "Cash flow chart. Selected ${activePoint.date}: ${DisplayFormatters.formatMinorDisplay(
                            activePoint.netSpentMinor,
                            currency,
                        )}"
                },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text =
                        if (previewIndex !=
                            null
                        ) {
                            "Preview · ${DisplayFormatters.formatIsoDate(activePoint.date)}"
                        } else {
                            DisplayFormatters.formatIsoDate(activePoint.date)
                        },
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                Text(
                    text = DisplayFormatters.formatMinorDisplay(activePoint.netSpentMinor, currency),
                    style = SubDebtType.summaryAmount,
                    color = palette.payable,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SubDebtButton("Prev", {
                    val prev = (committedIndex - 1).coerceAtLeast(0)
                    onCommitDate(points[prev].date)
                }, variant = SubDebtButtonVariant.SECONDARY, enabled = committedIndex > 0)
                SubDebtButton("Next", {
                    val next = (committedIndex + 1).coerceAtMost(points.lastIndex)
                    onCommitDate(points[next].date)
                }, variant = SubDebtButtonVariant.SECONDARY, enabled = committedIndex < points.lastIndex)
            }
        }

        val lineColor = palette.accent
        val markerColor = palette.payable
        val guideColor = palette.divider

        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            val idx = indexForX(offset.x, size.width.toFloat())
                            SubDebtMotion.tickOnce(haptics, motion.reduceMotion)
                            onCommitDate(points[idx].date)
                        }
                    }.pointerInput(points) {
                        detectHorizontalDragGestures(
                            onDragCancel = { previewIndex = null },
                            onDragEnd = {
                                val idx = previewIndex
                                previewIndex = null
                                if (idx != null) onCommitDate(points[idx].date)
                            },
                            onHorizontalDrag = { change, _ ->
                                val idx = indexForX(change.position.x, size.width.toFloat())
                                if (idx != previewIndex) {
                                    previewIndex = idx
                                    SubDebtMotion.tickOnce(haptics, motion.reduceMotion)
                                }
                            },
                        )
                    },
        ) {
            val w = size.width
            val h = size.height
            val stepX = if (points.size <= 1) 0f else w / (points.size - 1).toFloat()
            val path = Path()
            points.forEachIndexed { i, p ->
                val x = i * stepX
                val y = h - ((p.netSpentMinor.coerceAtLeast(0L).toFloat() / maxVal.toFloat()) * (h - 14f)) - 7f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lineColor, style = Stroke(width = 3.5f, cap = StrokeCap.Round))

            val markerX = activeIdx * stepX
            val markerY = h - ((activePoint.netSpentMinor.coerceAtLeast(0L).toFloat() / maxVal.toFloat()) * (h - 14f)) - 7f
            drawLine(guideColor, Offset(markerX, 0f), Offset(markerX, h), strokeWidth = 2f)
            drawCircle(markerColor, radius = 7f, center = Offset(markerX, markerY))
        }
    }
}
