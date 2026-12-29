package com.hrshd1eux.imava.testutil

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.data.database.GalleryDatabase
import org.junit.rules.ExternalResource

/**
 * Real in-memory SQLite Room database rule for Robolectric & JVM tests.
 * Tests actual SQLite queries, indexes, conflict resolution, and transactions.
 */
class RealInMemoryRoomRule : ExternalResource() {
    lateinit var context: Context
        private set
    lateinit var database: GalleryDatabase
        private set

    override fun before() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, GalleryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    override fun after() {
        if (::database.isInitialized) {
            database.close()
        }
    }
}
