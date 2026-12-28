package com.subdebt.nativeapp

import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassRenderingPolicy
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import org.junit.Assert.assertEquals
import org.junit.Test

class Phase55GlassPolicyTest {
    @Test
    fun privateAndContentRolesAlwaysStaySolid() {
        listOf(GlassRenderMode.AUTO, GlassRenderMode.LIGHTWEIGHT, GlassRenderMode.SOLID).forEach { mode ->
            assertEquals(
                EffectiveGlassTreatment.SOLID,
                GlassRenderingPolicy.resolve(
                    role = GlassSurfaceRole.PRIVATE_SURFACE,
                    userMode = mode,
                    sdkInt = 35,
                    isLowRamDevice = false,
                    hasBackdropSource = true,
                ),
            )
            assertEquals(
                EffectiveGlassTreatment.SOLID,
                GlassRenderingPolicy.resolve(
                    role = GlassSurfaceRole.CONTENT_GROUP,
                    userMode = mode,
                    sdkInt = 35,
                    isLowRamDevice = false,
                    hasBackdropSource = true,
                ),
            )
        }
    }

    @Test
    fun k6PowerAndroid11AndLowRamUseLightweightGlassWithoutBlur() {
        assertEquals(
            EffectiveGlassTreatment.LIGHTWEIGHT_GLASS,
            GlassRenderingPolicy.resolve(
                role = GlassSurfaceRole.FLOATING_CONTROL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 30,
                isLowRamDevice = false,
                hasBackdropSource = true,
            ),
        )
        assertEquals(
            EffectiveGlassTreatment.LIGHTWEIGHT_GLASS,
            GlassRenderingPolicy.resolve(
                role = GlassSurfaceRole.FLOATING_CONTROL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 34,
                isLowRamDevice = true,
                hasBackdropSource = true,
            ),
        )
    }

    @Test
    fun modernCapableDeviceWithBackdropUsesLiveGlassForFloatingControls() {
        assertEquals(
            EffectiveGlassTreatment.LIVE_GLASS,
            GlassRenderingPolicy.resolve(
                role = GlassSurfaceRole.FLOATING_CONTROL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 34,
                isLowRamDevice = false,
                hasBackdropSource = true,
            ),
        )
        assertEquals(
            EffectiveGlassTreatment.LIVE_GLASS,
            GlassRenderingPolicy.resolve(
                role = GlassSurfaceRole.SELECTED_PILL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 31,
                isLowRamDevice = false,
                hasBackdropSource = true,
            ),
        )
    }

    @Test
    fun legacyReducedEffectsMigratesSafelyToSolid() {
        assertEquals(GlassRenderMode.SOLID, GlassRenderMode.fromKey(null, legacyReducedEffects = true))
        assertEquals(GlassRenderMode.AUTO, GlassRenderMode.fromKey(null, legacyReducedEffects = false))
        assertEquals(GlassRenderMode.LIGHTWEIGHT, GlassRenderMode.fromKey("lightweight", legacyReducedEffects = true))
        assertEquals(
            EffectiveGlassTreatment.SOLID,
            GlassRenderingPolicy.resolve(
                role = GlassSurfaceRole.FLOATING_CONTROL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 34,
                isLowRamDevice = false,
                hasBackdropSource = true,
                legacyReducedEffects = true,
            ),
        )
    }
}
