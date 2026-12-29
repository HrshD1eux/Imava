package com.hrshd1eux.imava.core.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoScrubManagerTest {

    private lateinit var context: Context
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        tempDir = File(context.cacheDir, "autoscrub_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun bucketToggleAndPreserveDatePrefs_roundTripProperly() {
        assertFalse(AutoScrubManager.isAutoScrubEnabledForBucket(context, 42L))
        assertTrue(AutoScrubManager.isPreserveCaptureDate(context))

        assertTrue(AutoScrubManager.toggleAutoScrubForBucket(context, 42L))
        assertTrue(AutoScrubManager.isAutoScrubEnabledForBucket(context, 42L))
        assertEquals(setOf("42"), AutoScrubManager.getAutoScrubBucketIds(context))

        assertFalse(AutoScrubManager.toggleAutoScrubForBucket(context, 42L))
        assertFalse(AutoScrubManager.isAutoScrubEnabledForBucket(context, 42L))

        AutoScrubManager.setPreserveCaptureDate(context, false)
        assertFalse(AutoScrubManager.isPreserveCaptureDate(context))
    }

    @Test
    fun executeAutoScrub_returnsZeroWhenDisabled_andSkipsFreshFilesAndVideosAndHidden() = runTest {
        val freshFile = File(tempDir, "fresh.jpg").apply {
            writeBytes(TestMediaFixtures.minimalJpegHeaderBytes())
            setLastModified(System.currentTimeMillis()) // within 3.5s debounce!
        }
        val videoFile = File(tempDir, "vid.mp4").apply {
            writeBytes(ByteArray(128))
            setLastModified(System.currentTimeMillis() - 60_000L)
        }
        val items = listOf(
            TestMediaFixtures.photo(id = 1L, bucketId = 99L, parentPath = tempDir.absolutePath, fileName = freshFile.name, useFileUri = true),
            TestMediaFixtures.video(id = 2L, bucketId = 99L, parentPath = tempDir.absolutePath, fileName = videoFile.name, useFileUri = true),
            TestMediaFixtures.photo(id = 3L, bucketId = 99L, parentPath = tempDir.absolutePath, fileName = "hidden.jpg", isHidden = true, useFileUri = true)
        )

        // No enabled buckets -> 0
        assertEquals(0, AutoScrubManager.executeAutoScrub(context, items))

        // Enable bucket -> fresh file (debounce), video, and hidden item must ALL be skipped
        AutoScrubManager.setAutoScrubEnabledForBucket(context, 99L, true)
        assertEquals(0, AutoScrubManager.executeAutoScrub(context, items))
    }
}
