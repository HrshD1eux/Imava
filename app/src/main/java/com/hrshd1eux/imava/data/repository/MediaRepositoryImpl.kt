package com.hrshd1eux.imava.data.repository

import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.database.MetadataDao
import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import android.content.Context
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import android.net.Uri
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import com.hrshd1eux.imava.data.media.MediaTypeFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.coroutineScope

@Singleton
class MediaRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStoreDataSource: MediaStoreDataSource,
    private val metadataDao: MetadataDao,
    private val ocrDao: com.hrshd1eux.imava.data.database.OcrDao? = null
) : MediaRepository {

    private suspend fun getMetadataForMediaIdsChunked(ids: List<Long>): List<MediaMetadataEntity> {
        if (ids.isEmpty()) return emptyList()
        return try {
            ids.distinct().chunked(500).flatMap { chunk ->
                metadataDao.getMetadataForMediaIds(chunk)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun deleteMetadataByIdsChunked(ids: List<Long>) {
        if (ids.isEmpty()) return
        ids.chunked(500).forEach { chunk ->
            metadataDao.deleteMetadataByIds(chunk)
        }
    }

    // ── Hidden/Trashed metadata cache ─────────────────────────────────────────
    // getSanitizedHiddenOrTrashedMetadata() is called 2-3x per loadMediaPaged
    // invocation (once for third-party, once for primary, once for the pager page).
    // Cache the result for 5 seconds so a single cold boot sequence never hits
    // Room DB or does File.exists() checks more than once.
    @Volatile private var hiddenTrashedCache: List<MediaMetadataEntity> = emptyList()
    @Volatile private var hiddenTrashedCacheTime: Long = 0L
    private val HIDDEN_TRASHED_CACHE_TTL = 5_000L

    private data class PagedSnapshotKey(
        val bucketId: Long?,
        val bucketIds: List<Long>?,
        val sortOrder: com.hrshd1eux.imava.ui.SortOrder,
        val mediaType: MediaTypeFilter
    )

    private val fullListSnapshotCache = java.util.concurrent.ConcurrentHashMap<PagedSnapshotKey, Pair<Long, List<MediaItem>>>()
    private val FULL_SNAPSHOT_TTL_MS = 60_000L

    private fun invalidateSnapshotCache() {
        fullListSnapshotCache.clear()
    }

    fun invalidateHiddenTrashedCache() {
        hiddenTrashedCacheTime = 0L
        invalidateSnapshotCache()
    }

    private suspend fun getSanitizedHiddenOrTrashedMetadata(): List<MediaMetadataEntity> {
        val now = System.currentTimeMillis()
        if (now - hiddenTrashedCacheTime < HIDDEN_TRASHED_CACHE_TTL) return hiddenTrashedCache

        val list = try { metadataDao.getHiddenOrTrashedMetadata() } catch (_: Exception) { emptyList() }
        if (list.isEmpty()) {
            hiddenTrashedCache = emptyList()
            hiddenTrashedCacheTime = now
            return emptyList()
        }
        val sanitized = list.mapNotNull { meta ->
            if (meta.isTrashed && meta.originalPath.isNotBlank()) {
                val file = java.io.File(meta.originalPath)
                if (file.exists() && file.isFile && file.length() > 0L && !file.name.startsWith(".trashed")) {
                    val filesDirPath = try { context.filesDir?.path } catch (_: Exception) { null }
                    val trashDir = if (!filesDirPath.isNullOrEmpty()) java.io.File(filesDirPath, "imava_trash") else null
                    val hasTrashedCopy = trashDir != null && trashDir.exists() && !trashDir.listFiles { _, name -> name.startsWith("${meta.mediaId}_") }.isNullOrEmpty()
                    // ONLY treat as re-downloaded if there is no copy in imava_trash and the file was modified after being trashed
                    if (!hasTrashedCopy && meta.trashTime > 0L && file.lastModified() > meta.trashTime) {
                        try {
                            metadataDao.updateTrashed(meta.mediaId, false, 0L)
                            cleanupImavaTrashFile(meta.mediaId)
                        } catch (_: Exception) {}
                        return@mapNotNull null
                    }
                }
            }
            meta
        }
        hiddenTrashedCache = sanitized
        hiddenTrashedCacheTime = now
        return sanitized
    }

    private fun cleanupImavaTrashFile(mediaId: Long) {
        try {
            val filesDirPath = try { context.filesDir?.path } catch (_: Exception) { null }
            if (filesDirPath.isNullOrEmpty()) return
            val trashDir = java.io.File(filesDirPath, "imava_trash")
            if (trashDir.exists()) {
                trashDir.listFiles { _, name -> name.startsWith("${mediaId}_") }?.forEach { tf ->
                    try { tf.delete() } catch (_: Exception) {}
                }
            }
        } catch (_: Exception) {}
    }

    // ── Option C: Third-party media cache ──────────────────────────────────────
    // Cache result for 60s to avoid running repeated MediaStore queries
    // on every pager page load and every getTotalMediaCount() call.
    @Volatile private var thirdPartyCache: List<MediaItem> = emptyList()
    @Volatile private var thirdPartyCacheTime: Long = 0L
    @Volatile private var thirdPartyCacheChecked: Boolean = false
    private val THIRD_PARTY_CACHE_TTL = 60_000L // 60 seconds

    private suspend fun getCachedThirdPartyMedia(allowSyncFetch: Boolean = true): List<MediaItem> {
        val now = System.currentTimeMillis()
        if (now - thirdPartyCacheTime < THIRD_PARTY_CACHE_TTL && (thirdPartyCache.isNotEmpty() || thirdPartyCacheChecked)) {
            return thirdPartyCache
        }

        // Fast path: Load discovered_media directly from Room SQLite (~1-2ms first access, 0ms thereafter)
        // with zero File.exists() checks and zero post-boot background crawls.
        mediaStoreDataSource.ensureDiscoveredMediaLoaded()
        val diskItems = mediaStoreDataSource.getSecondaryDiskMedia()
        if (diskItems.isNotEmpty()) {
            thirdPartyCache = diskItems
            thirdPartyCacheTime = now
            thirdPartyCacheChecked = true
            return diskItems
        }

        if (!allowSyncFetch) {
            // Avoid full-device 21-LIKE MediaStore crawls on timeline / empty album opens
            thirdPartyCacheTime = now
            thirdPartyCacheChecked = true
            return thirdPartyCache
        }
        val fresh = try { fetchThirdPartyAppMedia() } catch (_: Exception) { emptyList() }
        thirdPartyCache = fresh
        thirdPartyCacheTime = now
        thirdPartyCacheChecked = true
        return fresh
    }

    // ── Progressive Media Flow ──────────────────────────────────────────────────
    // 1. Emit first 200 items immediately (~30ms) so the grid shows up instantly.
    // 2. Fire the full 5000-item fetch concurrently in a background coroutine with
    //    no delay and no extra count query. The collect lambda checks the channel and
    //    emits the full list as a second emission only if it actually differs.
    // No getTotalMediaCount() call. No 800ms artificial delay. No serial chaining.
    override fun getMediaFlow(bucketId: Long?, sortOrder: com.hrshd1eux.imava.ui.SortOrder, mediaType: MediaTypeFilter): Flow<List<MediaItem>> =
        getMediaFlowForBuckets(bucketId = bucketId, bucketIds = null, sortOrder = sortOrder, mediaType = mediaType)

    override fun getMediaFlowForBuckets(
        bucketId: Long?,
        bucketIds: List<Long>?,
        sortOrder: com.hrshd1eux.imava.ui.SortOrder,
        mediaType: MediaTypeFilter
    ): Flow<List<MediaItem>> {
        val normalizedBucketIds = bucketIds?.takeIf { it.isNotEmpty() }
        return mediaStoreDataSource.observeMediaStore().onStart { emit(Unit) }.flatMapLatest {
            invalidateSnapshotCache()
            kotlinx.coroutines.flow.channelFlow {
                val initialBatch = loadMediaPaged(
                    limit = 200,
                    offset = 0,
                    bucketId = bucketId,
                    bucketIds = normalizedBucketIds,
                    sortOrder = sortOrder,
                    mediaType = mediaType
                )
                send(initialBatch)

                val keyBucketIds = normalizedBucketIds?.distinct()?.sorted()
                val snapshotKey = PagedSnapshotKey(
                    bucketId = if (keyBucketIds == null) bucketId else null,
                    bucketIds = keyBucketIds,
                    sortOrder = sortOrder,
                    mediaType = mediaType
                )
                if (initialBatch.size >= 200 || fullListSnapshotCache[snapshotKey] == null) {
                    coroutineScope {
                        launch {
                            val fullList = loadMediaPaged(
                                limit = Int.MAX_VALUE,
                                offset = 0,
                                bucketId = bucketId,
                                bucketIds = normalizedBucketIds,
                                sortOrder = sortOrder,
                                mediaType = mediaType
                            )
                            if (fullList.size != initialBatch.size || fullList != initialBatch) {
                                send(fullList)
                            }
                        }
                    }
                }
            }
        }.flowOn(Dispatchers.IO)
    }

    private fun effectiveBucketSet(bucketId: Long?, bucketIds: List<Long>?): Set<Long>? =
        when {
            !bucketIds.isNullOrEmpty() -> bucketIds.toSet()
            bucketId != null -> setOf(bucketId)
            else -> null
        }

    private fun normalizeTagToken(raw: String): String =
        raw.trim().removePrefix("#").removePrefix("+").trim()

    private fun normalizePathKey(path: String): String =
        path.trim().lowercase(java.util.Locale.ROOT)

    private fun deduplicateAndSort(items: List<MediaItem>, isAscending: Boolean): List<MediaItem> {
        if (items.isEmpty()) return emptyList()
        val byPathIndex = HashMap<String, Int>(items.size)
        val seenIds = HashSet<Long>(items.size)
        val unique = ArrayList<MediaItem>(items.size)
        for (item in items) {
            if (item.id in seenIds) continue
            val pathKey = if (item.path.isNotBlank()) normalizePathKey(item.path) else ""
            if (pathKey.isNotEmpty()) {
                val existingIdx = byPathIndex[pathKey]
                if (existingIdx != null) {
                    val existing = unique[existingIdx]
                    // Always prefer positive MediaStore _ID over negative discovered FNV-1a ID on path overlap
                    if (existing.id < 0L && item.id > 0L) {
                        seenIds.remove(existing.id)
                        seenIds.add(item.id)
                        unique[existingIdx] = item
                    }
                    continue
                }
                byPathIndex[pathKey] = unique.size
            }
            seenIds.add(item.id)
            unique.add(item)
        }
        return if (isAscending) {
            unique.sortedWith(compareBy<MediaItem> { it.dateTaken }.thenBy { it.id })
        } else {
            unique.sortedWith(compareByDescending<MediaItem> { it.dateTaken }.thenByDescending { it.id })
        }
    }

    private suspend fun getCleanedThirdPartyMedia(
        bucketId: Long?,
        mediaType: MediaTypeFilter,
        allowSyncFetch: Boolean = true,
        bucketIds: List<Long>? = null
    ): List<MediaItem> {
        val raw = getCachedThirdPartyMedia(allowSyncFetch) // Option C: use cache instead of always fetching
        val filtered = when (mediaType) {
            MediaTypeFilter.ALL -> raw
            MediaTypeFilter.IMAGES -> raw.filterIsInstance<MediaItem.Photo>()
            MediaTypeFilter.VIDEOS -> raw.filterIsInstance<MediaItem.Video>()
        }
        val bucketSet = effectiveBucketSet(bucketId, bucketIds)
        val relevant = if (bucketSet != null) filtered.filter { it.bucketId in bucketSet } else filtered
        if (relevant.isEmpty()) return emptyList()

        val ids = relevant.map { it.id }
        val metaList = getMetadataForMediaIdsChunked(ids)
        val metaMap = metaList.associateBy { it.mediaId }

        val hiddenOrTrashedMeta = getSanitizedHiddenOrTrashedMetadata()
        val trashedPaths = hiddenOrTrashedMeta.filter { it.isTrashed && it.originalPath.isNotBlank() }.map { it.originalPath }.toSet()
        val trashedIds = hiddenOrTrashedMeta.filter { it.isTrashed }.map { it.mediaId }.toSet()
        val hiddenPaths = hiddenOrTrashedMeta.filter { it.isHidden && it.originalPath.isNotBlank() }.map { it.originalPath }.toSet()
        val hiddenIds = hiddenOrTrashedMeta.filter { it.isHidden }.map { it.mediaId }.toSet()

        return relevant.map { item ->
            applyMetadata(item, metaMap[item.id])
        }.filter { item ->
            !item.isHidden && !item.isTrashed &&
            item.id !in trashedIds &&
            item.id !in hiddenIds &&
            item.path !in trashedPaths &&
            item.path !in hiddenPaths &&
            !item.path.contains("/imava_trash/") &&
            !item.path.contains("/.trashed") &&
            !item.path.contains("/.Trash") &&
            !item.path.substringAfterLast('/').startsWith(".trashed", ignoreCase = true) &&
            !item.path.substringAfterLast('/').startsWith(".trash", ignoreCase = true) &&
            !item.path.contains("/.pending-") &&
            !item.path.substringAfterLast('/').startsWith(".pending", ignoreCase = true)
        }
    }

    override suspend fun loadMediaPaged(
        limit: Int,
        offset: Int,
        bucketId: Long?,
        bucketIds: List<Long>?,
        sortOrder: com.hrshd1eux.imava.ui.SortOrder,
        mediaType: MediaTypeFilter
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val normalizedBucketIds = bucketIds?.takeIf { it.isNotEmpty() }?.distinct()?.sorted()
        val effectiveKeyBucketId = if (normalizedBucketIds == null) bucketId else null
        val snapshotKey = PagedSnapshotKey(
            bucketId = effectiveKeyBucketId,
            bucketIds = normalizedBucketIds,
            sortOrder = sortOrder,
            mediaType = mediaType
        )
        val now = System.currentTimeMillis()

        // When paging with finite windows, serve directly from the warm canonical snapshot if valid.
        // This guarantees 100% order & completeness parity with the viewer, zero dropped third-party
        // media, and zero skipped offsets when hidden/trashed items exist.
        if (limit != Int.MAX_VALUE) {
            val cached = fullListSnapshotCache[snapshotKey]
            if (cached != null && (now - cached.first) < FULL_SNAPSHOT_TTL_MS) {
                val list = cached.second
                return@withContext if (offset >= list.size) {
                    emptyList()
                } else {
                    list.subList(offset, minOf(offset + limit, list.size)).toList()
                }
            }

            if (offset > 0) {
                val fullSnapshot = loadMediaPaged(
                    limit = Int.MAX_VALUE,
                    offset = 0,
                    bucketId = bucketId,
                    bucketIds = bucketIds,
                    sortOrder = sortOrder,
                    mediaType = mediaType
                )
                return@withContext if (offset >= fullSnapshot.size) {
                    emptyList()
                } else {
                    fullSnapshot.subList(offset, minOf(offset + limit, fullSnapshot.size)).toList()
                }
            }
        }

        val isAscending = (sortOrder == com.hrshd1eux.imava.ui.SortOrder.OLDEST_FIRST)
        val hasScopedBucket = (bucketId != null || !bucketIds.isNullOrEmpty())
        val thirdPartyMedia = try {
            getCleanedThirdPartyMedia(
                bucketId = bucketId,
                mediaType = mediaType,
                allowSyncFetch = hasScopedBucket,
                bucketIds = bucketIds
            )
        } catch (_: Exception) {
            emptyList()
        }

        var currentOffset = 0
        val resultList = mutableListOf<MediaItem>()

        val hiddenOrTrashedMeta = getSanitizedHiddenOrTrashedMetadata()
        val trashedPaths = hiddenOrTrashedMeta.filter { it.isTrashed && it.originalPath.isNotBlank() }.map { it.originalPath }.toSet()
        val trashedIds = hiddenOrTrashedMeta.filter { it.isTrashed }.map { it.mediaId }.toSet()
        val hiddenPaths = hiddenOrTrashedMeta.filter { it.isHidden && it.originalPath.isNotBlank() }.map { it.originalPath }.toSet()
        val hiddenIds = hiddenOrTrashedMeta.filter { it.isHidden }.map { it.mediaId }.toSet()

        if (limit == Int.MAX_VALUE) {
            // Option A: Single unpaged pass for complete library query (O(N) instead of O(N^2) quadratic offset scans)
            val rawMedia = mediaStoreDataSource.fetchMedia(
                limit = 0,
                offset = 0,
                bucketId = bucketId,
                bucketIds = bucketIds,
                isAscending = isAscending,
                mediaType = mediaType
            )
            val allMeta = try { metadataDao.getAllMetadata().associateBy { it.mediaId } } catch (_: Exception) { emptyMap() }
            val filtered = rawMedia.map { applyMetadata(it, allMeta[it.id]) }.filter { item ->
                !item.isHidden && !item.isTrashed &&
                item.id !in trashedIds && item.id !in hiddenIds &&
                item.path !in trashedPaths && item.path !in hiddenPaths &&
                !item.path.contains("/imava_trash/") &&
                !item.path.contains("/.trashed") &&
                !item.path.contains("/.trash") &&
                !item.path.contains("/.recycle") &&
                !item.path.substringAfterLast('/').startsWith(".trashed", ignoreCase = true) &&
                !item.path.substringAfterLast('/').startsWith(".trash", ignoreCase = true) &&
                !item.path.contains("/.pending-") &&
                !item.path.substringAfterLast('/').startsWith(".pending", ignoreCase = true)
            }
            resultList.addAll(filtered)
            if (thirdPartyMedia.isNotEmpty()) {
                resultList.addAll(thirdPartyMedia)
            }
            val canonicalSorted = deduplicateAndSort(resultList, isAscending)
            fullListSnapshotCache[snapshotKey] = System.currentTimeMillis() to canonicalSorted
            return@withContext canonicalSorted
        } else {
            // Fast first-paint loop (offset == 0) before the canonical snapshot warms in full.
            var storeExhausted = false
            var hasCustomDateOverride = false
            while (resultList.size < limit) {
                val remaining = limit - resultList.size
                val fetchBatch = minOf(remaining, 500)
                val rawMedia = mediaStoreDataSource.fetchMedia(
                    limit = fetchBatch,
                    offset = currentOffset,
                    bucketId = bucketId,
                    bucketIds = bucketIds,
                    isAscending = isAscending,
                    mediaType = mediaType
                )
                if (rawMedia.isEmpty()) {
                    storeExhausted = true
                    break
                }
                val ids = rawMedia.map { it.id }
                val metaMap = getMetadataForMediaIdsChunked(ids).associateBy { it.mediaId }
                if (metaMap.values.any { it.dateTaken > 0L }) {
                    hasCustomDateOverride = true
                }
                val filtered = rawMedia.map { applyMetadata(it, metaMap[it.id]) }.filter { item ->
                    !item.isHidden && !item.isTrashed &&
                    item.id !in trashedIds && item.id !in hiddenIds &&
                    item.path !in trashedPaths && item.path !in hiddenPaths &&
                    !item.path.contains("/imava_trash/") &&
                    !item.path.contains("/.trashed") &&
                    !item.path.contains("/.trash") &&
                    !item.path.contains("/.recycle") &&
                    !item.path.substringAfterLast('/').startsWith(".trashed", ignoreCase = true) &&
                    !item.path.substringAfterLast('/').startsWith(".trash", ignoreCase = true) &&
                    !item.path.contains("/.pending-") &&
                    !item.path.substringAfterLast('/').startsWith(".pending", ignoreCase = true)
                }
                resultList.addAll(filtered)
                currentOffset += rawMedia.size
                if (rawMedia.size < fetchBatch) {
                    storeExhausted = true
                    break
                }
            }

            // CRITICAL: When more MediaStore rows exist beyond this window AND third-party media
            // or custom Room dateTaken overrides are present, promote to the single canonical
            // snapshot so Page 0 and Page 1 NEVER drift, duplicate (negative vs positive ID), or skip items.
            if (!storeExhausted && (thirdPartyMedia.isNotEmpty() || hasCustomDateOverride)) {
                val fullSnapshot = loadMediaPaged(
                    limit = Int.MAX_VALUE,
                    offset = 0,
                    bucketId = bucketId,
                    bucketIds = bucketIds,
                    sortOrder = sortOrder,
                    mediaType = mediaType
                )
                return@withContext if (fullSnapshot.size > limit) fullSnapshot.subList(0, limit).toList() else fullSnapshot
            }

            if (thirdPartyMedia.isNotEmpty()) {
                resultList.addAll(thirdPartyMedia)
            }
            val initialSorted = deduplicateAndSort(resultList, isAscending)
            if (storeExhausted) {
                fullListSnapshotCache[snapshotKey] = System.currentTimeMillis() to initialSorted
            }
            val initialCap = if (thirdPartyMedia.isNotEmpty() && limit >= 200) limit + thirdPartyMedia.size else limit
            return@withContext if (initialSorted.size > initialCap) initialSorted.subList(0, initialCap).toList() else initialSorted
        }
    }

    override suspend fun getTotalMediaCount(
        bucketId: Long?,
        bucketIds: List<Long>?,
        mediaType: MediaTypeFilter
    ): Int = withContext(Dispatchers.IO) {
        val baseCount = mediaStoreDataSource.getTotalMediaCount(bucketId, bucketIds, mediaType)
        val bucketSet = effectiveBucketSet(bucketId, bucketIds)
        val hiddenOrTrashedCount = try {
            val meta = getSanitizedHiddenOrTrashedMetadata()
            meta.count {
                (it.isHidden || it.isTrashed) && (bucketSet == null || it.bucketId in bucketSet)
            }
        } catch (_: Exception) { 0 }
        val adjustedBase = (baseCount - hiddenOrTrashedCount).coerceAtLeast(0)
        try {
            val relevant = getCleanedThirdPartyMedia(
                bucketId = bucketId,
                mediaType = mediaType,
                allowSyncFetch = true,
                bucketIds = bucketIds
            )
            if (adjustedBase == 0) {
                relevant.size
            } else {
                adjustedBase + relevant.size
            }
        } catch (_: Exception) {
            adjustedBase
        }
    }

    override fun observeMediaChanges(): Flow<Unit> {
        return mediaStoreDataSource.observeMediaStore()
    }

    override suspend fun getBuckets(): List<BucketInfo> = withContext(Dispatchers.IO) {
        val rawBuckets = mediaStoreDataSource.fetchBuckets()
        val metadataList = getSanitizedHiddenOrTrashedMetadata()
        
        val hiddenOrTrashedIds = metadataList
            .filter { it.isHidden || it.isTrashed }
            .mapTo(HashSet()) { it.mediaId }
        val hiddenOrTrashedCounts = metadataList
            .filter { it.isHidden || it.isTrashed }
            .groupBy { it.bucketId }
            .mapValues { it.value.size }
            
        val userPrefs = context.getSharedPreferences("user_albums", Context.MODE_PRIVATE)
        val createdAlbums = userPrefs.getStringSet("created_albums", emptySet()) ?: emptySet()

        val processedBuckets = rawBuckets.map { bucket ->
            // Only subtract metadata rows that are ACTUALLY present in the raw bucket cursor.
            // Prevents double-subtracting OS-trashed/vault-deleted items (fixes "7 photos shows 1").
            val subtractCount = if (bucket.mediaIds.isNotEmpty()) {
                bucket.mediaIds.count { it in hiddenOrTrashedIds }
            } else {
                hiddenOrTrashedCounts[bucket.id] ?: 0
            }
            val newCount = (bucket.count - subtractCount).coerceAtLeast(0)
            val allCoverCandidates = (listOfNotNull(bucket.coverUri) + bucket.fallbackCoverUris).distinct()
            val validCovers = allCoverCandidates.filter { uri ->
                val trailingId = uri.lastPathSegment?.toLongOrNull()
                trailingId == null || trailingId !in hiddenOrTrashedIds
            }
            BucketInfo(
                id = bucket.id,
                name = bucket.name,
                count = newCount,
                path = bucket.path,
                mergedBucketIds = bucket.mergedBucketIds,
                paths = bucket.paths,
                coverUri = if (newCount > 0) validCovers.firstOrNull() ?: bucket.coverUri else null,
                latestDateTaken = if (newCount > 0) bucket.latestDateTaken else 0L,
                fallbackCoverUris = if (newCount > 0) validCovers.drop(1) else emptyList(),
                mediaIds = bucket.mediaIds
            )
        }.toMutableList()

        val existingNames = processedBuckets.map { it.name.lowercase(java.util.Locale.ROOT) }.toSet()
        val materializedAlbums = userPrefs.getStringSet("materialized_albums", emptySet()) ?: emptySet()
        val staleCreatedAlbums = mutableSetOf<String>()
        for (albumName in createdAlbums) {
            val albumFile = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), albumName)
            val albumPath = try { albumFile.canonicalPath } catch (_: Exception) { albumFile.absolutePath }
            if (!albumFile.exists() && materializedAlbums.any { it.equals(albumName, ignoreCase = true) }) {
                staleCreatedAlbums.add(albumName)
            } else if (!existingNames.contains(albumName.lowercase(java.util.Locale.ROOT))) {
                val bucketId = albumPath.lowercase(java.util.Locale.ROOT).hashCode().toLong()
                processedBuckets.add(BucketInfo(bucketId, albumName, 0, albumPath, coverUri = null, latestDateTaken = 0L))
            }
        }
        if (staleCreatedAlbums.isNotEmpty()) {
            val updatedCreated = createdAlbums.filter { !staleCreatedAlbums.contains(it) }.toSet()
            userPrefs.edit().putStringSet("created_albums", updatedCreated).apply()
        }

        // Purge empty albums whose folder does not exist on disk (keeping Scoped-Storage unmaterialized user albums)
        processedBuckets.removeAll { bucket ->
            val isUnmaterializedCreated = createdAlbums.any { it.equals(bucket.name, ignoreCase = true) } &&
                materializedAlbums.none { it.equals(bucket.name, ignoreCase = true) }
            !isUnmaterializedCreated && bucket.count <= 0 && bucket.path != null && !java.io.File(bucket.path).exists()
        }

        processedBuckets.filter { it.count > 0 || createdAlbums.any { a -> a.equals(it.name, ignoreCase = true) } }
            .sortedWith(compareByDescending<BucketInfo> { it.count }.thenBy { it.name })
    }

    override fun getBucketsFlow(): Flow<List<BucketInfo>> {
        // Option D: Only react to MediaStore changes (not every Room metadata write).
        // getAllMetadataFlow emits on every favorite/tag/trash toggle — we don't need to
        // re-scan all 70k MediaStore rows for that. MediaStore changes are the only
        // thing that can add/remove buckets or change cover URIs.
        return mediaStoreDataSource.observeMediaStore()
            .onStart { emit(Unit) }
            .map { getBuckets() }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun toggleFavorite(mediaItem: MediaItem) {
        val currentMeta = metadataDao.getMetadataForMedia(mediaItem.id)
            ?: MediaMetadataEntity(mediaId = mediaItem.id)
        val updated = currentMeta.copy(isFavorite = !mediaItem.isFavorite)
        metadataDao.insertOrUpdate(updated)
        invalidateSnapshotCache()
    }

    override suspend fun toggleFavoriteBatch(mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        val idList = mediaIds.toList()
        val metas = getMetadataForMediaIdsChunked(idList).associateBy { it.mediaId }
        val allFavorited = idList.all { metas[it]?.isFavorite == true }
        val newFavoriteState = !allFavorited

        idList.chunked(500).forEach { chunk ->
            chunk.forEach { id ->
                val meta = metas[id] ?: MediaMetadataEntity(mediaId = id)
                metadataDao.insertOrUpdate(meta.copy(isFavorite = newFavoriteState))
            }
        }
        invalidateSnapshotCache()
    }

    override suspend fun toggleHidden(context: Context, mediaItem: MediaItem, isDecoy: Boolean) {
        val currentMeta = metadataDao.getMetadataForMedia(mediaItem.id)
        if (mediaItem.isHidden) {
            // vault restore
            if (currentMeta != null && currentMeta.vaultPath.isNotEmpty()) {
                val vaultFile = java.io.File(currentMeta.vaultPath)
                if (vaultFile.exists()) {
                    val resolver = context.contentResolver
                    val originalName = if (currentMeta.originalPath.isNotBlank() && java.io.File(currentMeta.originalPath).name.isNotBlank()) {
                        java.io.File(currentMeta.originalPath).name
                    } else {
                        "restored_${currentMeta.mediaId}.${if (currentMeta.mimeType.contains("png")) "png" else "jpg"}"
                    }
                    val mimeType = if (currentMeta.mimeType.isNotBlank()) currentMeta.mimeType else "image/jpeg"
                    val isVideoMime = mimeType.contains("video", ignoreCase = true)
                    val restoredRelativePath = resolveRestoredRelativePath(currentMeta.originalPath, isVideoMime)
                    val contentValues = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, originalName)
                        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, restoredRelativePath)
                        if (currentMeta.dateTaken > 0L) {
                            put(android.provider.MediaStore.MediaColumns.DATE_TAKEN, currentMeta.dateTaken)
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                            put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                    }
                    val collectionUri = if (mimeType.contains("video", ignoreCase = true)) {
                        android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val targetUri = resolver.insert(collectionUri, contentValues)
                    if (targetUri != null) {
                        var decryptSuccess = false
                        try {
                            val outputStream = resolver.openOutputStream(targetUri)
                                ?: throw java.io.IOException("Cannot open output stream for vault restore: $targetUri")
                            var bytesWritten = 0L
                            outputStream.use { rawOut ->
                                val countingOut = object : java.io.FilterOutputStream(rawOut) {
                                    override fun write(b: Int) {
                                        out.write(b)
                                        bytesWritten++
                                    }
                                    override fun write(b: ByteArray, off: Int, len: Int) {
                                        out.write(b, off, len)
                                        bytesWritten += len
                                    }
                                }
                                vaultFile.inputStream().use { input ->
                                    com.hrshd1eux.imava.core.util.VaultCrypto.decrypt(input, countingOut)
                                }
                                countingOut.flush()
                            }
                            if (bytesWritten <= 0L) {
                                throw java.io.IOException("Vault decrypt produced 0 bytes for $targetUri")
                            }
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                contentValues.clear()
                                contentValues.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                                val updated = resolver.update(targetUri, contentValues, null, null)
                                if (updated <= 0) {
                                    throw java.io.IOException("Failed to publish restored vault item (IS_PENDING=0): $targetUri")
                                }
                            }
                            decryptSuccess = true

                            try {
                                android.media.MediaScannerConnection.scanFile(
                                    context,
                                    arrayOf(targetUri.toString(), currentMeta.originalPath),
                                    arrayOf(mimeType)
                                ) { _, _ -> }
                            } catch (_: Exception) {}

                            vaultFile.delete()
                            val metaFile = java.io.File(currentMeta.vaultPath + ".meta")
                            if (metaFile.exists()) metaFile.delete()
                            com.hrshd1eux.imava.core.util.VaultCacheManager.removeCachedFile(context, currentMeta.mediaId)
                            metadataDao.delete(currentMeta)
                        } catch (e: Exception) {
                            if (!decryptSuccess) {
                                try { resolver.delete(targetUri, null, null) } catch (_: Exception) {}
                            }
                            throw e
                        }
                    }
                }
            }
        } else {
            // vault hide
            val vaultDirName = if (isDecoy) "decoy_vault" else "vault"
            val vaultDir = java.io.File(context.filesDir, vaultDirName).apply { mkdirs() }
            val vaultFile = java.io.File(vaultDir, "vault_${mediaItem.id}")
            val tempVaultFile = java.io.File(vaultDir, "vault_${mediaItem.id}.tmp")
            val resolver = context.contentResolver

            val inputStream = if (mediaItem.path.isNotEmpty() && java.io.File(mediaItem.path).exists()) {
                java.io.File(mediaItem.path).inputStream()
            } else {
                resolver.openInputStream(mediaItem.uri)
            }

            if (inputStream == null) {
                throw java.io.IOException("Cannot open input stream for media: ${mediaItem.uri}")
            }

            var plaintextBytesRead = 0L
            inputStream.use { input ->
                val countingIn = object : java.io.FilterInputStream(input) {
                    override fun read(): Int = super.read().also { if (it >= 0) plaintextBytesRead++ }
                    override fun read(b: ByteArray, off: Int, len: Int): Int =
                        super.read(b, off, len).also { if (it > 0) plaintextBytesRead += it }
                }
                tempVaultFile.outputStream().use { output ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(countingIn, output)
                }
            }

            if (plaintextBytesRead <= 0L || tempVaultFile.length() <= 0L) {
                tempVaultFile.delete()
                throw java.io.IOException("Vault encryption failed: file is empty")
            }

            // Verify encrypted vault blob decrypts cleanly back to exact byte count BEFORE
            // touching Room metadata or removing the original from Photos (zero data loss).
            if (!verifyEncryptedVaultFile(tempVaultFile, plaintextBytesRead)) {
                tempVaultFile.delete()
                throw java.io.IOException("Vault encryption integrity verification failed; original preserved.")
            }

            if (!commitTempVaultFile(tempVaultFile, vaultFile)) {
                tempVaultFile.delete()
                throw java.io.IOException("Vault encryption failed: could not commit encrypted file")
            }

            val duration = if (mediaItem is MediaItem.Video) mediaItem.durationMs else 0L
            val entity = MediaMetadataEntity(
                mediaId = mediaItem.id,
                isFavorite = mediaItem.isFavorite || (currentMeta?.isFavorite == true),
                isHidden = true,
                isTrashed = false,
                originalPath = mediaItem.path,
                vaultPath = vaultFile.absolutePath,
                mimeType = mediaItem.mimeType,
                dateTaken = mediaItem.dateTaken,
                size = mediaItem.size,
                width = mediaItem.width,
                height = mediaItem.height,
                bucketId = mediaItem.bucketId,
                bucketName = mediaItem.bucketName,
                durationMs = duration,
                tags = currentMeta?.tags ?: mediaItem.tags.joinToString(",")
            )
            metadataDao.insertOrUpdate(entity)


            val metaFile = java.io.File(vaultFile.absolutePath + ".meta")
            try {
                val props = java.util.Properties().apply {
                    setProperty("mediaId", entity.mediaId.toString())
                    setProperty("isFavorite", entity.isFavorite.toString())
                    setProperty("isHidden", entity.isHidden.toString())
                    setProperty("isTrashed", entity.isTrashed.toString())
                    setProperty("originalPath", entity.originalPath)
                    setProperty("vaultPath", entity.vaultPath)
                    setProperty("mimeType", entity.mimeType)
                    setProperty("dateTaken", entity.dateTaken.toString())
                    setProperty("size", entity.size.toString())
                    setProperty("width", entity.width.toString())
                    setProperty("height", entity.height.toString())
                    setProperty("bucketId", entity.bucketId.toString())
                    setProperty("bucketName", entity.bucketName)
                    setProperty("durationMs", entity.durationMs.toString())
                }
                val byteArrayOutput = java.io.ByteArrayOutputStream()
                props.store(byteArrayOutput, "Vault Metadata Sidecar")
                metaFile.outputStream().use { out ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(
                        java.io.ByteArrayInputStream(byteArrayOutput.toByteArray()),
                        out
                    )
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            

            val resolverDeleted = try {
                resolver.delete(mediaItem.uri, null, null)
            } catch (e: SecurityException) {
                0
            }
            if (resolverDeleted <= 0) {
                val directFile = if (mediaItem.path.isNotBlank()) java.io.File(mediaItem.path) else null
                val fileDeleted = directFile?.exists() == true && directFile.delete()
                if (!fileDeleted) {
                    throw SecurityException("Cannot delete original media file ${mediaItem.uri} without user permission.")
                }
            }
        }
        invalidateHiddenTrashedCache() // Hidden state changed
    }

    override suspend fun toggleTrashed(mediaItem: MediaItem) {
        val currentMeta = metadataDao.getMetadataForMedia(mediaItem.id)
            ?: MediaMetadataEntity(
                mediaId = mediaItem.id,
                originalPath = mediaItem.path,
                mimeType = mediaItem.mimeType,
                dateTaken = mediaItem.dateTaken,
                size = mediaItem.size,
                width = mediaItem.width,
                height = mediaItem.height,
                bucketId = mediaItem.bucketId,
                bucketName = mediaItem.bucketName,
                durationMs = (mediaItem as? MediaItem.Video)?.durationMs ?: 0L
            )
        val updated = currentMeta.copy(
            isTrashed = !mediaItem.isTrashed,
            trashTime = if (!mediaItem.isTrashed) System.currentTimeMillis() else 0L,
            originalPath = if (currentMeta.originalPath.isBlank()) mediaItem.path else currentMeta.originalPath,
            mimeType = if (currentMeta.mimeType.isBlank()) mediaItem.mimeType else currentMeta.mimeType,
            dateTaken = if (currentMeta.dateTaken <= 0L) mediaItem.dateTaken else currentMeta.dateTaken,
            size = if (currentMeta.size <= 0L) mediaItem.size else currentMeta.size,
            bucketId = if (currentMeta.bucketId == 0L) mediaItem.bucketId else currentMeta.bucketId,
            bucketName = if (currentMeta.bucketName.isBlank()) mediaItem.bucketName else currentMeta.bucketName,
            durationMs = if (currentMeta.durationMs == 0L && mediaItem is MediaItem.Video) mediaItem.durationMs else currentMeta.durationMs
        )
        metadataDao.insertOrUpdate(updated)
        invalidateHiddenTrashedCache() // Trash state changed: force fresh DB read on next paged load
    }

    override fun getFavoriteMediaFlow(): Flow<List<MediaItem>> {
        return metadataDao.getFavoriteIdsFlow()
            .combine(mediaStoreDataSource.observeMediaStore()) { favoriteIds, _ -> favoriteIds }
            .map { favoriteIds ->
                if (favoriteIds.isEmpty()) return@map emptyList<MediaItem>()
                val items = mediaStoreDataSource.fetchMediaByIds(favoriteIds.toSet())
                val metadataList = getMetadataForMediaIdsChunked(favoriteIds)
                val metadataMap = metadataList.associateBy { it.mediaId }
                items.map { item ->
                    val meta = metadataMap[item.id]
                    applyMetadata(item, meta)
                }.filter { it.isFavorite && !it.isHidden && !it.isTrashed }.distinctBy { it.id }
            }
            .flowOn(Dispatchers.IO)
    }

    override fun getTrashedMediaFlow(): Flow<List<MediaItem>> {
        return metadataDao.getTrashedIdsFlow()
            .combine(mediaStoreDataSource.observeMediaStore()) { trashedIds, _ -> trashedIds }
            .onStart { syncTrashMetadata() }
            .map { trashedIds ->
                val storeTrashed = mediaStoreDataSource.fetchTrashedMedia()
                val dbItems = if (trashedIds.isNotEmpty()) {
                    mediaStoreDataSource.fetchMediaByIds(trashedIds.toSet())
                } else {
                    emptyList()
                }
                val allIds = (trashedIds + storeTrashed.map { it.id }).distinct()
                val metadataList = getMetadataForMediaIdsChunked(allIds)
                val metadataMap = metadataList.associateBy { it.mediaId }
                
                val foundIds = (storeTrashed.map { it.id } + dbItems.map { it.id }).toSet()
                val localTrashedItems = mutableListOf<MediaItem>()
                val trashDir = java.io.File(context.filesDir, "imava_trash")

                // Recover any trashed items stored in local imava_trash that are missing from MediaStore query
                trashedIds.filter { it !in foundIds }.forEach { missingId ->
                    val meta = metadataMap[missingId]
                    if (meta != null && meta.originalPath.isNotBlank()) {
                        val origFile = java.io.File(meta.originalPath)
                        if (origFile.exists() && origFile.isFile && origFile.length() > 0L && !origFile.name.startsWith(".trashed")) {
                            // Live file exists at originalPath! Obsolete trash copy should be cleared and excluded from trash.
                            cleanupImavaTrashFile(missingId)
                            try { metadataDao.updateTrashed(missingId, false, 0L) } catch (_: Exception) {}
                            return@forEach
                        }
                    }
                    val origName = if (meta != null && meta.originalPath.isNotBlank()) java.io.File(meta.originalPath).name else null
                    val candidateFile = if (origName != null) {
                        java.io.File(trashDir, "${missingId}_$origName")
                    } else {
                        trashDir.listFiles { _, name -> name.startsWith("${missingId}_") }?.firstOrNull()
                    }
                    if (candidateFile != null && candidateFile.exists()) {
                        val isVideo = (meta?.mimeType?.startsWith("video/") == true) ||
                                candidateFile.name.endsWith(".mp4", ignoreCase = true) ||
                                candidateFile.name.endsWith(".mkv", ignoreCase = true) ||
                                candidateFile.name.endsWith(".mov", ignoreCase = true)
                        val uri = android.net.Uri.fromFile(candidateFile)
                        val item = if (isVideo) {
                            MediaItem.Video(
                                id = missingId,
                                uri = uri,
                                path = meta?.originalPath?.ifBlank { candidateFile.absolutePath } ?: candidateFile.absolutePath,
                                mimeType = meta?.mimeType?.ifBlank { "video/mp4" } ?: "video/mp4",
                                dateTaken = if ((meta?.dateTaken ?: 0L) > 0L) meta!!.dateTaken else candidateFile.lastModified(),
                                size = candidateFile.length(),
                                width = meta?.width ?: 0,
                                height = meta?.height ?: 0,
                                durationMs = meta?.durationMs ?: 0L,
                                bucketId = meta?.bucketId ?: 0L,
                                bucketName = meta?.bucketName?.ifBlank { "Trash" } ?: "Trash",
                                isTrashed = true,
                                trashTime = if ((meta?.trashTime ?: 0L) > 0L) meta!!.trashTime else System.currentTimeMillis()
                            )
                        } else {
                            MediaItem.Photo(
                                id = missingId,
                                uri = uri,
                                path = meta?.originalPath?.ifBlank { candidateFile.absolutePath } ?: candidateFile.absolutePath,
                                mimeType = meta?.mimeType?.ifBlank { "image/jpeg" } ?: "image/jpeg",
                                dateTaken = if ((meta?.dateTaken ?: 0L) > 0L) meta!!.dateTaken else candidateFile.lastModified(),
                                size = candidateFile.length(),
                                width = meta?.width ?: 0,
                                height = meta?.height ?: 0,
                                bucketId = meta?.bucketId ?: 0L,
                                bucketName = meta?.bucketName?.ifBlank { "Trash" } ?: "Trash",
                                isTrashed = true,
                                trashTime = if ((meta?.trashTime ?: 0L) > 0L) meta!!.trashTime else System.currentTimeMillis()
                            )
                        }
                        localTrashedItems.add(item)
                    }
                }

                // Also discover any physical files in imava_trash not yet in foundIds or localTrashedItems
                if (trashDir.exists()) {
                    trashDir.listFiles()?.forEach { file ->
                        val idPrefix = file.name.substringBefore("_").toLongOrNull()
                        if (idPrefix != null && idPrefix !in foundIds && localTrashedItems.none { it.id == idPrefix }) {
                            val isVideo = file.name.endsWith(".mp4", ignoreCase = true) ||
                                    file.name.endsWith(".mkv", ignoreCase = true) ||
                                    file.name.endsWith(".mov", ignoreCase = true)
                            val meta = metadataMap[idPrefix]
                            val item = if (isVideo) {
                                MediaItem.Video(
                                    id = idPrefix,
                                    uri = android.net.Uri.fromFile(file),
                                    path = meta?.originalPath?.ifBlank { file.absolutePath } ?: file.absolutePath,
                                    mimeType = meta?.mimeType?.ifBlank { "video/mp4" } ?: "video/mp4",
                                    dateTaken = file.lastModified(),
                                    size = file.length(),
                                    width = 0,
                                    height = 0,
                                    durationMs = 0L,
                                    bucketId = 0L,
                                    bucketName = "Trash",
                                    isTrashed = true,
                                    trashTime = file.lastModified()
                                )
                            } else {
                                MediaItem.Photo(
                                    id = idPrefix,
                                    uri = android.net.Uri.fromFile(file),
                                    path = meta?.originalPath?.ifBlank { file.absolutePath } ?: file.absolutePath,
                                    mimeType = meta?.mimeType?.ifBlank { "image/jpeg" } ?: "image/jpeg",
                                    dateTaken = file.lastModified(),
                                    size = file.length(),
                                    width = 0,
                                    height = 0,
                                    bucketId = 0L,
                                    bucketName = "Trash",
                                    isTrashed = true,
                                    trashTime = file.lastModified()
                                )
                            }
                            localTrashedItems.add(item)
                        }
                    }
                }

                val combined = (storeTrashed + dbItems + localTrashedItems).distinctBy { it.id }.map { item ->
                    applyMetadata(item, metadataMap[item.id])
                }.filter { it.isTrashed }
                combined.distinctBy { it.id }.sortedWith(
                    compareByDescending<MediaItem> { if (it.trashTime > 0L) it.trashTime else it.dateTaken }
                        .thenByDescending { it.id }
                )
            }
            .flowOn(Dispatchers.IO)
    }

    private suspend fun syncTrashMetadata() = withContext(Dispatchers.IO) {
        val trashDir = java.io.File(context.filesDir, "imava_trash")
        if (!trashDir.exists()) return@withContext
        val files = trashDir.listFiles() ?: return@withContext
        if (files.isEmpty()) return@withContext
        files.forEach { file ->
            val idPrefix = file.name.substringBefore("_").toLongOrNull()
            if (idPrefix != null) {
                val existing = metadataDao.getMetadataForMedia(idPrefix)
                if (existing != null && existing.originalPath.isNotBlank()) {
                    val orig = java.io.File(existing.originalPath)
                    if (orig.exists() && orig.isFile && orig.length() > 0L && !orig.name.startsWith(".trashed")) {
                        // Original file has been re-downloaded / replaced with live media.
                        // Trash copy is obsolete; delete it and ensure metadata is untrashed.
                        try { file.delete() } catch (_: Exception) {}
                        try { metadataDao.updateTrashed(existing.mediaId, false, 0L) } catch (_: Exception) {}
                        return@forEach
                    }
                }
                if (existing == null) {
                    val isVideo = file.name.endsWith(".mp4", ignoreCase = true) ||
                            file.name.endsWith(".mkv", ignoreCase = true) ||
                            file.name.endsWith(".mov", ignoreCase = true)
                    val entity = MediaMetadataEntity(
                        mediaId = idPrefix,
                        isTrashed = true,
                        trashTime = file.lastModified(),
                        originalPath = "",
                        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
                        bucketName = "Trash"
                    )
                    metadataDao.insertOrUpdate(entity)
                } else if (!existing.isTrashed) {
                    metadataDao.insertOrUpdate(
                        existing.copy(
                            isTrashed = true,
                            trashTime = if (existing.trashTime > 0) existing.trashTime else file.lastModified()
                        )
                    )
                }
            }
        }
    }

    private suspend fun syncVaultMetadata(isDecoy: Boolean = false) = withContext(Dispatchers.IO) {
        val vaultDirName = if (isDecoy) "decoy_vault" else "vault"
        val vaultDir = java.io.File(context.filesDir, vaultDirName)
        if (!vaultDir.exists()) return@withContext
        val metaFiles = vaultDir.listFiles { _, name -> name.endsWith(".meta") } ?: return@withContext

        // Clear any opposite-vault entries to guarantee strict isolation
        val existingHidden = metadataDao.getHiddenMetadata()
        val oppositeEntities = if (isDecoy) {
            existingHidden.filter { !it.vaultPath.contains("decoy_vault") }
        } else {
            existingHidden.filter { it.vaultPath.contains("decoy_vault") }
        }
        if (oppositeEntities.isNotEmpty()) {
            oppositeEntities.forEach { metadataDao.delete(it) }
        }
        
        if (metaFiles.isNotEmpty()) {
            val dbIds = metadataDao.getAllMetadata().map { it.mediaId }.toSet()
            metaFiles.forEach { metaFile ->
                try {
                    val props = java.util.Properties()
                    try {
                        val byteArrayOutput = java.io.ByteArrayOutputStream()
                        java.io.FileInputStream(metaFile).use { input ->
                            com.hrshd1eux.imava.core.util.VaultCrypto.decrypt(input, byteArrayOutput)
                        }
                        props.load(java.io.ByteArrayInputStream(byteArrayOutput.toByteArray()))
                    } catch (e: Exception) {
                        // legacy meta fallback
                        java.io.FileInputStream(metaFile).use { input ->
                            props.load(input)
                        }
                    }
                    val mediaId = props.getProperty("mediaId").toLong()
                    if (mediaId !in dbIds) {
                        val entity = MediaMetadataEntity(
                            mediaId = mediaId,
                            isFavorite = props.getProperty("isFavorite").toBoolean(),
                            isHidden = props.getProperty("isHidden").toBoolean(),
                            isTrashed = props.getProperty("isTrashed").toBoolean(),
                            originalPath = props.getProperty("originalPath") ?: "",
                            vaultPath = props.getProperty("vaultPath") ?: "",
                            mimeType = props.getProperty("mimeType") ?: "",
                            dateTaken = props.getProperty("dateTaken").toLong(),
                            size = props.getProperty("size").toLong(),
                            width = props.getProperty("width").toInt(),
                            height = props.getProperty("height").toInt(),
                            bucketId = props.getProperty("bucketId").toLong(),
                            bucketName = props.getProperty("bucketName") ?: "",
                            durationMs = props.getProperty("durationMs").toLong()
                        )
                        metadataDao.insertOrUpdate(entity)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            // Rescue any orphaned vault items that were accidentally marked trashed in earlier versions
            try {
                val trashedVaultEntities = metadataDao.getAllMetadata().filter { it.isHidden && it.isTrashed }
                for (tve in trashedVaultEntities) {
                    if (tve.vaultPath.isNotBlank() && java.io.File(tve.vaultPath).exists()) {
                        metadataDao.updateTrashed(tve.mediaId, false, 0L)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    override fun getHiddenMediaFlow(isVaultUnlocked: Boolean, isDecoy: Boolean): Flow<List<MediaItem>> {
        return metadataDao.getAllMetadataFlow()
            .onStart { if (isVaultUnlocked) syncVaultMetadata(isDecoy) }
            .map { metadataList ->
                if (!isVaultUnlocked) return@map emptyList<MediaItem>()
                val targetList = if (isDecoy) {
                    metadataList.filter { it.isHidden && !it.isTrashed && it.vaultPath.contains("decoy_vault") }
                } else {
                    metadataList.filter { it.isHidden && !it.isTrashed && !it.vaultPath.contains("decoy_vault") }
                }
                targetList.mapNotNull { entity ->
                    if (entity.vaultPath.isBlank()) return@mapNotNull null
                    val vaultFile = java.io.File(entity.vaultPath)
                    if (!vaultFile.exists()) return@mapNotNull null
                    val uri = android.net.Uri.fromFile(vaultFile)
                    val path = entity.originalPath.ifEmpty { entity.vaultPath }

                    if (entity.mimeType.contains("video", ignoreCase = true)) {
                        MediaItem.Video(
                            id = entity.mediaId,
                            uri = uri,
                            path = path,
                            mimeType = entity.mimeType,
                            dateTaken = entity.dateTaken,
                            size = entity.size,
                            width = entity.width,
                            height = entity.height,
                            durationMs = entity.durationMs,
                            isFavorite = entity.isFavorite,
                            isHidden = entity.isHidden,
                            isTrashed = entity.isTrashed,
                            trashTime = entity.trashTime,
                            bucketId = entity.bucketId,
                            bucketName = entity.bucketName
                        )
                    } else {
                        MediaItem.Photo(
                            id = entity.mediaId,
                            uri = uri,
                            path = path,
                            mimeType = entity.mimeType,
                            dateTaken = entity.dateTaken,
                            size = entity.size,
                            width = entity.width,
                            height = entity.height,
                            isFavorite = entity.isFavorite,
                            isHidden = entity.isHidden,
                            isTrashed = entity.isTrashed,
                            trashTime = entity.trashTime,
                            bucketId = entity.bucketId,
                            bucketName = entity.bucketName
                        )
                    }
                }.distinctBy { it.id }
            }
            .flowOn(Dispatchers.IO)
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    override suspend fun clearVaultCache(context: Context): Unit = withContext(Dispatchers.IO) {
        com.hrshd1eux.imava.core.util.VaultCacheManager.clearCache(context)
        try {
            metadataDao.deleteHiddenMetadata()
        } catch (_: Exception) {}
        try {
            val imageLoader = coil.Coil.imageLoader(context)
            imageLoader.memoryCache?.clear()
            imageLoader.diskCache?.clear()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun applyMetadata(item: MediaItem, meta: MediaMetadataEntity?): MediaItem {
        if (meta == null) return item
        val tagList = if (meta.tags.isNotBlank()) meta.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() } else emptyList()
        val customDate = if (meta.dateTaken > 0) meta.dateTaken else item.dateTaken
        val finalTrashTime = if (meta.trashTime > 0L) meta.trashTime else item.trashTime
        val isItemTrashed = if (meta.isTrashed) {
            val f = java.io.File(item.path)
            if (f.exists() && f.isFile && f.length() > 0L && !f.name.startsWith(".trashed")) {
                false
            } else {
                true
            }
        } else {
            item.isTrashed
        }
        return when (item) {
            is MediaItem.Photo -> item.copy(
                dateTaken = customDate,
                isFavorite = meta.isFavorite,
                isHidden = meta.isHidden,
                isTrashed = isItemTrashed,
                trashTime = if (isItemTrashed) finalTrashTime else 0L,
                tags = tagList
            )
            is MediaItem.Video -> item.copy(
                dateTaken = customDate,
                isFavorite = meta.isFavorite,
                isHidden = meta.isHidden,
                isTrashed = isItemTrashed,
                trashTime = if (isItemTrashed) finalTrashTime else 0L,
                tags = tagList
            )
        }
    }

    override suspend fun rollbackPendingVaultHide(mediaId: Long) {
        val meta = metadataDao.getMetadataForMedia(mediaId)
        if (meta != null) {
            if (meta.vaultPath.isNotEmpty()) {
                val secureShred = com.hrshd1eux.imava.core.util.FileShredderUtil.isSecureShredEnabled(context)
                val vaultFile = java.io.File(meta.vaultPath)
                if (vaultFile.exists()) {
                    if (secureShred) {
                        try { com.hrshd1eux.imava.core.util.FileShredderUtil.shredFile(vaultFile) } catch (_: Exception) { vaultFile.delete() }
                    } else {
                        vaultFile.delete()
                    }
                }
                val metaFile = java.io.File(meta.vaultPath + ".meta")
                if (metaFile.exists()) {
                    if (secureShred) {
                        try { com.hrshd1eux.imava.core.util.FileShredderUtil.shredFile(metaFile) } catch (_: Exception) { metaFile.delete() }
                    } else {
                        metaFile.delete()
                    }
                }
                com.hrshd1eux.imava.core.util.VaultCacheManager.removeCachedFile(context, mediaId)
            }
            if (meta.isFavorite || meta.tags.isNotBlank() || meta.isTrashed) {
                metadataDao.insertOrUpdate(meta.copy(isHidden = false, vaultPath = ""))
            } else {
                metadataDao.delete(meta)
                try { ocrDao?.deleteOcr(mediaId) } catch (_: Exception) {}
            }
        }
        invalidateHiddenTrashedCache()
    }

    private fun verifyEncryptedVaultFile(vaultFile: java.io.File, expectedPlaintextBytes: Long = -1L): Boolean {
        if (!vaultFile.exists() || vaultFile.length() <= 0L) return false
        return try {
            var decryptedBytes = 0L
            val sink = object : java.io.OutputStream() {
                override fun write(b: Int) { decryptedBytes++ }
                override fun write(b: ByteArray, off: Int, len: Int) { decryptedBytes += len }
            }
            vaultFile.inputStream().use { input ->
                com.hrshd1eux.imava.core.util.VaultCrypto.decrypt(input, sink)
            }
            decryptedBytes > 0L && (expectedPlaintextBytes <= 0L || decryptedBytes == expectedPlaintextBytes)
        } catch (_: Exception) {
            false
        }
    }

    private fun commitTempVaultFile(tempFile: java.io.File, targetFile: java.io.File): Boolean {
        if (!tempFile.exists() || tempFile.length() <= 0L) return false
        val expectedLength = tempFile.length()
        if (tempFile.renameTo(targetFile) && targetFile.exists() && targetFile.length() == expectedLength) {
            return true
        }
        val backupFile = if (targetFile.exists()) {
            java.io.File(targetFile.parentFile, "${targetFile.name}.bak").also {
                if (it.exists()) it.delete()
                if (!targetFile.renameTo(it)) return false
            }
        } else null
        return try {
            val moved = tempFile.renameTo(targetFile) || run {
                tempFile.copyTo(targetFile, overwrite = true)
                targetFile.exists() && targetFile.length() == expectedLength
            }
            if (moved && targetFile.exists() && targetFile.length() == expectedLength) {
                if (tempFile.exists()) tempFile.delete()
                backupFile?.delete()
                true
            } else {
                if (targetFile.exists()) targetFile.delete()
                backupFile?.renameTo(targetFile)
                false
            }
        } catch (_: Exception) {
            if (targetFile.exists()) targetFile.delete()
            backupFile?.renameTo(targetFile)
            false
        }
    }

    override suspend fun deleteMetadataPermanently(mediaId: Long) {
        val trashDir = java.io.File(context.filesDir, "imava_trash")
        if (trashDir.exists()) {
            trashDir.listFiles { _, name -> name.startsWith("${mediaId}_") }?.forEach { tf ->
                try { tf.delete() } catch (_: Exception) {}
            }
        }
        val meta = metadataDao.getMetadataForMedia(mediaId)
        if (meta != null) {
            if (meta.vaultPath.isNotEmpty()) {
                val secureShred = com.hrshd1eux.imava.core.util.FileShredderUtil.isSecureShredEnabled(context)
                val vaultFile = java.io.File(meta.vaultPath)
                if (vaultFile.exists()) {
                    if (secureShred) {
                        try { com.hrshd1eux.imava.core.util.FileShredderUtil.shredFile(vaultFile) } catch (_: Exception) { vaultFile.delete() }
                    } else {
                        vaultFile.delete()
                    }
                }
                val metaFile = java.io.File(meta.vaultPath + ".meta")
                if (metaFile.exists()) {
                    if (secureShred) {
                        try { com.hrshd1eux.imava.core.util.FileShredderUtil.shredFile(metaFile) } catch (_: Exception) { metaFile.delete() }
                    } else {
                        metaFile.delete()
                    }
                }
                com.hrshd1eux.imava.core.util.VaultCacheManager.removeCachedFile(context, mediaId)
            }
            metadataDao.delete(meta)
            try { ocrDao?.deleteOcr(mediaId) } catch (_: Exception) {}
        }
        invalidateHiddenTrashedCache()
    }

    override suspend fun deleteOrphanedMetadata(activeIds: List<Long>) = withContext(Dispatchers.IO) {
        val activeIdSet = activeIds.toSet()
        val trackedIds = metadataDao.getTrackedNonHiddenIds()
        val orphanedIds = trackedIds.filter { it !in activeIdSet }
        
        if (orphanedIds.isNotEmpty()) {
            deleteMetadataByIdsChunked(orphanedIds)
        }
    }

    override suspend fun getActiveMediaIds(): List<Long> = withContext(Dispatchers.IO) {
        val storeIds = mediaStoreDataSource.fetchActiveMediaIds()
        val secondaryIds = mediaStoreDataSource.fetchSecondaryMediaIds()
        storeIds + secondaryIds
    }

    override suspend fun getMediaByIds(ids: Set<Long>): List<MediaItem> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()
        val items = mediaStoreDataSource.fetchMediaByIds(ids)
        val metadataList = getMetadataForMediaIdsChunked(ids.toList())
        val metadataMap = metadataList.associateBy { it.mediaId }
        val mappedStoreItems = items.map { item ->
            val meta = metadataMap[item.id]
            applyMetadata(item, meta)
        }

        val foundIds = mappedStoreItems.map { it.id }.toSet()
        val missingIds = ids - foundIds
        if (missingIds.isNotEmpty()) {
            val vaultEntities = metadataList.filter { it.mediaId in missingIds && it.isHidden }
            val vaultItems = vaultEntities.mapNotNull { entity ->
                if (entity.vaultPath.isBlank()) return@mapNotNull null
                val vaultFile = java.io.File(entity.vaultPath)
                if (!vaultFile.exists()) return@mapNotNull null
                val uri = android.net.Uri.fromFile(vaultFile)
                val path = entity.originalPath.ifEmpty { entity.vaultPath }
                if (entity.mimeType.contains("video", ignoreCase = true)) {
                    MediaItem.Video(
                        id = entity.mediaId,
                        uri = uri,
                        path = path,
                        mimeType = entity.mimeType,
                        dateTaken = entity.dateTaken,
                        size = entity.size,
                        width = entity.width,
                        height = entity.height,
                        durationMs = entity.durationMs,
                        isFavorite = entity.isFavorite,
                        isHidden = entity.isHidden,
                        isTrashed = entity.isTrashed,
                        trashTime = entity.trashTime,
                        bucketId = entity.bucketId,
                        bucketName = entity.bucketName
                    )
                } else {
                    MediaItem.Photo(
                        id = entity.mediaId,
                        uri = uri,
                        path = path,
                        mimeType = entity.mimeType,
                        dateTaken = entity.dateTaken,
                        size = entity.size,
                        width = entity.width,
                        height = entity.height,
                        isFavorite = entity.isFavorite,
                        isHidden = entity.isHidden,
                        isTrashed = entity.isTrashed,
                        trashTime = entity.trashTime,
                        bucketId = entity.bucketId,
                        bucketName = entity.bucketName
                    )
                }
            }
            val remainingMissing = missingIds - vaultItems.map { it.id }.toSet()
            val trashDir = java.io.File(context.filesDir, "imava_trash")
            val trashedEntities = metadataList.filter { it.mediaId in remainingMissing && it.isTrashed }
            val trashedItems = trashedEntities.mapNotNull { entity ->
                val origName = if (entity.originalPath.isNotBlank()) java.io.File(entity.originalPath).name else null
                val candidateFile = if (origName != null) {
                    java.io.File(trashDir, "${entity.mediaId}_$origName")
                } else {
                    trashDir.listFiles { _, name -> name.startsWith("${entity.mediaId}_") }?.firstOrNull()
                }
                if (candidateFile != null && candidateFile.exists()) {
                    val isVideo = (entity.mimeType.startsWith("video/") == true) ||
                            candidateFile.name.endsWith(".mp4", ignoreCase = true) ||
                            candidateFile.name.endsWith(".mkv", ignoreCase = true) ||
                            candidateFile.name.endsWith(".mov", ignoreCase = true)
                    val uri = android.net.Uri.fromFile(candidateFile)
                    if (isVideo) {
                        MediaItem.Video(
                            id = entity.mediaId,
                            uri = uri,
                            path = entity.originalPath.ifBlank { candidateFile.absolutePath },
                            mimeType = entity.mimeType.ifBlank { "video/mp4" },
                            dateTaken = if (entity.dateTaken > 0L) entity.dateTaken else candidateFile.lastModified(),
                            size = candidateFile.length(),
                            width = entity.width,
                            height = entity.height,
                            durationMs = entity.durationMs,
                            bucketId = entity.bucketId,
                            bucketName = entity.bucketName.ifBlank { "Trash" },
                            isTrashed = true,
                            trashTime = if (entity.trashTime > 0L) entity.trashTime else System.currentTimeMillis()
                        )
                    } else {
                        MediaItem.Photo(
                            id = entity.mediaId,
                            uri = uri,
                            path = entity.originalPath.ifBlank { candidateFile.absolutePath },
                            mimeType = entity.mimeType.ifBlank { "image/jpeg" },
                            dateTaken = if (entity.dateTaken > 0L) entity.dateTaken else candidateFile.lastModified(),
                            size = candidateFile.length(),
                            width = entity.width,
                            height = entity.height,
                            bucketId = entity.bucketId,
                            bucketName = entity.bucketName.ifBlank { "Trash" },
                            isTrashed = true,
                            trashTime = if (entity.trashTime > 0L) entity.trashTime else System.currentTimeMillis()
                        )
                    }
                } else null
            }
            val remainingAfterTrash = remainingMissing - trashedItems.map { it.id }.toSet()
            val thirdPartyItems = if (remainingAfterTrash.isNotEmpty()) {
                try {
                    fetchThirdPartyAppMedia().filter { it.id in remainingAfterTrash }
                } catch (_: Exception) {
                    emptyList()
                }
            } else emptyList()
            mappedStoreItems + vaultItems + trashedItems + thirdPartyItems
        } else {
            mappedStoreItems
        }
    }

    override suspend fun searchMedia(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val cleanQuery = query.trim().removePrefix("#")
        val rawResults = mediaStoreDataSource.searchMedia(cleanQuery)
        val tagMatchedEntities = metadataDao.getMetadataByTag(cleanQuery).filter { entity ->
            entity.tags.split(",").any { token -> token.trim().equals(cleanQuery, ignoreCase = true) }
        }
        val tagMatchedIds = tagMatchedEntities.map { it.mediaId }.toSet()
        val ocrMatchedIds = try {
            ocrDao?.searchMediaIdsByOcr(cleanQuery)?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }
        val customLocationMatchedIds = try {
            val prefs = context.getSharedPreferences("imava_custom_locations", Context.MODE_PRIVATE)
            prefs.all.mapNotNull { (key, value) ->
                if (key.startsWith("media_") && value is String && value.contains(cleanQuery, ignoreCase = true)) {
                    key.removePrefix("media_").toLongOrNull()
                } else null
            }.toSet()
        } catch (_: Exception) {
            emptySet()
        }

        val allIds = (rawResults.map { it.id } + tagMatchedIds + customLocationMatchedIds + ocrMatchedIds).toList()
        if (allIds.isEmpty()) return@withContext emptyList()

        val metadataList = getMetadataForMediaIdsChunked(allIds)
        val metadataMap = metadataList.associateBy { it.mediaId }

        val extraIds = (tagMatchedIds + customLocationMatchedIds + ocrMatchedIds) - rawResults.map { it.id }.toSet()
        val extraItems = if (extraIds.isNotEmpty()) {
            val storeExtra = mediaStoreDataSource.fetchMediaByIds(extraIds)
            val missingExtraIds = extraIds - storeExtra.map { it.id }.toSet()
            val discoveredExtra = if (missingExtraIds.isNotEmpty()) {
                mediaStoreDataSource.ensureDiscoveredMediaLoaded()
                mediaStoreDataSource.getSecondaryDiskMedia().filter { it.id in missingExtraIds }
            } else emptyList()
            storeExtra + discoveredExtra
        } else emptyList<MediaItem>()

        (rawResults + extraItems).distinctBy { it.id }.map { item ->
            val meta = metadataMap[item.id]
            applyMetadata(item, meta)
        }.filter { !it.isHidden && !it.isTrashed }
    }

    override suspend fun saveOcrText(mediaId: Long, text: String) = withContext(Dispatchers.IO) {
        if (text.isNotBlank()) {
            ocrDao?.saveOcr(com.hrshd1eux.imava.data.database.MediaOcrEntity(mediaId = mediaId, ocrText = text.trim()))
        }
    }

    override suspend fun getOcrText(mediaId: Long): String? = withContext(Dispatchers.IO) {
        ocrDao?.getOcrText(mediaId)
    }

    override suspend fun updateMediaTags(mediaId: Long, tags: List<String>) = withContext(Dispatchers.IO) {
        val currentMeta = metadataDao.getMetadataForMedia(mediaId) ?: MediaMetadataEntity(mediaId = mediaId)
        val seenLower = HashSet<String>()
        val normalized = tags.map { normalizeTagToken(it) }.filter { token ->
            token.isNotEmpty() && seenLower.add(token.lowercase(java.util.Locale.ROOT))
        }
        metadataDao.insertOrUpdate(currentMeta.copy(tags = normalized.joinToString(",")))
        invalidateSnapshotCache()
    }

    override suspend fun bulkUpdateMediaTags(
        itemIds: Set<Long>,
        tagsToAdd: Set<String>,
        tagsToRemove: Set<String>
    ) = withContext(Dispatchers.IO) {
        if (itemIds.isEmpty()) return@withContext
        val normalizedRemove = tagsToRemove.map { normalizeTagToken(it).lowercase(java.util.Locale.ROOT) }
            .filter { it.isNotEmpty() }.toSet()
        val normalizedAdd = tagsToAdd.map { normalizeTagToken(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(java.util.Locale.ROOT) }

        val metaList = getMetadataForMediaIdsChunked(itemIds.toList()).associateBy { it.mediaId }
        val updated = itemIds.map { id ->
            val existing = metaList[id] ?: MediaMetadataEntity(mediaId = id)
            val byLower = LinkedHashMap<String, String>()
            if (existing.tags.isNotBlank()) {
                existing.tags.split(",").forEach { raw ->
                    val clean = normalizeTagToken(raw)
                    val key = clean.lowercase(java.util.Locale.ROOT)
                    if (clean.isNotEmpty() && key !in normalizedRemove) {
                        byLower.putIfAbsent(key, clean)
                    }
                }
            }
            normalizedAdd.forEach { addTag ->
                val key = addTag.lowercase(java.util.Locale.ROOT)
                if (key !in normalizedRemove) {
                    byLower.putIfAbsent(key, addTag)
                }
            }
            existing.copy(tags = byLower.values.sortedWith(String.CASE_INSENSITIVE_ORDER).joinToString(","))
        }
        metadataDao.insertOrUpdateBatch(updated)
        invalidateSnapshotCache()
    }

    override suspend fun deleteTagFromAllMedia(tag: String): Int = withContext(Dispatchers.IO) {
        val targetLower = normalizeTagToken(tag).lowercase(java.util.Locale.ROOT)
        if (targetLower.isEmpty()) return@withContext 0
        val allMeta = try { metadataDao.getAllMetadata() } catch (_: Exception) { return@withContext 0 }
        val changed = mutableListOf<MediaMetadataEntity>()
        for (entity in allMeta) {
            if (entity.tags.isBlank()) continue
            val tokens = entity.tags.split(",").map { normalizeTagToken(it) }.filter { it.isNotEmpty() }
            val remaining = tokens.filterNot { it.lowercase(java.util.Locale.ROOT) == targetLower }
            if (remaining.size != tokens.size) {
                val deduped = remaining.distinctBy { it.lowercase(java.util.Locale.ROOT) }
                changed.add(entity.copy(tags = deduped.joinToString(",")))
            }
        }
        if (changed.isNotEmpty()) {
            changed.chunked(500).forEach { chunk ->
                metadataDao.insertOrUpdateBatch(chunk)
            }
            invalidateSnapshotCache()
        }
        changed.size
    }

    override suspend fun renameTagAcrossAllMedia(oldTag: String, newTag: String): Int = withContext(Dispatchers.IO) {
        val oldLower = normalizeTagToken(oldTag).lowercase(java.util.Locale.ROOT)
        val cleanNew = normalizeTagToken(newTag)
        val newLower = cleanNew.lowercase(java.util.Locale.ROOT)
        if (oldLower.isEmpty() || cleanNew.isEmpty()) return@withContext 0
        val allMeta = try { metadataDao.getAllMetadata() } catch (_: Exception) { return@withContext 0 }
        val changed = mutableListOf<MediaMetadataEntity>()
        for (entity in allMeta) {
            if (entity.tags.isBlank()) continue
            val rawTokens = entity.tags.split(",").map { normalizeTagToken(it) }.filter { it.isNotEmpty() }
            if (rawTokens.none { it.lowercase(java.util.Locale.ROOT) == oldLower }) continue
            val byLower = LinkedHashMap<String, String>()
            for (token in rawTokens) {
                val lower = token.lowercase(java.util.Locale.ROOT)
                if (lower == oldLower) {
                    byLower.putIfAbsent(newLower, cleanNew)
                } else {
                    byLower.putIfAbsent(lower, token)
                }
            }
            val updatedTags = byLower.values.sortedWith(String.CASE_INSENSITIVE_ORDER).joinToString(",")
            if (updatedTags != entity.tags) {
                changed.add(entity.copy(tags = updatedTags))
            }
        }
        if (changed.isNotEmpty()) {
            changed.chunked(500).forEach { chunk ->
                metadataDao.insertOrUpdateBatch(chunk)
            }
            invalidateSnapshotCache()
        }
        changed.size
    }

    override suspend fun scanSecondaryMediaDirectories(): com.hrshd1eux.imava.data.media.DeepScanResult = mediaStoreDataSource.scanSecondaryMediaDirectories()

    override suspend fun scanSecondaryMediaDirectories(forceFullScan: Boolean): com.hrshd1eux.imava.data.media.DeepScanResult =
        if (forceFullScan) mediaStoreDataSource.scanSecondaryMediaDirectories(true)
        else mediaStoreDataSource.scanSecondaryMediaDirectories()

    override suspend fun fetchThirdPartyAppMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        val rawMedia = mediaStoreDataSource.fetchThirdPartyAppMedia()
        if (rawMedia.isEmpty()) return@withContext emptyList()
        val ids = rawMedia.map { it.id }
        val metadataMap = getMetadataForMediaIdsChunked(ids).associateBy { it.mediaId }
        rawMedia.map { applyMetadata(it, metadataMap[it.id]) }
            .filter { !it.isHidden && !it.isTrashed }
    }

    override suspend fun renameMedia(
        context: Context,
        mediaItem: MediaItem,
        newDisplayName: String
    ): Boolean = withContext(Dispatchers.IO) {
        val file = java.io.File(mediaItem.path)
        val ext = file.extension.ifEmpty {
            when (mediaItem.mimeType) {
                "image/png" -> "png"
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "video/mp4" -> "mp4"
                "video/x-matroska" -> "mkv"
                else -> "jpg"
            }
        }
        val finalName = if (newDisplayName.contains(".")) newDisplayName else "$newDisplayName.$ext"

        if (mediaItem.isHidden) {
            val entity = metadataDao.getMetadataForMedia(mediaItem.id)
            if (entity != null) {
                val newOriginalPath = java.io.File(java.io.File(entity.originalPath).parentFile, finalName).absolutePath
                metadataDao.insertOrUpdate(entity.copy(originalPath = newOriginalPath))
            }
            return@withContext true
        }

        val resolver = context.contentResolver
        val contentValues = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, finalName)
            put(android.provider.MediaStore.MediaColumns.TITLE, finalName.substringBeforeLast("."))
        }

        val rows = try {
            resolver.update(mediaItem.uri, contentValues, null, null)
        } catch (e: Exception) {
            val recoverable = e as? android.app.RecoverableSecurityException
                ?: e.cause as? android.app.RecoverableSecurityException
            val isSec = e is SecurityException || e.cause is SecurityException
            if (recoverable != null || isSec) {
                throw e
            }
            0
        }

        if (rows > 0) {
            if (file.exists() && file.parentFile != null) {
                val targetFile = java.io.File(file.parentFile, finalName)
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath, targetFile.absolutePath),
                    null,
                    null
                )
            }
            val entity = metadataDao.getMetadataForMedia(mediaItem.id)
            if (entity != null && file.parentFile != null) {
                val newPath = java.io.File(file.parentFile, finalName).absolutePath
                metadataDao.insertOrUpdate(entity.copy(originalPath = newPath))
            }
            return@withContext true
        }

        if (file.exists() && file.parentFile != null) {
            val targetFile = java.io.File(file.parentFile, finalName)
            if (file.renameTo(targetFile)) {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath, targetFile.absolutePath),
                    null,
                    null
                )
                val entity = metadataDao.getMetadataForMedia(mediaItem.id)
                if (entity != null) {
                    metadataDao.insertOrUpdate(entity.copy(originalPath = targetFile.absolutePath))
                }
                if (mediaItem.uri.scheme == "file" || mediaItem.id <= 0L) {
                    val renamedItem = when (mediaItem) {
                        is MediaItem.Photo -> mediaItem.copy(uri = android.net.Uri.fromFile(targetFile), path = targetFile.absolutePath)
                        is MediaItem.Video -> mediaItem.copy(uri = android.net.Uri.fromFile(targetFile), path = targetFile.absolutePath)
                    }
                    mediaStoreDataSource.evictItem(mediaItem.id, mediaItem.path)
                    mediaStoreDataSource.upsertDiscoveredItem(renamedItem)
                    invalidateThirdPartyCache()
                } else {
                    invalidateSnapshotCache()
                }
                return@withContext true
            }
        }

        false
    }

    override suspend fun batchRenameMedia(
        context: Context,
        itemsWithNewNames: List<Pair<MediaItem, String>>
    ): Int = withContext(Dispatchers.IO) {
        var successCount = 0
        val resolver = context.contentResolver
        val pathsToScan = mutableListOf<String>()

        itemsWithNewNames.forEach { (item, newDisplayName) ->
            try {
                val file = java.io.File(item.path)
                val ext = if (file.extension.isNotEmpty()) ".${file.extension}" else ""
                val finalName = if (newDisplayName.endsWith(ext, ignoreCase = true)) newDisplayName else "$newDisplayName$ext"

                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                    put(android.provider.MediaStore.MediaColumns.TITLE, finalName.substringBeforeLast("."))
                }

                val rows = try {
                    resolver.update(item.uri, contentValues, null, null)
                } catch (_: Exception) { 0 }

                if (rows > 0) {
                    successCount++
                    if (file.exists() && file.parentFile != null) {
                        val targetFile = java.io.File(file.parentFile, finalName)
                        pathsToScan.add(file.absolutePath)
                        pathsToScan.add(targetFile.absolutePath)
                        val entity = metadataDao.getMetadataForMedia(item.id)
                        if (entity != null) {
                            metadataDao.insertOrUpdate(entity.copy(originalPath = targetFile.absolutePath))
                        }
                    }
                } else if (file.exists() && file.parentFile != null) {
                    val targetFile = java.io.File(file.parentFile, finalName)
                    if (file.renameTo(targetFile)) {
                        successCount++
                        pathsToScan.add(file.absolutePath)
                        pathsToScan.add(targetFile.absolutePath)
                        val entity = metadataDao.getMetadataForMedia(item.id)
                        if (entity != null) {
                            metadataDao.insertOrUpdate(entity.copy(originalPath = targetFile.absolutePath))
                        }
                        if (item.uri.scheme == "file" || item.id <= 0L) {
                            val renamedItem = when (item) {
                                is MediaItem.Photo -> item.copy(uri = android.net.Uri.fromFile(targetFile), path = targetFile.absolutePath)
                                is MediaItem.Video -> item.copy(uri = android.net.Uri.fromFile(targetFile), path = targetFile.absolutePath)
                            }
                            mediaStoreDataSource.evictItem(item.id, item.path)
                            mediaStoreDataSource.upsertDiscoveredItem(renamedItem)
                        }
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (pathsToScan.isNotEmpty()) {
            android.media.MediaScannerConnection.scanFile(
                context,
                pathsToScan.toTypedArray(),
                null,
                null
            )
        }

        if (successCount > 0) {
            invalidateThirdPartyCache()
        }
        successCount
    }

    override suspend fun updateMediaDateTaken(context: Context, mediaItem: MediaItem, newDateMs: Long): Boolean = withContext(Dispatchers.IO) {
        try {

            val existing = metadataDao.getMetadataForMedia(mediaItem.id)
            if (existing != null) {
                metadataDao.insertOrUpdate(existing.copy(dateTaken = newDateMs))
            } else {
                metadataDao.insertOrUpdate(
                    com.hrshd1eux.imava.data.database.MediaMetadataEntity(
                        mediaId = mediaItem.id,
                        isFavorite = mediaItem.isFavorite,
                        isTrashed = mediaItem.isTrashed,
                        isHidden = mediaItem.isHidden,
                        dateTaken = newDateMs,
                        originalPath = mediaItem.path,
                        mimeType = mediaItem.mimeType,
                        size = mediaItem.size,
                        width = mediaItem.width,
                        height = mediaItem.height,
                        durationMs = if (mediaItem is MediaItem.Video) mediaItem.durationMs else 0L,
                        bucketId = mediaItem.bucketId,
                        bucketName = mediaItem.bucketName
                    )
                )
            }


            if (!mediaItem.isHidden) {
                val resolver = context.contentResolver
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DATE_TAKEN, newDateMs)
                    put(android.provider.MediaStore.MediaColumns.DATE_ADDED, newDateMs / 1000L)
                }
                try {
                    resolver.update(mediaItem.uri, contentValues, null, null)
                } catch (_: Exception) {}


                val file = java.io.File(mediaItem.path)
                if (file.exists() && file.canWrite()) {
                    try {
                        val exif = androidx.exifinterface.media.ExifInterface(file.absolutePath)
                        val sdf = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US)
                        val formattedDate = sdf.format(java.util.Date(newDateMs))
                        exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME, formattedDate)
                        exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL, formattedDate)
                        exif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED, formattedDate)
                        exif.saveAttributes()
                    } catch (_: Exception) {}
                }
            }
            invalidateSnapshotCache()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override suspend fun purgeExpiredTrashMedia(): Int = withContext(Dispatchers.IO) {
        var purgedCount = 0
        try {
            val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
            val cutoffTime = System.currentTimeMillis() - thirtyDaysMs
            val allMetadata = metadataDao.getAllMetadata()
            val expiredEntities = allMetadata.filter { it.isTrashed && it.trashTime > 0 && it.trashTime < cutoffTime }

            for (entity in expiredEntities) {
                deleteMetadataPermanently(entity.mediaId)
                purgedCount++
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        purgedCount
    }

    override suspend fun restoreAllVaultMedia(context: Context): Int = withContext(Dispatchers.IO) {
        var restoredCount = 0
        try {
            val allMetadata = metadataDao.getAllMetadata()
            val hiddenEntities = allMetadata.filter { it.isHidden }
            for (entity in hiddenEntities) {
                val dummyItem = if (entity.mimeType.contains("video", ignoreCase = true)) {
                    MediaItem.Video(
                        id = entity.mediaId,
                        uri = android.net.Uri.fromFile(java.io.File(entity.vaultPath)),
                        path = entity.originalPath.ifEmpty { entity.vaultPath },
                        mimeType = if (entity.mimeType.isNotBlank()) entity.mimeType else "video/mp4",
                        dateTaken = entity.dateTaken,
                        size = entity.size,
                        width = entity.width,
                        height = entity.height,
                        durationMs = entity.durationMs,
                        bucketId = entity.bucketId,
                        bucketName = entity.bucketName,
                        isHidden = true
                    )
                } else {
                    MediaItem.Photo(
                        id = entity.mediaId,
                        uri = android.net.Uri.fromFile(java.io.File(entity.vaultPath)),
                        path = entity.originalPath.ifEmpty { entity.vaultPath },
                        mimeType = if (entity.mimeType.isNotBlank()) entity.mimeType else "image/jpeg",
                        dateTaken = entity.dateTaken,
                        size = entity.size,
                        width = entity.width,
                        height = entity.height,
                        bucketId = entity.bucketId,
                        bucketName = entity.bucketName,
                        isHidden = true
                    )
                }
                toggleHidden(context, dummyItem)
                restoredCount++
            }
            clearVaultCache(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        restoredCount
    }

    override suspend fun importUriToVault(context: Context, uri: Uri, isDecoy: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val vaultDirName = if (isDecoy) "decoy_vault" else "vault"
            val vaultDir = java.io.File(context.filesDir, vaultDirName).apply { mkdirs() }
            val mimeType = resolver.getType(uri) ?: if (uri.toString().contains(".mp4", ignoreCase = true)) "video/mp4" else "image/jpeg"
            var size = 0L
            val dateTaken = System.currentTimeMillis()

            try {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val sizeIdx = cursor.getColumnIndex(android.provider.OpenableColumns.SIZE)
                        if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                    }
                }
            } catch (_: Exception) {}

            val newId = -kotlin.math.abs(System.currentTimeMillis() * 1000L + kotlin.random.Random.nextLong(1, 1000))
            val vaultFile = java.io.File(vaultDir, "vault_$newId")
            val tempVaultFile = java.io.File(vaultDir, "vault_$newId.tmp")

            var plaintextBytesRead = 0L
            val openStream = resolver.openInputStream(uri) ?: return@withContext false
            openStream.use { input ->
                val countingIn = object : java.io.FilterInputStream(input) {
                    override fun read(): Int = super.read().also { if (it >= 0) plaintextBytesRead++ }
                    override fun read(b: ByteArray, off: Int, len: Int): Int =
                        super.read(b, off, len).also { if (it > 0) plaintextBytesRead += it }
                }
                tempVaultFile.outputStream().use { output ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(countingIn, output)
                }
            }

            if (plaintextBytesRead <= 0L || tempVaultFile.length() <= 0L) {
                tempVaultFile.delete()
                return@withContext false
            }

            if (!verifyEncryptedVaultFile(tempVaultFile, plaintextBytesRead)) {
                tempVaultFile.delete()
                return@withContext false
            }

            if (!commitTempVaultFile(tempVaultFile, vaultFile)) {
                tempVaultFile.delete()
                return@withContext false
            }

            val finalSize = if (size > 0L) size else vaultFile.length()
            val entity = MediaMetadataEntity(
                mediaId = newId,
                isFavorite = false,
                isHidden = true,
                isTrashed = false,
                originalPath = uri.toString(),
                vaultPath = vaultFile.absolutePath,
                mimeType = mimeType,
                dateTaken = dateTaken,
                size = finalSize,
                width = 0,
                height = 0,
                bucketId = 0L,
                bucketName = "Vault",
                durationMs = 0L
            )
            metadataDao.insertOrUpdate(entity)

            val metaFile = java.io.File(vaultFile.absolutePath + ".meta")
            try {
                val props = java.util.Properties().apply {
                    setProperty("mediaId", entity.mediaId.toString())
                    setProperty("isFavorite", entity.isFavorite.toString())
                    setProperty("isHidden", entity.isHidden.toString())
                    setProperty("isTrashed", entity.isTrashed.toString())
                    setProperty("originalPath", entity.originalPath)
                    setProperty("vaultPath", entity.vaultPath)
                    setProperty("mimeType", entity.mimeType)
                    setProperty("dateTaken", entity.dateTaken.toString())
                    setProperty("size", entity.size.toString())
                    setProperty("width", entity.width.toString())
                    setProperty("height", entity.height.toString())
                    setProperty("bucketId", entity.bucketId.toString())
                    setProperty("bucketName", entity.bucketName)
                    setProperty("durationMs", entity.durationMs.toString())
                }
                val byteArrayOutput = java.io.ByteArrayOutputStream()
                props.store(byteArrayOutput, "Vault Metadata Sidecar")
                metaFile.outputStream().use { out ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(
                        java.io.ByteArrayInputStream(byteArrayOutput.toByteArray()),
                        out
                    )
                }
            } catch (_: Exception) {}

            if (vaultFile.exists() && vaultFile.length() > 0L) {
                try { resolver.delete(uri, null, null) } catch (_: Exception) {}
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override suspend fun saveEditedVaultPhoto(
        context: Context,
        originalItem: MediaItem.Photo,
        editedBitmap: android.graphics.Bitmap
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val vaultDir = java.io.File(context.filesDir, "vault").apply { mkdirs() }
            val newId = -kotlin.math.abs(System.currentTimeMillis() * 1000L + kotlin.random.Random.nextLong(1, 1000))
            val vaultFile = java.io.File(vaultDir, "vault_$newId")
            val tempVaultFile = java.io.File(vaultDir, "vault_$newId.tmp")

            val isPng = originalItem.mimeType.equals("image/png", ignoreCase = true) || originalItem.path.endsWith(".png", ignoreCase = true)
            val ext = if (isPng) "png" else "jpg"
            val format = if (isPng) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG
            val quality = if (isPng) 100 else 95

            val byteStream = java.io.ByteArrayOutputStream()
            editedBitmap.compress(format, quality, byteStream)
            val bytes = byteStream.toByteArray()

            tempVaultFile.outputStream().use { out ->
                com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(java.io.ByteArrayInputStream(bytes), out)
            }
            if (tempVaultFile.length() <= 0) {
                tempVaultFile.delete()
                return@withContext false
            }
            if (!commitTempVaultFile(tempVaultFile, vaultFile)) {
                tempVaultFile.delete()
                return@withContext false
            }

            val entity = MediaMetadataEntity(
                mediaId = newId,
                isFavorite = false,
                isHidden = true,
                isTrashed = false,
                originalPath = "Edited_${System.currentTimeMillis()}.$ext",
                vaultPath = vaultFile.absolutePath,
                mimeType = if (isPng) "image/png" else "image/jpeg",
                dateTaken = System.currentTimeMillis(),
                size = vaultFile.length(),
                width = editedBitmap.width,
                height = editedBitmap.height,
                bucketId = 0L,
                bucketName = "Vault",
                durationMs = 0L
            )
            metadataDao.insertOrUpdate(entity)

            val metaFile = java.io.File(vaultFile.absolutePath + ".meta")
            try {
                val props = java.util.Properties().apply {
                    setProperty("mediaId", entity.mediaId.toString())
                    setProperty("isFavorite", "false")
                    setProperty("isHidden", "true")
                    setProperty("isTrashed", "false")
                    setProperty("originalPath", entity.originalPath)
                    setProperty("vaultPath", entity.vaultPath)
                    setProperty("mimeType", entity.mimeType)
                    setProperty("dateTaken", entity.dateTaken.toString())
                    setProperty("size", entity.size.toString())
                    setProperty("width", entity.width.toString())
                    setProperty("height", entity.height.toString())
                    setProperty("bucketId", "0")
                    setProperty("bucketName", "Vault")
                    setProperty("durationMs", "0")
                }
                val byteArrayOutput = java.io.ByteArrayOutputStream()
                props.store(byteArrayOutput, "Vault Metadata Sidecar")
                metaFile.outputStream().use { out ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(
                        java.io.ByteArrayInputStream(byteArrayOutput.toByteArray()),
                        out
                    )
                }
            } catch (_: Exception) {}

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override suspend fun deleteAllVaultData(context: Context): Int = withContext(Dispatchers.IO) {
        var deletedCount = 0
        try {
            val vaultDir = java.io.File(context.filesDir, "vault")
            if (vaultDir.exists()) {
                vaultDir.listFiles()?.forEach { file ->
                    file.delete()
                    deletedCount++
                }
            }
            val allMetadata = metadataDao.getAllMetadata()
            val hiddenEntities = allMetadata.filter { it.isHidden }
            for (entity in hiddenEntities) {
                metadataDao.delete(entity)
            }
            clearVaultCache(context)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        deletedCount
    }

    private suspend fun scanFileSuspend(
        context: Context,
        path: String,
        timeoutMs: Long = 5_000L
    ): Uri? = kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { continuation ->
            try {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(path),
                    null
                ) { _, uri ->
                    if (continuation.isActive) {
                        continuation.resume(uri)
                    }
                }
            } catch (_: Exception) {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }

    private data class MediaStoreInsertTarget(
        val collectionUri: Uri,
        val relativePath: String
    )

    private data class ResolvedMoveTarget(
        val uri: Uri?,
        val file: java.io.File,
        val mediaId: Long
    )

    private fun resolveRestoredRelativePath(originalPath: String, isVideo: Boolean): String {
        val fallback = if (isVideo) "Movies/Restored" else "Pictures/Restored"
        if (originalPath.isBlank() || originalPath.startsWith("content://")) return fallback
        val parentPath = java.io.File(originalPath).parent?.replace('\\', '/') ?: return fallback
        val primaryRoot = try {
            @Suppress("DEPRECATION")
            android.os.Environment.getExternalStorageDirectory()?.canonicalPath?.trimEnd('/')
        } catch (_: Exception) {
            null
        } ?: "/storage/emulated/0"
        val relative = when {
            parentPath.startsWith("$primaryRoot/", ignoreCase = true) -> parentPath.substring(primaryRoot.length + 1).trim('/')
            parentPath.startsWith("/sdcard/", ignoreCase = true) -> parentPath.substring("/sdcard/".length).trim('/')
            else -> return fallback
        }
        val topDir = relative.substringBefore('/')
        val allowed = if (isVideo) {
            topDir.equals("DCIM", true) || topDir.equals("Movies", true) || topDir.equals("Pictures", true) || topDir.equals("Download", true)
        } else {
            topDir.equals("DCIM", true) || topDir.equals("Pictures", true) || topDir.equals("Download", true)
        }
        return if (allowed && relative.isNotBlank() && relative.split('/').none { it.startsWith(".") }) {
            relative
        } else {
            fallback
        }
    }

    private fun resolveMediaStoreInsertTarget(
        targetDirectory: java.io.File,
        isVideo: Boolean
    ): MediaStoreInsertTarget? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return null
        val targetPath = try { targetDirectory.canonicalPath } catch (_: Exception) { targetDirectory.absolutePath }
        if (java.io.File(targetDirectory, ".nomedia").exists()) return null
        if (targetPath.split('/').any { it.startsWith(".") }) return null

        val primaryRoot = try {
            @Suppress("DEPRECATION")
            android.os.Environment.getExternalStorageDirectory()?.canonicalPath
        } catch (_: Exception) {
            null
        } ?: "/storage/emulated/0"

        val normalizedRoot = primaryRoot.trimEnd('/')
        val relativePath = when {
            targetPath.equals(normalizedRoot, ignoreCase = true) -> return null
            targetPath.startsWith("$normalizedRoot/", ignoreCase = true) ->
                targetPath.substring(normalizedRoot.length + 1).trim('/')
            targetPath.startsWith("/sdcard/", ignoreCase = true) ->
                targetPath.substring("/sdcard/".length).trim('/')
            else -> return null
        }
        if (relativePath.isBlank()) return null

        val topDir = relativePath.substringBefore('/')
        val collectionUri = when {
            !isVideo && (topDir.equals("Pictures", ignoreCase = true) || topDir.equals("DCIM", ignoreCase = true)) ->
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            isVideo && (topDir.equals("Movies", ignoreCase = true) || topDir.equals("DCIM", ignoreCase = true) || topDir.equals("Pictures", ignoreCase = true)) ->
                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            topDir.equals("Download", ignoreCase = true) || topDir.equals("Downloads", ignoreCase = true) ->
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
            else -> return null
        }
        return MediaStoreInsertTarget(collectionUri, "$relativePath/")
    }

    private fun isExifDateWritable(item: MediaItem, fileName: String): Boolean {
        if (item is MediaItem.Video) return false
        val mime = item.mimeType.lowercase(java.util.Locale.ROOT)
        if (mime.startsWith("video/") || mime.contains("gif") || mime.contains("svg") || mime.contains("bmp")) {
            return false
        }
        val ext = fileName.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)
        return ext in setOf("jpg", "jpeg", "webp", "png", "heic", "heif", "dng") || mime.startsWith("image/")
    }

    private fun stampExifDatesOnFile(file: java.io.File, originalDate: Long) {
        try {
            val targetExif = androidx.exifinterface.media.ExifInterface(file.absolutePath)
            applyExifDateAttributes(targetExif, originalDate)
        } catch (_: Exception) {}
    }

    private fun stampExifDatesOnUri(context: Context, uri: Uri, originalDate: Long) {
        try {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val targetExif = androidx.exifinterface.media.ExifInterface(pfd.fileDescriptor)
                applyExifDateAttributes(targetExif, originalDate)
            }
        } catch (_: Exception) {}
    }

    private fun applyExifDateAttributes(targetExif: androidx.exifinterface.media.ExifInterface, originalDate: Long) {
        val sdf = java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getDefault()
        }
        val formattedDate = sdf.format(java.util.Date(originalDate))
        var dt = targetExif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL)
        if (dt.isNullOrBlank()) {
            dt = targetExif.getAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME)
        }
        if (dt.isNullOrBlank()) {
            dt = formattedDate
        }
        targetExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL, dt)
        targetExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME, dt)
        targetExif.setAttribute(androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED, dt)
        targetExif.saveAttributes()
    }

    private fun queryMediaStoreDataPath(context: Context, uri: Uri): String? {
        if (uri.scheme != android.content.ContentResolver.SCHEME_CONTENT) return null
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(android.provider.MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildUniqueTargetFile(targetDirectory: java.io.File, sourceName: String): java.io.File {
        val initial = java.io.File(targetDirectory, sourceName)
        if (!initial.exists()) return initial
        val baseName = initial.nameWithoutExtension
        val ext = initial.extension
        var counter = 1
        var candidate = initial
        while (candidate.exists()) {
            val newName = if (ext.isNotEmpty()) "${baseName}_$counter.$ext" else "${baseName}_$counter"
            candidate = java.io.File(targetDirectory, newName)
            counter++
        }
        return candidate
    }

    private fun openSourceInputStream(
        context: Context,
        item: MediaItem,
        sourceFile: java.io.File?
    ): java.io.InputStream? {
        if (sourceFile != null && sourceFile.exists() && sourceFile.isFile) {
            try {
                return sourceFile.inputStream()
            } catch (_: Exception) {}
        }
        return try {
            val providerUri = com.hrshd1eux.imava.core.util.MediaFileOperationHelper.getMediaProviderUri(item)
            context.contentResolver.openInputStream(providerUri)
                ?: if (providerUri != item.uri) context.contentResolver.openInputStream(item.uri) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun writeViaMediaStoreInsert(
        context: Context,
        item: MediaItem,
        sourceFile: java.io.File?,
        candidateFile: java.io.File,
        insertTarget: MediaStoreInsertTarget,
        originalDate: Long
    ): ResolvedMoveTarget? {
        val resolver = context.contentResolver
        val isVideo = item is MediaItem.Video || item.mimeType.startsWith("video/", ignoreCase = true)
        val mime = item.mimeType.ifBlank { if (isVideo) "video/mp4" else "image/jpeg" }
        val expectedSize = if (sourceFile != null && sourceFile.exists() && sourceFile.length() > 0L) {
            sourceFile.length()
        } else {
            item.size
        }

        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, candidateFile.name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, insertTarget.relativePath)
            if (originalDate > 0L) {
                put(android.provider.MediaStore.MediaColumns.DATE_TAKEN, originalDate)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val insertedUri = try {
            resolver.insert(insertTarget.collectionUri, values)
        } catch (_: Exception) {
            null
        } ?: return null

        var copySucceeded = false
        try {
            val input = openSourceInputStream(context, item, sourceFile)
            val output = resolver.openOutputStream(insertedUri)
            if (input != null && output != null) {
                val copiedBytes = input.use { src ->
                    output.use { dst ->
                        src.copyTo(dst).also { dst.flush() }
                    }
                }
                copySucceeded = copiedBytes > 0L && (expectedSize <= 0L || copiedBytes == expectedSize)
            } else {
                input?.close()
                output?.close()
            }
        } catch (_: Exception) {
            copySucceeded = false
        }

        if (!copySucceeded) {
            try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
            return null
        }

        if (isExifDateWritable(item, candidateFile.name)) {
            stampExifDatesOnUri(context, insertedUri, originalDate)
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val published = try {
                val publishValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(insertedUri, publishValues, null, null) > 0
            } catch (_: Exception) {
                false
            }
            if (!published) {
                try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
                return null
            }
        }

        val actualPath = queryMediaStoreDataPath(context, insertedUri) ?: candidateFile.absolutePath
        val resolvedFile = java.io.File(actualPath)
        try {
            if (originalDate > 0L && resolvedFile.exists()) {
                resolvedFile.setLastModified(originalDate)
            }
        } catch (_: Exception) {}

        val newMediaId = try { android.content.ContentUris.parseId(insertedUri) } catch (_: Exception) { 0L }
        val verifiedReadable = try {
            resolver.openAssetFileDescriptor(insertedUri, "r")?.use { afd -> afd.length != 0L } == true
        } catch (_: Exception) {
            resolvedFile.exists() && resolvedFile.length() > 0L
        }
        if (newMediaId <= 0L || !verifiedReadable) {
            try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
            return null
        }

        return ResolvedMoveTarget(uri = insertedUri, file = resolvedFile, mediaId = newMediaId)
    }

    private suspend fun writeViaDirectFile(
        context: Context,
        item: MediaItem,
        sourceFile: java.io.File?,
        targetDirectory: java.io.File,
        candidateFile: java.io.File,
        isCopy: Boolean,
        allowRename: Boolean,
        originalDate: Long
    ): Pair<ResolvedMoveTarget?, Boolean> {
        if (!targetDirectory.exists() && !targetDirectory.mkdirs()) {
            return null to false
        }

        val expectedSize = if (sourceFile != null && sourceFile.exists() && sourceFile.length() > 0L) {
            sourceFile.length()
        } else {
            item.size
        }

        var isMoveRenamed = false
        if (!isCopy && allowRename && sourceFile != null && sourceFile.exists()) {
            isMoveRenamed = try { sourceFile.renameTo(candidateFile) } catch (_: Exception) { false }
        }

        if (!isMoveRenamed) {
            val wrote = try {
                val input = openSourceInputStream(context, item, sourceFile) ?: return null to false
                val copiedBytes = input.use { src ->
                    candidateFile.outputStream().use { dst ->
                        src.copyTo(dst).also { dst.flush() }
                    }
                }
                copiedBytes > 0L && (expectedSize <= 0L || copiedBytes == expectedSize)
            } catch (_: Exception) {
                false
            }
            if (!wrote || !candidateFile.exists() || candidateFile.length() <= 0L) {
                try { if (candidateFile.exists()) candidateFile.delete() } catch (_: Exception) {}
                return null to false
            }
        } else if (!candidateFile.exists() || candidateFile.length() <= 0L) {
            return null to false
        }

        if (isExifDateWritable(item, candidateFile.name)) {
            stampExifDatesOnFile(candidateFile, originalDate)
        }
        try {
            if (originalDate > 0L) {
                candidateFile.setLastModified(originalDate)
            }
        } catch (_: Exception) {}

        val isNoMediaTarget = java.io.File(targetDirectory, ".nomedia").exists() ||
            targetDirectory.absolutePath.split('/').any { it.startsWith(".") }

        val scannedUri = if (!isNoMediaTarget) scanFileSuspend(context, candidateFile.absolutePath) else null
        if (scannedUri != null && originalDate > 0L) {
            try {
                val contentValues = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DATE_TAKEN, originalDate)
                }
                context.contentResolver.update(scannedUri, contentValues, null, null)
            } catch (_: Exception) {}
        }

        val parsedId = if (scannedUri != null) {
            try { android.content.ContentUris.parseId(scannedUri) } catch (_: Exception) { 0L }
        } else {
            0L
        }

        if (scannedUri == null) {
            // Destination is unindexed (.nomedia/private or scanner unavailable): keep it visible via discovered_media
            val fallbackId = MediaStoreDataSource.computeStableDiscoveredId(candidateFile.absolutePath)
            val fallbackBucketId = try {
                targetDirectory.canonicalPath.lowercase(java.util.Locale.ROOT).hashCode().toLong()
            } catch (_: Exception) {
                targetDirectory.absolutePath.lowercase(java.util.Locale.ROOT).hashCode().toLong()
            }
            val fileUri = android.net.Uri.fromFile(candidateFile)
            val discoveredItem = if (item is MediaItem.Video) {
                item.copy(
                    id = fallbackId,
                    uri = fileUri,
                    path = candidateFile.absolutePath,
                    dateTaken = originalDate,
                    size = candidateFile.length(),
                    isHidden = false,
                    isTrashed = false,
                    bucketId = fallbackBucketId,
                    bucketName = targetDirectory.name
                )
            } else {
                (item as MediaItem.Photo).copy(
                    id = fallbackId,
                    uri = fileUri,
                    path = candidateFile.absolutePath,
                    dateTaken = originalDate,
                    size = candidateFile.length(),
                    isHidden = false,
                    isTrashed = false,
                    bucketId = fallbackBucketId,
                    bucketName = targetDirectory.name
                )
            }
            mediaStoreDataSource.upsertDiscoveredItem(discoveredItem)
            return ResolvedMoveTarget(uri = fileUri, file = candidateFile, mediaId = fallbackId) to isMoveRenamed
        }

        return ResolvedMoveTarget(uri = scannedUri, file = candidateFile, mediaId = parsedId) to isMoveRenamed
    }

    @androidx.annotation.VisibleForTesting
    internal var overrideAllFilesAccessForTesting: Boolean? = null

    override suspend fun moveOrCopyMedia(
        context: Context,
        items: List<MediaItem>,
        targetDirectory: java.io.File,
        isCopy: Boolean,
        onProgress: ((current: Int, total: Int) -> Unit)?
    ): Result<MoveCopyResult> = withContext(Dispatchers.IO) {
        var count = 0
        var failedCount = 0
        val pathsToReconcile = mutableListOf<String>()
        val failedDeleteItems = mutableListOf<MediaItem>()
        val createdTargetsForFailed = mutableListOf<java.io.File>()
        val createdTargetUrisForFailed = mutableListOf<Uri>()
        val hasAllFilesAccess = overrideAllFilesAccessForTesting ?: (
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
                android.os.Environment.isExternalStorageManager()
            )

        val targetCanonical = try {
            targetDirectory.canonicalPath
        } catch (_: Exception) {
            targetDirectory.absolutePath
        }

        for ((index, item) in items.withIndex()) {
            onProgress?.invoke(index + 1, items.size)
            try {
                val sourceFile = if (item.path.isNotBlank()) java.io.File(item.path) else null
                val sourceParent = sourceFile?.parentFile?.let {
                    try { it.canonicalPath } catch (_: Exception) { it.absolutePath }
                }
                // Avoid moving to the exact same folder
                if (sourceParent != null && sourceParent.equals(targetCanonical, ignoreCase = true)) {
                    continue
                }

                val hasReadableSource = (sourceFile != null && sourceFile.exists() && sourceFile.isFile) ||
                    runCatching {
                        val u = com.hrshd1eux.imava.core.util.MediaFileOperationHelper.getMediaProviderUri(item)
                        context.contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length != 0L } == true
                    }.getOrDefault(false)
                if (!hasReadableSource) {
                    failedCount++
                    continue
                }

                val sourceName = sourceFile?.name?.takeIf { it.isNotBlank() }
                    ?: "media_${item.id}.${if (item is MediaItem.Video) "mp4" else "jpg"}"
                val candidateTarget = buildUniqueTargetFile(targetDirectory, sourceName)
                val originalDate = when {
                    item.dateTaken > 0L -> item.dateTaken
                    sourceFile != null && sourceFile.lastModified() > 0L -> sourceFile.lastModified()
                    else -> System.currentTimeMillis()
                }
                val oldMeta = if (!isCopy) metadataDao.getMetadataForMedia(item.id) else null
                val customLoc = com.hrshd1eux.imava.core.util.ExifLocationUtil.getCustomLocation(context, item.id, item.path)

                var resolvedTarget: ResolvedMoveTarget? = null
                var isMoveRenamed = false

                // Prefer direct atomic rename when All Files Access allows it; otherwise use Scoped Storage MediaStore insert first
                val insertTarget = resolveMediaStoreInsertTarget(
                    targetDirectory = targetDirectory,
                    isVideo = item is MediaItem.Video || item.mimeType.startsWith("video/", ignoreCase = true)
                )
                if (insertTarget != null && (!hasAllFilesAccess || isCopy)) {
                    resolvedTarget = writeViaMediaStoreInsert(
                        context = context,
                        item = item,
                        sourceFile = sourceFile,
                        candidateFile = candidateTarget,
                        insertTarget = insertTarget,
                        originalDate = originalDate
                    )
                }

                if (resolvedTarget == null) {
                    val (directResult, renamed) = writeViaDirectFile(
                        context = context,
                        item = item,
                        sourceFile = sourceFile,
                        targetDirectory = targetDirectory,
                        candidateFile = candidateTarget,
                        isCopy = isCopy,
                        allowRename = hasAllFilesAccess,
                        originalDate = originalDate
                    )
                    resolvedTarget = directResult
                    isMoveRenamed = renamed
                }

                val target = resolvedTarget
                if (target == null || (!target.file.exists() && target.uri == null)) {
                    failedCount++
                    continue
                }

                val targetParentPath = target.file.parentFile?.let {
                    try { it.canonicalPath } catch (_: Exception) { it.absolutePath }
                } ?: targetCanonical
                val targetBucketId = targetParentPath.lowercase(java.util.Locale.ROOT).hashCode().toLong()
                val targetBucketName = target.file.parentFile?.name ?: targetDirectory.name

                var newMetadataSaved = false
                if (target.mediaId != 0L) {
                    if (customLoc != null && target.uri != null) {
                        try {
                            com.hrshd1eux.imava.core.util.ExifLocationUtil.setCustomLocation(
                                context, target.mediaId, target.uri, target.file.absolutePath, customLoc
                            )
                        } catch (_: Exception) {}
                    }

                    val targetSize = if (target.file.exists() && target.file.length() > 0L) target.file.length() else item.size
                    val newEntity = (oldMeta ?: MediaMetadataEntity(
                        mediaId = target.mediaId,
                        isFavorite = item.isFavorite,
                        mimeType = item.mimeType,
                        width = item.width,
                        height = item.height,
                        durationMs = if (item is MediaItem.Video) item.durationMs else 0L
                    )).copy(
                        mediaId = target.mediaId,
                        isTrashed = false,
                        isHidden = false,
                        vaultPath = "",
                        originalPath = target.file.absolutePath,
                        dateTaken = originalDate,
                        size = targetSize,
                        bucketId = targetBucketId,
                        bucketName = targetBucketName
                    )
                    try {
                        metadataDao.insertOrUpdate(newEntity)
                        newMetadataSaved = true
                    } catch (_: Exception) {}
                }

                if (!isCopy) {
                    val oldPath = sourceFile?.absolutePath ?: item.path
                    val isSamePath = oldPath.isNotBlank() &&
                        oldPath.equals(target.file.absolutePath, ignoreCase = true)
                    val isSameContentUri = target.uri != null && target.uri == item.uri

                    evictSecondaryDiskItem(item.id, item.path)

                    if (isMoveRenamed) {
                        // FUSE renameTo already moved the physical file; NEVER call contentResolver.delete(item.uri)
                        // unless item.uri is verified to be a strictly separate MediaStore row still pointing at oldPath.
                        if (oldPath.isNotBlank() && !isSamePath) {
                            pathsToReconcile.add(oldPath)
                        }
                        if (target.mediaId != 0L && target.mediaId != item.id && !isSameContentUri) {
                            val currentUriDataPath = queryMediaStoreDataPath(context, item.uri)
                            if (currentUriDataPath != null &&
                                currentUriDataPath.equals(oldPath, ignoreCase = true) &&
                                !java.io.File(oldPath).exists()
                            ) {
                                try { context.contentResolver.delete(item.uri, null, null) } catch (_: Exception) {}
                            }
                            if (oldMeta != null && newMetadataSaved) {
                                try { metadataDao.delete(oldMeta) } catch (_: Exception) {}
                            }
                        }
                        count++
                    } else if (!isSamePath && !isSameContentUri) {
                        var resolverDeleted = false
                        if (item.uri.scheme == android.content.ContentResolver.SCHEME_CONTENT && target.mediaId != item.id) {
                            val currentUriDataPath = queryMediaStoreDataPath(context, item.uri)
                            if (currentUriDataPath == null || !currentUriDataPath.equals(target.file.absolutePath, ignoreCase = true)) {
                                try {
                                    val rows = context.contentResolver.delete(item.uri, null, null)
                                    if (rows > 0) resolverDeleted = true
                                } catch (_: Exception) {}
                            }
                        }

                        val sourceGone = if (sourceFile != null && sourceFile.exists()) {
                            sourceFile.delete()
                        } else {
                            resolverDeleted || item.uri.scheme != android.content.ContentResolver.SCHEME_CONTENT
                        }

                        if (sourceGone || resolverDeleted) {
                            if (oldPath.isNotBlank()) {
                                pathsToReconcile.add(oldPath)
                            }
                            if (oldMeta != null && oldMeta.mediaId != target.mediaId && newMetadataSaved) {
                                try { metadataDao.delete(oldMeta) } catch (_: Exception) {}
                            }
                            count++
                        } else {
                            // Deletion denied by Scoped Storage without user consent; destination is verified and safe.
                            failedDeleteItems.add(item)
                            createdTargetsForFailed.add(target.file)
                            if (target.uri != null && target.uri.scheme == android.content.ContentResolver.SCHEME_CONTENT) {
                                createdTargetUrisForFailed.add(target.uri)
                            }
                            count++
                        }
                    } else {
                        count++
                    }
                } else {
                    count++
                }
            } catch (e: Exception) {
                e.printStackTrace()
                failedCount++
            }
        }

        if (pathsToReconcile.isNotEmpty()) {
            scanFilesBatchSuspend(context, pathsToReconcile)
        }

        invalidateHiddenTrashedCache()
        invalidateThirdPartyCache()

        Result.success(
            MoveCopyResult(
                successCount = count,
                failedDeleteItems = failedDeleteItems,
                createdTargetsForFailedDeletes = createdTargetsForFailed,
                createdTargetUrisForFailedDeletes = createdTargetUrisForFailed,
                failedCount = failedCount
            )
        )
    }

    private suspend fun scanFilesBatchSuspend(
        context: Context,
        paths: List<String>,
        timeoutMs: Long = 3_000L
    ) {
        if (paths.isEmpty()) return
        kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val remaining = java.util.concurrent.atomic.AtomicInteger(paths.size)
                try {
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        paths.toTypedArray(),
                        null
                    ) { _, _ ->
                        if (remaining.decrementAndGet() <= 0 && continuation.isActive) {
                            continuation.resume(Unit)
                        }
                    }
                } catch (_: Exception) {
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
    }

    override suspend fun recoverLostMovedMedia(): Int = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE)
        val shouldScanStorage = !prefs.getBoolean("moved_media_recovery_v2", false)
        val report = executeRecoveryScan(
            scanStorage = shouldScanStorage,
            collectDiagnostics = false,
            salvageCachedPreviews = false
        )
        if (shouldScanStorage) {
            prefs.edit().putBoolean("moved_media_recovery_v2", true).apply()
        }
        report.autoRecoveredTotal
    }

    override suspend fun runLostMediaRecovery(
        salvageCachedPreviews: Boolean
    ): com.hrshd1eux.imava.core.util.LostMediaScanReport = withContext(Dispatchers.IO) {
        executeRecoveryScan(
            scanStorage = true,
            collectDiagnostics = true,
            salvageCachedPreviews = salvageCachedPreviews
        )
    }

    private suspend fun executeRecoveryScan(
        scanStorage: Boolean,
        collectDiagnostics: Boolean,
        salvageCachedPreviews: Boolean
    ): com.hrshd1eux.imava.core.util.LostMediaScanReport {
        var unhiddenCount = 0
        var pendingPublished = 0
        var reindexedCount = 0
        var salvagedPreviewsCount = 0
        var previewCacheFiles = emptyList<java.io.File>()
        var thumbdataFiles = emptyList<java.io.File>()
        var carvedThumbdataCount = 0
        var scannedVolumesCount = 0
        val cutoffTimeMs = System.currentTimeMillis() - com.hrshd1eux.imava.core.util.MediaRecoveryHelper.RECOVERY_WINDOW_MS
        val hasAllFilesAccess = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R ||
            runCatching { android.os.Environment.isExternalStorageManager() }.getOrDefault(false)

        try {
            unhiddenCount += metadataDao.clearVaultlessHiddenFlags()
            // Restore any row marked hidden whose encrypted vault file is missing while original still exists
            val hiddenRows = try { metadataDao.getHiddenMetadata() } catch (_: Exception) { emptyList() }
            for (entity in hiddenRows) {
                if (entity.vaultPath.isNotBlank() && !java.io.File(entity.vaultPath).exists()) {
                    val originalExistsOnDisk = entity.originalPath.isNotBlank() && java.io.File(entity.originalPath).exists()
                    val existsInMediaStore = originalExistsOnDisk || try {
                        mediaStoreDataSource.fetchMediaByIds(setOf(entity.mediaId)).isNotEmpty()
                    } catch (_: Exception) {
                        false
                    }
                    if (existsInMediaStore) {
                        try {
                            metadataDao.insertOrUpdate(entity.copy(isHidden = false, vaultPath = ""))
                            unhiddenCount++
                        } catch (_: Exception) {}
                    }
                }
            }
            metadataDao.purgeEmptyMetadataRows()

            if (scanStorage || unhiddenCount > 0) {
                pendingPublished = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.publishRecentPendingMoveImages(
                    context = context,
                    cutoffTimeMs = cutoffTimeMs
                )

                val indexedPaths = try {
                    mediaStoreDataSource.fetchActiveMediaPaths()
                } catch (_: Exception) {
                    emptySet()
                }
                val roots = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.collectMoveBugTargetRoots(context)
                val userAlbumDirs = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.collectUserAlbumCanonicalDirs(context)
                scannedVolumesCount = roots.size

                val scanResult = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.scanMoveTargetsForUnindexed(
                    roots = roots,
                    indexedPaths = indexedPaths,
                    cutoffTimeMs = cutoffTimeMs,
                    userAlbumDirs = userAlbumDirs
                )

                if (scanResult.normalFiles.isNotEmpty()) {
                    val normalPaths = scanResult.normalFiles.map { it.absolutePath }
                    normalPaths.chunked(200).forEach { chunk ->
                        scanFilesBatchSuspend(context, chunk, timeoutMs = 8_000L)
                    }
                    reindexedCount += normalPaths.size

                    // Any surviving file MediaScanner skipped goes directly into discovered_media
                    val postScanIndexed = try {
                        mediaStoreDataSource.fetchActiveMediaPaths().mapTo(HashSet()) { it.lowercase(java.util.Locale.ROOT) }
                    } catch (_: Exception) {
                        emptySet()
                    }
                    val stillUnindexed = scanResult.normalFiles.filter {
                        it.absolutePath.lowercase(java.util.Locale.ROOT) !in postScanIndexed
                    }
                    if (stillUnindexed.isNotEmpty()) {
                        mediaStoreDataSource.upsertDiscoveredFiles(stillUnindexed)
                    }
                }

                if (scanResult.noMediaFiles.isNotEmpty()) {
                    reindexedCount += mediaStoreDataSource.upsertDiscoveredFiles(scanResult.noMediaFiles)
                }

                if (collectDiagnostics) {
                    val previewDirs = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.collectAppAndThumbnailCacheDirs(context)
                    previewCacheFiles = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.scanRecentPreviewCaches(
                        previewDirs = previewDirs,
                        cutoffTimeMs = cutoffTimeMs
                    )
                    thumbdataFiles = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.collectRecentThumbdataFiles(
                        previewDirs = previewDirs,
                        cutoffTimeMs = cutoffTimeMs
                    )
                    carvedThumbdataCount = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.countDistinctCarvedThumbdataJpegs(
                        thumbdataFiles = thumbdataFiles
                    )

                    if (salvageCachedPreviews) {
                        salvagedPreviewsCount = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.salvagePreviewsStreaming(
                            context = context,
                            standaloneFiles = previewCacheFiles,
                            thumbdataFiles = thumbdataFiles,
                            targetSubfolder = "Recovered_Previews"
                        )
                    }
                }
            }

            if (unhiddenCount > 0 || pendingPublished > 0 || reindexedCount > 0 || salvagedPreviewsCount > 0) {
                invalidateHiddenTrashedCache()
                invalidateThirdPartyCache()
                mediaStoreDataSource.invalidateBucketsCache()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return com.hrshd1eux.imava.core.util.LostMediaScanReport(
            unhiddenFlagsRestored = unhiddenCount,
            pendingPublishedCount = pendingPublished,
            reindexedFilesCount = reindexedCount,
            salvagedPreviewFilesCount = salvagedPreviewsCount,
            previewCacheFiles = previewCacheFiles,
            thumbdataFiles = thumbdataFiles,
            carvedThumbdataCount = carvedThumbdataCount,
            scannedVolumesCount = scannedVolumesCount,
            hasAllFilesAccess = hasAllFilesAccess,
            recoveryWindowDays = com.hrshd1eux.imava.core.util.MediaRecoveryHelper.RECOVERY_WINDOW_DAYS
        )
    }

    override suspend fun shiftMediaTimestamps(
        context: Context,
        items: List<MediaItem>,
        offsetMillis: Long,
        exactTimestamp: Long?
    ): Result<Int> = withContext(Dispatchers.IO) {
        var count = 0
        for (item in items) {
            val newDate = exactTimestamp ?: (item.dateTaken + offsetMillis).coerceAtLeast(0L)
            val success = updateMediaDateTaken(context, item, newDate)
            if (success) count++
        }
        Result.success(count)
    }

    override fun evictSecondaryDiskItem(mediaId: Long, path: String) {
        mediaStoreDataSource.evictItem(mediaId, path)
        thirdPartyCache = thirdPartyCache.filterNot { it.id == mediaId || (path.isNotBlank() && it.path == path) }
        thirdPartyCacheTime = 0L
        mediaStoreDataSource.invalidateBucketsCache()
        invalidateSnapshotCache()
    }

    override suspend fun purgeThumbnailCaches(): Int = withContext(Dispatchers.IO) {
        mediaStoreDataSource.purgeThumbnailCaches()
    }

    override fun invalidateThirdPartyCache() {
        thirdPartyCacheTime = 0L
        thirdPartyCacheChecked = false
        mediaStoreDataSource.invalidateBucketsCache()
        invalidateSnapshotCache()
    }

    override fun getSecondaryDiskMedia(): List<MediaItem> = mediaStoreDataSource.getSecondaryDiskMedia()

    override suspend fun getAllMediaItemsDirect(): List<MediaItem> = withContext(Dispatchers.IO) {
        mediaStoreDataSource.fetchMedia(limit = 0, offset = 0)
    }

    override suspend fun getAllMetadata(): List<MediaMetadataEntity> = withContext(Dispatchers.IO) {
        metadataDao.getAllMetadata()
    }

    override suspend fun restoreMetadata(items: List<MediaMetadataEntity>) = withContext(Dispatchers.IO) {
        items.chunked(500).forEach { chunk ->
            metadataDao.insertOrUpdateBatch(chunk)
        }
    }
}
