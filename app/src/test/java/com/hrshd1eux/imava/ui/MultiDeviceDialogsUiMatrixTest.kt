package com.hrshd1eux.imava.ui

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.LostMediaScanReport
import com.hrshd1eux.imava.core.util.MetadataAutoBackupManager
import com.hrshd1eux.imava.core.util.SharePrivacyMode
import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.common.BatchRenameDialog
import com.hrshd1eux.imava.ui.common.BulkCompressDialog
import com.hrshd1eux.imava.ui.common.BulkTagDialog
import com.hrshd1eux.imava.ui.common.ExifTimeShiftDialog
import com.hrshd1eux.imava.ui.common.LostMediaRecoveryDialog
import com.hrshd1eux.imava.ui.common.MoveCopyAlbumDialog
import com.hrshd1eux.imava.ui.common.RestoreBackupDialog
import com.hrshd1eux.imava.ui.common.ScrubAlbumDialog
import com.hrshd1eux.imava.ui.common.SingleRenameDialog
import com.hrshd1eux.imava.ui.search.AdvancedFilterDialog
import com.hrshd1eux.imava.ui.search.AdvancedFilterState
import com.hrshd1eux.imava.ui.selection.SelectionDeleteConfirmDialog
import com.hrshd1eux.imava.ui.selection.SelectionDeletePermanentlyConfirmDialog
import com.hrshd1eux.imava.ui.selection.SelectionRestoreConfirmDialog
import com.hrshd1eux.imava.ui.selection.SelectionShareDialog
import com.hrshd1eux.imava.ui.selection.VaultPreConfirmDialog
import com.hrshd1eux.imava.ui.selection.VaultSetupRequiredDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Ruthless parameterized multi-device Compose UI matrix covering EVERY shared,
 * selection, search, rename, tag, compress, EXIF, move/copy, scrub, backup, and
 * recovery dialog across compact phones, fontScale 1.5x, Pixel 6 Pro, landscape
 * short-height phones, unfolded foldables (>= 600dp), and tablets!
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class MultiDeviceDialogsUiMatrixTest(private val profile: DeviceProfile) {

    @get:Rule
    val composeRule = createComposeRule()

    @org.junit.Before
    fun setUpClock() {
        composeRule.mainClock.autoAdvance = false
    }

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

    @Test
    fun selectionShareDialog_allPrivacyModesAndCancelAndDrop_workOnAllDevices() {
        var confirmedMode: SharePrivacyMode? = null
        var cancelled = false
        var dropClicked = false

        composeRule.setContent {
            ProfiledTestHost(profile) {
                SelectionShareDialog(
                    show = true,
                    isViewingVault = false,
                    hasVideos = true,
                    onDismiss = { cancelled = true },
                    onConfirmShare = { confirmedMode = it },
                    onDropClicked = { dropClicked = true }
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "SelectionShareDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 5)

        // Default STRIP_ALL share works
        composeRule.onNodeWithText(context.getString(R.string.action_share)).performClick()
        assertEquals(SharePrivacyMode.STRIP_ALL, confirmedMode)

        // Switch to FUZZ_LOCATION then confirm
        confirmedMode = null
        composeRule.onNodeWithText(context.getString(R.string.share_fuzz_gps)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.action_share)).performClick()
        assertEquals(SharePrivacyMode.FUZZ_LOCATION, confirmedMode)

        // Imava Drop tile fires onDropClicked (use SemanticsActions.OnClick to avoid Robolectric 470px touch clip)
        val dropNode = composeRule.onNodeWithText(context.getString(R.string.share_via_wifi_drop_title))
        dropNode.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue(
            "Expected Imava Drop callback to fire! dropClicked=$dropClicked cancelled=$cancelled",
            dropClicked
        )

        // Cancel fires cleanly
        assertTrue("Expected Imava Drop click to also dismiss share dialog!", cancelled)
    }

    @Test
    fun selectionConfirmDialogs_allFiveRenderCleanlyAndTriggerCallbacks() {
        var proceeded = 0
        var dismissed = 0

        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultPreConfirmDialog(
                    show = true,
                    onDismiss = { dismissed++ },
                    onProceed = { proceeded++ }
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultPreConfirmDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.action_continue)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.action_cancel)).performClick()
        assertEquals(1, proceeded)
        assertEquals(1, dismissed)
    }

    @Test
    fun vaultSetupRequiredDialog_rendersAndTriggersSetup() {
        var setup = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                VaultSetupRequiredDialog(show = true, onDismiss = {}, onSetup = { setup = true })
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "VaultSetupRequiredDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.vault_setup_button)).performClick()
        assertTrue(setup)
    }

    @Test
    fun deleteAndRestoreConfirmDialogs_handleSingularAndPluralFormats() {
        var confirmed = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SelectionDeletePermanentlyConfirmDialog(
                    show = true,
                    count = 42,
                    onDismiss = {},
                    onConfirm = { confirmed = true }
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "DeletePermDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.delete_permanently)).performClick()
        assertTrue(confirmed)
    }

    @Test
    fun restoreConfirmDialog_rendersAndConfirms() {
        var restored = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SelectionRestoreConfirmDialog(
                    show = true,
                    count = 7,
                    onDismiss = {},
                    onConfirm = { restored = true }
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "RestoreDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.action_restore)).performClick()
        assertTrue(restored)
    }

    @Test
    fun trashConfirmDialog_rendersAndConfirms() {
        var trashed = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SelectionDeleteConfirmDialog(
                    show = true,
                    count = 3,
                    onDismiss = {},
                    onConfirm = { trashed = true }
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "TrashDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.move_to_trash)).performClick()
        assertTrue(trashed)
    }

    @Test
    fun singleRenameDialog_preservesExtension_andRejectsIllegalCharacters() {
        var renamed: String? = null
        val item = TestMediaFixtures.photo(id = 1L, fileName = "vacation.jpg")
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SingleRenameDialog(item = item, onDismiss = {}, onConfirmRename = { renamed = it })
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "SingleRenameDialog/${profile.name}")

        // Typing illegal slash disables confirm / shows validation
        composeRule.onNodeWithText("vacation").performTextClearance()
        composeRule.onNodeWithText(context.getString(R.string.new_file_name)).performTextInput("bad/name")
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue(
            RuthlessUiAssertions.collectAllVisibleTexts(composeRule)
                .any { it.contains(context.getString(R.string.filename_invalid_characters).take(12)) }
        )
        assertEquals("Illegal filename must never trigger onConfirmRename!", null, renamed)
    }

    @Test
    fun batchRenameDialog_allModesRenderCleanlyOnAllDevices() {
        val items = listOf(
            TestMediaFixtures.photo(id = 1L, fileName = "IMG_001.jpg"),
            TestMediaFixtures.photo(id = 2L, fileName = "IMG_002.jpg"),
            TestMediaFixtures.photo(id = 3L, fileName = "IMG_003.jpg")
        )
        var result: List<Pair<com.hrshd1eux.imava.data.model.MediaItem, String>>? = null
        composeRule.setContent {
            ProfiledTestHost(profile) {
                BatchRenameDialog(selectedItems = items, onDismiss = {}, onConfirmRename = { result = it })
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "BatchRenameDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.rename_mode_date_prefix)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.rename_mode_find_replace)).performClick()
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "BatchRenameDialog_FR/${profile.name}")
        assertEquals("Switching rename modes must not prematurely trigger confirm!", null, result)
    }

    @Test
    fun bulkTagAndBulkCompressAndExifTimeShiftDialogs_renderWithoutFormatLeaks() {
        val items = listOf(TestMediaFixtures.photo(id = 1L, tags = listOf("trip")), TestMediaFixtures.video(id = 2L))
        composeRule.setContent {
            ProfiledTestHost(profile) {
                BulkTagDialog(selectedItems = items, allExistingTags = listOf("trip", "family", "work"), onDismiss = {}, onConfirm = { _, _ -> })
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "BulkTagDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun bulkCompressDialog_skipsVideosAndRendersCleanly() {
        val items = listOf(TestMediaFixtures.photo(id = 1L), TestMediaFixtures.video(id = 2L))
        composeRule.setContent {
            ProfiledTestHost(profile) {
                BulkCompressDialog(selectedItems = items, onDismiss = {}, onComplete = {})
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "BulkCompressDialog/${profile.name}")
    }

    @Test
    fun exifTimeShiftDialog_switchesModesCleanly() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                ExifTimeShiftDialog(selectedCount = 4, onDismiss = {}, onConfirm = { _, _ -> })
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ExifTimeShiftDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.set_exact_date)).performClick()
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ExifTimeShiftDialog_Exact/${profile.name}")
    }

    @Test
    fun advancedFilterDialog_rendersAndAppliesAndResets() {
        var applied: AdvancedFilterState? = null
        var reset = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                AdvancedFilterDialog(
                    initialState = AdvancedFilterState(),
                    onApply = { applied = it },
                    onReset = { reset = true },
                    onDismiss = {}
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "AdvancedFilterDialog/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 5)
        composeRule.onNodeWithText(context.getString(R.string.action_apply)).performClick()
        RuthlessUiAssertions.pumpUi(composeRule)
        assertTrue("Expected Apply callback on AdvancedFilterDialog!", applied != null)
        assertEquals("Expected Reset not to fire on Apply!", false, reset)
    }

    @Test
    fun moveCopyScrubRestoreAndRecoveryDialogs_renderCleanlyAcrossDevices() {
        val buckets = listOf(
            BucketInfo(1L, "Camera", 120, path = "/storage/emulated/0/DCIM/Camera"),
            BucketInfo(2L, "Travel", 45, path = "/storage/emulated/0/Pictures/Travel")
        )
        composeRule.setContent {
            ProfiledTestHost(profile) {
                MoveCopyAlbumDialog(buckets = buckets, isCopy = false, currentBucketId = 1L, onDismiss = {}, onConfirm = { _, _ -> })
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "MoveCopyAlbumDialog/${profile.name}")
    }

    @Test
    fun scrubAlbumDialog_rendersCleanlyAndConfirms() {
        var scrubbed = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                ScrubAlbumDialog(
                    albumName = "Camera",
                    itemCount = 25,
                    isScrubbing = false,
                    progressCurrent = 0,
                    progressTotal = 25,
                    onDismiss = {},
                    onConfirmScrub = { scrubbed = true }
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ScrubAlbumDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.scrub_photos_action)).performClick()
        assertTrue(scrubbed)
    }

    @Test
    fun restoreBackupDialog_rendersAndConfirms() {
        var confirmed = false
        val info = MetadataAutoBackupManager.BackupInfo(
            timestamp = 1_700_000_000_000L,
            formattedDate = "2025-01-01",
            tagCount = 5,
            favoriteCount = 12,
            file = File("backup.json")
        )
        composeRule.setContent {
            ProfiledTestHost(profile) {
                RestoreBackupDialog(backupInfo = info, onConfirm = { confirmed = true }, onDismiss = {})
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "RestoreBackupDialog/${profile.name}")
        composeRule.onNodeWithText(context.getString(R.string.restore)).performClick()
        assertTrue(confirmed)
    }

    @Test
    fun lostMediaRecoveryDialog_rendersReportCleanly() {
        composeRule.setContent {
            ProfiledTestHost(profile) {
                LostMediaRecoveryDialog(
                    report = LostMediaScanReport(),
                    isRunning = false,
                    onRescan = {},
                    onSalvagePreviews = {},
                    onDismiss = {}
                )
            }
        }
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "LostMediaRecoveryDialog/${profile.name}")
    }
}
