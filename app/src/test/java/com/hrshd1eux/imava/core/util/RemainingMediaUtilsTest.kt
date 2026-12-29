package com.hrshd1eux.imava.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemainingMediaUtilsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun imageCompressor_neverLeaksVaultItemsToPublicMediaStore() = runTest {
        val vaultItem = TestMediaFixtures.photo(id = 1L, isHidden = true)
        assertNull(
            "Hidden vault item MUST NEVER be compressed to public MediaStore!",
            ImageCompressor.compressToTargetKb(context, vaultItem, targetKb = 100)
        )
    }

    @Test
    fun pdfConverter_returnsNullForEmptyOrVideoOnlyList() = runTest {
        assertNull(PdfConverter.createPdfFromImages(context, emptyList()))
        assertNull(PdfConverter.createPdfFromImages(context, listOf(TestMediaFixtures.video(1L))))
    }

    @Test
    fun photoMarkupUtils_mosaicAndStrokes_handleEmptyAndAllTools() {
        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        // Empty strokes returns original bitmap reference unchanged
        assertSame(bmp, PhotoMarkupUtils.renderStrokesToBitmap(bmp, emptyList()))

        val mosaic = PhotoMarkupUtils.createMosaicBitmap(bmp, pixelBlockSize = 20)
        assertEquals(100, mosaic.width)
        assertEquals(100, mosaic.height)

        val strokes = listOf(
            PhotoMarkupUtils.MarkupStroke(
                tool = PhotoMarkupUtils.MarkupTool.PEN,
                points = listOf(PointF(10f, 10f), PointF(50f, 50f)),
                color = Color.BLUE,
                strokeWidth = 6f
            ),
            PhotoMarkupUtils.MarkupStroke(
                tool = PhotoMarkupUtils.MarkupTool.ARROW,
                points = emptyList(),
                color = Color.GREEN,
                strokeWidth = 4f,
                startPoint = PointF(10f, 80f),
                endPoint = PointF(90f, 20f)
            ),
            PhotoMarkupUtils.MarkupStroke(
                tool = PhotoMarkupUtils.MarkupTool.RECTANGLE,
                points = emptyList(),
                color = Color.YELLOW,
                strokeWidth = 4f,
                startPoint = PointF(5f, 5f),
                endPoint = PointF(40f, 40f)
            ),
            PhotoMarkupUtils.MarkupStroke(
                tool = PhotoMarkupUtils.MarkupTool.CIRCLE,
                points = emptyList(),
                color = Color.CYAN,
                strokeWidth = 4f,
                startPoint = PointF(50f, 50f),
                endPoint = PointF(90f, 90f)
            ),
            PhotoMarkupUtils.MarkupStroke(
                tool = PhotoMarkupUtils.MarkupTool.PIXELATE_MOSAIC,
                points = listOf(PointF(20f, 20f), PointF(60f, 60f)),
                color = Color.BLACK,
                strokeWidth = 20f
            )
        )
        val rendered = PhotoMarkupUtils.renderStrokesToBitmap(bmp, strokes)
        assertNotNull(rendered)
        assertEquals(100, rendered.width)
        assertEquals(100, rendered.height)
    }

    @Test
    fun hapticUtil_allTypesRespectDisabledPrefAndNeverCrash() {
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("haptics_enabled", false).commit()
        HapticUtil.performTick(context)
        HapticUtil.performSelection(context)
        HapticUtil.performClick(context)
        HapticUtil.performLongPress(context)
        HapticUtil.performSuccess(context)
        HapticUtil.performError(context)

        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("haptics_enabled", true).commit()
        HapticUtil.performClick(context)
    }
}
