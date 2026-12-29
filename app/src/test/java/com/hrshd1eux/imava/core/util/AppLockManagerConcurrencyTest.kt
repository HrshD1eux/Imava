package com.hrshd1eux.imava.core.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockManagerConcurrencyTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppLockManager.clearCacheForTesting()
    }

    @Test
    fun sameNamedFolders_unlockingOneMustKeepOtherLockedByIdAndName() {
        val dcimPrivate = "/storage/emulated/0/DCIM/Private"
        val picsPrivate = "/storage/emulated/0/Pictures/Private"
        AppLockManager.lockAlbum(context, bucketId = 101L, bucketName = "Private", folderPath = dcimPrivate)
        AppLockManager.lockAlbum(context, bucketId = 202L, bucketName = "Private", folderPath = picsPrivate)

        assertTrue(AppLockManager.isAlbumLocked(context, 101L, "Private"))
        assertTrue(AppLockManager.isAlbumLocked(context, 202L, "Private"))

        AppLockManager.unlockAlbum(context, bucketId = 101L, bucketName = "Private", folderPath = dcimPrivate)
        assertTrue(
            "Other same-named folder (202L) MUST remain locked!",
            AppLockManager.isAlbumLocked(context, 202L, "Private")
        )
        assertTrue(
            "Locked bucket names must still retain 'private' while /Pictures/Private is locked!",
            AppLockManager.getLockedBucketNames(context).contains("private")
        )
    }

    @Test
    fun concurrentSessionUnlockAndCheck_16Threads_zeroExceptionsOrCorruptState() {
        val pool = Executors.newFixedThreadPool(16)
        val latch = CountDownLatch(16)
        val failure = AtomicReference<Throwable?>(null)

        repeat(16) { worker ->
            pool.execute {
                try {
                    repeat(100) { i ->
                        val id = ((worker * 100) + i).toLong()
                        AppLockManager.markAlbumUnlockedForSession(id)
                        AppLockManager.isAlbumLocked(context, id, "Album$id")
                        if (i % 7 == 0) AppLockManager.lockAlbum(context, id, "Album$id")
                    }
                } catch (t: Throwable) {
                    failure.compareAndSet(null, t)
                } finally {
                    latch.countDown()
                }
            }
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS))
        pool.shutdown()
        assertTrue("Thread-safety crash: ${failure.get()}", failure.get() == null)
    }
}
