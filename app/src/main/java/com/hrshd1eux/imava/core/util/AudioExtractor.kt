package com.hrshd1eux.imava.core.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

object AudioExtractor {

    suspend fun extractAudioFromVideo(
        context: Context,
        videoUri: Uri,
        outputDisplayName: String
    ): Uri? = withContext(Dispatchers.IO) {
        var extractor: MediaExtractor? = null
        var muxer: MediaMuxer? = null
        var tempFile: File? = null

        try {
            extractor = MediaExtractor().apply {
                setDataSource(context, videoUri, null)
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0 || audioFormat == null) {
                return@withContext null
            }

            extractor.selectTrack(audioTrackIndex)

            tempFile = File.createTempFile("extracted_audio_", ".m4a", context.cacheDir)
            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxerTrackIndex = muxer.addTrack(audioFormat)
            muxer.start()

            val maxInputSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(1024 * 64)
            } else {
                1024 * 256
            }

            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    bufferInfo.size = 0
                    break
                }
                bufferInfo.presentationTimeUs = extractor.sampleTime
                val sampleFlags = extractor.sampleFlags
                var bufferFlags = 0
                if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    bufferFlags = bufferFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                }
                if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
                    bufferFlags = bufferFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                }
                bufferInfo.flags = bufferFlags
                muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                extractor.advance()
            }

            muxer.stop()
            muxer.release()
            muxer = null

            extractor.release()
            extractor = null

            val contentValues = ContentValues().apply {
                val name = if (outputDisplayName.endsWith(".m4a", ignoreCase = true)) outputDisplayName else "$outputDisplayName.m4a"
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Imava_Audio")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }

            val targetUri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: return@withContext null

            val published = try {
                val out = context.contentResolver.openOutputStream(targetUri)
                    ?: throw java.io.IOException("Cannot open output stream for extracted audio: $targetUri")
                val copied = out.use { dst ->
                    tempFile.inputStream().use { input -> input.copyTo(dst) }
                }
                if (copied <= 0L) {
                    throw java.io.IOException("Extracted audio wrote 0 bytes: $targetUri")
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    if (context.contentResolver.update(targetUri, contentValues, null, null) <= 0) {
                        throw java.io.IOException("Failed to clear IS_PENDING on extracted audio: $targetUri")
                    }
                }
                true
            } catch (_: Exception) {
                try { context.contentResolver.delete(targetUri, null, null) } catch (_: Exception) {}
                false
            }

            if (published) targetUri else null
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            try {
                muxer?.release()
                extractor?.release()
                tempFile?.delete()
            } catch (_: Exception) {}
        }
    }
}
