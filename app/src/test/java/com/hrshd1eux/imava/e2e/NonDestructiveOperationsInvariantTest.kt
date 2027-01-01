package com.hrshd1eux.imava.e2e

import android.content.ContentResolver
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.util.AppLockManager
import com.hrshd1eux.imava.core.util.VaultCacheManager
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.core.util.SharingUtils
import com.hrshd1eux.imava.core.util.SharePrivacyMode
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.repository.MediaRepositoryImpl
import com.hrshd1eux.imava.testutil.RealInMemoryRoomRule
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.SortOrder
import com.hrshd1eux.imava.ui.albums.AlbumStateHolder
import com.hrshd1eux.imava.ui.vault.VaultStateHolder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.crypto.KeyGenerator

/**
 * Ruthless non-destructive data-safety invariant suite.
 *
 * Proves (or EXPOSES with hard failures!) whether copy, move, edit, share, vault
 * hide/restore, favorites, tags, rename, and album visibility operations ever delete
 * user media, lose metadata, or make moved photos vanish from the Photos timeline.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NonDestructiveOperationsInvariantTest {

    @get:Rule
    val roomRule = RealInMemoryRoomRule()

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var baseContext: Context
    private lateinit var dataSource: MediaStoreDataSource
    private lateinit var repo: MediaRepositoryImpl
    private lateinit var albumDirA: File
    private lateinit var albumDirB: File

    @Before
    fun setUp() {
        baseContext = ApplicationProvider.getApplicationContext()
        baseContext.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        baseContext.getSharedPreferences("album_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        baseContext.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        baseContext.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppLockManager.clearCacheForTesting()

        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        VaultCrypto.testSecretKey = kg.generateKey()

        albumDirA = tmp.newFolder("Pictures", "AlbumA")
        albumDirB = tmp.newFolder("Pictures", "AlbumB")

        dataSource = MediaStoreDataSource(
            context = baseContext,
            discoveredMediaDao = roomRule.database.discoveredMediaDao(),
            scannedDirectoryDao = roomRule.database.scannedDirectoryDao()
        )
        repo = MediaRepositoryImpl(
            context = baseContext,
            mediaStoreDataSource = dataSource,
            metadataDao = roomRule.database.metadataDao(),
            ocrDao = roomRule.database.ocrDao()
        )

        mockkStatic(MediaScannerConnection::class)
        every { MediaScannerConnection.scanFile(any(), any(), any(), any()) } answers {
            val paths = secondArg<Array<String>>()
            val cb = arg<MediaScannerConnection.OnScanCompletedListener?>(3)
            paths.forEach { p -> cb?.onScanCompleted(p, null) }
        }
    }

    @After
    fun tearDown() {
        unmockkStatic(MediaScannerConnection::class)
        VaultCrypto.testSecretKey = null
        AppLockManager.clearCacheForTesting()
    }

    private fun realPhotoFile(dir: File, name: String, id: Long, payload: ByteArray): Pair<File, MediaItem.Photo> {
        val file = File(dir, name).apply { writeBytes(payload) }
        val photo = MediaItem.Photo(
            id = id,
            uri = Uri.fromFile(file),
            path = file.absolutePath,
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = payload.size.toLong(),
            width = 640,
            height = 480,
            bucketId = dir.canonicalPath.lowercase().hashCode().toLong(),
            bucketName = dir.name
        )
        return file to photo
    }

    private fun contextWithResolver(resolver: ContentResolver): Context =
        object : ContextWrapper(baseContext) {
            override fun getContentResolver(): ContentResolver = resolver
        }

    // ── 1. COPY ────────────────────────────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun copyToAlbum_neverDeletesOrAltersSource_andCreatesIdenticalCopy() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(512)
        val (srcFile, photo) = realPhotoFile(albumDirA, "orig.jpg", 10L, payload)
        roomRule.database.metadataDao().insertOrUpdate(
            MediaMetadataEntity(mediaId = 10L, isFavorite = true, tags = "family", originalPath = srcFile.absolutePath)
        )
        repo.overrideAllFilesAccessForTesting = true

        val res = repo.moveOrCopyMedia(baseContext, listOf(photo), albumDirB, isCopy = true, onProgress = null)
        assertTrue(res.isSuccess)
        assertEquals(1, res.getOrThrow().successCount)

        // Source MUST remain untouched byte-for-byte + metadata untouched
        assertTrue("COPY deleted source file!", srcFile.exists())
        assertArrayEquals("COPY mutated source bytes!", payload, srcFile.readBytes())
        val meta = roomRule.database.metadataDao().getMetadataForMedia(10L)
        assertNotNull("COPY deleted source metadata!", meta)
        assertTrue(meta!!.isFavorite)
        assertEquals("family", meta.tags)

        // Destination MUST exist, be non-empty, and remain a valid JPEG (stampExifDatesOnFile inserts APP1 0xFF 0xE1 EXIF header)
        val dstFile = File(albumDirB, "orig.jpg")
        assertTrue("COPY did not create destination file!", dstFile.exists())
        val dstBytes = dstFile.readBytes()
        assertTrue("COPY destination is empty or truncated!", dstBytes.size >= payload.size)
        assertEquals(0xFF.toByte(), dstBytes[0])
        assertEquals(0xD8.toByte(), dstBytes[1])
        assertEquals(0xFF.toByte(), dstBytes[2])
    }

    @Test(timeout = 15_000L)
    fun copyToAlbum_whenDestinationIsNotADirectory_neverDeletesSource() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(256)
        val (srcFile, photo) = realPhotoFile(albumDirA, "safe.jpg", 11L, payload)
        // Regular file blocks mkdirs() at the same path
        val blockingFile = File(tmp.root, "not_a_dir").apply { writeText("blocker") }
        repo.overrideAllFilesAccessForTesting = true

        val res = repo.moveOrCopyMedia(baseContext, listOf(photo), blockingFile, isCopy = true, onProgress = null)
        assertTrue(res.isSuccess)
        assertEquals(1, res.getOrThrow().failedCount)
        assertTrue("Failed COPY deleted source file!", srcFile.exists())
        assertArrayEquals(payload, srcFile.readBytes())
    }

    // ── 2. MOVE ────────────────────────────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun moveToAlbum_sameFolder_isNoOpAndNeverDeletesSource() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(256)
        val (srcFile, photo) = realPhotoFile(albumDirA, "stay.jpg", 12L, payload)
        repo.overrideAllFilesAccessForTesting = true

        val res = repo.moveOrCopyMedia(baseContext, listOf(photo), albumDirA, isCopy = false, onProgress = null)
        assertTrue(res.isSuccess)
        assertTrue("Same-folder MOVE deleted source file!", srcFile.exists())
        assertArrayEquals(payload, srcFile.readBytes())
    }

    @Test(timeout = 15_000L)
    fun moveToAlbum_whenDestinationWriteFails_neverDeletesSource() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(256)
        val (srcFile, photo) = realPhotoFile(albumDirA, "keep.jpg", 13L, payload)
        val blockingFile = File(tmp.root, "blocked_dest").apply { writeText("blocker") }
        repo.overrideAllFilesAccessForTesting = true

        val res = repo.moveOrCopyMedia(baseContext, listOf(photo), blockingFile, isCopy = false, onProgress = null)
        assertTrue(res.isSuccess)
        assertEquals(1, res.getOrThrow().failedCount)
        assertTrue("Failed MOVE deleted source file!", srcFile.exists())
        assertArrayEquals(payload, srcFile.readBytes())
    }

    @Test(timeout = 15_000L)
    fun moveToAlbum_whenScopedStorageDeleteDenied_preservesSourceAndReportsFailedDelete() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(384)
        val srcUri = Uri.parse("content://media/external/images/media/14")
        val photo = MediaItem.Photo(
            id = 14L,
            uri = srcUri,
            path = "/nonexistent/scoped/source_14.jpg", // forces content:// read & delete path
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = payload.size.toLong(),
            width = 100,
            height = 100,
            bucketId = 1L,
            bucketName = "Camera"
        )
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.openInputStream(srcUri) } answers { ByteArrayInputStream(payload) }
        every { resolver.openAssetFileDescriptor(srcUri, "r") } returns mockk {
            every { length } returns payload.size.toLong()
            every { close() } returns Unit
        }
        every { resolver.insert(any(), any()) } returns null
        every { resolver.delete(srcUri, null, null) } returns 0 // Scoped Storage denies deletion

        val wrapped = contextWithResolver(resolver)
        val localRepo = MediaRepositoryImpl(wrapped, dataSource, roomRule.database.metadataDao(), roomRule.database.ocrDao())
        localRepo.overrideAllFilesAccessForTesting = false

        val res = localRepo.moveOrCopyMedia(wrapped, listOf(photo), albumDirB, isCopy = false, onProgress = null).getOrThrow()
        assertEquals("Denied source delete MUST be reported in failedDeleteItems!", 1, res.failedDeleteItems.size)
        val dst = File(albumDirB, "source_14.jpg")
        assertTrue("Destination MUST exist and be verified!", dst.exists())
        val dstBytes = dst.readBytes()
        assertTrue("Destination bytes empty or truncated!", dstBytes.size >= payload.size)
        assertEquals(0xFF.toByte(), dstBytes[0])
        assertEquals(0xD8.toByte(), dstBytes[1])
        assertEquals(0xFF.toByte(), dstBytes[2])
    }

    @Test(timeout = 15_000L)
    fun moveToNoMediaAlbum_stillAppearsInPhotosTimeline() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(320)
        val (srcFile, photo) = realPhotoFile(albumDirA, "moved_nomedia.jpg", 15L, payload)
        val noMediaAlbum = tmp.newFolder("Pictures", "PrivateAlbum").apply {
            File(this, ".nomedia").createNewFile()
        }
        repo.overrideAllFilesAccessForTesting = true

        val res = repo.moveOrCopyMedia(baseContext, listOf(photo), noMediaAlbum, isCopy = false, onProgress = null).getOrThrow()
        assertEquals(1, res.successCount)
        assertFalse(srcFile.exists())
        val movedFile = File(noMediaAlbum, "moved_nomedia.jpg")
        assertTrue(movedFile.exists())
        val movedBytes = movedFile.readBytes()
        assertTrue("Moved JPEG is empty or truncated!", movedBytes.size >= payload.size)
        assertEquals(0xFF.toByte(), movedBytes[0])
        assertEquals(0xD8.toByte(), movedBytes[1])
        assertEquals(0xFF.toByte(), movedBytes[2])

        // Photos tab (bucketId == null) MUST include the moved photo
        val photosTab = repo.loadMediaPaged(limit = Int.MAX_VALUE, offset = 0, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        assertTrue(
            "Moved photo vanished from Photos timeline! Found: ${photosTab.map { it.path }}",
            photosTab.any { it.path == movedFile.absolutePath }
        )
    }

    @Test(timeout = 15_000L)
    fun moveToNoMediaAlbum_mustPreserveFavoriteAndTagsMetadata() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(320)
        val (srcFile, photo) = realPhotoFile(albumDirA, "fav_move.jpg", 16L, payload)
        val noMediaAlbum = tmp.newFolder("Pictures", "NoMediaFavs").apply {
            File(this, ".nomedia").createNewFile()
        }
        roomRule.database.metadataDao().insertOrUpdate(
            MediaMetadataEntity(
                mediaId = 16L,
                isFavorite = true,
                tags = "keepers,trip",
                originalPath = srcFile.absolutePath
            )
        )
        repo.overrideAllFilesAccessForTesting = true

        repo.moveOrCopyMedia(baseContext, listOf(photo), noMediaAlbum, isCopy = false, onProgress = null).getOrThrow()
        val movedFile = File(noMediaAlbum, "fav_move.jpg")
        assertTrue(movedFile.exists())

        // When target falls back to negative discovered ID, favorite & tags MUST NOT be lost!
        val photosTab = repo.loadMediaPaged(limit = Int.MAX_VALUE, offset = 0, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
        val movedItem = photosTab.firstOrNull { it.path == movedFile.absolutePath }
        assertNotNull("Moved item missing from Photos!", movedItem)
        assertTrue("REAL BUG: Moving photo to unindexed/.nomedia album wiped isFavorite!", movedItem!!.isFavorite)
        assertTrue("REAL BUG: Moving photo to unindexed/.nomedia album wiped tags!", movedItem.tags.contains("keepers"))
    }

    @Test(timeout = 15_000L)
    fun photosVisibility_documentsWhyExcludedOrLockedBucketHidesMovedItems() {
        val albumState = AlbumStateHolder(baseContext)
        val targetBucketId = albumDirB.canonicalPath.lowercase().hashCode().toLong()

        // Excluded bucket hides moved items from Photos (bucketId == null)
        albumState.excludeBucket(targetBucketId)
        assertTrue(albumState.excludedBucketIds.value.contains(targetBucketId.toString()))

        // Locked bucket hides moved items from Photos (bucketId == null)
        AppLockManager.lockAlbum(baseContext, targetBucketId, albumDirB.name, albumDirB.absolutePath)
        val lockSnap = AppLockManager.getLockedSnapshot(baseContext)
        assertTrue(lockSnap.isConfiguredLocked(targetBucketId, albumDirB.name))
    }

    // ── 3. FAVORITES & TAGS ────────────────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun favoritesAndTags_neverDeleteFilesOrClobberOtherMetadata() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(200)
        val (srcFile, photo) = realPhotoFile(albumDirA, "fav.jpg", 20L, payload)

        repo.toggleFavorite(photo)
        repo.updateMediaTags(20L, listOf("dogs", "park"))
        repo.toggleFavorite(photo.copy(isFavorite = true)) // toggle off
        repo.toggleFavoriteBatch(setOf(20L)) // batch toggle on
        repo.bulkUpdateMediaTags(setOf(20L), setOf("summer"), setOf("dogs"))

        assertTrue("Favorite/tag ops deleted file!", srcFile.exists())
        assertArrayEquals(payload, srcFile.readBytes())

        val meta = roomRule.database.metadataDao().getMetadataForMedia(20L)!!
        assertFalse(meta.isHidden)
        assertFalse(meta.isTrashed)
        assertTrue(meta.isFavorite)
        assertTrue(meta.tags.contains("park"))
        assertTrue(meta.tags.contains("summer"))
        assertFalse(meta.tags.contains("dogs"))
    }

    // ── 4. VAULT HIDE / RESTORE / EDIT ─────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun vaultHide_whenInputStreamUnreadable_neverDeletesOriginalOrInsertsCorruptMeta() = runBlocking {
        val photo = MediaItem.Photo(
            id = 30L,
            uri = Uri.parse("content://media/external/images/media/30"),
            path = "/nonexistent/unreadable_30.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = 100L,
            width = 10,
            height = 10,
            bucketId = 1L,
            bucketName = "Camera"
        )
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.openInputStream(photo.uri) } returns null

        val wrapped = contextWithResolver(resolver)
        val localRepo = MediaRepositoryImpl(wrapped, dataSource, roomRule.database.metadataDao(), roomRule.database.ocrDao())

        val threw = runCatching { localRepo.toggleHidden(wrapped, photo, isDecoy = false) }.isFailure
        assertTrue("Expected IOException when stream is null!", threw)
        io.mockk.verify(exactly = 0) { resolver.delete(any(), any(), any()) }
        assertEquals(null, roomRule.database.metadataDao().getMetadataForMedia(30L))
    }

    @Test(timeout = 15_000L)
    fun vaultHide_whenOriginalDeleteDenied_keepsEncryptedVaultAndOriginalIntact() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(400)
        val srcUri = Uri.parse("content://media/external/images/media/31")
        val photo = MediaItem.Photo(
            id = 31L,
            uri = srcUri,
            path = "/nonexistent/protected_31.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = payload.size.toLong(),
            width = 100,
            height = 100,
            bucketId = 1L,
            bucketName = "Camera"
        )
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.openInputStream(srcUri) } answers { ByteArrayInputStream(payload) }
        every { resolver.delete(srcUri, null, null) } returns 0 // denied without user approval

        val wrapped = contextWithResolver(resolver)
        val localRepo = MediaRepositoryImpl(wrapped, dataSource, roomRule.database.metadataDao(), roomRule.database.ocrDao())

        val result = runCatching { localRepo.toggleHidden(wrapped, photo, isDecoy = false) }
        assertTrue("Expected SecurityException when original cannot be deleted yet!", result.exceptionOrNull() is SecurityException)

        val meta = roomRule.database.metadataDao().getMetadataForMedia(31L)
        assertNotNull("Encrypted vault metadata must exist!", meta)
        assertTrue("Encrypted vault file must exist!", File(meta!!.vaultPath).exists())
        assertTrue("Encrypted vault file must be non-empty!", File(meta.vaultPath).length() > 0L)
    }

    @Test(timeout = 15_000L)
    fun vaultRestore_whenOpenOutputStreamReturnsNull_mustNeverDeleteVaultFile() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(400)
        val vaultDir = File(baseContext.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_32")
        FileOutputStream(vaultFile).use { VaultCrypto.encrypt(ByteArrayInputStream(payload), it) }
        val entity = MediaMetadataEntity(
            mediaId = 32L,
            isHidden = true,
            originalPath = File(albumDirA, "secret_32.jpg").absolutePath,
            vaultPath = vaultFile.absolutePath,
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L
        )
        roomRule.database.metadataDao().insertOrUpdate(entity)

        val fakeTargetUri = Uri.parse("content://media/external/images/media/999")
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.insert(any(), any()) } returns fakeTargetUri
        every { resolver.openOutputStream(fakeTargetUri) } returns null // simulates MediaStore write failure!

        val wrapped = contextWithResolver(resolver)
        val localRepo = MediaRepositoryImpl(wrapped, dataSource, roomRule.database.metadataDao(), roomRule.database.ocrDao())

        val hiddenPhoto = MediaItem.Photo(
            id = 32L,
            uri = Uri.parse("vault://32"),
            path = vaultFile.absolutePath,
            mimeType = "image/jpeg",
            dateTaken = entity.dateTaken,
            size = payload.size.toLong(),
            width = 100,
            height = 100,
            isHidden = true,
            bucketId = 0L,
            bucketName = "Vault"
        )

        runCatching { localRepo.toggleHidden(wrapped, hiddenPhoto, isDecoy = false) }

        // CRITICAL DATA-LOSS CHECK: if openOutputStream returned null, vaultFile MUST NOT BE DELETED!
        assertTrue(
            "CRITICAL DATA LOSS BUG: Vault restore deleted encrypted vaultFile even though openOutputStream returned null!",
            vaultFile.exists() && vaultFile.length() > 0L
        )
        assertNotNull(
            "CRITICAL DATA LOSS BUG: Vault restore deleted Room metadata row even though nothing was decrypted!",
            roomRule.database.metadataDao().getMetadataForMedia(32L)
        )
    }

    @Test(timeout = 15_000L)
    fun saveEditedVaultPhoto_neverDeletesOriginalVaultItem() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(400)
        val vaultDir = File(baseContext.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_33")
        FileOutputStream(vaultFile).use { VaultCrypto.encrypt(ByteArrayInputStream(payload), it) }
        val entity = MediaMetadataEntity(
            mediaId = 33L,
            isHidden = true,
            originalPath = "secret_33.jpg",
            vaultPath = vaultFile.absolutePath,
            mimeType = "image/jpeg"
        )
        roomRule.database.metadataDao().insertOrUpdate(entity)
        val hiddenPhoto = MediaItem.Photo(
            id = 33L,
            uri = Uri.parse("vault://33"),
            path = vaultFile.absolutePath,
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = payload.size.toLong(),
            width = 16,
            height = 16,
            isHidden = true,
            bucketId = 0L,
            bucketName = "Vault"
        )

        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val ok = repo.saveEditedVaultPhoto(baseContext, hiddenPhoto, bmp)
        assertTrue(ok)
        assertTrue("Editing vault photo deleted original encrypted file!", vaultFile.exists())
        assertNotNull("Editing vault photo deleted original DB row!", roomRule.database.metadataDao().getMetadataForMedia(33L))
        assertTrue("Expected at least 2 vault entries (original + edited copy)!", roomRule.database.metadataDao().getHiddenMetadata().size >= 2)
    }

    // ── 5. SHARE & CACHE CLEAR ─────────────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun shareAndDecoyClear_neverDeleteOriginalOrEncryptedVaultFiles() = kotlinx.coroutines.test.runTest {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(300)
        val (srcFile, _) = realPhotoFile(albumDirA, "share_me.jpg", 40L, payload)
        val vaultDir = File(baseContext.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_41")
        FileOutputStream(vaultFile).use { VaultCrypto.encrypt(ByteArrayInputStream(payload), it) }

        val shareDir = File(baseContext.cacheDir, "shared_images").apply { mkdirs() }
        val shareCopy = File(shareDir, "out_copy.jpg").apply { writeBytes(payload) }

        // Test sanitization on a share copy (same contract as SharingUtils): original must stay untouched
        val sanitized = File(shareDir, "sanitized_40.jpg")
        srcFile.copyTo(sanitized, overwrite = true)
        com.hrshd1eux.imava.core.util.ExifSanitizerUtil.stripMetadata(sanitized)
        assertTrue("Share sanitization deleted original file!", srcFile.exists())
        assertArrayEquals("Share sanitization modified original bytes!", payload, srcFile.readBytes())
        assertTrue("Sanitized share copy missing!", sanitized.exists() && sanitized.length() > 0L)

        val vaultState = VaultStateHolder()
        vaultState.unlockVault()
        vaultState.unlockDecoyVault(baseContext)
        assertTrue("Switching to decoy deleted encrypted vault file!", vaultFile.exists())
        assertTrue("Switching to decoy killed active outbound share copy!", shareCopy.exists())
    }

    // ── 6. RENAME ──────────────────────────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun renameMedia_whenResolverRefusesAndFileMissing_neverDeletesMetadata() = runBlocking {
        val photo = MediaItem.Photo(
            id = 50L,
            uri = Uri.parse("content://media/external/images/media/50"),
            path = "/nonexistent/missing_50.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1_700_000_000_000L,
            size = 100L,
            width = 10,
            height = 10,
            bucketId = 1L,
            bucketName = "Camera"
        )
        roomRule.database.metadataDao().insertOrUpdate(
            MediaMetadataEntity(mediaId = 50L, isFavorite = true, tags = "precious", originalPath = photo.path)
        )
        val resolver = mockk<ContentResolver>(relaxed = true)
        every { resolver.update(photo.uri, any(), null, null) } returns 0

        val wrapped = contextWithResolver(resolver)
        val localRepo = MediaRepositoryImpl(wrapped, dataSource, roomRule.database.metadataDao(), roomRule.database.ocrDao())

        val ok = localRepo.renameMedia(wrapped, photo, "new_name.jpg")
        assertFalse(ok)
        val meta = roomRule.database.metadataDao().getMetadataForMedia(50L)
        assertNotNull("Failed rename deleted metadata!", meta)
        assertTrue(meta!!.isFavorite)
        assertEquals("precious", meta.tags)
    }

    // ── 7. STATIC SOURCE GUARDRAIL ─────────────────────────────────────────────

    @Test(timeout = 15_000L)
    fun nonDestructiveSourceFiles_containNoUnexpectedPermanentMediaDeleteCalls() {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "app/src/main/java/com/hrshd1eux/imava").isDirectory }
            ?: error("Could not locate repo root")
        val srcRoot = File(repoRoot, "app/src/main/java/com/hrshd1eux/imava")
        val protectedFiles = listOf(
            "ui/editor/PhotoEditorScreen.kt",
            "ui/editor/PhotoEditPipeline.kt",
            "core/util/LosslessRotationUtil.kt",
            "core/util/PdfConverter.kt",
            "core/util/CollageMakerUtil.kt",
            "core/util/WallpaperUtil.kt",
            "core/util/PrintUtil.kt",
            "core/p2p/ImavaDropServer.kt"
        )
        val forbidden = Regex("""\b(contentResolver\.delete|resolver\.delete|shredFile|deleteRecursively|deleteMetadataPermanently)\s*\(""")
        val violations = mutableListOf<String>()
        for (rel in protectedFiles) {
            val file = File(srcRoot, rel)
            if (!file.exists()) continue
            file.readLines().forEachIndexed { idx, line ->
                val isNewOutputRollback =
                    (rel == "core/p2p/ImavaDropServer.kt" && line.contains("targetUri?.let")) ||
                    (rel == "core/util/PdfConverter.kt" && line.contains("delete(docUri")) ||
                    (rel == "core/util/CollageMakerUtil.kt" && line.contains("delete(targetUri"))
                if (forbidden.containsMatchIn(line) && !isNewOutputRollback) {
                    violations.add("$rel:${idx + 1}: ${line.trim()}")
                }
            }
        }
        assertTrue(
            "Non-destructive source files must NEVER call permanent media delete APIs:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    @Test(timeout = 15_000L)
    fun rollbackPendingVaultHide_deletesVaultCopyButPreservesFavoritesAndTags() = runBlocking {
        val payload = TestMediaFixtures.minimalJpegHeaderBytes(256)
        val vaultDir = File(baseContext.filesDir, "vault").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_60")
        val metaFile = File(vaultDir, "vault_60.meta")
        FileOutputStream(vaultFile).use { VaultCrypto.encrypt(ByteArrayInputStream(payload), it) }
        metaFile.writeText("sidecar")
        roomRule.database.metadataDao().insertOrUpdate(
            MediaMetadataEntity(
                mediaId = 60L,
                isFavorite = true,
                isHidden = true,
                tags = "family,holiday",
                vaultPath = vaultFile.absolutePath,
                originalPath = File(albumDirA, "keep_meta.jpg").absolutePath
            )
        )

        repo.rollbackPendingVaultHide(60L)

        assertFalse("Pending vault copy should be cleaned up on cancel!", vaultFile.exists())
        assertFalse("Pending vault sidecar should be cleaned up on cancel!", metaFile.exists())
        val meta = roomRule.database.metadataDao().getMetadataForMedia(60L)
        assertNotNull("Cancelling vault hide must NOT wipe user metadata row!", meta)
        assertFalse(meta!!.isHidden)
        assertEquals("", meta.vaultPath)
        assertTrue("Cancelling vault hide wiped isFavorite!", meta.isFavorite)
        assertEquals("family,holiday", meta.tags)
    }

    @Test(timeout = 15_000L)
    fun deleteAlbumKeepMedia_neverCallsDeleteRecursivelyInSource() {
        val repoRoot = listOf(File("."), File(".."))
            .firstOrNull { File(it, "app/src/main/java/com/hrshd1eux/imava").isDirectory }
            ?: error("Could not locate repo root")
        val vmFile = File(repoRoot, "app/src/main/java/com/hrshd1eux/imava/ui/MainViewModel.kt")
        val lines = vmFile.readLines()
        val startIdx = lines.indexOfFirst { it.contains("fun deleteAlbum(") }
        assertTrue("Could not find deleteAlbum in MainViewModel.kt", startIdx >= 0)
        val body = lines.subList(startIdx, minOf(lines.size, startIdx + 170)).joinToString("\n")
        val keepBranch = body.substringAfter("var canRemoveEmptyDirs = true", missingDelimiterValue = "")
            .substringBefore("HapticUtil.performSuccess", missingDelimiterValue = "")
        assertTrue("Could not isolate deleteAlbum(deleteMedia = false) branch", keepBranch.isNotBlank())
        assertFalse(
            "deleteAlbum(deleteMedia = false) must NEVER call deleteRecursively()!",
            keepBranch.contains("deleteRecursively(")
        )
        assertTrue(
            "deleteAlbum(deleteMedia = false) must verify directory is empty before deleting!",
            keepBranch.contains("listFiles().isNullOrEmpty()")
        )
    }
}
