package com.hrshd1eux.imava.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scanned_directories")
data class ScannedDirectoryEntity(
    @PrimaryKey val dirPath: String,
    val lastModified: Long,
    val subDirs: String = "",
    val lastScannedAt: Long = 0L
) {
    fun getSubDirList(): List<String> {
        if (subDirs.isBlank()) return emptyList()
        return subDirs.split('\n')
            .filter { it.isNotEmpty() }
            .map { raw ->
                raw.replace("%0D", "\r")
                    .replace("%0A", "\n")
                    .replace("%25", "%")
            }
    }

    companion object {
        fun encodeSubDirs(paths: List<String>): String {
            if (paths.isEmpty()) return ""
            return paths.filter { it.isNotEmpty() }.joinToString("\n") { path ->
                path.replace("%", "%25")
                    .replace("\r", "%0D")
                    .replace("\n", "%0A")
            }
        }
    }
}
