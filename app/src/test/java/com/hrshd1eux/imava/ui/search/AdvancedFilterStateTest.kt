package com.hrshd1eux.imava.ui.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedFilterStateTest {

    @Test
    fun defaultState_isInactiveWithZeroCount() {
        val state = AdvancedFilterState()
        assertFalse(state.isActive)
        assertEquals(0, state.activeFilterCount)
    }

    @Test
    fun combinedFilters_reportAccurateCount_andWhitespaceQueryIsIgnored() {
        val whitespaceOnly = AdvancedFilterState(cameraModelQuery = "   ")
        assertFalse(whitespaceOnly.isActive)
        assertEquals(0, whitespaceOnly.activeFilterCount)

        val full = AdvancedFilterState(
            mediaType = MediaTypeFilterChoice.RAW_DNG,
            fileSize = FileSizeFilter.OVER_10MB,
            resolution = ResolutionFilter.UHD_4K,
            datePreset = DatePreset.CUSTOM,
            customStartDate = 1000L,
            customEndDate = 2000L,
            cameraModelQuery = "Pixel 6 Pro"
        )
        assertTrue(full.isActive)
        assertEquals(5, full.activeFilterCount)

        val customEndOnly = AdvancedFilterState(customEndDate = 5000L)
        assertTrue(customEndOnly.isActive)
    }

    @Test
    fun fileSizeFilterBounds_areStrictlyOrderedAndValid() {
        assertEquals(1024L * 1024L, FileSizeFilter.UNDER_1MB.maxBytes)
        assertEquals(10L * 1024L * 1024L, FileSizeFilter.OVER_10MB.minBytes)
        assertEquals(100L * 1024L * 1024L, FileSizeFilter.OVER_100MB.minBytes)
        assertEquals(500L * 1024L * 1024L, FileSizeFilter.OVER_500MB.minBytes)
        assertEquals(1024L * 1024L * 1024L, FileSizeFilter.OVER_1GB.minBytes)
    }
}
