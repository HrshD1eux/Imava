package com.hrshd1eux.imava.ui.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultStateHolderTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun unlockDecoyLock_transitionsStateAndClearsVaultCache() = runTest {
        val holder = VaultStateHolder()
        val cacheDir = File(context.cacheDir, "vault_cache").apply { mkdirs() }
        val leakedFile = File(cacheDir, "decrypted_1.jpg").apply { writeText("secret") }

        holder.isVaultUnlocked.test {
            assertFalse(awaitItem())

            holder.unlockVault()
            assertTrue(awaitItem())
            assertFalse(holder.isDecoyVault)

            // Unlocking decoy clears previous real vault cache!
            holder.unlockDecoyVault(context)
            assertTrue(holder.isDecoyVault)
            assertFalse("Decoy unlock MUST wipe real vault cache!", leakedFile.exists())

            holder.lockVault(context)
            assertFalse(awaitItem())
            assertFalse(holder.isDecoyVault)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun autoLockTimeout_locksAfterElapsed_andRespectsBypassGraceAndNeverTimeout() {
        val prefs = context.getSharedPreferences("vault_prefs", Context.MODE_PRIVATE)
        val holder = VaultStateHolder()

        // Immediate lock (timeout = 0ms)
        prefs.edit().putLong("vault_autolock_timeout", 0L).commit()
        holder.unlockVault()
        holder.onAppBackgrounded()
        holder.onAppForegrounded(context, bypassGrace = true)
        assertTrue("bypassGrace must keep vault unlocked!", holder.isVaultUnlocked.value)

        holder.onAppBackgrounded()
        holder.onAppForegrounded(context, bypassGrace = false)
        assertFalse("0ms timeout must auto-lock on foreground!", holder.isVaultUnlocked.value)

        // Never auto-lock (timeout = -1L)
        prefs.edit().putLong("vault_autolock_timeout", -1L).commit()
        holder.unlockVault()
        holder.onAppBackgrounded()
        holder.onAppForegrounded(context, bypassGrace = false)
        assertTrue("-1ms timeout must NOT auto-lock!", holder.isVaultUnlocked.value)

        // Long timeout (60s) stays unlocked immediately
        prefs.edit().putLong("vault_autolock_timeout", 60_000L).commit()
        holder.onAppBackgrounded()
        holder.onAppForegrounded(context, bypassGrace = false)
        assertTrue("60s timeout must stay unlocked on instant foreground!", holder.isVaultUnlocked.value)
    }
}
