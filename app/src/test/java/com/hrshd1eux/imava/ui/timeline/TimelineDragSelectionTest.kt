package com.hrshd1eux.imava.ui.timeline

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineDragSelectionTest {

    @Test
    fun resolveHitMediaIndex_hitsTileInsideRectAndAcrossSpacingGaps() {
        val tiles = listOf(
            DragTileBounds(index = 1, left = 0f, top = 40f, right = 100f, bottom = 140f),
            DragTileBounds(index = 2, left = 106f, top = 40f, right = 206f, bottom = 140f),
            DragTileBounds(index = 3, left = 212f, top = 40f, right = 312f, bottom = 140f),
            DragTileBounds(index = 5, left = 0f, top = 146f, right = 100f, bottom = 246f)
        )

        // Direct hit inside tile 2
        assertEquals(2, resolveHitMediaIndex(Offset(150f, 90f), tiles))

        // Inside 6px spacing gap closer to tile 2 than tile 1
        assertEquals(2, resolveHitMediaIndex(Offset(104f, 90f), tiles))

        // Above top edge snaps to first visible tile during top auto-scroll
        assertEquals(1, resolveHitMediaIndex(Offset(150f, 10f), tiles))

        // Below bottom edge snaps to last visible tile during bottom auto-scroll
        assertEquals(5, resolveHitMediaIndex(Offset(250f, 280f), tiles))

        // Empty visible list returns null
        assertNull(resolveHitMediaIndex(Offset(50f, 50f), emptyList()))
    }

    @Test
    fun computeDragRangeIds_fillsForwardBackwardAndSkipsHeaders() {
        // Indices: 0=Header, 1=Media(10), 2=Media(20), 3=Header, 4=Media(30), 5=Media(40)
        val slotIds = listOf<Long?>(null, 10L, 20L, null, 30L, 40L)
        val idLookup: (Int) -> Long? = { idx -> slotIds.getOrNull(idx) }

        val forward = computeDragRangeIds(slotIds.size, startIndex = 1, endIndex = 5, mediaIdAt = idLookup)
        assertEquals(setOf(10L, 20L, 30L, 40L), forward)

        val backward = computeDragRangeIds(slotIds.size, startIndex = 5, endIndex = 1, mediaIdAt = idLookup)
        assertEquals(setOf(10L, 20L, 30L, 40L), backward)

        val single = computeDragRangeIds(slotIds.size, startIndex = 2, endIndex = 2, mediaIdAt = idLookup)
        assertEquals(setOf(20L), single)
    }

    @Test
    fun computeUpdatedDragSelection_handlesOvershootShrinkAndDeselectMode() {
        val preExisting = setOf(99L)

        // Select range [10, 20, 30] starting on unselected anchor
        val expanded = computeUpdatedDragSelection(
            preDragSelectedIds = preExisting,
            rangeIds = setOf(10L, 20L, 30L),
            selectMode = true
        )
        assertEquals(setOf(99L, 10L, 20L, 30L), expanded)

        // Pull finger back to [10, 20]: 30 reverts cleanly while preExisting 99 stays selected
        val shrunk = computeUpdatedDragSelection(
            preDragSelectedIds = preExisting,
            rangeIds = setOf(10L, 20L),
            selectMode = true
        )
        assertEquals(setOf(99L, 10L, 20L), shrunk)

        // Drag-deselect when starting on an already-selected anchor
        val deselected = computeUpdatedDragSelection(
            preDragSelectedIds = setOf(99L, 10L, 20L, 30L),
            rangeIds = setOf(10L, 20L),
            selectMode = false
        )
        assertEquals(setOf(99L, 30L), deselected)
    }
}
