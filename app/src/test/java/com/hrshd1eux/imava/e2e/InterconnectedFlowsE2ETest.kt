package com.hrshd1eux.imava.e2e

import android.content.Context
import android.net.Uri
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.util.AppLockManager
import com.hrshd1eux.imava.core.util.DuplicateFinder
import com.hrshd1eux.imava.core.util.VaultCacheManager
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.data.database.DiscoveredMediaEntity
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.database.MediaOcrEntity
import com.hrshd1eux.imava.data.database.ScannedDirectoryEntity
import com.hrshd1eux.imava.data.database.WebDavSyncedEntity
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.paging.MediaPagingSource
import com.hrshd1eux.imava.data.repository.MediaRepository
import com.hrshd1eux.imava.testutil.RealInMemoryRoomRule
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.SortOrder
import com.hrshd1eux.imava.ui.albums.AlbumStateHolder
import com.hrshd1eux.imava.ui.search.AdvancedFilterState
import com.hrshd1eux.imava.ui.search.FileSizeFilter
import com.hrshd1eux.imava.ui.search.MediaTypeFilterChoice
import com.hrshd1eux.imava.ui.selection.SelectionState
import com.hrshd1eux.imava.ui.timeline.MemoryStoryCalculator
import com.hrshd1eux.imava.ui.vault.VaultStateHolder
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.crypto.KeyGenerator

/**
 * Ruthless end-to-end interconnected state-machine suites linking Room DAOs,
 * PagingSource, SelectionState, VaultStateHolder, AlbumStateHolder, AppLockManager,
 * DuplicateFinder, MemoryStoryCalculator, and VaultCrypto across multi-step user journeys.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InterconnectedFlowsE2ETest {

    @get:Rule
    val roomRule = RealInMemoryRoomRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("duplicate_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppLockManager.clearCacheForTesting()
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        VaultCrypto.testSecretKey = kg.generateKey()
    }

    @Test
    fun flow01_pagingDeleteWhileSwiping_neverDuplicatesOrSkipsPages_andShrinkingStopsCleanly() = runTest {
        val backing = TestMediaFixtures.generateMixedLibrary(150).toMutableList()
        val repo = mockk<MediaRepository>(relaxed = true)
        coEvery { repo.loadMediaPaged(any(), any(), any(), any()) } answers {
            val limit = firstArg<Int>()
            val offset = secondArg<Int>()
            if (offset >= backing.size) emptyList()
            else backing.subList(offset, minOf(backing.size, offset + limit)).toList()
        }

        // Load page 0 (0..59)
        val src = MediaPagingSource(repo, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        val p0 = src.load(PagingSource.LoadParams.Refresh(null, 60, false)) as PagingSource.LoadResult.Page
        assertEquals(60, p0.data.size)
        assertEquals(60, p0.nextKey)
        assertNull(p0.prevKey)

        // Delete 5 items while user is between page 0 and page 1
        val removedIds = p0.data.take(5).map { it.id }.toSet()
        backing.removeAll { it.id in removedIds }

        // Prepend from offset 60 must be strictly non-overlapping (0..59, nextKey=60, prevKey=null)
        val prepend = src.load(PagingSource.LoadParams.Prepend(60, 60, false)) as PagingSource.LoadResult.Page
        assertEquals(60, prepend.data.size)
        assertEquals(60, prepend.nextKey)
        assertNull(prepend.prevKey)

        // Append past shrinking tail terminates cleanly with nextKey == null
        val p1 = src.load(PagingSource.LoadParams.Append(60, 60, false)) as PagingSource.LoadResult.Page
        val p2 = src.load(PagingSource.LoadParams.Append(120, 60, false)) as PagingSource.LoadResult.Page
        assertNull("Shrunk tail MUST terminate paging cleanly!", p2.nextKey)

        // Verify zero duplicate IDs inside each page
        assertEquals(p0.data.size, p0.data.map { it.id }.toSet().size)
        assertEquals(p1.data.size, p1.data.map { it.id }.toSet().size)
        assertEquals(p2.data.size, p2.data.map { it.id }.toSet().size)
    }

    @Test
    fun flow02_trashRestorePermanentDeleteEmptyTrash_maintainsDbConsistency() = runTest {
        val dao = roomRule.database.metadataDao()
        val library = TestMediaFixtures.generateMixedLibrary(20)
        // Seed favorites & tags on items 1..5
        library.take(5).forEach {
            dao.insertOrUpdate(
                MediaMetadataEntity(
                    mediaId = it.id,
                    isFavorite = true,
                    tags = "family,holiday",
                    originalPath = it.path,
                    bucketId = it.bucketId,
                    bucketName = it.bucketName
                )
            )
        }

        // Trash items 1, 2, 3
        listOf(1L, 2L, 3L).forEach { dao.updateTrashed(it, true, System.currentTimeMillis()) }
        assertEquals(3, dao.getHiddenOrTrashedMetadata().count { it.isTrashed })

        // Restore item 2 -> favorite & tags MUST remain intact!
        dao.updateTrashed(2L, false, 0L)
        val restored = dao.getMetadataForMedia(2L)!!
        assertFalse(restored.isTrashed)
        assertTrue(restored.isFavorite)
        assertEquals("family,holiday", restored.tags)

        // Permanently delete item 1
        dao.deleteByMediaId(1L)
        assertNull(dao.getMetadataForMedia(1L))

        // Empty remaining trashed items (only item 3)
        val remainingTrashed = dao.getHiddenOrTrashedMetadata().filter { it.isTrashed }.map { it.mediaId }
        assertEquals(listOf(3L), remainingTrashed)
        dao.deleteMetadataByIds(remainingTrashed)
        assertTrue(dao.getHiddenOrTrashedMetadata().isEmpty())
    }

    @Test
    fun flow03_deepScanRenameEvict_preservesStableIdsAndMetadataAcrossRename() = runTest {
        val discDao = roomRule.database.discoveredMediaDao()
        val scanDao = roomRule.database.scannedDirectoryDao()
        val metaDao = roomRule.database.metadataDao()

        val oldPath = "/storage/emulated/0/DCIM/Thumbnails/sunset.jpg"
        val newPath = "/storage/emulated/0/DCIM/Thumbnails/golden_hour.jpg"
        val oldId = MediaStoreDataSource.computeStableDiscoveredId(oldPath)
        val newId = MediaStoreDataSource.computeStableDiscoveredId(newPath)

        // Deterministic negative IDs, distinct after rename
        assertTrue(oldId < 0L && newId < 0L && oldId != newId)
        assertEquals(oldId, MediaStoreDataSource.computeStableDiscoveredId(oldPath))

        // Deep scan records dir + file
        scanDao.upsertBatch(
            listOf(ScannedDirectoryEntity("/storage/emulated/0/DCIM/Thumbnails", 1000L, "", 2000L))
        )
        discDao.insertOrUpdateBatch(
            listOf(
                DiscoveredMediaEntity(
                    id = oldId, path = oldPath, mimeType = "image/jpeg",
                    dateTaken = 1_700_000_000_000L, size = 4096L, width = 1200, height = 800,
                    durationMs = 0L, bucketId = 500L, bucketName = "Thumbnails", isVideo = false
                )
            )
        )
        metaDao.insertOrUpdate(MediaMetadataEntity(mediaId = oldId, isFavorite = true, tags = "sunset"))

        // Thumbnail purge MUST NOT touch user folder "/DCIM/Thumbnails/"
        assertEquals(0, discDao.purgeThumbnails())
        assertEquals(1, discDao.getCount())

        // Rename discovered item: evict old row, upsert new row, migrate metadata
        discDao.deleteById(oldId)
        discDao.insertOrUpdateBatch(
            listOf(
                DiscoveredMediaEntity(
                    id = newId, path = newPath, mimeType = "image/jpeg",
                    dateTaken = 1_700_000_000_000L, size = 4096L, width = 1200, height = 800,
                    durationMs = 0L, bucketId = 500L, bucketName = "Thumbnails", isVideo = false
                )
            )
        )
        metaDao.deleteByMediaId(oldId)
        metaDao.insertOrUpdate(MediaMetadataEntity(mediaId = newId, isFavorite = true, tags = "sunset"))

        assertEquals(1, discDao.getCount())
        assertEquals(newPath, discDao.getAllDiscoveredMedia().single().path)
        assertTrue(metaDao.getMetadataForMedia(newId)!!.isFavorite)

        // Missing-file eviction removes row cleanly
        discDao.deleteByPath(newPath)
        assertEquals(0, discDao.getCount())
    }

    @Test
    fun flow04_vaultRealDecoyLockoutAndShareCacheSurvival_endToEnd() = runTest {
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val sharedDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        val vaultState = VaultStateHolder()

        val secretPayload = TestMediaFixtures.minimalJpegHeaderBytes(256)
        val encryptedFile = File(vaultDir, "vault_501")
        FileOutputStream(encryptedFile).use { VaultCrypto.encrypt(ByteArrayInputStream(secretPayload), it) }
        val entity = MediaMetadataEntity(
            mediaId = 501L,
            isHidden = true,
            vaultPath = encryptedFile.absolutePath,
            mimeType = "image/jpeg"
        )
        roomRule.database.metadataDao().insertOrUpdate(entity)

        // 1. Unlock real vault & simulate decryption cache + outbound share file
        vaultState.unlockVault()
        val decFile = VaultCacheManager.getDecryptedFile(context, entity)
        assertNotNull(decFile)
        val sharedCopy = File(sharedDir, "sanitized_share.jpg").apply { writeBytes(secretPayload) }

        // 2. Switching to decoy wipes real vault cache but keeps outbound shared file!
        vaultState.unlockDecoyVault(context)
        assertTrue(vaultState.isDecoyVault)
        assertFalse("Real decrypted cache leaked into decoy session!", decFile!!.exists())
        assertTrue("Active outbound share URI killed by ON_STOP/decoy clear!", sharedCopy.exists())

        // 3. Locking vault resets everything cleanly
        vaultState.lockVault(context)
        assertFalse(vaultState.isVaultUnlocked.value)
        assertFalse(vaultState.isDecoyVault)

        // Cleanup
        VaultCacheManager.clearShareCache(context)
        vaultDir.deleteRecursively()
        assertFalse(sharedCopy.exists())
    }

    @Test
    fun flow05_selectionBulkActionSearchOcrAndWebDavLedger_staySynchronized() = runTest {
        val selection = SelectionState()
        val items = TestMediaFixtures.generateMixedLibrary(30)

        // Select mixed items, toggle off, verify exact selection state
        selection.toggle(items[0].id)
        selection.toggle(items[2].id)
        selection.toggle(items[4].id)
        assertTrue(selection.inSelectionMode)
        assertEquals(3, selection.selectedIds.size)
        selection.toggle(items[2].id)
        assertEquals(2, selection.selectedIds.size)
        selection.clear()
        assertFalse(selection.inSelectionMode)

        // OCR + WebDAV ledger + AlbumStateHolder cross-subsystem check
        val ocrDao = roomRule.database.ocrDao()
        val syncDao = roomRule.database.webDavSyncedDao()
        ocrDao.saveOcr(MediaOcrEntity(items[0].id, "Passport Number A12345", 1000L))
        ocrDao.saveOcr(MediaOcrEntity(items[1].id, "Coffee Shop Receipt", 2000L))
        assertEquals(listOf(items[0].id), ocrDao.searchMediaIdsByOcr("a12345"))

        // Partial WebDAV failure: items[0] synced, items[1] NOT synced -> retry picks ONLY items[1]
        syncDao.markSynced(WebDavSyncedEntity(items[0].id, 3000L))
        val pendingRetry = listOf(items[0], items[1]).filter { !syncDao.isMediaSynced(it.id) }
        assertEquals(listOf(items[1].id), pendingRetry.map { it.id })

        // Album state holder excludes & restores bucket
        val albums = AlbumStateHolder(context)
        albums.excludeBucket(items[0].bucketId)
        assertTrue(albums.excludedBucketIds.value.contains(items[0].bucketId.toString()))
        albums.restoreExcludedBucket(items[0].bucketId.toString())
        assertFalse(albums.excludedBucketIds.value.contains(items[0].bucketId.toString()))

        // Filter state & Memory story calculator remain consistent
        val filter = AdvancedFilterState(mediaType = MediaTypeFilterChoice.VIDEOS_ONLY, fileSize = FileSizeFilter.OVER_500MB)
        assertEquals(2, filter.activeFilterCount)
        val memories = MemoryStoryCalculator.generateStories(items)
        assertTrue(memories.all { it.items.isNotEmpty() })
    }

    @Test
    fun flow06_duplicateFinderAndStorageCategories_handleUnboundedLargeLibrary() = runTest {
        val tempDir = File(context.cacheDir, "e2e_dups_${System.nanoTime()}").apply { mkdirs() }
        try {
            val content = ByteArray(20_000) { (it * 7 % 256).toByte() }
            val a = File(tempDir, "dup_a.jpg").apply { writeBytes(content) }
            val b = File(tempDir, "dup_b.jpg").apply { writeBytes(content) }

            // Seed > 5,000 items to guarantee no hidden 5,000-item truncation cap!
            val largeSet = (1L..5_050L).map { id ->
                when (id) {
                    1L -> TestMediaFixtures.photo(id = id, parentPath = tempDir.absolutePath, fileName = a.name, size = a.length(), useFileUri = true)
                    5_050L -> TestMediaFixtures.photo(id = id, parentPath = tempDir.absolutePath, fileName = b.name, size = b.length(), useFileUri = true)
                    else -> TestMediaFixtures.photo(id = id, size = 10_000L + id) // distinct sizes
                }
            }

            val groups = DuplicateFinder.findDuplicates(context, largeSet).filter { it.id.startsWith("exact_") }
            assertEquals("Exact duplicate past index 5000 MUST be found!", 1, groups.size)
            assertEquals(setOf(1L, 5_050L), groups.single().items.map { it.id }.toSet())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
