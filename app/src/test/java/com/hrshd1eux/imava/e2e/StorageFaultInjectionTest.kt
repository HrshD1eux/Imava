package com.hrshd1eux.imava.e2e

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.util.CollageMakerUtil
import com.hrshd1eux.imava.core.util.ExifSanitizerUtil
import com.hrshd1eux.imava.core.util.ImageCompressor
import com.hrshd1eux.imava.core.util.MotionPhotoUtil
import com.hrshd1eux.imava.core.util.VaultCacheManager
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.core.util.VideoMuterUtil
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import javax.crypto.KeyGenerator

/**
 * Fault-injection suite verifying that MediaStore write failures, null streams,
 * stuck IS_PENDING=0 updates, IO errors mid-stream, and rename failures NEVER
 * leave orphaned rows, report false success, or destroy source media.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StorageFaultInjectionTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var baseContext: Context

    @Before
    fun setUp() {
        baseContext = ApplicationProvider.getApplicationContext()
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        VaultCrypto.testSecretKey = kg.generateKey()
    }

    @After
    fun tearDown() {
        VaultCrypto.testSecretKey = null
    }

    private fun wrap(resolver: ContentResolver): Context =
        object : ContextWrapper(baseContext) {
            override fun getContentResolver(): ContentResolver = resolver
        }

    private fun validJpegFile(name: String): File {
        val file = tmp.newFile(name)
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bmp.recycle()
        return file
    }

    private fun throwingOutputStream(): OutputStream = object : OutputStream() {
        override fun write(b: Int) {
            throw IOException("Simulated ENOSPC disk full")
        }
    }

    private fun photoItem(id: Long, file: File): MediaItem.Photo = MediaItem.Photo(
        id = id,
        uri = Uri.fromFile(file),
        path = file.absolutePath,
        mimeType = "image/jpeg",
        dateTaken = 1_700_000_000_000L,
        size = file.length(),
        width = 64,
        height = 64,
        bucketId = 1L,
        bucketName = "Camera"
    )

    @Test
    fun imageCompressor_whenOpenOutputStreamNull_returnsNullAndDeletesOrphanRow() = runTest {
        val srcFile = validJpegFile("comp_null.jpg")
        val insertedUri = Uri.parse("content://media/external/images/media/700")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.openInputStream(any()) } answers { srcFile.inputStream() }
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } returns null

        val result = ImageCompressor.compressToTargetKb(wrap(resolver), photoItem(700L, srcFile), 100)
        assertNull("ImageCompressor must NOT return a URI when openOutputStream is null!", result)
        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
        assertTrue("Original source file must remain intact!", srcFile.exists())
    }

    @Test
    fun imageCompressor_whenPendingUpdateReturnsZero_returnsNullAndDeletesPendingRow() = runTest {
        val srcFile = validJpegFile("comp_pending.jpg")
        val insertedUri = Uri.parse("content://media/external/images/media/701")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.openInputStream(any()) } answers { srcFile.inputStream() }
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } answers { ByteArrayOutputStream() }
        every { resolver.update(insertedUri, any(), null, null) } returns 0

        val result = ImageCompressor.compressToTargetKb(wrap(resolver), photoItem(701L, srcFile), 100)
        assertNull("ImageCompressor must NOT succeed when IS_PENDING=0 fails!", result)
        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
    }

    @Test
    fun collageMakerSave_whenOpenOutputStreamNull_returnsNullAndDeletesOrphanRow() = runTest {
        val insertedUri = Uri.parse("content://media/external/images/media/702")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } returns null
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)

        val result = CollageMakerUtil.saveCollage(wrap(resolver), bmp)
        bmp.recycle()
        assertNull("CollageMakerUtil.saveCollage must return null when stream is null!", result)
        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
    }

    @Test
    fun collageMakerSave_whenDiskFullMidWrite_returnsNullAndDeletesOrphanRow() = runTest {
        val insertedUri = Uri.parse("content://media/external/images/media/703")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } answers { throwingOutputStream() }
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)

        val result = CollageMakerUtil.saveCollage(wrap(resolver), bmp)
        bmp.recycle()
        assertNull(result)
        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
    }

    @Test
    fun motionPhotoSaveExtractedFrame_whenPendingUpdateFails_returnsNullAndDeletesRow() = runTest {
        val insertedUri = Uri.parse("content://media/external/images/media/704")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } answers { ByteArrayOutputStream() }
        every { resolver.update(insertedUri, any(), null, null) } returns 0
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)

        val result = MotionPhotoUtil.saveExtractedFrame(wrap(resolver), bmp, "test")
        bmp.recycle()
        assertNull("saveExtractedFrame must fail when IS_PENDING=0 update returns 0!", result)
        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
    }

    @Test
    fun motionPhotoExportVideo_whenOpenOutputStreamNull_returnsNullAndDeletesRow() = runTest {
        val fakeVid = tmp.newFile("motion.mp4").apply { writeBytes(ByteArray(128) { 1 }) }
        val insertedUri = Uri.parse("content://media/external/video/media/705")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } returns null

        val result = MotionPhotoUtil.exportMotionVideo(wrap(resolver), fakeVid, "motion")
        assertNull(result)
        verify(exactly = 1) { resolver.delete(insertedUri, null, null) }
        assertTrue("Original video file must stay intact!", fakeVid.exists())
    }

    @Test
    fun exifSanitizerExportCleanCopy_whenOpenOutputStreamNull_neverPublishesPendingRow() = runTest {
        val srcFile = validJpegFile("sanitize_src.jpg")
        val insertedUri = Uri.parse("content://media/external/images/media/706")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.insert(any(), any()) } returns insertedUri
        every { resolver.openOutputStream(insertedUri) } returns null
        val item = MediaItem.Photo(
            id = 706L,
            uri = Uri.fromFile(srcFile),
            path = srcFile.absolutePath,
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = srcFile.length(),
            width = 64,
            height = 64,
            bucketId = 1L,
            bucketName = "Camera"
        )

        val cleaned = ExifSanitizerUtil.exportCleanCopy(wrap(resolver), item)
        // Must either delete the pending row on failure OR fall back safely, NEVER call IS_PENDING=0 on null stream!
        verify(exactly = 0) { resolver.update(insertedUri, any(), null, null) }
        verify(atLeast = 1) { resolver.delete(insertedUri, null, null) }
        assertTrue("Source file must NEVER be deleted by exportCleanCopy!", srcFile.exists())
        // Clean up fallback file if created
        cleaned?.delete()
    }

    @Test
    fun vaultCacheManager_decryptsToValidFile_andNeverDeletesEncryptedSource() {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(512)
        val vaultDir = File(baseContext.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_888")
        FileOutputStream(vaultFile).use { VaultCrypto.encrypt(ByteArrayInputStream(payload), it) }
        val entity = MediaMetadataEntity(
            mediaId = 888L,
            isHidden = true,
            vaultPath = vaultFile.absolutePath,
            mimeType = "image/jpeg"
        )

        val cached = VaultCacheManager.getDecryptedFile(baseContext, entity)
        assertNotNull(cached)
        assertTrue(cached!!.exists() && cached.length() == payload.size.toLong())
        assertTrue("Encrypted vault source must never be deleted when decrypting cache!", vaultFile.exists())
        VaultCacheManager.clearCache(baseContext)
    }

    @Test
    fun deleteAlbum_bothKeepAndDeleteBranches_neverCallDeleteRecursivelyInMainViewModel() {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "app/src/main/java/com/hrshd1eux/imava").isDirectory }
            ?: error("Could not locate repo root")
        val vmFile = File(repoRoot, "app/src/main/java/com/hrshd1eux/imava/ui/MainViewModel.kt")
        val source = vmFile.readText()
        assertFalse(
            "MainViewModel.kt must NEVER use blind dir.deleteRecursively() on user album directories!",
            source.contains("deleteRecursively(")
        )
    }

    @Test
    fun webDavConfig_doesNotBlockUiThreadInWebDavSettingsDialog() {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "app/src/main/java/com/hrshd1eux/imava").isDirectory }
            ?: error("Could not locate repo root")
        val dialogSrc = File(repoRoot, "app/src/main/java/com/hrshd1eux/imava/ui/settings/WebDavSettingsDialog.kt").readText()
        assertFalse(
            "WebDavSettingsDialog must call getSyncedIdsAsync instead of blocking getSyncedIds() on main thread!",
            dialogSrc.contains("WebDavConfigManager.getSyncedIds(")
        )
        assertFalse(
            "WebDavSettingsDialog must call clearSyncedIdsAsync instead of blocking clearSyncedIds() on main thread!",
            dialogSrc.contains("WebDavConfigManager.clearSyncedIds(")
        )
    }

    @Test
    fun mediaStoreWriteHelpers_neverLeaveSilentOpenOutputStreamSafeCall() {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "app/src/main/java/com/hrshd1eux/imava").isDirectory }
            ?: error("Could not locate repo root")
        val srcRoot = File(repoRoot, "app/src/main/java/com/hrshd1eux/imava")
        val hardened = listOf(
            "core/util/ImageCompressor.kt",
            "core/util/ExifSanitizerUtil.kt",
            "core/util/AudioExtractor.kt",
            "core/util/CollageMakerUtil.kt",
            "core/util/VideoFrameExtractor.kt",
            "core/util/VideoMuterUtil.kt",
            "core/util/VideoTrimmer.kt",
            "core/util/MotionPhotoUtil.kt",
            "core/util/PdfConverter.kt",
            "core/p2p/ImavaDropServer.kt",
            "data/repository/MediaRepositoryImpl.kt"
        )
        val unsafePattern = Regex("""openOutputStream\([^)]*\)\?\.use""")
        val hits = hardened.flatMap { rel ->
            File(srcRoot, rel).readLines().mapIndexedNotNull { idx, line ->
                if (unsafePattern.containsMatchIn(line)) "$rel:${idx + 1}: ${line.trim()}" else null
            }
        }
        assertTrue(
            "Found unchecked openOutputStream(...)?.use in hardened files:\n${hits.joinToString("\n")}",
            hits.isEmpty()
        )
    }
}
