package com.hrshd1eux.imava.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "imava_drop_history",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["direction"])
    ]
)
data class ImavaDropHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fileName: String,
    val fileSizeBytes: Long,
    val direction: String, // "SENT" or "RECEIVED"
    val clientIp: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "SUCCESS", // "SUCCESS" or "FAILED"
    val mediaUri: String? = null
) {
    companion object {
        const val DIRECTION_SENT = "SENT"
        const val DIRECTION_RECEIVED = "RECEIVED"
        const val DIRECTION_EVENT_STARTED = "EVENT_STARTED"
        const val DIRECTION_EVENT_STOPPED = "EVENT_STOPPED"
        const val STATUS_SUCCESS = "SUCCESS"
        const val STATUS_FAILED = "FAILED"
    }
}

enum class DropHistoryRetention(val prefKey: String, val durationMs: Long?) {
    WEEK_1("WEEK_1", 7L * 24L * 60L * 60L * 1000L),
    MONTH_1("MONTH_1", 30L * 24L * 60L * 60L * 1000L),
    MONTH_3("MONTH_3", 90L * 24L * 60L * 60L * 1000L),
    MONTH_6("MONTH_6", 180L * 24L * 60L * 60L * 1000L),
    YEAR_1("YEAR_1", 365L * 24L * 60L * 60L * 1000L),
    NEVER("NEVER", null);

    fun cutoffTimestampMs(nowMs: Long = System.currentTimeMillis()): Long? =
        durationMs?.let { (nowMs - it).coerceAtLeast(0L) }

    companion object {
        const val PREFS_NAME = "gallery_prefs"
        const val PREF_KEY = "drop_history_retention"

        fun fromPrefValue(value: String?): DropHistoryRetention =
            entries.firstOrNull { it.prefKey == value } ?: MONTH_1

        fun load(context: android.content.Context): DropHistoryRetention {
            val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            return fromPrefValue(prefs.getString(PREF_KEY, MONTH_1.prefKey))
        }

        fun save(context: android.content.Context, retention: DropHistoryRetention) {
            val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            prefs.edit().putString(PREF_KEY, retention.prefKey).apply()
        }
    }
}
