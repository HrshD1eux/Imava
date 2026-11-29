package com.hrshd1eux.imava.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ScannedDirectoryDao {
    @Query("SELECT * FROM scanned_directories")
    suspend fun getAllScannedDirectories(): List<ScannedDirectoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatch(directories: List<ScannedDirectoryEntity>)

    @Query("DELETE FROM scanned_directories WHERE dirPath IN (:paths)")
    suspend fun deleteByPaths(paths: List<String>)

    @Query("DELETE FROM scanned_directories")
    suspend fun clearAll()
}
