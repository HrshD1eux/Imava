package com.hrshd1eux.imava.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hrshd1eux.imava.core.di.DatabaseModule
import com.hrshd1eux.imava.data.database.DiscoveredMediaEntity
import com.hrshd1eux.imava.data.database.GalleryDatabase
import com.hrshd1eux.imava.data.database.ImavaDropHistoryEntity
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.database.MediaOcrEntity
import com.hrshd1eux.imava.data.database.ScannedDirectoryEntity
import com.hrshd1eux.imava.data.database.WebDavSyncedEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomDatabaseTest {

    private lateinit var database: GalleryDatabase

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GalleryDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java).build()
    }

    @After
    fun closeDb() {
        database.close()
    }

    @Test
    fun allSixDaos_roundTripCrudAndConstraints_onRealDeviceSqlite() = runBlocking {
        // 1. MetadataDao
        val metaDao = database.metadataDao()
        metaDao.insertOrUpdate(
            MediaMetadataEntity(
                mediaId = 1001L,
                isFavorite = true,
                isHidden = false,
                isTrashed = false,
                originalPath = "/storage/emulated/0/DCIM/Photo.jpg",
                tags = "pixel6pro,test"
            )
        )
        assertNotNull(metaDao.getMetadataForMedia(1001L))
        assertEquals(1, metaDao.getMetadataForMediaIds(listOf(1001L)).size)
        metaDao.deleteMetadataByIds(listOf(1001L))
        assertNull(metaDao.getMetadataForMedia(1001L))

        // 2. OcrDao
        val ocrDao = database.ocrDao()
        ocrDao.saveOcr(MediaOcrEntity(10L, "Pixel 6 Pro Receipt 2026", 1000L))
        assertEquals(listOf(10L), ocrDao.searchMediaIdsByOcr("receipt"))
        ocrDao.deleteOcr(10L)
        assertEquals(0, ocrDao.getScannedOcrCount())

        // 3. DiscoveredMediaDao (positive cache purge vs negative user folder immunity)
        val discDao = database.discoveredMediaDao()
        discDao.insertOrUpdateBatch(
            listOf(
                DiscoveredMediaEntity(-1L, "/DCIM/.thumbnails/a.jpg", "image/jpeg", 100L, 10L, 10, 10, 0L, 1L, ".thumbnails", false),
                DiscoveredMediaEntity(-2L, "/DCIM/Thumbnails/real.jpg", "image/jpeg", 100L, 10L, 10, 10, 0L, 2L, "Thumbnails", false)
            )
        )
        assertEquals(1, discDao.purgeThumbnails())
        assertEquals(listOf("/DCIM/Thumbnails/real.jpg"), discDao.getAllDiscoveredMedia().map { it.path })

        // 4. ScannedDirectoryDao
        val scanDao = database.scannedDirectoryDao()
        val encoded = ScannedDirectoryEntity.encodeSubDirs(listOf("/a/b", "/c\nd", "/e%f"))
        scanDao.upsertBatch(listOf(ScannedDirectoryEntity("/root", 100L, encoded, 200L)))
        assertEquals(listOf("/a/b", "/c\nd", "/e%f"), scanDao.getAllScannedDirectories().single().getSubDirList())

        // 5. WebDavSyncedDao
        val syncDao = database.webDavSyncedDao()
        syncDao.markSynced(WebDavSyncedEntity(42L, 500L))
        assertTrue(syncDao.isMediaSynced(42L))
        syncDao.clearAll()
        assertTrue(syncDao.getAllSyncedIds().isEmpty())

        // 6. ImavaDropHistoryDao
        val dropDao = database.imavaDropHistoryDao()
        val rowId = dropDao.insert(ImavaDropHistoryEntity(fileName = "drop.jpg", fileSizeBytes = 2048, direction = "RECEIVED", clientIp = "192.168.1.5", timestamp = 999L, status = "SUCCESS", mediaUri = null))
        assertEquals(1, dropDao.getAllHistory().size)
        dropDao.deleteById(rowId)
        assertTrue(dropDao.getAllHistory().isEmpty())
    }

    @Test
    fun migrate3To12_onDeviceSqlite_preservesDataAndPassesSchemaValidation() {
        val dbName = "device_migration_test.db"
        migrationHelper.createDatabase(dbName, 3).apply {
            insert(
                "media_metadata",
                SQLiteDatabase.CONFLICT_REPLACE,
                ContentValues().apply {
                    put("mediaId", 77L)
                    put("isFavorite", 1)
                    put("isHidden", 0)
                    put("isTrashed", 0)
                    put("originalPath", "/storage/emulated/0/DCIM/Camera/pixel.jpg")
                    put("vaultPath", "")
                    put("trashTime", 0L)
                    put("dateTaken", 1_700_000_000_000L)
                    put("mimeType", "image/jpeg")
                    put("size", 1024L)
                    put("width", 1200)
                    put("height", 900)
                    put("durationMs", 0L)
                    put("bucketId", 100L)
                    put("bucketName", "Camera")
                }
            )
            close()
        }

        val migrated = migrationHelper.runMigrationsAndValidate(
            dbName,
            12,
            true,
            DatabaseModule.MIGRATION_2_3,
            DatabaseModule.MIGRATION_3_4,
            DatabaseModule.MIGRATION_4_5,
            DatabaseModule.MIGRATION_5_6,
            DatabaseModule.MIGRATION_6_7,
            DatabaseModule.MIGRATION_6_8,
            DatabaseModule.MIGRATION_7_8,
            DatabaseModule.MIGRATION_8_9,
            DatabaseModule.MIGRATION_9_10,
            DatabaseModule.MIGRATION_10_11,
            DatabaseModule.MIGRATION_11_12
        )
        migrated.query("SELECT mediaId, isFavorite FROM media_metadata WHERE mediaId = 77").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(77L, c.getLong(0))
            assertEquals(1, c.getInt(1))
        }
        migrated.close()
    }
}
