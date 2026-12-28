package com.hrshd1eux.imava.fixes

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hrshd1eux.imava.core.util.ExifSanitizerUtil
import com.hrshd1eux.imava.core.util.SharePrivacyMode
import com.hrshd1eux.imava.core.util.SharingUtils
import com.hrshd1eux.imava.core.util.VaultBackupManager
import com.hrshd1eux.imava.core.util.VaultCacheManager
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.core.util.VideoTrimmer
import com.hrshd1eux.imava.data.database.GalleryDatabase
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.repository.MediaRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.KeyStore

@RunWith(AndroidJUnit4::class)
class GitLabFixesIntegrationTest {

    private lateinit var context: Context
    private val tempFilesToDelete = mutableListOf<File>()
    private val mediaStoreUrisToDelete = mutableListOf<Uri>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        VaultCrypto.testSecretKey = null
    }

    @After
    fun tearDown() {
        tempFilesToDelete.forEach { runCatching { it.deleteRecursively() } }
        mediaStoreUrisToDelete.forEach { uri ->
            runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }

    private fun createTestJpegWithSensitiveExif(): File {
        val file = File(context.cacheDir, "test_exif_${System.currentTimeMillis()}.jpg").also {
            tempFilesToDelete.add(it)
        }
        val bmp = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(33, 150, 243))
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        bmp.recycle()

        val exif = ExifInterface(file.absolutePath)
        exif.setLatLong(37.4219, -122.0840)
        exif.setAttribute(ExifInterface.TAG_MAKE, "Google")
        exif.setAttribute(ExifInterface.TAG_MODEL, "Pixel 6 Pro")
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:25 14:00:00")
        exif.saveAttributes()
        return file
    }

    private fun createSyntheticPortraitMp4(): File {
        val outFile = File(context.cacheDir, "synthetic_portrait_${System.currentTimeMillis()}.mp4").also {
            tempFilesToDelete.add(it)
        }
        val width = 320
        val height = 240
        val fps = 15
        val totalFrames = 45 // ~3.0 seconds with keyframes every 1s

        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 600_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer.setOrientationHint(90)
        muxer.setLocation(37.4219f, -122.0840f)

        var muxerTrackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()
        val colors = intArrayOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN)
        val paint = Paint().apply { color = Color.WHITE; textSize = 36f }

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val idx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!endOfStream) break
                } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    muxerTrackIndex = muxer.addTrack(encoder.outputFormat)
                    muxer.start()
                    muxerStarted = true
                } else if (idx >= 0) {
                    val encodedData = encoder.getOutputBuffer(idx)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0
                    }
                    if (bufferInfo.size > 0 && muxerStarted && encodedData != null) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(muxerTrackIndex, encodedData, bufferInfo)
                    }
                    encoder.releaseOutputBuffer(idx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }

        try {
            for (frameIdx in 0 until totalFrames) {
                val canvas: Canvas = inputSurface.lockCanvas(null)
                try {
                    canvas.drawColor(colors[(frameIdx / 8) % colors.size])
                    canvas.drawCircle(40f + (frameIdx * 5f), 120f, 24f, paint)
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }
                Thread.sleep(50L) // Advance wall-clock presentation spacing across ~2.25s
                drainEncoder(endOfStream = false)
            }
            drainEncoder(endOfStream = true)
        } finally {
            try { encoder.stop() } catch (_: Exception) {}
            try { encoder.release() } catch (_: Exception) {}
            try { inputSurface.release() } catch (_: Exception) {}
            try { if (muxerStarted) muxer.stop() } catch (_: Exception) {}
            try { muxer.release() } catch (_: Exception) {}
        }

        assertTrue("Synthetic MP4 must exist and be non-empty", outFile.exists() && outFile.length() > 1024L)
        return outFile
    }

    @Test
    fun mrIssue2_vaultBackup_exportsAndRestoresAcrossSimulatedKeystoreReset(): Unit = runBlocking {
        val testMediaId = 987654321L
        val db = GalleryDatabase.getInstance(context)
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_$testMediaId")
        val metaFile = File(vaultDir, "vault_${testMediaId}.meta")

        val jpegOut = ByteArrayOutputStream()
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, jpegOut)
        bmp.recycle()
        val originalJpeg = jpegOut.toByteArray()

        try {
            // Encrypt into vault using Device Key #1 (real AndroidKeyStore)
            FileOutputStream(vaultFile).use { out ->
                VaultCrypto.encrypt(ByteArrayInputStream(originalJpeg), out)
            }
            val entity = MediaMetadataEntity(
                mediaId = testMediaId,
                isFavorite = true,
                isHidden = true,
                originalPath = "/storage/emulated/0/DCIM/Camera/vault_secret.jpg",
                vaultPath = vaultFile.absolutePath,
                mimeType = "image/jpeg",
                dateTaken = 1700000000000L,
                size = originalJpeg.size.toLong(),
                width = 64,
                height = 64,
                tags = "gitlab,proof"
            )
            db.metadataDao().insertOrUpdate(entity)

            val backupStream = ByteArrayOutputStream()
            val exportResult = VaultBackupManager.exportVaultBackup(
                context = context,
                database = db,
                targetOutputStream = backupStream,
                passphrase = "StrongCrossDevicePass!99".toCharArray()
            )
            assertTrue("Export failed: ${exportResult.message}", exportResult.success)
            val backupBytes = backupStream.toByteArray()
            assertEquals("IMAVABK2", String(backupBytes.copyOfRange(0, 8), Charsets.UTF_8))

            // Simulate uninstall / new device: delete vault files, DB entry, AND AndroidKeyStore master key!
            vaultFile.delete()
            metaFile.delete()
            db.metadataDao().deleteByMediaId(testMediaId)
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias("GalleryVaultMasterKey")) {
                ks.deleteEntry("GalleryVaultMasterKey")
            }

            // Restore on "new device" (regenerates brand-new KeyStore key)
            val restoreResult = VaultBackupManager.restoreVaultBackup(
                context = context,
                database = db,
                inputStream = ByteArrayInputStream(backupBytes),
                passphrase = "StrongCrossDevicePass!99".toCharArray()
            )
            assertTrue("Cross-device restore failed: ${restoreResult.message}", restoreResult.success)
            assertTrue("Restored vault item missing", restoreResult.itemsCount >= 1)

            val restoredEntity = db.metadataDao().getMetadataForMedia(testMediaId)
            assertNotNull("Restored DB entity missing", restoredEntity)
            val restoredFile = File(restoredEntity!!.vaultPath)
            assertTrue("Restored encrypted file missing", restoredFile.exists())

            val decryptedOut = ByteArrayOutputStream()
            restoredFile.inputStream().use { input -> VaultCrypto.decrypt(input, decryptedOut) }
            val recoveredJpeg = decryptedOut.toByteArray()
            assertArrayEquals("Recovered bytes differ from original!", originalJpeg, recoveredJpeg)
            val decodedBitmap = BitmapFactory.decodeByteArray(recoveredJpeg, 0, recoveredJpeg.size)
            assertNotNull("Recovered JPEG failed Bitmap decode", decodedBitmap)
            decodedBitmap.recycle()
        } finally {
            vaultFile.delete()
            metaFile.delete()
            runBlocking { db.metadataDao().deleteByMediaId(testMediaId) }
        }
    }

    @Test
    fun mrIssue3_sharingUtils_stripAllAndFuzzSurviveOnStopLock_andSanitizeExif(): Unit = runBlocking {
        val jpeg = createTestJpegWithSensitiveExif()
        val photoItem = MediaItem.Photo(
            id = 777L,
            uri = Uri.fromFile(jpeg),
            path = jpeg.absolutePath,
            mimeType = "image/jpeg",
            dateTaken = 1700000000000L,
            size = jpeg.length(),
            width = 120,
            height = 90
        )

        var capturedIntent: Intent? = null
        val interceptingContext = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent?) {
                capturedIntent = intent
            }
        }

        // 1. Default STRIP_ALL
        SharingUtils.shareMedia(interceptingContext, listOf(photoItem), SharePrivacyMode.STRIP_ALL)
        assertNotNull("Chooser intent was not launched", capturedIntent)

        // Simulate ON_STOP -> VaultCacheManager.clearCache(context) immediately after Messages opens!
        VaultCacheManager.clearCache(context)

        val targetSendIntent = capturedIntent?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        val sharedUri = targetSendIntent?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull("Shared FileProvider URI missing", sharedUri)

        val strippedCopy = File(context.cacheDir, "verify_stripped_${System.currentTimeMillis()}.jpg").also {
            tempFilesToDelete.add(it)
        }
        context.contentResolver.openInputStream(sharedUri!!)?.use { input ->
            FileOutputStream(strippedCopy).use { out -> input.copyTo(out) }
        } ?: throw AssertionError("shared_images file was deleted before receiving app could open URI!")

        assertTrue("Shared copy is 0-byte!", strippedCopy.length() > 100L)
        val strippedExif = ExifInterface(strippedCopy.absolutePath)
        assertNull("GPS coordinates leaked after STRIP_ALL", strippedExif.latLong)
        assertNull("Camera Make leaked after STRIP_ALL", strippedExif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull("Camera Model leaked after STRIP_ALL", strippedExif.getAttribute(ExifInterface.TAG_MODEL))

        // 2. FUZZ_LOCATION also survives VaultCacheManager.clearCache() and offsets GPS
        capturedIntent = null
        SharingUtils.shareMedia(interceptingContext, listOf(photoItem), SharePrivacyMode.FUZZ_LOCATION)
        VaultCacheManager.clearCache(context)
        val fuzzedUri = capturedIntent?.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            ?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        val fuzzedCopy = File(context.cacheDir, "verify_fuzzed_${System.currentTimeMillis()}.jpg").also {
            tempFilesToDelete.add(it)
        }
        context.contentResolver.openInputStream(fuzzedUri)!!.use { input ->
            FileOutputStream(fuzzedCopy).use { out -> input.copyTo(out) }
        }
        val fuzzedExif = ExifInterface(fuzzedCopy.absolutePath)
        val fuzzedCoords = fuzzedExif.latLong
        assertNotNull("Fuzz GPS removed coordinates entirely", fuzzedCoords)
        assertFalse("Fuzz GPS did not offset latitude", kotlin.math.abs(fuzzedCoords!![0] - 37.4219) < 0.001)
        Unit
    }

    @Test
    fun mrIssue4_5_6_videoMetadataStrip_makeGif_andPortraitTrim_workEndToEnd(): Unit = runBlocking {
        val portraitVideo = createSyntheticPortraitMp4()
        val videoUri = Uri.fromFile(portraitVideo)

        // Verify source metadata before fixes
        val srcRet = MediaMetadataRetriever()
        srcRet.setDataSource(portraitVideo.absolutePath)
        assertEquals("90", srcRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
        assertNotNull(srcRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        srcRet.release()

        // --- Issue #4: Strip & Fuzz Video Metadata ---
        val strippedMp4 = File(context.cacheDir, "out_stripped_${System.currentTimeMillis()}.mp4").also { tempFilesToDelete.add(it) }
        assertTrue(ExifSanitizerUtil.sanitizeVideo(portraitVideo, strippedMp4, SharePrivacyMode.STRIP_ALL))
        val stripRet = MediaMetadataRetriever()
        stripRet.setDataSource(strippedMp4.absolutePath)
        assertEquals("90", stripRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
        assertNull("STRIP_ALL video must strip GPS location atom", stripRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        stripRet.release()

        val fuzzedMp4 = File(context.cacheDir, "out_fuzzed_${System.currentTimeMillis()}.mp4").also { tempFilesToDelete.add(it) }
        assertTrue(ExifSanitizerUtil.sanitizeVideo(portraitVideo, fuzzedMp4, SharePrivacyMode.FUZZ_LOCATION))
        val fuzzRet = MediaMetadataRetriever()
        fuzzRet.setDataSource(fuzzedMp4.absolutePath)
        assertEquals("90", fuzzRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
        val fuzzedLoc = ExifSanitizerUtil.parseIso6709Location(fuzzRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION))
        fuzzRet.release()
        assertNotNull("FUZZ_LOCATION video should retain coarse location", fuzzedLoc)
        assertFalse("FUZZ_LOCATION video did not offset coordinates", kotlin.math.abs(fuzzedLoc!!.first - 37.4219) < 0.001)

        // --- Issue #5: Make GIF produces compact valid AnimatedImageDrawable GIF ---
        val gifUri = VideoTrimmer.convertVideoToGif(context, videoUri, startMs = 0L, endMs = 1500L, fps = 8, targetWidth = 240)
        assertNotNull("convertVideoToGif returned null", gifUri)
        mediaStoreUrisToDelete.add(gifUri!!)

        val gifBytes = context.contentResolver.openInputStream(gifUri)!!.use { it.readBytes() }
        assertEquals("GIF89a", String(gifBytes.copyOfRange(0, 6), Charsets.US_ASCII))
        assertEquals(0x3B.toByte(), gifBytes.last())
        assertTrue("GIF file unexpectedly huge: ${gifBytes.size}", gifBytes.size < 1_000_000)

        val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.contentResolver, gifUri))
        assertTrue("Decoded GIF should be AnimatedImageDrawable", drawable is AnimatedImageDrawable)
        assertTrue(drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)

        // --- Issue #6: Trim Video preserves 90° portrait rotation AND initial frames from t=0 ---
        val trimmedUri = VideoTrimmer.trimVideo(context, videoUri, startMs = 400L, endMs = 1900L)
        assertNotNull("trimVideo returned null", trimmedUri)
        mediaStoreUrisToDelete.add(trimmedUri!!)

        val trimRet = MediaMetadataRetriever()
        val pfd = context.contentResolver.openFileDescriptor(trimmedUri, "r")!!
        try {
            trimRet.setDataSource(pfd.fileDescriptor)
            assertEquals("90", trimRet.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION))
            val frameAtZero = trimRet.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST)
            val frameAt100ms = trimRet.getFrameAtTime(100_000L, MediaMetadataRetriever.OPTION_CLOSEST)
            assertNotNull("Trimmed video frame at t=0ms failed to decode (missing keyframe)", frameAtZero)
            assertNotNull("Trimmed video frame at t=100ms failed to decode", frameAt100ms)
            frameAtZero?.recycle()
            frameAt100ms?.recycle()
        } finally {
            trimRet.release()
            pfd.close()
        }
        Unit
    }

    @Test
    fun moveToCreatedAlbum_scopedStorageAndRecovery_workEndToEnd(): Unit = runBlocking {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            listOf(
                "pm grant ${context.packageName} android.permission.READ_MEDIA_IMAGES",
                "pm grant ${context.packageName} android.permission.READ_MEDIA_VIDEO"
            ).forEach { cmd ->
                automation.executeShellCommand(cmd)?.close()
            }
        }

        val ts = System.currentTimeMillis()
        val srcFolderName = "ImavaTestSrc_$ts"
        val dstFolderName = "ImavaTestDst_$ts"
        val srcJpeg = createTestJpegWithSensitiveExif()
        val resolver = context.contentResolver

        val insertValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "family_move.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/$srcFolderName/")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val srcUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, insertValues)
        assertNotNull("Failed to seed source MediaStore image", srcUri)
        mediaStoreUrisToDelete.add(srcUri!!)

        srcJpeg.inputStream().use { input ->
            resolver.openOutputStream(srcUri)!!.use { output ->
                input.copyTo(output)
            }
        }
        resolver.update(srcUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)

        var srcPath = ""
        var srcBucketId = 0L
        resolver.query(
            srcUri,
            arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.BUCKET_ID),
            null,
            null,
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                val dataIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                val bIdx = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                if (dataIdx >= 0) srcPath = c.getString(dataIdx) ?: ""
                if (bIdx >= 0) srcBucketId = c.getLong(bIdx)
            }
        }
        assertTrue("Expected non-empty source path", srcPath.isNotBlank())
        val srcId = ContentUris.parseId(srcUri)

        val db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java).build()
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val srcDir = File(picturesDir, srcFolderName).also { tempFilesToDelete.add(it) }
        val dstDir = File(picturesDir, dstFolderName).also { tempFilesToDelete.add(it) }
        dstDir.mkdirs()

        try {
            val dataSource = MediaStoreDataSource(context, db.discoveredMediaDao(), db.scannedDirectoryDao())
            val repo = MediaRepositoryImpl(context, dataSource, db.metadataDao(), db.ocrDao())

            db.metadataDao().insertOrUpdate(
                MediaMetadataEntity(
                    mediaId = srcId,
                    isFavorite = true,
                    tags = "family",
                    originalPath = srcPath,
                    bucketId = srcBucketId,
                    bucketName = srcFolderName
                )
            )

            val srcItem = MediaItem.Photo(
                id = srcId,
                uri = srcUri,
                path = srcPath,
                mimeType = "image/jpeg",
                dateTaken = ts,
                size = srcJpeg.length(),
                width = 120,
                height = 90,
                isFavorite = true,
                tags = listOf("family"),
                bucketId = srcBucketId,
                bucketName = srcFolderName
            )

            val moveRes = repo.moveOrCopyMedia(context, listOf(srcItem), dstDir, isCopy = false).getOrNull()
            assertNotNull(moveRes)
            assertEquals(1, moveRes!!.successCount)
            assertTrue("Expected no leftover failedDeleteItems for owned move", moveRes.failedDeleteItems.isEmpty())
            assertTrue("No vaultless isHidden=true tombstone may exist", db.metadataDao().getHiddenMetadata().isEmpty())

            val dstBucketId = dstDir.canonicalPath.lowercase(java.util.Locale.ROOT).hashCode().toLong()
            val pagedInDest = repo.loadMediaPaged(limit = 50, offset = 0, bucketId = dstBucketId)
            assertEquals("Moved photo must appear in destination album", 1, pagedInDest.size)
            val movedItem = pagedInDest.first()
            mediaStoreUrisToDelete.add(movedItem.uri)

            assertTrue("Moved photo must retain favorite flag", movedItem.isFavorite)
            assertTrue("Moved photo must retain tags", movedItem.tags.contains("family"))
            assertFalse("Source file should be gone after move", File(srcPath).exists())
            assertTrue("Destination file must exist with non-zero bytes", File(movedItem.path).let { it.exists() && it.length() > 0L })

            val decoded = resolver.openInputStream(movedItem.uri)?.use { BitmapFactory.decodeStream(it) }
            assertNotNull("Moved URI must decode cleanly", decoded)
            decoded?.recycle()

            val buckets = repo.getBuckets()
            val dstBucket = buckets.firstOrNull { it.name == dstFolderName }
            assertNotNull("Destination album must exist in getBuckets()", dstBucket)
            assertTrue("Destination album count must be >= 1", dstBucket!!.count >= 1)

            // Verify startup recovery unhides any surviving vaultless hidden tombstone
            db.metadataDao().insertOrUpdate(
                MediaMetadataEntity(
                    mediaId = movedItem.id,
                    isHidden = true,
                    vaultPath = "",
                    originalPath = movedItem.path,
                    bucketId = movedItem.bucketId,
                    bucketName = movedItem.bucketName
                )
            )
            repo.invalidateHiddenTrashedCache()
            assertEquals(0, repo.loadMediaPaged(limit = 50, offset = 0, bucketId = dstBucketId).size)

            val recovered = repo.recoverLostMovedMedia()
            assertTrue("recoverLostMovedMedia must unhide ghost row", recovered >= 1)
            assertTrue(db.metadataDao().getHiddenMetadata().isEmpty())
            val restoredInDest = repo.loadMediaPaged(limit = 50, offset = 0, bucketId = dstBucketId)
            assertEquals("Recovered photo must reappear in destination album", 1, restoredInDest.size)
        } finally {
            db.close()
            srcDir.deleteRecursively()
        }
        Unit
    }

    @Test
    fun moveToCreatedAlbum_withAllFilesAccessFuseRename_neverDeletesTarget(): Unit = runBlocking {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            listOf(
                "pm grant ${context.packageName} android.permission.READ_MEDIA_IMAGES",
                "pm grant ${context.packageName} android.permission.READ_MEDIA_VIDEO"
            ).forEach { cmd -> automation.executeShellCommand(cmd)?.close() }
        }

        val ts = System.currentTimeMillis() + 1L
        val srcFolderName = "ImavaFuseSrc_$ts"
        val dstFolderName = "ImavaFuseDst_$ts"
        val srcJpeg = createTestJpegWithSensitiveExif()
        val resolver = context.contentResolver
        val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val srcDir = File(picturesDir, srcFolderName).also { tempFilesToDelete.add(it) }
        val dstDir = File(picturesDir, dstFolderName).also { tempFilesToDelete.add(it) }
        srcDir.mkdirs()
        dstDir.mkdirs()

        val db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java).build()
        try {
            val insertValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "fuse_move.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/$srcFolderName/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val srcUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, insertValues)
            assertNotNull(srcUri)
            mediaStoreUrisToDelete.add(srcUri!!)
            srcJpeg.inputStream().use { input -> resolver.openOutputStream(srcUri)!!.use { out -> input.copyTo(out) } }
            resolver.update(srcUri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)

            var srcPath = ""
            var srcBucketId = 0L
            resolver.query(srcUri, arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.BUCKET_ID), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val dIdx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    val bIdx = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                    if (dIdx >= 0) srcPath = c.getString(dIdx) ?: ""
                    if (bIdx >= 0) srcBucketId = c.getLong(bIdx)
                }
            }
            val srcId = ContentUris.parseId(srcUri)
            val dataSource = MediaStoreDataSource(context, db.discoveredMediaDao(), db.scannedDirectoryDao())
            val repo = MediaRepositoryImpl(context, dataSource, db.metadataDao(), db.ocrDao()).apply {
                overrideAllFilesAccessForTesting = true
            }

            db.metadataDao().insertOrUpdate(
                MediaMetadataEntity(
                    mediaId = srcId,
                    isFavorite = true,
                    tags = "fuse_ok",
                    originalPath = srcPath,
                    bucketId = srcBucketId,
                    bucketName = srcFolderName
                )
            )
            val srcItem = MediaItem.Photo(
                id = srcId,
                uri = srcUri,
                path = srcPath,
                mimeType = "image/jpeg",
                dateTaken = ts,
                size = srcJpeg.length(),
                width = 120,
                height = 90,
                isFavorite = true,
                tags = listOf("fuse_ok"),
                bucketId = srcBucketId,
                bucketName = srcFolderName
            )

            val moveRes = repo.moveOrCopyMedia(context, listOf(srcItem), dstDir, isCopy = false).getOrNull()
            assertNotNull(moveRes)
            assertEquals(1, moveRes!!.successCount)
            assertTrue(db.metadataDao().getHiddenMetadata().isEmpty())

            val expectedDstFile = File(dstDir, "fuse_move.jpg")
            assertTrue("Moved FUSE file MUST still exist on disk", expectedDstFile.exists() && expectedDstFile.length() > 0L)
            assertFalse("Old path must no longer exist", File(srcPath).exists())

            val dstBucketId = dstDir.canonicalPath.lowercase(java.util.Locale.ROOT).hashCode().toLong()
            val pagedInDest = repo.loadMediaPaged(limit = 50, offset = 0, bucketId = dstBucketId)
            assertEquals("FUSE-renamed photo must appear in destination album", 1, pagedInDest.size)
            val movedItem = pagedInDest.first()
            mediaStoreUrisToDelete.add(movedItem.uri)
            assertTrue("Moved item must retain favorite flag", movedItem.isFavorite)
            assertTrue("Moved item must retain tag", movedItem.tags.contains("fuse_ok"))
        } finally {
            db.close()
            srcDir.deleteRecursively()
        }
        Unit
    }
}
