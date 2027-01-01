package com.hrshd1eux.imava.data.sync.webdav

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.hrshd1eux.imava.core.util.AppLockManager
import com.hrshd1eux.imava.data.media.MediaStoreDataSource
import com.hrshd1eux.imava.data.model.MediaItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.unmockkAll
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebDavSyncAndWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("webdav_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppLockManager.clearCacheForTesting()
    }

    @After
    fun tearDown() {
        unmockkAll()
        AppLockManager.clearCacheForTesting()
    }

    private fun sampleConfig(includeVideos: Boolean = false, autoBackup: Boolean = true) = WebDavConfig(
        serverUrl = "https://nas.example.com/webdav",
        username = "alice",
        password = "secret",
        remoteDirectory = "ImavaBackup",
        includeVideos = includeVideos,
        autoBackupEnabled = autoBackup
    )

    private fun photo(id: Long, path: String = "/DCIM/Camera/IMG_$id.jpg", bucketId: Long = 1L, bucketName: String = "Camera", isHidden: Boolean = false, isTrashed: Boolean = false) =
        MediaItem.Photo(
            id = id,
            uri = Uri.parse("content://media/external/images/media/$id"),
            path = path,
            mimeType = "image/jpeg",
            dateTaken = 1000L + id,
            size = 1024L,
            width = 100,
            height = 100,
            isHidden = isHidden,
            isTrashed = isTrashed,
            bucketId = bucketId,
            bucketName = bucketName
        )

    private fun video(id: Long) = MediaItem.Video(
        id = id,
        uri = Uri.parse("content://media/external/video/media/$id"),
        path = "/DCIM/Camera/VID_$id.mp4",
        mimeType = "video/mp4",
        dateTaken = 2000L + id,
        size = 4096L,
        width = 1920,
        height = 1080,
        durationMs = 5000L,
        bucketId = 1L,
        bucketName = "Camera"
    )

    @Test
    fun findUntrustedCertificateException_findsDirectAndNested_andIgnoresUnrelated() {
        val certErr = UntrustedCertificateException("AA:BB", "CN=nas", "CN=nas")
        val wrapped = RuntimeException("outer", IOException("mid", certErr))

        assertSame(certErr, WebDavClient.findUntrustedCertificateException(certErr))
        assertSame(certErr, WebDavClient.findUntrustedCertificateException(wrapped))
        assertNull(WebDavClient.findUntrustedCertificateException(IOException("timeout")))
        assertNull(WebDavClient.findUntrustedCertificateException(null))
    }

    @Test
    fun webDavConfig_updateLastBackup_andAsyncSyncedIds_persistCleanly() = runBlocking {
        WebDavConfigManager.updateLastBackup(context, timestamp = 123456L, count = 7, status = "OK")
        val cfg = WebDavConfigManager.loadConfig(context)
        assertEquals(123456L, cfg.lastBackupTimestamp)
        assertEquals(7, cfg.lastBackupCount)
        assertEquals("OK", cfg.lastBackupStatus)

        WebDavConfigManager.markIdsAsSynced(context, listOf(10L, 20L))
        val ids = WebDavConfigManager.getSyncedIdsAsync(context)
        assertTrue(ids.contains("10"))
        assertTrue(ids.contains("20"))

        WebDavConfigManager.clearSyncedIdsAsync(context)
        assertTrue(WebDavConfigManager.getSyncedIdsAsync(context).isEmpty())
    }

    @Test
    fun startSync_whenNotConfigured_setsErrorStatusWithoutUploading() {
        mockkObject(WebDavConfigManager, WebDavClient)
        every { WebDavConfigManager.loadConfig(context) } returns WebDavConfig()

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var finishedCalled = false
        WebDavSyncManager.startSync(context, scope, listOf(photo(1L))) { _, _ -> finishedCalled = true }

        assertFalse(WebDavSyncManager.isSyncing.value)
        assertFalse(finishedCalled)
        assertTrue(WebDavSyncManager.syncStatus.value.isNotBlank())
        coVerify(exactly = 0) { WebDavClient.uploadMedia(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun startSync_filtersHiddenTrashedLockedVideosAndAlreadySynced() = runBlocking {
        mockkObject(WebDavConfigManager, WebDavClient, AppLockManager)
        val cfg = sampleConfig(includeVideos = false)
        every { WebDavConfigManager.loadConfig(context) } returns cfg
        every { WebDavConfigManager.getSyncedIds(context) } returns setOf("5")
        every { WebDavConfigManager.markIdAsSynced(context, any()) } returns Unit
        every { WebDavConfigManager.updateLastBackup(context, any(), any(), any()) } returns Unit
        every { AppLockManager.isMediaItemLocked(context, 99L, "Private") } returns true
        every { AppLockManager.isMediaItemLocked(context, 1L, "Camera") } returns false
        coEvery { WebDavClient.ensureRemoteDirectory(any(), any()) } returns Result.success(Unit)
        val uploadedPaths = mutableListOf<String>()
        coEvery {
            WebDavClient.uploadMedia(any(), any(), any(), capture(uploadedPaths), any(), any())
        } returns Result.success(Unit)

        val done = CompletableDeferred<Pair<Int, Int>>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        WebDavSyncManager.startSync(
            context = context,
            scope = scope,
            allItems = listOf(
                photo(1L, isHidden = true),
                photo(2L, isTrashed = true),
                photo(3L, bucketId = 99L, bucketName = "Private"),
                video(4L),
                photo(5L), // already synced
                photo(6L)  // ONLY eligible item
            )
        ) { ok, fail -> done.complete(ok to fail) }

        val (ok, fail) = withTimeout(10_000L) { done.await() }
        assertEquals(1, ok)
        assertEquals(0, fail)
        assertEquals(listOf("ImavaBackup/Camera/IMG_6.jpg"), uploadedPaths)
        assertFalse(WebDavSyncManager.isSyncing.value)
        assertEquals(1f, WebDavSyncManager.syncProgressFraction.value, 0.001f)
    }

    @Test
    fun startSync_abortsImmediatelyOnUntrustedCertificateOrCleartext() = runBlocking {
        mockkObject(WebDavConfigManager, WebDavClient, AppLockManager)
        every { WebDavConfigManager.loadConfig(context) } returns sampleConfig()
        every { WebDavConfigManager.getSyncedIds(context) } returns emptySet()
        every { AppLockManager.isMediaItemLocked(any(), any(), any()) } returns false
        coEvery { WebDavClient.ensureRemoteDirectory(any(), any()) } returns
            Result.failure(CleartextNotAllowedException("HTTP blocked"))

        val done = CompletableDeferred<Pair<Int, Int>>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        WebDavSyncManager.startSync(context, scope, listOf(photo(1L), photo(2L))) { ok, fail ->
            done.complete(ok to fail)
        }

        val (ok, fail) = withTimeout(10_000L) { done.await() }
        assertEquals(0, ok)
        assertEquals(0, fail)
        assertFalse(WebDavSyncManager.isSyncing.value)
        assertTrue(WebDavSyncManager.syncStatus.value.contains("HTTP blocked"))
        coVerify(exactly = 0) { WebDavClient.uploadMedia(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun startSync_tracksPartialFailuresAccurately() = runBlocking {
        mockkObject(WebDavConfigManager, WebDavClient, AppLockManager)
        every { WebDavConfigManager.loadConfig(context) } returns sampleConfig()
        every { WebDavConfigManager.getSyncedIds(context) } returns emptySet()
        every { WebDavConfigManager.markIdAsSynced(context, any()) } returns Unit
        every { WebDavConfigManager.updateLastBackup(context, any(), any(), any()) } returns Unit
        every { AppLockManager.isMediaItemLocked(any(), any(), any()) } returns false
        coEvery { WebDavClient.ensureRemoteDirectory(any(), any()) } returns Result.success(Unit)
        coEvery {
            WebDavClient.uploadMedia(any(), any(), any(), match { it.contains("IMG_1") }, any(), any())
        } returns Result.success(Unit)
        coEvery {
            WebDavClient.uploadMedia(any(), any(), any(), match { it.contains("IMG_2") }, any(), any())
        } returns Result.failure(IOException("507 Insufficient Storage"))

        val done = CompletableDeferred<Pair<Int, Int>>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        WebDavSyncManager.startSync(context, scope, listOf(photo(1L), photo(2L))) { ok, fail ->
            done.complete(ok to fail)
        }

        val (ok, fail) = withTimeout(10_000L) { done.await() }
        assertEquals(1, ok)
        assertEquals(1, fail)
        assertFalse(WebDavSyncManager.isSyncing.value)
        assertNotNull(WebDavSyncManager.syncStatus.value)
    }

    @Test
    fun backupWorker_whenUnconfiguredOrDisabled_returnsSuccessWithoutNetwork() = runBlocking {
        mockkObject(WebDavConfigManager, WebDavClient)
        every { WebDavConfigManager.loadConfig(context) } returns WebDavConfig(autoBackupEnabled = false)

        val worker = TestListenableWorkerBuilder<WebDavBackupWorker>(context).build()
        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { WebDavClient.ensureRemoteDirectory(any(), any()) }
    }

    @Test
    fun backupWorker_uploadsOnlyEligibleItems_andRetriesOnException() = runBlocking {
        mockkObject(WebDavConfigManager, WebDavClient, AppLockManager)
        mockkConstructor(MediaStoreDataSource::class)
        every { WebDavConfigManager.loadConfig(context) } returns sampleConfig(includeVideos = false, autoBackup = true)
        every { WebDavConfigManager.getSyncedIds(context) } returns setOf("10")
        every { WebDavConfigManager.markIdAsSynced(context, any()) } returns Unit
        every { WebDavConfigManager.updateLastBackup(context, any(), any(), any()) } returns Unit
        every { AppLockManager.isMediaItemLocked(context, 77L, "Secret") } returns true
        every { AppLockManager.isMediaItemLocked(context, 1L, "Camera") } returns false
        coEvery { WebDavClient.ensureRemoteDirectory(any(), any()) } returns Result.success(Unit)
        coEvery { WebDavClient.uploadMedia(any(), any(), any(), any(), any(), any()) } returns Result.success(Unit)
        coEvery { anyConstructed<MediaStoreDataSource>().fetchMedia(500, 0, null) } returns listOf(
            photo(10L),
            photo(11L, isHidden = true),
            photo(12L, bucketId = 77L, bucketName = "Secret"),
            video(13L),
            photo(14L)
        )
        coEvery { anyConstructed<MediaStoreDataSource>().fetchMedia(500, 500, null) } returns emptyList()

        val worker = TestListenableWorkerBuilder<WebDavBackupWorker>(context).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        coVerify(exactly = 1) { WebDavClient.uploadMedia(any(), any(), any(), "ImavaBackup/Camera/IMG_14.jpg", any(), any()) }

        // Force exception -> must return retry(), never crash
        coEvery { WebDavClient.ensureRemoteDirectory(any(), any()) } throws IOException("Network dropped")
        val retryWorker = TestListenableWorkerBuilder<WebDavBackupWorker>(context).build()
        assertEquals(ListenableWorker.Result.retry(), retryWorker.doWork())
    }
}
