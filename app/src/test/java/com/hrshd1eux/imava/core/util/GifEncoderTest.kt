package com.hrshd1eux.imava.core.util

import android.graphics.Bitmap
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class GifEncoderTest {

    @Test
    fun testGifEncoder_writesValidGifHeaderAndTrailer() {
        val outputStream = ByteArrayOutputStream()
        val encoder = GifEncoder()
        encoder.setDelay(100)
        encoder.setRepeat(0)

        val started = encoder.start(outputStream)
        assertTrue(started)

        val mockBitmap = mockk<Bitmap>(relaxed = true)
        every { mockBitmap.width } returns 10
        every { mockBitmap.height } returns 10
        every { mockBitmap.getPixels(any(), any(), any(), any(), any(), any(), any()) } answers {
            val arr = firstArg<IntArray>()
            arr.fill(0xFF0000)
        }

        val frameAdded = encoder.addFrame(mockBitmap)
        assertTrue(frameAdded)

        val finished = encoder.finish()
        assertTrue(finished)

        val bytes = outputStream.toByteArray()
        assertTrue(bytes.size > 10)

        // Check GIF89a magic header
        val header = String(bytes.copyOfRange(0, 6))
        assertEquals("GIF89a", header)

        // Check GIF trailer 0x3B (59)
        assertEquals(0x3B.toByte(), bytes.last())
    }

    @Test
    fun testGifEncoder_multiFrameGradientTriggersLzwResetAndValidTrailer() {
        val outputStream = ByteArrayOutputStream()
        val encoder = GifEncoder()
        encoder.setDelay(66)
        encoder.setRepeat(0)
        assertTrue(encoder.start(outputStream))

        // Large noisy frame generates > 4096 LZW codes to exercise clear-code reset path
        val w = 160
        val h = 120
        val pixels = IntArray(w * h) { idx ->
            val r = (idx * 37) and 0xFF
            val g = (idx * 73) and 0xFF
            val b = (idx * 19) and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        repeat(3) {
            val mockBitmap = mockk<Bitmap>(relaxed = true)
            every { mockBitmap.width } returns w
            every { mockBitmap.height } returns h
            every { mockBitmap.getPixels(any(), any(), any(), any(), any(), any(), any()) } answers {
                val arr = firstArg<IntArray>()
                pixels.copyInto(arr)
            }
            assertTrue(encoder.addFrame(mockBitmap))
        }
        assertTrue(encoder.finish())

        val bytes = outputStream.toByteArray()
        assertEquals("GIF89a", String(bytes.copyOfRange(0, 6)))
        assertEquals(0x3B.toByte(), bytes.last())
        // Compressed output must be significantly smaller than 3 * 160 * 120 raw bytes (57,600B)
        assertTrue("Expected compact LZW output, got ${bytes.size}", bytes.size < 50_000)

        // Parse GIF89a blocks & verify every image descriptor's LZW stream decodes exact pixel count (w * h)
        assertEquals(3, countValidLzwFrames(bytes, w * h))
    }

    private fun countValidLzwFrames(gif: ByteArray, expectedPixelsPerFrame: Int): Int {
        var pos = 6 // Skip GIF89a
        pos += 4 // width + height
        val packed = gif[pos++].toInt() and 0xFF
        pos += 2 // bg + aspect
        if ((packed and 0x80) != 0) {
            val gctSize = 3 * (1 shl ((packed and 0x07) + 1))
            pos += gctSize
        }
        var frames = 0
        while (pos < gif.size) {
            when (val block = gif[pos++].toInt() and 0xFF) {
                0x3B -> break
                0x21 -> {
                    pos++ // extension label
                    while (pos < gif.size) {
                        val subLen = gif[pos++].toInt() and 0xFF
                        if (subLen == 0) break
                        pos += subLen
                    }
                }
                0x2C -> {
                    pos += 8 // left, top, w, h
                    val imgPacked = gif[pos++].toInt() and 0xFF
                    if ((imgPacked and 0x80) != 0) {
                        pos += 3 * (1 shl ((imgPacked and 0x07) + 1))
                    }
                    val minCodeSize = gif[pos++].toInt() and 0xFF
                    val subBytes = ByteArrayOutputStream()
                    while (pos < gif.size) {
                        val subLen = gif[pos++].toInt() and 0xFF
                        if (subLen == 0) break
                        subBytes.write(gif, pos, subLen)
                        pos += subLen
                    }
                    assertEquals(expectedPixelsPerFrame, decodeGifLzwPixelCount(subBytes.toByteArray(), minCodeSize))
                    frames++
                }
                else -> throw AssertionError("Unexpected GIF block 0x${block.toString(16)} at $pos")
            }
        }
        return frames
    }

    private fun decodeGifLzwPixelCount(data: ByteArray, minCodeSize: Int): Int {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = eoiCode + 1
        val dictLen = IntArray(4096) { if (it < clearCode) 1 else 0 }

        var bitPos = 0
        fun readCode(): Int {
            var code = 0
            for (b in 0 until codeSize) {
                val byteIdx = bitPos / 8
                val bitIdx = bitPos % 8
                if (byteIdx >= data.size) return eoiCode
                if (((data[byteIdx].toInt() ushr bitIdx) and 1) != 0) {
                    code = code or (1 shl b)
                }
                bitPos++
            }
            return code
        }

        var pixelCount = 0
        var prevCode = -1
        while (true) {
            val code = readCode()
            if (code == eoiCode) break
            if (code == clearCode) {
                codeSize = minCodeSize + 1
                nextCode = eoiCode + 1
                prevCode = -1
                continue
            }
            val len = if (code < nextCode) dictLen[code] else dictLen[prevCode] + 1
            assertTrue("Invalid out-of-range LZW code=$code nextCode=$nextCode", len > 0)
            pixelCount += len
            if (prevCode != -1 && nextCode < 4096) {
                dictLen[nextCode] = dictLen[prevCode] + 1
                nextCode++
                if (nextCode == (1 shl codeSize) && codeSize < 12) {
                    codeSize++
                }
            }
            prevCode = code
        }
        return pixelCount
    }

    @Test
    fun testGifEncoder_zeroDimensionFrameRejectedCleanly() {
        val encoder = GifEncoder()
        assertTrue(encoder.start(ByteArrayOutputStream()))
        val emptyBitmap = mockk<Bitmap>(relaxed = true)
        every { emptyBitmap.width } returns 0
        every { emptyBitmap.height } returns 0
        org.junit.Assert.assertFalse(encoder.addFrame(emptyBitmap))
    }
}
