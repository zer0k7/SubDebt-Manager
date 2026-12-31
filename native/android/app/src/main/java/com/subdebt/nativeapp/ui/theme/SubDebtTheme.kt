package com.subdebt.nativeapp.ui.theme

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.subdebt.nativeapp.data.AccentOption
import com.subdebt.nativeapp.data.AppPreferences
import com.subdebt.nativeapp.data.AppearanceMode
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.ui.components.LocalAccountBrands
import com.subdebt.nativeapp.ui.components.LocalBalanceMask
import com.subdebt.nativeapp.ui.motion.LocalMotionConfig
import com.subdebt.nativeapp.ui.motion.SubDebtMotionConfig

val LocalSubDebtPalette = staticCompositionLocalOf { SubDebtColors.light(AccentOption.TEAL) }
val LocalSubDebtMetrics = staticCompositionLocalOf { SubDebtSpacing.forDensity(AppPreferences().rowDensity) }
val LocalGlassRenderMode = staticCompositionLocalOf { GlassRenderMode.AUTO }
val LocalIsLowRamDevice = staticCompositionLocalOf { false }
val LocalReducedEffects = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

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
            isHardwareAccelerated = LocalView.current.isHardwareAccelerated,
        )
}

@Composable
fun SubDebtTheme(
    preferences: AppPreferences,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val isLowRam =
        remember(context) {
            runCatching {
                (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice ?: false
            }.getOrDefault(false)
        }
    val systemDark = isSystemInDarkTheme()
    val isDark =
        when (preferences.appearanceMode) {
            AppearanceMode.SYSTEM -> systemDark
            AppearanceMode.LIGHT -> false
            AppearanceMode.DARK -> true
            AppearanceMode.AMOLED -> true
        }
    val isAmoled = preferences.appearanceMode == AppearanceMode.AMOLED
    val dynamicAccent = if (preferences.accentOption == AccentOption.DYNAMIC) systemAccent(isDark) else null
    val palette =
        remember(isDark, isAmoled, preferences.accentOption, dynamicAccent) {
            if (isDark) {
                SubDebtColors.dark(preferences.accentOption, isAmoled, dynamicAccent)
            } else {
                SubDebtColors.light(preferences.accentOption, dynamicAccent)
            }
        }
    val metrics = SubDebtSpacing.forDensity(preferences.rowDensity)
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    val tonal = palette.accentSoft.compositeOver(palette.surface)
    val colorScheme =
        base.copy(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = tonal,
            onPrimaryContainer = palette.accent,
            secondary = palette.accent,
            tertiary = palette.receivable,
            onTertiary = palette.onReceivable,
            onSecondary = palette.onAccent,
            secondaryContainer = tonal,
            onSecondaryContainer = palette.accent,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.background,
            surfaceContainerLow = palette.surface,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceElevated,
            surfaceContainerHighest = palette.surfaceSubtle,
            surfaceTint = Color.Transparent,
            error = palette.payable,
            onError = palette.onPayable,
            errorContainer = palette.payableSoft.compositeOver(palette.surface),
            onErrorContainer = palette.payable,
            outline = palette.textTertiary,
            outlineVariant = palette.divider,
        )
    if (!view.isInEditMode) {
        SideEffect {
            val activity = context.findActivity() ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(
        LocalSubDebtPalette provides palette,
        LocalAccountBrands provides preferences.accountBrands,
        LocalBalanceMask provides preferences.privacyMaskEnabled,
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

@Composable
internal fun systemAccent(isDark: Boolean): Color? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration, isDark) {
        runCatching {
            if (isDark) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
        }.getOrNull()
    }
}
