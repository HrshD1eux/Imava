package com.hrshd1eux.imava.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.testutil.RuthlessUiAssertions
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import com.hrshd1eux.imava.ui.common.AppLockScreen
import com.hrshd1eux.imava.ui.common.BatchRenameDialog
import com.hrshd1eux.imava.ui.selection.SelectionShareDialog
import com.hrshd1eux.imava.ui.settings.AboutLegalScreen
import com.hrshd1eux.imava.ui.settings.PermissionsTransparencyScreen
import com.hrshd1eux.imava.ui.vault.VaultSetupScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Torture sweep across 8 languages (incl. German long compounds, French %/apostrophes,
 * Russian Cyrillic, Hindi/Bengali/Tamil Indic scripts) x Light/Dark themes on key
 * screens and dialogs. Catches crashes, blank nodes, and broken % format strings.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class LocaleAndThemeTortureUiTest(
    private val localeTag: String,
    private val isDark: Boolean
) {
    @get:Rule
    val composeRule = createComposeRule()

    private val profile get() = DeviceProfile(
        name = "${localeTag}_${if (isDark) "dark" else "light"}",
        widthDp = 360,
        heightDp = 800,
        densityDpi = 480,
        fontScale = if (localeTag == "de" || localeTag == "ta") 1.25f else 1.0f,
        isDark = isDark,
        localeTag = localeTag
    )

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_dark={1}")
        fun matrix(): List<Array<Any>> = DeviceProfile.TORTURE_LOCALES.flatMap { loc ->
            listOf(arrayOf<Any>(loc, false), arrayOf<Any>(loc, true))
        }
    }

    @Test
    fun coreScreensAndDialogs_surviveAllLocalesAndThemesWithZeroFormatLeaks() {
        var step by mutableIntStateOf(0)
        val labels = listOf("AboutLegal", "Permissions", "AppLock", "VaultSetup", "ShareDialog", "BatchRename")

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ProfiledTestHost(profile) {
                when (step) {
                    0 -> AboutLegalScreen(onBackClick = {}, onOpenPermissions = {}, onOpenLicenses = {})
                    1 -> PermissionsTransparencyScreen(onBackClick = {})
                    2 -> AppLockScreen(onUnlockClick = {})
                    3 -> VaultSetupScreen(onBackClick = {}, onSetupComplete = {})
                    4 -> SelectionShareDialog(
                        show = true,
                        isViewingVault = false,
                        hasVideos = true,
                        onDismiss = {},
                        onConfirmShare = {},
                        onDropClicked = {}
                    )
                    5 -> BatchRenameDialog(
                        selectedItems = listOf(TestMediaFixtures.photo(1L), TestMediaFixtures.photo(2L)),
                        onDismiss = {},
                        onConfirmRename = {}
                    )
                }
            }
        }

        for (i in labels.indices) {
            step = i
            composeRule.mainClock.advanceTimeBy(150L)
            composeRule.mainClock.advanceTimeByFrame()
            RuthlessUiAssertions.assertNoRawFormatLeaks(composeRule, "${labels[i]}/${profile.name}")
            if (i == 0) {
                assertTrue(RuthlessUiAssertions.countClickables(composeRule) >= 4)
            }
        }
    }
}
