package com.subdebt.nativeapp.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.RowDensity

@Immutable
data class SubDebtMetrics(
    val density: RowDensity,
    val screenHorizontal: Dp = 16.dp,
    val sectionGap: Dp = 20.dp,
    val cardPadding: Dp = 16.dp,
    val rowVerticalPadding: Dp,
    val rowHorizontalPadding: Dp,
    val rowGap: Dp,
    val minTouchTarget: Dp = 48.dp,
    val radiusSmall: Dp = 12.dp,
    val radiusMedium: Dp = 18.dp,
    val radiusLarge: Dp = 26.dp,
    val radiusPill: Dp = 999.dp,
    val glassBlurRadius: Dp = 24.dp,
    val glassLensHeight: Dp = 12.dp,
    val glassLensAmount: Dp = 22.dp,
    val bottomBarReserved: Dp = 108.dp,
)

object SubDebtSpacing {
    fun forDensity(density: RowDensity): SubDebtMetrics =
        when (density) {
            RowDensity.COMFORTABLE ->
                SubDebtMetrics(
                    density = density,
                    rowVerticalPadding = 14.dp,
                    rowHorizontalPadding = 16.dp,
                    rowGap = 10.dp,
                )
            RowDensity.COMPACT ->
                SubDebtMetrics(
                    density = density,
                    rowVerticalPadding = 10.dp,
                    rowHorizontalPadding = 14.dp,
                    rowGap = 6.dp,
                )
        }
}
