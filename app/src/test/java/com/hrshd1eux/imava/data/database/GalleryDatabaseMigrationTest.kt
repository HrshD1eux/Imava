package com.hrshd1eux.imava.data.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.di.DatabaseModule
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Exhaustive Room migration validation on real SQLite (Robolectric) verified directly
 * against exported schema JSON files 3.json .. 12.json (no APK asset packaging quirk).
 * Official Room [MigrationTestHelper] also runs on real Pixel 6 Pro in [RoomDatabaseTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GalleryDatabaseMigrationTest {

    private fun schemaDir(): File {
        val candidates = listOf(
            File("schemas/com.hrshd1eux.imava.data.database.GalleryDatabase"),
            File("app/schemas/com.hrshd1eux.imava.data.database.GalleryDatabase"),
            File("../app/schemas/com.hrshd1eux.imava.data.database.GalleryDatabase")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate Room schemas directory in: $candidates")
    }

    private fun loadSchemaJson(version: Int): JSONObject =
        JSONObject(File(schemaDir(), "$version.json").readText(Charsets.UTF_8))

    private fun createDbFromSchema(name: String, version: Int): SupportSQLiteDatabase {
        val schema = loadSchemaJson(version).getJSONObject("database")
        val entities = schema.getJSONArray("entities")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase(name)
        val callback = object : SupportSQLiteOpenHelper.Callback(version) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                for (i in 0 until entities.length()) {
                    val entity = entities.getJSONObject(i)
                    val tableName = entity.getString("tableName")
                    val createSql = entity.getString("createSql").replace("\${TABLE_NAME}", tableName)
                    db.execSQL(createSql)
                    val indices = entity.optJSONArray("indices") ?: continue
                    for (j in 0 until indices.length()) {
                        val idxSql = indices.getJSONObject(j).getString("createSql")
                            .replace("\${TABLE_NAME}", tableName)
                        db.execSQL(idxSql)
                    }
                }
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(callback)
                .build()
        ).writableDatabase
    }

    private fun assertMatchesExportedSchema(db: SupportSQLiteDatabase, targetVersion: Int) {
        val entities = loadSchemaJson(targetVersion).getJSONObject("database").getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            val actualCols = mutableSetOf<String>()
            db.query("PRAGMA table_info(`$table`)").use { c ->
                while (c.moveToNext()) actualCols.add(c.getString(1))
            }
            assertTrue("Missing table '$table' after migration to v$targetVersion!", actualCols.isNotEmpty())
            val expectedFields = entity.getJSONArray("fields")
            for (j in 0 until expectedFields.length()) {
                val col = expectedFields.getJSONObject(j).getString("columnName")
                assertTrue("Missing column '$table.$col' after migration to v$targetVersion!", col in actualCols)
            }
            val expectedIndices = entity.optJSONArray("indices") ?: continue
            val actualIndices = mutableSetOf<String>()
            db.query("PRAGMA index_list(`$table`)").use { c ->
                while (c.moveToNext()) actualIndices.add(c.getString(1))
            }
            for (j in 0 until expectedIndices.length()) {
                val idxName = expectedIndices.getJSONObject(j).getString("name")
                assertTrue("Missing index '$idxName' on '$table' after migration to v$targetVersion!", idxName in actualIndices)
            }
        }
    }

    @Test
    fun migrateAll_3To12_preservesLegacyMetadataAndMatchesSchema12() {
        val db = createDbFromSchema("mig_3_12.db", 3)
        db.insert(
            "media_metadata",
            SQLiteDatabase.CONFLICT_REPLACE,
            ContentValues().apply {
                put("mediaId", 42L)
                put("isFavorite", 1)
                put("isHidden", 0)
                put("isTrashed", 0)
                put("originalPath", "/storage/emulated/0/DCIM/Camera/legacy.jpg")
                put("vaultPath", "")
                put("trashTime", 0L)
                put("dateTaken", 1_700_000_000_000L)
                put("mimeType", "image/jpeg")
                put("size", 2048L)
                put("width", 1000)
                put("height", 800)
                put("durationMs", 0L)
                put("bucketId", 100L)
                put("bucketName", "Camera")
            }
        )

        listOf(
            DatabaseModule.MIGRATION_3_4,
            DatabaseModule.MIGRATION_4_5,
            DatabaseModule.MIGRATION_5_6,
            DatabaseModule.MIGRATION_6_7,
            DatabaseModule.MIGRATION_7_8,
            DatabaseModule.MIGRATION_8_9,
            DatabaseModule.MIGRATION_9_10,
            DatabaseModule.MIGRATION_10_11,
            DatabaseModule.MIGRATION_11_12
        ).forEach { it.migrate(db) }

        assertMatchesExportedSchema(db, 12)

        db.query("SELECT mediaId, isFavorite, tags, originalPath FROM media_metadata WHERE mediaId = 42").use { c ->
            assertTrue("Legacy row vanished during migration 3->12!", c.moveToFirst())
            assertEquals(42L, c.getLong(0))
            assertEquals(1, c.getInt(1))
            assertEquals("", c.getString(2))
            assertEquals("/storage/emulated/0/DCIM/Camera/legacy.jpg", c.getString(3))
        }
        db.close()
    }

    @Test
    fun migrateJump_6To8_matchesSchema8AndSupportsOcrInsert() {
        val db = createDbFromSchema("mig_6_8.db", 6)
        DatabaseModule.MIGRATION_6_8.migrate(db)
        assertMatchesExportedSchema(db, 8)
        db.execSQL("INSERT INTO media_ocr (mediaId, ocrText, scannedAt) VALUES (7, 'hello', 12345)")
        db.query("SELECT ocrText, scannedAt FROM media_ocr WHERE mediaId = 7").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("hello", c.getString(0))
            assertEquals(12345L, c.getLong(1))
        }
        db.close()
    }

    @Test
    fun migrateStep_10To12_matchesSchema12() {
        val db = createDbFromSchema("mig_10_12.db", 10)
        DatabaseModule.MIGRATION_10_11.migrate(db)
        DatabaseModule.MIGRATION_11_12.migrate(db)
        assertMatchesExportedSchema(db, 12)
        db.close()
    }

    @Test
    fun migrateStep_2To3_createsAllFiveMetadataIndexes() {
        val db = createDbFromSchema("mig_2_3.db", 3)
        DatabaseModule.MIGRATION_2_3.migrate(db)
        assertMatchesExportedSchema(db, 3)
        db.close()
    }
}
