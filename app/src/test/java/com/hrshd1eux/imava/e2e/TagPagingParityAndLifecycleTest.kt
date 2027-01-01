package com.hrshd1eux.imava.e2e

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.repository.MediaRepository
import com.hrshd1eux.imava.data.repository.MediaRepositoryImpl
import com.hrshd1eux.imava.testutil.RealInMemoryRoomRule
import com.hrshd1eux.imava.ui.MainViewModel
import com.hrshd1eux.imava.ui.MediaFilterType
import com.hrshd1eux.imava.ui.SortOrder
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression suite covering the #tag -> All duplicate/hidden photo bug AND global tag delete/rename:
 * 1. Cold offset=0 (limit=90) -> offset=90 (limit=60) -> offset=150 (limit=60) with mixed
 *    MediaStore + discovered_media + tied timestamps + overlapping file paths.
 * 2. Custom Room dateTaken override drifting across page boundary.
 * 3. deleteTagFromAllMedia & renameTagAcrossAllMedia across normal, Vault, and Trash rows.
 * 4. Case-insensitive bulkUpdateMediaTags removal & deduplication.
 * 5. MainViewModel setSelectedFilter clears selectedCustomTag & global tag actions clean prefs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagPagingParityAndLifecycleTest {

    @get:Rule
    val roomRule = RealInMemoryRoomRule()

    private lateinit var context: Context
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun photo(id: Long, path: String, dateTaken: Long, bucketId: Long = 1L): MediaItem.Photo =
        MediaItem.Photo(
            id = id,
            uri = Uri.parse(if (id > 0L) "content://media/external/images/media/$id" else "file://$path"),
            path = path,
            mimeType = "image/jpeg",
            dateTaken = dateTaken,
            size = 2048L,
            width = 1080,
            height = 1920,
            bucketId = bucketId,
            bucketName = "Camera"
        )

    @Test
    fun coldPagedLoad_withThirdPartyOverlapAndTiedDates_hasZeroDuplicatesZeroMissing_andPrefersPositiveId() = runBlocking {
        val baseTime = 1_700_000_000_000L
        // 150 MediaStore items, with intentional timestamp ties every 5 items
        val mediaStoreItems = (1L..150L).map { idx ->
            val tiedDate = baseTime - ((idx / 5L) * 10_000L)
            photo(id = idx, path = "/storage/emulated/0/DCIM/Camera/IMG_$idx.jpg", dateTaken = tiedDate)
        }
        // 40 discovered_media items: 15 newer than top MediaStore, 11 overlapping paths with rows 95..105, 14 older
        val overlapping = (95L..105L).map { idx ->
            val p = "/storage/emulated/0/DCIM/Camera/IMG_$idx.jpg"
            photo(id = MediaStoreDataSource.computeStableDiscoveredId(p), path = p, dateTaken = baseTime + 50_000L - idx)
        }
        val newerDiscovered = (1L..15L).map { i ->
            val p = "/storage/emulated/0/WhatsApp/Sent/NEW_$i.jpg"
            photo(id = MediaStoreDataSource.computeStableDiscoveredId(p), path = p, dateTaken = baseTime + 200_000L - i)
        }
        val olderDiscovered = (1L..14L).map { i ->
            val p = "/storage/emulated/0/WhatsApp/Sent/OLD_$i.jpg"
            photo(id = MediaStoreDataSource.computeStableDiscoveredId(p), path = p, dateTaken = baseTime - 900_000L - i)
        }
        val discoveredAll = newerDiscovered + overlapping + olderDiscovered

        val mockDs = mockk<MediaStoreDataSource>(relaxed = true)
        coEvery { mockDs.getSecondaryDiskMedia() } returns discoveredAll
        coEvery { mockDs.ensureDiscoveredMediaLoaded() } returns Unit
        coEvery { mockDs.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } answers {
            val lim = firstArg<Int>()
            val off = secondArg<Int>()
            val sorted = mediaStoreItems.sortedWith(compareByDescending<MediaItem> { it.dateTaken }.thenByDescending { it.id })
            if (lim <= 0) sorted
            else if (off >= sorted.size) emptyList()
            else sorted.subList(off, minOf(sorted.size, off + lim)).toList()
        }

        val repo = MediaRepositoryImpl(context, mockDs, roomRule.database.metadataDao(), roomRule.database.ocrDao())

        // Simulate real PagingConfig(pageSize=60, initialLoadSize=90) on a completely COLD cache
        val page0 = repo.loadMediaPaged(limit = 90, offset = 0, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        val page1 = repo.loadMediaPaged(limit = 60, offset = 90, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        val page2 = repo.loadMediaPaged(limit = 60, offset = 150, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)

        val combined = page0 + page1 + page2
        val expectedUniqueCount = 150 + 15 + 14 // overlapping 11 collapse to positive MediaStore IDs

        assertEquals("Combined pages must contain every unique item once!", expectedUniqueCount, combined.size)
        assertEquals("Duplicate IDs across pages!", combined.size, combined.map { it.id }.toSet().size)
        assertEquals("Duplicate paths across pages!", combined.size, combined.map { it.path.lowercase() }.toSet().size)

        // Verify positive MediaStore _ID won over negative discovered ID for every overlapped file 95..105
        for (idx in 95L..105L) {
            val p = "/storage/emulated/0/DCIM/Camera/IMG_$idx.jpg"
            val match = combined.single { it.path == p }
            assertEquals("Positive MediaStore ID must win for overlapped path $p", idx, match.id)
        }
    }

    @Test
    fun coldPagedLoad_withCustomDateOverride_neverDuplicatesOrHidesAcrossBoundary() = runBlocking {
        val baseTime = 1_700_000_000_000L
        val mediaStoreItems = (1L..120L).map { idx ->
            photo(id = idx, path = "/storage/emulated/0/DCIM/IMG_$idx.jpg", dateTaken = baseTime - idx * 1000L)
        }
        // Shift item #10 into the far past in Room metadata (drift across the offset=90 boundary!)
        roomRule.database.metadataDao().insertOrUpdate(
            MediaMetadataEntity(mediaId = 10L, dateTaken = baseTime - 500_000L, tags = "trip")
        )

        val mockDs = mockk<MediaStoreDataSource>(relaxed = true)
        coEvery { mockDs.getSecondaryDiskMedia() } returns emptyList()
        coEvery { mockDs.ensureDiscoveredMediaLoaded() } returns Unit
        coEvery { mockDs.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } answers {
            val lim = firstArg<Int>()
            val off = secondArg<Int>()
            val sorted = mediaStoreItems.sortedByDescending { it.dateTaken }
            if (lim <= 0) sorted
            else if (off >= sorted.size) emptyList()
            else sorted.subList(off, minOf(sorted.size, off + lim)).toList()
        }

        val repo = MediaRepositoryImpl(context, mockDs, roomRule.database.metadataDao(), roomRule.database.ocrDao())
        val page0 = repo.loadMediaPaged(limit = 90, offset = 0, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        val page1 = repo.loadMediaPaged(limit = 60, offset = 90, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        val combined = page0 + page1

        assertEquals(120, combined.size)
        assertEquals(120, combined.map { it.id }.toSet().size)
        assertTrue("Shifted item #10 must land in page1, not vanish!", page1.any { it.id == 10L })
        assertFalse("Shifted item #10 must NOT stay duplicated in page0!", page0.any { it.id == 10L })
    }

    @Test
    fun deleteTagFromAllMedia_removesCaseInsensitivelyAcrossNormalVaultAndTrash_andPreservesMetadata() = runBlocking {
        val dao = roomRule.database.metadataDao()
        dao.insertOrUpdateBatch(
            listOf(
                MediaMetadataEntity(mediaId = 1L, isFavorite = true, tags = "Trip,family,#TRIP"),
                MediaMetadataEntity(mediaId = 2L, isHidden = true, vaultPath = "/v/2", tags = "trip"),
                MediaMetadataEntity(mediaId = 3L, isTrashed = true, tags = "Beach,Trip"),
                MediaMetadataEntity(mediaId = 4L, tags = "roadtrip") // substring MUST NOT be touched!
            )
        )
        val repo = MediaRepositoryImpl(context, mockk(relaxed = true), dao, roomRule.database.ocrDao())

        val affected = repo.deleteTagFromAllMedia("#trip")
        assertEquals(3, affected)

        val m1 = dao.getMetadataForMedia(1L)!!
        assertEquals("family", m1.tags)
        assertTrue("Deleting tag must preserve isFavorite!", m1.isFavorite)

        val m2 = dao.getMetadataForMedia(2L)!!
        assertEquals("", m2.tags)
        assertTrue("Deleting tag must preserve isHidden!", m2.isHidden)

        val m3 = dao.getMetadataForMedia(3L)!!
        assertEquals("Beach", m3.tags)
        assertTrue("Deleting tag must preserve isTrashed!", m3.isTrashed)

        assertEquals("roadtrip", dao.getMetadataForMedia(4L)!!.tags)
    }

    @Test
    fun renameTagAcrossAllMedia_updatesCaseInsensitivelyAndDeduplicates() = runBlocking {
        val dao = roomRule.database.metadataDao()
        dao.insertOrUpdateBatch(
            listOf(
                MediaMetadataEntity(mediaId = 10L, isFavorite = true, tags = "OldTag,Family"),
                MediaMetadataEntity(mediaId = 11L, tags = "oldtag,newtag,Art")
            )
        )
        val repo = MediaRepositoryImpl(context, mockk(relaxed = true), dao, roomRule.database.ocrDao())

        val affected = repo.renameTagAcrossAllMedia("#OLDTAG", "#NewTag")
        assertEquals(2, affected)

        assertEquals("Family,NewTag", dao.getMetadataForMedia(10L)!!.tags)
        assertTrue(dao.getMetadataForMedia(10L)!!.isFavorite)
        assertEquals("Art,NewTag", dao.getMetadataForMedia(11L)!!.tags)
    }

    @Test
    fun bulkUpdateMediaTags_removesAndDeduplicatesCaseInsensitively() = runBlocking {
        val dao = roomRule.database.metadataDao()
        dao.insertOrUpdate(MediaMetadataEntity(mediaId = 20L, tags = "Trip,#Keep,beach"))
        val repo = MediaRepositoryImpl(context, mockk(relaxed = true), dao, roomRule.database.ocrDao())

        repo.bulkUpdateMediaTags(
            itemIds = setOf(20L),
            tagsToAdd = setOf("#keep", "Summer"),
            tagsToRemove = setOf("trip")
        )

        val updated = dao.getMetadataForMedia(20L)!!.tags
        assertFalse("Case-insensitive remove failed for Trip: $updated", updated.contains("Trip", ignoreCase = true))
        assertTrue("Should retain Keep once: $updated", updated.split(",").count { it.equals("Keep", ignoreCase = true) } == 1)
        assertTrue(updated.contains("Summer"))
        assertTrue(updated.contains("beach"))
    }

    @Test
    fun viewModel_setSelectedFilter_clearsCustomTag_andGlobalTagOpsCleanPrefs() {
        val app = context as Application
        val mockRepo = mockk<MediaRepository>(relaxed = true) {
            every { getMediaFlow(any(), any(), any()) } returns emptyFlow()
            every { getMediaFlowForBuckets(any(), any(), any(), any()) } returns emptyFlow()
            every { getFavoriteMediaFlow() } returns emptyFlow()
            every { getTrashedMediaFlow() } returns emptyFlow()
            every { getHiddenMediaFlow(any(), any()) } returns emptyFlow()
            every { getBucketsFlow() } returns emptyFlow()
            coEvery { getBuckets() } returns emptyList()
            coEvery { deleteTagFromAllMedia("trip") } returns 3
            coEvery { renameTagAcrossAllMedia("beach", "coast") } returns 2
        }
        val galleryPrefs = context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE)
        galleryPrefs.edit()
            .putString("timeline_chip_order", "ALL,PHOTOS,TAG_trip,TAG_beach")
            .putString("timeline_chip_hidden", "TAG_trip")
            .commit()

        val vm = MainViewModel(app, mockRepo, SavedStateHandle())
        vm.setSelectedCustomTag("#trip")
        assertEquals("trip", vm.selectedCustomTag.value)

        vm.setSelectedFilter(MediaFilterType.ALL)
        assertNull("Selecting All MUST clear selectedCustomTag!", vm.selectedCustomTag.value)

        vm.setSelectedCustomTag("trip")
        vm.deleteTagGlobally("trip")
        testDispatcher.scheduler.advanceUntilIdle()
        assertNull(vm.selectedCustomTag.value)
        assertFalse(galleryPrefs.getString("timeline_chip_order", "")!!.contains("TAG_trip", ignoreCase = true))
        assertFalse(galleryPrefs.getString("timeline_chip_hidden", "")!!.contains("TAG_trip", ignoreCase = true))

        vm.setSelectedCustomTag("beach")
        vm.renameTagGlobally("beach", "coast")
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals("coast", vm.selectedCustomTag.value)
        assertTrue(galleryPrefs.getString("timeline_chip_order", "")!!.contains("TAG_coast"))
        assertFalse(galleryPrefs.getString("timeline_chip_order", "")!!.contains("TAG_beach", ignoreCase = true))
    }
}
