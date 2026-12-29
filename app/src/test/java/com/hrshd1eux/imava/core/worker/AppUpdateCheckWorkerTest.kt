package com.hrshd1eux.imava.core.worker

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.hrshd1eux.imava.core.util.AppUpdateManager
import com.hrshd1eux.imava.core.util.UpdateInfo
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateCheckWorkerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        mockkObject(AppUpdateManager)
    }

    @After
    fun tearDown() {
        unmockkObject(AppUpdateManager)
    }

    @Test
    fun doWork_whenAutoCheckDisabled_skipsNetworkAndSucceeds() = runTest {
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("auto_check_updates", false).commit()

        val worker = TestListenableWorkerBuilder<AppUpdateCheckWorker>(context).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { AppUpdateManager.checkForUpdates(any()) }
    }

    @Test
    fun doWork_whenNetworkFails_returnsRetry() = runTest {
        if (!com.hrshd1eux.imava.BuildConfig.ENABLE_IN_APP_UPDATER) return@runTest
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("auto_check_updates", true).commit()
        coEvery { AppUpdateManager.checkForUpdates(any()) } throws RuntimeException("offline")

        val worker = TestListenableWorkerBuilder<AppUpdateCheckWorker>(context).build()
        assertEquals(ListenableWorker.Result.retry(), worker.doWork())
    }

    @Test
    fun doWork_whenUpdateAvailable_succeedsWithoutCrash() = runTest {
        if (!com.hrshd1eux.imava.BuildConfig.ENABLE_IN_APP_UPDATER) return@runTest
        context.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean("auto_check_updates", true).commit()
        coEvery { AppUpdateManager.checkForUpdates(any()) } returns UpdateInfo(
            hasUpdate = true,
            currentVersion = "1.1.147",
            latestVersion = "9.9.9",
            releaseNotes = "Huge release",
            apkDownloadUrl = "https://example.com/app.apk"
        )

        val worker = TestListenableWorkerBuilder<AppUpdateCheckWorker>(context).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
    }
}
