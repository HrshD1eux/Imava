package com.hrshd1eux.imava.ui.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomStateTest {

    @Test
    fun fitPanBounds_landscapeInPortrait_preventsVerticalLetterboxPanUntilOverflow() {
        val viewport = IntSize(1000, 2000)
        val landscapeAspect = 4f / 3f

        assertEquals(Offset.Zero, calculateFitPanBounds(viewport, landscapeAspect, 1f))

        // At 2x zoom: baseW=1000 -> 2000 (500px overhang each side), baseH=750 -> 1500 (still <= 2000)
        val boundsAt2x = calculateFitPanBounds(viewport, landscapeAspect, 2f)
        assertEquals(500f, boundsAt2x.x, 0.01f)
        assertEquals(0f, boundsAt2x.y, 0.01f)

        // At 3x zoom: baseH=750 -> 2250 (> 2000 => 125px vertical overhang)
        val boundsAt3x = calculateFitPanBounds(viewport, landscapeAspect, 3f)
        assertEquals(1000f, boundsAt3x.x, 0.01f)
        assertEquals(125f, boundsAt3x.y, 0.01f)
    }

    @Test
    fun fitPanBounds_tallPortrait_unlocksHorizontalSwipeWhenNarrowerThanViewport() {
        val viewport = IntSize(1000, 1000)
        val state = ZoomState(initialContentAspectRatio = 0.5f)
        state.updateLayoutSize(viewport)

        // At 1.5x: baseH=1000 -> 1500 (y bound = 250), baseW=500 -> 750 (<= 1000 => x bound = 0)
        state.updateGesture(zoom = 1.5f, pan = Offset.Zero)
        assertEquals(0f, state.computeMaxBounds().x, 0.01f)
        assertEquals(250f, state.computeMaxBounds().y, 0.01f)
        assertFalse(state.canConsumePan(-20f))
        assertFalse(state.canConsumePan(20f))
    }

    @Test
    fun focalZoom_anchorsContentUnderCentroid() {
        val viewport = IntSize(1000, 1000)
        val transform = calculateFocalZoomTransform(
            currentScale = 1f,
            currentOffset = Offset.Zero,
            zoomChange = 2f,
            panChange = Offset.Zero,
            centroid = Offset(250f, 500f),
            layoutSize = viewport,
            minScale = 1f,
            maxScale = 15f,
            maxBoundsProvider = { s -> calculateFitPanBounds(viewport, 1f, s) }
        )

        assertEquals(2f, transform.scale, 0.001f)
        assertEquals(250f, transform.offsetX, 0.01f)
        assertEquals(0f, transform.offsetY, 0.01f)
    }

    @Test
    fun cropPanBounds_widePhotoInPortrait_matchesCropOverflow() {
        val viewport = IntSize(1000, 2000)
        val boundsAt1x = calculateCropPanBounds(viewport, 2f, 1f)
        // baseH=2000, baseW=4000 => (4000 - 1000)/2 = 1500
        assertEquals(1500f, boundsAt1x.x, 0.01f)
        assertEquals(0f, boundsAt1x.y, 0.01f)
    }

    @Test
    fun canConsumePan_handsOffAtHorizontalEdgesAndResumesInward() {
        val state = ZoomState(initialContentAspectRatio = 1f)
        state.updateLayoutSize(IntSize(1000, 1000))
        state.updateGesture(zoom = 2f, pan = Offset.Zero)

        // Centered: pans in both directions
        assertTrue(state.canConsumePan(15f))
        assertTrue(state.canConsumePan(-15f))

        // Dragged to left image edge (positive offsetX = +500): cannot pan right further, can pan left
        state.updateGesture(zoom = 1f, pan = Offset(1000f, 0f))
        assertEquals(500f, state.offsetX, 0.01f)
        assertFalse(state.canConsumePan(10f))
        assertTrue(state.canConsumePan(-10f))

        // Dragged to right image edge (negative offsetX = -500): cannot pan left further, can pan right
        state.updateGesture(zoom = 1f, pan = Offset(-2000f, 0f))
        assertEquals(-500f, state.offsetX, 0.01f)
        assertFalse(state.canConsumePan(-10f))
        assertTrue(state.canConsumePan(10f))
    }

    @Test
    fun doubleTapAndElasticRelease_behavePredictably() {
        val state = ZoomState(maxScale = 15f, minScale = 1f, doubleTapScale = 3f, initialContentAspectRatio = 1f)
        state.updateLayoutSize(IntSize(1000, 1000))

        // Double tap near top-left quarter zooms to 3x and clamps at boundX=1000
        state.handleDoubleTap(Offset(250f, 250f))
        assertEquals(3f, state.scale, 0.01f)
        assertEquals(500f, state.offsetX, 0.01f)
        assertEquals(500f, state.offsetY, 0.01f)

        // Double tap again resets to 1x centered
        state.handleDoubleTap(Offset(500f, 500f))
        assertEquals(1f, state.scale, 0.01f)
        assertEquals(0f, state.offsetX, 0.01f)
        assertEquals(0f, state.offsetY, 0.01f)

        // Elastic under-zoom snaps back to 1f on release
        state.updateGesture(zoom = 0.9f, pan = Offset.Zero, allowElasticBounds = true)
        assertEquals(0.9f, state.scale, 0.01f)
        state.onGestureRelease()
        assertEquals(1f, state.scale, 0.01f)

        // Elastic over-zoom clamps back to maxScale on release
        state.updateGesture(zoom = 16.5f, pan = Offset.Zero, allowElasticBounds = true)
        assertTrue(state.scale > 15f)
        state.onGestureRelease()
        assertEquals(15f, state.scale, 0.01f)
    }
}
