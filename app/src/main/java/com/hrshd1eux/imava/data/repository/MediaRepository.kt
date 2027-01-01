package com.hrshd1eux.imava.data.repository

import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.data.media.DeepScanResult
import com.hrshd1eux.imava.data.media.MediaTypeFilter
import com.hrshd1eux.imava.data.model.MediaItem
import kotlinx.coroutines.flow.Flow

data class DatePositionHeader(
    val title: String,
    val positionIndex: Int,
    val label: String = ""
)

data class MoveCopyResult(
    val successCount: Int,
    val failedDeleteItems: List<MediaItem> = emptyList(),
    val createdTargetsForFailedDeletes: List<java.io.File> = emptyList(),
    val createdTargetUrisForFailedDeletes: List<android.net.Uri> = emptyList(),
    val failedCount: Int = 0
)

interface MediaRepository {
    fun getMediaFlow(bucketId: Long? = null, sortOrder: com.hrshd1eux.imava.ui.SortOrder = com.hrshd1eux.imava.ui.SortOrder.NEWEST_FIRST, mediaType: MediaTypeFilter = MediaTypeFilter.ALL): Flow<List<MediaItem>>
    fun getMediaFlowForBuckets(
        bucketId: Long? = null,
        bucketIds: List<Long>? = null,
        sortOrder: com.hrshd1eux.imava.ui.SortOrder = com.hrshd1eux.imava.ui.SortOrder.NEWEST_FIRST,
        mediaType: MediaTypeFilter = MediaTypeFilter.ALL
    ): Flow<List<MediaItem>> = getMediaFlow(bucketId, sortOrder, mediaType)
    suspend fun loadMediaPaged(
        limit: Int,
        offset: Int,
        bucketId: Long? = null,
        bucketIds: List<Long>? = null,
        sortOrder: com.hrshd1eux.imava.ui.SortOrder = com.hrshd1eux.imava.ui.SortOrder.NEWEST_FIRST,
        mediaType: MediaTypeFilter = MediaTypeFilter.ALL
    ): List<MediaItem>
    suspend fun getTotalMediaCount(
        bucketId: Long? = null,
        bucketIds: List<Long>? = null,
        mediaType: MediaTypeFilter = MediaTypeFilter.ALL
    ): Int
    suspend fun getBuckets(): List<BucketInfo>
    fun getBucketsFlow(): Flow<List<BucketInfo>>
    
    suspend fun toggleFavorite(mediaItem: MediaItem)
    suspend fun toggleFavoriteBatch(mediaIds: Set<Long>)
    suspend fun toggleHidden(context: android.content.Context, mediaItem: MediaItem, isDecoy: Boolean = false)
    suspend fun toggleTrashed(mediaItem: MediaItem)
    
    fun getFavoriteMediaFlow(): Flow<List<MediaItem>>
    fun getTrashedMediaFlow(): Flow<List<MediaItem>>
    fun getHiddenMediaFlow(isVaultUnlocked: Boolean = false, isDecoy: Boolean = false): Flow<List<MediaItem>>
    suspend fun saveEditedVaultPhoto(context: android.content.Context, originalItem: com.hrshd1eux.imava.data.model.MediaItem.Photo, editedBitmap: android.graphics.Bitmap): Boolean
    suspend fun deleteMetadataPermanently(mediaId: Long)
    suspend fun rollbackPendingVaultHide(mediaId: Long) = deleteMetadataPermanently(mediaId)
    suspend fun deleteOrphanedMetadata(activeIds: List<Long>)
    suspend fun getActiveMediaIds(): List<Long>
    suspend fun getMediaByIds(ids: Set<Long>): List<MediaItem>
    suspend fun searchMedia(query: String): List<MediaItem>
    suspend fun scanSecondaryMediaDirectories(): DeepScanResult
    suspend fun scanSecondaryMediaDirectories(forceFullScan: Boolean): DeepScanResult = scanSecondaryMediaDirectories()
    suspend fun fetchThirdPartyAppMedia(): List<MediaItem>
    suspend fun renameMedia(context: android.content.Context, mediaItem: MediaItem, newDisplayName: String): Boolean
    suspend fun batchRenameMedia(context: android.content.Context, itemsWithNewNames: List<Pair<MediaItem, String>>): Int
    suspend fun updateMediaDateTaken(context: android.content.Context, mediaItem: MediaItem, newDateMs: Long): Boolean
    suspend fun purgeExpiredTrashMedia(): Int
    suspend fun recoverLostMovedMedia(): Int = 0
    suspend fun runLostMediaRecovery(
        salvageCachedPreviews: Boolean = false
    ): com.hrshd1eux.imava.core.util.LostMediaScanReport = com.hrshd1eux.imava.core.util.LostMediaScanReport()
    suspend fun clearVaultCache(context: android.content.Context)
    suspend fun importUriToVault(context: android.content.Context, uri: android.net.Uri, isDecoy: Boolean = false): Boolean
    suspend fun restoreAllVaultMedia(context: android.content.Context): Int
    suspend fun deleteAllVaultData(context: android.content.Context): Int
    suspend fun moveOrCopyMedia(context: android.content.Context, items: List<MediaItem>, targetDirectory: java.io.File, isCopy: Boolean, onProgress: ((current: Int, total: Int) -> Unit)? = null): Result<MoveCopyResult>
    suspend fun shiftMediaTimestamps(context: android.content.Context, items: List<MediaItem>, offsetMillis: Long, exactTimestamp: Long? = null): Result<Int>
    suspend fun updateMediaTags(mediaId: Long, tags: List<String>)
    suspend fun bulkUpdateMediaTags(itemIds: Set<Long>, tagsToAdd: Set<String>, tagsToRemove: Set<String>)
    suspend fun deleteTagFromAllMedia(tag: String): Int = 0
    suspend fun renameTagAcrossAllMedia(oldTag: String, newTag: String): Int = 0
    suspend fun saveOcrText(mediaId: Long, text: String)
    suspend fun getOcrText(mediaId: Long): String?
    fun evictSecondaryDiskItem(mediaId: Long, path: String = "")
    suspend fun purgeThumbnailCaches(): Int
    fun observeMediaChanges(): Flow<Unit>
    fun invalidateThirdPartyCache()
    fun getSecondaryDiskMedia(): List<MediaItem>
    suspend fun getAllMediaItemsDirect(): List<MediaItem>
    suspend fun getAllMetadata(): List<com.hrshd1eux.imava.data.database.MediaMetadataEntity>
    suspend fun restoreMetadata(items: List<com.hrshd1eux.imava.data.database.MediaMetadataEntity>)
}
