package com.subdebt.nativeapp

import androidx.compose.ui.unit.dp
import com.subdebt.nativeapp.ui.adaptive.AdaptiveLayoutSpec
import com.subdebt.nativeapp.ui.adaptive.FoldPosture
import com.subdebt.nativeapp.ui.adaptive.HingeOrientation
import com.subdebt.nativeapp.ui.adaptive.WidthClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutMatrixTest {
    @Test
    fun allElevenMatrixSizesResolveExpectedClassesAndNavigation() {
        val cases =
            listOf(
                Triple(280, 560, WidthClass.VERY_NARROW),
                Triple(320, 480, WidthClass.VERY_NARROW),
                Triple(360, 640, WidthClass.COMPACT),
                Triple(412, 915, WidthClass.COMPACT),
                Triple(480, 320, WidthClass.COMPACT),
                Triple(740, 360, WidthClass.MEDIUM),
                Triple(600, 960, WidthClass.MEDIUM),
                Triple(840, 900, WidthClass.EXPANDED),
                Triple(1024, 768, WidthClass.EXPANDED),
                Triple(1280, 800, WidthClass.LARGE),
                Triple(1600, 1000, WidthClass.EXTRA_LARGE),
            )
        for ((w, h, expectedClass) in cases) {
            val spec = AdaptiveLayoutSpec.fromBounds(w.dp, h.dp)
            assertEquals("width=$w", expectedClass, spec.widthClass)
            assertEquals("compactHeight=$h", h < 480, spec.isCompactHeight)
            assertEquals("fullScreenEditor=$h", h < 480, spec.useFullScreenEditor)
            assertEquals("rail=${w}x$h", w >= 600 || h < 480, spec.useNavigationRail)
            assertEquals("twoPane=${w}x$h", w >= 840, spec.useTwoPane)
        }
    }

    @Test
    fun breakpointsImmediatelyBelowAndAtBoundary() {
        assertEquals(WidthClass.VERY_NARROW, AdaptiveLayoutSpec.fromBounds(359.dp, 800.dp).widthClass)
        assertEquals(WidthClass.COMPACT, AdaptiveLayoutSpec.fromBounds(360.dp, 800.dp).widthClass)
        assertEquals(WidthClass.COMPACT, AdaptiveLayoutSpec.fromBounds(599.dp, 800.dp).widthClass)
        assertEquals(WidthClass.MEDIUM, AdaptiveLayoutSpec.fromBounds(600.dp, 800.dp).widthClass)
        assertEquals(WidthClass.MEDIUM, AdaptiveLayoutSpec.fromBounds(839.dp, 800.dp).widthClass)
        assertEquals(WidthClass.EXPANDED, AdaptiveLayoutSpec.fromBounds(840.dp, 800.dp).widthClass)
        assertEquals(WidthClass.EXPANDED, AdaptiveLayoutSpec.fromBounds(1199.dp, 800.dp).widthClass)
        assertEquals(WidthClass.LARGE, AdaptiveLayoutSpec.fromBounds(1200.dp, 800.dp).widthClass)
        assertEquals(WidthClass.LARGE, AdaptiveLayoutSpec.fromBounds(1599.dp, 800.dp).widthClass)
        assertEquals(WidthClass.EXTRA_LARGE, AdaptiveLayoutSpec.fromBounds(1600.dp, 800.dp).widthClass)
    }

    @Test
    fun bookModeAndTabletopPosturesDetected() {
        val book =
            FoldPosture(
                isSeparatingOrOccluding = true,
                orientation = HingeOrientation.VERTICAL,
                isBookMode = true,
                hingeStartDp = 380.dp,
                hingeEndDp = 404.dp,
                hingeThicknessDp = 24.dp,
            )
        val bookSpec = AdaptiveLayoutSpec.fromBounds(784.dp, 900.dp, book)
        assertTrue(bookSpec.useTwoPane)

        val tabletop =
            FoldPosture(
                isSeparatingOrOccluding = true,
                orientation = HingeOrientation.HORIZONTAL,
                isTabletop = true,
                hingeStartDp = 380.dp,
                hingeEndDp = 404.dp,
                hingeThicknessDp = 24.dp,
            )
        val tableSpec = AdaptiveLayoutSpec.fromBounds(700.dp, 780.dp, tabletop)
        assertFalse(tableSpec.useTwoPane)
        assertTrue(tableSpec.foldPosture.isTabletop)
    }
}
