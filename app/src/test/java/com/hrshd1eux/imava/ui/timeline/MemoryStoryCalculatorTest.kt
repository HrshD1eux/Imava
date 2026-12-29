package com.hrshd1eux.imava.ui.timeline

import com.hrshd1eux.imava.testutil.TestMediaFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MemoryStoryCalculatorTest {

    @Test
    fun emptyOrZeroDateItems_returnEmptyStories() {
        assertTrue(MemoryStoryCalculator.generateStories(emptyList()).isEmpty())
        val zeroDates = listOf(
            TestMediaFixtures.photo(id = 1L, dateTaken = 0L),
            TestMediaFixtures.photo(id = 2L, dateTaken = -100L)
        )
        assertTrue(MemoryStoryCalculator.generateStories(zeroDates).isEmpty())
    }

    @Test
    fun onThisDayFromPastYears_createsYearGroupedStories_andExcludesCurrentYear() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val oneYearAgo = today.minusYears(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val twoYearsAgo = today.minusYears(2).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val todayNow = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

        val items = listOf(
            TestMediaFixtures.photo(id = 1L, dateTaken = oneYearAgo),
            TestMediaFixtures.photo(id = 2L, dateTaken = oneYearAgo + 1000L),
            TestMediaFixtures.photo(id = 3L, dateTaken = twoYearsAgo),
            TestMediaFixtures.photo(id = 4L, dateTaken = todayNow)
        )

        val stories = MemoryStoryCalculator.generateStories(items)
        assertEquals(2, stories.size)
        assertEquals("memory_day_${today.year - 1}", stories[0].id)
        assertEquals(2, stories[0].items.size)
        assertEquals("memory_day_${today.year - 2}", stories[1].id)
        assertEquals(1, stories[1].items.size)
    }

    @Test
    fun fallbackHighlights_capsAtFourStories_whenNoThrowbacksExist() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val items = (1..6).map { offset ->
            val ts = today.withDayOfMonth(1).minusMonths(offset.toLong())
                .atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            TestMediaFixtures.photo(id = offset.toLong(), dateTaken = ts)
        }
        val stories = MemoryStoryCalculator.generateStories(items)
        assertTrue("Expected non-empty fallback highlights", stories.isNotEmpty())
        assertTrue("Expected <= 4 fallback stories, got ${stories.size}", stories.size <= 4)
    }
}
