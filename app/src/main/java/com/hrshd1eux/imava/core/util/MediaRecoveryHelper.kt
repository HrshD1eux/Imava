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
import android.os.storage.StorageManager
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume

data class LostMediaScanReport(
    val unhiddenFlagsRestored: Int = 0,
    val pendingPublishedCount: Int = 0,
    val reindexedFilesCount: Int = 0,
    val salvagedPreviewFilesCount: Int = 0,
    val previewCacheFiles: List<File> = emptyList(),
    val thumbdataFiles: List<File> = emptyList(),
    val carvedThumbdataCount: Int = 0,
    val scannedVolumesCount: Int = 0,
    val hasAllFilesAccess: Boolean = true
) {
    val autoRecoveredTotal: Int
        get() = unhiddenFlagsRestored + pendingPublishedCount + reindexedFilesCount

    val totalPreviewCandidates: Int
        get() = previewCacheFiles.size + carvedThumbdataCount
}

data class UnindexedScanResult(
    val normalFiles: List<File> = emptyList(),
    val noMediaFiles: List<File> = emptyList()
)

object MediaRecoveryHelper {

    private val SUPPORTED_MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp",
        "dng", "raw", "arw", "cr2", "cr3", "nef", "nrw", "raf", "orf", "rw2", "pef", "srw",
        "mp4", "mkv", "mov", "webm", "3gp", "m4v", "avi"
    )

    private val SKIPPED_SCAN_DIRS = setOf(
        ".thumbnails", "thumbnails", ".thumbs", "thumbs", ".cache", "cache",
        ".trash", ".trashed", ".recycle", ".globaltrash", "imava_trash", "lost.dir",
        ".git", ".gradle", "node_modules", ".stversions", ".vault"
    )

    private const val MIN_PREVIEW_BYTES = 4_096
    private const val MAX_CARVED_JPEG_BYTES = 2 * 1024 * 1024
    private const val STREAM_BUFFER_SIZE = 64 * 1024

    private enum class JpegCarveState {
        IDLE,
        READ_SEG_LEN_HI,
        READ_SEG_LEN_LO,
        SKIP_SEG_BYTES,
        EXPECT_MARKER,
        IN_SOS
    }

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

    /**
     * Checks magic bytes to detect real raster image files in .thumbnails or Coil disk cache.
     * Rejects metadata index files (.0, journal) and tiny icons under 4 KB.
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
     * Collects fast startup public roots (Pictures, DCIM, Movies, Downloads, user-created albums).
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
        return dedupReadableDirs(candidates)
    }

    /**
     * Collects ALL readable storage volume roots: internal storage (/storage/emulated/0),
     * mounted SD cards / USB OTG via StorageManager & getExternalFilesDirs & /storage/,
     * secondary profile roots, and public directories as fallback when All Files Access is off.
     */
    fun collectFullRecoveryRoots(context: Context): List<File> {
        val candidates = linkedSetOf<File>()
        try {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()?.let { candidates.add(it) }
        } catch (_: Exception) {}

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sm = context.getSystemService(StorageManager::class.java)
                sm?.storageVolumes?.forEach { volume ->
                    volume.directory?.let { candidates.add(it) }
                }
            }
        } catch (_: Exception) {}

        try {
            ContextCompat.getExternalFilesDirs(context, null).forEach { extDir ->
                if (extDir != null) {
                    val rootPath = extDir.absolutePath.substringBefore("/Android/data", "")
                    if (rootPath.isNotBlank()) {
                        candidates.add(File(rootPath))
                    }
                }
            }
        } catch (_: Exception) {}

        try {
            File("/storage").listFiles()?.forEach { entry ->
                val name = entry.name
                if (entry.isDirectory && name != "emulated" && name != "self" && entry.canRead()) {
                    candidates.add(entry)
                }
            }
        } catch (_: Exception) {}

        listOf("/storage/emulated/999", "/storage/emulated/10", "/storage/emulated/1").forEach { alt ->
            try {
                File(alt).takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { candidates.add(it) }
            } catch (_: Exception) {}
        }

        // Also include standard public roots in case primary root listing is blocked on scoped storage
        collectPublicRecoveryRoots(context).forEach { candidates.add(it) }

        return dedupReadableDirs(candidates)
    }

    private fun dedupReadableDirs(candidates: Iterable<File>): List<File> {
        val seenCanonical = HashSet<String>()
        return candidates.filter { dir ->
            dir.exists() && dir.isDirectory && dir.canRead() && run {
                val canon = try { dir.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { dir.absolutePath.lowercase(Locale.ROOT) }
                seenCanonical.add(canon)
            }
        }
    }

    fun collectPreviewCacheDirs(context: Context, storageRoots: List<File> = emptyList()): List<File> {
        val dirs = linkedSetOf<File>()
        val roots = if (storageRoots.isNotEmpty()) storageRoots else collectFullRecoveryRoots(context)
        for (root in roots) {
            listOf("DCIM/.thumbnails", "Pictures/.thumbnails", ".thumbnails").forEach { sub ->
                try {
                    File(root, sub).takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
                } catch (_: Exception) {}
            }
        }
        try {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), ".thumbnails")
                .takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
        } catch (_: Exception) {}
        try {
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ".thumbnails")
                .takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
        } catch (_: Exception) {}
        try {
            File(context.cacheDir, "image_cache")
                .takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
        } catch (_: Exception) {}
        return dedupReadableDirs(dirs)
    }

    /**
     * Walks [roots] with no folder or depth limit ([maxDepth] defaults to [Int.MAX_VALUE]) to find all
     * surviving unindexed media files (both regular and .nomedia/hidden folders), ignoring Trash/cache dirs
     * and paths already active in [indexedPaths].
     */
    fun scanFullStorageForUnindexed(
        roots: List<File>,
        indexedPaths: Set<String>,
        maxDepth: Int = Int.MAX_VALUE
    ): UnindexedScanResult {
        val normalFiles = mutableListOf<File>()
        val noMediaFiles = mutableListOf<File>()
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
                    if (depth < maxDepth && !shouldSkipRecoveryDirectory(child, childLower)) {
                        queue.add(DirNode(child, depth + 1, isNoMediaDir))
                    }
                    continue
                }
                if (!child.isFile || child.length() <= 0L) continue
                val childPathLower = child.absolutePath.lowercase(Locale.ROOT)
                val childCanonLower = try { child.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { childPathLower }
                if (!seenFiles.add(childCanonLower)) continue

                if (!isSupportedMediaFilename(childName)) continue
                if (childPathLower in normalizedIndexed || childCanonLower in normalizedIndexed) continue

                if (isNoMediaDir) {
                    noMediaFiles.add(child)
                } else {
                    normalFiles.add(child)
                }
            }
        }

        return UnindexedScanResult(
            normalFiles = normalFiles,
            noMediaFiles = noMediaFiles
        )
    }

    private fun shouldSkipRecoveryDirectory(dir: File, nameLower: String): Boolean {
        val parentName = dir.parentFile?.name
        if ((nameLower == "data" || nameLower == "obb") &&
            parentName.equals("Android", ignoreCase = true)
        ) {
            return true
        }
        if (nameLower == "vault" && parentName == "files") {
            return true
        }
        return nameLower in SKIPPED_SCAN_DIRS ||
            nameLower.startsWith(".thumb") ||
            nameLower.startsWith(".cache") ||
            nameLower.startsWith(".trash") ||
            nameLower.startsWith(".recycle") ||
            nameLower.startsWith(".globaltrash") ||
            nameLower.contains(".trashed")
    }

    /**
     * Collects standalone raster preview blobs (>= 4 KB) from .thumbnails and cache directories.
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
     * Locates packed .thumbdata* files across .thumbnails directories.
     */
    fun collectThumbdataFiles(previewDirs: List<File>): List<File> {
        val files = mutableListOf<File>()
        val seen = HashSet<String>()
        for (dir in previewDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue
            for (file in children) {
                if (!file.isFile || file.length() < MIN_PREVIEW_BYTES) continue
                if (!file.name.startsWith(".thumbdata", ignoreCase = true)) continue
                val canon = try { file.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { file.absolutePath.lowercase(Locale.ROOT) }
                if (seen.add(canon)) {
                    files.add(file)
                }
            }
        }
        return files.sortedByDescending { it.lastModified() }
    }

    private fun isValidJpegStartMarkerByte(marker: Int): Boolean {
        return (marker in 0xE0..0xEF) ||
            marker == 0xDB ||
            marker == 0xC0 ||
            marker == 0xC2 ||
            marker == 0xC4 ||
            marker == 0xFE
    }

    private fun isSegmentWithLengthMarker(marker: Int): Boolean {
        if (marker == 0x00 || marker == 0x01 || (marker in 0xD0..0xD9) || marker == 0xFF) {
            return false
        }
        return marker in 0xC0..0xFE
    }

    private fun shortHashHex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(16)
        for (i in 0 until 8) {
            sb.append(String.format(Locale.US, "%02x", digest[i]))
        }
        return sb.toString()
    }

    /**
     * Streams a packed .thumbdata* file in fixed 64 KB chunks and extracts distinct embedded JPEG frames
     * (FF D8 FF [APP/DQT/SOF/DHT/COM] ... SOS ... FF D9) while safely skipping EXIF sub-thumbnail segments.
     * Invokes [onJpeg] for each distinct JPEG up to [maxStreams]. Returns count of distinct JPEGs emitted.
     */
    fun streamCarveThumbdataJpegs(
        thumbdataFile: File,
        seenHashes: MutableSet<String> = HashSet(),
        maxStreams: Int = 500,
        maxScanBytes: Long = 512L * 1024L * 1024L,
        onJpeg: (bytes: ByteArray, fingerprint: String) -> Unit = { _, _ -> }
    ): Int {
        if (!thumbdataFile.exists() || !thumbdataFile.isFile || thumbdataFile.length() < MIN_PREVIEW_BYTES) return 0
        if (maxStreams <= 0) return 0

        var carvedCount = 0
        var state = JpegCarveState.IDLE
        var h0 = -1
        var h1 = -1
        var h2 = -1
        var segLenHi = 0
        var segSkipRemaining = 0
        var sawFf = false
        var transitionToInSosAfterSegment = false
        var bytesScanned = 0L
        val frameBuffer = ByteArrayOutputStream(65_536)
        val readBuf = ByteArray(STREAM_BUFFER_SIZE)

        fun resetState() {
            state = JpegCarveState.IDLE
            frameBuffer.reset()
            h0 = -1
            h1 = -1
            h2 = -1
            segLenHi = 0
            segSkipRemaining = 0
            sawFf = false
            transitionToInSosAfterSegment = false
        }

        fun seedNewCandidate(markerByte: Int): Boolean {
            frameBuffer.reset()
            frameBuffer.write(0xFF)
            frameBuffer.write(0xD8)
            frameBuffer.write(0xFF)
            frameBuffer.write(markerByte)
            sawFf = false
            segLenHi = 0
            segSkipRemaining = 0
            transitionToInSosAfterSegment = false
            return if (isSegmentWithLengthMarker(markerByte)) {
                state = JpegCarveState.READ_SEG_LEN_HI
                true
            } else {
                false
            }
        }

        try {
            thumbdataFile.inputStream().use { input ->
                while (carvedCount < maxStreams && bytesScanned < maxScanBytes) {
                    val read = input.read(readBuf)
                    if (read <= 0) break
                    bytesScanned += read

                    var i = 0
                    while (i < read && carvedCount < maxStreams) {
                        val b = readBuf[i].toInt() and 0xFF
                        when (state) {
                            JpegCarveState.IDLE -> {
                                if (h0 == 0xFF && h1 == 0xD8 && h2 == 0xFF && isValidJpegStartMarkerByte(b)) {
                                    seedNewCandidate(b)
                                } else {
                                    h0 = h1
                                    h1 = h2
                                    h2 = b
                                }
                                i++
                            }

                            JpegCarveState.READ_SEG_LEN_HI -> {
                                frameBuffer.write(b)
                                segLenHi = b
                                state = JpegCarveState.READ_SEG_LEN_LO
                                i++
                            }

                            JpegCarveState.READ_SEG_LEN_LO -> {
                                frameBuffer.write(b)
                                val segLen = (segLenHi shl 8) or b
                                if (segLen < 2 || frameBuffer.size() + segLen > MAX_CARVED_JPEG_BYTES) {
                                    resetState()
                                } else {
                                    segSkipRemaining = segLen - 2
                                    if (segSkipRemaining > 0) {
                                        state = JpegCarveState.SKIP_SEG_BYTES
                                    } else {
                                        sawFf = false
                                        state = if (transitionToInSosAfterSegment) {
                                            transitionToInSosAfterSegment = false
                                            JpegCarveState.IN_SOS
                                        } else {
                                            JpegCarveState.EXPECT_MARKER
                                        }
                                    }
                                }
                                i++
                            }

                            JpegCarveState.SKIP_SEG_BYTES -> {
                                val avail = read - i
                                val toCopy = minOf(avail, segSkipRemaining)
                                if (frameBuffer.size() + toCopy > MAX_CARVED_JPEG_BYTES) {
                                    resetState()
                                } else {
                                    frameBuffer.write(readBuf, i, toCopy)
                                    segSkipRemaining -= toCopy
                                    if (segSkipRemaining == 0) {
                                        sawFf = false
                                        state = if (transitionToInSosAfterSegment) {
                                            transitionToInSosAfterSegment = false
                                            JpegCarveState.IN_SOS
                                        } else {
                                            JpegCarveState.EXPECT_MARKER
                                        }
                                    }
                                    i += toCopy
                                }
                            }

                            JpegCarveState.EXPECT_MARKER -> {
                                if (!sawFf) {
                                    if (b == 0xFF) {
                                        frameBuffer.write(0xFF)
                                        sawFf = true
                                        i++
                                    } else {
                                        resetState()
                                        h2 = b
                                        i++
                                    }
                                } else {
                                    when {
                                        b == 0xFF -> {
                                            frameBuffer.write(0xFF)
                                            i++
                                        }
                                        b == 0xDA -> {
                                            frameBuffer.write(b)
                                            sawFf = false
                                            transitionToInSosAfterSegment = true
                                            state = JpegCarveState.READ_SEG_LEN_HI
                                            i++
                                        }
                                        b == 0xD9 -> {
                                            resetState()
                                            i++
                                        }
                                        b == 0xD8 -> {
                                            resetState()
                                            h1 = 0xFF
                                            h2 = 0xD8
                                            i++
                                        }
                                        b == 0x00 || b == 0x01 || (b in 0xD0..0xD7) -> {
                                            frameBuffer.write(b)
                                            sawFf = false
                                            i++
                                        }
                                        isSegmentWithLengthMarker(b) -> {
                                            frameBuffer.write(b)
                                            sawFf = false
                                            state = JpegCarveState.READ_SEG_LEN_HI
                                            i++
                                        }
                                        else -> {
                                            resetState()
                                            i++
                                        }
                                    }
                                }
                            }

                            JpegCarveState.IN_SOS -> {
                                if (frameBuffer.size() >= MAX_CARVED_JPEG_BYTES) {
                                    resetState()
                                    i++
                                    continue
                                }
                                if (!sawFf) {
                                    // Fast scan to next 0xFF inside entropy chunk
                                    var ffIdx = i
                                    while (ffIdx < read && readBuf[ffIdx] != 0xFF.toByte()) {
                                        ffIdx++
                                    }
                                    val copyLen = ffIdx - i
                                    if (copyLen > 0) {
                                        if (frameBuffer.size() + copyLen > MAX_CARVED_JPEG_BYTES) {
                                            resetState()
                                            i++
                                            continue
                                        }
                                        frameBuffer.write(readBuf, i, copyLen)
                                    }
                                    if (ffIdx < read) {
                                        frameBuffer.write(0xFF)
                                        sawFf = true
                                        i = ffIdx + 1
                                    } else {
                                        i = read
                                    }
                                } else {
                                    sawFf = false
                                    when {
                                        b == 0xFF -> {
                                            frameBuffer.write(0xFF)
                                            sawFf = true
                                            i++
                                        }
                                        b == 0x00 || (b in 0xD0..0xD7) -> {
                                            frameBuffer.write(b)
                                            i++
                                        }
                                        b == 0xD9 -> {
                                            frameBuffer.write(0xD9)
                                            if (frameBuffer.size() >= MIN_PREVIEW_BYTES) {
                                                val jpegBytes = frameBuffer.toByteArray()
                                                val fp = shortHashHex(jpegBytes)
                                                if (seenHashes.add("${fp}_${jpegBytes.size}")) {
                                                    carvedCount++
                                                    onJpeg(jpegBytes, fp)
                                                }
                                            }
                                            resetState()
                                            i++
                                        }
                                        b == 0xDA -> {
                                            frameBuffer.write(b)
                                            transitionToInSosAfterSegment = true
                                            state = JpegCarveState.READ_SEG_LEN_HI
                                            i++
                                        }
                                        b == 0xC4 || b == 0xDB || b == 0xDD -> {
                                            frameBuffer.write(b)
                                            transitionToInSosAfterSegment = false
                                            state = JpegCarveState.READ_SEG_LEN_HI
                                            i++
                                        }
                                        b == 0xD8 -> {
                                            resetState()
                                            h1 = 0xFF
                                            h2 = 0xD8
                                            i++
                                        }
                                        else -> {
                                            resetState()
                                            i++
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        return carvedCount
    }

    fun countDistinctCarvedThumbdataJpegs(
        thumbdataFiles: List<File>,
        maxTotal: Int = 500
    ): Int {
        if (thumbdataFiles.isEmpty()) return 0
        val seenHashes = HashSet<String>()
        var total = 0
        for (file in thumbdataFiles) {
            if (total >= maxTotal) break
            total += streamCarveThumbdataJpegs(
                thumbdataFile = file,
                seenHashes = seenHashes,
                maxStreams = maxTotal - total
            )
        }
        return total
    }

    /**
     * Extracts distinct carved JPEGs from [thumbdataFiles] into Pictures/[targetSubfolder].
     */
    suspend fun salvageThumbdataPreviewsToPictures(
        context: Context,
        thumbdataFiles: List<File>,
        targetSubfolder: String = "Recovered_Previews",
        maxTotal: Int = 500
    ): Int {
        if (thumbdataFiles.isEmpty()) return 0
        val seenHashes = HashSet<String>()
        val extracted = mutableListOf<Triple<String, ByteArray, Long>>()
        for (file in thumbdataFiles) {
            if (extracted.size >= maxTotal) break
            val mtime = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            streamCarveThumbdataJpegs(
                thumbdataFile = file,
                seenHashes = seenHashes,
                maxStreams = maxTotal - extracted.size
            ) { bytes, fp ->
                extracted.add(Triple("thumb_${fp}_${bytes.size}.jpg", bytes, mtime))
            }
        }
        if (extracted.isEmpty()) return 0
        return writeByteEntriesToPictures(context, extracted, targetSubfolder)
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
     * Copies standalone [sourceFiles] safely into Pictures/[targetSubfolder] via MediaStore (with direct file fallback),
     * skipping deterministic already-restored duplicates.
     */
    suspend fun copyRecoveredFilesToPictures(
        context: Context,
        sourceFiles: List<File>,
        targetSubfolder: String = "Recovered_Previews",
        previewOnly: Boolean = true
    ): Int {
        if (sourceFiles.isEmpty()) return 0
        val entries = mutableListOf<Triple<String, ByteArray, Long>>()
        for (src in sourceFiles) {
            if (!src.exists() || !src.isFile || src.length() <= 0L) continue
            val detectedExt = detectImageExtension(src)
            if (previewOnly && detectedExt == null) continue
            val rawStem = src.nameWithoutExtension.ifBlank { "preview" }.take(32)
            val ext = detectedExt ?: src.extension.ifBlank { "jpg" }
            val name = "preview_${rawStem}_${src.length()}.$ext"
            val bytes = try { src.readBytes() } catch (_: Exception) { continue }
            val mtime = src.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            entries.add(Triple(name, bytes, mtime))
        }
        if (entries.isEmpty()) return 0
        return writeByteEntriesToPictures(context, entries, targetSubfolder)
    }

    private suspend fun writeByteEntriesToPictures(
        context: Context,
        entries: List<Triple<String, ByteArray, Long>>,
        targetSubfolder: String
    ): Int {
        val resolver = context.contentResolver
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val targetDir = File(picturesDir, targetSubfolder)
        val pathsToScan = mutableListOf<String>()
        var restored = 0

        for ((fileName, bytes, dateMs) in entries) {
            if (bytes.isEmpty()) continue
            val existingFile = File(targetDir, fileName)
            if (existingFile.exists() && existingFile.length() == bytes.size.toLong()) {
                continue
            }

            val lowerName = fileName.lowercase(Locale.ROOT)
            val mime = when {
                lowerName.endsWith(".png") -> "image/png"
                lowerName.endsWith(".webp") -> "image/webp"
                lowerName.endsWith(".gif") -> "image/gif"
                else -> "image/jpeg"
            }

            var wroteViaMediaStore = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/$targetSubfolder/")
                    if (dateMs > 0L) {
                        put(MediaStore.MediaColumns.DATE_TAKEN, dateMs)
                    }
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val insertedUri = try {
                    resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                } catch (_: Exception) {
                    null
                }
                if (insertedUri != null) {
                    val copiedOk = try {
                        resolver.openOutputStream(insertedUri)?.use { out ->
                            out.write(bytes)
                            out.flush()
                            true
                        } ?: false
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
                    var candidate = File(targetDir, fileName)
                    if (candidate.exists()) {
                        val stem = candidate.nameWithoutExtension
                        val ext = candidate.extension
                        var counter = 1
                        while (candidate.exists()) {
                            candidate = File(targetDir, if (ext.isNotEmpty()) "${stem}_$counter.$ext" else "${stem}_$counter")
                            counter++
                        }
                    }
                    candidate.outputStream().use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                    if (candidate.exists() && candidate.length() == bytes.size.toLong()) {
                        if (dateMs > 0L) {
                            try { candidate.setLastModified(dateMs) } catch (_: Exception) {}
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
