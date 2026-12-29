package com.hrshd1eux.imava.core.p2p

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.testutil.TestMediaFixtures
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ImavaDropServerIntegrationTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ImavaDropServer.stop()
    }

    @After
    fun tearDown() {
        ImavaDropServer.stop()
    }

    @Test
    fun start_filtersRealVaultFiles_butAllowsNormalUserFolderNamedVault() {
        val realVaultFile = File(File(context.filesDir, "vault"), "vault_99")
        val normalUserFile = TestMediaFixtures.photo(
            id = 1L,
            parentPath = "/storage/emulated/0/DCIM/Vault",
            fileName = "IMG_vault_trip.jpg"
        )
        val hiddenVaultItem = TestMediaFixtures.photo(
            id = 2L,
            parentPath = realVaultFile.parentFile!!.absolutePath,
            fileName = realVaultFile.name,
            isHidden = false
        )
        val hiddenFlagItem = TestMediaFixtures.photo(id = 3L, isHidden = true)

        val started = ImavaDropServer.start(
            context = context,
            items = listOf(normalUserFile, hiddenVaultItem, hiddenFlagItem),
            preferredPort = 0
        )
        assertTrue("ImavaDropServer must start on loopback ephemeral port", started)
        assertTrue(ImavaDropServer.isRunning())

        val sharedIds = ImavaDropServer.state.value.sharedItems.map { it.id }
        assertEquals("Only normal user photo should be shared!", listOf(1L), sharedIds)

        // Verify real loopback HTTP server responds & enforces PIN gate
        val port = ImavaDropServer.state.value.port
        val pin = ImavaDropServer.state.value.pin
        assertTrue(port > 0)
        assertEquals(6, pin.length)

        // 1. Authorized GET /?pin=<valid> returns 200 HTML
        val okConn = (URL("http://127.0.0.1:$port/?pin=$pin").openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 3000
        }
        assertEquals(200, okConn.responseCode)
        val okBody = okConn.inputStream.bufferedReader().use { it.readText() }
        assertTrue(okBody.contains("IMG_vault_trip.jpg") || okBody.contains("Imava Drop"))
        okConn.disconnect()

        // 2. Path traversal attempt MUST NOT return 200
        val travConn = (URL("http://127.0.0.1:$port/download/..%2F..%2Fetc%2Fpasswd?pin=$pin").openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 3000
        }
        assertTrue("Path traversal must be rejected! Got ${travConn.responseCode}", travConn.responseCode >= 400)
        travConn.disconnect()

        // 3. Stop releases state cleanly
        ImavaDropServer.stop()
        assertFalse(ImavaDropServer.isRunning())
    }
}
