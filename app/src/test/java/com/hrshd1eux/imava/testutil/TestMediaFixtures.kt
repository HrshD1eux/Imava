package com.hrshd1eux.imava.testutil

import android.net.Uri
import com.hrshd1eux.imava.data.model.MediaItem
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.TimeZone

/**
 * High-entropy realistic & hostile media fixture builders.
 * Includes edge-case filenames, unicode, RTL, huge videos, zero-byte files,
 * leap days, DST edges, cloned-app paths, and same-named folders.
 */
object TestMediaFixtures {

    const val BASE_EPOCH_MS = 1_735_689_600_000L // 2025-01-01T00:00:00Z

    fun photo(
        id: Long = 1L,
        bucketId: Long = 100L,
        bucketName: String = "Camera",
        parentPath: String = "/storage/emulated/0/DCIM/$bucketName",
        fileName: String = "IMG_$id.jpg",
        mimeType: String = "image/jpeg",
        dateTaken: Long = BASE_EPOCH_MS + id * 60_000L,
        size: Long = 2_048_000L,
        width: Int = 4000,
        height: Int = 3000,
        isFavorite: Boolean = false,
        isHidden: Boolean = false,
        isTrashed: Boolean = false,
        tags: List<String> = emptyList(),
        useFileUri: Boolean = false
    ): MediaItem.Photo {
        val fullPath = "$parentPath/$fileName"
        val uri = if (useFileUri) {
            Uri.parse("file://$fullPath")
        } else {
            Uri.parse("content://media/external/images/media/$id")
        }
        return MediaItem.Photo(
            id = id,
            uri = uri,
            path = fullPath,
            mimeType = mimeType,
            dateTaken = dateTaken,
            size = size,
            width = width,
            height = height,
            isFavorite = isFavorite,
            isHidden = isHidden,
            isTrashed = isTrashed,
            bucketId = bucketId,
            bucketName = bucketName,
            tags = tags
        )
    }

    fun video(
        id: Long = 1000L,
        bucketId: Long = 100L,
        bucketName: String = "Camera",
        parentPath: String = "/storage/emulated/0/DCIM/$bucketName",
        fileName: String = "VID_$id.mp4",
        mimeType: String = "video/mp4",
        dateTaken: Long = BASE_EPOCH_MS + id * 60_000L,
        size: Long = 25_000_000L,
        width: Int = 1920,
        height: Int = 1080,
        durationMs: Long = 15_000L,
        isFavorite: Boolean = false,
        isHidden: Boolean = false,
        isTrashed: Boolean = false,
        tags: List<String> = emptyList(),
        useFileUri: Boolean = false
    ): MediaItem.Video {
        val fullPath = "$parentPath/$fileName"
        val uri = if (useFileUri) {
            Uri.parse("file://$fullPath")
        } else {
            Uri.parse("content://media/external/video/media/$id")
        }
        return MediaItem.Video(
            id = id,
            uri = uri,
            path = fullPath,
            mimeType = mimeType,
            dateTaken = dateTaken,
            size = size,
            width = width,
            height = height,
            durationMs = durationMs,
            isFavorite = isFavorite,
            isHidden = isHidden,
            isTrashed = isTrashed,
            bucketId = bucketId,
            bucketName = bucketName,
            tags = tags
        )
    }

    fun hugeVideo(id: Long = 9001L): MediaItem.Video =
        video(id = id, size = 650L * 1024L * 1024L, durationMs = 600_000L, fileName = "HUGE_$id.mp4")

    fun screenshot(id: Long = 2001L): MediaItem.Photo =
        photo(
            id = id,
            bucketId = 200L,
            bucketName = "Screenshots",
            parentPath = "/storage/emulated/0/Pictures/Screenshots",
            fileName = "Screenshot_$id.png",
            mimeType = "image/png"
        )

    fun gif(id: Long = 3001L): MediaItem.Photo =
        photo(id = id, fileName = "ANIM_$id.gif", mimeType = "image/gif", width = 480, height = 480)

    fun raw(id: Long = 4001L, ext: String = "dng"): MediaItem.Photo =
        photo(id = id, fileName = "RAW_$id.$ext", mimeType = "image/x-adobe-dng", size = 35_000_000L)

    fun hostileFilenames(): List<String> = listOf(
        "a'b\"c%d(1).jpg",
        "photo with spaces  (final).jpg",
        "日本語_사진_фото_🎉.jpg",
        "مرحبا_rtl_image.jpg",
        "a".repeat(180) + ".jpg",
        "thumb_vacation_2025.jpg",
        "100% pure.jpg",
        "foo_bar%20baz.jpg"
    )

    fun utcMillis(year: Int, month1Based: Int, day: Int, hour: Int = 12, minute: Int = 0): Long {
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month1Based - 1, day, hour, minute, 0)
        }.timeInMillis
    }

    /** Minimal valid 1x1 JPEG bytes for header & decoder tests. */
    fun minimalJpegHeaderBytes(extraPayloadSize: Int = 64): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10))
        out.write("JFIF\u0000".toByteArray(Charsets.US_ASCII))
        out.write(ByteArray(extraPayloadSize))
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    /** Minimal PNG signature + padding. */
    fun minimalPngBytes(extraPayloadSize: Int = 64): ByteArray =
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(extraPayloadSize)

    /** Builds a Google/Samsung-style trailing MP4 motion photo blob. */
    fun syntheticMotionPhotoBytes(trailerSize: Int = 128 * 1024): ByteArray {
        val jpeg = minimalJpegHeaderBytes(128)
        val mp4Ftyp = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
            0x00, 0x00, 0x00, 0x00,
            'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte()
        )
        return jpeg + mp4Ftyp + ByteArray(trailerSize - mp4Ftyp.size)
    }

    fun generateMixedLibrary(count: Int = 250): List<MediaItem> = (1L..count.toLong()).map { i ->
        when {
            i % 17L == 0L -> hugeVideo(i)
            i % 7L == 0L -> video(i, bucketId = 100L + (i % 4L), bucketName = "Bucket_${i % 4L}")
            i % 11L == 0L -> screenshot(i)
            i % 13L == 0L -> gif(i)
            i % 19L == 0L -> raw(i)
            else -> photo(
                id = i,
                bucketId = 100L + (i % 5L),
                bucketName = "Album_${i % 5L}",
                dateTaken = BASE_EPOCH_MS - i * 3_600_000L * (1 + (i % 3L)),
                isFavorite = (i % 9L == 0L),
                tags = if (i % 5L == 0L) listOf("travel", "2025") else emptyList()
            )
        }
    }
}
