package com.hrshd1eux.imava.data.media

import android.database.MatrixCursor
import android.provider.MediaStore
import com.hrshd1eux.imava.data.model.MediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CursorExtensionsTest {

    private val fullColumns = arrayOf(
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

    @Test
    fun extractMediaItem_swapsDimensionsFor90And270_andNormalizesSecondsTimestamps() {
        val cursor = MatrixCursor(fullColumns).apply {
            addRow(
                arrayOf(
                    10L, "/storage/emulated/0/DCIM/Camera/P1.jpg", "image/jpeg",
                    1_700_000_000L, // seconds (not ms!) -> must multiply by 1000
                    0L, 0L, 4096L, 4000, 3000, 90, 0L,
                    555L, "Camera", MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, 0, 0L, 0
                )
            )
            addRow(
                arrayOf(
                    11L, "/storage/emulated/0/DCIM/Camera/P2.jpg", "image/jpeg",
                    0L, 1_700_000_123L, 0L, 2048L, 4000, 3000, 270, 0L,
                    555L, "Camera", MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, 0, 0L, 0
                )
            )
        }
        val idx = MediaCursorIndices(cursor)
        assertTrue(cursor.moveToFirst())
        val p1 = cursor.extractMediaItem(idx) as MediaItem.Photo
        assertEquals(3000, p1.width)
        assertEquals(4000, p1.height)
        assertEquals(1_700_000_000_000L, p1.dateTaken)
        assertFalse(p1.isTrashed)
        assertEquals("content://media/external/images/media/10", p1.uri.toString())

        assertTrue(cursor.moveToNext())
        val p2 = cursor.extractMediaItem(idx) as MediaItem.Photo
        assertEquals(3000, p2.width)
        assertEquals(4000, p2.height)
        assertEquals(1_700_000_123_000L, p2.dateTaken)
        cursor.close()
    }

    @Test
    fun extractMediaItem_infersRawAndVideoMime_andDetectsTrashAndPendingFlags() {
        val cursor = MatrixCursor(fullColumns).apply {
            addRow(
                arrayOf(
                    20L, "/storage/emulated/0/DCIM/RAW/shot.cr3", "application/octet-stream",
                    1_700_000_000_000L, 0L, 0L, 35_000L, 6000, 4000, 0, 0L,
                    0L, "", MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE, 0, 0L, 1
                )
            )
            addRow(
                arrayOf(
                    21L, "/storage/emulated/0/DCIM/.trashed-123-clip.mp4", null,
                    1_700_000_000_000L, 0L, 0L, 99_000L, 1920, 1080, 0, 12_500L,
                    777L, "Unknown", MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO, 0, 1_702_592_000L, 0
                )
            )
        }
        val idx = MediaCursorIndices(cursor)
        assertTrue(cursor.moveToFirst())
        val raw = cursor.extractMediaItem(idx) as MediaItem.Photo
        assertEquals("image/x-canon-cr3", raw.mimeType)
        assertTrue(raw.isPending)
        assertEquals("RAW", raw.bucketName)
        assertTrue(raw.bucketId != 0L)

        assertTrue(cursor.moveToNext())
        val vid = cursor.extractMediaItem(idx) as MediaItem.Video
        assertTrue(vid.mimeType.startsWith("video/"))
        assertTrue(vid.isTrashed)
        assertEquals(12_500L, vid.durationMs)
        assertEquals("content://media/external/video/media/21", vid.uri.toString())
        assertTrue(vid.trashTime > 0L)
        cursor.close()
    }

    @Test
    fun extractMediaItem_handlesMinimalCursorWithMissingColumns_andNegativeDiscoveredId() {
        val sparse = MatrixCursor(arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATA)).apply {
            addRow(arrayOf(-55L, "/storage/emulated/0/WhatsApp/Sent/IMG-1.jpg"))
        }
        val idx = MediaCursorIndices(sparse)
        assertTrue(sparse.moveToFirst())
        val item = sparse.extractMediaItem(idx)
        assertEquals(-55L, item.id)
        assertTrue(item is MediaItem.Photo)
        assertEquals("file", item.uri.scheme)
        assertEquals("Sent", item.bucketName)
        sparse.close()
    }
}
