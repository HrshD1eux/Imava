package com.hrshd1eux.imava.core.util

import android.app.Activity
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.ocr.OcrModelManager
import com.hrshd1eux.imava.core.ocr.TesseractOcrEngine
import com.hrshd1eux.imava.data.model.MediaItem
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeviceUtilitiesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var context: Context

    @OptIn(ExperimentalCoroutinesApi::class)
    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun tearDown() {
        unmockkAll()
        Dispatchers.resetMain()
    }

    @Test
    fun biometricAuthHelper_nonFragmentActivity_returnsErrorWithoutCrashing() {
        var errorMsg: String? = null
        var succeeded = false
        val wrappedAppCtx = ContextWrapper(context)

        BiometricAuthHelper.authenticate(
            activity = wrappedAppCtx,
            onSuccess = { succeeded = true },
            onError = { errorMsg = it }
        )

        assertFalse(succeeded)
        assertNotNull(errorMsg)
        assertTrue(errorMsg!!.isNotBlank())
    }

    @Test
    fun biometricAuthHelper_canAuthenticate_fallsBackToKeyguardWhenBiometricManagerThrows() {
        mockkStatic(BiometricManager::class)
        val mockCtx = mockk<Context>(relaxed = true)
        val mockKm = mockk<KeyguardManager>(relaxed = true)
        every { BiometricManager.from(mockCtx) } throws RuntimeException("HAL crashed")
        every { mockCtx.getSystemService(Context.KEYGUARD_SERVICE) } returns mockKm
        every { mockKm.isDeviceSecure } returns true

        assertTrue(BiometricAuthHelper.canAuthenticate(mockCtx, allowDeviceCredential = true))

        every { mockKm.isDeviceSecure } returns false
        assertFalse(BiometricAuthHelper.canAuthenticate(mockCtx, allowDeviceCredential = false))
    }

    @Test
    fun wallpaperUtil_directAndCropped_handleUnreadableUriGracefully() = runBlocking {
        val badUri = Uri.fromFile(java.io.File("/does/not/exist/missing.jpg"))
        assertFalse(WallpaperUtil.setWallpaperDirect(context, badUri, WallpaperUtil.WALLPAPER_HOME))
        assertFalse(
            WallpaperUtil.setWallpaperCropped(
                context = context,
                uri = badUri,
                zoomScale = 0f,
                panOffsetX = 99f,
                panOffsetY = -99f,
                viewportWidth = 0f,
                viewportHeight = 0f,
                which = WallpaperUtil.WALLPAPER_BOTH
            )
        )
    }

    @Test
    fun wallpaperUtil_croppedWithRealBitmap_succeedsAndHandlesExtremeZoomPan() = runBlocking {
        val file = tempFolder.newFile("wall.jpg")
        val bmp = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()

        val uri = Uri.fromFile(file)
        val ok = WallpaperUtil.setWallpaperCropped(
            context = context,
            uri = uri,
            zoomScale = 0.5f,
            panOffsetX = 5f,
            panOffsetY = -5f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            which = WallpaperUtil.WALLPAPER_LOCK
        )
        assertTrue(ok)
    }

    @Test
    fun wallpaperUtil_contactPhotoAndPicker_neverCrashWhenNoActivitiesResolve() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val uri = Uri.parse("content://media/external/images/media/1")
        // On Robolectric with no wallpaper apps installed, picker returns false cleanly
        assertFalse(WallpaperUtil.launchPixelOrSystemWallpaperPicker(activity, uri))
        // Contact photo wraps in Intent.createChooser — succeeds without crashing
        assertTrue(WallpaperUtil.setAsContactPhoto(activity, uri))
    }

    @Test
    fun printUtil_handlesContentMissingFileAndUnreadableUriWithoutCrashing() = runBlocking {
        val contentItem = MediaItem.Photo(
            id = 1L,
            uri = Uri.parse("content://media/external/images/media/1"),
            path = "/DCIM/Camera/IMG_1.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 100L,
            width = 100,
            height = 100,
            bucketId = 1L,
            bucketName = "Camera"
        )
        val missingFileItem = contentItem.copy(
            id = 2L,
            uri = Uri.parse("file:///does/not/exist.jpg"),
            path = "/does/not/exist.jpg"
        )
        PrintUtil.printPhoto(context, contentItem)
        PrintUtil.printPhoto(context, missingFileItem)
    }

    @Test
    fun tesseractOcrEngine_modelNotReady_andUndecodableUri_failCleanly() = runBlocking {
        mockkObject(OcrModelManager)
        every { OcrModelManager.isModelReady(context) } returns false

        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        try {
            val uriRes = TesseractOcrEngine.recognizeText(context, Uri.parse("content://media/1"))
            val bmpRes = TesseractOcrEngine.recognizeText(context, bmp)
            assertTrue(uriRes.isFailure)
            assertTrue(bmpRes.isFailure)
            assertTrue(uriRes.exceptionOrNull()?.message?.contains("not downloaded", ignoreCase = true) == true)

            every { OcrModelManager.isModelReady(context) } returns true
            val missingUriRes = TesseractOcrEngine.recognizeText(context, Uri.parse("file:///nonexistent/ocr.png"))
            assertTrue(missingUriRes.isFailure)
            assertTrue(missingUriRes.exceptionOrNull() is IllegalArgumentException)
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun hapticUtil_whenDisabled_doesNotThrowOnAnyFeedbackType() {
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("haptics_enabled", false).commit()
        HapticUtil.performTick(context)
        HapticUtil.performSelection(context)
        HapticUtil.performLongPress(context)
        HapticUtil.performSuccess(context)
        HapticUtil.performError(context)
    }
}
