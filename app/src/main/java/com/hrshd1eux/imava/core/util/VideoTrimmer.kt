package com.hrshd1eux.imava.core.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

object VideoTrimmer {

    private const val DEFAULT_BUFFER_SIZE = 1024 * 1024 // 1 MB minimum buffer

    internal fun computeRebasedPtsUs(sampleTimeUs: Long, anchorTimeUs: Long): Long {
        return (sampleTimeUs - anchorTimeUs).coerceAtLeast(0L)
    }

    internal fun parseRotationDegrees(metadataRotation: String?, formatRotation: Int?): Int {
        val parsed = metadataRotation?.trim()?.toIntOrNull() ?: formatRotation ?: 0
        val normalized = ((parsed % 360) + 360) % 360
        return if (normalized in setOf(0, 90, 180, 270)) normalized else 0
    }

    suspend fun trimVideo(
        context: Context,
        inputUri: Uri,
        startMs: Long,
        endMs: Long
    ): Uri? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        var muxer: MediaMuxer? = null
        val tempOutputFile = File(context.cacheDir, "trim_${System.currentTimeMillis()}.mp4")
        var pfd: android.os.ParcelFileDescriptor? = null

        try {
            pfd = context.contentResolver.openFileDescriptor(inputUri, "r") ?: return@withContext null
            extractor.setDataSource(pfd.fileDescriptor)

            var rotationStr: String? = null
            try {
                retriever.setDataSource(pfd.fileDescriptor)
                rotationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            } catch (_: Exception) {}

            val trackCount = extractor.trackCount
            val muxerInstance = MediaMuxer(tempOutputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = muxerInstance

            val trackIndexMap = HashMap<Int, Int>()
            var videoTrackIndex = -1
            var audioTrackIndex = -1
            var maxBufferSize = DEFAULT_BUFFER_SIZE
            var formatRotation: Int? = null

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstIndex = muxerInstance.addTrack(format)
                    trackIndexMap[i] = dstIndex
                    if (mime.startsWith("video/") && videoTrackIndex == -1) {
                        videoTrackIndex = i
                        if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                            formatRotation = format.getInteger(MediaFormat.KEY_ROTATION)
                        }
                    } else if (mime.startsWith("audio/") && audioTrackIndex == -1) {
                        audioTrackIndex = i
                    }
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }

            if (trackIndexMap.isEmpty()) {
                return@withContext null
            }

            muxerInstance.setOrientationHint(parseRotationDegrees(rotationStr, formatRotation))
            muxerInstance.start()

            val startUs = startMs.coerceAtLeast(0L) * 1000L
            val endUs = maxOf(endMs * 1000L, startUs + 100_000L)

            // Seek to the keyframe at or immediately before startUs so frame 0 has a valid I-frame reference
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val buffer = ByteBuffer.allocateDirect(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            var anchorTimeUs: Long? = null
            var videoPastEnd = (videoTrackIndex == -1)
            var audioPastEnd = (audioTrackIndex == -1)

            while (true) {
                val trackIndex = extractor.sampleTrackIndex
                if (trackIndex < 0) break

                val dstTrackIndex = trackIndexMap[trackIndex]
                if (dstTrackIndex != null) {
                    val sampleTimeUs = extractor.sampleTime
                    if (sampleTimeUs < 0L) break

                    val sampleFlags = extractor.sampleFlags
                    if (anchorTimeUs == null) {
                        // Do not drop the preceding keyframe when startUs sits between keyframes;
                        // anchor output PTS at the keyframe itself so initial seconds are never blank.
                        val isVideoKeyframe = (videoTrackIndex == -1) ||
                            (trackIndex == videoTrackIndex && (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0)
                        if (!isVideoKeyframe) {
                            extractor.advance()
                            continue
                        }
                        anchorTimeUs = sampleTimeUs
                    }

                    val baseUs = anchorTimeUs
                    if (sampleTimeUs > endUs) {
                        if (trackIndex == videoTrackIndex) videoPastEnd = true
                        if (trackIndex == audioTrackIndex) audioPastEnd = true
                        if (videoPastEnd && audioPastEnd) break
                        extractor.advance()
                        continue
                    }

                    if (sampleTimeUs >= baseUs) {
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) break
                        bufferInfo.size = size
                        bufferInfo.presentationTimeUs = computeRebasedPtsUs(sampleTimeUs, baseUs)
                        bufferInfo.flags = if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        bufferInfo.offset = 0
                        muxerInstance.writeSampleData(dstTrackIndex, buffer, bufferInfo)
                    }
                }
                extractor.advance()
            }

            if (anchorTimeUs == null) {
                return@withContext null
            }

            muxerInstance.stop()
            muxerInstance.release()
            muxer = null

            val finalUri = saveVideoToMediaStore(context, tempOutputFile)
            tempOutputFile.delete()
            return@withContext finalUri
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        } finally {
            try { muxer?.stop() } catch (_: Exception) {}
            try { muxer?.release() } catch (_: Exception) {}
            try { extractor.release() } catch (_: Exception) {}
            try { retriever.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
            if (tempOutputFile.exists()) tempOutputFile.delete()
        }
    }

    suspend fun convertVideoToGif(
        context: Context,
        inputUri: Uri,
        startMs: Long,
        endMs: Long,
        fps: Int = 10,
        targetWidth: Int = 360
    ): Uri? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val tempGifFile = File(context.cacheDir, "gif_${System.currentTimeMillis()}.gif")
        var pfd: android.os.ParcelFileDescriptor? = null

        try {
            pfd = context.contentResolver.openFileDescriptor(inputUri, "r") ?: return@withContext null
            retriever.setDataSource(pfd.fileDescriptor)

            val durationMs = (endMs - startMs).coerceAtLeast(100L)
            val safeFps = fps.coerceIn(1, 24)
            val frameIntervalMs = (1000L / safeFps).coerceAtLeast(40L)
            val frameCount = (durationMs / frameIntervalMs).toInt().coerceIn(2, 100)

            var addedFrames = 0
            FileOutputStream(tempGifFile).use { output ->
                val encoder = GifEncoder().apply {
                    setDelay(frameIntervalMs.toInt())
                    setRepeat(0)
                }
                if (!encoder.start(output)) {
                    return@withContext null
                }

                for (i in 0 until frameCount) {
                    val timeUs = (startMs.coerceAtLeast(0L) + (i * frameIntervalMs)) * 1000L
                    val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                            ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } ?: continue

                    val scaled = if (frame.width > targetWidth && frame.width > 0) {
                        val ratio = targetWidth.toFloat() / frame.width.toFloat()
                        val targetHeight = (frame.height * ratio).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(frame, targetWidth, targetHeight, true)
                    } else {
                        frame
                    }

                    if (encoder.addFrame(scaled)) {
                        addedFrames++
                    }
                    if (scaled !== frame) {
                        scaled.recycle()
                    }
                    frame.recycle()
                }

                if (addedFrames == 0 || !encoder.finish()) {
                    return@withContext null
                }
            }

            if (!tempGifFile.exists() || tempGifFile.length() == 0L) {
                return@withContext null
            }

            val finalUri = saveGifToMediaStore(context, tempGifFile)
            tempGifFile.delete()
            return@withContext finalUri
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        } finally {
            try { retriever.release() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
            if (tempGifFile.exists()) tempGifFile.delete()
        }
    }

    private fun saveVideoToMediaStore(context: Context, file: File): Uri? {
        val fileName = "Trimmed_${System.currentTimeMillis()}.mp4"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/Trimmed")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: throw java.io.IOException("Cannot open output stream for trimmed video: $uri")
                    val copied = out.use { dst ->
                        file.inputStream().use { it.copyTo(dst) }
                    }
                    if (copied <= 0L) {
                        throw java.io.IOException("Trimmed video wrote 0 bytes: $uri")
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    if (context.contentResolver.update(uri, values, null, null) <= 0) {
                        throw java.io.IOException("Failed to clear IS_PENDING on trimmed video: $uri")
                    }
                } catch (e: Exception) {
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                    throw e
                }
            }
            uri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Trimmed").apply { mkdirs() }
            val target = File(dir, fileName)
            file.copyTo(target, overwrite = true)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }
    }

    private fun saveGifToMediaStore(context: Context, file: File): Uri? {
        val fileName = "GIF_${System.currentTimeMillis()}.gif"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/gif")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GIFs")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: throw java.io.IOException("Cannot open output stream for trimmed GIF: $uri")
                    val copied = out.use { dst ->
                        file.inputStream().use { it.copyTo(dst) }
                    }
                    if (copied <= 0L) {
                        throw java.io.IOException("Trimmed GIF wrote 0 bytes: $uri")
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    if (context.contentResolver.update(uri, values, null, null) <= 0) {
                        throw java.io.IOException("Failed to clear IS_PENDING on trimmed GIF: $uri")
                    }
                } catch (e: Exception) {
                    try { context.contentResolver.delete(uri, null, null) } catch (_: Exception) {}
                    throw e
                }
            }
            uri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "GIFs").apply { mkdirs() }
            val target = File(dir, fileName)
            file.copyTo(target, overwrite = true)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }
    }
}
