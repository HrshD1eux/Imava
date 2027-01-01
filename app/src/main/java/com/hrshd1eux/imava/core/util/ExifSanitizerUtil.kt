package com.hrshd1eux.imava.core.util

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import coil.imageLoader
import coil.memory.MemoryCache
import com.hrshd1eux.imava.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.round

enum class SharePrivacyMode {
    STRIP_ALL,      // Complete metadata removal
    FUZZ_LOCATION,  // Coarse ~2 km offset, strip serials & timestamps
    FULL_METADATA   // Keep intact
}

object ExifSanitizerUtil {

    data class ScrubOptions(
        val preserveCaptureDate: Boolean = true,
        val preserveOrientation: Boolean = true
    )

    // Dates & Timestamps
    val TIMESTAMP_TAGS = listOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED
    )

    // Hardware, GPS, User Blobs
    val GPS_AND_HARDWARE_TAGS = listOf(
        // GPS / Geolocation
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_AREA_INFORMATION,
        ExifInterface.TAG_GPS_SPEED,
        ExifInterface.TAG_GPS_SPEED_REF,
        ExifInterface.TAG_GPS_TRACK,
        ExifInterface.TAG_GPS_TRACK_REF,
        ExifInterface.TAG_GPS_IMG_DIRECTION,
        ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
        ExifInterface.TAG_GPS_DEST_LATITUDE,
        ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
        ExifInterface.TAG_GPS_DEST_LONGITUDE,
        ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
        ExifInterface.TAG_GPS_DEST_BEARING,
        ExifInterface.TAG_GPS_DEST_BEARING_REF,
        ExifInterface.TAG_GPS_DEST_DISTANCE,
        ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
        ExifInterface.TAG_GPS_MAP_DATUM,
        ExifInterface.TAG_GPS_DIFFERENTIAL,

        // Hardware / Device Identifiers
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_SPECIFICATION,
        ExifInterface.TAG_DEVICE_SETTING_DESCRIPTION,

        // User / System Data & Blobs
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_DESCRIPTION,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
        ExifInterface.TAG_SPECTRAL_SENSITIVITY,
        ExifInterface.TAG_MAKER_NOTE,
        ExifInterface.TAG_XMP
    )

    val SENSITIVE_TAGS = TIMESTAMP_TAGS + GPS_AND_HARDWARE_TAGS

    fun getTagsToStrip(options: ScrubOptions): List<String> {
        return if (options.preserveCaptureDate) {
            GPS_AND_HARDWARE_TAGS
        } else {
            SENSITIVE_TAGS
        }
    }

    fun hasMetadataToStrip(file: File, options: ScrubOptions = ScrubOptions()): Boolean {
        return try {
            if (!file.exists() || !file.canRead()) return false
            val exif = ExifInterface(file.absolutePath)
            val tags = getTagsToStrip(options)
            tags.any { tag -> exif.getAttribute(tag) != null }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * In-place metadata stripping for a single media item.
     * Retains orientation and optionally capture timestamp.
     * Updates MediaStore index and flushes Coil image cache.
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    suspend fun scrubItemInPlace(
        context: Context,
        item: MediaItem,
        options: ScrubOptions = ScrubOptions()
    ): Boolean = withContext(Dispatchers.IO) {
        if (!item.mimeType.contains("image", ignoreCase = true)) return@withContext false
        try {
            var success = false
            val file = File(item.path)
            val tagsToStrip = getTagsToStrip(options)

            if (file.exists() && file.canWrite()) {
                val exif = ExifInterface(file.absolutePath)
                val originalOrientation = if (options.preserveOrientation) {
                    exif.getAttribute(ExifInterface.TAG_ORIENTATION)
                } else null

                for (tag in tagsToStrip) {
                    exif.setAttribute(tag, null)
                }
                if (options.preserveOrientation && originalOrientation != null) {
                    exif.setAttribute(ExifInterface.TAG_ORIENTATION, originalOrientation)
                }
                exif.saveAttributes()
                success = true
            } else if (item.uri != Uri.EMPTY) {
                context.contentResolver.openFileDescriptor(item.uri, "rw")?.use { pfd ->
                    val exif = ExifInterface(pfd.fileDescriptor)
                    val originalOrientation = if (options.preserveOrientation) {
                        exif.getAttribute(ExifInterface.TAG_ORIENTATION)
                    } else null

                    for (tag in tagsToStrip) {
                        exif.setAttribute(tag, null)
                    }
                    if (options.preserveOrientation && originalOrientation != null) {
                        exif.setAttribute(ExifInterface.TAG_ORIENTATION, originalOrientation)
                    }
                    exif.saveAttributes()
                    success = true
                }
            }

            if (success) {
                try {
                    val loader = context.imageLoader
                    loader.memoryCache?.remove(MemoryCache.Key(item.uri.toString()))
                    loader.memoryCache?.remove(MemoryCache.Key("${item.uri}_${item.dateTaken}"))
                    loader.memoryCache?.remove(MemoryCache.Key("${item.uri}_${item.dateTaken}_viewer_fit"))
                    loader.memoryCache?.remove(MemoryCache.Key("${item.uri}_${item.dateTaken}_viewer_hi"))
                    loader.diskCache?.remove(item.uri.toString())
                    loader.diskCache?.remove("${item.uri}_${item.dateTaken}")
                    if (file.exists()) {
                        loader.memoryCache?.remove(MemoryCache.Key(file.absolutePath))
                        loader.memoryCache?.remove(MemoryCache.Key("${file.absolutePath}_${item.dateTaken}"))
                        loader.memoryCache?.remove(MemoryCache.Key("${file.absolutePath}_${item.dateTaken}_viewer_fit"))
                        loader.memoryCache?.remove(MemoryCache.Key("${file.absolutePath}_${item.dateTaken}_viewer_hi"))
                        loader.diskCache?.remove(file.absolutePath)
                    }
                } catch (_: Exception) {}

                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(if (file.exists()) file.absolutePath else item.path),
                    arrayOf(item.mimeType),
                    null
                )
            }
            success
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Batch scrub a collection of media items in-place.
     */
    suspend fun scrubItemsBatch(
        context: Context,
        items: List<MediaItem>,
        options: ScrubOptions = ScrubOptions(),
        onProgress: ((completed: Int, total: Int) -> Unit)? = null
    ): Int = withContext(Dispatchers.IO) {
        val imageItems = items.filter { it.mimeType.contains("image", ignoreCase = true) }
        var scrubbedCount = 0
        val total = imageItems.size

        for ((index, item) in imageItems.withIndex()) {
            val scrubbed = scrubItemInPlace(context, item, options)
            if (scrubbed) {
                scrubbedCount++
            }
            onProgress?.invoke(index + 1, total)
        }
        scrubbedCount
    }

    /**
     * Export a local copy of an image stripped of all GPS, camera serials, and privacy metadata.
     * Saved to Pictures/Cleaned/
     */
    suspend fun exportCleanCopy(
        context: Context,
        item: MediaItem
    ): File? = withContext(Dispatchers.IO) {
        if (item.isHidden) {
            // Guard: Never leak secret vault items to public Pictures/Cleaned
            return@withContext null
        }
        try {
            val origFile = File(item.path)
            val origName = origFile.nameWithoutExtension.ifEmpty { "photo" }
            val ext = origFile.extension.ifEmpty { "jpg" }
            val cleanFileName = "${origName}_cleaned_${System.currentTimeMillis()}.$ext"
            val mimeType = item.mimeType.ifBlank { "image/jpeg" }

            fun openSourceStream() = if (item.uri.scheme == "file" || item.uri.scheme == null) {
                val f = File(item.path)
                if (f.exists() && f.canRead()) java.io.FileInputStream(f) else context.contentResolver.openInputStream(item.uri)
            } else {
                context.contentResolver.openInputStream(item.uri)
            }

            // API 29+ Scoped Storage: stage into cache, strip EXIF, then publish via MediaStore Pictures/Cleaned/
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val tempCacheFile = File(context.cacheDir, cleanFileName)
                val wroteTemp = try {
                    openSourceStream()?.use { input ->
                        FileOutputStream(tempCacheFile).use { output ->
                            input.copyTo(output)
                        }
                    } != null && tempCacheFile.exists() && tempCacheFile.length() > 0L
                } catch (_: Exception) {
                    false
                }
                if (wroteTemp) {
                    if (mimeType.contains("image", ignoreCase = true)) {
                        stripAllMetadata(tempCacheFile)
                    }
                    val resolver = context.contentResolver
                    val cv = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, cleanFileName)
                        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Cleaned/")
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val insertedUri = try {
                        resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv)
                    } catch (_: Exception) {
                        null
                    }
                    if (insertedUri != null) {
                        var published = false
                        try {
                            val out = resolver.openOutputStream(insertedUri)
                                ?: throw java.io.IOException("Cannot open output stream for cleaned copy: $insertedUri")
                            val bytesCopied = out.use { dst ->
                                tempCacheFile.inputStream().use { inp -> inp.copyTo(dst) }
                            }
                            if (bytesCopied <= 0L) {
                                throw java.io.IOException("Cleaned copy wrote 0 bytes: $insertedUri")
                            }
                            cv.clear()
                            cv.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                            if (resolver.update(insertedUri, cv, null, null) <= 0) {
                                throw java.io.IOException("Failed to clear IS_PENDING on cleaned copy: $insertedUri")
                            }
                            published = true
                        } catch (_: Exception) {
                            try { resolver.delete(insertedUri, null, null) } catch (_: Exception) {}
                        } finally {
                            tempCacheFile.delete()
                        }
                        if (published) {
                            val resolvedPath = try {
                                resolver.query(insertedUri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                                    if (c.moveToFirst()) c.getString(0) else null
                                }
                            } catch (_: Exception) {
                                null
                            }
                            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                            return@withContext if (!resolvedPath.isNullOrBlank()) File(resolvedPath) else File(File(picturesDir, "Cleaned"), cleanFileName)
                        }
                    } else {
                        tempCacheFile.delete()
                    }
                } else {
                    tempCacheFile.delete()
                }
            }

            // Direct File fallback (API < 29 or MediaStore insert unavailable)
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val cleanedDir = File(picturesDir, "Cleaned").apply { mkdirs() }
            val targetFile = File(cleanedDir, cleanFileName)

            val inputStream = openSourceStream()
            inputStream?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null

            if (mimeType.contains("image", ignoreCase = true)) {
                stripAllMetadata(targetFile)
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(mimeType),
                null
            )

            targetFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private val EXIF_WRITABLE_MIMES = setOf("image/jpeg", "image/png", "image/webp")

    fun isExifWritableMime(mimeType: String?): Boolean {
        val normalized = mimeType?.trim()?.lowercase()?.let {
            if (it == "image/jpg") "image/jpeg" else it
        } ?: return false
        return normalized in EXIF_WRITABLE_MIMES
    }

    private fun stripAllMetadata(file: File) {
        stripMetadata(file)
    }

    private inline fun runWithBackup(file: File, block: () -> Unit): Boolean {
        if (!file.exists() || !file.canWrite() || file.length() == 0L) return false
        val backup = File(file.parentFile, "${file.name}.imava_bak")
        return try {
            file.copyTo(backup, overwrite = true)
            block()
            if (!file.exists() || file.length() == 0L) {
                backup.copyTo(file, overwrite = true)
                false
            } else {
                true
            }
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                if (backup.exists() && backup.length() > 0L) {
                    backup.copyTo(file, overwrite = true)
                }
            } catch (_: Exception) {}
            false
        } finally {
            try {
                if (backup.exists()) backup.delete()
            } catch (_: Exception) {}
        }
    }

    /**
     * In-place metadata stripping for a given image file.
     * Strips all GPS, timestamps, device serials, maker notes, and XMP payloads.
     * Rolls back from a backup copy if `ExifInterface.saveAttributes()` fails or truncates the file.
     */
    fun stripMetadata(file: File): Boolean {
        return runWithBackup(file) {
            val exif = ExifInterface(file.absolutePath)
            for (tag in SENSITIVE_TAGS) {
                exif.setAttribute(tag, null)
            }
            exif.saveAttributes()
        }
    }

    private val SANITIZABLE_VIDEO_MIMES = setOf("video/mp4", "video/quicktime", "video/3gpp", "video/m4v")
    private val ISO6709_REGEX = Regex("^([+-]\\d+(?:\\.\\d+)?)([+-]\\d+(?:\\.\\d+)?)")

    fun isVideoSanitizableMime(mimeType: String?): Boolean {
        val normalized = mimeType?.trim()?.lowercase() ?: return false
        return normalized in SANITIZABLE_VIDEO_MIMES
    }

    internal fun parseIso6709Location(raw: String?): Pair<Double, Double>? {
        val text = raw?.trim() ?: return null
        val match = ISO6709_REGEX.find(text) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    internal fun fuzzCoordinates(lat: Double, lon: Double, radiusKm: Double = 2.0): Pair<Double, Double> {
        val secureRandom = SecureRandom()
        val angle = secureRandom.nextDouble() * 2 * Math.PI
        val distance = (radiusKm * 0.7) + (secureRandom.nextDouble() * radiusKm * 0.6) // ~1.4 - 2.6 km

        val deltaLat = (distance * cos(angle)) / 111.32
        val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(0.01)
        val deltaLon = (distance * sin(angle)) / (111.32 * cosLat)

        val fuzzedLat = (lat + deltaLat).coerceIn(-89.9, 89.9)
        val fuzzedLon = (lon + deltaLon).coerceIn(-179.9, 179.9)

        val roundedLat = round(fuzzedLat * 100.0) / 100.0
        val roundedLon = round(fuzzedLon * 100.0) / 100.0
        return roundedLat to roundedLon
    }

    /**
     * Losslessly remuxes MP4/MOV/3GP video and audio tracks into [destFile] to strip container GPS,
     * device/camera atoms, and encoder metadata on [SharePrivacyMode.STRIP_ALL], or rewrites
     * coordinates with a coarse ~2 km offset on [SharePrivacyMode.FUZZ_LOCATION].
     * Returns false if the container/codec cannot be cleanly remuxed.
     */
    fun sanitizeVideo(sourceFile: File, destFile: File, privacyMode: SharePrivacyMode): Boolean {
        if (privacyMode == SharePrivacyMode.FULL_METADATA) return false
        if (!sourceFile.exists() || sourceFile.length() == 0L) return false

        val tempOut = File(destFile.parentFile, "${destFile.name}.remux_tmp")
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        var muxer: MediaMuxer? = null

        return try {
            var rotationStr: String? = null
            var rawLocation: String? = null
            try {
                retriever.setDataSource(sourceFile.absolutePath)
                rotationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                rawLocation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            } catch (_: Exception) {}

            extractor.setDataSource(sourceFile.absolutePath)
            val muxerInstance = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = muxerInstance

            val trackMap = HashMap<Int, Int>()
            var maxBufferSize = 1024 * 1024
            var formatRotation: Int? = null

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    trackMap[i] = muxerInstance.addTrack(format)
                    if (mime.startsWith("video/") && formatRotation == null && format.containsKey(MediaFormat.KEY_ROTATION)) {
                        formatRotation = format.getInteger(MediaFormat.KEY_ROTATION)
                    }
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }

            if (trackMap.isEmpty()) return false

            muxerInstance.setOrientationHint(VideoTrimmer.parseRotationDegrees(rotationStr, formatRotation))
            if (privacyMode == SharePrivacyMode.FUZZ_LOCATION) {
                parseIso6709Location(rawLocation)?.let { (lat, lon) ->
                    val (fLat, fLon) = fuzzCoordinates(lat, lon)
                    muxerInstance.setLocation(fLat.toFloat(), fLon.toFloat())
                }
            }

            muxerInstance.start()
            val buffer = ByteBuffer.allocateDirect(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                val trackIndex = extractor.sampleTrackIndex
                if (trackIndex < 0) break
                val dstTrack = trackMap[trackIndex]
                if (dstTrack != null) {
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                    bufferInfo.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    bufferInfo.offset = 0
                    muxerInstance.writeSampleData(dstTrack, buffer, bufferInfo)
                }
                extractor.advance()
            }

            muxerInstance.stop()
            muxerInstance.release()
            muxer = null

            if (!tempOut.exists() || tempOut.length() == 0L) return false
            if (destFile.exists()) destFile.delete()
            if (!tempOut.renameTo(destFile)) {
                tempOut.copyTo(destFile, overwrite = true)
            }
            destFile.exists() && destFile.length() > 0L
        } catch (e: Exception) {
            e.printStackTrace()
            false
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { retriever.release() } catch (_: Exception) {}
            if (tempOut.exists()) tempOut.delete()
        }
    }

    /**
     * Obfuscates GPS coordinates by adding a coarse random offset (~1.4–2.6 km)
     * and rounding to 2 decimal places (~1.1 km block), while obliterating micro-timestamps,
     * satellite telemetry, altitude, speed, and hardware serial numbers.
     * Retains general city/regional neighborhood for mapping while preventing physical tracking.
     */
    fun fuzzLocation(file: File, radiusKm: Double = 2.0): Boolean {
        return runWithBackup(file) {
            val exif = ExifInterface(file.absolutePath)
            val latLong = exif.latLong

            if (latLong != null && latLong.size >= 2) {
                val (roundedLat, roundedLon) = fuzzCoordinates(latLong[0], latLong[1], radiusKm)
                exif.setLatLong(roundedLat, roundedLon)
            }

            // Obliterate tracking GPS telemetry
            val trackingGpsTags = listOf(
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_GPS_TIMESTAMP,
                ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_GPS_PROCESSING_METHOD,
                ExifInterface.TAG_GPS_AREA_INFORMATION,
                ExifInterface.TAG_GPS_SPEED,
                ExifInterface.TAG_GPS_SPEED_REF,
                ExifInterface.TAG_GPS_TRACK,
                ExifInterface.TAG_GPS_TRACK_REF,
                ExifInterface.TAG_GPS_IMG_DIRECTION,
                ExifInterface.TAG_GPS_IMG_DIRECTION_REF,
                ExifInterface.TAG_GPS_DEST_LATITUDE,
                ExifInterface.TAG_GPS_DEST_LATITUDE_REF,
                ExifInterface.TAG_GPS_DEST_LONGITUDE,
                ExifInterface.TAG_GPS_DEST_LONGITUDE_REF,
                ExifInterface.TAG_GPS_DEST_BEARING,
                ExifInterface.TAG_GPS_DEST_BEARING_REF,
                ExifInterface.TAG_GPS_DEST_DISTANCE,
                ExifInterface.TAG_GPS_DEST_DISTANCE_REF,
                ExifInterface.TAG_GPS_MAP_DATUM,
                ExifInterface.TAG_GPS_DIFFERENTIAL
            )
            for (tag in trackingGpsTags) {
                exif.setAttribute(tag, null)
            }

            // Also strip hardware identifiers & unique serials
            val hardwareSerials = listOf(
                ExifInterface.TAG_BODY_SERIAL_NUMBER,
                ExifInterface.TAG_LENS_SERIAL_NUMBER,
                ExifInterface.TAG_CAMERA_OWNER_NAME,
                ExifInterface.TAG_DEVICE_SETTING_DESCRIPTION,
                ExifInterface.TAG_USER_COMMENT,
                ExifInterface.TAG_MAKER_NOTE,
                ExifInterface.TAG_IMAGE_UNIQUE_ID
            )
            for (tag in hardwareSerials) {
                exif.setAttribute(tag, null)
            }

            exif.saveAttributes()
        }
    }
}