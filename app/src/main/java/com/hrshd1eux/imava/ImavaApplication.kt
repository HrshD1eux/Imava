package com.hrshd1eux.imava

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ImavaApplication : Application(), ImageLoaderFactory {

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.hrshd1eux.imava.core.util.LocaleHelper.wrapContext(base))
    }

    override fun onCreate() {
        super.onCreate()
        try {
            com.hrshd1eux.imava.core.util.VaultCacheManager.clearCache(this)
            com.hrshd1eux.imava.core.util.VaultCacheManager.clearShareCache(this)
        } catch (_: Exception) {}
        try {
            androidx.work.WorkManager.getInstance(this).cancelUniqueWork("TrashAutoPurgeWork")
        } catch (_: Exception) {}
        if (BuildConfig.ENABLE_IN_APP_UPDATER) {
            scheduleAppUpdateChecker()
        } else {
            try {
                androidx.work.WorkManager.getInstance(this).cancelUniqueWork("ImavaAppUpdateCheckWork")
            } catch (_: Exception) {}
        }
    }

    private fun scheduleAppUpdateChecker() {
        try {
            val updateCheckRequest = androidx.work.PeriodicWorkRequestBuilder<com.hrshd1eux.imava.core.worker.AppUpdateCheckWorker>(
                24, java.util.concurrent.TimeUnit.HOURS
            ).build()

            androidx.work.WorkManager.getInstance(this).enqueueUniquePeriodicWork(
                "ImavaAppUpdateCheckWork",
                androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                updateCheckRequest
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(com.hrshd1eux.imava.core.util.VaultFetcher.Factory())
                add(com.hrshd1eux.imava.core.util.VaultFetcher.FileFactory())
                add(com.hrshd1eux.imava.core.util.MediaStoreThumbnailFetcher.Factory(this@ImavaApplication))
                add(VideoFrameDecoder.Factory())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                }
                add(GifDecoder.Factory())
                add(SvgDecoder.Factory())
                add(com.hrshd1eux.imava.core.util.RawPreviewDecoder.Factory(this@ImavaApplication))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(150L * 1024 * 1024) // 150 MB ceiling to prevent uncontrolled cache growth
                    .build()
            }
            .respectCacheHeaders(false)
            .build()
    }
}
