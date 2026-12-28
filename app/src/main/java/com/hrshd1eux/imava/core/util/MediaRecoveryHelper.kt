package com.hrshd1eux.imava.core.util

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

data class LostMediaScanReport(
    val unhiddenFlagsRestored: Int = 0,
    val pendingPublishedCount: Int = 0,
    val reindexedFilesCount: Int = 0,
    val restoredTrashFilesCount: Int = 0,
    val salvagedPreviewFilesCount: Int = 0,
    val oemTrashFiles: List<File> = emptyList(),
    val mediaStoreTrashCount: Int = 0,
    val imavaTrashCount: Int = 0,
    val previewCacheFiles: List<File> = emptyList()
) {
    val autoRecoveredTotal: Int
        get() = unhiddenFlagsRestored + pendingPublishedCount + reindexedFilesCount
}

data class UnindexedScanResult(
    val normalFiles: List<File> = emptyList(),
    val noMediaFiles: List<File> = emptyList(),
    val trashedFiles: List<File> = emptyList()
)

object MediaRecoveryHelper {

    private val SUPPORTED_MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp",
        "dng", "raw", "arw", "cr2", "cr3", "nef", "nrw", "raf", "orf", "rw2", "pef", "srw",
        "mp4", "mkv", "mov", "webm", "3gp", "m4v", "avi"
    )

    private val SKIPPED_SCAN_DIRS = setOf(
        ".thumbnails", ".cache", ".thumbs", "cache", "thumbnails", "thumbs", "imava_trash"
    )

    private val TRASH_PREFIX_REGEX = Regex("^\\.trashed-\\d+-(.+)$", RegexOption.IGNORE_CASE)

    private val MIN_PREVIEW_BYTES = 4_096L

    fun isSupportedMediaFilename(name: String): Boolean {
        if (name.startsWith(".trashed", ignoreCase = true) ||
            name.startsWith(".trash", ignoreCase = true) ||
            name.startsWith(".pending", ignoreCase = true)
        ) {
            return false
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_MEDIA_EXTENSIONS
    }

    fun isTrashedMediaFilename(name: String): Boolean {
        if (!name.startsWith(".trashed", ignoreCase = true) &&
            !name.startsWith(".trash", ignoreCase = true)
        ) {
            return false
        }
        val stripped = stripTrashedPrefix(name)
        val ext = stripped.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_MEDIA_EXTENSIONS
    }

    fun stripTrashedPrefix(fileName: String): String {
        val match = TRASH_PREFIX_REGEX.matchEntire(fileName)
        if (match != null) {
            return match.groupValues[1].ifBlank { "recovered.jpg" }
        }
        return fileName.removePrefix(".trashed-").removePrefix(".trashed").removePrefix(".").ifBlank { "recovered.jpg" }
    }

    /**
     * Checks magic bytes to detect real raster image files in .thumbnails or Coil disk cache.
     * Rejects metadata index files (such as .0 files) and tiny icons under 4 KB.
     */
    fun detectImageExtension(file: File): String? {
        if (!file.exists() || !file.isFile || file.length() < MIN_PREVIEW_BYTES) return null
        if (file.name == "journal" || file.name.endsWith(".0") || file.name.startsWith(".thumbdata", ignoreCase = true)) {
            return null
        }
        val header = ByteArray(12)
        val bytesRead = try {
            file.inputStream().use { it.read(header) }
        } catch (_: Exception) {
            return null
        }
        if (bytesRead < 4) return null

        return when {
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte() -> "jpg"
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() -> "png"
            bytesRead >= 6 &&
                header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte() -> "gif"
            bytesRead >= 12 &&
                header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte() -> "webp"
            else -> null
        }
    }

    /**
     * Collects default public media roots plus any user-created Pictures/<album> directories.
     */
    fun collectPublicRecoveryRoots(context: Context): List<File> {
        val candidates = linkedSetOf<File>()
        val rootTypes = listOf(
            Environment.DIRECTORY_PICTURES,
            Environment.DIRECTORY_DCIM,
            Environment.DIRECTORY_MOVIES,
            Environment.DIRECTORY_DOWNLOADS
        )
        rootTypes.forEach { type ->
            try {
                Environment.getExternalStoragePublicDirectory(type)?.let { candidates.add(it) }
            } catch (_: Exception) {}
        }
        try {
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val createdAlbums = context.getSharedPreferences("user_albums", Context.MODE_PRIVATE)
                .getStringSet("created_albums", emptySet()) ?: emptySet()
            createdAlbums.forEach { name ->
                if (name.isNotBlank()) candidates.add(File(picturesDir, name))
            }
        } catch (_: Exception) {}

        val seenCanonical = HashSet<String>()
        return candidates.filter { dir ->
            dir.exists() && dir.isDirectory && run {
                val canon = try { dir.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { dir.absolutePath.lowercase(Locale.ROOT) }
                seenCanonical.add(canon)
            }
        }
    }

    fun collectOemTrashDirs(): List<File> {
        val dirs = linkedSetOf<File>()
        val storageRoot = try {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()
        } catch (_: Exception) {
            null
        }
        val baseSubpaths = listOf(
            "Pictures/.Trash", "Pictures/.Trash-0", "Pictures/.globalTrash", "Pictures/.RecycleBin",
            "DCIM/.Trash", "DCIM/.Trash-0", "DCIM/.globalTrash", "DCIM/.RecycleBin",
            "Download/.Trash", "Movies/.Trash", "Android/.Trash", "MIUI/Gallery/cloud/.trashBin"
        )
        if (storageRoot != null) {
            baseSubpaths.forEach { rel ->
                File(storageRoot, rel).takeIf { it.exists() && it.isDirectory }?.let { dirs.add(it) }
            }
        }
        return dirs.toList()
    }

    fun collectPreviewCacheDirs(context: Context): List<File> {
        val dirs = linkedSetOf<File>()
        try {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), ".thumbnails")
                .takeIf { it.exists() && it.isDirectory }?.let { dirs.add(it) }
        } catch (_: Exception) {}
        try {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ".thumbnails")
                .takeIf { it.exists() && it.isDirectory }?.let { dirs.add(it) }
        } catch (_: Exception) {}
        try {
            File(context.cacheDir, "image_cache")
                .takeIf { it.exists() && it.isDirectory }?.let { dirs.add(it) }
        } catch (_: Exception) {}
        return dirs.toList()
    }

    /**
     * Walks [roots] up to [maxDepth] to find surviving unindexed media files (both regular and .nomedia)
     * plus any hidden .trashed-* files on disk, excluding paths already active in [indexedPaths].
     */
    fun scanPublicRootsForUnindexed(
        roots: List<File>,
        indexedPaths: Set<String>,
        oemTrashDirs: List<File> = emptyList(),
        maxDepth: Int = 4
    ): UnindexedScanResult {
        val normalFiles = mutableListOf<File>()
        val noMediaFiles = mutableListOf<File>()
        val trashedFiles = mutableListOf<File>()
        val normalizedIndexed = indexedPaths.mapTo(HashSet(indexedPaths.size)) { it.lowercase(Locale.ROOT) }
        val visitedDirs = HashSet<String>()
        val seenFiles = HashSet<String>()

        data class DirNode(val dir: File, val depth: Int, val insideNoMedia: Boolean)

        val queue = ArrayDeque<DirNode>()
        roots.forEach { r ->
            if (r.exists() && r.isDirectory) {
                queue.add(DirNode(r, 0, File(r, ".nomedia").exists()))
            }
        }

        while (queue.isNotEmpty()) {
            val (dir, depth, parentNoMedia) = queue.removeFirst()
            val dirCanon = try { dir.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { dir.absolutePath.lowercase(Locale.ROOT) }
            if (!visitedDirs.add(dirCanon)) continue

            val isNoMediaDir = parentNoMedia || File(dir, ".nomedia").exists() || dir.name.startsWith(".")
            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue
            for (child in children) {
                val childName = child.name
                val childLower = childName.lowercase(Locale.ROOT)
                if (child.isDirectory) {
                    if (depth < maxDepth &&
                        childLower !in SKIPPED_SCAN_DIRS &&
                        !childLower.startsWith(".trash") &&
                        !childLower.startsWith(".recycle") &&
                        !childLower.startsWith(".globaltrash")
                    ) {
                        queue.add(DirNode(child, depth + 1, isNoMediaDir))
                    }
                    continue
                }
                if (!child.isFile || child.length() <= 0L) continue
                val childPathLower = child.absolutePath.lowercase(Locale.ROOT)
                val childCanonLower = try { child.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { childPathLower }
                if (!seenFiles.add(childCanonLower)) continue

                if (isTrashedMediaFilename(childName)) {
                    trashedFiles.add(child)
                    continue
                }
                if (!isSupportedMediaFilename(childName)) continue
                if (childPathLower in normalizedIndexed || childCanonLower in normalizedIndexed) continue

                if (isNoMediaDir) {
                    noMediaFiles.add(child)
                } else {
                    normalFiles.add(child)
                }
            }
        }

        for (trashDir in oemTrashDirs) {
            if (!trashDir.exists() || !trashDir.isDirectory) continue
            trashDir.walkTopDown().maxDepth(3).forEach { file ->
                if (!file.isFile || file.length() <= 0L) return@forEach
                val stripped = stripTrashedPrefix(file.name)
                if (isSupportedMediaFilename(stripped) || detectImageExtension(file) != null) {
                    val canon = try { file.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { file.absolutePath.lowercase(Locale.ROOT) }
                    if (seenFiles.add(canon)) {
                        trashedFiles.add(file)
                    }
                }
            }
        }

        return UnindexedScanResult(
            normalFiles = normalFiles,
            noMediaFiles = noMediaFiles,
            trashedFiles = trashedFiles
        )
    }

    /**
     * Collects valid raster preview blobs (>= 4 KB) from .thumbnails and image_cache directories.
     */
    fun scanPreviewCaches(previewDirs: List<File>, maxResults: Int = 500): List<File> {
        val candidates = mutableListOf<File>()
        val seen = HashSet<String>()
        for (dir in previewDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue
            for (file in children) {
                if (!file.isFile) continue
                val canon = try { file.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { file.absolutePath.lowercase(Locale.ROOT) }
                if (!seen.add(canon)) continue
                if (detectImageExtension(file) != null) {
                    candidates.add(file)
                    if (candidates.size >= maxResults) {
                        return candidates.sortedByDescending { it.lastModified() }
                    }
                }
            }
        }
        return candidates.sortedByDescending { it.lastModified() }
    }

    /**
     * Publishes any stale IS_PENDING = 1 MediaStore items (older than [minAgeMs] or non-.pending- named)
     * that already have non-empty data, making interrupted MediaStore writes visible again.
     */
    fun publishStalePendingMedia(context: Context, minAgeMs: Long = 120_000L): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val resolver = context.contentResolver
        val now = System.currentTimeMillis()
        var published = 0

        data class PendingCandidate(val uri: Uri, val displayName: String, val dateModSec: Long, val mediaType: Int)
        val candidates = mutableListOf<PendingCandidate>()

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.Files.FileColumns.MEDIA_TYPE
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val collection = MediaStore.Files.getContentUri("external")
            val args = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.MediaColumns.SIZE} > 0")
            }
            try {
                resolver.query(collection, projection, args, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    val typeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                        val mod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                        val mType = if (typeCol >= 0) cursor.getInt(typeCol) else 0
                        val itemUri = when (mType) {
                            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ->
                                ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ->
                                ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                            else -> ContentUris.withAppendedId(collection, id)
                        }
                        if (id > 0L) candidates.add(PendingCandidate(itemUri, name, mod, mType))
                    }
                }
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            val collections = listOf(
                MediaStore.setIncludePending(MediaStore.Images.Media.EXTERNAL_CONTENT_URI) to MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.setIncludePending(MediaStore.Video.Media.EXTERNAL_CONTENT_URI) to MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            )
            for ((queryUri, baseUri) in collections) {
                try {
                    resolver.query(
                        queryUri,
                        arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.SIZE),
                        "${MediaStore.MediaColumns.IS_PENDING} = 1 AND ${MediaStore.MediaColumns.SIZE} > 0",
                        null,
                        null
                    )?.use { cursor ->
                        val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                        while (cursor.moveToNext()) {
                            val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                            val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                            val mod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                            if (id > 0L) {
                                candidates.add(PendingCandidate(ContentUris.withAppendedId(baseUri, id), name, mod, 0))
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        val publishValues = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        for (c in candidates) {
            val isStale = c.dateModSec <= 0L || (now - c.dateModSec * 1000L) > minAgeMs
            if (c.displayName.startsWith(".pending", ignoreCase = true) && !isStale) continue
            val isMediaRow = c.mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ||
                c.mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO ||
                isSupportedMediaFilename(c.displayName)
            if (!isMediaRow) continue

            val ok = try {
                resolver.update(c.uri, publishValues, null, null) > 0
            } catch (_: Exception) {
                false
            }
            if (ok) published++
        }
        return published
    }

    /**
     * Copies [sourceFiles] safely into Pictures/[targetSubfolder] via MediaStore (with direct file fallback),
     * avoiding duplicate writes if an identically sized deterministic file already exists there.
     */
    suspend fun copyRecoveredFilesToPictures(
        context: Context,
        sourceFiles: List<File>,
        targetSubfolder: String,
        previewOnly: Boolean = false
    ): Int {
        if (sourceFiles.isEmpty()) return 0
        val resolver = context.contentResolver
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val targetDir = File(picturesDir, targetSubfolder)
        val pathsToScan = mutableListOf<String>()
        var restored = 0

        for (src in sourceFiles) {
            if (!src.exists() || !src.isFile || src.length() <= 0L) continue
            val detectedExt = if (previewOnly) detectImageExtension(src) else null
            if (previewOnly && detectedExt == null) continue

            val baseName = if (previewOnly) {
                val rawStem = src.nameWithoutExtension.ifBlank { "preview" }.take(32)
                "preview_${rawStem}_${src.length()}.$detectedExt"
            } else {
                val clean = stripTrashedPrefix(src.name)
                if (clean.contains('.')) clean else "${clean}.${detectedExt ?: "jpg"}"
            }

            // Skip deterministic duplicate if already restored to disk
            val existingFile = File(targetDir, baseName)
            if (existingFile.exists() && existingFile.length() == src.length()) {
                continue
            }

            val lowerName = baseName.lowercase(Locale.ROOT)
            val isVideo = lowerName.endsWith(".mp4") || lowerName.endsWith(".mov") ||
                lowerName.endsWith(".mkv") || lowerName.endsWith(".webm") ||
                lowerName.endsWith(".3gp") || lowerName.endsWith(".m4v")
            val mime = when {
                lowerName.endsWith(".png") -> "image/png"
                lowerName.endsWith(".webp") -> "image/webp"
                lowerName.endsWith(".gif") -> "image/gif"
                lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v") -> "video/mp4"
                lowerName.endsWith(".mov") -> "video/quicktime"
                lowerName.endsWith(".mkv") -> "video/x-matroska"
                lowerName.endsWith(".webm") -> "video/webm"
                else -> "image/jpeg"
            }

            var wroteViaMediaStore = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, baseName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/$targetSubfolder/")
                    if (src.lastModified() > 0L) {
                        put(MediaStore.MediaColumns.DATE_TAKEN, src.lastModified())
                    }
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val insertedUri = try { resolver.insert(collection, values) } catch (_: Exception) { null }
                if (insertedUri != null) {
                    val copiedOk = try {
                        src.inputStream().use { input ->
                            resolver.openOutputStream(insertedUri)?.use { out ->
                                input.copyTo(out) > 0L
                            } ?: false
                        }
                    } catch (_: Exception) {
                        false
                    }
                    if (copiedOk) {
                        try {
                            resolver.update(
                                insertedUri,
                                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                                null,
                                null
                            )
                        } catch (_: Exception) {}
                        wroteViaMediaStore = true
                        restored++
                    } else {
                        try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
                    }
                }
            }

            if (!wroteViaMediaStore) {
                try {
                    if (!targetDir.exists()) targetDir.mkdirs()
                    var candidate = File(targetDir, baseName)
                    if (candidate.exists()) {
                        val stem = candidate.nameWithoutExtension
                        val ext = candidate.extension
                        var counter = 1
                        while (candidate.exists()) {
                            candidate = File(targetDir, if (ext.isNotEmpty()) "${stem}_$counter.$ext" else "${stem}_$counter")
                            counter++
                        }
                    }
                    src.inputStream().use { input ->
                        candidate.outputStream().use { out ->
                            input.copyTo(out)
                        }
                    }
                    if (candidate.exists() && candidate.length() == src.length()) {
                        if (src.lastModified() > 0L) {
                            try { candidate.setLastModified(src.lastModified()) } catch (_: Exception) {}
                        }
                        pathsToScan.add(candidate.absolutePath)
                        restored++
                    } else {
                        try { candidate.delete() } catch (_: Exception) {}
                    }
                } catch (_: Exception) {}
            }
        }

        if (pathsToScan.isNotEmpty()) {
            suspendCancellableCoroutine<Unit> { cont ->
                try {
                    val remaining = java.util.concurrent.atomic.AtomicInteger(pathsToScan.size)
                    MediaScannerConnection.scanFile(context, pathsToScan.toTypedArray(), null) { _, _ ->
                        if (remaining.decrementAndGet() <= 0 && cont.isActive) cont.resume(Unit)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
        return restored
    }
}
