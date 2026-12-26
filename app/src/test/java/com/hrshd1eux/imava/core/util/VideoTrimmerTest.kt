package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoTrimmerTest {

    @Test
    fun computeRebasedPtsUs_clampsAndRebasesRelativeToAnchorKeyframe() {
        assertEquals(0L, VideoTrimmer.computeRebasedPtsUs(2_500_000L, 2_500_000L))
        assertEquals(1_250_000L, VideoTrimmer.computeRebasedPtsUs(3_750_000L, 2_500_000L))
        // Early audio/B-frame sample just before anchor clamps safely to 0
        assertEquals(0L, VideoTrimmer.computeRebasedPtsUs(2_450_000L, 2_500_000L))
    }

    @Test
    fun parseRotationDegrees_preservesValidPortraitAndLandscapeOrientations() {
        assertEquals(90, VideoTrimmer.parseRotationDegrees("90", 0))
        assertEquals(270, VideoTrimmer.parseRotationDegrees("270", null))
        assertEquals(180, VideoTrimmer.parseRotationDegrees(null, 180))
        assertEquals(270, VideoTrimmer.parseRotationDegrees("-90", null))
        assertEquals(0, VideoTrimmer.parseRotationDegrees("invalid", 45))
    }
}
