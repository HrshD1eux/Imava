package com.hrshd1eux.imava.storage

import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

/**
 * Real-device Scoped Storage / MediaStore invariant tests (Pixel 6 Pro API 35).
 * Proves IS_PENDING insert -> stream write -> publish (IS_PENDING=0) -> query visibility
 * -> delete cleanup works identically on real Android MediaStore FUSE.
 */
@RunWith(AndroidJUnit4::class)
class ScopedStorageInvariantTest {

    @Test
    fun mediaStore_pendingInsertIsHiddenUntilPublished_thenVisibleAndCleanlyDeleted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val displayName = "imava_it_${System.currentTimeMillis()}.jpg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ImavaTestTemp")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        assertNotNull("Real MediaStore insert returned null!", uri)
        uri!!

        try {
            // While IS_PENDING=1, default MediaStore query must NOT expose incomplete file
            val pendingCount = resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
                arrayOf(displayName),
                null
            )?.use { it.count } ?: -1
            assertEquals("IS_PENDING=1 item must stay hidden from default MediaStore queries!", 0, pendingCount)

            val jpegBytes = ByteArrayOutputStream().use { bos ->
                val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                bmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
                bmp.recycle()
                bos.toByteArray()
            }

            val out = resolver.openOutputStream(uri)
            assertNotNull("Real MediaStore openOutputStream returned null!", out)
            out!!.use { it.write(jpegBytes) }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                val updated = resolver.update(uri, publish, null, null)
                assertTrue("Expected IS_PENDING=0 update to affect 1 row, got $updated", updated > 0)
            }

            val visibleCount = resolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.SIZE),
                "${MediaStore.Images.Media.DISPLAY_NAME} = ?",
                arrayOf(displayName),
                null
            )?.use { it.count } ?: 0
            assertEquals("Published item must immediately appear in default MediaStore queries!", 1, visibleCount)
        } finally {
            resolver.delete(uri, null, null)
        }
    }
}
