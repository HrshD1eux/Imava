package com.hrshd1eux.imava.ui

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.ui.timeline.TimelineFilterChips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimelineManageFiltersTagTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("gallery_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        composeRule.mainClock.autoAdvance = false
    }

    private fun pumpUntil(predicate: () -> Boolean, maxFrames: Int = 30) {
        repeat(maxFrames) {
            if (predicate()) return
            RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 32L, frames = 1)
        }
    }

    private fun clickChipInLazyRow(index: Int, label: String) {
        composeRule.onNode(hasScrollToNodeAction())
            .performSemanticsAction(SemanticsActions.ScrollToIndex) { it(index) }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 4)
        pumpUntil({ composeRule.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty() })
        composeRule.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 6)
    }

    @Test
    fun tappingTagThenAll_clearsCustomTagAndSelectsAll() {
        var selectedFilter = MediaFilterType.ALL
        var selectedTag: String? = null

        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                TimelineFilterChips(
                    selectedFilter = selectedFilter,
                    selectedCustomTag = selectedTag,
                    availableTags = listOf("trip"),
                    onFilterSelected = { selectedFilter = it },
                    onCustomTagSelected = { selectedTag = it }
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)

        clickChipInLazyRow(index = 7, label = "#trip")
        assertEquals("trip", selectedTag)

        clickChipInLazyRow(index = 0, label = context.getString(R.string.timeline_chip_all))
        assertEquals(null, selectedTag)
        assertEquals(MediaFilterType.ALL, selectedFilter)
    }

    @Test
    fun manageFilters_deleteCustomTag_promptsWithoutDeletingMedia_andInvokesGlobalDelete() {
        var deletedTag: String? = null

        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                TimelineFilterChips(
                    selectedFilter = MediaFilterType.ALL,
                    selectedCustomTag = "trip",
                    availableTags = listOf("trip"),
                    onFilterSelected = {},
                    onCustomTagSelected = {},
                    onDeleteTagGlobally = { deletedTag = it }
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)

        clickChipInLazyRow(index = 8, label = context.getString(R.string.timeline_manage_chip))
        val deleteCd = context.getString(R.string.timeline_delete_tag_cd)
        pumpUntil({
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasContentDescription(deleteCd)
            ).fetchSemanticsNodes().isNotEmpty()
        })
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "ManageFilters_Open")

        composeRule.onNodeWithContentDescription(deleteCd)
            .performSemanticsAction(SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 6)
        pumpUntil({
            composeRule.onAllNodes(
                hasText(context.getString(R.string.timeline_delete_tag_action)) and hasClickAction()
            ).fetchSemanticsNodes().isNotEmpty()
        })
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "DeleteTagConfirm")
        assertTrue(
            "Delete confirmation must clearly state media files will NOT be deleted!",
            RuthlessUiAssertions.collectAllVisibleTexts(composeRule).any { it.contains("NOT be deleted", ignoreCase = true) }
        )

        composeRule.onNode(
            hasText(context.getString(R.string.timeline_delete_tag_action)) and hasClickAction()
        ).performSemanticsAction(SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 4)
        assertEquals("trip", deletedTag)
    }

    @Test
    fun manageFilters_renameCustomTag_invokesGlobalRenameCallback() {
        var renamedPair: Pair<String, String>? = null

        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                TimelineFilterChips(
                    selectedFilter = MediaFilterType.ALL,
                    selectedCustomTag = null,
                    availableTags = listOf("trip"),
                    onFilterSelected = {},
                    onCustomTagSelected = {},
                    onRenameTagGlobally = { old, new -> renamedPair = old to new }
                )
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)

        clickChipInLazyRow(index = 8, label = context.getString(R.string.timeline_manage_chip))
        val editCd = context.getString(R.string.timeline_edit_tag_cd)
        pumpUntil({
            composeRule.onAllNodes(
                androidx.compose.ui.test.hasContentDescription(editCd)
            ).fetchSemanticsNodes().isNotEmpty()
        })

        composeRule.onNodeWithContentDescription(editCd)
            .performSemanticsAction(SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 6)
        composeRule.onNode(hasSetTextAction())
            .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("vacation")) }
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 4)
        composeRule.onNode(
            hasText(context.getString(R.string.action_save)) and hasClickAction()
        ).performSemanticsAction(SemanticsActions.OnClick)
        RuthlessUiAssertions.pumpUi(composeRule, advanceMs = 50L, frames = 4)

        assertEquals("trip" to "vacation", renamedPair)
    }
}
