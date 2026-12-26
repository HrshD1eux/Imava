package com.hrshd1eux.imava.core.util

import android.content.ContentResolver
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import com.hrshd1eux.imava.data.model.MediaItem
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaFileOperationHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var context: Context
    private lateinit var contentResolver: ContentResolver

    @Before
    fun setUp() {
        filesDir = tempFolder.newFolder("app_files")
        contentResolver = mockk(relaxed = true)
        context = mockk(relaxed = true)
        every { context.filesDir } returns filesDir
        every { context.contentResolver } returns contentResolver
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun makePhoto(
        id: Long = 101L,
        uri: Uri = mockUri("content", MediaStore.AUTHORITY, "content://media/external/images/media/$id"),
        path: String = File(tempFolder.root, "IMG_$id.jpg").absolutePath
    ) = MediaItem.Photo(
        id = id,
        uri = uri,
        path = path,
        mimeType = "image/jpeg",
        dateTaken = 1_700_000_000_000L,
        size = 128L,
        width = 100,
        height = 100
    )

    private fun mockUri(scheme: String, authority: String?, text: String): Uri {
        val uri = mockk<Uri>(relaxed = true)
        every { uri.scheme } returns scheme
        every { uri.authority } returns authority
        every { uri.toString() } returns text
        return uri
    }

    @Test
    fun getMediaProviderUri_keepsExistingMediaStoreUri() {
        val uri = mockUri("content", MediaStore.AUTHORITY, "content://media/external/images/media/42")
        val item = makePhoto(id = 42L, uri = uri)

        assertEquals(uri, MediaFileOperationHelper.getMediaProviderUri(item))
    }

    @Test
    fun getMediaProviderUri_fallsBackToOriginalUriWhenIdIsNonPositive() {
        val uri = mockUri("file", null, "file:///storage/emulated/0/DCIM/test.jpg")
        val item = makePhoto(id = -5L, uri = uri)

        assertEquals(uri, MediaFileOperationHelper.getMediaProviderUri(item))
    }

    @Test
    fun getMediaProviderUri_positiveIdWithNonMediaStoreUri_fallsBackSafelyWhenStoreUriUnavailable() {
        val uri = mockUri("file", null, "file:///storage/emulated/0/DCIM/test2.jpg")
        val item = makePhoto(id = 42L, uri = uri)

        // Under JVM unit-test stubs MediaStore.*EXTERNAL_CONTENT_URI is null; must not throw NPE.
        assertEquals(uri, MediaFileOperationHelper.getMediaProviderUri(item))
    }

    @Test
    fun isItemMissingFromStorage_returnsFalseForNonEmptyFile_andTrueForZeroByteOrAbsent() {
        val validFile = tempFolder.newFile("valid.jpg").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val zeroByteFile = tempFolder.newFile("empty.jpg")
        val missingFile = File(tempFolder.root, "missing.jpg")

        assertFalse(MediaFileOperationHelper.isItemMissingFromStorage(context, makePhoto(id = 1L, path = validFile.absolutePath)))
        assertTrue(MediaFileOperationHelper.isItemMissingFromStorage(context, makePhoto(id = 2L, path = zeroByteFile.absolutePath)))
        assertTrue(MediaFileOperationHelper.isItemMissingFromStorage(context, makePhoto(id = 3L, path = missingFile.absolutePath)))
    }

    @Test
    fun isItemMissingFromStorage_returnsFalseWhenPhysicalPathAbsentButContentAfdReadable() {
        val afd = mockk<AssetFileDescriptor>(relaxed = true)
        every { afd.length } returns 512L
        val uri = mockUri("content", MediaStore.AUTHORITY, "content://media/external/images/media/77")
        every { contentResolver.openAssetFileDescriptor(uri, "r") } returns afd

        val missingPath = File(tempFolder.root, "scoped_only.jpg").absolutePath
        assertFalse(MediaFileOperationHelper.isItemMissingFromStorage(context, makePhoto(id = 77L, uri = uri, path = missingPath)))
    }

    @Test
    fun moveAndRestorePhysicalTrashCache_roundTripsFileCleanly() {
        mockkStatic(MediaScannerConnection::class)
        every { MediaScannerConnection.scanFile(any(), any(), any(), any()) } returns Unit

        val albumDir = tempFolder.newFolder("DCIM_Test")
        val sourceFile = File(albumDir, "vacation.jpg").apply { writeBytes("jpeg-bytes".toByteArray()) }
        val item = makePhoto(id = 99L, path = sourceFile.absolutePath)

        assertFalse(MediaFileOperationHelper.hasLocalTrashBackup(context, item))

        MediaFileOperationHelper.movePhysicalToTrashCache(context, item)
        assertFalse(sourceFile.exists())
        assertTrue(MediaFileOperationHelper.hasLocalTrashBackup(context, item))

        MediaFileOperationHelper.restorePhysicalFromTrashCache(context, item)
        assertTrue(sourceFile.exists())
        assertEquals("jpeg-bytes", sourceFile.readText())
        assertFalse(MediaFileOperationHelper.hasLocalTrashBackup(context, item))
        verify(atLeast = 1) { MediaScannerConnection.scanFile(context, arrayOf(sourceFile.absolutePath), null, null) }
    }

    @Test
    fun purgePhysicalAndStore_deletesSourceTrashBackupAndMediaStoreRow() = runBlocking {
        mockkStatic(MediaScannerConnection::class)
        every { MediaScannerConnection.scanFile(any(), any(), any(), any()) } returns Unit

        val sourceFile = tempFolder.newFile("secret.jpg").apply { writeBytes(ByteArray(256) { 7 }) }
        val trashDir = MediaFileOperationHelper.getTrashDir(context)!!
        val trashBackup = File(trashDir, "333_secret.jpg").apply { writeBytes(ByteArray(256) { 7 }) }
        val uri = mockUri("content", MediaStore.AUTHORITY, "content://media/external/images/media/333")
        val item = makePhoto(id = 333L, uri = uri, path = sourceFile.absolutePath)

        MediaFileOperationHelper.purgePhysicalAndStore(
            context = context,
            item = item,
            secureShred = true,
            rethrowRecoverable = false
        )

        assertFalse(sourceFile.exists())
        assertFalse(trashBackup.exists())
        verify { contentResolver.delete(uri, null, null) }
        verify { MediaScannerConnection.scanFile(context, arrayOf(sourceFile.absolutePath), null, null) }
    }
}
