package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun `selectGithubApkAsset ignores fdroid apk even when listed first`() {
        val fdroidApk = ReleaseApkAsset(
            name = "Imava-v1.1.138_fdroid.apk",
            downloadUrl = "https://example.com/Imava-v1.1.138_fdroid.apk",
            sizeBytes = 39_800_000L
        )
        val githubApk = ReleaseApkAsset(
            name = "Imava-v1.1.138.apk",
            downloadUrl = "https://example.com/Imava-v1.1.138.apk",
            sizeBytes = 39_850_000L
        )

        val selected = AppUpdateManager.selectGithubApkAsset(listOf(fdroidApk, githubApk))

        assertEquals(githubApk, selected)
    }

    @Test
    fun `selectGithubApkAsset falls back to single fdroid apk when no github apk exists`() {
        val fdroidApk = ReleaseApkAsset(
            name = "Imava-v1.1.138_fdroid.apk",
            downloadUrl = "https://example.com/Imava-v1.1.138_fdroid.apk",
            sizeBytes = 39_800_000L
        )

        val selected = AppUpdateManager.selectGithubApkAsset(listOf(fdroidApk))

        assertEquals(fdroidApk, selected)
    }

    @Test
    fun `selectGithubApkAsset ignores non-apk and blank urls`() {
        val zipAsset = ReleaseApkAsset(
            name = "source.zip",
            downloadUrl = "https://example.com/source.zip",
            sizeBytes = 100L
        )
        val blankUrlApk = ReleaseApkAsset(
            name = "Imava-v1.1.138.apk",
            downloadUrl = "   ",
            sizeBytes = 39_850_000L
        )

        val selected = AppUpdateManager.selectGithubApkAsset(listOf(zipAsset, blankUrlApk))

        assertNull(selected)
    }
}
