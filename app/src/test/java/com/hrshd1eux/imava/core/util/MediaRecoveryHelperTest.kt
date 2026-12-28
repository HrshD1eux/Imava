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
import java.util.Locale

class MediaRecoveryHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildSyntheticJpeg(
        payloadSize: Int = 5_000,
        seed: Byte = 0x5A,
        width: Int = 320,
        height: Int = 240,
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
        // SOF0 segment (baseline DCT, 1 component, length 11) carrying dimensions
        out.write(
            byteArrayOf(
                0xFF.toByte(), 0xC0.toByte(), 0x00, 0x0B, 0x08,
                ((height shr 8) and 0xFF).toByte(), (height and 0xFF).toByte(),
                ((width shr 8) and 0xFF).toByte(), (width and 0xFF).toByte(),
                0x01, 0x01, 0x11, 0x00
            )
        )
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
    fun `isSupportedImageFilename accepts images only and rejects videos pending and trashed`() {
        assertTrue(MediaRecoveryHelper.isSupportedImageFilename("family_01.jpg"))
        assertTrue(MediaRecoveryHelper.isSupportedImageFilename("portrait.HEIC"))
        assertFalse(MediaRecoveryHelper.isSupportedImageFilename("clip.MP4"))
        assertFalse(MediaRecoveryHelper.isSupportedImageFilename(".pending-123-family.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedImageFilename(".trashed-999-family.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedImageFilename(".Trash-1000-photo.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedImageFilename("notes.txt"))
    }

    @Test
    fun `scanMoveTargetsForUnindexed enforces 7 day window except inside Imava user albums`() {
        val now = System.currentTimeMillis()
        val cutoff = now - MediaRecoveryHelper.RECOVERY_WINDOW_MS
        val twoDaysAgo = now - 2L * 86_400_000L
        val twentyDaysAgo = now - 20L * 86_400_000L

        val picturesRoot = tempFolder.newFolder("Pictures")
        val dcimRoot = tempFolder.newFolder("DCIM")
        val userAlbum = File(picturesRoot, "FamilyMoveAlbum").apply { mkdirs() }
        val oldUntouchedDir = File(dcimRoot, "OldTrip2023").apply { mkdirs() }
        val recentMoveDir = File(picturesRoot, "RecentFolder").apply { mkdirs() }

        // Moved into Imava userAlbum: original mtime was preserved at 20 days ago, must STILL recover
        val movedOldTimestampPhoto = File(userAlbum, "family_moved.jpg").apply {
            writeBytes(ByteArray(8_192) { 1 })
            setLastModified(twentyDaysAgo)
        }
        // Unrelated older photo outside user albums with mtime older than 7 days: must be ignored
        File(oldUntouchedDir, "ancient_unindexed.jpg").apply {
            writeBytes(ByteArray(8_192) { 2 })
            setLastModified(twentyDaysAgo)
        }
        oldUntouchedDir.setLastModified(twentyDaysAgo)

        // Recently touched unindexed .nomedia image inside Pictures within last 7 days: recovered
        File(recentMoveDir, ".nomedia").writeText("")
        val recentHiddenMoved = File(recentMoveDir, "recent_moved.png").apply {
            writeBytes(ByteArray(8_192) { 3 })
            setLastModified(twoDaysAgo)
        }

        // Video inside user album or recent dir: excluded because move recovery is images-only
        File(userAlbum, "clip.mp4").apply {
            writeBytes(ByteArray(8_192) { 4 })
            setLastModified(twoDaysAgo)
        }

        val userAlbumCanon = userAlbum.canonicalPath.lowercase(Locale.ROOT)
        val result = MediaRecoveryHelper.scanMoveTargetsForUnindexed(
            roots = listOf(picturesRoot, dcimRoot),
            indexedPaths = emptySet(),
            cutoffTimeMs = cutoff,
            userAlbumDirs = setOf(userAlbumCanon)
        )

        assertEquals(listOf(movedOldTimestampPhoto.absolutePath), result.normalFiles.map { it.absolutePath })
        assertEquals(listOf(recentHiddenMoved.absolutePath), result.noMediaFiles.map { it.absolutePath })
    }

    @Test
    fun `scanRecentPreviewCaches and collectRecentThumbdataFiles enforce 7 day cutoff without 500 cap`() {
        val now = System.currentTimeMillis()
        val cutoff = now - MediaRecoveryHelper.RECOVERY_WINDOW_MS
        val oneDayAgo = now - 86_400_000L
        val fifteenDaysAgo = now - 15L * 86_400_000L

        val cacheDir = tempFolder.newFolder("image_cache")
        val recentJpeg = File(cacheDir, "recent.1").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(5_000))
            setLastModified(oneDayAgo)
        }
        File(cacheDir, "ancient.1").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(5_000))
            setLastModified(fifteenDaysAgo)
        }
        val recentThumbdata = File(cacheDir, ".thumbdata4--1").apply {
            writeBytes(buildSyntheticJpeg(payloadSize = 6_000))
            setLastModified(oneDayAgo)
        }
        File(cacheDir, ".thumbdata4--old").apply {
            writeBytes(buildSyntheticJpeg(payloadSize = 6_000))
            setLastModified(fifteenDaysAgo)
        }

        val foundStandalone = MediaRecoveryHelper.scanRecentPreviewCaches(listOf(cacheDir), cutoffTimeMs = cutoff)
        assertEquals(listOf(recentJpeg.absolutePath), foundStandalone.map { it.absolutePath })

        val foundThumbdata = MediaRecoveryHelper.collectRecentThumbdataFiles(listOf(cacheDir), cutoffTimeMs = cutoff)
        assertEquals(listOf(recentThumbdata.absolutePath), foundThumbdata.map { it.absolutePath })
    }

    @Test
    fun `streamCarveThumbdataJpegs handles over 500 frames filters small SOF icons and skips nested EXIF`() {
        val thumbsDir = tempFolder.newFolder(".thumbnails")
        val nestedTinyExifThumb = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xDB.toByte(), 0x00, 0x04, 0x11, 0x22,
            0xFF.toByte(), 0xD9.toByte()
        )
        val tiny32x32Icon = buildSyntheticJpeg(payloadSize = 5_000, seed = 0x77, width = 32, height = 32)
        val progressiveValid = buildSyntheticJpeg(
            payloadSize = 5_200,
            seed = 0x22,
            width = 320,
            height = 240,
            nestedApp1Thumb = nestedTinyExifThumb,
            progressiveExtraScan = true
        )

        val blobOut = ByteArrayOutputStream()
        blobOut.write(ByteArray(1_024))
        blobOut.write(tiny32x32Icon) // >= 4 KB bytes but 32x32 SOF0 -> filtered out!
        // Emit 505 distinct valid JPEGs to prove deep extractor does NOT truncate at 500
        for (idx in 0 until 505) {
            val unique = buildSyntheticJpeg(
                payloadSize = 4_200 + idx,
                seed = ((idx % 200) + 1).toByte(),
                width = 256,
                height = 256
            )
            blobOut.write(unique)
        }
        blobOut.write(ByteArray(70_000)) // spans 64KB chunk boundary
        blobOut.write(progressiveValid)

        val thumbdataFile = File(thumbsDir, ".thumbdata4--1763508120").apply {
            writeBytes(blobOut.toByteArray())
        }

        val carved = mutableListOf<ByteArray>()
        val count = MediaRecoveryHelper.streamCarveThumbdataJpegs(
            thumbdataFile = thumbdataFile
        ) { bytes, _ -> carved.add(bytes) }

        assertEquals(506, count)
        assertEquals(506, carved.size)
        assertArrayEquals(progressiveValid, carved.last())
        assertEquals(506, MediaRecoveryHelper.countDistinctCarvedThumbdataJpegs(listOf(thumbdataFile)))
    }
}
