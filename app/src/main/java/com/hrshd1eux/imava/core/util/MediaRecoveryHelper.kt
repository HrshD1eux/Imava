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
    val hasAllFilesAccess: Boolean = true,
    val recoveryWindowDays: Int = MediaRecoveryHelper.RECOVERY_WINDOW_DAYS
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

/**
 * Temporary move-bug recovery helper scoped strictly to Imava Gallery's move destinations
 * and cached/thumbnail image extraction over the recent 7-day window.
 */
object MediaRecoveryHelper {

    const val RECOVERY_WINDOW_DAYS = 7
    const val RECOVERY_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L
    const val DEFAULT_DEEP_SALVAGE_LIMIT = 5_000

    private val SUPPORTED_IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "avif", "bmp",
        "dng", "raw", "arw", "cr2", "cr3", "nef", "nrw", "raf", "orf", "rw2", "pef", "srw"
    )

    private val SKIPPED_SCAN_DIRS = setOf(
        ".thumbnails", "thumbnails", ".thumbs", "thumbs", ".cache", "cache",
        ".trash", ".trashed", ".recycle", ".globaltrash", "imava_trash", "lost.dir",
        ".git", ".gradle", "node_modules", ".stversions", ".vault"
    )

    private const val MIN_PREVIEW_BYTES = 4_096
    private const val MAX_CARVED_JPEG_BYTES = 2 * 1024 * 1024
    private const val MIN_JPEG_DIMENSION_PX = 64
    private const val STREAM_BUFFER_SIZE = 64 * 1024

    private enum class JpegCarveState {
        IDLE,
        READ_SEG_LEN_HI,
        READ_SEG_LEN_LO,
        SKIP_SEG_BYTES,
        EXPECT_MARKER,
        IN_SOS
    }

    fun isSupportedImageFilename(name: String): Boolean {
        if (name.startsWith(".trashed", ignoreCase = true) ||
            name.startsWith(".trash", ignoreCase = true) ||
            name.startsWith(".pending", ignoreCase = true)
        ) {
            return false
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in SUPPORTED_IMAGE_EXTENSIONS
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
     * Collects ONLY folders touched by Imava's Move-to-Album feature (Pictures, DCIM, and
     * user-created/materialized album folders in user_albums preferences). Does NOT scan the
     * whole phone, SD cards, Downloads, or unrelated third-party app directories.
     */
    fun collectMoveBugTargetRoots(context: Context): List<File> {
        val candidates = linkedSetOf<File>()
        listOf(
            Environment.DIRECTORY_PICTURES,
            Environment.DIRECTORY_DCIM
        ).forEach { type ->
            try {
                Environment.getExternalStoragePublicDirectory(type)?.let { candidates.add(it) }
            } catch (_: Exception) {}
        }
        try {
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            val userPrefs = context.getSharedPreferences("user_albums", Context.MODE_PRIVATE)
            val albumNames = (userPrefs.getStringSet("created_albums", emptySet()) ?: emptySet()) +
                (userPrefs.getStringSet("materialized_albums", emptySet()) ?: emptySet())
            albumNames.forEach { name ->
                if (name.isNotBlank()) {
                    candidates.add(File(picturesDir, name))
                    candidates.add(File(dcimDir, name))
                }
            }
        } catch (_: Exception) {}
        return dedupReadableDirs(candidates)
    }

    /**
     * Returns canonical lowercase paths of folders explicitly created/materialized inside Imava.
     */
    fun collectUserAlbumCanonicalDirs(context: Context): Set<String> {
        val dirs = HashSet<String>()
        try {
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val dcimDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            val userPrefs = context.getSharedPreferences("user_albums", Context.MODE_PRIVATE)
            val albumNames = (userPrefs.getStringSet("created_albums", emptySet()) ?: emptySet()) +
                (userPrefs.getStringSet("materialized_albums", emptySet()) ?: emptySet())
            for (name in albumNames) {
                if (name.isBlank()) continue
                listOf(File(picturesDir, name), File(dcimDir, name)).forEach { dir ->
                    if (dir.exists() && dir.isDirectory) {
                        val canon = try { dir.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { dir.absolutePath.lowercase(Locale.ROOT) }
                        dirs.add(canon)
                    }
                }
            }
        } catch (_: Exception) {}
        return dirs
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

    /**
     * Collects Imava's own image cache plus primary storage .thumbnails directories (DCIM/.thumbnails,
     * Pictures/.thumbnails, .thumbnails) where cached thumbnails for recent move operations reside.
     */
    fun collectAppAndThumbnailCacheDirs(context: Context): List<File> {
        val dirs = linkedSetOf<File>()
        try {
            File(context.cacheDir, "image_cache")
                .takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
            context.cacheDir
                ?.takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
        } catch (_: Exception) {}

        val primaryRoots = linkedSetOf<File>()
        try {
            @Suppress("DEPRECATION")
            Environment.getExternalStorageDirectory()?.let { primaryRoots.add(it) }
        } catch (_: Exception) {}
        try {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)?.let { dcim ->
                File(dcim, ".thumbnails").takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
            }
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)?.let { pics ->
                File(pics, ".thumbnails").takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
            }
        } catch (_: Exception) {}

        for (root in primaryRoots) {
            listOf("DCIM/.thumbnails", "Pictures/.thumbnails", ".thumbnails").forEach { sub ->
                try {
                    File(root, sub).takeIf { it.exists() && it.isDirectory && it.canRead() }?.let { dirs.add(it) }
                } catch (_: Exception) {}
            }
        }
        return dedupReadableDirs(dirs)
    }

    /**
     * Walks Imava move-destination roots for surviving unindexed or .nomedia images.
     * Matches images modified on or after [cutoffTimeMs] (last 7 days), whose parent folder
     * was modified on or after [cutoffTimeMs], or that reside directly inside [userAlbumDirs]
     * (because moveOrCopyMedia restores original EXIF/mtime onto newly moved target files).
     */
    fun scanMoveTargetsForUnindexed(
        roots: List<File>,
        indexedPaths: Set<String>,
        cutoffTimeMs: Long,
        userAlbumDirs: Set<String> = emptySet(),
        maxDepth: Int = 8
    ): UnindexedScanResult {
        val normalFiles = mutableListOf<File>()
        val noMediaFiles = mutableListOf<File>()
        val normalizedIndexed = indexedPaths.mapTo(HashSet(indexedPaths.size)) { it.lowercase(Locale.ROOT) }
        val normalizedUserAlbums = userAlbumDirs.mapTo(HashSet(userAlbumDirs.size)) { it.lowercase(Locale.ROOT) }
        val visitedDirs = HashSet<String>()
        val seenFiles = HashSet<String>()

        data class DirNode(val dir: File, val depth: Int, val insideNoMedia: Boolean, val inUserAlbum: Boolean)

        val queue = ArrayDeque<DirNode>()
        roots.forEach { r ->
            if (r.exists() && r.isDirectory) {
                val canon = try { r.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { r.absolutePath.lowercase(Locale.ROOT) }
                queue.add(DirNode(r, 0, File(r, ".nomedia").exists(), canon in normalizedUserAlbums))
            }
        }

        while (queue.isNotEmpty()) {
            val (dir, depth, parentNoMedia, parentInUserAlbum) = queue.removeFirst()
            val dirCanon = try { dir.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { dir.absolutePath.lowercase(Locale.ROOT) }
            if (!visitedDirs.add(dirCanon)) continue

            val isUserAlbum = parentInUserAlbum || dirCanon in normalizedUserAlbums
            val dirModifiedRecently = dir.lastModified() >= cutoffTimeMs
            val isNoMediaDir = parentNoMedia || File(dir, ".nomedia").exists() || dir.name.startsWith(".")
            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue

            for (child in children) {
                val childName = child.name
                val childLower = childName.lowercase(Locale.ROOT)
                if (child.isDirectory) {
                    if (depth < maxDepth && !shouldSkipRecoveryDirectory(child, childLower)) {
                        queue.add(DirNode(child, depth + 1, isNoMediaDir, isUserAlbum))
                    }
                    continue
                }
                if (!child.isFile || child.length() <= 0L) continue
                val childPathLower = child.absolutePath.lowercase(Locale.ROOT)
                val childCanonLower = try { child.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { childPathLower }
                if (!seenFiles.add(childCanonLower)) continue

                if (!isSupportedImageFilename(childName)) continue
                if (childPathLower in normalizedIndexed || childCanonLower in normalizedIndexed) continue

                val fileModifiedRecently = child.lastModified() >= cutoffTimeMs
                if (!isUserAlbum && !fileModifiedRecently && !dirModifiedRecently) continue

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
     * Collects ALL standalone raster preview blobs (>= 4 KB) across [previewDirs] whose
     * file mtime is on or after [cutoffTimeMs] (last 7 days), sorted newest-first without
     * cutting off unsorted directory listings early.
     */
    fun scanRecentPreviewCaches(
        previewDirs: List<File>,
        cutoffTimeMs: Long,
        maxResults: Int = DEFAULT_DEEP_SALVAGE_LIMIT
    ): List<File> {
        val candidates = mutableListOf<File>()
        val seen = HashSet<String>()
        val queue = ArrayDeque<Pair<File, Int>>()
        previewDirs.forEach { d ->
            if (d.exists() && d.isDirectory) queue.add(d to 0)
        }
        val visitedDirs = HashSet<String>()

        while (queue.isNotEmpty()) {
            val (dir, depth) = queue.removeFirst()
            val dirCanon = try { dir.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { dir.absolutePath.lowercase(Locale.ROOT) }
            if (!visitedDirs.add(dirCanon)) continue

            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue
            for (file in children) {
                if (file.isDirectory) {
                    val lower = file.name.lowercase(Locale.ROOT)
                    if (depth < 2 && lower != "oat" && lower != "code_cache") {
                        queue.add(file to (depth + 1))
                    }
                    continue
                }
                if (!file.isFile) continue
                if (file.lastModified() < cutoffTimeMs) continue
                val canon = try { file.canonicalPath.lowercase(Locale.ROOT) } catch (_: Exception) { file.absolutePath.lowercase(Locale.ROOT) }
                if (!seen.add(canon)) continue
                if (detectImageExtension(file) != null) {
                    candidates.add(file)
                }
            }
        }
        return candidates
            .sortedByDescending { it.lastModified() }
            .take(maxResults.coerceAtLeast(0))
    }

    /**
     * Locates packed .thumbdata* files across [previewDirs] whose lastModified >= [cutoffTimeMs].
     */
    fun collectRecentThumbdataFiles(
        previewDirs: List<File>,
        cutoffTimeMs: Long
    ): List<File> {
        val files = mutableListOf<File>()
        val seen = HashSet<String>()
        for (dir in previewDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            val children = try { dir.listFiles() } catch (_: Exception) { null } ?: continue
            for (file in children) {
                if (!file.isFile || file.length() < MIN_PREVIEW_BYTES) continue
                if (!file.name.startsWith(".thumbdata", ignoreCase = true)) continue
                if (file.lastModified() < cutoffTimeMs) continue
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
            marker == 0xC1 ||
            marker == 0xC2 ||
            marker == 0xC4 ||
            marker == 0xDD ||
            marker == 0xFE
    }

    private fun isSegmentWithLengthMarker(marker: Int): Boolean {
        if (marker == 0x00 || marker == 0x01 || (marker in 0xD0..0xD9) || marker == 0xFF) {
            return false
        }
        return marker in 0xC0..0xFE
    }

    private fun isSofMarker(marker: Int): Boolean {
        return marker in 0xC0..0xC3 ||
            marker in 0xC5..0xC7 ||
            marker in 0xC9..0xCB ||
            marker in 0xCD..0xCF
    }

    /**
     * Extracts image `(width, height)` from JPEG SOF markers without decoding pixels.
     * Returns `null` if no SOF segment is found or segments are malformed.
     */
    internal fun parseJpegDimensions(bytes: ByteArray): Pair<Int, Int>? {
        if (bytes.size < 12 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) return null
        var i = 2
        while (i + 1 < bytes.size) {
            while (i < bytes.size && (bytes[i].toInt() and 0xFF) != 0xFF) i++
            while (i < bytes.size && (bytes[i].toInt() and 0xFF) == 0xFF) i++
            if (i >= bytes.size) break
            val marker = bytes[i].toInt() and 0xFF
            i++
            if (marker == 0xD9 || marker == 0xDA) break
            if (marker == 0x00 || marker == 0x01 || marker in 0xD0..0xD8) continue
            if (i + 1 >= bytes.size) break
            val segLen = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
            if (segLen < 2 || i + segLen > bytes.size) break
            if (isSofMarker(marker) && segLen >= 7 && i + 6 < bytes.size) {
                val height = ((bytes[i + 3].toInt() and 0xFF) shl 8) or (bytes[i + 4].toInt() and 0xFF)
                val width = ((bytes[i + 5].toInt() and 0xFF) shl 8) or (bytes[i + 6].toInt() and 0xFF)
                if (width > 0 && height > 0) return width to height
                return null
            }
            i += segLen
        }
        return null
    }

    private fun isAcceptableCarvedJpeg(bytes: ByteArray): Boolean {
        if (bytes.size < MIN_PREVIEW_BYTES || bytes.size > MAX_CARVED_JPEG_BYTES) return false
        val dims = parseJpegDimensions(bytes)
        if (dims != null && (dims.first < MIN_JPEG_DIMENSION_PX || dims.second < MIN_JPEG_DIMENSION_PX)) {
            return false
        }
        return true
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
     * Streams a packed .thumbdata* file in fixed 64 KB chunks from start to end (no 512 MB cap),
     * extracting distinct embedded JPEG frames while safely skipping EXIF sub-thumbnails and
     * filtering tiny icon slivers (< 64x64 when SOF metadata is present).
     */
    fun streamCarveThumbdataJpegs(
        thumbdataFile: File,
        seenHashes: MutableSet<String> = HashSet(),
        maxStreams: Int = DEFAULT_DEEP_SALVAGE_LIMIT,
        maxScanBytes: Long = Long.MAX_VALUE,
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
                                                if (isAcceptableCarvedJpeg(jpegBytes)) {
                                                    val fp = shortHashHex(jpegBytes)
                                                    if (seenHashes.add("${fp}_${jpegBytes.size}")) {
                                                        carvedCount++
                                                        onJpeg(jpegBytes, fp)
                                                    }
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
        seenHashes: MutableSet<String> = HashSet(),
        maxTotal: Int = DEFAULT_DEEP_SALVAGE_LIMIT
    ): Int {
        if (thumbdataFiles.isEmpty()) return 0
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
     * Publishes recent stale IS_PENDING = 1 image rows (within [cutoffTimeMs], older than [minAgeMs])
     * inside move folders so interrupted MediaStore writes from Imava move operations reappear cleanly.
     */
    fun publishRecentPendingMoveImages(
        context: Context,
        cutoffTimeMs: Long = System.currentTimeMillis() - RECOVERY_WINDOW_MS,
        minAgeMs: Long = 120_000L
    ): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return 0
        val resolver = context.contentResolver
        val now = System.currentTimeMillis()
        val cutoffSecs = cutoffTimeMs / 1000L
        var published = 0

        data class PendingCandidate(
            val uri: Uri,
            val displayName: String,
            val dateModSec: Long,
            val dateAddedSec: Long,
            val mediaType: Int,
            val path: String
        )
        val candidates = mutableListOf<PendingCandidate>()

        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.DATA
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val collection = MediaStore.Files.getContentUri("external")
            val args = Bundle().apply {
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "${MediaStore.MediaColumns.SIZE} > 0 AND (${MediaStore.MediaColumns.DATE_MODIFIED} >= $cutoffSecs OR ${MediaStore.MediaColumns.DATE_ADDED} >= $cutoffSecs)"
                )
            }
            try {
                resolver.query(collection, projection, args, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    val addCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val typeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                        val mod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                        val added = if (addCol >= 0) cursor.getLong(addCol) else 0L
                        val mType = if (typeCol >= 0) cursor.getInt(typeCol) else 0
                        val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                        val itemUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                        if (id > 0L) candidates.add(PendingCandidate(itemUri, name, mod, added, mType, path))
                    }
                }
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            val queryUri = MediaStore.setIncludePending(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            try {
                resolver.query(
                    queryUri,
                    arrayOf(
                        MediaStore.MediaColumns._ID,
                        MediaStore.MediaColumns.DISPLAY_NAME,
                        MediaStore.MediaColumns.DATE_MODIFIED,
                        MediaStore.MediaColumns.DATE_ADDED,
                        MediaStore.MediaColumns.SIZE,
                        MediaStore.Files.FileColumns.DATA
                    ),
                    "${MediaStore.MediaColumns.IS_PENDING} = 1 AND ${MediaStore.MediaColumns.SIZE} > 0",
                    null,
                    null
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    val addCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                    while (cursor.moveToNext()) {
                        val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                        val mod = if (modCol >= 0) cursor.getLong(modCol) else 0L
                        val added = if (addCol >= 0) cursor.getLong(addCol) else 0L
                        val path = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                        if (id > 0L) {
                            candidates.add(
                                PendingCandidate(
                                    ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                                    name,
                                    mod,
                                    added,
                                    MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE,
                                    path
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        val publishValues = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        for (c in candidates) {
            val timestampMs = maxOf(c.dateModSec, c.dateAddedSec) * 1000L
            if (timestampMs > 0L && timestampMs < cutoffTimeMs) continue
            val isStale = timestampMs <= 0L || (now - timestampMs) > minAgeMs
            if (c.displayName.startsWith(".pending", ignoreCase = true) && !isStale) continue
            val isImageRow = c.mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE ||
                isSupportedImageFilename(c.displayName)
            if (!isImageRow) continue
            if (c.path.isNotBlank() &&
                !c.path.contains("/Pictures/", ignoreCase = true) &&
                !c.path.contains("/DCIM/", ignoreCase = true)
            ) {
                continue
            }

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
     * Streams distinct standalone preview files + carved .thumbdata* JPEG frames directly to
     * Pictures/[targetSubfolder] in O(1) peak memory without holding all frames in RAM.
     */
    suspend fun salvagePreviewsStreaming(
        context: Context,
        standaloneFiles: List<File>,
        thumbdataFiles: List<File>,
        targetSubfolder: String = "Recovered_Previews",
        maxTotal: Int = DEFAULT_DEEP_SALVAGE_LIMIT
    ): Int {
        if ((standaloneFiles.isEmpty() && thumbdataFiles.isEmpty()) || maxTotal <= 0) return 0

        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val targetDir = File(picturesDir, targetSubfolder)
        val pathsToScan = mutableListOf<String>()
        val seenHashes = HashSet<String>()
        var salvaged = 0

        for (src in standaloneFiles) {
            if (salvaged >= maxTotal) break
            if (!src.exists() || !src.isFile || src.length() < MIN_PREVIEW_BYTES) continue
            val detectedExt = detectImageExtension(src) ?: continue
            val bytes = try { src.readBytes() } catch (_: Exception) { continue }
            if (bytes.size < MIN_PREVIEW_BYTES) continue
            val fp = shortHashHex(bytes)
            if (!seenHashes.add("${fp}_${bytes.size}")) continue

            val rawStem = src.nameWithoutExtension.ifBlank { "preview" }.take(28)
            val fileName = "preview_${rawStem}_${fp}_${bytes.size}.$detectedExt"
            val mtime = src.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            if (writeSinglePreviewToPictures(context, targetDir, targetSubfolder, fileName, bytes, mtime, pathsToScan)) {
                salvaged++
            }
        }

        for (file in thumbdataFiles) {
            if (salvaged >= maxTotal) break
            val mtime = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            streamCarveThumbdataJpegs(
                thumbdataFile = file,
                seenHashes = seenHashes,
                maxStreams = maxTotal - salvaged
            ) { bytes, fp ->
                val fileName = "thumb_${fp}_${bytes.size}.jpg"
                if (writeSinglePreviewToPictures(context, targetDir, targetSubfolder, fileName, bytes, mtime, pathsToScan)) {
                    salvaged++
                }
            }
        }

        if (pathsToScan.isNotEmpty()) {
            pathsToScan.chunked(200).forEach { chunk ->
                suspendCancellableCoroutine<Unit> { cont ->
                    try {
                        val remaining = java.util.concurrent.atomic.AtomicInteger(chunk.size)
                        MediaScannerConnection.scanFile(context, chunk.toTypedArray(), null) { _, _ ->
                            if (remaining.decrementAndGet() <= 0 && cont.isActive) cont.resume(Unit)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
            }
        }

        return salvaged
    }

    private fun writeSinglePreviewToPictures(
        context: Context,
        targetDir: File,
        targetSubfolder: String,
        fileName: String,
        bytes: ByteArray,
        dateMs: Long,
        pathsToScan: MutableList<String>
    ): Boolean {
        if (bytes.isEmpty()) return false
        val existingFile = File(targetDir, fileName)
        if (existingFile.exists() && existingFile.length() == bytes.size.toLong()) {
            return false
        }

        val lowerName = fileName.lowercase(Locale.ROOT)
        val mime = when {
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".webp") -> "image/webp"
            lowerName.endsWith(".gif") -> "image/gif"
            else -> "image/jpeg"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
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
                    val published = try {
                        resolver.update(
                            insertedUri,
                            ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                            null,
                            null
                        ) > 0
                    } catch (_: Exception) {
                        false
                    }
                    if (published) {
                        return true
                    } else {
                        try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
                    }
                } else {
                    try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
                }
            }
        }

        return try {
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
                true
            } else {
                try { candidate.delete() } catch (_: Exception) {}
                false
            }
        } catch (_: Exception) {
            false
        }
    }
}
