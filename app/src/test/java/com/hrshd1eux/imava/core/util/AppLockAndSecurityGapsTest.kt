package com.hrshd1eux.imava.core.util

import android.app.KeyguardManager
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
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
class AppLockAndSecurityGapsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("imava_app_lock_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        AppLockManager.clearCacheForTesting()
    }

    @After
    fun tearDown() {
        unmockkAll()
        AppLockManager.clearCacheForTesting()
    }

    @Test
    fun appLockAndTrashLock_flagsAndSessionLifecycleWorkEndToEnd() {
        mockkStatic(BiometricManager::class)
        val mockBio = mockk<BiometricManager>(relaxed = true)
        every { BiometricManager.from(any()) } returns mockBio
        every { mockBio.canAuthenticate(any()) } returns BiometricManager.BIOMETRIC_SUCCESS

        assertFalse(AppLockManager.isAppLockEnabled(context))
        AppLockManager.setAppLockEnabled(context, true)
        assertTrue(AppLockManager.isAppLockEnabled(context))
        AppLockManager.setAppLockEnabled(context, false)
        assertFalse(AppLockManager.isAppLockEnabled(context))
        assertTrue(AppLockManager.isAppUnlockedForSession())

        // Trash lock defaults to enabled
        assertTrue(AppLockManager.isTrashLockEnabled(context))
        AppLockManager.lockTrashSession()
        assertFalse(AppLockManager.isTrashUnlockedForSession())
        assertTrue(AppLockManager.isTrashLockActive(context))
        assertTrue(AppLockManager.isTrashLocked(context))

        AppLockManager.markTrashUnlockedForSession()
        assertTrue(AppLockManager.isTrashUnlockedForSession())
        assertFalse(AppLockManager.isTrashLocked(context))

        AppLockManager.setTrashLockEnabled(context, false)
        assertFalse(AppLockManager.isTrashLockEnabled(context))
        assertFalse(AppLockManager.isTrashLockActive(context))
        assertFalse(AppLockManager.isTrashLocked(context))
    }

    @Test
    fun lockedBucketsAndPaths_isMediaItemLocked_matchesByIdAndCaseInsensitiveName() {
        AppLockManager.lockAlbum(context, bucketId = 555L, bucketName = "Tax Docs", folderPath = "/storage/emulated/0/TaxDocs")

        assertTrue(AppLockManager.getLockedBucketIds(context).contains(555L))
        assertTrue(AppLockManager.getLockedFolderPaths(context).contains("/storage/emulated/0/TaxDocs"))
        assertTrue(AppLockManager.isMediaItemLocked(context, 555L, "Other"))
        assertTrue(AppLockManager.isMediaItemLocked(context, 999L, "tax docs"))
        assertFalse(AppLockManager.isMediaItemLocked(context, 100L, "Camera"))

        val snap = AppLockManager.getLockedSnapshot(context)
        assertTrue(snap.isLockedForSession(555L, "Tax Docs"))
        AppLockManager.markAlbumUnlockedForSession(555L)
        assertFalse(AppLockManager.getLockedSnapshot(context).isLockedForSession(555L, "Tax Docs"))
    }

    @Test
    fun localeHelper_resolvesTargetsAndWrapsContext() {
        assertEquals("pt", LocaleHelper.resolveTargetLocale("pt-BR").language)
        assertEquals("BR", LocaleHelper.resolveTargetLocale("pt-BR").country)
        assertEquals("hi", LocaleHelper.resolveTargetLocale("hi").language)
        assertTrue(LocaleHelper.resolveTargetLocale("").language.isNotBlank())

        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE)
            .edit().putString("app_language", "fr").commit()
        assertEquals("fr", LocaleHelper.getSavedLanguageTag(context))
        val wrapped = LocaleHelper.wrapContext(context)
        val localized = LocaleHelper.localizedContext(context)
        assertEquals("fr", wrapped.resources.configuration.locales.get(0).language)
        assertEquals("fr", localized.resources.configuration.locales.get(0).language)
    }

    @Test
    fun appUpdateManager_versionComparisonFormattingAndDismissal() {
        assertTrue(AppUpdateManager.isVersionOlderThan("1.1.7", "1.1.8"))
        assertTrue(AppUpdateManager.isVersionOlderThan("v1.1.9", "1.1.10"))
        assertFalse(AppUpdateManager.isVersionOlderThan("1.1.10", "1.1.9"))
        assertFalse(AppUpdateManager.isVersionOlderThan("1.2", "1.2.0"))
        assertTrue(AppUpdateManager.isVersionOlderThan("1.2", "1.2.1"))

        val cleaned = AppUpdateManager.formatCleanReleaseNotes(
            "### Highlights\n* **Fast** sync\n- Fixed `crash` \$100"
        )
        assertEquals("Highlights\n• Fast sync\n• Fixed crash 100", cleaned)

        assertTrue(AppUpdateManager.shouldPromptUpdate(context, "9.9.9"))
        AppUpdateManager.markUpdateDismissed(context, "9.9.9")
        assertFalse(AppUpdateManager.shouldPromptUpdate(context, "9.9.9"))
        assertTrue(AppUpdateManager.shouldPromptUpdate(context, "10.0.0"))
    }

    @Test
    fun fileShredderUtil_secureShredPreferencePersists() {
        FileShredderUtil.setSecureShredEnabled(context, true)
        assertTrue(FileShredderUtil.isSecureShredEnabled(context))
        FileShredderUtil.setSecureShredEnabled(context, false)
        assertFalse(FileShredderUtil.isSecureShredEnabled(context))
    }
}
