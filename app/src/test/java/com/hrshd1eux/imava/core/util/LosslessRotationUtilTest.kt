package com.hrshd1eux.imava.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class LosslessRotationUtilTest {

    private lateinit var context: Context
    private lateinit var dir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        dir = File(context.cacheDir, "rot_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun rotateLosslessly_cyclesAllFourOrientationsClockwiseAndCounterClockwise() = runTest {
        val file = File(dir, "rot_test.jpg")
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            saveAttributes()
        }
        val item = TestMediaFixtures.photo(id = 1L, parentPath = dir.absolutePath, fileName = file.name, useFileUri = true)

        // Clockwise full 360 cycle
        val expectedCw = listOf(
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_180,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_NORMAL
        )
        for (expected in expectedCw) {
            assertTrue(LosslessRotationUtil.rotateLosslessly(context, item, clockwise = true))
            val actual = ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
            assertEquals(expected, actual)
        }

        // Counter-clockwise one step goes NORMAL -> 270
        assertTrue(LosslessRotationUtil.rotateLosslessly(context, item, clockwise = false))
        assertEquals(
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface(file.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
        )
    }
}
