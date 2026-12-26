package com.hrshd1eux.imava.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditPipelineTest {

    @Test
    fun testHasModifications_defaultIsFalse() {
        val pipeline = PhotoEditPipeline()
        assertFalse(pipeline.hasModifications())
    }

    @Test
    fun testHasModifications_rotationIsTrue() {
        val pipeline = PhotoEditPipeline(rotationDegrees = 90f)
        assertTrue(pipeline.hasModifications())
    }

    @Test
    fun testHasModifications_colorTuningIsTrue() {
        val pipeline = PhotoEditPipeline(contrast = 1.2f)
        assertTrue(pipeline.hasModifications())
    }

    @Test
    fun testCalculateFittedDimensions_tallScreenshotInWideViewport_constrainsByHeight() {
        // 9:21 portrait screenshot inside a 800x400 landscape container must not exceed height 400
        val (w, h) = calculateFittedDimensions(maxWidth = 800f, maxHeight = 400f, aspectRatio = 9f / 21f)
        assertEquals(400f, h, 0.01f)
        assertEquals(400f * (9f / 21f), w, 0.01f)
    }

    @Test
    fun testCalculateFittedDimensions_widePanoramaInPortraitViewport_constrainsByWidth() {
        val (w, h) = calculateFittedDimensions(maxWidth = 360f, maxHeight = 640f, aspectRatio = 2f)
        assertEquals(360f, w, 0.01f)
        assertEquals(180f, h, 0.01f)
    }

    @Test
    fun testCalculateFittedDimensions_invalidAspect_fallsBackSafelyToSquare() {
        val (w, h) = calculateFittedDimensions(maxWidth = 500f, maxHeight = 300f, aspectRatio = Float.NaN)
        assertEquals(300f, w, 0.01f)
        assertEquals(300f, h, 0.01f)
    }
}
