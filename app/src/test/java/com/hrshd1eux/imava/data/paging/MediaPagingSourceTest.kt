package com.hrshd1eux.imava.data.paging

import androidx.paging.PagingSource
import com.hrshd1eux.imava.data.media.MediaTypeFilter
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.repository.MediaRepository
import com.hrshd1eux.imava.ui.SortOrder
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPagingSourceTest {

    private val mockRepository = mockk<MediaRepository>(relaxed = true)

    @Test
    fun testLoad_pageZero_loadsInstantlyWithoutCallingGetTotalMediaCount() = runBlocking {
        val mockItems = listOf(
            mockk<MediaItem.Photo>(relaxed = true) { io.mockk.every { id } returns 1L },
            mockk<MediaItem.Photo>(relaxed = true) { io.mockk.every { id } returns 2L }
        )

        coEvery {
            mockRepository.loadMediaPaged(
                limit = 50,
                offset = 0,
                bucketId = null,
                bucketIds = null,
                sortOrder = SortOrder.NEWEST_FIRST,
                mediaType = MediaTypeFilter.ALL
            )
        } returns mockItems

        val pagingSource = MediaPagingSource(
            repository = mockRepository,
            bucketId = null,
            bucketIds = null,
            sortOrder = SortOrder.NEWEST_FIRST,
            mediaType = MediaTypeFilter.ALL
        )

        val params = PagingSource.LoadParams.Refresh<Int>(
            key = null,
            loadSize = 50,
            placeholdersEnabled = false
        )

        val result = pagingSource.load(params)
        assertTrue(result is PagingSource.LoadResult.Page)

        val page = result as PagingSource.LoadResult.Page<Int, MediaItem>
        assertEquals(2, page.data.size)
        assertEquals(null, page.prevKey)
        assertEquals(null, page.nextKey) // since items.size (2) < limit (50)

        // Verify getTotalMediaCount is NEVER called on the fast startup path!
        coVerify(exactly = 0) { mockRepository.getTotalMediaCount(any(), any(), any()) }
        coVerify(exactly = 1) { mockRepository.loadMediaPaged(50, 0, any(), any(), any(), any()) }
    }

    @Test
    fun testPrepend_loadsStrictlyNonOverlappingRange() = runBlocking {
        val mockUri = mockk<android.net.Uri>(relaxed = true)
        val items = (0L until 30L).map { id ->
            MediaItem.Photo(id, mockUri, "/p/$id.jpg", "image/jpeg", 1000L + id, 100L, 100, 100, bucketId = 1L, bucketName = "Camera")
        }
        coEvery {
            mockRepository.loadMediaPaged(limit = 30, offset = 0, bucketId = null, bucketIds = null, sortOrder = SortOrder.NEWEST_FIRST, mediaType = MediaTypeFilter.ALL)
        } returns items

        val pagingSource = MediaPagingSource(mockRepository)
        val result = pagingSource.load(
            PagingSource.LoadParams.Prepend(key = 30, loadSize = 60, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(30, result.data.size)
        assertEquals(null, result.prevKey)
        assertEquals(30, result.nextKey)
        coVerify(exactly = 1) {
            mockRepository.loadMediaPaged(30, 0, null, null, SortOrder.NEWEST_FIRST, MediaTypeFilter.ALL)
        }
    }

    @Test
    fun testLoad_deduplicatesDuplicateIdsWithinPage() = runBlocking {
        val mockUri = mockk<android.net.Uri>(relaxed = true)
        val item1 = MediaItem.Photo(1L, mockUri, "/p/1.jpg", "image/jpeg", 1000L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera")
        val item2 = MediaItem.Photo(2L, mockUri, "/p/2.jpg", "image/jpeg", 900L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera")
        coEvery {
            mockRepository.loadMediaPaged(limit = 60, offset = 0, bucketId = null, bucketIds = null, sortOrder = SortOrder.NEWEST_FIRST, mediaType = MediaTypeFilter.ALL)
        } returns listOf(item1, item1, item2)

        val pagingSource = MediaPagingSource(mockRepository)
        val result = pagingSource.load(
            PagingSource.LoadParams.Refresh(key = 0, loadSize = 60, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf(1L, 2L), result.data.map { it.id })
    }
}
