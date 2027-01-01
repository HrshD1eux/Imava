package com.hrshd1eux.imava.core.util

import android.database.MatrixCursor
import android.provider.MediaStore
import com.hrshd1eux.imava.data.media.MediaCursorIndices
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.media.extractMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Random

/**
 * Fuzz & malformed-input hardening tests across media decoders, cursor parsers,
 * MIME/share sanitizers, duration formatters, and deterministic ID hashing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MalformedInputFuzzTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun sharingUtils_pathTraversalAndWeirdUnicodeNames_neverCrashOrEscape() {
        val nastyNames = listOf(
            "",
            ".",
            "..",
            "../../../etc/passwd",
            "foo\\..\\bar\\secret.jpg",
            "100%s_%d_photo.jpg",
            "🔥📸_हिन्दी_日本語_العربية.png",
            "a".repeat(500) + ".jpg",
            "file\u0000name.jpg",
            "no_extension_at_all"
        )
        nastyNames.forEachIndexed { idx, raw ->
            val sanitized = SharingUtils.sanitizeShareFileName(idx, (idx + 1).toLong(), raw, "image/jpeg")
            assertTrue("Sanitized name must not be blank for $raw", sanitized.isNotBlank())
            assertTrue("Sanitized name leaked path separator: $sanitized", !sanitized.contains('/') && !sanitized.contains('\\'))
            assertTrue("Sanitized name leaked NUL byte: $sanitized", !sanitized.contains('\u0000'))
            assertTrue("Sanitized name leaked '..': $sanitized", !sanitized.contains(".."))
        }
    }

    @Test
    fun sharingUtils_randomHeaderBytes_neverCrashMimeSniffer() {
        val rng = Random(42L)
        repeat(500) {
            val len = rng.nextInt(32)
            val buf = ByteArray(len)
            rng.nextBytes(buf)
            // Must never throw regardless of length or contents
            SharingUtils.detectImageMimeFromHeader(buf)
        }
    }

    @Test
    fun formatUtils_extremeDurationsAndSizes_neverThrowOrOverflow() {
        val durations = listOf(Long.MIN_VALUE, -10_000L, -1L, 0L, 1L, 999L, 59_999L, 3_600_000L, 360_000_000L, Long.MAX_VALUE)
        durations.forEach { d ->
            val out = FormatUtils.formatDuration(d)
            assertNotNull(out)
            assertTrue("Unexpected negative sign in formatted duration for $d: $out", !out.contains("-"))
        }
        val sizes = listOf(Long.MIN_VALUE, -1L, 0L, 1L, 1024L, 1024L * 1024L, 10L * 1024L * 1024L * 1024L, Long.MAX_VALUE)
        sizes.forEach { s ->
            val out = FormatUtils.formatFileSize(s)
            assertNotNull(out)
            assertTrue("Blank file size for $s", out.isNotBlank())
        }
    }

    @Test
    fun exifSanitizer_fuzzIso6709LocationStrings_neverCrash() {
        val inputs = listOf(
            null, "", "   ", "+", "+999.0+999.0/", "+00.000-00.000/", "not_a_coord",
            "+12.3456-078.9012+123.4/", "+12.3456+078.9012/", "++--//", "NaN+NaN/"
        )
        inputs.forEach { raw ->
            val res = ExifSanitizerUtil.parseIso6709Location(raw)
            if (res != null) {
                assertTrue("Latitude finite for $raw", res.first.isFinite())
                assertTrue("Longitude finite for $raw", res.second.isFinite())
            }
        }
    }

    @Test
    fun computeStableDiscoveredId_massivePathCorpus_alwaysNegativeAndCollisionFree() {
        val paths = (0 until 5_000).map { i ->
            when (i % 5) {
                0 -> "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/IMG_$i.jpg"
                1 -> "/storage/emulated/0/Pictures/🔥_album_$i/photo_%$i.png"
                2 -> "/storage/emulated/0/.hidden/$i/clip_$i.mp4"
                3 -> "/storage/emulated/999/DCIM/Camera/DUAL_$i.heic"
                else -> "/storage/emulated/0/Download/sub_$i/file_$i.webp"
            }
        }
        val ids = paths.map { MediaStoreDataSource.computeStableDiscoveredId(it) }
        assertTrue("Every discovered ID MUST be strictly negative!", ids.all { it < 0L })
        assertEquals("Unexpected hash collision across 5,000 realistic paths!", paths.size, ids.toSet().size)
    }

    @Test
    fun cursorExtensions_malformedNullAndExtremeRows_neverCrash() {
        val cols = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.DATE_TAKEN,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.WIDTH,
            MediaStore.Files.FileColumns.HEIGHT,
            "orientation",
            MediaStore.Files.FileColumns.DURATION,
            MediaStore.Files.FileColumns.BUCKET_ID,
            MediaStore.Files.FileColumns.BUCKET_DISPLAY_NAME,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            "is_trashed",
            "date_expires",
            "is_pending"
        )
        val cursor = MatrixCursor(cols)
        cursor.addRow(arrayOf<Any?>(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null))
        cursor.addRow(arrayOf<Any?>(-5L, "/tmp/weird/noext", "application/octet-stream", -1L, -10L, 0L, -100L, -50, -50, 270, -999L, 0L, "", 0, 1, -1L, 0))
        cursor.addRow(arrayOf<Any?>(99L, "/storage/emulated/0/DCIM/Camera/IMG.DNG", "image/x-adobe-dng", 1700000000L, 0L, 0L, 50_000L, 4000, 3000, 90, 0L, 123L, "Camera", MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, 0, 0L, 0))

        val indices = MediaCursorIndices(cursor)
        while (cursor.moveToNext()) {
            val item = cursor.extractMediaItem(indices)
            assertNotNull(item)
            assertNotNull(item.mimeType)
        }
        cursor.close()
    }

    @Test
    fun mediaRecoveryHelper_corruptThumbdataAndZeroByteFiles_neverCrash() {
        val dir = tmp.newFolder("corrupt_thumbs")
        val rng = Random(1337L)
        val junk = ByteArray(16_384).also { rng.nextBytes(it) }
        val junkFile = File(dir, ".thumbdata4-corrupt").apply { writeBytes(junk) }
        val emptyFile = File(dir, ".thumbdata4-empty").apply { writeBytes(ByteArray(0)) }
        val outDir = tmp.newFolder("carve_out")

        val resJunk = MediaRecoveryHelper.streamCarveThumbdataJpegs(
            thumbdataFile = junkFile,
            seenHashes = HashSet(),
            maxStreams = 10
        )
        val resEmpty = MediaRecoveryHelper.streamCarveThumbdataJpegs(
            thumbdataFile = emptyFile,
            seenHashes = HashSet(),
            maxStreams = 10
        )
        assertEquals(0, resJunk)
        assertEquals(0, resEmpty)
        assertNull(outDir.listFiles()?.firstOrNull())
    }
}
