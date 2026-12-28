package com.subdebt.nativeapp.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotionConfig

val LocalSubDebtPalette = staticCompositionLocalOf { SubDebtColors.light(AccentOption.TEAL) }
val LocalSubDebtMetrics = staticCompositionLocalOf { SubDebtSpacing.forDensity(AppPreferences().rowDensity) }
val LocalGlassRenderMode = staticCompositionLocalOf { GlassRenderMode.AUTO }
val LocalIsLowRamDevice = staticCompositionLocalOf { false }
val LocalReducedEffects = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }

object SubDebtThemeDefaults {
    val palette: SubDebtPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalSubDebtPalette.current

    val metrics: SubDebtMetrics
        @Composable
        @ReadOnlyComposable
        get() = LocalSubDebtMetrics.current

    val glassRenderMode: GlassRenderMode
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassRenderMode.current

    val isLowRamDevice: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalIsLowRamDevice.current

    val reducedEffects: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedEffects.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current

    @Composable
    @ReadOnlyComposable
    fun resolveGlassTreatment(
        role: GlassSurfaceRole,
        hasBackdropSource: Boolean,
    ): EffectiveGlassTreatment =
        GlassRenderingPolicy.resolve(
            role = role,
            userMode = LocalGlassRenderMode.current,
            sdkInt = Build.VERSION.SDK_INT,
            isLowRamDevice = LocalIsLowRamDevice.current,
            hasBackdropSource = hasBackdropSource,
            legacyReducedEffects = LocalReducedEffects.current,
        )
}

@Composable
fun SubDebtTheme(
    preferences: AppPreferences,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isLowRam =
        remember(context) {
            runCatching {
                (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice ?: false
            }.getOrDefault(false)
        }
    val isDark =
        when (preferences.appearanceMode) {
            AppearanceMode.SYSTEM -> isSystemInDarkTheme()
            AppearanceMode.LIGHT -> false
            AppearanceMode.DARK -> true
        }
    val palette =
        if (isDark) {
            SubDebtColors.dark(preferences.accentOption)
        } else {
            SubDebtColors.light(preferences.accentOption)
        }
    val metrics = SubDebtSpacing.forDensity(preferences.rowDensity)
    val colorScheme =
        if (isDark) {
            darkColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textSecondary,
                error = palette.payable,
            )
        } else {
            lightColorScheme(
                primary = palette.accent,
                onPrimary = palette.onAccent,
                background = palette.background,
                onBackground = palette.textPrimary,
                surface = palette.surface,
                onSurface = palette.textPrimary,
                surfaceVariant = palette.surfaceElevated,
                onSurfaceVariant = palette.textSecondary,
                error = palette.payable,
            )
        }

    CompositionLocalProvider(
        LocalSubDebtPalette provides palette,
        LocalSubDebtMetrics provides metrics,
        LocalGlassRenderMode provides preferences.glassRenderMode,
        LocalIsLowRamDevice provides isLowRam,
        LocalReducedEffects provides (preferences.glassRenderMode == GlassRenderMode.SOLID || preferences.reducedEffects),
        LocalReduceMotion provides preferences.reduceMotion,
        LocalMotionConfig provides SubDebtMotionConfig(reduceMotion = preferences.reduceMotion),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SubDebtType.materialTypography,
            content = content,
        )
    }
}
