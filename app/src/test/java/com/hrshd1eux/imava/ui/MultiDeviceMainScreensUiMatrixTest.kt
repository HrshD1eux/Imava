package com.hrshd1eux.imava.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.paging.PagingData
import com.hrshd1eux.imava.data.media.BucketInfo
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.TimelineItem
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.albums.AlbumsScreen
import com.hrshd1eux.imava.ui.search.AdvancedFilterState
import com.hrshd1eux.imava.ui.search.DuplicateFinderScreen
import com.hrshd1eux.imava.ui.search.SearchScreen
import com.hrshd1eux.imava.ui.selection.SelectionState
import com.hrshd1eux.imava.ui.settings.SettingsScreen
import com.hrshd1eux.imava.ui.storage.StorageDoctorScreen
import com.hrshd1eux.imava.ui.timeline.TimelineScreen
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Mounts ALL 6 heavyweight MainViewModel-backed screens (TimelineScreen, AlbumsScreen,
 * SearchScreen, DuplicateFinderScreen, SettingsScreen, StorageDoctorScreen) with populated
 * real media StateFlows, PagingData, BucketInfo, smart counts, and SelectionState across
 * compact phone, fontScale 1.5x, Pixel 6 Pro, landscape, foldable (>= 600dp), and tablet!
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [29])
class MultiDeviceMainScreensUiMatrixTest(private val profile: DeviceProfile) {

    @get:Rule
    val composeRule = createComposeRule()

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

    private fun buildPopulatedViewModel(): MainViewModel {
        val library = TestMediaFixtures.generateMixedLibrary(40)
        val buckets = listOf(
            BucketInfo(100L, "Camera", 24, path = "/storage/emulated/0/DCIM/Camera"),
            BucketInfo(200L, "Screenshots", 10, path = "/storage/emulated/0/Pictures/Screenshots"),
            BucketInfo(300L, "Travel", 6, path = "/storage/emulated/0/Pictures/Travel")
        )
        val pagingItems = listOf(TimelineItem.Header("Today")) + library.map { TimelineItem.Media(it) }
        val vm = mockk<MainViewModel>(relaxed = true)

        every { vm.mediaItems } returns MutableStateFlow(library)
        every { vm.visibleMediaItems } returns MutableStateFlow(library)
        every { vm.favorites } returns MutableStateFlow(library.filter { it.isFavorite })
        every { vm.trashed } returns MutableStateFlow(emptyList())
        every { vm.hidden } returns MutableStateFlow(emptyList())
        every { vm.buckets } returns MutableStateFlow(buckets)
        every { vm.visibleBuckets } returns MutableStateFlow(buckets)
        every { vm.videosCount } returns MutableStateFlow(library.count { it is MediaItem.Video })
        every { vm.smartAlbumCounts } returns MutableStateFlow(MainViewModel.SmartAlbumCounts(hugeVideos = 2, burstShots = 3, thisYear = 18, screenshots = 10, tagged = 8))
        every { vm.storageBreakdown } returns MutableStateFlow(
            MainViewModel.StorageStats(
                photosCount = 30,
                videosCount = 10,
                vaultCount = 0,
                trashCount = 0,
                photosBytes = 200_000_000L,
                videosBytes = 1_200_000_000L
            )
        )
        every { vm.throwbackMemories } returns MutableStateFlow(emptyList())
        every { vm.pagingDataFlow } returns MutableStateFlow(PagingData.from(pagingItems))
        every { vm.searchQuery } returns MutableStateFlow("")
        every { vm.searchResults } returns MutableStateFlow(library.take(10))
        every { vm.advancedFilterState } returns MutableStateFlow(AdvancedFilterState())
        every { vm.allDistinctTags } returns MutableStateFlow(listOf("travel", "family", "2025"))
        every { vm.currentCategoryNameFlow } returns MutableStateFlow(null)
        every { vm.currentCategoryName } returns null
        every { vm.isDecoyVaultFlow } returns MutableStateFlow(false)
        every { vm.isVaultUnlocked } returns MutableStateFlow(false)
        every { vm.vaultConfigVersion } returns MutableStateFlow(0)
        every { vm.selectedFilter } returns MutableStateFlow(MediaFilterType.ALL)
        every { vm.selectedCustomTag } returns MutableStateFlow(null)
        every { vm.gridColumnCount } returns 3
        every { vm.gridStyle } returns GridStyle.SQUARE
        every { vm.hasAppInitiallyLoaded } returns MutableStateFlow(true)
        every { vm.hasMediaLoaded } returns MutableStateFlow(true)
        every { vm.hasFavoritesLoaded } returns MutableStateFlow(true)
        every { vm.hasHiddenLoaded } returns MutableStateFlow(true)
        every { vm.hasTrashedLoaded } returns MutableStateFlow(true)
        every { vm.isLibraryScanning } returns MutableStateFlow(false)
        every { vm.isDeepScanning } returns MutableStateFlow(false)
        every { vm.isRunningMediaRecovery } returns MutableStateFlow(false)
        every { vm.lostMediaReport } returns MutableStateFlow(null)
        every { vm.lastDeepScanCount } returns MutableStateFlow(40)
        every { vm.lastDeepScanNewCount } returns MutableStateFlow(3)
        every { vm.lastDeepScanTimestamp } returns MutableStateFlow(1_735_689_600_000L)
        every { vm.isSmartFolderGatingState } returns MutableStateFlow(true)
        every { vm.isAutoBackupEnabled } returns MutableStateFlow(true)
        every { vm.isSecureShredEnabled } returns MutableStateFlow(false)
        every { vm.mergeSameNamedAlbums } returns MutableStateFlow(true)
        every { vm.albumLayoutMode } returns MutableStateFlow(MainViewModel.AlbumLayoutMode.GRID_2)
        every { vm.albumSortOrder } returns MutableStateFlow(MainViewModel.AlbumSortOrder.NAME_ASC)
        every { vm.excludedBucketIds } returns MutableStateFlow(emptySet())
        every { vm.pinnedBucketIds } returns MutableStateFlow(setOf("100"))
        every { vm.customAlbumCovers } returns MutableStateFlow(emptyMap())
        every { vm.autoScrubBucketIds } returns MutableStateFlow(emptySet())
        every { vm.pendingTimelineScrollMediaId } returns MutableStateFlow(null)
        every { vm.scrollToTopEvents } returns MutableSharedFlow()
        every { vm.selectionState } returns SelectionState()
        every { vm.appTheme } returns "system"
        coEvery { vm.getAllPhotosForDuplicateScan() } returns library.filterIsInstance<MediaItem.Photo>()
        return vm
    }

    @Test
    fun timelineScreen_rendersPopulatedGridAndChipsOnAllDevices() {
        val vm = buildPopulatedViewModel()
        composeRule.setContent {
            ProfiledTestHost(profile) {
                TimelineScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "TimelineScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun albumsScreen_rendersSmartAlbumsAndBucketsOnAllDevices() {
        val vm = buildPopulatedViewModel()
        composeRule.setContent {
            ProfiledTestHost(profile) {
                AlbumsScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "AlbumsScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 3)
    }

    @Test
    fun searchScreen_rendersSearchBarTagsAndResultsOnAllDevices() {
        val vm = buildPopulatedViewModel()
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SearchScreen(viewModel = vm)
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "SearchScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 2)
    }

    @Test
    fun duplicateFinderScreen_rendersCleanlyOnAllDevices() {
        val vm = buildPopulatedViewModel()
        composeRule.setContent {
            ProfiledTestHost(profile) {
                DuplicateFinderScreen(viewModel = vm, onBackClick = {})
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "DuplicateFinderScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 1)
    }

    @Test
    fun settingsScreen_rendersAllSectionsOnAllDevices() {
        val vm = buildPopulatedViewModel()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                SettingsScreen(viewModel = vm)
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.mainClock.advanceTimeByFrame()
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "SettingsScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 4)
    }

    @Test
    fun storageDoctorScreen_rendersBreakdownOnAllDevices() {
        val vm = buildPopulatedViewModel()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                StorageDoctorScreen(viewModel = vm, onDismiss = {}, onMediaClick = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.mainClock.advanceTimeByFrame()
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "StorageDoctorScreen/${profile.name}")
        assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 1)
    }
}
