package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoEditorSavePathTest {

    @Test
    fun `preserves DCIM subfolder for edited copy`() {
        assertEquals(
            "DCIM/Camera",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/DCIM/Camera/IMG_2026.jpg")
        )
    }

    @Test
    fun `preserves top-level DCIM or Pictures directory`() {
        assertEquals(
            "DCIM",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/DCIM/IMG_001.jpg")
        )
        assertEquals(
            "Pictures",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/Pictures/photo.png")
        )
    }

    @Test
    fun `preserves nested Pictures album folder including multi-user and SD storage`() {
        assertEquals(
            "Pictures/My Album",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/Pictures/My Album/shot.webp")
        )
        assertEquals(
            "Pictures/WorkScope",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/10/Pictures/WorkScope/a.jpg")
        )
        assertEquals(
            "DCIM/Trip",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/1A2B-3C4D/DCIM/Trip/b.jpg")
        )
    }

    @Test
    fun `normalizes mixed-case dcim and pictures root segments`() {
        assertEquals(
            "DCIM/Screenshots",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/dcim/Screenshots/cap.png")
        )
        assertEquals(
            "Pictures/Art",
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/pictures/Art/draw.png")
        )
    }

    @Test
    fun `falls back to Pictures Edited for non-public roots or blank paths`() {
        assertEquals(
            PhotoEditorUtils.DEFAULT_EDITED_RELATIVE_PATH,
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/Download/photo.jpg")
        )
        assertEquals(
            PhotoEditorUtils.DEFAULT_EDITED_RELATIVE_PATH,
            PhotoEditorUtils.resolveEditedRelativePath("/storage/emulated/0/WhatsApp/Media/WhatsApp Images/IMG.jpg")
        )
        assertEquals(
            PhotoEditorUtils.DEFAULT_EDITED_RELATIVE_PATH,
            PhotoEditorUtils.resolveEditedRelativePath("")
        )
        assertEquals(
            PhotoEditorUtils.DEFAULT_EDITED_RELATIVE_PATH,
            PhotoEditorUtils.resolveEditedRelativePath("photo.jpg")
        )
    }
}
