package com.subdebt.nativeapp

import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.data.GlassRenderMode
import com.subdebt.nativeapp.ui.adaptive.AdaptiveLayoutSpec
import com.subdebt.nativeapp.ui.adaptive.FoldPosture
import com.subdebt.nativeapp.ui.adaptive.HingeOrientation
import com.subdebt.nativeapp.ui.adaptive.WidthClass
import com.subdebt.nativeapp.ui.theme.EffectiveGlassTreatment
import com.subdebt.nativeapp.ui.theme.GlassDecisionReason
import com.subdebt.nativeapp.ui.theme.GlassRenderingPolicy
import com.subdebt.nativeapp.ui.theme.GlassSurfaceRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase6AAdaptivePolicyMatrixTest {
    @Test
    fun twelveWindowSizesProduceConsistentLayoutDecisions() {
        val sizes =
            listOf(
                280 to 560,
                320 to 480,
                360 to 640,
                412 to 915,
                480 to 320,
                740 to 360,
                600 to 960,
                802 to 802,
                840 to 900,
                1024 to 768,
                1280 to 800,
                1600 to 1000,
            )
        sizes.forEach { (w, h) ->
            val spec = AdaptiveLayoutSpec.fromBounds(w.dp, h.dp, FoldPosture(), 1f)
            if (w < 600 && h >= 480) assertFalse("Expected dock at ${w}x$h", spec.useNavigationRail)
            if (w >= 600 || h < 480) assertTrue("Expected rail at ${w}x$h", spec.useNavigationRail)
            if (w >= 840) assertTrue("Expected two-pane at ${w}x$h", spec.useTwoPane)
            if (w < 340 && h >= 480) assertTrue("Expected compact More dock at ${w}x$h", spec.useCompactMoreDock)
        }
    }

    @Test
    fun largeFontScaleSwitchesCompactPhoneToMoreDockBeforeClipping() {
        val normal400 = AdaptiveLayoutSpec.fromBounds(400.dp, 880.dp, FoldPosture(), fontScale = 1.0f)
        val large400 = AdaptiveLayoutSpec.fromBounds(400.dp, 880.dp, FoldPosture(), fontScale = 2.0f)
        val medium360 = AdaptiveLayoutSpec.fromBounds(360.dp, 640.dp, FoldPosture(), fontScale = 1.3f)
        val large360 = AdaptiveLayoutSpec.fromBounds(360.dp, 640.dp, FoldPosture(), fontScale = 1.5f)
        assertFalse(normal400.useCompactMoreDock)
        assertTrue(large400.useCompactMoreDock)
        assertFalse(medium360.useCompactMoreDock)
        assertTrue(large360.useCompactMoreDock)
    }

    @Test
    fun layoutAndRenderingCapabilityAreCompletelyIndependent() {
        val wideLowRamLayout = AdaptiveLayoutSpec.fromBounds(1280.dp, 800.dp, FoldPosture(), 1f)
        val wideLowRamGlass =
            GlassRenderingPolicy.decide(
                role = GlassSurfaceRole.FLOATING_CONTROL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 34,
                isLowRamDevice = true,
                isHardwareAccelerated = true,
                hasBackdropSource = true,
            )
        assertTrue(wideLowRamLayout.useTwoPane)
        assertEquals(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, wideLowRamGlass.treatment)
        assertEquals(GlassDecisionReason.LOW_RAM_HINT, wideLowRamGlass.reason)

        val narrowCapableLayout = AdaptiveLayoutSpec.fromBounds(320.dp, 640.dp, FoldPosture(), 1f)
        val narrowCapableGlass =
            GlassRenderingPolicy.decide(
                role = GlassSurfaceRole.FLOATING_CONTROL,
                userMode = GlassRenderMode.AUTO,
                sdkInt = 34,
                isLowRamDevice = false,
                isHardwareAccelerated = true,
                hasBackdropSource = true,
            )
        assertTrue(narrowCapableLayout.useCompactMoreDock)
        assertEquals(EffectiveGlassTreatment.LIVE_GLASS, narrowCapableGlass.treatment)
        assertTrue(narrowCapableGlass.allowBlur)
        assertTrue(narrowCapableGlass.allowRefraction)
    }

    @Test
    fun apiAndHardwareAccelerationBoundariesDecoupleBlurFromRefraction() {
        val api30 = GlassRenderingPolicy.decide(GlassSurfaceRole.FLOATING_CONTROL, GlassRenderMode.AUTO, 30, false, true, true)
        assertEquals(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, api30.treatment)
        assertEquals(GlassDecisionReason.API_BELOW_31, api30.reason)

        val api31 = GlassRenderingPolicy.decide(GlassSurfaceRole.FLOATING_CONTROL, GlassRenderMode.AUTO, 31, false, true, true)
        assertEquals(EffectiveGlassTreatment.LIVE_GLASS, api31.treatment)
        assertTrue(api31.allowBlur)
        assertFalse(api31.allowRefraction)

        val api33 = GlassRenderingPolicy.decide(GlassSurfaceRole.FLOATING_CONTROL, GlassRenderMode.AUTO, 33, false, true, true)
        assertTrue(api33.allowBlur)
        assertTrue(api33.allowRefraction)

        val noHwAccel = GlassRenderingPolicy.decide(GlassSurfaceRole.FLOATING_CONTROL, GlassRenderMode.AUTO, 35, false, false, true)
        assertEquals(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, noHwAccel.treatment)
        assertEquals(GlassDecisionReason.NO_HARDWARE_ACCEL, noHwAccel.reason)

        val noBackdrop = GlassRenderingPolicy.decide(GlassSurfaceRole.FLOATING_CONTROL, GlassRenderMode.AUTO, 35, false, true, false)
        assertEquals(EffectiveGlassTreatment.LIGHTWEIGHT_GLASS, noBackdrop.treatment)
        assertEquals(GlassDecisionReason.NO_BACKDROP, noBackdrop.reason)
    }

    @Test
    fun foldableBookAndTabletopPosturesMapCorrectly() {
        val book =
            AdaptiveLayoutSpec.fromBounds(
                740.dp,
                820.dp,
                FoldPosture(
                    isSeparatingOrOccluding = true,
                    orientation = HingeOrientation.VERTICAL,
                    isBookMode = true,
                    hingeThicknessDp = 20.dp,
                ),
            )
        assertEquals(WidthClass.MEDIUM, book.widthClass)
        assertTrue(book.useTwoPane)
        assertTrue(book.foldPosture.isBookMode)

        val tabletop =
            AdaptiveLayoutSpec.fromBounds(
                700.dp,
                700.dp,
                FoldPosture(
                    isSeparatingOrOccluding = true,
                    orientation = HingeOrientation.HORIZONTAL,
                    isTabletop = true,
                    hingeThicknessDp = 18.dp,
                ),
            )
        assertTrue(tabletop.foldPosture.isTabletop)
    }
}
