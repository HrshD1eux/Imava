package com.hrshd1eux.imava.data.paging

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.hrshd1eux.imava.data.media.MediaTypeFilter
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.repository.MediaRepository

class MediaPagingSource(
    private val repository: MediaRepository,
    private val bucketId: Long? = null,
    private val bucketIds: List<Long>? = null,
    private val sortOrder: com.hrshd1eux.imava.ui.SortOrder = com.hrshd1eux.imava.ui.SortOrder.NEWEST_FIRST,
    private val mediaType: MediaTypeFilter = MediaTypeFilter.ALL
) : PagingSource<Int, MediaItem>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MediaItem> {
        val rawKey = (params.key ?: 0).coerceAtLeast(0)
        val requestedLoadSize = params.loadSize.coerceAtLeast(0)

        return try {
            if (params is LoadParams.Prepend) {
                if (rawKey <= 0 || requestedLoadSize <= 0) {
                    return LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
                }
                val actualOffset = (rawKey - requestedLoadSize).coerceAtLeast(0)
                val actualLimit = rawKey - actualOffset
                val items = repository.loadMediaPaged(
                    limit = actualLimit,
                    offset = actualOffset,
                    bucketId = bucketId,
                    bucketIds = bucketIds,
                    sortOrder = sortOrder,
                    mediaType = mediaType
                ).distinctBy { it.id }
                val prevKey = if (actualOffset == 0 || items.isEmpty()) null else actualOffset
                LoadResult.Page(
                    data = items,
                    prevKey = prevKey,
                    nextKey = rawKey
                )
            } else {
                val items = repository.loadMediaPaged(
                    limit = requestedLoadSize,
                    offset = rawKey,
                    bucketId = bucketId,
                    bucketIds = bucketIds,
                    sortOrder = sortOrder,
                    mediaType = mediaType
                ).distinctBy { it.id }
                val nextKey = if (items.size < requestedLoadSize) null else rawKey + items.size
                val prevKey = if (rawKey == 0) null else rawKey

                LoadResult.Page(
                    data = items,
                    prevKey = prevKey,
                    nextKey = nextKey
                )
            }
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, MediaItem>): Int? {
        return state.anchorPosition?.let { anchorPosition ->
            val pageSize = state.config.pageSize.coerceAtLeast(1)
            val anchorPage = state.closestPageToPosition(anchorPosition)
            val approxKey = anchorPage?.prevKey?.plus(pageSize)
                ?: anchorPage?.nextKey?.minus(pageSize)
                ?: return@let null
            if (approxKey <= 0) 0 else (approxKey / pageSize) * pageSize
        }
    }
}
