package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class MediaRecoveryHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildSyntheticJpeg(
        payloadSize: Int = 5_000,
        seed: Byte = 0x5A,
        nestedApp1Thumb: ByteArray? = null,
        progressiveExtraScan: Boolean = false
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // SOI + APP0 (16 bytes total)
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10))
        out.write("JFIF\u0000\u0001\u0001\u0000\u0000\u0001\u0000\u0001\u0000\u0000".toByteArray())
        // Optional APP1 containing an embedded smaller EXIF JPEG thumbnail (FF D8 ... FF D9)
        if (nestedApp1Thumb != null) {
            val segLen = 2 + nestedApp1Thumb.size
            out.write(byteArrayOf(0xFF.toByte(), 0xE1.toByte(), ((segLen shr 8) and 0xFF).toByte(), (segLen and 0xFF).toByte()))
            out.write(nestedApp1Thumb)
        }
        // DQT segment (length 6)
        out.write(byteArrayOf(0xFF.toByte(), 0xDB.toByte(), 0x00, 0x06, 0x00, 0x11, 0x22, 0x33))
        // SOS segment + entropy payload
        out.write(byteArrayOf(0xFF.toByte(), 0xDA.toByte(), 0x00, 0x08, 0x01, 0x01, 0x00, 0x00, 0x3F, 0x00))
        out.write(ByteArray(payloadSize) { idx -> if (idx % 251 == 0) 0x33 else seed })
        if (progressiveExtraScan) {
            // Byte-stuffed 0xFF 0x00 inside scan + second SOS scan before final EOI
            out.write(byteArrayOf(0xFF.toByte(), 0x00, 0xFF.toByte(), 0xDA.toByte(), 0x00, 0x08, 0x01, 0x02, 0x00, 0x01, 0x3F, 0x00))
            out.write(ByteArray(1_024) { seed })
        }
        // EOI
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    @Test
    fun `isSupportedMediaFilename rejects pending and trashed filenames`() {
        assertTrue(MediaRecoveryHelper.isSupportedMediaFilename("family_01.jpg"))
        assertTrue(MediaRecoveryHelper.isSupportedMediaFilename("clip.MP4"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename(".pending-123-family.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename(".trashed-999-family.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename(".Trash-1000-photo.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename("notes.txt"))
    }

    @Test
    fun `scanFullStorageForUnindexed scans unlimited depth across volumes and ignores trash and cache`() {
        val internalRoot = tempFolder.newFolder("storage_emulated_0")
        val sdRoot = tempFolder.newFolder("storage_ABCD_1234")

        val customRootFolder = File(internalRoot, "FamilyBackups/2023/India/Trip/Day1/SubA/SubB").apply { mkdirs() }
        val hiddenNoMediaAlbum = File(sdRoot, "PrivateVaultBackup/.Secret").apply { mkdirs() }
        File(hiddenNoMediaAlbum, ".nomedia").writeText("")

        val alreadyIndexed = File(internalRoot, "DCIM/Camera/indexed.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8_192) { 1 })
        }
        val deepSurviving = File(customRootFolder, "deep_photo.jpg").apply { writeBytes(ByteArray(8_192) { 2 }) }
        val sdNoMediaPhoto = File(hiddenNoMediaAlbum, "sd_hidden.png").apply { writeBytes(ByteArray(8_192) { 3 }) }

        // Trash and cache folders must be completely excluded
        File(internalRoot, "Pictures/.Trash/deleted.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8_192) { 4 })
        }
        File(internalRoot, "DCIM/Camera/.trashed-1735001111-deleted.jpg").writeBytes(ByteArray(8_192) { 5 })
        File(internalRoot, "DCIM/.thumbnails/thumb_123.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(8_192) { 6 })
        }

        val result = MediaRecoveryHelper.scanFullStorageForUnindexed(
            roots = listOf(internalRoot, sdRoot),
            indexedPaths = setOf(alreadyIndexed.absolutePath)
        )

        assertEquals(listOf(deepSurviving.absolutePath), result.normalFiles.map { it.absolutePath })
        assertEquals(listOf(sdNoMediaPhoto.absolutePath), result.noMediaFiles.map { it.absolutePath })
    }

    @Test
    fun `detectImageExtension and scanPreviewCaches filter valid image signatures over 4KB`() {
        val cacheDir = tempFolder.newFolder("image_cache")
        val validJpegBlob = File(cacheDir, "abcd1234.1").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(5_000))
        }
        val validPngBlob = File(cacheDir, "efgh5678.1").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A) + ByteArray(5_000))
        }
        val metadataFile = File(cacheDir, "abcd1234.0").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(5_000))
        }
        val packedThumbdata = File(cacheDir, ".thumbdata4--1967290299").apply {
            writeBytes(buildSyntheticJpeg(payloadSize = 6_000))
        }
        val tinyIcon = File(cacheDir, "tiny.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(512))
        }

        assertEquals("jpg", MediaRecoveryHelper.detectImageExtension(validJpegBlob))
        assertEquals("png", MediaRecoveryHelper.detectImageExtension(validPngBlob))
        assertNull(MediaRecoveryHelper.detectImageExtension(metadataFile))
        assertNull(MediaRecoveryHelper.detectImageExtension(packedThumbdata))
        assertNull(MediaRecoveryHelper.detectImageExtension(tinyIcon))

        val foundStandalone = MediaRecoveryHelper.scanPreviewCaches(listOf(cacheDir))
        assertEquals(setOf(validJpegBlob.absolutePath, validPngBlob.absolutePath), foundStandalone.map { it.absolutePath }.toSet())

        val foundThumbdata = MediaRecoveryHelper.collectThumbdataFiles(listOf(cacheDir))
        assertEquals(listOf(packedThumbdata.absolutePath), foundThumbdata.map { it.absolutePath })
    }

    @Test
    fun `streamCarveThumbdataJpegs extracts distinct JPEGs across padding, nested EXIF thumbs, and progressive scans`() {
        val thumbsDir = tempFolder.newFolder(".thumbnails")
        val nestedTinyExifThumb = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xDB.toByte(), 0x00, 0x04, 0x11, 0x22,
            0xFF.toByte(), 0xD9.toByte()
        )
        val jpeg1 = buildSyntheticJpeg(payloadSize = 6_500, seed = 0x11, nestedApp1Thumb = nestedTinyExifThumb)
        val jpeg2 = buildSyntheticJpeg(payloadSize = 7_200, seed = 0x22, progressiveExtraScan = true)
        val tinyNoiseJpeg = buildSyntheticJpeg(payloadSize = 512, seed = 0x44)

        val blob = ByteArrayOutputStream().apply {
            write(ByteArray(1_024)) // zero header padding
            write(jpeg1)
            write(ByteArray(70_000)) // crosses 64KB chunk boundary with zeroes + random non-JPEG noise
            write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0x00, 0x10, 0x00, 0x01)) // broken false header
            write(tinyNoiseJpeg) // under 4KB threshold: ignored
            write(jpeg2)
            write(jpeg1) // exact duplicate of jpeg1: should be deduplicated
        }.toByteArray()

        val thumbdataFile = File(thumbsDir, ".thumbdata4--1763508120").apply {
            writeBytes(blob)
        }

        val carved = mutableListOf<ByteArray>()
        val count = MediaRecoveryHelper.streamCarveThumbdataJpegs(
            thumbdataFile = thumbdataFile,
            maxStreams = 100
        ) { bytes, _ -> carved.add(bytes) }

        assertEquals(2, count)
        assertEquals(2, carved.size)
        assertArrayEquals(jpeg1, carved[0])
        assertArrayEquals(jpeg2, carved[1])
        assertEquals(2, MediaRecoveryHelper.countDistinctCarvedThumbdataJpegs(listOf(thumbdataFile)))
    }
}
