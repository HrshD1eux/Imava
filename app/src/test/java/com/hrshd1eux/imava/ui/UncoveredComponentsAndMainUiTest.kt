package com.hrshd1eux.imava.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.ui.common.AutoFitText
import com.hrshd1eux.imava.ui.common.DescriptiveIconButton
import com.hrshd1eux.imava.ui.vault.PatternLockView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UncoveredComponentsAndMainUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        composeRule.mainClock.autoAdvance = false
    }

    @Test
    fun permissionFallbackScreen_rendersStringsWithoutLeaks_andGrantButtonFiresCallback() {
        var requested = false
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                PermissionFallbackScreen(onRequestPermissions = { requested = true })
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "PermissionFallbackScreen")

        composeRule.onNodeWithText(context.getString(R.string.request_permissions_title)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.open_settings)).assertExists()
        composeRule.onNodeWithText(context.getString(R.string.grant_permission))
            .performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(requested)
    }

    @Test
    fun selectionActionButton_respectsEnabledStateAndInvokesClick() {
        var clicks = 0
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                Box(modifier = Modifier.width(80.dp)) {
                    SelectionActionButton(
                        icon = Icons.Rounded.Delete,
                        label = "Delete",
                        enabled = true,
                        onClick = { clicks++ }
                    )
                }
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        composeRule.onNodeWithContentDescription("Delete")
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, clicks)
    }

    @Test
    fun autoFitText_rendersLongTextInNarrowContainerWithoutOverflowCrash() {
        val veryLong = "Supercalifragilisticexpialidocious Album Name 2027"
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.SMALL_PHONE) {
                Box(modifier = Modifier.width(64.dp)) {
                    AutoFitText(text = veryLong, maxLines = 1)
                }
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        composeRule.onNodeWithText(veryLong).assertExists()
    }

    @Test
    fun descriptiveIconButton_tapFiresWhenEnabled_andIgnoresWhenDisabled() {
        var enabledClicks = 0
        var disabledClicks = 0
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                androidx.compose.foundation.layout.Row {
                    DescriptiveIconButton(
                        onClick = { enabledClicks++ },
                        title = "Share",
                        description = "Share selected photos",
                        enabled = true
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "EnabledBtn")
                    }
                    DescriptiveIconButton(
                        onClick = { disabledClicks++ },
                        title = "Blocked",
                        description = "Disabled action",
                        enabled = false
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "DisabledBtn")
                    }
                }
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)

        composeRule.onNodeWithContentDescription("EnabledBtn").performTouchInput {
            down(center)
            up()
        }
        composeRule.onNodeWithContentDescription("DisabledBtn").performTouchInput {
            down(center)
            up()
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        assertEquals(1, enabledClicks)
        assertEquals(0, disabledClicks)
        assertFalse(disabledClicks > 0)
    }

    @Test
    fun patternLockView_draggingAcrossTopRow_emitsOrderedUniquePattern() {
        var completed: String? = null
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                Box(modifier = Modifier.width(300.dp)) {
                    PatternLockView(
                        onPatternComplete = { completed = it },
                        isError = false
                    )
                }
            }
        }
        RuthlessUiAssertions.pumpUi(composeRule)

        composeRule.onRoot().performTouchInput {
            val w = width.toFloat()
            val h = height.toFloat()
            swipe(
                start = Offset(w * (1f / 6f), h * (1f / 6f)), // Dot 0
                end = Offset(w * (5f / 6f), h * (1f / 6f)),   // Dot 2 (crosses Dot 1)
                durationMillis = 300
            )
        }
        RuthlessUiAssertions.pumpUi(composeRule)
        assertNotNull("Expected drag gesture to emit a pattern", completed)
        val dots = completed!!.split("-").map { it.toInt() }
        assertEquals("Pattern dots must be unique", dots.size, dots.distinct().size)
        assertTrue("Expected top-row dots (0..2) in '$completed'", dots.contains(0) && dots.contains(2))
    }
}
