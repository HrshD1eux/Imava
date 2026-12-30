package com.hrshd1eux.imava.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.p2p.ImavaDropServer
import com.hrshd1eux.imava.core.util.UpdateInfo
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.collage.CollageMakerScreen
import com.hrshd1eux.imava.ui.common.AppUpdateDialog
import com.hrshd1eux.imava.ui.common.SecureShredderNoticeDialog
import com.hrshd1eux.imava.ui.compare.PhotoCompareScreen
import com.hrshd1eux.imava.ui.p2p.ImavaDropDialog
import com.hrshd1eux.imava.ui.slideshow.SlideshowPlayerScreen
import com.hrshd1eux.imava.ui.timeline.MemoriesStoriesHeader
import com.hrshd1eux.imava.ui.timeline.MemoryStory
import com.hrshd1eux.imava.ui.timeline.MemoryStoryPlayerScreen
import com.hrshd1eux.imava.ui.vault.ChangeMasterPasswordDialog
import com.hrshd1eux.imava.ui.vault.DeleteVaultConfirmationDialog
import com.hrshd1eux.imava.ui.vault.ExportPasswordDialog
import com.hrshd1eux.imava.ui.vault.RestorePasswordDialog
import com.hrshd1eux.imava.ui.vault.SetDecoyCredentialDialog
import com.hrshd1eux.imava.ui.vault.VaultAddMediaDialog
import com.hrshd1eux.imava.ui.vault.VaultSecurityDialog
import com.hrshd1eux.imava.ui.vault.VaultSetupScreen
import com.hrshd1eux.imava.ui.vault.VaultUnlockDialog
import com.hrshd1eux.imava.ui.viewer.MediaInfoContent
import com.hrshd1eux.imava.ui.viewer.OcrScanBottomSheet
import io.mockk.mockk
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Exhaustive multi-device Compose UI matrix covering ALL remaining fullscreen overlays,
 * Vault screens & dialogs (Setup, Unlock, AddMedia, Security, ChangePassword, Decoy,
 * Delete, Export, Restore), P2P ImavaDropDialog, AppUpdateDialog, SecureShredderNotice,
 * InfoBottomSheet content, OcrScanBottomSheet, Collage, Compare, Slideshow, and Memories.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [29])
class MultiDeviceOverlaysUiMatrixTest(private val profile: DeviceProfile) {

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

    @Before
    fun setUp() {
        composeRule.mainClock.autoAdvance = false
        context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("update_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("app_notices", Context.MODE_PRIVATE).edit().clear().commit()
        ImavaDropServer.stop()
    }

    @After
    fun tearDown() {
        ImavaDropServer.stop()
    }

    @Test
    fun collageMakerScreen_rendersCleanlyOnAllDevices() {
        val uris = listOf(TestMediaFixtures.photo(1L).uri, TestMediaFixtures.photo(2L).uri)
        composeRule.setContent {
            ProfiledTestHost(profile) {
                CollageMakerScreen(imageUris = uris, onDismiss = {}, onCollageSaved = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "CollageMaker/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun photoCompareScreen_rendersCleanlyOnAllDevices() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                PhotoCompareScreen(
                    item1 = TestMediaFixtures.photo(1L),
                    item2 = TestMediaFixtures.photo(2L),
                    onBack = {}
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PhotoCompare/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun slideshowPlayerScreen_rendersCleanlyOnAllDevices() {
        val items = listOf(TestMediaFixtures.photo(1L), TestMediaFixtures.photo(2L))
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SlideshowPlayerScreen(mediaItems = items, startIndex = 0, onDismiss = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 300L)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "Slideshow/${profile.name}")
    }

    @Test
    fun memoryStoryHeaderAndPlayer_renderCleanlyOnAllDevices() {
        val items = listOf(TestMediaFixtures.photo(1L), TestMediaFixtures.photo(2L))
        val story = MemoryStory(
            id = "m1",
            title = "1 Year Ago Today",
            dateSubtitle = "Dec 29, 2025",
            coverItem = items.first(),
            items = items
        )
        composeRule.setContent {
            ProfiledTestHost(profile) {
                MemoriesStoriesHeader(memories = listOf(story), onStoryClick = {}, onDismiss = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "MemoriesHeader/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 1)
    }

    @Test
    fun memoryStoryPlayerScreen_rendersCleanlyOnAllDevices() {
        val items = listOf(TestMediaFixtures.photo(1L), TestMediaFixtures.photo(2L))
        val story = MemoryStory("m1", "1 Year Ago", "Dec 29, 2025", items.first(), items)
        composeRule.setContent {
            ProfiledTestHost(profile) {
                MemoryStoryPlayerScreen(story = story, onDismiss = {}, onOpenMediaInViewer = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "MemoryPlayer/${profile.name}")
    }

    @Test
    fun vaultSetupScreen_rendersCleanlyOnAllDevices() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultSetupScreen(onBackClick = {}, onSetupComplete = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultSetup/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun vaultUnlockDialog_setupAndPinUnlockModes_renderCleanly() {
        // First: configured PIN mode
        val salt = VaultCrypto.generateSalt()
        val hash = VaultCrypto.hashPin("1234", salt)
        context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit()
            .putString("vault_lock_type", "PIN")
            .putString("vault_pin_hash", hash)
            .putString("vault_salt", android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putBoolean("vault_disabled", false)
            .commit()

        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultUnlockDialog(onDismiss = {}, onUnlockSuccess = {}, onUnlockDecoy = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultUnlock/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 5)
    }

    @Test
    fun vaultAddMediaDialog_rendersCleanlyOnAllDevices() {
        val items = TestMediaFixtures.generateMixedLibrary(8)
        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultAddMediaDialog(
                    availableMedia = items,
                    onDismiss = {},
                    onConfirm = {},
                    onBrowseExternal = {}
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultAddMedia/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun vaultSecurityDialog_rendersCleanlyOnAllDevices() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultSecurityDialog(viewModel = null, onDismiss = {}, onVaultDeleted = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultSecurity/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun vaultAllFiveHelperDialogs_renderCleanlyOnAllDevices() {
        val prefs = context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)
        val mockVm = mockk<MainViewModel>(relaxed = true)
        var step by mutableIntStateOf(0)
        val labels = listOf("ChangeMasterPwd", "SetDecoy", "DeleteVault", "ExportPwd", "RestorePwd")

        composeRule.setContent {
            ProfiledTestHost(profile) {
                when (step) {
                    0 -> ChangeMasterPasswordDialog(show = true, onDismiss = {}, currentLockType = "PASSWORD", onLockTypeChanged = {})
                    1 -> SetDecoyCredentialDialog(show = true, onDismiss = {}, lockType = "PIN", prefs = prefs, hasDecoyPin = false, onHasDecoyPinChanged = {})
                    2 -> DeleteVaultConfirmationDialog(show = true, onDismiss = {}, context = context, viewModel = mockVm, onVaultDeleted = {})
                    3 -> ExportPasswordDialog(show = true, onDismiss = {}, onExportConfirmed = {})
                    4 -> RestorePasswordDialog(show = true, isProcessing = false, onDismiss = {}, onRestoreConfirmed = {})
                }
            }
        }
        for (i in labels.indices) {
            step = i
            RuthlessUiAssertions.pumpUi(composeRule)
            RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "${labels[i]}/${profile.name}")
        }
    }

    @Test
    fun appUpdateDialog_rendersCleanlyOnAllDevices() {
        val info = UpdateInfo(
            hasUpdate = true,
            latestVersion = "2.0.0",
            currentVersion = "1.1.147",
            releaseNotes = "• Faster timeline\n• Stronger encryption",
            apkDownloadUrl = "https://example.com/Imava.apk",
            apkSizeBytes = 24_000_000L
        )
        composeRule.setContent {
            ProfiledTestHost(profile) {
                AppUpdateDialog(updateInfo = info, onDismiss = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "AppUpdate/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
    }

    @Test
    fun secureShredderNoticeDialog_rendersCleanlyOnAllDevices() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SecureShredderNoticeDialog(context = context, onDismiss = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ShredderNotice/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
    }

    @Test
    fun imavaDropDialog_rendersCleanlyOnAllDevices() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                ImavaDropDialog(itemsToShare = listOf(TestMediaFixtures.photo(1L)), onDismissRequest = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ImavaDropDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 1)
    }

    @Test
    fun mediaInfoContent_rendersCleanlyOnAllDevices() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                MediaInfoContent(
                    item = TestMediaFixtures.photo(1L, tags = listOf("travel", "family")),
                    onUpdateDateTaken = {},
                    onUpdateTags = {}
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "MediaInfoContent/${profile.name}")
        assertTrue(RuthlessUiAssertions.collectAllVisibleTexts(composeRule).isNotEmpty())
    }

    @Test
    fun ocrScanBottomSheet_rendersCleanlyOnAllDevices() {
        val mockVm = mockk<MainViewModel>(relaxed = true)
        io.mockk.every { mockVm.ocrDownloadProgress } returns kotlinx.coroutines.flow.MutableStateFlow(0f)
        io.mockk.every { mockVm.isOcrModelReady(any()) } returns false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                OcrScanBottomSheet(item = TestMediaFixtures.photo(1L), viewModel = mockVm, onDismiss = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "OcrScanSheet/${profile.name}")
    }
}
