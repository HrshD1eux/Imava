package com.hrshd1eux.imava.core.p2p

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QrCodeGeneratorTest {

    @Test
    fun generateQrBitmap_rejectsBlank_andProducesValidBitmapForUrlsAndUnicode() {
        assertNull(QrCodeGenerator.generateQrBitmap(""))
        assertNull(QrCodeGenerator.generateQrBitmap("   "))

        val bmp = QrCodeGenerator.generateQrBitmap(
            content = "http://192.168.1.42:8765?pin=123456",
            sizePx = 240,
            foregroundColor = Color.BLACK,
            backgroundColor = Color.WHITE
        )
        assertNotNull(bmp)
        assertEquals(bmp!!.width, bmp.height)
        assert(bmp.width >= 240) { "Expected integer-scaled QR >= 240px, got ${bmp.width}" }

        val unicodeBmp = QrCodeGenerator.generateQrBitmap("Imava Drop 日本語 🎉")
        assertNotNull(unicodeBmp)
    }
}
