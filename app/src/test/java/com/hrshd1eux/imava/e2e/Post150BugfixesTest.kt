package com.hrshd1eux.imava.e2e

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import coil.request.Options
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.FileShredderUtil
import com.hrshd1eux.imava.core.util.MediaFileOperationHelper
import com.hrshd1eux.imava.core.util.PhotoEditorUtils
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.core.util.VaultFetcher
import com.hrshd1eux.imava.data.database.DropHistoryRetention
import com.hrshd1eux.imava.data.database.GalleryDatabase
import com.hrshd1eux.imava.data.database.ImavaDropHistoryEntity
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.database.MetadataDao
import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.repository.MediaRepositoryImpl
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.ui.MainViewModel
import com.hrshd1eux.imava.ui.TrashSortOption
import com.hrshd1eux.imava.ui.common.ExifTimeShiftDialog
import com.hrshd1eux.imava.ui.p2p.ImavaDropHistoryDialog
import com.hrshd1eux.imava.ui.p2p.groupHistoryEntriesByDay
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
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
import java.io.File
import java.util.Calendar
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Post150BugfixesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        VaultCrypto.testSecretKey = keyGen.generateKey()
        context.getSharedPreferences(DropHistoryRetention.PREFS_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @After
    fun tearDown() {
        VaultCrypto.testSecretKey = null
    }

    // ── 1. Photo Editor ultra-wide / panorama sampling (15000x4700 crash fix) ──

    private fun opts(w: Int, h: Int) = BitmapFactory.Options().apply {
        outWidth = w
        outHeight = h
    }

    @Test
    fun photoEditor_calculateInSampleSize_handlesUltraWidePanoramas() {
        // Previously used && instead of ||, so 15000x4700 with req=4096 returned inSampleSize=1 (282 MB bitmap!).
        val sampleWide = PhotoEditorUtils.calculateInSampleSize(opts(15000, 4700), 2048, 2048)
        assertTrue("15000x4700 must be heavily downsampled (got $sampleWide)", sampleWide >= 4)
        assertTrue("Sampled width should be <= 4096", 15000 / sampleWide <= 4096)

        val sampleTall = PhotoEditorUtils.calculateInSampleSize(opts(4700, 15000), 2048, 2048)
        assertTrue("4700x15000 must be heavily downsampled (got $sampleTall)", sampleTall >= 4)
        assertTrue("Sampled height should be <= 4096", 15000 / sampleTall <= 4096)

        val sampleExtreme = PhotoEditorUtils.calculateInSampleSize(opts(20000, 2000), 2048, 2048)
        assertTrue("20000x2000 must be downsampled (got $sampleExtreme)", sampleExtreme >= 8)

        val sampleNormal = PhotoEditorUtils.calculateInSampleSize(opts(4000, 3000), 4000, 4000)
        assertEquals(1, sampleNormal)
    }

    // ── 2. VaultFetcher corrupt-decrypt buffer isolation ──

    @Test
    fun vaultFetcher_corruptEncryptedFile_returnsNullInsteadOfConcatenatedBytes() = runBlocking {
        val corruptFile = tempFolder.newFile("corrupt.vault")
        // Write fake JPEG header followed by random garbage to mimic a failed/truncated encrypted file
        val garbage = ByteArray(1024) { (it * 31 + 7).toByte() }
        corruptFile.writeBytes(garbage)

        val fetcher = VaultFetcher(corruptFile, Options(context))
        val result = fetcher.fetch()
        assertNull("Corrupted non-media vault blob must return null, never mixed ciphertext bytes", result)
    }

    @Test
    fun vaultFetcher_validEncryptedJpeg_decryptsCleanlyWithJpegMimeType() = runBlocking {
        val plainJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) +
            ByteArray(256) { it.toByte() }
        val vaultFile = tempFolder.newFile("valid.vault")
        plainJpeg.inputStream().use { input ->
            vaultFile.outputStream().use { output ->
                VaultCrypto.encrypt(input, output)
            }
        }

        val fetcher = VaultFetcher(vaultFile, Options(context))
        val result = fetcher.fetch()
        assertNotNull("Valid encrypted JPEG must decrypt cleanly", result)
        assertEquals("image/jpeg", result?.mimeType)
        val decoded = result!!.source.source().readByteArray()
        assertTrue("Decrypted bytes must exactly match original plaintext", plainJpeg.contentEquals(decoded))
    }

    @Test
    fun vaultFetcher_fileFactory_interceptsMappedVaultFilesAndRejectsExternalOrMeta() {
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val decoyDir = File(context.filesDir, "decoy_vault").apply { mkdirs() }
        val cacheDir = File(context.cacheDir, "vault_cache").apply { mkdirs() }
        val vaultFile = File(vaultDir, "vault_42").apply { writeBytes(ByteArray(32)) }
        val decoyFile = File(decoyDir, "vault_99").apply { writeBytes(ByteArray(32)) }
        val metaFile = File(vaultDir, "vault_42.meta").apply { writeBytes(ByteArray(32)) }
        val cachedFile = File(cacheDir, "decrypted_42.jpg").apply { writeBytes(ByteArray(32)) }
        val normalFile = tempFolder.newFile("DCIM_IMG_001.jpg").apply { writeBytes(ByteArray(32)) }

        try {
            val fileFactory = VaultFetcher.FileFactory()
            val loader = mockk<coil.ImageLoader>(relaxed = true)
            val opts = Options(context)

            assertNotNull("FileFactory MUST intercept files inside filesDir/vault/", fileFactory.create(vaultFile, opts, loader))
            assertNotNull("FileFactory MUST intercept files inside filesDir/decoy_vault/", fileFactory.create(decoyFile, opts, loader))
            assertNull("FileFactory MUST ignore .meta sidecar files", fileFactory.create(metaFile, opts, loader))
            assertNull("FileFactory MUST ignore vault_cache files", fileFactory.create(cachedFile, opts, loader))
            assertNull("FileFactory MUST ignore normal external photos", fileFactory.create(normalFile, opts, loader))
        } finally {
            vaultFile.delete()
            decoyFile.delete()
            metaFile.delete()
            cachedFile.delete()
        }
    }

    // ── 3. Albums count double-subtraction fix (7 live + 6 stale metadata -> 7) ──

    @Test
    fun repository_getBuckets_ignoresStaleHiddenMetadataNotInLiveMediaIds() = runBlocking {
        val liveIds = (1L..7L).toSet()
        val covers = (1L..4L).map { Uri.parse("content://media/external/images/media/$it") }
        val bucket = BucketInfo(
            id = 100L,
            name = "Vacation",
            count = 7,
            path = "/storage/emulated/0/Pictures/Vacation",
            coverUri = covers.first(),
            fallbackCoverUris = covers,
            mediaIds = liveIds
        )

        val dataSource = mockk<MediaStoreDataSource>(relaxed = true)
        coEvery { dataSource.fetchBuckets() } returns listOf(bucket)

        val staleHiddenMetadata = (500L..505L).map { id ->
            MediaMetadataEntity(mediaId = id, isHidden = true, bucketId = 100L)
        }
        val metadataDao = mockk<MetadataDao>(relaxed = true)
        coEvery { metadataDao.getHiddenOrTrashedMetadata() } returns staleHiddenMetadata

        val repo = MediaRepositoryImpl(context, dataSource, metadataDao)
        val result = repo.getBuckets()

        assertEquals(1, result.size)
        assertEquals("Stale metadata IDs not in live mediaIds must NOT reduce count from 7 to 1", 7, result[0].count)
        assertEquals("Primary cover should remain intact", covers.first(), result[0].coverUri)
    }

    @Test
    fun repository_getBuckets_subtractsOnlyLiveHiddenIdsAndAdvancesCover() = runBlocking {
        val liveIds = (1L..7L).toSet()
        val covers = (1L..4L).map { Uri.parse("content://media/external/images/media/$it") }
        val bucket = BucketInfo(
            id = 100L,
            name = "Vacation",
            count = 7,
            path = "/storage/emulated/0/Pictures/Vacation",
            coverUri = covers.first(),
            fallbackCoverUris = covers,
            mediaIds = liveIds
        )

        val dataSource = mockk<MediaStoreDataSource>(relaxed = true)
        coEvery { dataSource.fetchBuckets() } returns listOf(bucket)

        // IDs 1 and 2 ARE genuinely hidden live items
        val liveHidden = listOf(
            MediaMetadataEntity(mediaId = 1L, isHidden = true, bucketId = 100L),
            MediaMetadataEntity(mediaId = 2L, isTrashed = true, bucketId = 100L)
        )
        val metadataDao = mockk<MetadataDao>(relaxed = true)
        coEvery { metadataDao.getHiddenOrTrashedMetadata() } returns liveHidden

        val repo = MediaRepositoryImpl(context, dataSource, metadataDao)
        val result = repo.getBuckets()

        assertEquals(1, result.size)
        assertEquals("Only the 2 live hidden/trashed IDs should be subtracted (7 - 2 = 5)", 5, result[0].count)
        assertEquals("Cover should advance past hidden IDs 1 and 2 to ID 3", covers[2], result[0].coverUri)
    }

    // ── 4. Imava Drop retention math, Room pruning & day grouping ──

    @Test
    fun dropHistoryRetention_defaultIsMonth1_cutoffsAndPrefsRoundTrip() {
        assertEquals(DropHistoryRetention.MONTH_1, DropHistoryRetention.load(context))
        assertEquals(DropHistoryRetention.MONTH_1, DropHistoryRetention.fromPrefValue("UNKNOWN_VALUE"))

        val now = 1_800_000_000_000L
        assertEquals(now - 7L * 86_400_000L, DropHistoryRetention.WEEK_1.cutoffTimestampMs(now))
        assertEquals(now - 30L * 86_400_000L, DropHistoryRetention.MONTH_1.cutoffTimestampMs(now))
        assertEquals(now - 90L * 86_400_000L, DropHistoryRetention.MONTH_3.cutoffTimestampMs(now))
        assertEquals(now - 180L * 86_400_000L, DropHistoryRetention.MONTH_6.cutoffTimestampMs(now))
        assertEquals(now - 365L * 86_400_000L, DropHistoryRetention.YEAR_1.cutoffTimestampMs(now))
        assertNull(DropHistoryRetention.NEVER.cutoffTimestampMs(now))

        DropHistoryRetention.save(context, DropHistoryRetention.MONTH_6)
        assertEquals(DropHistoryRetention.MONTH_6, DropHistoryRetention.load(context))
    }

    @Test
    fun dropHistoryDao_deleteOlderThan_prunesOnlyExpiredRows() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.imavaDropHistoryDao()
            val now = System.currentTimeMillis()
            val oldTs = now - 45L * 86_400_000L
            val recentTs = now - 2L * 86_400_000L

            dao.insert(ImavaDropHistoryEntity(fileName = "old_photo.jpg", fileSizeBytes = 1000L, direction = ImavaDropHistoryEntity.DIRECTION_SENT, clientIp = "192.168.1.2", timestamp = oldTs))
            dao.insert(ImavaDropHistoryEntity(fileName = "Session started", fileSizeBytes = 0L, direction = ImavaDropHistoryEntity.DIRECTION_EVENT_STARTED, clientIp = "", timestamp = oldTs))
            dao.insert(ImavaDropHistoryEntity(fileName = "recent_video.mp4", fileSizeBytes = 5000L, direction = ImavaDropHistoryEntity.DIRECTION_RECEIVED, clientIp = "192.168.1.5", timestamp = recentTs))

            val cutoff = DropHistoryRetention.MONTH_1.cutoffTimestampMs(now)!!
            val deleted = dao.deleteOlderThan(cutoff)
            assertEquals(2, deleted)

            val remaining = dao.getAllHistory()
            assertEquals(1, remaining.size)
            assertEquals("recent_video.mp4", remaining[0].fileName)
        } finally {
            db.close()
        }
    }

    @Test
    fun groupHistoryEntriesByDay_groupsTodayYesterdayAndOlderDescending() {
        val cal = Calendar.getInstance().apply {
            set(2027, Calendar.JANUARY, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayNoon = cal.timeInMillis
        val yesterdayNoon = todayNoon - 86_400_000L
        val olderNoon = todayNoon - 5L * 86_400_000L

        val entries = listOf(
            ImavaDropHistoryEntity(id = 1, fileName = "old.jpg", fileSizeBytes = 10, direction = ImavaDropHistoryEntity.DIRECTION_SENT, clientIp = "", timestamp = olderNoon),
            ImavaDropHistoryEntity(id = 2, fileName = "yest.jpg", fileSizeBytes = 20, direction = ImavaDropHistoryEntity.DIRECTION_RECEIVED, clientIp = "", timestamp = yesterdayNoon),
            ImavaDropHistoryEntity(id = 3, fileName = "today1.jpg", fileSizeBytes = 30, direction = ImavaDropHistoryEntity.DIRECTION_EVENT_STARTED, clientIp = "", timestamp = todayNoon - 1000L),
            ImavaDropHistoryEntity(id = 4, fileName = "today2.jpg", fileSizeBytes = 40, direction = ImavaDropHistoryEntity.DIRECTION_EVENT_STOPPED, clientIp = "", timestamp = todayNoon)
        )

        val groups = groupHistoryEntriesByDay(entries, todayLabel = "Today", yesterdayLabel = "Yesterday", nowMs = todayNoon)
        assertEquals(3, groups.size)
        assertEquals("Today", groups[0].label)
        assertEquals(listOf(4L, 3L), groups[0].entries.map { it.id })
        assertEquals("Yesterday", groups[1].label)
        assertEquals(listOf(2L), groups[1].entries.map { it.id })
        assertEquals(listOf(1L), groups[2].entries.map { it.id })
    }

    // ── 5. Trash sort options (DATE_DESC/ASC, SIZE_DESC/ASC) ──

    @Test
    fun mainViewModel_sortTrashItems_sortsByDateAndSizeCorrectly() {
        val vm = MainViewModel(context.applicationContext as Application, mockk(relaxed = true), SavedStateHandle())
        val smallNew = MediaItem.Photo(1L, Uri.parse("content://m/1"), "/1.jpg", "image/jpeg", 100L, 1_000L, 100, 100, trashTime = 3000L)
        val largeOld = MediaItem.Video(2L, Uri.parse("content://m/2"), "/2.mp4", "video/mp4", 200L, 900_000_000L, 1920, 1080, 60_000L, trashTime = 1000L)
        val medMid = MediaItem.Photo(3L, Uri.parse("content://m/3"), "/3.jpg", "image/jpeg", 150L, 50_000L, 100, 100, trashTime = 2000L)
        val items = listOf(medMid, smallNew, largeOld)

        assertEquals(listOf(1L, 3L, 2L), vm.sortTrashItems(items, TrashSortOption.DATE_DESC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), vm.sortTrashItems(items, TrashSortOption.DATE_ASC).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), vm.sortTrashItems(items, TrashSortOption.SIZE_DESC).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), vm.sortTrashItems(items, TrashSortOption.SIZE_ASC).map { it.id })
    }

    // ── 6. FileShredderUtil & MediaFileOperationHelper.purgePhysicalAndStore Boolean return ──

    @Test
    fun shredAndPurgePhysicalAndStore_largeMultiMbFile_deletesAndReturnsTrue() = runBlocking {
        val largeFile = tempFolder.newFile("big_movie.mp4")
        largeFile.outputStream().use { out ->
            val chunk = ByteArray(256 * 1024) { 0x5A }
            repeat(12) { out.write(chunk) } // 3 MB
        }
        assertTrue(largeFile.exists())
        assertTrue(FileShredderUtil.shredFile(largeFile))
        assertFalse(largeFile.exists())

        val secondFile = tempFolder.newFile("trash_video.mp4")
        secondFile.writeBytes(ByteArray(128 * 1024) { 0x11 })
        val item = MediaItem.Video(
            id = 99L,
            uri = Uri.fromFile(secondFile),
            path = secondFile.absolutePath,
            mimeType = "video/mp4",
            dateTaken = 1_700_000_000L,
            size = secondFile.length(),
            width = 1280,
            height = 720,
            durationMs = 10_000L
        )
        val purged = MediaFileOperationHelper.purgePhysicalAndStore(context, item, secureShred = true)
        assertTrue("purgePhysicalAndStore must return true when physical file is deleted", purged)
        assertFalse("File must no longer exist on disk", secondFile.exists())
    }

    @Test
    fun shredFile_largeMovieOverThreshold_usesFastEdgeShredWithProgressAndDeletes() = runBlocking {
        val sparseMovie = tempFolder.newFile("huge_movie_300mb.mp4")
        val targetSize = FileShredderUtil.MAX_FULL_SHRED_BYTES + 50L * 1024L * 1024L // 300 MB logical size
        java.io.RandomAccessFile(sparseMovie, "rw").use { raf ->
            raf.setLength(targetSize)
            raf.seek(0L)
            raf.write(byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()))
            raf.seek(targetSize - 16L)
            raf.write("MOOV_INDEX_TAIL!".toByteArray())
        }
        assertEquals(targetSize, sparseMovie.length())

        var maxReportedTotal = 0L
        var lastWritten = 0L
        val ok = FileShredderUtil.shredFile(sparseMovie) { written, total ->
            lastWritten = written
            if (total > maxReportedTotal) maxReportedTotal = total
        }

        assertTrue("Large movie must shred & delete cleanly", ok)
        assertFalse("Large movie file must no longer exist on disk", sparseMovie.exists())
        assertEquals(
            "Files above 250 MB must only overwrite head+tail edge regions (32 MB total), not full 300 MB",
            FileShredderUtil.LARGE_FILE_EDGE_SHRED_BYTES * 2L,
            maxReportedTotal
        )
        assertEquals(maxReportedTotal, lastWritten)
    }

    @Test
    fun purgePhysicalAndStoreDetailed_whenDirectFileDeleteBlockedButMediaStoreDeletes_returnsSuccess() = runBlocking {
        val fakeFile = tempFolder.newFile("scoped_storage_movie.mp4")
        fakeFile.writeBytes(ByteArray(1024) { 0x33 })
        fakeFile.setReadOnly()
        val mediaUri = Uri.parse("content://media/external/video/media/777")
        val item = MediaItem.Video(
            id = 777L,
            uri = mediaUri,
            path = fakeFile.absolutePath,
            mimeType = "video/mp4",
            dateTaken = 1_700_000_000L,
            size = fakeFile.length(),
            width = 1920,
            height = 1080,
            durationMs = 120_000L
        )

        val resolver = mockk<android.content.ContentResolver>(relaxed = true)
        every { resolver.delete(mediaUri, null, null) } answers {
            // Simulate MediaStore actually removing the file on ContentResolver.delete()
            fakeFile.setWritable(true)
            fakeFile.delete()
            1
        }
        val mockCtx = mockk<Context>(relaxed = true)
        every { mockCtx.filesDir } returns tempFolder.newFolder("files_dir_scoped")
        every { mockCtx.contentResolver } returns resolver

        val result = MediaFileOperationHelper.purgePhysicalAndStoreDetailed(
            context = mockCtx,
            item = item,
            secureShred = false,
            rethrowRecoverable = false
        )
        assertTrue("purge must succeed when MediaStore deletes the file even if direct delete didn't run", result.success)
        assertEquals(1, result.mediaStoreDeleted)
        assertNull(result.errorDetail)
    }

    @Test
    fun purgePhysicalAndStoreDetailed_whenMediaStoreThrowsSecurityException_reportsErrorAndNeedsSystemDelete() = runBlocking {
        val mediaUri = Uri.parse("content://media/external/video/media/888")
        val item = MediaItem.Video(
            id = 888L,
            uri = mediaUri,
            path = "/nonexistent/scoped_movie.mp4",
            mimeType = "video/mp4",
            dateTaken = 1_700_000_000L,
            size = 4_000_000_000L,
            width = 3840,
            height = 2160,
            durationMs = 3_600_000L
        )

        val resolver = mockk<android.content.ContentResolver>(relaxed = true)
        every { resolver.delete(mediaUri, null, null) } throws SecurityException("No write access to video 888")
        val mockCtx = mockk<Context>(relaxed = true)
        every { mockCtx.filesDir } returns tempFolder.newFolder("files_dir_sec")
        every { mockCtx.contentResolver } returns resolver

        val result = MediaFileOperationHelper.purgePhysicalAndStoreDetailed(
            context = mockCtx,
            item = item,
            secureShred = false,
            rethrowRecoverable = false
        )
        assertFalse("purge must NOT report success when MediaStore threw SecurityException", result.success)
        assertTrue("purge should request OS createDeleteRequest escalation", result.needsSystemDelete)
        assertTrue("errorDetail should preserve SecurityException message", result.errorDetail?.contains("No write access") == true)
    }

    // ── 7. UI Regression: ExifTimeShiftDialog single-line labels on small phones ──

    private fun assertSingleLine(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true)
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("Expected text layout for '$text'", layouts.isNotEmpty())
        assertEquals("'$text' MUST fit on exactly 1 line", 1, layouts.first().lineCount)
    }

    @Test
    fun exifTimeShiftDialog_smallPhone_keepsSetExactDateAndBackwardSingleLine() {
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.SMALL_PHONE) {
                ExifTimeShiftDialog(selectedCount = 3, onDismiss = {}, onConfirm = { _, _ -> })
            }
        }
        composeRule.waitForIdle()

        assertSingleLine(context.getString(R.string.shift_relative))
        assertSingleLine(context.getString(R.string.set_exact_date))
        assertSingleLine(context.getString(R.string.direction_forward))
        assertSingleLine(context.getString(R.string.direction_backward))
    }

    @Test
    fun exifTimeShiftDialog_smallPhoneLargeFont_keepsSetExactDateAndBackwardSingleLine() {
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.SMALL_PHONE_LARGE_FONT) {
                ExifTimeShiftDialog(selectedCount = 3, onDismiss = {}, onConfirm = { _, _ -> })
            }
        }
        composeRule.waitForIdle()

        assertSingleLine(context.getString(R.string.shift_relative))
        assertSingleLine(context.getString(R.string.set_exact_date))
        assertSingleLine(context.getString(R.string.direction_forward))
        assertSingleLine(context.getString(R.string.direction_backward))
    }

    // ── 8. UI Regression: ImavaDropHistoryDialog day groups, Activity chip & retention picker ──

    @Test
    @Config(qualifiers = "w412dp-h915dp-xxhdpi")
    fun imavaDropHistoryDialog_showsGroupedDaysActivityFilterAndRetentionPicker() {
        GalleryDatabase.resetInstanceForTesting()
        val db = GalleryDatabase.getInstance(context)
        val dao = db.imavaDropHistoryDao()
        val now = System.currentTimeMillis()
        runBlocking {
            dao.clearAll()
            dao.insert(ImavaDropHistoryEntity(fileName = "Session started (http://192.168.1.5:8765)", fileSizeBytes = 0L, direction = ImavaDropHistoryEntity.DIRECTION_EVENT_STARTED, clientIp = "192.168.1.5", timestamp = now))
            dao.insert(ImavaDropHistoryEntity(fileName = "IMG_TODAY.jpg", fileSizeBytes = 4096L, direction = ImavaDropHistoryEntity.DIRECTION_SENT, clientIp = "192.168.1.8", timestamp = now - 5_000L))
            dao.insert(ImavaDropHistoryEntity(fileName = "IMG_YEST.jpg", fileSizeBytes = 8192L, direction = ImavaDropHistoryEntity.DIRECTION_RECEIVED, clientIp = "192.168.1.9", timestamp = now - 86_400_000L))
        }

        var showDialog by mutableStateOf(true)
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                if (showDialog) {
                    ImavaDropHistoryDialog(onDismissRequest = { showDialog = false })
                }
            }
        }
        val persistedCount = runBlocking { dao.getAllHistory().size }
        assertEquals("Expected 3 inserted rows in GalleryDatabase", 3, persistedCount)

        var found = false
        val deadline = System.currentTimeMillis() + 8_000L
        while (System.currentTimeMillis() < deadline && !found) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.mainClock.advanceTimeBy(100L)
            composeRule.waitForIdle()
            found = try {
                composeRule.onNodeWithText("IMG_TODAY.jpg", useUnmergedTree = true).assertIsDisplayed()
                true
            } catch (_: Throwable) {
                Thread.sleep(100L)
                false
            }
        }
        assertTrue("IMG_TODAY.jpg must appear in ImavaDropHistoryDialog", found)

        // Day headers & Activity chip visible
        composeRule.onNodeWithText(context.getString(R.string.drop_history_today), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.drop_history_yesterday), useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("IMG_YEST.jpg", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.drop_history_filter_activity)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.drop_event_started_label), substring = true).assertIsDisplayed()

        // Retention selector opens all 6 choices
        composeRule.onNodeWithText(context.getString(R.string.drop_retention_1_month)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.drop_retention_1_week)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.drop_retention_3_months)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.drop_retention_6_months)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.drop_retention_1_year)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.drop_retention_never)).assertIsDisplayed()

        composeRule.onNodeWithText(context.getString(R.string.drop_retention_3_months)).performClick()
        composeRule.waitForIdle()
        assertEquals(DropHistoryRetention.MONTH_3, DropHistoryRetention.load(context))

        // Unmount dialog cleanly before resetting DB
        showDialog = false
        composeRule.waitForIdle()
        Thread.sleep(50L)
        GalleryDatabase.resetInstanceForTesting()
    }
}
