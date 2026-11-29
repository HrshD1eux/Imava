package com.hrshd1eux.imava.data.media

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import com.hrshd1eux.imava.data.database.DiscoveredMediaDao
import com.hrshd1eux.imava.data.database.DiscoveredMediaEntity
import com.hrshd1eux.imava.data.database.ScannedDirectoryDao
import com.hrshd1eux.imava.data.database.ScannedDirectoryEntity
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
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

class SmartDeepScanGatingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeDiscoveredMediaDao : DiscoveredMediaDao {
        val items = linkedMapOf<Long, DiscoveredMediaEntity>()

        override suspend fun getAllDiscoveredMedia(): List<DiscoveredMediaEntity> =
            items.values.sortedByDescending { it.dateTaken }

        override suspend fun getDiscoveredMediaByBucket(bucketId: Long): List<DiscoveredMediaEntity> =
            items.values.filter { it.bucketId == bucketId }.sortedByDescending { it.dateTaken }

        override suspend fun insertOrUpdateBatch(items: List<DiscoveredMediaEntity>) {
            items.forEach { this.items[it.id] = it }
        }

        override suspend fun deleteById(id: Long) {
            items.remove(id)
        }

        override suspend fun deleteByPath(path: String) {
            items.entries.removeIf { it.value.path == path }
        }

        override suspend fun deleteByIds(ids: List<Long>) {
            ids.forEach { items.remove(it) }
        }

        override suspend fun purgeThumbnails(): Int {
            val before = items.size
            items.entries.removeIf {
                val p = it.value.path.replace('\\', '/').lowercase()
                p.contains("/.thumbnails/") || p.contains("/thumbnails/") || p.contains("/.cache/") || p.contains("/cache/")
            }
            return before - items.size
        }

        override suspend fun getCount(): Int = items.size

        override suspend fun clearAll() {
            items.clear()
        }
    }

    private class FakeScannedDirectoryDao : ScannedDirectoryDao {
        val dirs = linkedMapOf<String, ScannedDirectoryEntity>()

        override suspend fun getAllScannedDirectories(): List<ScannedDirectoryEntity> =
            dirs.values.toList()

        override suspend fun upsertBatch(directories: List<ScannedDirectoryEntity>) {
            directories.forEach { dirs[it.dirPath] = it }
        }

        override suspend fun deleteByPaths(paths: List<String>) {
            paths.forEach { dirs.remove(it) }
        }

        override suspend fun clearAll() {
            dirs.clear()
        }
    }

    private lateinit var mockContext: Context
    private lateinit var fakeMediaDao: FakeDiscoveredMediaDao
    private lateinit var fakeDirDao: FakeScannedDirectoryDao
    private lateinit var dataSource: MediaStoreDataSource

    @Before
    fun setUp() {
        mockkStatic(Uri::class)
        every { Uri.fromFile(any()) } answers {
            val file = firstArg<File>()
            val mockUri = mockk<Uri>(relaxed = true)
            every { mockUri.scheme } returns "file"
            every { mockUri.path } returns file.absolutePath
            every { mockUri.toString() } returns "file://${file.absolutePath}"
            mockUri
        }
        every { Uri.parse(any()) } answers {
            val raw = firstArg<String>()
            val mockUri = mockk<Uri>(relaxed = true)
            every { mockUri.scheme } returns if (raw.startsWith("file://")) "file" else "content"
            every { mockUri.path } returns raw.removePrefix("file://")
            every { mockUri.toString() } returns raw
            mockUri
        }

        mockkStatic(MediaScannerConnection::class)
        every { MediaScannerConnection.scanFile(any(), any(), any(), any()) } returns Unit

        mockContext = mockk(relaxed = true)
        fakeMediaDao = FakeDiscoveredMediaDao()
        fakeDirDao = FakeScannedDirectoryDao()
        dataSource = MediaStoreDataSource(mockContext, fakeMediaDao, fakeDirDao)
    }

    @After
    fun tearDown() {
        unmockkStatic(MediaScannerConnection::class)
        unmockkStatic(Uri::class)
    }

    private fun createValidMediaFile(dir: File, name: String): File {
        dir.mkdirs()
        val f = File(dir, name)
        f.writeBytes(ByteArray(2048) { 1 }) // Must be > 1024 bytes
        return f
    }

    @Test
    fun testIncrementalScan_skipsUnchangedDirsAndPreservesCachedItems() = runBlocking {
        val root = tempFolder.newFolder("storage")
        val waSent = File(root, "WhatsApp/Media/WhatsApp Images/Sent")
        val tgImages = File(root, "Telegram/Telegram Images")
        createValidMediaFile(waSent, "sent_1.jpg")
        createValidMediaFile(tgImages, "tg_1.jpg")

        val res1 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(2, res1.newCount)
        assertEquals(2, res1.totalCount)
        assertEquals(2, fakeMediaDao.getCount())
        assertTrue(fakeDirDao.dirs.isNotEmpty())

        val initialScanTimes = fakeDirDao.dirs.mapValues { it.value.lastScannedAt }
        Thread.sleep(25)

        val res2 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(0, res2.newCount)
        assertEquals(2, res2.totalCount)
        assertEquals(2, dataSource.getSecondaryDiskMedia().size)
        assertEquals(2, fakeMediaDao.getCount())

        // Unchanged directories must NOT be re-scanned (lastScannedAt unchanged)
        for ((dirPath, oldTime) in initialScanTimes) {
            assertEquals("Directory $dirPath should have been skipped", oldTime, fakeDirDao.dirs[dirPath]?.lastScannedAt)
        }
    }

    @Test
    fun testIncrementalScan_detectsNestedChildChangeEvenWhenAncestorsHaveSameMtime() = runBlocking {
        val root = tempFolder.newFolder("storage_nested")
        val wa = File(root, "WhatsApp")
        val media = File(wa, "Media")
        val waImages = File(media, "WhatsApp Images")
        val waSent = File(waImages, "Sent")
        val ig = File(root, "Instagram")

        createValidMediaFile(waSent, "old.jpg")
        createValidMediaFile(ig, "ig_1.jpg")

        // Fix timestamps cleanly before scan 1
        root.setLastModified(100_000L)
        wa.setLastModified(100_000L)
        media.setLastModified(100_000L)
        waImages.setLastModified(100_000L)
        waSent.setLastModified(100_000L)
        ig.setLastModified(100_000L)

        val res1 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(2, res1.newCount)
        assertEquals(2, res1.totalCount)

        val igCanonical = ig.canonicalPath
        val igScannedBefore = fakeDirDao.dirs[igCanonical]!!.lastScannedAt

        Thread.sleep(25)

        // Add new file inside nested Sent folder, simulate POSIX/FUSE by keeping ancestor mtimes unchanged
        val newFile = createValidMediaFile(waSent, "new_sent.jpg")
        waSent.setLastModified(200_000L)
        waImages.setLastModified(100_000L)
        media.setLastModified(100_000L)
        wa.setLastModified(100_000L)
        root.setLastModified(100_000L)
        ig.setLastModified(100_000L)

        val res2 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(1, res2.newCount)
        assertEquals(3, res2.totalCount)
        assertTrue(dataSource.getSecondaryDiskMedia().any { it.path == newFile.canonicalPath })
        // Sibling unchanged folder must remain skipped
        assertEquals(igScannedBefore, fakeDirDao.dirs[igCanonical]?.lastScannedAt)
    }

    @Test
    fun testForceFullScan_revisitsAllUnchangedDirectories() = runBlocking {
        val root = tempFolder.newFolder("storage_force")
        val waSent = File(root, "WhatsApp/Sent")
        createValidMediaFile(waSent, "force_1.jpg")
        root.setLastModified(100_000L)
        waSent.setLastModified(100_000L)

        dataSource.scanDirectoriesInternal(listOf(root))
        val sentCanonical = waSent.canonicalPath
        val timeBefore = fakeDirDao.dirs[sentCanonical]!!.lastScannedAt

        Thread.sleep(25)
        val resForced = dataSource.scanDirectoriesInternal(listOf(root), forceFullScan = true)
        assertEquals(0, resForced.newCount)
        assertEquals(1, resForced.totalCount)
        assertTrue(fakeDirDao.dirs[sentCanonical]!!.lastScannedAt > timeBefore)
    }

    @Test
    fun testDeletedDirectory_prunedFromScannedDirsAndDiscoveredMedia() = runBlocking {
        val root = tempFolder.newFolder("storage_prune")
        val waSent = File(root, "WhatsApp/Sent")
        val tg = File(root, "Telegram")
        createValidMediaFile(waSent, "keep.jpg")
        val tgFile = createValidMediaFile(tg, "gone.jpg")

        val res1 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(2, res1.totalCount)
        val tgCanonical = tg.canonicalPath
        assertTrue(fakeDirDao.dirs.containsKey(tgCanonical))

        assertTrue(tgFile.delete())
        assertTrue(tg.delete())
        root.setLastModified(root.lastModified() + 5000L)

        val res2 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(1, res2.totalCount)
        assertEquals(1, fakeMediaDao.getCount())
        assertFalse(fakeDirDao.dirs.containsKey(tgCanonical))
    }

    @Test
    fun testMediaStoreIndexedFileInSkippedDir_dedupedOnIncrementalScan() = runBlocking {
        val root = tempFolder.newFolder("storage_dedup")
        val waSent = File(root, "WhatsApp/Sent")
        val file = createValidMediaFile(waSent, "indexed_later.jpg")
        root.setLastModified(100_000L)
        waSent.setLastModified(100_000L)

        val res1 = dataSource.scanDirectoriesInternal(listOf(root))
        assertEquals(1, res1.totalCount)

        // Same directory timestamps, but OS MediaStore now indexes the path
        val res2 = dataSource.scanDirectoriesInternal(
            roots = listOf(root),
            mediaStorePaths = setOf(file.canonicalPath)
        )
        assertEquals(0, res2.totalCount)
        assertEquals(0, fakeMediaDao.getCount())
    }

    @Test
    fun testZeroIoBoot_ensureDiscoveredMediaLoadedTrustsDbAndStripsThumbnailsInMemory() = runBlocking {
        fakeMediaDao.insertOrUpdateBatch(
            listOf(
                DiscoveredMediaEntity(
                    id = 101L,
                    path = "/nonexistent/WhatsApp/Media/WhatsApp Images/Sent/wa_boot.jpg",
                    mimeType = "image/jpeg",
                    dateTaken = 5000L,
                    size = 4096L,
                    bucketId = 10L,
                    bucketName = "WhatsApp Images Sent"
                ),
                DiscoveredMediaEntity(
                    id = 102L,
                    path = "/nonexistent/DCIM/.thumbnails/thumb_99.jpg",
                    mimeType = "image/jpeg",
                    dateTaken = 4000L,
                    size = 2048L,
                    bucketId = 20L,
                    bucketName = "Thumbnails"
                )
            )
        )

        val coldSource = MediaStoreDataSource(mockContext, fakeMediaDao, fakeDirDao)
        // Constructor must NOT perform synchronous DB/disk loading
        assertTrue(coldSource.getSecondaryDiskMedia().isEmpty())

        coldSource.ensureDiscoveredMediaLoaded()
        val loaded = coldSource.getSecondaryDiskMedia()
        // Trusts DB without File.exists() check, while stripping thumbnail paths purely in memory
        assertEquals(1, loaded.size)
        assertEquals(101L, loaded[0].id)
    }

    @Test
    fun testScannedDirectoryEntity_subDirsEncodingRoundTrip() {
        val paths = listOf(
            "/storage/emulated/0/WhatsApp/Media/WhatsApp Images",
            "/storage/emulated/0/Special%20Folder/100% done",
            "/storage/emulated/0/Telegram"
        )
        val encoded = ScannedDirectoryEntity.encodeSubDirs(paths)
        val decoded = ScannedDirectoryEntity("/storage/emulated/0", 123L, encoded).getSubDirList()
        assertEquals(paths, decoded)
        assertEquals(emptyList<String>(), ScannedDirectoryEntity("/storage/emulated/0", 123L, "").getSubDirList())
    }
}
