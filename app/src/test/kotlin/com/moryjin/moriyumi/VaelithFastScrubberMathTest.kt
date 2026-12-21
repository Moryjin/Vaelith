package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.ui.components.VaelithFastScrubberMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaelithFastScrubberMathTest {

    @Test
    fun fractionFromScroll_clampsAndHandlesZeroMax() {
        assertEquals(0f, VaelithFastScrubberMath.fractionFromScroll(10, 0), 0.0001f)
        assertEquals(0f, VaelithFastScrubberMath.fractionFromScroll(-25, 1000), 0.0001f)
        assertEquals(0.5f, VaelithFastScrubberMath.fractionFromScroll(500, 1000), 0.0001f)
        assertEquals(1f, VaelithFastScrubberMath.fractionFromScroll(1500, 1000), 0.0001f)
    }

    @Test
    fun targetOffsetForFraction_mapsEdgesAccurately() {
        assertEquals(0, VaelithFastScrubberMath.targetOffsetForFraction(0f, 2400))
        assertEquals(1200, VaelithFastScrubberMath.targetOffsetForFraction(0.5f, 2400))
        assertEquals(2400, VaelithFastScrubberMath.targetOffsetForFraction(1f, 2400))
        assertEquals(0, VaelithFastScrubberMath.targetOffsetForFraction(0.5f, 0))
    }

    @Test
    fun lazyIndexMapping_respectsVisibleViewport() {
        assertEquals(0.5f, VaelithFastScrubberMath.fractionFromLazy(45, 10, 100), 0.001f)
        assertEquals(0, VaelithFastScrubberMath.targetLazyIndexForFraction(0f, 10, 100))
        assertEquals(90, VaelithFastScrubberMath.targetLazyIndexForFraction(1f, 10, 100))
    }

    @Test
    fun boostFastFlingVelocity_leavesSlowScrollsUntouchedAndBoostsFastFlicks() {
        assertEquals(420f, VaelithFastScrubberMath.boostFastFlingVelocity(420f), 0.001f)
        assertEquals(-650f, VaelithFastScrubberMath.boostFastFlingVelocity(-650f), 0.001f)
        assertTrue(VaelithFastScrubberMath.boostFastFlingVelocity(2000f) > 2500f)
        assertEquals(18_500f, VaelithFastScrubberMath.boostFastFlingVelocity(25_000f), 0.001f)
        assertEquals(-18_500f, VaelithFastScrubberMath.boostFastFlingVelocity(-25_000f), 0.001f)
    }

    @Test
    fun findNearestLineHeading_picksPrecedingHeadingAndFormatsBubble() {
        val headings = listOf(0 to "المقدمة", 40 to "الفصل الأول", 85 to "الخاتمة")
        assertEquals("المقدمة", VaelithFastScrubberMath.findNearestLineHeading(0.1f, 100, headings))
        assertEquals("الفصل الأول", VaelithFastScrubberMath.findNearestLineHeading(0.6f, 100, headings))
        assertEquals("الخاتمة", VaelithFastScrubberMath.findNearestLineHeading(0.95f, 100, headings))
        assertEquals("60% · الفصل الأول", VaelithFastScrubberMath.formatPercentWithContext(0.6f, "الفصل الأول"))
        assertEquals("60%", VaelithFastScrubberMath.formatPercentWithContext(0.6f, null))
        assertEquals("1 / 120", VaelithFastScrubberMath.formatItemCounter(0f, 120))
        assertEquals("120 / 120", VaelithFastScrubberMath.formatItemCounter(1f, 120))
        assertNull(VaelithFastScrubberMath.formatItemCounter(0.5f, 1))
    }
}
