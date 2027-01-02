package com.hrshd1eux.imava.core.util

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AppLockManagerTest {

    private lateinit var backingMap: MutableMap<String, MutableSet<String>>
    private lateinit var mockPrefs: SharedPreferences
    private lateinit var mockEditor: SharedPreferences.Editor
    private lateinit var mockContext: Context

    @Before
    fun setUp() {
        AppLockManager.clearCacheForTesting()
        backingMap = mutableMapOf(
            "locked_bucket_ids" to mutableSetOf("101"),
            "locked_bucket_names" to mutableSetOf("private"),
            "locked_folder_paths" to mutableSetOf()
        )
        mockEditor = mockk(relaxed = true)
        mockPrefs = mockk(relaxed = true)
        mockContext = mockk(relaxed = true)

        every { mockContext.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE) } returns mockPrefs
        every { mockPrefs.edit() } returns mockEditor
        every { mockPrefs.getStringSet(any(), any()) } answers {
            val key = firstArg<String>()
            backingMap[key] ?: secondArg()
        }
        every { mockEditor.putStringSet(any(), any()) } answers {
            val key = firstArg<String>()
            val value = secondArg<Set<String>?>()?.toMutableSet() ?: mutableSetOf()
            backingMap[key] = value
            mockEditor
        }
    }

    @After
    fun tearDown() {
        AppLockManager.clearCacheForTesting()
    }

    @Test
    fun getLockedSnapshot_cachesSharedPreferencesAcrossRepeatedItemChecks() {
        repeat(500) {
            val snapshot = AppLockManager.getLockedSnapshot(mockContext)
            assertTrue(snapshot.isConfiguredLocked(101L, "Private"))
            assertFalse(snapshot.isConfiguredLocked(202L, "Camera"))
        }

        // Initial load reads each key once; subsequent 499 calls hit memory cache directly.
        verify(exactly = 1) { mockPrefs.getStringSet("locked_bucket_ids", any()) }
        verify(exactly = 1) { mockPrefs.getStringSet("locked_bucket_names", any()) }
    }

    @Test
    fun lockAndUnlockAlbum_updatesCacheAndSessionStateImmediately() {
        assertFalse(AppLockManager.isAlbumConfiguredLocked(mockContext, 202L, "Receipts"))

        AppLockManager.lockAlbum(mockContext, 202L, "Receipts", folderPath = null)
        assertTrue(AppLockManager.isAlbumConfiguredLocked(mockContext, 202L, "Receipts"))
        assertTrue(AppLockManager.isAlbumLocked(mockContext, 202L, "Receipts"))

        AppLockManager.markAlbumUnlockedForSession(202L)
        assertFalse(AppLockManager.isAlbumLocked(mockContext, 202L, "Receipts"))

        AppLockManager.unlockAlbum(mockContext, 202L, "Receipts", folderPath = null)
        val snapshot = AppLockManager.getLockedSnapshot(mockContext)
        assertFalse(snapshot.isConfiguredLocked(202L, "Receipts"))
        assertEquals(setOf(101L), snapshot.lockedIds)
    }

    @Test
    fun expectedExternalFlow_suppressesLockWithinWindow_andConsumesCleanly() {
        AppLockManager.markAppUnlocked()
        assertFalse(AppLockManager.isExpectedExternalFlowActive())

        AppLockManager.beginExpectedExternalFlow(durationMs = 60_000L)
        assertTrue(AppLockManager.isExpectedExternalFlowActive())

        AppLockManager.onAppPause()
        AppLockManager.onAppResume()
        assertTrue(AppLockManager.isAppUnlockedForSession())

        assertTrue(AppLockManager.consumeExpectedExternalFlow())
        assertFalse(AppLockManager.isExpectedExternalFlowActive())
        assertFalse(AppLockManager.consumeExpectedExternalFlow())
    }

    @Test
    fun lockedFolderPath_hidesItemsEvenWhenBucketIdOrNameChanges_andNeverMatchesSiblingPrefix() {
        AppLockManager.lockAlbum(
            context = mockContext,
            bucketId = 303L,
            bucketName = "Secret",
            folderPath = "/storage/emulated/0/Pictures/Secret"
        )
        val snapshot = AppLockManager.getLockedSnapshot(mockContext)

        // Same folder path with a different bucketId/bucketName (e.g. after .nomedia re-index) MUST stay hidden
        assertTrue(
            snapshot.isConfiguredLocked(
                bucketId = 999L,
                bucketName = "Unknown",
                path = "/storage/emulated/0/Pictures/Secret/IMG_001.jpg"
            )
        )
        // Sibling folder whose name starts with "Secret" MUST remain visible in Photos
        assertFalse(
            snapshot.isConfiguredLocked(
                bucketId = 404L,
                bucketName = "SecretTrip",
                path = "/storage/emulated/0/Pictures/SecretTrip/IMG_002.jpg"
            )
        )
        // Unlocked custom album MUST remain visible in Photos
        assertFalse(
            snapshot.isConfiguredLocked(
                bucketId = 505L,
                bucketName = "Vacation",
                path = "/storage/emulated/0/Pictures/Vacation/IMG_003.jpg"
            )
        )

        // Unlocking removes the path, name, and id cleanly
        AppLockManager.unlockAlbum(
            context = mockContext,
            bucketId = 303L,
            bucketName = "Secret",
            folderPath = "/storage/emulated/0/Pictures/Secret"
        )
        val unlockedSnapshot = AppLockManager.getLockedSnapshot(mockContext)
        assertFalse(
            unlockedSnapshot.isConfiguredLocked(
                bucketId = 999L,
                bucketName = "Unknown",
                path = "/storage/emulated/0/Pictures/Secret/IMG_001.jpg"
            )
        )
    }
}
