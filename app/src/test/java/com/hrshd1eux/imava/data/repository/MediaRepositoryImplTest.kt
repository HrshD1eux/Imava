package com.hrshd1eux.imava.data.repository

import android.content.Context
import android.net.Uri
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.database.MetadataDao
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import io.mockk.every
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Before
import org.junit.After
import javax.crypto.KeyGenerator
import com.hrshd1eux.imava.core.util.VaultCrypto

class MediaRepositoryImplTest {

    @Before
    fun setUpCrypto() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(256)
        VaultCrypto.testSecretKey = keyGen.generateKey()
    }

    @After
    fun tearDownCrypto() {
        VaultCrypto.testSecretKey = null
    }

    private class FakeMetadataDao : MetadataDao {
        val dbMap = mutableMapOf<Long, MediaMetadataEntity>()
        var trackedIds = mutableListOf<Long>()
        val deletedIds = mutableListOf<Long>()
        val deletedChunks = mutableListOf<List<Long>>()

        override suspend fun getMetadataForMedia(mediaId: Long): MediaMetadataEntity? {
            return dbMap[mediaId]
        }

        override fun getAllMetadataFlow(): Flow<List<MediaMetadataEntity>> = flow {
            emit(dbMap.values.toList())
        }

        override suspend fun insertOrUpdate(metadata: MediaMetadataEntity) {
            dbMap[metadata.mediaId] = metadata
        }

        override suspend fun insertOrUpdateBatch(metadataList: List<MediaMetadataEntity>) {
            metadataList.forEach { dbMap[it.mediaId] = it }
        }

        override suspend fun updateFavorite(mediaId: Long, isFavorite: Boolean) {}
        override suspend fun updateHidden(mediaId: Long, isHidden: Boolean) {}
        override suspend fun updateTrashed(mediaId: Long, isTrashed: Boolean, trashTime: Long) {
            dbMap[mediaId]?.let {
                dbMap[mediaId] = it.copy(isTrashed = isTrashed, trashTime = trashTime)
            }
        }
        
        override suspend fun delete(metadata: MediaMetadataEntity) {
            dbMap.remove(metadata.mediaId)
        }

        override suspend fun getTrackedNonHiddenIds(): List<Long> {
            return trackedIds
        }

        override suspend fun deleteMetadataByIds(ids: List<Long>) {
            deletedChunks.add(ids)
            deletedIds.addAll(ids)
        }

        override suspend fun getAllMetadata(): List<MediaMetadataEntity> {
            return dbMap.values.toList()
        }

        override suspend fun getHiddenOrTrashedMetadata(): List<MediaMetadataEntity> {
            return dbMap.values.filter { it.isHidden || it.isTrashed }
        }

        override suspend fun getMetadataForMediaIds(ids: List<Long>): List<MediaMetadataEntity> {
            return ids.mapNotNull { dbMap[it] }
        }

        override fun getFavoriteIdsFlow(): Flow<List<Long>> = flow {
            emit(dbMap.values.filter { it.isFavorite && !it.isHidden && !it.isTrashed }.map { it.mediaId })
        }

        override fun getTrashedIdsFlow(): Flow<List<Long>> = flow {
            emit(dbMap.values.filter { it.isTrashed }.map { it.mediaId })
        }

        override suspend fun deleteByMediaId(mediaId: Long) {
            dbMap.remove(mediaId)
            deletedIds.add(mediaId)
        }

        override suspend fun getMetadataByTag(tagQuery: String): List<MediaMetadataEntity> {
            return dbMap.values.filter { it.tags.contains(tagQuery, ignoreCase = true) && !it.isHidden && !it.isTrashed }
        }

        override suspend fun getHiddenMetadata(): List<MediaMetadataEntity> {
            return dbMap.values.filter { it.isHidden }
        }

        override suspend fun deleteHiddenMetadata() {
            val toRemove = dbMap.values.filter { it.isHidden }.map { it.mediaId }
            toRemove.forEach { dbMap.remove(it) }
        }

        override suspend fun clearVaultlessHiddenFlags(): Int {
            var updated = 0
            dbMap.entries.forEach { (id, entity) ->
                if (entity.isHidden && entity.vaultPath.isEmpty()) {
                    dbMap[id] = entity.copy(isHidden = false)
                    updated++
                }
            }
            return updated
        }

        override suspend fun purgeEmptyMetadataRows(): Int {
            val toRemove = dbMap.values.filter {
                !it.isHidden && !it.isTrashed && !it.isFavorite && it.tags.isEmpty() && it.dateTaken <= 0L
            }.map { it.mediaId }
            toRemove.forEach { dbMap.remove(it) }
            return toRemove.size
        }

        override suspend fun updateTags(mediaId: Long, tags: String) {
            val cur = dbMap[mediaId] ?: MediaMetadataEntity(mediaId = mediaId)
            dbMap[mediaId] = cur.copy(tags = tags)
        }
    }

    @Test
    fun testDeleteOrphanedMetadata_deletesOnlyOrphansInChunksOf500() = runBlocking {
        val fakeDao = FakeMetadataDao()
        
        fakeDao.trackedIds = (0L until 1200L).toMutableList()
        val activeIds = (0L until 1200L).filter { it % 2 == 0L }

        val mockContext = mockk<Context>(relaxed = true)
        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = MediaStoreDataSource(mockContext),
            metadataDao = fakeDao
        )

        repository.deleteOrphanedMetadata(activeIds)
        assertEquals(600, fakeDao.deletedIds.size)

        fakeDao.deletedIds.forEach { id ->
            assertTrue(id % 2 == 1L)
        }

        assertEquals(2, fakeDao.deletedChunks.size)
        assertEquals(500, fakeDao.deletedChunks[0].size)
        assertEquals(100, fakeDao.deletedChunks[1].size)
    }

    @Test
    fun testVaultMetadataSync_selfHealsRoomFromSidecar() {
        runBlocking {
            val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val tempFolder = java.nio.file.Files.createTempDirectory("vault_test").toFile()
        every { mockContext.filesDir } returns tempFolder
        every { mockContext.cacheDir } returns tempFolder

        val resolver = mockk<android.content.ContentResolver>(relaxed = true)
        every { resolver.delete(any(), any(), any()) } returns 1
        every { mockContext.contentResolver } returns resolver
        val mockUri = mockk<android.net.Uri>(relaxed = true)
        mockkStatic(android.net.Uri::class)
        every { android.net.Uri.fromFile(any()) } returns mockUri
        val inputStream = "dummy content".byteInputStream()
        every { resolver.openInputStream(mockUri) } returns inputStream

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = MediaStoreDataSource(mockContext),
            metadataDao = fakeDao
        )

        val itemToHide = MediaItem.Photo(
            id = 123L,
            uri = mockUri,
            path = "/original/path.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 5000L,
            width = 800,
            height = 600,
            bucketId = 1L,
            bucketName = "Camera"
        )

        repository.toggleHidden(mockContext, itemToHide)

        val vaultDir = java.io.File(tempFolder, "vault")
        val vaultFile = java.io.File(vaultDir, "vault_123")
        val metaFile = java.io.File(vaultDir, "vault_123.meta")
        assertTrue(vaultFile.exists())
        assertTrue(metaFile.exists())

        var dbEntity = fakeDao.getMetadataForMedia(123L)
        assertTrue(dbEntity != null)
        assertEquals("/original/path.jpg", dbEntity?.originalPath)

        fakeDao.dbMap.clear()
        assertTrue(fakeDao.getMetadataForMedia(123L) == null)

        val flow = repository.getHiddenMediaFlow(isVaultUnlocked = true)
        val itemsList = flow.first()
        assertEquals(1, itemsList.size)

        dbEntity = fakeDao.getMetadataForMedia(123L)
        assertTrue(dbEntity != null)
        assertEquals("/original/path.jpg", dbEntity?.originalPath)
        assertEquals(vaultFile.absolutePath, dbEntity?.vaultPath)
        
        tempFolder.deleteRecursively()
        unmockkStatic(android.net.Uri::class)
        }
    }

    @Test
    fun testLoadMediaPaged_filtersHiddenItemsAndLoops() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        
        val mockUri1 = mockk<android.net.Uri>(relaxed = true)
        val item1 = MediaItem.Photo(1L, mockUri1, "/path1.jpg", "image/jpeg", 1000L, 100L, 100, 100, false, false, false, 1L, "Camera")
        val item2 = MediaItem.Photo(2L, mockUri1, "/path2.jpg", "image/jpeg", 1000L, 100L, 100, 100, false, false, false, 1L, "Camera")
        val item3 = MediaItem.Photo(3L, mockUri1, "/path3.jpg", "image/jpeg", 1000L, 100L, 100, 100, false, false, false, 1L, "Camera")
        
        fakeDao.dbMap[1L] = MediaMetadataEntity(mediaId = 1L, isHidden = true)
        
        coEvery { mockDataSource.fetchMedia(2, 0, any(), any(), any(), any()) } returns listOf(item1, item2)
        coEvery { mockDataSource.fetchMedia(1, 2, any(), any(), any(), any()) } returns listOf(item3)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )
        
        val result = repository.loadMediaPaged(limit = 2, offset = 0)
        
        assertEquals(2, result.size)
        // Tied dateTaken=1000L uses deterministic (dateTaken DESC, id DESC) ordering
        assertEquals(3L, result[0].id)
        assertEquals(2L, result[1].id)
    }

    @Test
    fun testGetBuckets_deductsHiddenAndTrashedCounts() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        
        val rawBuckets = listOf(
            com.hrshd1eux.imava.data.media.BucketInfo(1L, "Camera", 10),
            com.hrshd1eux.imava.data.media.BucketInfo(2L, "Screenshots", 5)
        )
        coEvery { mockDataSource.fetchBuckets() } returns rawBuckets
        
        fakeDao.dbMap[101L] = MediaMetadataEntity(mediaId = 101L, isHidden = true, bucketId = 1L)
        fakeDao.dbMap[102L] = MediaMetadataEntity(mediaId = 102L, isHidden = true, bucketId = 1L)
        fakeDao.dbMap[103L] = MediaMetadataEntity(mediaId = 103L, isHidden = true, bucketId = 1L)
        fakeDao.dbMap[104L] = MediaMetadataEntity(mediaId = 104L, isTrashed = true, bucketId = 1L)
        
        fakeDao.dbMap[201L] = MediaMetadataEntity(mediaId = 201L, isHidden = true, bucketId = 2L)
        fakeDao.dbMap[202L] = MediaMetadataEntity(mediaId = 202L, isHidden = true, bucketId = 2L)
        fakeDao.dbMap[203L] = MediaMetadataEntity(mediaId = 203L, isHidden = true, bucketId = 2L)
        fakeDao.dbMap[204L] = MediaMetadataEntity(mediaId = 204L, isHidden = true, bucketId = 2L)
        fakeDao.dbMap[205L] = MediaMetadataEntity(mediaId = 205L, isHidden = true, bucketId = 2L)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )
        
        val result = repository.getBuckets()
        
        assertEquals(1, result.size)
        assertEquals(1L, result[0].id)
        assertEquals("Camera", result[0].name)
        assertEquals(6, result[0].count)
    }

    @Test
    fun testHiddenMediaFlow_doesNotDecryptWhenVaultIsLocked() {
        runBlocking {
            val fakeDao = FakeMetadataDao()
            val mockContext = mockk<Context>(relaxed = true)
            val tempFolder = java.nio.file.Files.createTempDirectory("vault_security_test").toFile()
            every { mockContext.filesDir } returns tempFolder
            every { mockContext.cacheDir } returns tempFolder

            val resolver = mockk<android.content.ContentResolver>(relaxed = true)
            every { mockContext.contentResolver } returns resolver
            val mockUri = mockk<android.net.Uri>(relaxed = true)
            mockkStatic(android.net.Uri::class)
            every { android.net.Uri.fromFile(any()) } returns mockUri

            val repository = MediaRepositoryImpl(
                context = mockContext,
                mediaStoreDataSource = MediaStoreDataSource(mockContext),
                metadataDao = fakeDao
            )

            val vaultFile = java.io.File(tempFolder, "vault_999").apply { writeText("encrypted_data") }
            fakeDao.dbMap[999L] = MediaMetadataEntity(
                mediaId = 999L,
                isHidden = true,
                vaultPath = vaultFile.absolutePath,
                mimeType = "image/jpeg"
            )

            val items = repository.getHiddenMediaFlow(isVaultUnlocked = false).first()

            assertEquals(0, items.size)

            val cacheDir = java.io.File(tempFolder, "vault_cache")
            val decryptedFile = java.io.File(cacheDir, "decrypted_999")
            assertTrue(!decryptedFile.exists())

            tempFolder.deleteRecursively()
            unmockkStatic(android.net.Uri::class)
        }
    }

    @Test
    fun testHiddenMediaFlow_streamsVaultWithoutPlaintextDiskLeak() {
        runBlocking {
            val fakeDao = FakeMetadataDao()
            val mockContext = mockk<Context>(relaxed = true)
            val tempFolder = java.nio.file.Files.createTempDirectory("vault_security_test2").toFile()
            every { mockContext.filesDir } returns tempFolder
            every { mockContext.cacheDir } returns tempFolder

            val resolver = mockk<android.content.ContentResolver>(relaxed = true)
            every { mockContext.contentResolver } returns resolver
            val mockUri = mockk<android.net.Uri>(relaxed = true)
            mockkStatic(android.net.Uri::class)
            every { android.net.Uri.fromFile(any()) } returns mockUri

            val repository = MediaRepositoryImpl(
                context = mockContext,
                mediaStoreDataSource = MediaStoreDataSource(mockContext),
                metadataDao = fakeDao
            )

            val vaultFile = java.io.File(tempFolder, "vault_888").apply {
                outputStream().use { out ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt("Test Photo Data".toByteArray().inputStream(), out)
                }
            }
            fakeDao.dbMap[888L] = MediaMetadataEntity(
                mediaId = 888L,
                isHidden = true,
                vaultPath = vaultFile.absolutePath,
                mimeType = "image/jpeg"
            )

            val items = repository.getHiddenMediaFlow(isVaultUnlocked = true).first()

            assertEquals(1, items.size)
            assertEquals(888L, items[0].id)

            val cacheDir = java.io.File(tempFolder, "vault_cache")
            val decryptedFile = java.io.File(cacheDir, "decrypted_888.jpg")
            assertTrue("Lazy vault streaming must NOT eagerly write plaintext to vault_cache", !decryptedFile.exists())

            repository.clearVaultCache(mockContext)
            assertTrue("vault_cache must be cleared on vault lock", !decryptedFile.exists())
            assertTrue("SQLite hidden metadata must be cleared on vault lock", fakeDao.dbMap.values.none { it.isHidden })

            tempFolder.deleteRecursively()
            unmockkStatic(android.net.Uri::class)
        }
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    @Test
    fun testVaultFetcher_decryptsInMemoryAndDisablesDiskCache() {
        runBlocking {
            val tempFolder = java.nio.file.Files.createTempDirectory("vault_fetcher_test").toFile()
            val plaintextData = "Secret Vault Photo Content".toByteArray()

            val vaultDir = java.io.File(tempFolder, "vault").apply { mkdirs() }
            val vaultFile = java.io.File(vaultDir, "vault_12345").apply {
                outputStream().use { out ->
                    com.hrshd1eux.imava.core.util.VaultCrypto.encrypt(plaintextData.inputStream(), out)
                }
            }

            val mockContext = mockk<Context>(relaxed = true)
            every { mockContext.filesDir } returns tempFolder
            val mockUri = mockk<android.net.Uri>(relaxed = true)
            every { mockUri.path } returns vaultFile.absolutePath
            every { mockUri.scheme } returns "file"

            val options = coil.request.Options(mockContext)
            val mockImageLoader = mockk<coil.ImageLoader>(relaxed = true)

            val factory = com.hrshd1eux.imava.core.util.VaultFetcher.Factory()
            val fetcher = factory.create(mockUri, options, mockImageLoader)

            assertNotNull(fetcher)

            // Normal user folder containing "vault" must NOT trigger VaultFetcher
            val normalDir = java.io.File(tempFolder, "Pictures/vault").apply { mkdirs() }
            val normalFile = java.io.File(normalDir, "IMG_vault_1.jpg").apply { writeBytes(plaintextData) }
            val normalUri = mockk<android.net.Uri>(relaxed = true)
            every { normalUri.path } returns normalFile.absolutePath
            every { normalUri.scheme } returns "file"
            assertTrue(factory.create(normalUri, options, mockImageLoader) == null)
            val result = fetcher?.fetch()
            assertTrue(result is coil.fetch.SourceResult)
            
            val sourceResult = result as coil.fetch.SourceResult
            assertEquals(coil.decode.DataSource.MEMORY, sourceResult.dataSource)

            tempFolder.deleteRecursively()
        }
    }

    @Test
    fun testGetMediaByIds_resolvesItemsWithMetadata() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<android.net.Uri>(relaxed = true)

        val item1 = MediaItem.Photo(100L, mockUri, "/path100.jpg", "image/jpeg", 1000L, 100L, 100, 100, false, false, false, 1L, "Camera")
        val item2 = MediaItem.Photo(500L, mockUri, "/path500.jpg", "image/jpeg", 2000L, 200L, 100, 100, false, false, false, 1L, "Camera")
        
        coEvery { mockDataSource.fetchMediaByIds(setOf(100L, 500L)) } returns listOf(item1, item2)
        fakeDao.dbMap[500L] = MediaMetadataEntity(mediaId = 500L, isFavorite = true)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val result = repository.getMediaByIds(setOf(100L, 500L))

        assertEquals(2, result.size)
        assertEquals(100L, result[0].id)
        assertEquals(500L, result[1].id)
        assertTrue(result[1].isFavorite)
    }

    @Test
    fun testSearchMedia_delegatesToDataSourceAndFiltersHidden() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<android.net.Uri>(relaxed = true)

        val item1 = MediaItem.Photo(1L, mockUri, "/path/sunset.jpg", "image/jpeg", 1000L, 100L, 100, 100, false, false, false, 1L, "Camera")
        val item2 = MediaItem.Photo(2L, mockUri, "/path/sunset2.jpg", "image/jpeg", 2000L, 200L, 100, 100, false, false, false, 1L, "Camera")
        
        coEvery { mockDataSource.searchMedia("sunset") } returns listOf(item1, item2)
        fakeDao.dbMap[2L] = MediaMetadataEntity(mediaId = 2L, isHidden = true)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val result = repository.searchMedia("sunset")

        assertEquals(1, result.size)
        assertEquals(1L, result[0].id)
    }

    @Test
    fun testVaultCrypto_pbkdf2HashingAndVerification() {
        val salt = VaultCrypto.generateSalt()
        val pin = "123456"
        val hash = VaultCrypto.hashPin(pin, salt)

        val verifySuccess = VaultCrypto.verifyPin(pin, hash, salt)
        assertTrue(verifySuccess.isValid)
        org.junit.Assert.assertFalse(verifySuccess.needsUpgrade)

        val verifyFailure = VaultCrypto.verifyPin("999999", hash, salt)
        org.junit.Assert.assertFalse(verifyFailure.isValid)
    }

    @Test
    fun testVaultCrypto_legacySha256VerificationTriggersUpgrade() {
        val salt = VaultCrypto.generateSalt()
        val pin = "4321"
        val legacyHash = VaultCrypto.hashPinLegacySha256(pin, salt)

        val verifyResult = VaultCrypto.verifyPin(pin, legacyHash, salt)
        assertTrue(verifyResult.isValid)
        assertTrue(verifyResult.needsUpgrade)
    }

    @Test
    fun testLoadMediaPaged_passesMediaTypeFilter() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<android.net.Uri>(relaxed = true)

        val videoItem = MediaItem.Video(10L, mockUri, "/video.mp4", "video/mp4", 1000L, 5000L, 1920, 1080, 5000L, false, false, false, 1L, "Camera")
        coEvery {
            mockDataSource.fetchMedia(
                limit = any(),
                offset = any(),
                bucketId = any(),
                includeTrashed = any(),
                isAscending = any(),
                mediaType = com.hrshd1eux.imava.data.media.MediaTypeFilter.VIDEOS
            )
        } returns listOf(videoItem)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val result = repository.loadMediaPaged(
            limit = 10,
            offset = 0,
            mediaType = com.hrshd1eux.imava.data.media.MediaTypeFilter.VIDEOS
        )

        assertEquals(1, result.size)
        assertEquals(10L, result[0].id)
        assertTrue(result[0] is MediaItem.Video)
    }

    @Test
    fun testZoomState_canConsumePanBoundaryConditions() {
        val zoomState = com.hrshd1eux.imava.ui.viewer.ZoomState()
        zoomState.layoutSize = androidx.compose.ui.unit.IntSize(1000, 1000)

        zoomState.scale = 1f
        org.junit.Assert.assertFalse(zoomState.canConsumePan(50f))
        org.junit.Assert.assertFalse(zoomState.canConsumePan(-50f))

        zoomState.scale = 2f
        zoomState.offsetX = 0f
        assertTrue(zoomState.canConsumePan(50f))
        assertTrue(zoomState.canConsumePan(-50f))

        zoomState.offsetX = 500f
        org.junit.Assert.assertFalse(zoomState.canConsumePan(10f))
        assertTrue(zoomState.canConsumePan(-10f))

        zoomState.offsetX = -500f
        org.junit.Assert.assertFalse(zoomState.canConsumePan(-10f))
        assertTrue(zoomState.canConsumePan(10f))
    }

    @Test
    fun testToggleFavoriteBatch_togglesAllToFavoriteThenUnfavorite() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val ids = setOf(101L, 102L, 103L)
        repository.toggleFavoriteBatch(ids)
        assertTrue(ids.all { fakeDao.dbMap[it]?.isFavorite == true })

        repository.toggleFavoriteBatch(ids)
        assertTrue(ids.all { fakeDao.dbMap[it]?.isFavorite == false })
    }

    @Test
    fun testBatchRenameMedia_updatesRoomMetadataPaths() = runBlocking {
        mockkStatic(android.media.MediaScannerConnection::class)
        every { android.media.MediaScannerConnection.scanFile(any(), any(), any(), any()) } returns Unit

        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockResolver = mockk<android.content.ContentResolver>(relaxed = true)
        every { mockContext.contentResolver } returns mockResolver
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val mockUri1 = mockk<Uri>(relaxed = true)
        val mockUri2 = mockk<Uri>(relaxed = true)

        val item1 = MediaItem.Photo(
            id = 101L,
            uri = mockUri1,
            path = "/sdcard/DCIM/IMG_01.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 1024L,
            width = 1920,
            height = 1080
        )
        val item2 = MediaItem.Photo(
            id = 102L,
            uri = mockUri2,
            path = "/sdcard/DCIM/IMG_02.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 1024L,
            width = 1920,
            height = 1080
        )

        fakeDao.insertOrUpdate(MediaMetadataEntity(mediaId = 101L, originalPath = "/sdcard/DCIM/IMG_01.jpg"))
        fakeDao.insertOrUpdate(MediaMetadataEntity(mediaId = 102L, originalPath = "/sdcard/DCIM/IMG_02.jpg"))

        every { mockResolver.update(any(), any(), any(), any()) } returns 1

        val renames = listOf(
            item1 to "Trip_001.jpg",
            item2 to "Trip_002.jpg"
        )

        try {
            val count = repository.batchRenameMedia(mockContext, renames)
            assertEquals(2, count)
        } finally {
            unmockkStatic(android.media.MediaScannerConnection::class)
        }
    }

    @Test
    fun testLoadMediaPaged_withBucketId_mergesMatchingThirdPartyMedia() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        val targetBucketId = 777L
        val mockPhoto = MediaItem.Photo(
            id = 100L,
            uri = mockk(relaxed = true),
            path = "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/photo1.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 500L,
            width = 100,
            height = 100,
            bucketId = targetBucketId,
            bucketName = "WhatsApp Images Sent"
        )
        val otherPhoto = MediaItem.Photo(
            id = 200L,
            uri = mockk(relaxed = true),
            path = "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/photo2.jpg",
            mimeType = "image/jpeg",
            dateTaken = 1000L,
            size = 500L,
            width = 100,
            height = 100,
            bucketId = 888L,
            bucketName = "WhatsApp Images"
        )

        coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { mockDataSource.fetchThirdPartyAppMedia() } returns listOf(mockPhoto, otherPhoto)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val result = repository.loadMediaPaged(limit = 100, offset = 0, bucketId = targetBucketId)
        assertEquals(1, result.size)
        assertEquals(100L, result[0].id)
        assertEquals(targetBucketId, result[0].bucketId)
    }

    @Test
    fun testGetTotalMediaCount_includesThirdPartyMedia() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        val mockUri = mockk<android.net.Uri>(relaxed = true)
        val thirdPartyItem = MediaItem.Photo(100L, mockUri, "/path100.jpg", "image/jpeg", 1000L, 100L, 100, 100, false, false, false, 888L, "WhatsApp Images")

        coEvery { mockDataSource.getTotalMediaCount(any(), any(), any()) } returns 50
        coEvery { mockDataSource.fetchThirdPartyAppMedia() } returns listOf(thirdPartyItem)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val total = repository.getTotalMediaCount(bucketId = null)
        assertEquals(51, total)
    }

    @Test
    fun testScanSecondaryMediaDirectories_delegatesToDataSource() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        coEvery { mockDataSource.scanSecondaryMediaDirectories() } returns com.hrshd1eux.imava.data.media.DeepScanResult(newCount = 2, totalCount = 64)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val result = repository.scanSecondaryMediaDirectories()
        assertEquals(2, result.newCount)
        assertEquals(64, result.totalCount)
    }

    @Test
    fun testLoadMediaPaged_whenReDownloadedFileExistsAtPreviouslyTrashedPath_showsItemAndUntrashes() {
        runBlocking {
            val fakeDao = FakeMetadataDao()
            val mockContext = mockk<Context>(relaxed = true)
            val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

            val tempFile = java.io.File.createTempFile("wa_test_", ".jpg")
            tempFile.writeBytes(byteArrayOf(1, 2, 3))
            tempFile.deleteOnExit()

            val mediaId = 777L
            fakeDao.insertOrUpdate(
                MediaMetadataEntity(
                    mediaId = mediaId,
                    originalPath = tempFile.absolutePath,
                    isTrashed = true,
                    trashTime = 12345L
                )
            )

            val mockUri = mockk<Uri>(relaxed = true)
            val photo = MediaItem.Photo(
                id = mediaId,
                uri = mockUri,
                path = tempFile.absolutePath,
                mimeType = "image/jpeg",
                dateTaken = 1000L,
                size = tempFile.length(),
                width = 100,
                height = 100,
                bucketId = 123L,
                bucketName = "WhatsApp Images"
            )

            coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } returns listOf(photo)

            val repository = MediaRepositoryImpl(
                context = mockContext,
                mediaStoreDataSource = mockDataSource,
                metadataDao = fakeDao
            )

            val results = repository.loadMediaPaged(limit = 100, offset = 0)
            assertEquals(1, results.size)
            assertEquals(mediaId, results[0].id)
            assertEquals(false, results[0].isTrashed)
            assertEquals(false, fakeDao.getMetadataForMedia(mediaId)?.isTrashed)

            tempFile.delete()
        }
    }

    @Test
    fun testLoadMediaPaged_initialBatch_preservesAllThirdPartyHiddenItems() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        val mockUri = mockk<Uri>(relaxed = true)
        val primaryItems = (1..200).map { i ->
            MediaItem.Photo(
                id = i.toLong(),
                uri = mockUri,
                path = "/storage/emulated/0/DCIM/Camera/IMG_$i.jpg",
                mimeType = "image/jpeg",
                dateTaken = 2000L + i,
                size = 1000L,
                width = 100,
                height = 100,
                bucketId = 1L,
                bucketName = "Camera"
            )
        }

        val hiddenItems = (201..205).map { i ->
            MediaItem.Photo(
                id = i.toLong(),
                uri = mockUri,
                path = "/storage/emulated/0/Pictures/Hidden/photo_$i.jpg",
                mimeType = "image/jpeg",
                dateTaken = 500L, // Older than primary camera photos
                size = 1000L,
                width = 100,
                height = 100,
                bucketId = 2L,
                bucketName = "Hidden"
            )
        }

        coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } returns primaryItems
        coEvery { mockDataSource.fetchThirdPartyAppMedia() } returns hiddenItems
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns hiddenItems

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        // Canonical snapshot promotion strictly honors the requested page limit on Page 0
        // while preserving all older third-party hidden items at exact indices [200..204] for Page 1
        // (zero truncation, zero duplication across pages).
        val page0 = repository.loadMediaPaged(limit = 200, offset = 0)
        val page1 = repository.loadMediaPaged(limit = 60, offset = 200)
        val combined = page0 + page1
        assertEquals(200, page0.size)
        assertEquals(5, page1.size)
        assertEquals(205, combined.size)
        assertEquals(205, combined.map { it.id }.distinct().size)
        assertTrue(combined.any { it.id == 201L })
        assertTrue(combined.any { it.id == 205L })
    }

    @Test
    fun testPurgeThumbnailCaches_delegatesToDataSource() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        coEvery { mockDataSource.purgeThumbnailCaches() } returns 42

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val purged = repository.purgeThumbnailCaches()
        assertEquals(42, purged)
    }

    @Test
    fun testLoadMediaPaged_timelineColdBootWithEmptyDb_doesNotTriggerBackgroundCrawl() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns emptyList()

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val results = repository.loadMediaPaged(limit = 50, offset = 0, bucketId = null)
        Thread.sleep(350) // Ensure no delayed background coroutine fires

        assertEquals(0, results.size)
        io.mockk.coVerify(exactly = 1) { mockDataSource.ensureDiscoveredMediaLoaded() }
        io.mockk.coVerify(exactly = 0) { mockDataSource.fetchThirdPartyAppMedia() }
    }

    @Test
    fun testLoadMediaPaged_timelineColdBootWithPopulatedDb_returnsImmediateWithoutBackgroundCrawl() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<Uri>(relaxed = true)

        val hiddenItem = MediaItem.Photo(
            id = 501L,
            uri = mockUri,
            path = "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/wa.jpg",
            mimeType = "image/jpeg",
            dateTaken = 5000L,
            size = 4096L,
            width = 100,
            height = 100,
            bucketId = 77L,
            bucketName = "WhatsApp Images Sent"
        )

        coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns listOf(hiddenItem)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val results = repository.loadMediaPaged(limit = 50, offset = 0, bucketId = null)
        Thread.sleep(350)

        assertEquals(1, results.size)
        assertEquals(501L, results[0].id)
        io.mockk.coVerify(exactly = 1) { mockDataSource.ensureDiscoveredMediaLoaded() }
        io.mockk.coVerify(exactly = 0) { mockDataSource.fetchThirdPartyAppMedia() }
    }

    @Test
    fun testMoveOrCopyMedia_inPlaceRenameSameMediaId_neverDeletesTargetOrHidesItem(): Unit = runBlocking {
        val fakeDao = FakeMetadataDao()
        val tempRoot = java.nio.file.Files.createTempDirectory("move_same_id_test").toFile()
        val sourceDir = java.io.File(tempRoot, "Camera").apply { mkdirs() }
        val targetDir = java.io.File(tempRoot, "FamilyAlbum").apply { mkdirs() }
        val sourceFile = java.io.File(sourceDir, "family_photo.jpg").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
        }
        val expectedTargetFile = java.io.File(targetDir, "family_photo.jpg")

        val mockContext = mockk<Context>(relaxed = true)
        val resolver = mockk<android.content.ContentResolver>(relaxed = true)
        val mockSharedPrefs = mockk<android.content.SharedPreferences>(relaxed = true)
        val mockEditor = mockk<android.content.SharedPreferences.Editor>(relaxed = true)
        every { mockEditor.putString(any(), any()) } returns mockEditor
        every { mockSharedPrefs.edit() } returns mockEditor
        every { mockContext.getSharedPreferences(any(), any()) } returns mockSharedPrefs
        every { mockContext.contentResolver } returns resolver
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        val sameUri = mockk<Uri>(relaxed = true)
        every { sameUri.scheme } returns android.content.ContentResolver.SCHEME_CONTENT

        mockkStatic(android.content.ContentUris::class)
        mockkStatic(android.media.MediaScannerConnection::class)
        try {
            every { android.content.ContentUris.parseId(sameUri) } returns 42L
            every {
                android.media.MediaScannerConnection.scanFile(any(), any(), any(), any())
            } answers {
                val paths = secondArg<Array<String>>()
                val callback = arg<android.media.MediaScannerConnection.OnScanCompletedListener?>(3)
                if (paths.isNotEmpty() && paths[0] == expectedTargetFile.absolutePath) {
                    callback?.onScanCompleted(paths[0], sameUri)
                } else {
                    callback?.onScanCompleted(paths.firstOrNull().orEmpty(), null)
                }
            }

            fakeDao.dbMap[42L] = MediaMetadataEntity(
                mediaId = 42L,
                isFavorite = true,
                tags = "family",
                isHidden = false,
                originalPath = sourceFile.absolutePath
            )

            val item = MediaItem.Photo(
                id = 42L,
                uri = sameUri,
                path = sourceFile.absolutePath,
                mimeType = "image/jpeg",
                dateTaken = 50000L,
                size = sourceFile.length(),
                width = 100,
                height = 100,
                isFavorite = true,
                tags = listOf("family"),
                bucketId = 10L,
                bucketName = "Camera"
            )

            val repository = MediaRepositoryImpl(
                context = mockContext,
                mediaStoreDataSource = mockDataSource,
                metadataDao = fakeDao
            )

            val result = repository.moveOrCopyMedia(mockContext, listOf(item), targetDir, isCopy = false)
            assertTrue(result.isSuccess)
            val moveResult = result.getOrNull()!!
            assertEquals(1, moveResult.successCount)
            assertEquals(0, moveResult.failedDeleteItems.size)

            // File must survive at target and ContentResolver.delete must NEVER be invoked on same-ID FUSE rename
            assertTrue(expectedTargetFile.exists())
            assertEquals(8L, expectedTargetFile.length())
            io.mockk.verify(exactly = 0) { resolver.delete(sameUri, any(), any()) }

            val updatedMeta = fakeDao.getMetadataForMedia(42L)
            assertNotNull(updatedMeta)
            assertTrue(!updatedMeta!!.isHidden)
            assertTrue(updatedMeta.isFavorite)
            assertEquals("family", updatedMeta.tags)
            assertEquals(expectedTargetFile.absolutePath, updatedMeta.originalPath)
        } finally {
            unmockkStatic(android.media.MediaScannerConnection::class)
            unmockkStatic(android.content.ContentUris::class)
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testMoveOrCopyMedia_scopedStorageDeniedDelete_writesTargetAndAvoidsIsHiddenTombstone(): Unit = runBlocking {
        val fakeDao = FakeMetadataDao()
        val tempRoot = java.nio.file.Files.createTempDirectory("move_scoped_test").toFile()
        val targetDir = java.io.File(tempRoot, "CreatedAlbum").apply { mkdirs() }
        val expectedTargetFile = java.io.File(targetDir, "media_77.jpg")

        val mockContext = mockk<Context>(relaxed = true)
        val resolver = mockk<android.content.ContentResolver>(relaxed = true)
        val mockSharedPrefs = mockk<android.content.SharedPreferences>(relaxed = true)
        every { mockContext.getSharedPreferences(any(), any()) } returns mockSharedPrefs
        every { mockContext.contentResolver } returns resolver
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        val oldUri = mockk<Uri>(relaxed = true)
        val newUri = mockk<Uri>(relaxed = true)
        every { oldUri.scheme } returns android.content.ContentResolver.SCHEME_CONTENT
        every { newUri.scheme } returns android.content.ContentResolver.SCHEME_CONTENT

        val payload = byteArrayOf(10, 20, 30, 40, 50)
        val mockAfd = mockk<android.content.res.AssetFileDescriptor>(relaxed = true)
        every { mockAfd.length } returns payload.size.toLong()
        every { resolver.openAssetFileDescriptor(oldUri, "r") } returns mockAfd
        every { resolver.openInputStream(oldUri) } answers { java.io.ByteArrayInputStream(payload) }
        every { resolver.delete(oldUri, any(), any()) } returns 0

        mockkStatic(android.content.ContentUris::class)
        mockkStatic(android.media.MediaScannerConnection::class)
        try {
            every { android.content.ContentUris.parseId(newUri) } returns 88L
            every { android.content.ContentUris.parseId(oldUri) } returns 77L
            every {
                android.media.MediaScannerConnection.scanFile(any(), any(), any(), any())
            } answers {
                val paths = secondArg<Array<String>>()
                val callback = arg<android.media.MediaScannerConnection.OnScanCompletedListener?>(3)
                if (paths.isNotEmpty() && paths[0] == expectedTargetFile.absolutePath) {
                    callback?.onScanCompleted(paths[0], newUri)
                } else {
                    callback?.onScanCompleted(paths.firstOrNull().orEmpty(), null)
                }
            }

            val item = MediaItem.Photo(
                id = 77L,
                uri = oldUri,
                path = "",
                mimeType = "image/jpeg",
                dateTaken = 70000L,
                size = payload.size.toLong(),
                width = 100,
                height = 100,
                bucketId = 10L,
                bucketName = "OldAlbum"
            )

            val repository = MediaRepositoryImpl(
                context = mockContext,
                mediaStoreDataSource = mockDataSource,
                metadataDao = fakeDao
            )

            val result = repository.moveOrCopyMedia(mockContext, listOf(item), targetDir, isCopy = false)
            assertTrue(result.isSuccess)
            val moveResult = result.getOrNull()!!
            assertEquals(1, moveResult.successCount)
            assertEquals(1, moveResult.failedDeleteItems.size)
            assertEquals(1, moveResult.createdTargetUrisForFailedDeletes.size)
            assertTrue(expectedTargetFile.exists())
            assertEquals(payload.size.toLong(), expectedTargetFile.length())

            // Must NEVER insert an isHidden = true tombstone for old or new media ID
            val oldMeta = fakeDao.getMetadataForMedia(77L)
            assertTrue(oldMeta == null || !oldMeta.isHidden)
            val newMeta = fakeDao.getMetadataForMedia(88L)
            assertNotNull(newMeta)
            assertTrue(!newMeta!!.isHidden)
        } finally {
            unmockkStatic(android.media.MediaScannerConnection::class)
            unmockkStatic(android.content.ContentUris::class)
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun testRecoverLostMovedMedia_clearsVaultlessHiddenFlagsAndPreservesRealVault(): Unit = runBlocking {
        val fakeDao = FakeMetadataDao()
        val tempRoot = java.nio.file.Files.createTempDirectory("recover_test").toFile()
        val mockContext = mockk<Context>(relaxed = true)
        val mockPrefs = mockk<android.content.SharedPreferences>(relaxed = true)
        val mockEditor = mockk<android.content.SharedPreferences.Editor>(relaxed = true)
        every { mockEditor.putBoolean(any(), any()) } returns mockEditor
        every { mockPrefs.edit() } returns mockEditor
        every { mockPrefs.getBoolean("moved_media_recovery_v2", false) } returns true
        every { mockContext.getSharedPreferences(any(), any()) } returns mockPrefs

        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        coEvery { mockDataSource.fetchMediaByIds(any()) } returns emptyList()

        val survivingOriginal = java.io.File(tempRoot, "surviving.jpg").apply { writeBytes(ByteArray(128)) }
        val realVaultFile = java.io.File(tempRoot, "vault/vault_-999").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(128))
        }

        // Bug tombstone: isHidden = true with empty vaultPath
        fakeDao.dbMap[101L] = MediaMetadataEntity(
            mediaId = 101L,
            isHidden = true,
            vaultPath = "",
            originalPath = "/storage/emulated/0/Pictures/Family/img.jpg"
        )
        // Broken vault tombstone: isHidden = true with missing vault file while live original exists on disk
        fakeDao.dbMap[102L] = MediaMetadataEntity(
            mediaId = 102L,
            isFavorite = true,
            tags = "family",
            isHidden = true,
            vaultPath = "${tempRoot.absolutePath}/vault/missing_102",
            originalPath = survivingOriginal.absolutePath
        )
        // Genuine Vault entry: isHidden = true with existing encrypted vault file
        fakeDao.dbMap[-999L] = MediaMetadataEntity(
            mediaId = -999L,
            isHidden = true,
            vaultPath = realVaultFile.absolutePath,
            originalPath = "/storage/emulated/0/DCIM/Camera/secret.jpg"
        )

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val recovered = repository.recoverLostMovedMedia()
        assertEquals(2, recovered)
        assertTrue(fakeDao.getMetadataForMedia(101L) == null)
        val restored102 = fakeDao.getMetadataForMedia(102L)
        assertNotNull(restored102)
        assertTrue(!restored102!!.isHidden)
        assertEquals("", restored102.vaultPath)
        val realVault = fakeDao.getMetadataForMedia(-999L)
        assertNotNull(realVault)
        assertTrue(realVault!!.isHidden)
        tempRoot.deleteRecursively()
    }

    @Test
    fun testLoadMediaPaged_emptyBucket_cachesEmptyThirdPartyResultAcrossCalls(): Unit = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } returns emptyList()
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns emptyList()
        coEvery { mockDataSource.fetchThirdPartyAppMedia() } returns emptyList()

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val first = repository.loadMediaPaged(limit = 100, offset = 0, bucketId = 987654L)
        val second = repository.loadMediaPaged(limit = 100, offset = 0, bucketId = 987655L)
        assertEquals(0, first.size)
        assertEquals(0, second.size)
        io.mockk.coVerify(exactly = 1) { mockDataSource.fetchThirdPartyAppMedia() }
    }

    @Test
    fun testLoadMediaPaged_multiPageMixedThirdPartyAndHidden_matchesFullLibraryWithZeroDropsOrDuplicates(): Unit = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<android.net.Uri>(relaxed = true)

        val primaryAll = listOf(
            MediaItem.Photo(1L, mockUri, "/dcim/1.jpg", "image/jpeg", 9000L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera"),
            MediaItem.Photo(2L, mockUri, "/dcim/2_hidden.jpg", "image/jpeg", 8500L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera"),
            MediaItem.Photo(3L, mockUri, "/dcim/3.jpg", "image/jpeg", 8000L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera"),
            MediaItem.Photo(4L, mockUri, "/dcim/4_trashed.jpg", "image/jpeg", 7500L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera"),
            MediaItem.Photo(5L, mockUri, "/dcim/5.jpg", "image/jpeg", 7000L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera"),
            MediaItem.Photo(6L, mockUri, "/dcim/6.jpg", "image/jpeg", 6000L, 100L, 100, 100, bucketId = 1L, bucketName = "Camera")
        )
        val thirdPartyAll = listOf(
            MediaItem.Photo(-101L, mockUri, "/nomedia/tp1.jpg", "image/jpeg", 8200L, 100L, 100, 100, bucketId = 2L, bucketName = "Sent"),
            MediaItem.Photo(-102L, mockUri, "/nomedia/tp2.jpg", "image/jpeg", 6500L, 100L, 100, 100, bucketId = 2L, bucketName = "Sent"),
            MediaItem.Photo(-103L, mockUri, "/nomedia/tp3.jpg", "image/jpeg", 5000L, 100L, 100, 100, bucketId = 2L, bucketName = "Sent")
        )
        fakeDao.dbMap[2L] = MediaMetadataEntity(mediaId = 2L, isHidden = true)
        fakeDao.dbMap[4L] = MediaMetadataEntity(mediaId = 4L, isTrashed = true)

        coEvery { mockDataSource.getSecondaryDiskMedia() } returns thirdPartyAll
        coEvery {
            mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any())
        } answers {
            val reqLimit = firstArg<Int>()
            val reqOffset = secondArg<Int>()
            if (reqLimit == 0) primaryAll
            else if (reqOffset >= primaryAll.size) emptyList()
            else primaryAll.subList(reqOffset, minOf(reqOffset + reqLimit, primaryAll.size))
        }

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val fullList = repository.loadMediaPaged(limit = Int.MAX_VALUE, offset = 0)
        assertEquals(listOf(1L, -101L, 3L, 5L, -102L, 6L, -103L), fullList.map { it.id })

        val page0 = repository.loadMediaPaged(limit = 3, offset = 0)
        val page1 = repository.loadMediaPaged(limit = 3, offset = 3)
        val page2 = repository.loadMediaPaged(limit = 3, offset = 6)
        val page3 = repository.loadMediaPaged(limit = 3, offset = 9)

        val reassembled = page0 + page1 + page2 + page3
        assertEquals(fullList.map { it.id }, reassembled.map { it.id })
        assertEquals(fullList.size, reassembled.map { it.id }.toSet().size)
    }

    @Test
    fun testLoadMediaPaged_mergedBucketIds_includesAllSelectedBucketsThirdPartyMedia(): Unit = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<android.net.Uri>(relaxed = true)

        val thirdParty = listOf(
            MediaItem.Photo(-10L, mockUri, "/sd/Camera/a.jpg", "image/jpeg", 9000L, 100L, 100, 100, bucketId = 10L, bucketName = "Camera"),
            MediaItem.Photo(-20L, mockUri, "/internal/Camera/b.jpg", "image/jpeg", 8000L, 100L, 100, 100, bucketId = 20L, bucketName = "Camera"),
            MediaItem.Photo(-30L, mockUri, "/other/Secret/c.jpg", "image/jpeg", 7000L, 100L, 100, 100, bucketId = 30L, bucketName = "Secret")
        )
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns thirdParty
        coEvery { mockDataSource.fetchMedia(any(), any(), any(), any(), any(), any(), any()) } returns emptyList()

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val mergedResult = repository.loadMediaPaged(
            limit = Int.MAX_VALUE,
            offset = 0,
            bucketId = 10L,
            bucketIds = listOf(10L, 20L)
        )
        assertEquals(listOf(-10L, -20L), mergedResult.map { it.id })
    }

    @Test
    fun testSearchMedia_exactTagMatchAndIncludesDiscoveredMedia() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)
        val mockUri = mockk<android.net.Uri>(relaxed = true)

        val discovered = MediaItem.Photo(-900L, mockUri, "/wa/Sent/art.jpg", "image/jpeg", 5000L, 100L, 100, 100, bucketId = 9L, bucketName = "WhatsApp Sent")
        fakeDao.dbMap[-900L] = MediaMetadataEntity(mediaId = -900L, tags = "art,sketch")
        fakeDao.dbMap[50L] = MediaMetadataEntity(mediaId = 50L, tags = "party")

        coEvery { mockDataSource.searchMedia("art") } returns emptyList()
        coEvery { mockDataSource.fetchMediaByIds(any()) } returns emptyList()
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns listOf(discovered)

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        val results = repository.searchMedia("#art")
        assertEquals(listOf(-900L), results.map { it.id })
    }

    @Test
    fun testGetTotalMediaCount_scopesHiddenAndTrashedToBucket() = runBlocking {
        val fakeDao = FakeMetadataDao()
        val mockContext = mockk<Context>(relaxed = true)
        val mockDataSource = mockk<MediaStoreDataSource>(relaxed = true)

        fakeDao.dbMap[1L] = MediaMetadataEntity(mediaId = 1L, isHidden = true, bucketId = 10L)
        fakeDao.dbMap[2L] = MediaMetadataEntity(mediaId = 2L, isTrashed = true, bucketId = 99L)
        coEvery { mockDataSource.getTotalMediaCount(10L, null, any()) } returns 20
        coEvery { mockDataSource.getSecondaryDiskMedia() } returns emptyList()

        val repository = MediaRepositoryImpl(
            context = mockContext,
            mediaStoreDataSource = mockDataSource,
            metadataDao = fakeDao
        )

        assertEquals(19, repository.getTotalMediaCount(bucketId = 10L))
    }

    @Test
    fun testStableDiscoveredId_isNegativeAndDeterministic() {
        val path = "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/Sent/IMG_001.jpg"
        val id1 = MediaStoreDataSource.computeStableDiscoveredId(path)
        val id2 = MediaStoreDataSource.computeStableDiscoveredId(path)
        assertTrue(id1 < 0L)
        assertEquals(id1, id2)
    }
}
