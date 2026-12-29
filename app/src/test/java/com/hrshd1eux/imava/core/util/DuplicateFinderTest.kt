package com.hrshd1eux.imava.core.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuplicateFinderTest {

    private lateinit var context: Context
    private lateinit var dir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("duplicate_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        dir = File(context.cacheDir, "dup_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun findDuplicates_detectsExactMatches_rejectsSizeCollisions_andRespectsIgnoredPairs() = runTest {
        val payloadA = ByteArray(24_000) { (it % 251).toByte() }
        val payloadB = payloadA.copyOf().also { it[20_000] = (it[20_000].toInt() xor 0xFF).toByte() } // same size & 16KB prefix!

        val f1 = File(dir, "a1.jpg").apply { writeBytes(payloadA) }
        val f2 = File(dir, "a2_highres.jpg").apply { writeBytes(payloadA) }
        val f3 = File(dir, "b_diff_tail.jpg").apply { writeBytes(payloadB) }
        val fEmpty1 = File(dir, "e1.jpg").apply { writeBytes(ByteArray(0)) }
        val fEmpty2 = File(dir, "e2.jpg").apply { writeBytes(ByteArray(0)) }

        val items = listOf(
            TestMediaFixtures.photo(id = 1L, parentPath = dir.absolutePath, fileName = f1.name, size = f1.length(), width = 800, height = 600, useFileUri = true),
            TestMediaFixtures.photo(id = 2L, parentPath = dir.absolutePath, fileName = f2.name, size = f2.length(), width = 2000, height = 1500, useFileUri = true),
            TestMediaFixtures.photo(id = 3L, parentPath = dir.absolutePath, fileName = f3.name, size = f3.length(), width = 2000, height = 1500, useFileUri = true),
            TestMediaFixtures.photo(id = 4L, parentPath = dir.absolutePath, fileName = fEmpty1.name, size = 0L, useFileUri = true),
            TestMediaFixtures.photo(id = 5L, parentPath = dir.absolutePath, fileName = fEmpty2.name, size = 0L, useFileUri = true)
        )

        val groups = DuplicateFinder.findDuplicates(context, items).filter { it.id.startsWith("exact_") }
        assertEquals("Only identical SHA-256 pair (1,2) should match exactly; tail-diff and 0-byte must NOT!", 1, groups.size)
        assertEquals(setOf(1L, 2L), groups.first().items.map { it.id }.toSet())
        assertEquals(2L, groups.first().bestItem.id)

        // Ignore pair (order-independent) and re-scan -> no exact duplicates left
        DuplicateFinder.ignorePair(context, 2L, 1L)
        assertTrue(DuplicateFinder.findDuplicates(context, items).none { it.id.startsWith("exact_") })

        // Single / empty input never crashes
        assertTrue(DuplicateFinder.findDuplicates(context, emptyList()).isEmpty())
        assertTrue(DuplicateFinder.findDuplicates(context, listOf(items.first())).isEmpty())
    }

    @Test
    fun ignoreGroup_ignoresAllCombinations() {
        val i1 = TestMediaFixtures.photo(id = 10L)
        val i2 = TestMediaFixtures.photo(id = 20L)
        val i3 = TestMediaFixtures.photo(id = 30L)
        DuplicateFinder.ignoreGroup(context, DuplicateGroup("g", listOf(i1, i2, i3), i1))
        val ignored = DuplicateFinder.getIgnoredPairs(context)
        assertEquals(setOf("10_20", "10_30", "20_30"), ignored)
    }
}
