package com.hrshd1eux.imava.e2e

import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.paging.PagingSource
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.util.AppLockManager
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.paging.MediaPagingSource
import com.hrshd1eux.imava.data.repository.MediaRepository
import com.hrshd1eux.imava.testutil.RealInMemoryRoomRule
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.MainViewModel
import com.hrshd1eux.imava.ui.SortOrder
import com.hrshd1eux.imava.ui.albums.AlbumStateHolder
import com.hrshd1eux.imava.ui.vault.VaultStateHolder
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Concurrency stress & process-death state-restoration suites.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConcurrencyAndProcessDeathTest {

    @get:Rule
    val roomRule = RealInMemoryRoomRule()

    private lateinit var context: Context
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("album_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppLockManager.clearCacheForTesting()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        AppLockManager.clearCacheForTesting()
    }

    @Test
    fun concurrentRoomFavoritesTagsAndReads_neverLoseRowsOrThrow() = runBlocking {
        val dao = roomRule.database.metadataDao()
        val ids = (1L..40L).toList()

        // Seed 40 rows concurrently
        ids.map { id ->
            async(Dispatchers.IO) {
                dao.insertOrUpdate(
                    MediaMetadataEntity(mediaId = id, isFavorite = false, tags = "seed", originalPath = "/tmp/$id.jpg")
                )
            }
        }.awaitAll()

        // Concurrent toggles + reads
        ids.map { id ->
            async(Dispatchers.IO) {
                val cur = dao.getMetadataForMedia(id)!!
                dao.insertOrUpdate(cur.copy(isFavorite = (id % 2L == 0L), tags = "seed,tag_$id"))
            }
        }.awaitAll()

        val all = dao.getAllMetadata()
        assertEquals(40, all.size)
        assertEquals(20, all.count { it.isFavorite })
        assertTrue(all.all { it.tags.contains("tag_${it.mediaId}") })
    }

    @Test
    fun concurrentPagingInvalidationsAndAppLockToggles_neverCrashOrCorruptState() = runBlocking {
        val backing = CopyOnWriteArrayList(TestMediaFixtures.generateMixedLibrary(120))
        val repo = mockk<MediaRepository>(relaxed = true)
        coEvery { repo.loadMediaPaged(any(), any(), any(), any(), any(), any()) } answers {
            val limit = firstArg<Int>()
            val offset = secondArg<Int>()
            val snap = backing.toList()
            if (offset >= snap.size) emptyList() else snap.subList(offset, minOf(snap.size, offset + limit))
        }
        val albumState = AlbumStateHolder(context)
        val errors = CopyOnWriteArrayList<Throwable>()

        val jobs = (0 until 16).map { worker ->
            async(Dispatchers.Default) {
                runCatching {
                    repeat(15) { step ->
                        val src = MediaPagingSource(repo, bucketId = null, sortOrder = SortOrder.NEWEST_FIRST)
                        val res = src.load(PagingSource.LoadParams.Refresh(null, 30, false))
                        check(res is PagingSource.LoadResult.Page)
                        val bid = ((worker * 10 + step) % 5).toLong() + 1L
                        if (step % 2 == 0) {
                            AppLockManager.lockAlbum(context, bid, "Album$bid")
                            albumState.excludeBucket(bid)
                        } else {
                            AppLockManager.unlockAlbum(context, bid, "Album$bid")
                            albumState.restoreExcludedBucket(bid.toString())
                        }
                        AppLockManager.getLockedSnapshot(context)
                    }
                }.onFailure { errors.add(it) }
            }
        }
        jobs.awaitAll()
        assertTrue("Concurrency errors occurred: ${errors.joinToString()}", errors.isEmpty())
    }

    @Test
    fun processDeath_savedStateHandleRestoresCurrentBucketAndVaultRelocks() {
        val app = context as Application
        val mockRepo = mockk<MediaRepository>(relaxed = true) {
            every { getMediaFlow(any(), any(), any()) } returns emptyFlow()
            every { getMediaFlowForBuckets(any(), any(), any(), any()) } returns emptyFlow()
            every { getFavoriteMediaFlow() } returns emptyFlow()
            every { getTrashedMediaFlow() } returns emptyFlow()
            every { getHiddenMediaFlow(any(), any()) } returns emptyFlow()
            every { getBucketsFlow() } returns emptyFlow()
            coEvery { getBuckets() } returns emptyList()
        }

        // Simulate Android process recreation with SavedStateHandle carrying active album ID
        val restoredState = SavedStateHandle(mapOf("current_bucket_id" to 4242L))
        val vm = MainViewModel(app, mockRepo, restoredState)
        assertEquals(4242L, vm.currentBucketId)

        // Fresh VaultStateHolder after process death MUST default to locked
        val freshVault = VaultStateHolder()
        assertFalse("Vault must ALWAYS start locked after process recreation!", freshVault.isVaultUnlocked.value)
        assertFalse("Decoy flag must reset after process recreation!", freshVault.isDecoyVault)
    }
}
