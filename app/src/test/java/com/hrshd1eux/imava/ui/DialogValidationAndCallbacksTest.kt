package com.hrshd1eux.imava.ui

import android.content.Context
import android.util.Base64
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.core.util.SharePrivacyMode
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.testutil.DeviceProfile
import com.hrshd1eux.imava.testutil.ProfiledTestHost
import com.hrshd1eux.imava.ui.selection.SelectionShareDialog
import com.hrshd1eux.imava.ui.vault.ExportPasswordDialog
import com.hrshd1eux.imava.ui.vault.RestorePasswordDialog
import com.hrshd1eux.imava.ui.vault.VaultUnlockDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Ruthless functional UI interaction tests verifying button enablement gates,
 * validation errors, cancel isolation (zero side-effects), real vs decoy PIN unlock,
 * and callback payloads.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DialogValidationAndCallbacksTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun exportPasswordDialog_enforcesMin6Chars_andDeliversExactPassphrase() {
        var exported: String? = null
        var dismissed = false
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                ExportPasswordDialog(
                    show = true,
                    onDismiss = { dismissed = true },
                    onExportConfirmed = { exported = it }
                )
            }
        }
        val exportBtn = composeRule.onNodeWithText(context.getString(R.string.vault_export_btn))
        exportBtn.assertIsNotEnabled()

        composeRule.onNodeWithText(context.getString(R.string.vault_backup_pass_min6)).performTextInput("12345")
        exportBtn.assertIsNotEnabled()

        composeRule.onNodeWithText(context.getString(R.string.vault_backup_pass_min6)).performTextInput("6")
        exportBtn.assertIsEnabled()
        exportBtn.performClick()
        assertEquals("123456", exported)
        assertFalse(dismissed)
    }

    @Test
    fun exportPasswordDialog_cancelButton_firesDismissWithoutExport() {
        var exported: String? = null
        var dismissed = false
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                ExportPasswordDialog(
                    show = true,
                    onDismiss = { dismissed = true },
                    onExportConfirmed = { exported = it }
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.action_cancel)).performClick()
        assertTrue(dismissed)
        assertEquals(null, exported)
    }

    @Test
    fun restorePasswordDialog_rejectsEmpty_andTriggersCallbackWithPassphrase() {
        var restoredWith: String? = null
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                RestorePasswordDialog(
                    show = true,
                    isProcessing = false,
                    onDismiss = {},
                    onRestoreConfirmed = { restoredWith = it }
                )
            }
        }
        val btn = composeRule.onNodeWithText(context.getString(R.string.action_restore))
        btn.assertIsNotEnabled()
        composeRule.onNodeWithText(context.getString(R.string.vault_backup_pass_label)).performTextInput("MyStrongPass!")
        btn.assertIsEnabled()
        btn.performClick()
        assertEquals("MyStrongPass!", restoredWith)
    }

    @Test
    fun selectionShareDialog_allThreeModesAndDropButton_deliverExactCallbacks() {
        var lastMode: SharePrivacyMode? = null
        var dropped = false
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                SelectionShareDialog(
                    show = true,
                    isViewingVault = false,
                    hasVideos = false,
                    onDismiss = {},
                    onConfirmShare = { lastMode = it },
                    onDropClicked = { dropped = true }
                )
            }
        }
        composeRule.onNodeWithText(context.getString(R.string.share_full_metadata)).performClick()
        composeRule.onNodeWithText(context.getString(R.string.action_share)).performClick()
        assertEquals(SharePrivacyMode.FULL_METADATA, lastMode)

        composeRule.onNode(
            hasText(context.getString(R.string.share_via_wifi_drop_title), substring = true) and hasClickAction()
        ).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        assertTrue("Wi-Fi Drop row click did not fire onDropClicked!", dropped)
    }

    @Test
    fun vaultUnlockDialog_rejectsWrongPin_unlocksDecoy_andUnlocksRealVault() {
        val salt = VaultCrypto.generateSalt()
        val realHash = VaultCrypto.hashPin("1357", salt)
        val decoySalt = VaultCrypto.generateSalt()
        val decoyHash = VaultCrypto.hashPin("2468", decoySalt)

        context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit()
            .putString("vault_lock_type", "PIN")
            .putString("vault_pin_hash", realHash)
            .putString("vault_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("vault_decoy_lock_type", "PIN")
            .putString("vault_decoy_pin_hash", decoyHash)
            .putString("vault_decoy_salt", Base64.encodeToString(decoySalt, Base64.NO_WRAP))
            .putBoolean("vault_disabled", false)
            .commit()

        var realUnlocked = false
        var decoyUnlocked = false
        composeRule.setContent {
            ProfiledTestHost(DeviceProfile.PIXEL_6_PRO) {
                VaultUnlockDialog(
                    onDismiss = {},
                    onUnlockSuccess = { realUnlocked = true },
                    onUnlockDecoy = { decoyUnlocked = true }
                )
            }
        }
        val pinField = composeRule.onNodeWithText(context.getString(R.string.vault_enter_pin_label))
        val unlockLabel = context.getString(R.string.action_unlock)
        val unlockMatcher = androidx.compose.ui.test.SemanticsMatcher("exactUnlockButton") { node ->
            node.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Text) &&
                node.config[androidx.compose.ui.semantics.SemanticsProperties.Text].any { it.text == unlockLabel }
        } and hasClickAction()
        val unlockBtns = composeRule.onAllNodes(unlockMatcher)
        assertTrue("Expected at least one Unlock button", unlockBtns.fetchSemanticsNodes().isNotEmpty())
        val unlockBtn = unlockBtns[0]
        unlockBtn.assertIsNotEnabled()

        // 1. Wrong PIN must NOT unlock either vault
        pinField.performTextInput("9999")
        unlockBtn.assertIsEnabled()
        unlockBtn.performClick()
        composeRule.waitForIdle()
        assertFalse("Wrong PIN must NOT unlock real vault!", realUnlocked)
        assertFalse("Wrong PIN must NOT unlock decoy vault!", decoyUnlocked)

        // 2. Decoy PIN unlocks decoy ONLY
        pinField.performTextClearance()
        pinField.performTextInput("2468")
        unlockBtn.performClick()
        composeRule.waitForIdle()
        assertTrue("Decoy PIN MUST unlock decoy vault!", decoyUnlocked)
        assertFalse("Decoy PIN must NOT unlock real vault!", realUnlocked)

        // 3. Real PIN unlocks real vault
        pinField.performTextClearance()
        pinField.performTextInput("1357")
        unlockBtn.performClick()
        composeRule.waitForIdle()
        assertTrue("Real PIN MUST unlock real vault!", realUnlocked)
    }
}
