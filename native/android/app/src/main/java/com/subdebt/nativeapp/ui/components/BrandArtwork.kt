package com.subdebt.nativeapp.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.subdebt.nativeapp.R
import com.subdebt.nativeapp.brands.BrandEntry
import com.subdebt.nativeapp.ui.theme.ContrastUtils
import com.subdebt.nativeapp.ui.theme.SubDebtThemeDefaults

@Composable
fun BrandArtwork(
    brand: BrandEntry,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val palette = SubDebtThemeDefaults.palette
    val shape = RoundedCornerShape((size.value * 0.26f).dp)
    if (brand.drawableRes != null) {
        val isCircularPlate = brand.drawableRes == R.drawable.ic_brand_telegram
        Box(
            modifier =
                modifier
                    .size(size)
                    .clip(shape)
                    .background(if (isCircularPlate) Color.White else palette.surface)
                    .border(1.dp, palette.divider, shape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = brand.drawableRes),
                contentDescription = brand.displayName,
                contentScale = ContentScale.Fit,
                colorFilter = null,
                modifier = Modifier.size(if (isCircularPlate) size * 0.8f else size),
            )
        }
    } else {
        val bgColor = Color(brand.badgeBgHex)
        val configuredFg = Color(brand.badgeFgHex)
        val fgColor =
            if (brand.badgeFgHex != 0L && ContrastUtils.contrastRatio(configuredFg, bgColor) >= 4.5) {
                configuredFg
            } else {
                ContrastUtils.bestForegroundOn(bgColor)
            }
        val fontSize =
            when {
                brand.monogram.length >= 4 -> (size.value * 0.24f).sp
                brand.monogram.length == 3 -> (size.value * 0.28f).sp
                else -> (size.value * 0.36f).sp
            }
        Box(
            modifier =
                modifier
                    .size(size)
                    .clip(shape)
                    .background(bgColor)
                    .border(1.dp, palette.divider, shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = brand.monogram,
                color = fgColor,
                modifier = Modifier.clearAndSetSemantics { contentDescription = brand.displayName },
                fontSize = fontSize / LocalDensity.current.fontScale.coerceAtLeast(1f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
