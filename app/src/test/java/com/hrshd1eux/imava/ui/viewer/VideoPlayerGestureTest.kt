package com.hrshd1eux.imava.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class VideoPlayerGestureTest {

    @Test
    fun accumulateVolumeSteps_aggregatesSmallSlowDeltasSmoothly() {
        var acc = 0f
        var raisedTotal = 0
        // Simulate 120 Hz small upward drags (-6px per event) across threshold 30px
        repeat(10) {
            val (steps, rem) = accumulateVolumeSteps(acc, dragDeltaY = -6f, stepThresholdPx = 30f)
            raisedTotal += steps
            acc = rem
        }
        assertEquals(2, raisedTotal)
        assertEquals(0f, acc, 0.001f)
    }

    @Test
    fun accumulateVolumeSteps_handlesRapidMultiStepAndDirectionReversal() {
        val (upSteps, rem1) = accumulateVolumeSteps(0f, dragDeltaY = -75f, stepThresholdPx = 30f)
        assertEquals(2, upSteps)
        assertEquals(15f, rem1, 0.001f)

        // Pulling downward by +45px cancels +15f remainder and crosses -1 step (-30px -> -1)
        val (downSteps, rem2) = accumulateVolumeSteps(rem1, dragDeltaY = +45f, stepThresholdPx = 30f)
        assertEquals(-1, downSteps)
        assertEquals(0f, rem2, 0.001f)
    }
}
