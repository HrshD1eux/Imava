package com.hrshd1eux.imava.ui.albums

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.ui.MainViewModel.AlbumLayoutMode
import com.hrshd1eux.imava.ui.MainViewModel.AlbumSortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlbumStateHolderTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("album_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun albumPrefs_sortLayoutPinExcludeCoverMerge_persistAcrossRecreation() {
        val holder = AlbumStateHolder(context)
        holder.setAlbumSortOrder(AlbumSortOrder.COUNT_DESC)
        holder.setAlbumLayoutMode(AlbumLayoutMode.LIST)
        holder.setCustomAlbumCover(bucketId = 10L, mediaId = 999L)
        holder.togglePinBucket(10L)
        holder.excludeBucket(20L)
        holder.setMergeSameNamedAlbums(false)

        // Recreate from disk prefs
        val reloaded = AlbumStateHolder(context)
        assertEquals(AlbumSortOrder.COUNT_DESC, reloaded.albumSortOrder.value)
        assertEquals(AlbumLayoutMode.LIST, reloaded.albumLayoutMode.value)
        assertEquals(999L, reloaded.customAlbumCovers.value[10L])
        assertTrue(reloaded.pinnedBucketIds.value.contains("10"))
        assertTrue(reloaded.excludedBucketIds.value.contains("20"))
        assertFalse(reloaded.mergeSameNamedAlbums.value)

        // Unpin & restore excluded
        reloaded.togglePinBucket(10L)
        reloaded.restoreExcludedBucket("20")
        assertFalse(reloaded.pinnedBucketIds.value.contains("10"))
        assertFalse(reloaded.excludedBucketIds.value.contains("20"))
    }

    @Test
    fun corruptEnumAndLegacyPrefsFallback_recoverSafelyWithoutCrash() {
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit()
            .putString("album_sort_order", "GARBAGE_ENUM")
            .putString("album_layout_mode", "BOGUS_LAYOUT")
            .putString("custom_cover_55", "777")
            .commit()
        context.getSharedPreferences("album_prefs", Context.MODE_PRIVATE).edit()
            .putStringSet("pinned_buckets", setOf("55"))
            .putStringSet("excluded_buckets", setOf("66"))
            .commit()

        val holder = AlbumStateHolder(context)
        assertEquals(AlbumSortOrder.NAME_ASC, holder.albumSortOrder.value)
        assertEquals(AlbumLayoutMode.GRID_2, holder.albumLayoutMode.value)
        assertEquals(777L, holder.customAlbumCovers.value[55L])
        assertTrue(holder.pinnedBucketIds.value.contains("55"))
        assertTrue(holder.excludedBucketIds.value.contains("66"))
    }
}
