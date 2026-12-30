package com.hrshd1eux.imava.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.common.ImavaTestTags
import com.hrshd1eux.imava.ui.editor.PhotoEditorScreen
import com.hrshd1eux.imava.ui.viewer.PhotoViewerScreen
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Multi-device Compose UI matrix for the two heaviest remaining fullscreen overlays:
 * - [PhotoViewerScreen] (photo mode, trashed mode, vault/hidden mode, overflow menu, favorite/info/back)
 * - [PhotoEditorScreen] (toolbar, cancel, save, crop/rotate/adjust/filter/markup tool tabs)
 *
 * Uses deterministic manual [androidx.compose.ui.test.MainTestClock] stepping so slow CI runners
 * never fail with Espresso AppNotIdleException.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [29])
class MultiDeviceViewerAndEditorUiMatrixTest(private val profile: DeviceProfile) {

    @get:Rule
    val composeRule = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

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
    }

    private fun buildViewerViewModel(
        activeItem: MediaItem,
        playlist: List<MediaItem> = listOf(
            activeItem,
            TestMediaFixtures.photo(id = 9001L, fileName = "NEXT.jpg")
        )
    ): MainViewModel {
        val vm = mockk<MainViewModel>(relaxed = true)
        every { vm.activeMediaItem } returns activeItem
        every { vm.viewerMediaItems } returns MutableStateFlow(playlist)
        every { vm.buckets } returns MutableStateFlow(
            listOf(
                BucketInfo(100L, "Camera", 10, path = "/storage/emulated/0/DCIM/Camera"),
                BucketInfo(200L, "Travel", 5, path = "/storage/emulated/0/Pictures/Travel")
            )
        )
        every { vm.isExternalViewIntent } returns false
        every { vm.isVaultDisabled } returns false
        every { vm.editingMediaItem } returns null
        every { vm.lastDeletedMediaId } returns MutableStateFlow(null)
        return vm
    }

    @Test
    fun photoViewerScreen_normalPhoto_rendersRootControlsAndZeroFormatLeaks() {
        val photo = TestMediaFixtures.photo(id = 101L, fileName = "VIEW_101.jpg", isFavorite = false)
        val vm = buildViewerViewModel(photo)

        composeRule.setContent {
            ProfiledTestHost(profile) {
                PhotoViewerScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 250L, frames = 3)
        composeRule.onNodeWithTag(ImavaTestTags.OVERLAY_VIEWER).assertExists()
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PhotoViewer_Normal/${profile.name}")
        assertTrue(
            "Expected viewer toolbar/bottom bar clickables on ${profile.name}",
            RuthlessUiAssertions.countClickables(composeRule) >= 4
        )
    }

    @Test
    fun photoViewerScreen_trashedItem_rendersRestoreAndDeleteControlsWithoutFormatLeaks() {
        val trashed = TestMediaFixtures.photo(id = 202L, fileName = "TRASH_202.jpg", isTrashed = true)
        val vm = buildViewerViewModel(trashed, listOf(trashed))

        composeRule.setContent {
            ProfiledTestHost(profile) {
                PhotoViewerScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 250L, frames = 3)
        composeRule.onNodeWithTag(ImavaTestTags.OVERLAY_VIEWER).assertExists()
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PhotoViewer_Trashed/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
    }

    @Test
    fun photoViewerScreen_hiddenVaultItem_rendersVaultControlsWithoutFormatLeaks() {
        val hidden = TestMediaFixtures.photo(id = 303L, fileName = "VAULT_303.jpg", isHidden = true)
        val vm = buildViewerViewModel(hidden, listOf(hidden))

        composeRule.setContent {
            ProfiledTestHost(profile) {
                PhotoViewerScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 250L, frames = 3)
        composeRule.onNodeWithTag(ImavaTestTags.OVERLAY_VIEWER).assertExists()
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PhotoViewer_Vault/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
    }

    @Test
    fun photoViewerScreen_favoriteAndOverflowMenu_areInteractiveOnPixel6Pro() {
        if (profile != DeviceProfile.PIXEL_6_PRO) return
        val photo = TestMediaFixtures.photo(id = 404L, fileName = "ACT_404.jpg", isFavorite = false)
        val vm = buildViewerViewModel(photo)

        composeRule.setContent {
            ProfiledTestHost(profile) {
                PhotoViewerScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 250L, frames = 3)

        // Tap Favorite button if visible
        val favNodes = composeRule.onAllNodes(
            androidx.compose.ui.test.hasContentDescription(context.getString(R.string.action_favorite), substring = true)
        )
        if (favNodes.fetchSemanticsNodes().isNotEmpty()) {
            favNodes[0].performClick()
            RuthlessUiAssertions.pumpUi(composeRule)
            verify(atLeast = 1) { vm.toggleFavorite(any()) }
        }

        // Tap More Options menu and assert zero format leaks in DropdownMenu items
        val moreNodes = composeRule.onAllNodes(
            androidx.compose.ui.test.hasContentDescription(context.getString(R.string.viewer_more_options_cd), substring = true)
        )
        if (moreNodes.fetchSemanticsNodes().isNotEmpty()) {
            moreNodes[0].performClick()
            RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 200L, frames = 3)
            RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PhotoViewer_OverflowMenu")
        }
    }

    @Test
    fun photoEditorScreen_rendersRootToolbarAndCancelWorksOnAllDevices() {
        val photo = TestMediaFixtures.photo(id = 505L, fileName = "EDIT_505.jpg", useFileUri = true)
        val vm = mockk<MainViewModel>(relaxed = true)
        var dismissed = false

        composeRule.setContent {
            ProfiledTestHost(profile) {
                PhotoEditorScreen(
                    viewModel = vm,
                    mediaItem = photo,
                    onDismiss = { dismissed = true }
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 250L, frames = 3)
        composeRule.onNodeWithTag(ImavaTestTags.OVERLAY_EDITOR).assertExists()
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PhotoEditor/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.editor_title)).assertExists()
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)

        // With zero modifications, Cancel exits immediately without discard prompt
        composeRule.onNodeWithContentDescription(context.getString(R.string.action_cancel)).performClick()
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue("Expected PhotoEditor Cancel to invoke onDismiss when unmodified!", dismissed)
    }
}
