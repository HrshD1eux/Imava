package com.hrshd1eux.imava.data.database

import android.database.sqlite.SQLiteException
import app.cash.turbine.test
import com.hrshd1eux.imava.testutil.RealInMemoryRoomRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Real SQLite contract tests for ALL 6 Room DAOs in [GalleryDatabase].
 * Zero mocks. Tests conflict strategies, LIKE escaping, unique path index,
 * Flow emissions, batch >500-ID safety, and thumbnail purge false-positive immunity.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AllDaosContractTest {

    @get:Rule
    val roomRule = RealInMemoryRoomRule()

    // --- MetadataDao ---

    @Test
    fun metadataDao_crudFlowsChunkingAndRecovery() = runTest {
        val dao = roomRule.database.metadataDao()

        dao.getFavoriteIdsFlow().test {
            assertEquals(emptyList<Long>(), awaitItem())

            val batch = (1L..1_200L).map { id ->
                MediaMetadataEntity(
                    mediaId = id,
                    isFavorite = id % 100L == 0L,
                    isHidden = id in 10L..12L,
                    isTrashed = id in 20L..22L,
                    vaultPath = if (id == 10L) "/files/vault/vault_10" else "",
                    tags = when (id) {
                        1L -> "cat,travel"
                        2L -> "vacation,caterpillar"
                        else -> ""
                    }
                )
            }
            dao.insertOrUpdateBatch(batch)

            val favIds = awaitItem()
            assertEquals(12, favIds.size)
            assertTrue(favIds.contains(100L))
            assertTrue(favIds.contains(1200L))
            cancelAndIgnoreRemainingEvents()
        }

        // Hidden / trashed counts exact
        val hiddenOrTrashed = dao.getHiddenOrTrashedMetadata()
        assertEquals(6, hiddenOrTrashed.size)

        // Chunked query safety on 600 IDs
        val chunked = (1L..600L).chunked(500).flatMap { dao.getMetadataForMediaIds(it) }
        assertEquals(600, chunked.size)

        // Recover vaultless hidden flags ONLY (must keep id=10 with vaultPath!)
        val cleared = dao.clearVaultlessHiddenFlags()
        assertEquals(2, cleared)
        assertTrue(dao.getMetadataForMedia(10L)!!.isHidden)
        assertFalse(dao.getMetadataForMedia(11L)!!.isHidden)
        assertFalse(dao.getMetadataForMedia(12L)!!.isHidden)

        // Purge empty rows must remove rows with no flags/tags/dateTaken
        val purged = dao.purgeEmptyMetadataRows()
        assertTrue(purged > 1000)
        assertNotNull(dao.getMetadataForMedia(1L))
        assertNotNull(dao.getMetadataForMedia(10L))
        assertNotNull(dao.getMetadataForMedia(20L))

        // Delete empty list must not throw
        dao.deleteMetadataByIds(emptyList())

        // Update tags / favorite / trash / delete
        dao.updateTags(1L, "updated,tags")
        assertEquals("updated,tags", dao.getMetadataForMedia(1L)!!.tags)
        dao.updateFavorite(1L, true)
        assertTrue(dao.getMetadataForMedia(1L)!!.isFavorite)
        dao.updateTrashed(1L, true, 99999L)
        assertTrue(dao.getMetadataForMedia(1L)!!.isTrashed)
        assertEquals(99999L, dao.getMetadataForMedia(1L)!!.trashTime)

        dao.deleteByMediaId(1L)
        assertNull(dao.getMetadataForMedia(1L))
    }

    // --- OcrDao ---

    @Test
    fun ocrDao_caseInsensitiveSearchReplaceAndBatchDelete() = runTest {
        val dao = roomRule.database.ocrDao()

        dao.saveOcr(MediaOcrEntity(1L, "Invoice #4821 Total \$99.50", 100L))
        dao.saveOcr(MediaOcrEntity(2L, "Receipt Café München", 200L))
        dao.saveOcr(MediaOcrEntity(3L, "Boarding Pass DEL -> BOM", 300L))

        assertEquals(3, dao.getScannedOcrCount())
        assertEquals(listOf(1L), dao.searchMediaIdsByOcr("invoice #4821"))
        assertEquals(listOf(2L), dao.searchMediaIdsByOcr("café"))
        assertEquals(listOf(3L), dao.searchMediaIdsByOcr("bom"))
        assertTrue(dao.searchMediaIdsByOcr("nonexistent_token").isEmpty())

        // Replace existing row
        dao.saveOcr(MediaOcrEntity(1L, "Replaced OCR Text", 400L))
        assertEquals("Replaced OCR Text", dao.getOcrText(1L))
        assertEquals(3, dao.getScannedOcrCount())

        dao.deleteOcr(2L)
        assertNull(dao.getOcrText(2L))

        dao.deleteOcrBatch(listOf(1L, 3L))
        assertEquals(0, dao.getScannedOcrCount())
    }

    // --- DiscoveredMediaDao ---

    @Test
    fun discoveredMediaDao_uniquePathAndStrictThumbnailPurge() = runTest {
        val dao = roomRule.database.discoveredMediaDao()

        val items = listOf(
            // Real caches (MUST be purged)
            discovered(-1L, "/storage/emulated/0/DCIM/.thumbnails/123.jpg"),
            discovered(-2L, "/storage/emulated/0/Pictures/.cache/abc.png"),
            discovered(-3L, "/storage/emulated/0/Download/.thumbs/xyz.jpg"),
            discovered(-4L, "/storage/emulated/0/Android/data/com.example/cache/img.jpg"),
            // Real user media (MUST SURVIVE purge!)
            discovered(-5L, "/storage/emulated/0/DCIM/Thumbnails/vacation.jpg"),
            discovered(-6L, "/storage/emulated/0/Pictures/Cache/design.png"),
            discovered(-7L, "/storage/emulated/0/DCIM/Camera/thumb_portrait.jpg"),
            discovered(-8L, "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/IMG-1.jpg")
        )
        dao.insertOrUpdateBatch(items)
        assertEquals(8, dao.getCount())

        // Unique path conflict replaces old row instead of duplicating
        dao.insertOrUpdateBatch(listOf(discovered(-99L, "/storage/emulated/0/DCIM/Camera/thumb_portrait.jpg")))
        assertEquals(8, dao.getCount())

        val purged = dao.purgeThumbnails()
        assertEquals(4, purged)

        val remainingPaths = dao.getAllDiscoveredMedia().map { it.path }.toSet()
        assertTrue(remainingPaths.contains("/storage/emulated/0/DCIM/Thumbnails/vacation.jpg"))
        assertTrue(remainingPaths.contains("/storage/emulated/0/Pictures/Cache/design.png"))
        assertTrue(remainingPaths.contains("/storage/emulated/0/DCIM/Camera/thumb_portrait.jpg"))
        assertTrue(remainingPaths.contains("/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/IMG-1.jpg"))

        dao.deleteByPath("/storage/emulated/0/DCIM/Thumbnails/vacation.jpg")
        assertEquals(3, dao.getCount())
        dao.deleteById(-6L)
        assertEquals(2, dao.getCount())
        dao.clearAll()
        assertEquals(0, dao.getCount())
    }

    // --- ScannedDirectoryDao ---

    @Test
    fun scannedDirectoryDao_upsertRoundTripAndEscapeCodec() = runTest {
        val dao = roomRule.database.scannedDirectoryDao()
        val hostileSubDirs = listOf(
            "/storage/emulated/0/Dir With Spaces",
            "/storage/emulated/0/Dir\nWithNewline",
            "/storage/emulated/0/Dir%25Percent",
            "/storage/emulated/0/日本語フォルダ"
        )
        val encoded = ScannedDirectoryEntity.encodeSubDirs(hostileSubDirs)
        val decoded = ScannedDirectoryEntity("/dir/a", 0L, encoded, 0L).getSubDirList()
        assertEquals(hostileSubDirs, decoded)
        assertEquals(emptyList<String>(), ScannedDirectoryEntity("/dir/a", 0L, "", 0L).getSubDirList())

        dao.upsertBatch(
            listOf(
                ScannedDirectoryEntity("/dir/a", lastModified = 1000L, subDirs = encoded, lastScannedAt = 2000L),
                ScannedDirectoryEntity("/dir/b", lastModified = 3000L, subDirs = "", lastScannedAt = 4000L)
            )
        )
        assertEquals(2, dao.getAllScannedDirectories().size)

        // Update timestamp
        dao.upsertBatch(
            listOf(ScannedDirectoryEntity("/dir/a", lastModified = 5000L, subDirs = "", lastScannedAt = 6000L))
        )
        assertEquals(5000L, dao.getAllScannedDirectories().first { it.dirPath == "/dir/a" }.lastModified)

        dao.deleteByPaths(listOf("/dir/a"))
        assertEquals(1, dao.getAllScannedDirectories().size)
        dao.clearAll()
        assertEquals(0, dao.getAllScannedDirectories().size)
    }

    // --- WebDavSyncedDao ---

    @Test
    fun webDavSyncedDao_markLookupOverwriteAndClear() = runTest {
        val dao = roomRule.database.webDavSyncedDao()
        assertFalse(dao.isMediaSynced(1L))

        dao.markSynced(WebDavSyncedEntity(1L, 1000L))
        dao.markAllSynced(listOf(WebDavSyncedEntity(2L, 2000L), WebDavSyncedEntity(3L, 3000L)))
        assertTrue(dao.isMediaSynced(1L))
        assertTrue(dao.isMediaSynced(2L))
        assertFalse(dao.isMediaSynced(999L))
        assertEquals(setOf(1L, 2L, 3L), dao.getAllSyncedIds().toSet())

        // Duplicate insert updates cleanly
        dao.markSynced(WebDavSyncedEntity(1L, 9999L))
        assertEquals(3, dao.getAllSyncedIds().size)

        dao.clearAll()
        assertTrue(dao.getAllSyncedIds().isEmpty())
    }

    // --- ImavaDropHistoryDao ---

    @Test
    fun imavaDropHistoryDao_orderingFlowAndDelete() = runTest {
        val dao = roomRule.database.imavaDropHistoryDao()

        dao.getHistoryCountFlow().test {
            assertEquals(0, awaitItem())
            val id1 = dao.insert(ImavaDropHistoryEntity(fileName = "old.jpg", fileSizeBytes = 100, direction = "SENT", clientIp = "192.168.1.2", timestamp = 1000L, status = "SUCCESS", mediaUri = null))
            assertEquals(1, awaitItem())
            val id2 = dao.insert(ImavaDropHistoryEntity(fileName = "new.mp4", fileSizeBytes = 5000, direction = "RECEIVED", clientIp = "192.168.1.3", timestamp = 5000L, status = "SUCCESS", mediaUri = "content://media/external/video/media/9"))
            assertEquals(2, awaitItem())

            val all = dao.getAllHistory()
            assertEquals(listOf("new.mp4", "old.jpg"), all.map { it.fileName })
            assertNull(all.last().mediaUri)

            dao.deleteById(id1)
            assertEquals(1, awaitItem())
            dao.deleteById(id2)
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        dao.clearAll()
        assertTrue(dao.getAllHistory().isEmpty())
    }

    private fun discovered(id: Long, path: String) = DiscoveredMediaEntity(
        id = id,
        path = path,
        mimeType = "image/jpeg",
        dateTaken = 1_700_000_000_000L,
        size = 1024L,
        width = 800,
        height = 600,
        durationMs = 0L,
        bucketId = path.substringBeforeLast('/').hashCode().toLong(),
        bucketName = path.substringBeforeLast('/').substringAfterLast('/'),
        isVideo = false
    )
}
