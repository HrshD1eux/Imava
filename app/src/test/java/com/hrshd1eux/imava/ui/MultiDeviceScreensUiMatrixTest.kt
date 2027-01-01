package com.hrshd1eux.imava.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.common.AppLockScreen
import com.hrshd1eux.imava.ui.p2p.ImavaDropHistoryDialog
import com.hrshd1eux.imava.ui.settings.AboutLegalScreen
import com.hrshd1eux.imava.ui.settings.OpenSourceLicensesScreen
import com.hrshd1eux.imava.ui.settings.PermissionsTransparencyScreen
import com.hrshd1eux.imava.ui.settings.WebDavSettingsDialog
import com.hrshd1eux.imava.ui.settings.WhatsNewDialog
import com.hrshd1eux.imava.ui.vault.VaultSettingsScreen
import com.hrshd1eux.imava.ui.viewer.MotionPhotoExportDialog
import com.hrshd1eux.imava.ui.viewer.VideoTrimDialog
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Multi-device Compose UI matrix for standalone screens, settings screens,
 * legal/license/permissions screens, P2P history, WebDAV dialog, vault settings,
 * What's New, App Lock, Motion Photo export, and Video Trim dialogs across
 * small phone, fontScale 1.5x, Pixel 6 Pro, landscape, foldable (>=600dp), and tablet.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class MultiDeviceScreensUiMatrixTest(private val profile: DeviceProfile) {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun profiles(): List<Array<Any>> = listOf(
            DeviceProfile.SMALL_PHONE,
            DeviceProfile.SMALL_PHONE_LARGE_FONT,
            DeviceProfile.PIXEL_6_PRO,
            DeviceProfile.PHONE_LANDSCAPE,
            DeviceProfile.FOLDABLE_UNFOLDED,
            DeviceProfile.TABLET_LANDSCAPE
        ).map { arrayOf(it) }
    }

    @org.junit.Before
    fun resetDbSingleton() {
        composeRule.mainClock.autoAdvance = false
        com.hrshd1eux.imava.data.database.GalleryDatabase.resetInstanceForTesting()
    }

    @org.junit.After
    fun closeDbSingleton() {
        com.hrshd1eux.imava.data.database.GalleryDatabase.resetInstanceForTesting()
    }

    @Test
    fun aboutLegalScreen_rendersAllSectionsAndTriggersCallbacks() {
        var openedPerms = false
        var openedLicenses = false
        var back = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                AboutLegalScreen(
                    onBackClick = { back = true },
                    onOpenPermissions = { openedPerms = true },
                    onOpenLicenses = { openedLicenses = true }
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "AboutLegalScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 5)

        composeRule.onNodeWithContentDescription(context.getString(R.string.about_back_to_settings)).performClick()
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue("Expected Back callback on AboutLegalScreen!", back)
        val permNode = composeRule.onNodeWithText(context.getString(R.string.about_perm_transparency))
        permNode.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue("Expected Permissions callback on AboutLegalScreen!", openedPerms)
        composeRule.onNodeWithText(context.getString(R.string.about_licenses_title))
            .performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue("Expected Licenses callback on AboutLegalScreen!", openedLicenses)
    }

    @Test
    fun openSourceLicensesScreen_rendersWithoutFormatLeaks() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                OpenSourceLicensesScreen(onBackClick = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "OpenSourceLicensesScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
    }

    @Test
    fun permissionsTransparencyScreen_rendersWithoutFormatLeaks() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                PermissionsTransparencyScreen(onBackClick = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PermissionsTransparencyScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 1)
    }

    @Test
    fun whatsNewDialog_rendersAndClosesCleanly() {
        var dismissed = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                WhatsNewDialog(onDismissRequest = { dismissed = true })
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "WhatsNewDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
        composeRule.onNodeWithContentDescription(context.getString(R.string.action_close)).performClick()
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue("Expected Close button to dismiss WhatsNewDialog!", dismissed)
    }

    @Test
    fun appLockScreen_rendersAndTriggersUnlock() {
        var unlocked = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                AppLockScreen(onUnlockClick = { unlocked = true })
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "AppLockScreen/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.app_unlock_button))
            .performClick()
        // Robolectric default window height can clip higher-DPI profiled layouts; scroll-free fallback click via semantics action:
        if (!unlocked) {
            composeRule.onNodeWithText(context.getString(R.string.app_unlock_button))
                .fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsActions.OnClick]
                .action?.invoke()
        }
        assertTrue(unlocked)
    }

    @Test
    fun webDavSettingsDialog_rendersCleanlyWithoutFormatLeaks() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                WebDavSettingsDialog(allItems = listOf(TestMediaFixtures.photo(1L)), onDismiss = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "WebDavSettingsDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 4)
    }

    @Test
    fun vaultSettingsScreen_rendersCleanlyWithoutFormatLeaks() {
        val mockVm = io.mockk.mockk<MainViewModel>(relaxed = true)
        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultSettingsScreen(viewModel = mockVm, onBackClick = {}, onVaultDeleted = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultSettingsScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 4)
    }

    @Test
    fun imavaDropHistoryDialog_rendersEmptyStateAndFilters() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                ImavaDropHistoryDialog(onDismissRequest = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ImavaDropHistoryDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 1)
    }

    @Test
    fun motionPhotoExportDialog_rendersCleanly() {
        val dummyFile = File(context.cacheDir, "dummy_motion.mp4").apply { writeBytes(ByteArray(64)) }
        try {
            composeRule.setContent {
                ProfiledTestHost(profile) {
                    MotionPhotoExportDialog(videoFile = dummyFile, baseName = "MOTION_1", onDismiss = {})
                }
            }
            RuthlessUiAssertions.pumpUi(composeRule)
            RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "MotionPhotoExportDialog/${profile.name}")
        } finally {
            dummyFile.delete()
        }
    }

    @Test
    fun videoTrimDialog_rendersCleanly() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                VideoTrimDialog(
                    mediaItem = TestMediaFixtures.video(id = 77L, durationMs = 15_000L, useFileUri = true),
                    onDismiss = {},
                    onSuccess = {}
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VideoTrimDialog/${profile.name}")
    }
}
