package com.hrshd1eux.imava.core.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.hrshd1eux.imava.data.model.MediaItem
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class SharingUtilsTest {

    private lateinit var mockContext: Context
    private lateinit var tempDir: File
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockContext = mockk(relaxed = true)
        tempDir = File(System.getProperty("java.io.tmpdir"), "sharing_utils_test_${System.currentTimeMillis()}").apply { mkdirs() }
        every { mockContext.cacheDir } returns tempDir
        every { mockContext.externalCacheDir } returns tempDir
        every { mockContext.packageName } returns "com.hrshd1eux.imava"
        val mockResolver = mockk<android.content.ContentResolver>(relaxed = true)
        every { mockResolver.openInputStream(any()) } returns null
        every { mockContext.contentResolver } returns mockResolver
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        tempDir.deleteRecursively()
        unmockkAll()
    }

    @Test
    fun testShareMedia_emptyList_doesNothing() = runBlocking {
        SharingUtils.shareMedia(mockContext, emptyList())
        verify(exactly = 0) { mockContext.startActivity(any()) }
    }

    @Test
    fun testShareMedia_publicVideo_usesZeroCopyDirectUri() = runBlocking {
        val contentUri = mockk<Uri>(relaxed = true)
        every { contentUri.scheme } returns "content"
        every { contentUri.toString() } returns "content://media/external/video/media/1001"

        val videoItem = MediaItem.Video(
            id = 1001L,
            uri = contentUri,
            path = "/storage/emulated/0/DCIM/Camera/VID_4K.mp4",
            mimeType = "video/mp4",
            dateTaken = 1700000000000L,
            size = 1024L * 1024L * 800L, // 800MB 4K video
            width = 3840,
            height = 2160,
            durationMs = 60000L,
            bucketId = 1L,
            bucketName = "Camera"
        )

        val intentSlot = slot<Intent>()
        every { mockContext.startActivity(capture(intentSlot)) } returns Unit

        mockkStatic(Intent::class)
        val mockChooser = mockk<Intent>(relaxed = true)
        every { Intent.createChooser(any(), any()) } returns mockChooser

        SharingUtils.shareMedia(mockContext, listOf(videoItem), SharePrivacyMode.STRIP_ALL)

        verify(atLeast = 1) { Intent.createChooser(any(), any()) }
        verify(atLeast = 1) { mockChooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        assertTrue(tempDir.listFiles().isNullOrEmpty())
    }

    @Test
    fun testNormalizeMimeType_fixesJpgAndInfersFromExtension() {
        assertEquals("image/jpeg", SharingUtils.normalizeMimeType("image/jpg", "a.jpg"))
        assertEquals("image/jpeg", SharingUtils.normalizeMimeType("application/octet-stream", "/DCIM/IMG_1.JPG"))
        assertEquals("image/png", SharingUtils.normalizeMimeType("", "/Pictures/screen.PNG"))
        assertEquals("image/webp", SharingUtils.normalizeMimeType("image/*", "/Download/sticker.webp"))
        assertEquals("video/mp4", SharingUtils.normalizeMimeType("*/*", "/Movies/clip.MP4"))
    }

    @Test
    fun testResolveShareIntentType_handlesHomogeneousAndMixedBatches() {
        assertEquals("image/jpeg", SharingUtils.resolveShareIntentType(listOf("image/jpg")))
        assertEquals("image/jpeg", SharingUtils.resolveShareIntentType(listOf("image/jpeg", "image/jpg")))
        assertEquals("image/*", SharingUtils.resolveShareIntentType(listOf("image/jpeg", "image/png")))
        assertEquals("video/*", SharingUtils.resolveShareIntentType(listOf("video/mp4", "video/webm")))
        assertEquals("*/*", SharingUtils.resolveShareIntentType(listOf("image/jpeg", "video/mp4")))
    }

    @Test
    fun testSanitizeShareFileName_lowercasesAndFixesExtensionAndUnsafeChars() {
        assertEquals(
            "0_42_My_Photo_1.jpg",
            SharingUtils.sanitizeShareFileName(0, 42L, "/storage/emulated/0/DCIM/My Photo #1.JPG", "image/jpeg")
        )
        assertEquals(
            "1_99_download.webp",
            SharingUtils.sanitizeShareFileName(1, 99L, "/storage/emulated/0/Download/download.jpg", "image/webp")
        )
        assertEquals(
            "2_7_noext.png",
            SharingUtils.sanitizeShareFileName(2, 7L, "/storage/emulated/0/Pictures/noext", "image/png")
        )
        assertTrue(SharingUtils.hasLowercaseKnownImageExtension("/DCIM/IMG_1.jpg"))
        assertFalse(SharingUtils.hasLowercaseKnownImageExtension("/DCIM/IMG_1.JPG"))
        assertFalse(SharingUtils.hasLowercaseKnownImageExtension("/DCIM/noext"))
    }

    @Test
    fun testDetectImageMimeFromHeader_detectsCommonImageFormats() {
        assertEquals("image/jpeg", SharingUtils.detectImageMimeFromHeader(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals("image/png", SharingUtils.detectImageMimeFromHeader(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)))
        assertEquals("image/gif", SharingUtils.detectImageMimeFromHeader("GIF89a".toByteArray(Charsets.US_ASCII)))
        assertEquals("image/webp", SharingUtils.detectImageMimeFromHeader("RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("image/heic", SharingUtils.detectImageMimeFromHeader("\u0000\u0000\u0000\u0018ftypheic".toByteArray(Charsets.ISO_8859_1)))
        assertEquals("image/avif", SharingUtils.detectImageMimeFromHeader("\u0000\u0000\u0000\u0018ftypavif".toByteArray(Charsets.ISO_8859_1)))
        assertNull(SharingUtils.detectImageMimeFromHeader(byteArrayOf(0x01, 0x02, 0x03, 0x04)))
    }

    @Test
    fun testExifWritableMime_onlyAllowsJpegPngWebp() {
        assertTrue(ExifSanitizerUtil.isExifWritableMime("image/jpeg"))
        assertTrue(ExifSanitizerUtil.isExifWritableMime("image/jpg"))
        assertTrue(ExifSanitizerUtil.isExifWritableMime("image/png"))
        assertTrue(ExifSanitizerUtil.isExifWritableMime("image/webp"))
        assertFalse(ExifSanitizerUtil.isExifWritableMime("image/gif"))
        assertFalse(ExifSanitizerUtil.isExifWritableMime("image/heic"))
        assertFalse(ExifSanitizerUtil.isExifWritableMime("image/x-adobe-dng"))
        assertFalse(ExifSanitizerUtil.isExifWritableMime("video/mp4"))
    }

    @Test
    fun testVideoSanitizableMimeAndCoordinateHelpers() {
        assertTrue(ExifSanitizerUtil.isVideoSanitizableMime("video/mp4"))
        assertTrue(ExifSanitizerUtil.isVideoSanitizableMime("video/quicktime"))
        assertTrue(ExifSanitizerUtil.isVideoSanitizableMime("video/3gpp"))
        assertFalse(ExifSanitizerUtil.isVideoSanitizableMime("video/x-matroska"))
        assertFalse(ExifSanitizerUtil.isVideoSanitizableMime("video/webm"))

        val parsed = ExifSanitizerUtil.parseIso6709Location("+37.4219-122.0840+015.2/")
        assertEquals(37.4219, parsed!!.first, 0.0001)
        assertEquals(-122.0840, parsed.second, 0.0001)
        assertNull(ExifSanitizerUtil.parseIso6709Location("invalid"))

        val (fLat, fLon) = ExifSanitizerUtil.fuzzCoordinates(37.4219, -122.0840)
        assertTrue(fLat in -89.9..89.9)
        assertTrue(fLon in -179.9..179.9)
    }

    @Test
    fun testVaultCacheManager_clearCachePreservesShareCache() {
        val vaultCache = File(tempDir, "vault_cache").apply { mkdirs() }
        val vaultItem = File(vaultCache, "decrypted_1.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val sharedImages = File(tempDir, "shared_images/share_1").apply { mkdirs() }
        val sharedCopy = File(sharedImages, "0_1_photo.jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        VaultCacheManager.clearCache(mockContext)
        assertFalse("vault_cache should be cleared on lock", vaultItem.exists())
        assertTrue("shared_images must survive ON_STOP lock for receiving app", sharedCopy.exists())

        VaultCacheManager.clearShareCache(mockContext)
        assertFalse("clearShareCache should remove staged share files", sharedCopy.exists())
    }
}
