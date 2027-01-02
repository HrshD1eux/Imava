package com.hrshd1eux.imava.data.media

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.hrshd1eux.imava.data.model.MediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val QUERY_ARG_MATCH_NOMEDIA = "android:query-arg-match-nomedia"

private val THIRD_PARTY_PATH_PATTERNS = arrayOf(
    // WhatsApp (Personal, Business, Mods)
    "%/WhatsApp/%Sent/%",
    "%/WhatsApp/%Private/%",
    "%/WhatsApp/%Animated Gifs/%",
    "%/WhatsApp/%.Shared/%",
    "%/WhatsApp/%Stickers/%",
    "%/WhatsApp Business/%Sent/%",
    "%/WhatsApp Business/%Private/%",
    "%/GBWhatsApp/%",
    "%/FMWhatsApp/%",
    "%/YoWhatsApp/%",
    "%/WhatsApp Plus/%",
    "%/com.whatsapp/%",
    "%/com.whatsapp.w4b/%",

    // Telegram
    "%/Telegram/%",
    "%/org.telegram.messenger/%",

    // Instagram
    "%/Instagram/%",
    "%/com.instagram.android/%",

    // Snapchat
    "%/Snapchat/%",
    "%/com.snapchat.android/%",

    // Messenger & Facebook
    "%/Messenger/%",
    "%/Facebook/%",
    "%/com.facebook.orca/%",

    // Other social & messaging apps
    "%/Discord/%",
    "%/com.discord/%",
    "%/Signal/%",
    "%/org.thoughtcrime.securesms/%",
    "%/Viber/%",
    "%/Twitter/%",
    "%/com.twitter.android/%",
    "%/Reddit/%",
    "%/TikTok/%",
    "%/WeChat/%",
    "%/MicroMsg/%",
    "%/Line/%",

    // Vaults & Privacy Folders
    "%/%.hidden/%",
    "%/%.secret/%",
    "%/%.vault/%",
    "%/%.private/%",
    "%/%.calculator/%",
    "%/%.safe/%",
    "%/%.locked/%"
)

private val THIRD_PARTY_SELECTION: String by lazy {
    val pathConditions = THIRD_PARTY_PATH_PATTERNS.joinToString(" OR ") {
        "${MediaStore.Files.FileColumns.DATA} LIKE ?"
    }
    val imageExtensions = "(${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.jpg' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.jpeg' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.png' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.webp' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.gif' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.heic' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.heif' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.bmp' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.dng' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.svg' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.avif' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.arw' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.cr2' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.cr3' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.nef' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.nrw' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.raf' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.orf' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.rw2' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.pef' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.srw')"
    val videoExtensions = "(${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.mp4' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.mkv' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.mov' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.avi' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.webm' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.3gp' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.m4v' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.wmv' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.flv' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.asf' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.3g2' OR ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE '%.m2ts')"
    val mediaMatch = "($imageExtensions OR $videoExtensions OR ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'image/%' OR ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'video/%')"

    // Strictly exclude system thumbnail and cache directories from MediaStore queries
    val notThumbnailSql = "(${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.thumbnails/%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.cache/%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.thumbs/%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/Android/data/%/cache/%' AND ${MediaStore.Files.FileColumns.DISPLAY_NAME} NOT LIKE '.thumb%')"

    // Only target recognized app hidden media or user storage folders, strictly excluding thumbnail caches
    val userFolderNomedia = "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = 0 AND (${MediaStore.Files.FileColumns.DATA} LIKE '%/Pictures/%' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%/DCIM/%' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%/Download/%' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%/Documents/%' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%/Movies/%'))"

    "((($pathConditions) OR $userFolderNomedia) AND $mediaMatch AND $notThumbnailSql)"
}

data class DeepScanResult(
    val newCount: Int,
    val totalCount: Int
)

enum class MediaTypeFilter {
    ALL,
    IMAGES,
    VIDEOS
}

class MediaStoreDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val discoveredMediaDao: com.hrshd1eux.imava.data.database.DiscoveredMediaDao? = null,
    private val scannedDirectoryDao: com.hrshd1eux.imava.data.database.ScannedDirectoryDao? = null
) {
    companion object {
        /**
         * Generates a deterministic negative 64-bit FNV-1a ID for unindexed / .nomedia files
         * so discovered_media primary keys never collide with positive MediaStore _ID values.
         */
        fun computeStableDiscoveredId(path: String): Long {
            var hash = -0x340d631b7bdddcdbL // FNV-1a 64-bit offset basis (0xcbf29ce484222325)
            val prime = 0x100000001b3L
            for (ch in path) {
                hash = hash xor ch.code.toLong()
                hash *= prime
            }
            val positive = hash and Long.MAX_VALUE
            return if (positive == 0L) -1L else -positive
        }
    }
    private val contentResolver: ContentResolver get() = context.contentResolver
    private val _secondaryMediaChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val secondaryDiskMediaCache = java.util.concurrent.CopyOnWriteArrayList<MediaItem>()
    private val cacheLoadMutex = Mutex()
    @Volatile
    private var isCacheLoaded = false
    @Volatile
    private var lastFreshMediaScanMs = 0L

    /**
     * Loads persisted discovered media directly from Room SQLite (`discovered_media`) on first access.
     * Trusts the database with zero `File.exists()` loops on boot (~1-2ms).
     * Performs a one-time migration from legacy `deep_scan_cache.json` if needed, then deletes the JSON file.
     */
    suspend fun ensureDiscoveredMediaLoaded() {
        if (isCacheLoaded) return
        cacheLoadMutex.withLock {
            if (isCacheLoaded) return
            withContext(Dispatchers.IO) {
                try {
                    val dao = discoveredMediaDao
                    if (dao != null) {
                        val dbEntities = dao.getAllDiscoveredMedia()
                        if (dbEntities.isNotEmpty()) {
                            val validItems = dbEntities.mapNotNull { entity ->
                                if (!isThumbnailOrCachePath(entity.path)) entity.toMediaItem() else null
                            }
                            secondaryDiskMediaCache.clear()
                            secondaryDiskMediaCache.addAll(validItems)
                            return@withContext
                        }
                    }

                    val legacyItems = readLegacyJsonCacheOnce()
                    if (legacyItems.isNotEmpty()) {
                        secondaryDiskMediaCache.clear()
                        secondaryDiskMediaCache.addAll(legacyItems)
                        if (dao != null) {
                            try {
                                val entities = legacyItems.map {
                                    com.hrshd1eux.imava.data.database.DiscoveredMediaEntity.fromMediaItem(it)
                                }
                                entities.chunked(500).forEach { chunk ->
                                    dao.insertOrUpdateBatch(chunk)
                                }
                                deleteLegacyJsonCacheFile()
                            } catch (_: Exception) {}
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isCacheLoaded = true
                }
            }
        }
    }

    fun fetchSecondaryMediaIds(): List<Long> = secondaryDiskMediaCache.map { it.id }

    fun getSecondaryDiskMedia(): List<MediaItem> = secondaryDiskMediaCache

    fun notifySecondaryMediaChanged() {
        invalidateBucketsCache()
        _secondaryMediaChanges.tryEmit(Unit)
    }

    fun observeMediaStore(): Flow<Unit> = merge(
        callbackFlow {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    trySend(Unit)
                }
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    trySend(Unit)
                }
            }
            try {
                contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
            } catch (_: Exception) {}
            try {
                contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
            } catch (_: Exception) {}
            try {
                contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer)
            } catch (_: Exception) {}

            // Immediate kernel-level filesystem watcher for screenshots and camera photos.
            // Guarantees zero latency (<100ms) on low-end and older devices without waiting for OS scanner.
            val fileObservers = mutableListOf<FileObserver>()
            val watchDirs = listOfNotNull(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera"),
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Screenshots"),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Screenshots")
            ).filter { it.exists() && it.isDirectory }

            for (dir in watchDirs) {
                try {
                    val mask = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE
                    val fo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        object : FileObserver(dir, mask) {
                            override fun onEvent(event: Int, path: String?) {
                                if (!path.isNullOrBlank() && !path.startsWith(".")) {
                                    val fullPath = File(dir, path).absolutePath
                                    MediaScannerConnection.scanFile(context, arrayOf(fullPath), null) { _, _ ->
                                        trySend(Unit)
                                    }
                                    trySend(Unit)
                                }
                            }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        object : FileObserver(dir.absolutePath, mask) {
                            override fun onEvent(event: Int, path: String?) {
                                if (!path.isNullOrBlank() && !path.startsWith(".")) {
                                    val fullPath = File(dir, path).absolutePath
                                    MediaScannerConnection.scanFile(context, arrayOf(fullPath), null) { _, _ ->
                                        trySend(Unit)
                                    }
                                    trySend(Unit)
                                }
                            }
                        }
                    }
                    fo.startWatching()
                    fileObservers.add(fo)
                } catch (_: Exception) {}
            }

            trySend(Unit)

            awaitClose {
                try {
                    contentResolver.unregisterContentObserver(observer)
                } catch (_: Exception) {}
                fileObservers.forEach { try { it.stopWatching() } catch (_: Exception) {} }
            }
        },
        _secondaryMediaChanges
    )

    private fun getMediaTypeCondition(mediaType: MediaTypeFilter): String {
        val notThumbnail = "AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.thumbnails/%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.cache/%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.thumbs/%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/Android/data/%/cache/%'"
        return when (mediaType) {
            MediaTypeFilter.ALL -> "(${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}) OR (${MediaStore.Files.FileColumns.MEDIA_TYPE} = 0 AND (${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'image/%' OR ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'video/%') $notThumbnail))"
            MediaTypeFilter.IMAGES -> "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE} OR (${MediaStore.Files.FileColumns.MEDIA_TYPE} = 0 AND ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'image/%' $notThumbnail))"
            MediaTypeFilter.VIDEOS -> "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO} OR (${MediaStore.Files.FileColumns.MEDIA_TYPE} = 0 AND ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE 'video/%' $notThumbnail))"
        }
    }

    suspend fun getTotalMediaCount(
        bucketId: Long? = null,
        bucketIds: List<Long>? = null,
        mediaType: MediaTypeFilter = MediaTypeFilter.ALL
    ): Int = withContext(Dispatchers.IO) {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns._ID)
        val mediaTypeCondition = getMediaTypeCondition(mediaType)
        val notTrashedSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " AND (is_trashed IS NULL OR is_trashed = 0)" else ""
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val baseCondition = "$mediaTypeCondition$notTrashedSql$notPendingSql"

        val effectiveBucketIds = if (!bucketIds.isNullOrEmpty()) bucketIds else if (bucketId != null) listOf(bucketId) else null
        val selection = if (!effectiveBucketIds.isNullOrEmpty()) {
            val placeholders = effectiveBucketIds.joinToString(",") { "?" }
            "$baseCondition AND ${MediaStore.Files.FileColumns.BUCKET_ID} IN ($placeholders)"
        } else {
            baseCondition
        }
        val selectionArgs = effectiveBucketIds?.map { it.toString() }?.toTypedArray()

        try {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                contentResolver.query(collection, projection, selection, selectionArgs, null)
            }
            cursor?.use { it.count } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    suspend fun fetchMedia(
        limit: Int,
        offset: Int,
        bucketId: Long? = null,
        bucketIds: List<Long>? = null,
        includeTrashed: Boolean = false,
        isAscending: Boolean = false,
        mediaType: MediaTypeFilter = MediaTypeFilter.ALL
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val mediaList = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri("external")

        val projectionList = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            "orientation",
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add("is_trashed")
        }
        val projection = projectionList.toTypedArray()

        val mediaTypeCondition = getMediaTypeCondition(mediaType)
        val notTrashedSql = if (!includeTrashed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " AND (is_trashed IS NULL OR is_trashed = 0)" else ""
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val baseCondition = "$mediaTypeCondition$notTrashedSql$notPendingSql"

        val effectiveBucketIds = if (!bucketIds.isNullOrEmpty()) bucketIds else if (bucketId != null) listOf(bucketId) else null
        val selection = if (!effectiveBucketIds.isNullOrEmpty()) {
            val placeholders = effectiveBucketIds.joinToString(",") { "?" }
            "$baseCondition AND ${MediaStore.Files.FileColumns.BUCKET_ID} IN ($placeholders)"
        } else {
            baseCondition
        }

        val selectionArgs = effectiveBucketIds?.map { it.toString() }?.toTypedArray()

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    if (limit > 0) {
                        putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                        putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
                    }
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    putStringArray(
                        ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(
                            MediaStore.Files.FileColumns.DATE_TAKEN,
                            MediaStore.Files.FileColumns.DATE_ADDED,
                            MediaStore.Files.FileColumns._ID
                        )
                    )
                    putInt(
                        ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        if (isAscending) ContentResolver.QUERY_SORT_DIRECTION_ASCENDING else ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(
                        MediaStore.QUERY_ARG_MATCH_TRASHED,
                        if (includeTrashed) MediaStore.MATCH_INCLUDE else MediaStore.MATCH_EXCLUDE
                    )
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                val dir = if (isAscending) "ASC" else "DESC"
                val sortOrder = "${MediaStore.Files.FileColumns.DATE_TAKEN} $dir, ${MediaStore.Files.FileColumns.DATE_ADDED} $dir, ${MediaStore.Files.FileColumns._ID} $dir${if (limit > 0) " LIMIT $limit OFFSET $offset" else ""}"
                contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)
            }
        } catch (e: Exception) {
            null
        }

        cursor?.use {
            val indices = MediaCursorIndices(it)
            while (it.moveToNext()) {
                val item = it.extractMediaItem(indices)
                if (includeTrashed || !item.isTrashed) {
                    mediaList.add(item)
                }
            }
        }

        // Check for freshly captured media (last 15 mins) or media whose DATE_TAKEN is not yet populated.
        // Throttled to once every 15 seconds so rapid tab switches / reloads do not cascade MediaScanner refreshes.
        val nowCheckMs = System.currentTimeMillis()
        if (offset == 0 && !isAscending && limit > 0 && (nowCheckMs - lastFreshMediaScanMs) >= 15_000L) {
            lastFreshMediaScanMs = nowCheckMs
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                try {
                    val nowSecs = System.currentTimeMillis() / 1000L
                    val freshCutoffSecs = nowSecs - 900L // last 15 mins
                    val recentCutoffSecs = nowSecs - 86400L // last 24 hours
                    val recentUnindexedCondition = "$selection AND (${MediaStore.Files.FileColumns.DATE_ADDED} >= $freshCutoffSecs OR ((${MediaStore.Files.FileColumns.DATE_TAKEN} IS NULL OR ${MediaStore.Files.FileColumns.DATE_TAKEN} <= 0) AND ${MediaStore.Files.FileColumns.DATE_ADDED} >= $recentCutoffSecs))"
                    val recentCursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val qArgs = Bundle().apply {
                            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, recentUnindexedCondition)
                            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                            putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(MediaStore.Files.FileColumns.DATE_ADDED))
                            putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
                            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                            putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                            putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                            putInt(ContentResolver.QUERY_ARG_LIMIT, 50)
                        }
                        contentResolver.query(collection, projection, qArgs, null)
                    } else {
                        val sOrder = "${MediaStore.Files.FileColumns.DATE_ADDED} DESC LIMIT 50"
                        contentResolver.query(collection, projection, recentUnindexedCondition, selectionArgs, sOrder)
                    }
                    val pathsToScan = mutableListOf<String>()
                    recentCursor?.use { rCur ->
                        val rIndices = MediaCursorIndices(rCur)
                        while (rCur.moveToNext()) {
                            val item = rCur.extractMediaItem(rIndices)
                            if (item.path.isNotBlank() && File(item.path).exists()) {
                                pathsToScan.add(item.path)
                            }
                        }
                    }
                    if (pathsToScan.isNotEmpty()) {
                        MediaScannerConnection.scanFile(context, pathsToScan.toTypedArray(), null, null)
                        // MediaStore ContentObserver will fire → observeMediaStore() → natural UI refresh
                    }
                } catch (_: Exception) {}
            }
        }
        mediaList
    }

    suspend fun fetchTrashedMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return@withContext emptyList()
        }
        val mediaList = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            "orientation",
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            "is_trashed",
            "date_expires"
        )

        val trashedCondition = "${getMediaTypeCondition(MediaTypeFilter.ALL)} OR (${MediaStore.Files.FileColumns.DATA} LIKE '%.jpg' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%.jpeg' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%.png' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%.webp' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%.mp4' OR ${MediaStore.Files.FileColumns.DATA} LIKE '%.mov')"

        val queryArgs = Bundle().apply {
            putString(
                ContentResolver.QUERY_ARG_SQL_SELECTION,
                trashedCondition
            )
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.Files.FileColumns.DATE_ADDED)
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
            )
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
        }

        val cursor = try {
            contentResolver.query(collection, projection, queryArgs, null)
        } catch (e: Exception) {
            null
        }

        cursor?.use {
            val indices = MediaCursorIndices(it)
            while (it.moveToNext()) {
                val item = it.extractMediaItem(indices)
                if (item.isTrashed) {
                    mediaList.add(item)
                }
            }
        }
        mediaList
    }

    suspend fun fetchActiveMediaIds(): List<Long> = withContext(Dispatchers.IO) {
        val ids = mutableListOf<Long>()
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns._ID)
        val notTrashedSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " AND (is_trashed IS NULL OR is_trashed = 0)" else ""
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val selection = "${getMediaTypeCondition(MediaTypeFilter.ALL)}$notTrashedSql$notPendingSql"

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(
                        ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(MediaStore.Files.FileColumns.DATE_ADDED)
                    )
                    putInt(
                        ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                contentResolver.query(collection, projection, selection, null, "${MediaStore.Files.FileColumns.DATE_ADDED} DESC")
            }
        } catch (_: Exception) {
            null
        }

        cursor?.use {
            val idCol = it.getColumnIndex(MediaStore.Files.FileColumns._ID)
            if (idCol != -1) {
                while (it.moveToNext()) {
                    ids.add(it.getLong(idCol))
                }
            }
        }
        ids
    }

    /** Returns normalized paths of all non-trashed, non-pending active MediaStore and discovered items. */
    suspend fun fetchActiveMediaPaths(): Set<String> = withContext(Dispatchers.IO) {
        val paths = HashSet<String>(1024)
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
        val notTrashedSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " AND (is_trashed IS NULL OR is_trashed = 0)" else ""
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val selection = "${getMediaTypeCondition(MediaTypeFilter.ALL)}$notTrashedSql$notPendingSql"

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                contentResolver.query(collection, projection, selection, null, null)
            }
        } catch (_: Exception) {
            null
        }

        cursor?.use {
            val dataCol = it.getColumnIndex(MediaStore.Files.FileColumns.DATA)
            if (dataCol != -1) {
                while (it.moveToNext()) {
                    val p = it.getString(dataCol)
                    if (!p.isNullOrBlank()) paths.add(p)
                }
            }
        }
        ensureDiscoveredMediaLoaded()
        secondaryDiskMediaCache.forEach { item ->
            if (item.path.isNotBlank()) paths.add(item.path)
        }
        paths
    }

    suspend fun fetchMediaByIds(ids: Set<Long>): List<MediaItem> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyList()

        val mediaList = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri("external")

        val projectionList = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            "orientation",
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add("is_trashed")
        }
        val projection = projectionList.toTypedArray()

        // Chunk IDs to stay well within SQLite variable limits
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val notPendingPathSql = " AND (${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.pending-%')"
        ids.chunked(500).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val selection = "${MediaStore.Files.FileColumns._ID} IN ($placeholders) AND ${getMediaTypeCondition(MediaTypeFilter.ALL)}$notPendingSql$notPendingPathSql"
            val selectionArgs = chunk.map { it.toString() }.toTypedArray()

            val cursor = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val queryArgs = Bundle().apply {
                        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                        putStringArray(
                            ContentResolver.QUERY_ARG_SORT_COLUMNS,
                            arrayOf(MediaStore.Files.FileColumns.DATE_TAKEN, MediaStore.Files.FileColumns.DATE_ADDED)
                        )
                        putInt(
                            ContentResolver.QUERY_ARG_SORT_DIRECTION,
                            ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                        )
                        putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                        putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                    }
                    contentResolver.query(collection, projection, queryArgs, null)
                } else {
                    val sortOrder = "${MediaStore.Files.FileColumns.DATE_TAKEN} DESC, ${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                    contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)
                }
            } catch (e: Exception) {
                null
            }

            cursor?.use {
                val indices = MediaCursorIndices(it)
                while (it.moveToNext()) {
                    mediaList.add(it.extractMediaItem(indices))
                }
            }
        }
        mediaList
    }

    // ── Bucket cache ──────────────────────────────────────────────────────────
    // fetchBuckets() scans the entire MediaStore every call. Cache the result for
    // 10 seconds so switching to the Albums tab is instant — the tab switch happens
    // in <16ms with a cache hit instead of a 300-800ms full table scan.
    @Volatile private var bucketsCache: List<BucketInfo> = emptyList()
    @Volatile private var bucketsCacheTime: Long = 0L
    private val BUCKETS_CACHE_TTL = 10_000L

    fun invalidateBucketsCache() { bucketsCacheTime = 0L }

    suspend fun fetchBuckets(): List<BucketInfo> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - bucketsCacheTime < BUCKETS_CACHE_TTL && bucketsCache.isNotEmpty()) {
            return@withContext bucketsCache
        }
        val fresh = fetchBucketsInternal()
        bucketsCache = fresh
        bucketsCacheTime = now
        fresh
    }

    private suspend fun fetchBucketsInternal(): List<BucketInfo> = withContext(Dispatchers.IO) {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.DATE_TAKEN
        )
        val notTrashedSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " AND (is_trashed IS NULL OR is_trashed = 0)" else ""
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val selection = "${getMediaTypeCondition(MediaTypeFilter.ALL)}$notTrashedSql$notPendingSql"

        val bucketCounts = mutableMapOf<Long, Int>()
        val bucketNames = mutableMapOf<Long, String>()
        val bucketPaths = mutableMapOf<Long, String>()
        val bucketCoverUris = mutableMapOf<Long, Uri>()
        val bucketCoverCandidates = mutableMapOf<Long, MutableList<Pair<Long, Uri>>>()
        val bucketMediaIds = mutableMapOf<Long, MutableSet<Long>>()
        val bucketLatestTimestamp = mutableMapOf<Long, Long>()
        val seenMediaStorePaths = HashSet<String>(1024)

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(
                        ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(
                            MediaStore.Files.FileColumns.DATE_TAKEN,
                            MediaStore.Files.FileColumns.DATE_ADDED
                        )
                    )
                    putInt(
                        ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                val sortOrder = "${MediaStore.Files.FileColumns.DATE_TAKEN} DESC, ${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                contentResolver.query(collection, projection, selection, null, sortOrder)
            }
        } catch (_: Exception) {
            try {
                val fallbackProjection = arrayOf(
                    MediaStore.Files.FileColumns._ID,
                    MediaStore.Files.FileColumns.BUCKET_ID,
                    MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
                    MediaStore.Files.FileColumns.DATA,
                    MediaStore.Files.FileColumns.MEDIA_TYPE,
                    MediaStore.Files.FileColumns.DATE_ADDED
                )
                val baseSelection = getMediaTypeCondition(MediaTypeFilter.ALL)
                val fallbackSort = "${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                contentResolver.query(collection, fallbackProjection, baseSelection, null, fallbackSort)
            } catch (_: Exception) {
                null
            }
        }

        cursor?.use {
            val idCol = it.getColumnIndex(MediaStore.Files.FileColumns._ID)
            val bucketIdCol = it.getColumnIndex(MediaStore.Files.FileColumns.BUCKET_ID)
            val nameCol = it.getColumnIndex(MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME)
            val pathCol = it.getColumnIndex(MediaStore.Files.FileColumns.DATA)
            val mediaTypeCol = it.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val dateTakenCol = it.getColumnIndex(MediaStore.Files.FileColumns.DATE_TAKEN)
            val dateAddedCol = it.getColumnIndex(MediaStore.Files.FileColumns.DATE_ADDED)
            val dateModCol = it.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)

            while (it.moveToNext()) {
                val bIdRaw = if (bucketIdCol != -1) it.getLong(bucketIdCol) else 0L
                val filePath = if (pathCol != -1) it.getString(pathCol) else null
                val bucketId = if (bIdRaw != 0L) {
                    bIdRaw
                } else if (!filePath.isNullOrBlank()) {
                    val parent = filePath.substringBeforeLast('/', "")
                    if (parent.isNotEmpty()) parent.lowercase(java.util.Locale.ROOT).hashCode().toLong() else 0L
                } else {
                    0L
                }
                if (bucketId == 0L) continue

                val count = (bucketCounts[bucketId] ?: 0) + 1
                bucketCounts[bucketId] = count
                if (!filePath.isNullOrBlank()) {
                    seenMediaStorePaths.add(filePath.trim().lowercase(java.util.Locale.ROOT))
                }
                val rowMediaId = if (idCol != -1) it.getLong(idCol) else 0L
                if (rowMediaId > 0L) {
                    bucketMediaIds.getOrPut(bucketId) { HashSet() }.add(rowMediaId)
                }

                val parent = if (!filePath.isNullOrBlank()) filePath.substringBeforeLast('/', "") else ""
                if (!bucketNames.containsKey(bucketId) || bucketNames[bucketId].isNullOrBlank() || bucketNames[bucketId] == "Unknown") {
                    var bucketName = if (nameCol != -1) it.getString(nameCol) else null
                    if (bucketName.isNullOrBlank() || bucketName == "Unknown") {
                        bucketName = if (parent.isNotEmpty()) parent.substringAfterLast('/') else "Unknown"
                    }
                    bucketNames[bucketId] = bucketName
                }
                if (parent.isNotEmpty() && !bucketPaths.containsKey(bucketId)) {
                    bucketPaths[bucketId] = parent
                }

                val rawDateTaken = if (dateTakenCol != -1) it.getLong(dateTakenCol) else 0L
                val rawAdded = if (dateAddedCol != -1) it.getLong(dateAddedCol) else 0L
                val rawMod = if (dateModCol != -1) it.getLong(dateModCol) else 0L
                val effectiveTimestamp = when {
                    rawDateTaken > 100000000000L -> rawDateTaken
                    rawAdded > 0L -> rawAdded * 1000L
                    rawMod > 0L -> rawMod * 1000L
                    else -> 0L
                }

                if (rowMediaId > 0L) {
                    val mType = if (mediaTypeCol != -1) it.getInt(mediaTypeCol) else MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
                    val baseUri = if (mType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val candidateUri = ContentUris.withAppendedId(baseUri, rowMediaId)
                    val prevLatest = bucketLatestTimestamp[bucketId] ?: -1L
                    if (effectiveTimestamp > prevLatest || !bucketCoverUris.containsKey(bucketId)) {
                        bucketLatestTimestamp[bucketId] = effectiveTimestamp
                        bucketCoverUris[bucketId] = candidateUri
                    }
                    val list = bucketCoverCandidates.getOrPut(bucketId) { mutableListOf() }
                    if (list.size < 4) {
                        list.add(effectiveTimestamp to candidateUri)
                    } else {
                        val oldestIdx = list.indices.minByOrNull { idx -> list[idx].first } ?: 0
                        if (effectiveTimestamp > list[oldestIdx].first) {
                            list[oldestIdx] = effectiveTimestamp to candidateUri
                        }
                    }
                }
            }
        }

        // Ensure Room discovered_media table is loaded on first access (~1-2ms, zero File.exists() boot scans)
        ensureDiscoveredMediaLoaded()

        // Also ensure known secondary directories (WhatsApp Sent, etc.) are included as buckets if they have files.
        // Option D: Use in-memory secondaryDiskMediaCache instead of running another heavy 21-LIKE MediaStore query.
        try {
            val diskMedia = secondaryDiskMediaCache
            if (diskMedia.isNotEmpty()) {
                diskMedia.groupBy { it.bucketId }.forEach { (bId, items) ->
                    val currentCount = bucketCounts[bId] ?: 0
                    val extraItems = items.filter {
                        it.path.isNotBlank() && it.path.trim().lowercase(java.util.Locale.ROOT) !in seenMediaStorePaths
                    }
                    if (extraItems.isNotEmpty()) {
                        bucketCounts[bId] = currentCount + extraItems.size
                        bucketMediaIds.getOrPut(bId) { HashSet() }.addAll(extraItems.map { it.id })
                        if (!bucketNames.containsKey(bId) || bucketNames[bId] == "Unknown") {
                            bucketNames[bId] = extraItems.firstOrNull()?.bucketName ?: "Unknown"
                        }
                        if (!bucketPaths.containsKey(bId)) {
                            val p = extraItems.firstOrNull()?.path
                            if (!p.isNullOrBlank()) {
                                bucketPaths[bId] = p.substringBeforeLast('/', "")
                            }
                        }
                        val newestItem = extraItems.maxByOrNull { it.dateTaken }
                        val prevTime = bucketLatestTimestamp[bId] ?: 0L
                        if (newestItem != null && newestItem.dateTaken > prevTime) {
                            bucketCoverUris[bId] = newestItem.uri
                            bucketLatestTimestamp[bId] = newestItem.dateTaken
                        } else if (!bucketCoverUris.containsKey(bId)) {
                            extraItems.firstOrNull()?.uri?.let { bucketCoverUris[bId] = it }
                        }
                        val candList = bucketCoverCandidates.getOrPut(bId) { mutableListOf() }
                        extraItems.sortedByDescending { it.dateTaken }.take(3).forEach { extra ->
                            if (candList.size < 4 && candList.none { it.second == extra.uri }) {
                                candList.add(extra.dateTaken to extra.uri)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        val buckets = mutableListOf<BucketInfo>()
        bucketCounts.forEach { (id, count) ->
            val primaryCover = bucketCoverUris[id]
            val fallbacks = bucketCoverCandidates[id]
                ?.sortedByDescending { it.first }
                ?.map { it.second }
                ?.distinct()
                ?.filter { it != primaryCover }
                .orEmpty()
            buckets.add(
                BucketInfo(
                    id = id,
                    name = bucketNames[id] ?: "Unknown",
                    count = count,
                    path = bucketPaths[id],
                    coverUri = primaryCover,
                    latestDateTaken = bucketLatestTimestamp[id] ?: 0L,
                    fallbackCoverUris = fallbacks,
                    mediaIds = bucketMediaIds[id].orEmpty()
                )
            )
        }
        buckets.sortedByDescending { it.count }
    }

    suspend fun searchMedia(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val mediaList = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri("external")

        val projectionList = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            "orientation",
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add("is_trashed")
        }
        val projection = projectionList.toTypedArray()

        val cleanQuery = "%${query.trim()}%"
        val mediaTypeCondition = getMediaTypeCondition(MediaTypeFilter.ALL)
        val notPendingSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) " AND (is_pending IS NULL OR is_pending = 0)" else ""
        val notPendingPathSql = " AND (${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.pending-%')"
        val selection = "$mediaTypeCondition$notPendingSql$notPendingPathSql AND (${MediaStore.Files.FileColumns.DATA} LIKE ? OR ${MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME} LIKE ? OR ${MediaStore.Files.FileColumns.MIME_TYPE} LIKE ?)"
        val selectionArgs = arrayOf(cleanQuery, cleanQuery, cleanQuery)

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    putStringArray(
                        ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(MediaStore.Files.FileColumns.DATE_TAKEN, MediaStore.Files.FileColumns.DATE_ADDED)
                    )
                    putInt(
                        ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_DEFAULT)
                    putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                val sortOrder = "${MediaStore.Files.FileColumns.DATE_TAKEN} DESC, ${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)
            }
        } catch (e: Exception) {
            null
        }

        cursor?.use {
            val indices = MediaCursorIndices(it)
            while (it.moveToNext()) {
                val item = it.extractMediaItem(indices)
                if (!item.isTrashed) {
                    mediaList.add(item)
                }
            }
        }

        ensureDiscoveredMediaLoaded()

        if (secondaryDiskMediaCache.isNotEmpty()) {
            val q = query.trim().lowercase(java.util.Locale.ROOT)
            val existingIds = mediaList.mapTo(HashSet()) { it.id }
            val existingPaths = mediaList.mapTo(HashSet()) { it.path }
            for (cached in secondaryDiskMediaCache) {
                if (cached.id !in existingIds && cached.path !in existingPaths) {
                    if (cached.path.lowercase(java.util.Locale.ROOT).contains(q) ||
                        cached.bucketName.lowercase(java.util.Locale.ROOT).contains(q) ||
                        cached.mimeType.lowercase(java.util.Locale.ROOT).contains(q)
                    ) {
                        mediaList.add(cached)
                    }
                }
            }
        }

        mediaList
    }

    private val videoExtensionsSet = setOf(
        "mp4", "mkv", "mov", "avi", "webm", "3gp", "ts", "flv", "m4v", "wmv", "asf", "3g2", "m2ts"
    )

    private val validMediaExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "dng",
        "svg", "avif", "arw", "cr2", "cr3", "nef", "nrw", "raf", "orf", "rw2", "pef", "srw"
    ) + videoExtensionsSet

    private val directoriesToSkip = setOf(
        "data", "obb", ".git", ".gradle", "node_modules", ".stversions",
        ".thumbnails", ".cache", ".thumbs",
        ".trash", ".trashed", ".recycle", ".temp", ".tmp", "imava_trash", "lost.dir"
    )

    private fun shouldSkipDirectory(dir: File): Boolean {
        val nameLower = dir.name.lowercase(java.util.Locale.ROOT)
        if ((nameLower == "data" || nameLower == "obb") &&
            dir.parentFile?.name.equals("Android", ignoreCase = true)
        ) {
            return true
        }
        return directoriesToSkip.contains(nameLower) ||
            nameLower.startsWith(".thumb") ||
            nameLower.startsWith(".cache") ||
            nameLower.startsWith(".trash") ||
            nameLower.startsWith(".recycle") ||
            nameLower.contains("trashed") ||
            nameLower == "imava_trash" ||
            nameLower == ".vault" ||
            (nameLower == "vault" && dir.parentFile?.name == "files")
    }

    private fun getStorageRoots(): List<java.io.File> {
        val roots = mutableListOf<java.io.File>()
        val primary = android.os.Environment.getExternalStorageDirectory()
        if (primary != null && primary.exists() && primary.canRead()) {
            roots.add(primary)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sm = context.getSystemService(android.os.storage.StorageManager::class.java)
                sm?.storageVolumes?.forEach { volume ->
                    val dir = volume.directory
                    if (dir != null && dir.exists() && dir.canRead() && !roots.contains(dir)) {
                        roots.add(dir)
                    }
                }
            }
        } catch (_: Exception) {}

        try {
            androidx.core.content.ContextCompat.getExternalFilesDirs(context, null).forEach { file ->
                if (file != null) {
                    val rootPath = file.absolutePath.substringBefore("/Android/data")
                    val rootFile = java.io.File(rootPath)
                    if (rootFile.exists() && rootFile.canRead() && !roots.contains(rootFile)) {
                        roots.add(rootFile)
                    }
                }
            }
        } catch (_: Exception) {}

        // Dual Messenger & secondary user profile storage paths (Samsung, Xiaomi, Work Profiles)
        listOf("/storage/emulated/999", "/storage/emulated/10", "/storage/emulated/1").forEach { path ->
            try {
                val f = java.io.File(path)
                if (f.exists() && f.canRead() && !roots.contains(f)) {
                    roots.add(f)
                }
            } catch (_: Exception) {}
        }

        return roots
    }

    private fun fetchAllMediaStorePaths(): Set<String> {
        val paths = HashSet<String>(2048)
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
        // Only select MEDIA_TYPE_IMAGE and MEDIA_TYPE_VIDEO without nomedia
        // so that files in .nomedia directories are NOT marked as active in MediaStore,
        // allowing scanSecondaryMediaDirectories() to discover and index them!
        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}, ${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO})"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_DEFAULT)
                    // Only match active items so re-downloaded media replacing a previously trashed path is recognized as unindexed
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    if (dataCol != -1) {
                        while (cursor.moveToNext()) {
                            val p = cursor.getString(dataCol)
                            if (!p.isNullOrBlank()) {
                                paths.add(p)
                            }
                        }
                    }
                }
            } else {
                contentResolver.query(collection, projection, selection, null, null)?.use { cursor ->
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    if (dataCol != -1) {
                        while (cursor.moveToNext()) {
                            val p = cursor.getString(dataCol)
                            if (!p.isNullOrBlank()) {
                                paths.add(p)
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return paths
    }

    private fun fetchAllTrashedPaths(): Set<String> {
        val trashed = HashSet<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val collection = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
            try {
                val queryArgs = Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    if (dataCol != -1) {
                        while (cursor.moveToNext()) {
                            val p = cursor.getString(dataCol)
                            if (!p.isNullOrBlank()) trashed.add(p)
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        return trashed
    }

    /**
     * Query MediaStore directly for media from third-party apps (WhatsApp, Telegram, etc.)
     * that may have media_type=0 due to .nomedia directories.
     * Also performs direct filesystem fallback discovery for files not yet indexed by MediaStore.
     */
    suspend fun fetchThirdPartyAppMedia(): List<MediaItem> = withContext(Dispatchers.IO) {
        ensureDiscoveredMediaLoaded()
        val mediaList = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri("external")

        val projectionList = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            "orientation",
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            projectionList.add("is_trashed")
        }
        val projection = projectionList.toTypedArray()

        val notTrashedSql = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) " AND (is_trashed IS NULL OR is_trashed = 0)" else ""
        val notTrashPathSql = " AND (${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.trashed%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/.trash%' AND ${MediaStore.Files.FileColumns.DATA} NOT LIKE '%/imava_trash/%')"
        val selection = "$THIRD_PARTY_SELECTION$notTrashedSql$notTrashPathSql"
        val selectionArgs = THIRD_PARTY_PATH_PATTERNS

        val cursor = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    putStringArray(
                        ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(MediaStore.Files.FileColumns.DATE_TAKEN, MediaStore.Files.FileColumns.DATE_ADDED)
                    )
                    putInt(
                        ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_EXCLUDE)
                    putInt(QUERY_ARG_MATCH_NOMEDIA, MediaStore.MATCH_INCLUDE)
                }
                contentResolver.query(collection, projection, queryArgs, null)
            } else {
                val sortOrder = "${MediaStore.Files.FileColumns.DATE_TAKEN} DESC, ${MediaStore.Files.FileColumns.DATE_ADDED} DESC"
                contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)
            }
        } catch (_: Exception) {
            null
        }

        cursor?.use {
            val indices = MediaCursorIndices(it)
            while (it.moveToNext()) {
                val item = it.extractMediaItem(indices)
                // Ensure file is not trashed, is not a thumbnail/cache file, and physically exists on disk
                if (!item.isTrashed && !isThumbnailOrCachePath(item.path) && File(item.path).exists()) {
                    mediaList.add(item)
                }
            }
        }

        if (secondaryDiskMediaCache.isNotEmpty()) {
            val existingPaths = mediaList.mapTo(HashSet()) { it.path }
            for (cachedItem in secondaryDiskMediaCache) {
                if (cachedItem.path !in existingPaths && !isThumbnailOrCachePath(cachedItem.path) && File(cachedItem.path).exists()) {
                    existingPaths.add(cachedItem.path)
                    mediaList.add(cachedItem)
                }
            }
        }

        var cacheUpdated = false
        val newEntities = mutableListOf<com.hrshd1eux.imava.data.database.DiscoveredMediaEntity>()
        val diskPaths = secondaryDiskMediaCache.mapTo(HashSet(secondaryDiskMediaCache.size)) { it.path }
        for (item in mediaList) {
            if (item.path.isNotBlank() && item.path !in diskPaths && !isThumbnailOrCachePath(item.path) && File(item.path).exists()) {
                diskPaths.add(item.path)
                secondaryDiskMediaCache.add(item)
                newEntities.add(com.hrshd1eux.imava.data.database.DiscoveredMediaEntity.fromMediaItem(item))
                cacheUpdated = true
            }
        }
        if (cacheUpdated && discoveredMediaDao != null && newEntities.isNotEmpty()) {
            try {
                newEntities.chunked(500).forEach { chunk ->
                    discoveredMediaDao.insertOrUpdateBatch(chunk)
                }
            } catch (_: Exception) {}
        }

        mediaList
    }

    private fun fileDisplayName(path: String): String {
        val lastSep = maxOf(path.lastIndexOf('/'), path.lastIndexOf('\\'))
        return if (lastSep >= 0) path.substring(lastSep + 1).lowercase(java.util.Locale.ROOT)
        else path.lowercase(java.util.Locale.ROOT)
    }

    private fun isThumbnailOrCachePath(path: String): Boolean {
        if (path.isBlank()) return true
        val normalized = path.replace('\\', '/').lowercase(java.util.Locale.ROOT)
        val nameLower = fileDisplayName(path)
        return normalized.contains("/.thumbnails/") ||
            normalized.contains("/.cache/") ||
            normalized.contains("/.thumbs/") ||
            (normalized.contains("/android/data/") && normalized.contains("/cache/")) ||
            nameLower.startsWith(".thumb")
    }

    suspend fun purgeThumbnailCaches(): Int = withContext(Dispatchers.IO) {
        ensureDiscoveredMediaLoaded()
        var count = 0
        val toRemove = mutableListOf<MediaItem>()
        for (item in secondaryDiskMediaCache) {
            if (isThumbnailOrCachePath(item.path) || !File(item.path).exists()) {
                toRemove.add(item)
            }
        }
        if (toRemove.isNotEmpty()) {
            secondaryDiskMediaCache.removeAll(toRemove.toSet())
            count = toRemove.size
            if (discoveredMediaDao != null) {
                try {
                    discoveredMediaDao.purgeThumbnails()
                    toRemove.map { it.id }.chunked(500).forEach { chunk ->
                        discoveredMediaDao.deleteByIds(chunk)
                    }
                } catch (_: Exception) {}
            }
            notifySecondaryMediaChanged()
        }
        count
    }

    fun evictItem(id: Long, path: String = "") {
        val removed = secondaryDiskMediaCache.removeAll { it.id == id || (path.isNotBlank() && it.path == path) }
        if (removed) {
            invalidateBucketsCache()
        }
        if (discoveredMediaDao != null) {
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                try {
                    discoveredMediaDao.deleteById(id)
                    if (path.isNotBlank()) {
                        discoveredMediaDao.deleteByPath(path)
                    }
                } catch (_: Exception) {}
            }
        }
    }

    /** Inserts or updates a single discovered/non-MediaStore media item in memory cache and Room. */
    suspend fun upsertDiscoveredItem(item: MediaItem) = withContext(Dispatchers.IO) {
        if (item.path.isBlank() || isThumbnailOrCachePath(item.path)) return@withContext
        ensureDiscoveredMediaLoaded()
        secondaryDiskMediaCache.removeAll { it.id == item.id || it.path == item.path }
        secondaryDiskMediaCache.add(item)
        if (discoveredMediaDao != null) {
            try {
                discoveredMediaDao.insertOrUpdateBatch(
                    listOf(com.hrshd1eux.imava.data.database.DiscoveredMediaEntity.fromMediaItem(item))
                )
            } catch (_: Exception) {}
        }
        invalidateBucketsCache()
    }

    /** Registers existing disk media files directly into discovered_media (used for .nomedia or unindexed recovery). */
    suspend fun upsertDiscoveredFiles(files: List<File>): Int = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext 0
        ensureDiscoveredMediaLoaded()
        val entities = mutableListOf<com.hrshd1eux.imava.data.database.DiscoveredMediaEntity>()
        var added = 0
        for (file in files) {
            if (!file.exists() || !file.isFile || file.length() <= 0L) continue
            val parent = file.parentFile ?: continue
            val canonDir = try { parent.canonicalPath } catch (_: Exception) { parent.absolutePath }
            val ext = file.extension.lowercase(java.util.Locale.ROOT)
            val resolvedMime = resolveMimeTypeForExtension(ext) ?: "image/jpeg"
            val item = buildDiscoveredMediaItemFromFile(file, parent, canonDir, resolvedMime, resolvedMime.startsWith("video/"))
            if (item.path.isBlank() || isThumbnailOrCachePath(item.path)) continue
            secondaryDiskMediaCache.removeAll { it.id == item.id || it.path == item.path }
            secondaryDiskMediaCache.add(item)
            entities.add(com.hrshd1eux.imava.data.database.DiscoveredMediaEntity.fromMediaItem(item))
            added++
        }
        if (entities.isNotEmpty() && discoveredMediaDao != null) {
            try {
                entities.chunked(500).forEach { chunk ->
                    discoveredMediaDao.insertOrUpdateBatch(chunk)
                }
            } catch (_: Exception) {}
        }
        if (added > 0) {
            invalidateBucketsCache()
            notifySecondaryMediaChanged()
        }
        added
    }

    private fun buildDiscoveredMediaItemFromFile(
        file: File,
        dir: File,
        canonicalDir: String,
        resolvedMime: String,
        isVideo: Boolean
    ): MediaItem {
        val absPath = file.absolutePath
        val parentName = dir.name.ifBlank { "Unknown" }
        val grandparent = dir.parentFile
        val bucketId = canonicalDir.lowercase(java.util.Locale.ROOT).hashCode().toLong()
        val bucketName = when {
            parentName.equals(".Shared", ignoreCase = true) -> "${grandparent?.name ?: "WhatsApp"} Shared"
            parentName.equals("WhatsApp Stickers", ignoreCase = true) -> "WhatsApp Stickers"
            parentName.startsWith(".") -> parentName.removePrefix(".").replaceFirstChar { it.uppercase() } + " (Hidden)"
            (parentName.equals("Sent", ignoreCase = true) || parentName.equals("Private", ignoreCase = true)) &&
                grandparent != null && grandparent.name.isNotBlank() -> "${grandparent.name} $parentName"
            else -> parentName
        }
        val id = computeStableDiscoveredId(absPath)
        val uri = safeUriFromFile(file)
        val dateTaken = file.lastModified()
        val size = file.length()
        return if (isVideo) {
            MediaItem.Video(
                id = id,
                uri = uri,
                path = absPath,
                mimeType = resolvedMime,
                dateTaken = dateTaken,
                size = size,
                width = 0,
                height = 0,
                durationMs = 0L,
                bucketId = bucketId,
                bucketName = bucketName
            )
        } else {
            MediaItem.Photo(
                id = id,
                uri = uri,
                path = absPath,
                mimeType = resolvedMime,
                dateTaken = dateTaken,
                size = size,
                width = 0,
                height = 0,
                bucketId = bucketId,
                bucketName = bucketName
            )
        }
    }

    private fun readLegacyJsonCacheOnce(): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        try {
            val dirPath = try { context.filesDir?.path } catch (_: Exception) { null }
            if (dirPath.isNullOrEmpty()) return items
            val file = File(dirPath, "deep_scan_cache.json")
            if (!file.exists()) return items
            val text = file.readText()
            if (text.isBlank()) return items
            val jsonArray = org.json.JSONArray(text)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val path = obj.optString("path", "")
                if (path.isBlank() ||
                    path.contains("/imava_trash/") ||
                    path.contains("/.trashed") ||
                    path.contains("/.Trash") ||
                    isThumbnailOrCachePath(path) ||
                    !File(path).exists()
                ) continue
                val id = obj.optLong("id", kotlin.math.abs(path.hashCode().toLong()).coerceAtLeast(1L))
                val mimeType = obj.optString("mimeType", "image/jpeg")
                val dateTaken = obj.optLong("dateTaken", 0L)
                val size = obj.optLong("size", 0L)
                val width = obj.optInt("width", 0)
                val height = obj.optInt("height", 0)
                val bucketId = obj.optLong("bucketId", 0L)
                val bucketName = obj.optString("bucketName", "Unknown")
                val isVideo = obj.optBoolean("isVideo", mimeType.startsWith("video/"))
                val uri = safeUriFromFile(File(path))

                val item = if (isVideo) {
                    MediaItem.Video(
                        id = id,
                        uri = uri,
                        path = path,
                        mimeType = mimeType,
                        dateTaken = dateTaken,
                        size = size,
                        width = width,
                        height = height,
                        durationMs = obj.optLong("durationMs", 0L),
                        bucketId = bucketId,
                        bucketName = bucketName
                    )
                } else {
                    MediaItem.Photo(
                        id = id,
                        uri = uri,
                        path = path,
                        mimeType = mimeType,
                        dateTaken = dateTaken,
                        size = size,
                        width = width,
                        height = height,
                        bucketId = bucketId,
                        bucketName = bucketName
                    )
                }
                items.add(item)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return items
    }

    private fun deleteLegacyJsonCacheFile() {
        try {
            val dirPath = try { context.filesDir?.path } catch (_: Exception) { null }
            if (dirPath.isNullOrEmpty()) return
            File(dirPath, "deep_scan_cache.json").delete()
            File(dirPath, "deep_scan_cache.json.tmp").delete()
        } catch (_: Exception) {}
    }

    private fun safeUriFromFile(file: File): Uri {
        return try {
            Uri.fromFile(file)
        } catch (_: Throwable) {
            null
        } ?: try {
            Uri.parse("file://${file.absolutePath}")
        } catch (_: Throwable) {
            null
        } ?: Uri.EMPTY
    }

    private fun resolveMimeTypeForExtension(ext: String): String? {
        val sysMime = try {
            android.webkit.MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext)
        } catch (_: Throwable) {
            null
        }
        return sysMime ?: when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "heic" -> "image/heic"
            "heif" -> "image/heif"
            "dng" -> "image/x-adobe-dng"
            "svg" -> "image/svg+xml"
            "avif" -> "image/avif"
            "bmp" -> "image/bmp"
            "arw", "cr2", "cr3", "nef", "nrw", "raf", "orf", "rw2", "pef", "srw" -> "image/x-raw"
            "mp4" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "avi" -> "video/x-msvideo"
            "webm" -> "video/webm"
            "3gp" -> "video/3gpp"
            "ts" -> "video/mp2t"
            "flv" -> "video/x-flv"
            "m4v" -> "video/x-m4v"
            "wmv" -> "video/x-ms-wmv"
            "asf" -> "video/x-ms-asf"
            "3g2" -> "video/3gpp2"
            "m2ts" -> "video/mp2t"
            else -> null
        }
    }

    /**
     * On-demand filesystem scan for WhatsApp Sent, Private, Telegram, and .nomedia folders.
     * Uses incremental directory `lastModified()` gating via `scanned_directories` to skip unchanged folders.
     */
    suspend fun scanSecondaryMediaDirectories(): DeepScanResult = scanSecondaryMediaDirectories(forceFullScan = false)

    suspend fun scanSecondaryMediaDirectories(forceFullScan: Boolean): DeepScanResult = withContext(Dispatchers.IO) {
        val hasAllFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { Environment.isExternalStorageManager() } catch (_: Throwable) { true }
        } else {
            true
        }
        val prefs = try { context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val prevAllFiles = prefs?.getBoolean("deep_scan_had_all_files", false) ?: false
        val effectiveForce = forceFullScan || (hasAllFilesAccess && !prevAllFiles)

        val roots = getStorageRoots()
        val mediaStorePaths = fetchAllMediaStorePaths()
        val trashedPaths = fetchAllTrashedPaths()
        val result = scanDirectoriesInternal(
            roots = roots,
            mediaStorePaths = mediaStorePaths,
            trashedPaths = trashedPaths,
            forceFullScan = effectiveForce
        )
        if (hasAllFilesAccess) {
            try { prefs?.edit()?.putBoolean("deep_scan_had_all_files", true)?.apply() } catch (_: Exception) {}
        }
        result
    }

    @androidx.annotation.VisibleForTesting
    internal suspend fun scanDirectoriesInternal(
        roots: List<File>,
        mediaStorePaths: Set<String> = emptySet(),
        trashedPaths: Set<String> = emptySet(),
        forceFullScan: Boolean = false
    ): DeepScanResult = withContext(Dispatchers.IO) {
        var newDiscovered = 0
        try {
            ensureDiscoveredMediaLoaded()

            val previousItems = secondaryDiskMediaCache.toList()
            val previouslyKnownPaths = previousItems.mapTo(HashSet()) { it.path }
            val existingByParent = previousItems.groupBy { item ->
                val lastSep = maxOf(item.path.lastIndexOf('/'), item.path.lastIndexOf('\\'))
                if (lastSep > 0) item.path.substring(0, lastSep) else ""
            }

            val savedDirsMap = try {
                scannedDirectoryDao?.getAllScannedDirectories()?.associateBy { it.dirPath } ?: emptyMap()
            } catch (_: Exception) {
                emptyMap()
            }

            val unindexedFiles = mutableListOf<String>()
            val discoveredItems = mutableListOf<MediaItem>()
            val scannedOnlyItems = mutableListOf<MediaItem>()
            val updatedScannedDirs = mutableListOf<com.hrshd1eux.imava.data.database.ScannedDirectoryEntity>()
            val activeDirs = HashSet<String>()
            val visitedDirs = HashSet<String>()
            val scanTimestamp = System.currentTimeMillis()

            val queue = ArrayDeque<Pair<File, Int>>()
            roots.forEach { root ->
                if (root.exists() && root.isDirectory) {
                    queue.addLast(root to 0)
                }
            }

            while (queue.isNotEmpty()) {
                val (dir, depth) = queue.removeFirst()
                if (depth > 15 || !dir.exists() || !dir.isDirectory) continue
                if (depth > 0 && shouldSkipDirectory(dir)) continue

                val canonicalDir = try { dir.canonicalPath } catch (_: Exception) { dir.absolutePath }
                if (!visitedDirs.add(canonicalDir)) continue
                activeDirs.add(canonicalDir)

                val dirLastModified = try { dir.lastModified() } catch (_: Exception) { 0L }
                val savedRecord = savedDirsMap[canonicalDir]
                val canSkip = !forceFullScan &&
                    savedRecord != null &&
                    dirLastModified > 0L &&
                    savedRecord.lastModified == dirLastModified

                if (canSkip) {
                    // Carry forward known items directly inside this unchanged directory without calling listFiles()
                    val carried = existingByParent[canonicalDir].orEmpty() +
                        if (canonicalDir != dir.absolutePath) existingByParent[dir.absolutePath].orEmpty() else emptyList()
                    for (item in carried) {
                        if (!isThumbnailOrCachePath(item.path) && item.path !in mediaStorePaths && item.path !in trashedPaths) {
                            discoveredItems.add(item)
                        }
                    }
                    if (depth < 15) {
                        for (subPath in savedRecord!!.getSubDirList()) {
                            queue.addLast(File(subPath) to (depth + 1))
                        }
                    }
                    continue
                }

                // Directory is new, modified, or forced: enumerate children once
                val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue
                val childSubDirs = mutableListOf<String>()

                for (child in children) {
                    try {
                        if (child.isDirectory) {
                            if (depth < 15 && !shouldSkipDirectory(child)) {
                                val childCanonical = try { child.canonicalPath } catch (_: Exception) { child.absolutePath }
                                childSubDirs.add(childCanonical)
                                queue.addLast(child to (depth + 1))
                            }
                        } else if (child.isFile && child.length() > 1024L) {
                            val fileName = child.name
                            val absPath = try { child.canonicalPath } catch (_: Exception) { child.absolutePath }
                            if (fileName.startsWith(".trashed", ignoreCase = true) ||
                                fileName.startsWith(".trash", ignoreCase = true) ||
                                fileName.contains(".trashed-", ignoreCase = true) ||
                                isThumbnailOrCachePath(absPath)
                            ) {
                                continue
                            }
                            val ext = child.extension.lowercase(java.util.Locale.ROOT)
                            if (validMediaExtensions.contains(ext)) {
                                val isKnownActive = absPath in mediaStorePaths
                                val isKnownTrashed = absPath in trashedPaths
                                if (!isKnownActive) {
                                    if (absPath !in previouslyKnownPaths || isKnownTrashed) {
                                        newDiscovered++
                                        unindexedFiles.add(absPath)
                                    }
                                    val resolvedMime = resolveMimeTypeForExtension(ext)
                                        ?: if (ext in videoExtensionsSet) "video/$ext" else "image/jpeg"
                                    val isVideo = resolvedMime.startsWith("video/") || ext in videoExtensionsSet
                                    val item = buildDiscoveredMediaItemFromFile(child, dir, canonicalDir, resolvedMime, isVideo)
                                    discoveredItems.add(item)
                                    scannedOnlyItems.add(item)
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                updatedScannedDirs.add(
                    com.hrshd1eux.imava.data.database.ScannedDirectoryEntity(
                        dirPath = canonicalDir,
                        lastModified = dirLastModified,
                        subDirs = com.hrshd1eux.imava.data.database.ScannedDirectoryEntity.encodeSubDirs(childSubDirs),
                        lastScannedAt = scanTimestamp
                    )
                )
            }

            val dedupedDiscovered = discoveredItems.distinctBy { it.path }
            val newIds = dedupedDiscovered.mapTo(HashSet(dedupedDiscovered.size)) { it.id }
            val removedIds = previousItems.filter { it.id !in newIds }.map { it.id }
            val staleDirPaths = savedDirsMap.keys.filter { it !in activeDirs }

            val hasChanges = dedupedDiscovered.size != previousItems.size || newDiscovered > 0 || removedIds.isNotEmpty()
            if (hasChanges || dedupedDiscovered.isNotEmpty() || previousItems.isNotEmpty()) {
                secondaryDiskMediaCache.clear()
                secondaryDiskMediaCache.addAll(dedupedDiscovered)
            }

            if (discoveredMediaDao != null) {
                try {
                    if (removedIds.isNotEmpty()) {
                        removedIds.chunked(500).forEach { chunk ->
                            discoveredMediaDao.deleteByIds(chunk)
                        }
                    }
                    if (scannedOnlyItems.isNotEmpty()) {
                        scannedOnlyItems.distinctBy { it.path }
                            .map { com.hrshd1eux.imava.data.database.DiscoveredMediaEntity.fromMediaItem(it) }
                            .chunked(500)
                            .forEach { chunk -> discoveredMediaDao.insertOrUpdateBatch(chunk) }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            if (scannedDirectoryDao != null) {
                try {
                    if (staleDirPaths.isNotEmpty()) {
                        staleDirPaths.chunked(500).forEach { chunk ->
                            scannedDirectoryDao.deleteByPaths(chunk)
                        }
                    }
                    if (updatedScannedDirs.isNotEmpty()) {
                        updatedScannedDirs.chunked(500).forEach { chunk ->
                            scannedDirectoryDao.upsertBatch(chunk)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            deleteLegacyJsonCacheFile()

            if (unindexedFiles.isNotEmpty()) {
                unindexedFiles.chunked(500).forEach { chunk ->
                    val mimeTypes = chunk.map { path ->
                        val ext = path.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)
                        resolveMimeTypeForExtension(ext)
                    }.toTypedArray()

                    try {
                        MediaScannerConnection.scanFile(
                            context,
                            chunk.toTypedArray(),
                            mimeTypes,
                            null
                        )
                    } catch (_: Exception) {}
                }
            }

            if (hasChanges) {
                notifySecondaryMediaChanged()
            }

            return@withContext DeepScanResult(newCount = newDiscovered, totalCount = dedupedDiscovered.size)
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext DeepScanResult(newCount = 0, totalCount = secondaryDiskMediaCache.size)
        }
    }
}

@Immutable
data class BucketInfo(
    val id: Long,
    val name: String,
    val count: Int,
    val path: String? = null,
    val mergedBucketIds: List<Long> = listOf(id),
    val paths: List<String> = if (path != null) listOf(path) else emptyList(),
    val coverUri: android.net.Uri? = null,
    val latestDateTaken: Long = 0L,
    val fallbackCoverUris: List<android.net.Uri> = emptyList(),
    val mediaIds: Set<Long> = emptySet()
)
