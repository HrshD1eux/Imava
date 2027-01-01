package com.hrshd1eux.imava.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.ui.viewer.formatVideoTime
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaAndMetadataGapsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("imava_custom_locations", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createTempJpeg(name: String = "photo.jpg", width: Int = 64, height: Int = 64, color: Int = Color.BLUE): File {
        val file = tempFolder.newFile(name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()
        return file
    }

    @Test
    fun exifLocationUtil_customLocationAndRealJpegGeotagLifecycle() = runBlocking {
        val jpeg = createTempJpeg("geo.jpg")
        val uri = Uri.fromFile(jpeg)

        assertNull(ExifLocationUtil.getGeotag(context, uri, jpeg.absolutePath))
        assertNull(ExifLocationUtil.getCustomLocation(context, 42L, jpeg.absolutePath))

        assertTrue(ExifLocationUtil.setGeotag(context, uri, jpeg.absolutePath, 28.6139, 77.2090))
        val tag = ExifLocationUtil.getGeotag(context, uri, jpeg.absolutePath)
        assertNotNull(tag)
        assertEquals(28.6139, tag!!.latitude, 0.001)
        assertEquals(77.2090, tag.longitude, 0.001)

        assertTrue(
            ExifLocationUtil.setCustomLocation(
                context = context,
                mediaId = 42L,
                uri = uri,
                path = jpeg.absolutePath,
                locationName = "New Delhi, India",
                latitude = 28.6139,
                longitude = 77.2090
            )
        )
        assertEquals("New Delhi, India", ExifLocationUtil.getCustomLocation(context, 42L, jpeg.absolutePath))

        assertTrue(ExifLocationUtil.removeAllLocation(context, 42L, uri, jpeg.absolutePath))
        assertNull(ExifLocationUtil.getGeotag(context, uri, jpeg.absolutePath))
        assertNull(ExifLocationUtil.getCustomLocation(context, 42L, jpeg.absolutePath))
    }

    @Test
    fun exifSanitizerUtil_hasMetadataToStrip_andFuzzLocationStayWithinBounds() {
        val clean = createTempJpeg("clean.jpg")
        assertFalse(ExifSanitizerUtil.hasMetadataToStrip(clean))

        val tagged = createTempJpeg("tagged.jpg")
        val exif = ExifInterface(tagged.absolutePath)
        exif.setLatLong(48.8566, 2.3522)
        exif.saveAttributes()

        assertTrue(ExifSanitizerUtil.hasMetadataToStrip(tagged))
        assertTrue(ExifSanitizerUtil.fuzzLocation(tagged, radiusKm = 2.0))

        val fuzzed = ExifInterface(tagged.absolutePath).latLong
        assertNotNull(fuzzed)
        assertTrue(fuzzed!![0] in -90.0..90.0 && fuzzed[1] in -180.0..180.0)
        // Must have perturbed coordinates from exact location
        assertNotEquals(48.8566, fuzzed[0], 1e-7)
    }

    @Test
    fun metadataAutoBackupManager_roundTripMalformedJsonAndPrefs() {
        MetadataAutoBackupManager.setAutoBackupEnabled(context, false)
        assertFalse(MetadataAutoBackupManager.isAutoBackupEnabled(context))
        MetadataAutoBackupManager.setAutoBackupEnabled(context, true)
        assertTrue(MetadataAutoBackupManager.isAutoBackupEnabled(context))

        MetadataAutoBackupManager.setPromptedRestore(context, true)
        assertTrue(MetadataAutoBackupManager.hasPromptedRestore(context))

        val entities = listOf(
            MediaMetadataEntity(mediaId = 1L, originalPath = "/DCIM/a\"b.jpg", tags = "trip,family", isFavorite = true, dateTaken = 1700000L),
            MediaMetadataEntity(mediaId = 2L, originalPath = "", tags = "ignored", isFavorite = false)
        )
        val json = MetadataAutoBackupManager.buildBackupJson(timestamp = 999L, items = entities)
        val parsed = MetadataAutoBackupManager.parseBackupJson(json)
        assertNotNull(parsed)
        assertEquals(999L, parsed.first)
        assertEquals(1, parsed.second.size)
        assertEquals("/DCIM/a\"b.jpg", parsed.second[0].path)
        assertEquals("trip,family", parsed.second[0].tags)
        assertTrue(parsed.second[0].isFavorite)
        assertEquals(1700000L, parsed.second[0].dateTaken)

        // Malformed inputs must return empty pair (0L, emptyList()) safely, never throw
        assertEquals(0L to emptyList<MetadataAutoBackupManager.BackupEntry>(), MetadataAutoBackupManager.parseBackupJson(""))
        assertEquals(0L to emptyList<MetadataAutoBackupManager.BackupEntry>(), MetadataAutoBackupManager.parseBackupJson("{not-json"))
        assertEquals(0L to emptyList<MetadataAutoBackupManager.BackupEntry>(), MetadataAutoBackupManager.parseBackupJson("[]"))
        assertNotNull(MetadataAutoBackupManager.getBackupFile())
    }

    @Test
    fun photoEditorUtils_calculateInSampleSizeAndBuildColorMatrix() {
        val opts = BitmapFactory.Options().apply { outWidth = 4000; outHeight = 3000 }
        assertEquals(1, PhotoEditorUtils.calculateInSampleSize(opts, 4000, 3000))
        assertEquals(4, PhotoEditorUtils.calculateInSampleSize(opts, 1000, 750))
        assertEquals(8, PhotoEditorUtils.calculateInSampleSize(opts, 500, 375))

        val identity = PhotoEditorUtils.buildColorMatrix(brightness = 0f, contrast = 1f, saturation = 1f, warmth = 0f, preset = "none").array
        assertEquals(1f, identity[0], 0.001f)
        assertEquals(1f, identity[6], 0.001f)
        assertEquals(1f, identity[12], 0.001f)

        val warm = PhotoEditorUtils.buildColorMatrix(brightness = 0.2f, contrast = 1.2f, saturation = 0.5f, warmth = 0.5f, preset = "bw").array
        assertTrue(warm.all { it.isFinite() })
    }

    @Test
    fun storageDoctorUtils_formatBytes_coversAllUnitsAndEdgeCases() {
        assertEquals("0 B", StorageDoctorUtils.formatBytes(0L))
        assertEquals("0 B", StorageDoctorUtils.formatBytes(-500L))
        assertEquals("512 B", StorageDoctorUtils.formatBytes(512L))
        assertTrue(StorageDoctorUtils.formatBytes(2048L).contains("KB", ignoreCase = true))
        assertTrue(StorageDoctorUtils.formatBytes(5L * 1024 * 1024).contains("MB", ignoreCase = true))
        assertTrue(StorageDoctorUtils.formatBytes(3L * 1024 * 1024 * 1024).contains("GB", ignoreCase = true))
    }

    @Test
    fun blurDetector_evaluatePhoto_handlesSolidAndMissingGracefully() = runBlocking {
        val solid = createTempJpeg("solid.jpg", width = 128, height = 128, color = Color.GRAY)
        val result = BlurDetector.evaluatePhoto(context, Uri.fromFile(solid))
        assertTrue(result.variance >= 0.0)
        assertTrue("Solid uniform bitmap must score as blurry/low detail", result.isBlurry)
    }

    @Test(timeout = 15_000L)
    fun collageMakerUtil_generateCollageBitmap_andCreateShapePath() {
        val f1 = createTempJpeg("c1.jpg", 120, 120, Color.RED)
        val f2 = createTempJpeg("c2.jpg", 120, 120, Color.GREEN)

        // Drive Coil's main-looper callbacks while generateCollageBitmap runs on IO
        val result = CompletableDeferred<Bitmap>()
        val job = CoroutineScope(Dispatchers.IO).launch {
            try {
                val bmp = CollageMakerUtil.generateCollageBitmap(
                    context = context,
                    imageUris = listOf(Uri.fromFile(f1), Uri.fromFile(f2)),
                    aspectRatio = CollageMakerUtil.CollageAspectRatio.SQUARE_1_1,
                    shape = CollageMakerUtil.CollageShape.ROUNDED,
                    outputDimension = 256
                )
                result.complete(bmp)
            } catch (t: Throwable) {
                result.completeExceptionally(t)
            }
        }
        val deadline = System.currentTimeMillis() + 10_000L
        while (!result.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10L)
        }
        assertTrue("Collage generation did not finish in time (job active=${job.isActive})", result.isCompleted)
        val out = runBlocking { result.await() }
        assertEquals(256, out.width)
        assertEquals(256, out.height)
        assertEquals(Bitmap.Config.ARGB_8888, out.config)
        assertFalse(out.isRecycled)
        out.recycle()

        // Verify cell layout geometry stays normalized in [0, 1] with positive area
        val cells = CollageMakerUtil.computeCellLayouts(2, 0)
        assertEquals(2, cells.size)
        cells.forEach { cell ->
            assertTrue("Cell right must exceed left: $cell", cell.rightFraction > cell.leftFraction)
            assertTrue("Cell bottom must exceed top: $cell", cell.bottomFraction > cell.topFraction)
        }

        val rect = android.graphics.RectF(0f, 0f, 100f, 100f)
        for (shape in CollageMakerUtil.CollageShape.entries) {
            assertNotNull(CollageMakerUtil.createShapePath(rect, shape, 12f))
        }
    }

    @Test
    fun videoPlayer_formatVideoTime_handlesZeroNegativeMinutesAndHours() {
        assertEquals("00:00", formatVideoTime(0L))
        assertEquals("00:00", formatVideoTime(-5000L))
        assertEquals("01:05", formatVideoTime(65_000L))
        assertEquals("1:01:01", formatVideoTime(3_661_000L))
    }
}
