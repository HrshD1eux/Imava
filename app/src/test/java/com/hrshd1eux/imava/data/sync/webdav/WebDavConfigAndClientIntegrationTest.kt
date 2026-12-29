package com.hrshd1eux.imava.data.sync.webdav

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.data.database.GalleryDatabase
import com.hrshd1eux.imava.data.model.MediaItem
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebDavConfigAndClientIntegrationTest {

    private lateinit var context: Context
    private lateinit var server: MockWebServer
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        VaultCrypto.testSecretKey = kg.generateKey()
        context.getSharedPreferences("webdav_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        server = MockWebServer()
        server.start()
        tempDir = File(context.cacheDir, "webdav_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
        VaultCrypto.testSecretKey = null
        GalleryDatabase.resetInstanceForTesting()
    }

    @Test
    fun configManager_encryptsPasswordAndMigratesLegacyPlaintext() {
        val prefs = context.getSharedPreferences("webdav_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("server_url", "https://nas.example.com/dav")
            .putString("username", "harsh")
            .putString("password", "SuperSecret123!")
            .commit()

        val loaded = WebDavConfigManager.loadConfig(context)
        assertEquals("SuperSecret123!", loaded.password)
        assertFalse("Legacy plaintext password must be removed after migration!", prefs.contains("password"))
        assertTrue("Encrypted password must be persisted!", !prefs.getString("password_encrypted", "").isNullOrBlank())

        // Save new config & reload round-trip
        WebDavConfigManager.saveConfig(
            context,
            loaded.copy(
                password = "RotatedPassword!99",
                trustedCertSha256 = "aa:bb:cc",
                allowCleartextHttp = true
            )
        )
        val reloaded = WebDavConfigManager.loadConfig(context)
        assertEquals("RotatedPassword!99", reloaded.password)
        assertEquals("aa:bb:cc", reloaded.trustedCertSha256)
        assertTrue(reloaded.allowCleartextHttp)
        assertFalse(prefs.contains("password"))
    }

    @Test
    fun transportSecurity_blocksRemoteCleartext_allowsLanAndLoopback() {
        // Remote HTTP must throw CleartextNotAllowedException
        val remoteHttp = WebDavConfig(serverUrl = "http://public.example.com/dav", allowCleartextHttp = false)
        var threw = false
        try {
            WebDavClient.validateTransportSecurity(remoteHttp, context)
        } catch (_: CleartextNotAllowedException) {
            threw = true
        }
        assertTrue("Remote HTTP without opt-in MUST be blocked!", threw)

        // Remote HTTP WITH explicit opt-in allowed
        WebDavClient.validateTransportSecurity(remoteHttp.copy(allowCleartextHttp = true), context)

        // Private RFC1918 & localhost allowed
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://192.168.1.50:8080/dav"), context)
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://localhost:8080/dav"), context)
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://127.0.0.1:8080/dav"), context)
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://10.0.0.5/dav"), context)
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://nas.local/dav"), context)
    }

    @Test
    fun normalizeFingerprint_stripsColonsSpacesAndUppercases() {
        assertEquals("AABBCC1122", WebDavClient.normalizeFingerprint(" aa:bb:cc 11:22 "))
    }

    @Test
    fun webDavClient_mockWebServer_handlesSuccess401And500() = runTest {
        val baseUrl = server.url("/dav").toString()
        val config = WebDavConfig(
            serverUrl = baseUrl,
            username = "user",
            password = "pw",
            remoteDirectory = "Imava_Test"
        )

        // Test connection success (207 Multi-Status)
        server.enqueue(MockResponse().setResponseCode(207).setBody("<multistatus/>"))
        val okRes = WebDavClient.testConnection(config, context)
        assertTrue("Expected 207 Multi-Status to succeed: $okRes", okRes.isSuccess)
        val req = server.takeRequest()
        assertEquals("PROPFIND", req.method)
        assertTrue("Auth header missing!", req.getHeader("Authorization")?.startsWith("Basic ") == true)

        // 401 Unauthorized must fail cleanly
        server.enqueue(MockResponse().setResponseCode(401))
        val unauthRes = WebDavClient.testConnection(config, context)
        assertTrue("Expected 401 to fail!", unauthRes.isFailure)

        // 500 Server Error must fail cleanly
        server.enqueue(MockResponse().setResponseCode(500))
        val errRes = WebDavClient.testConnection(config, context)
        assertTrue("Expected 500 to fail!", errRes.isFailure)
    }

    @Test
    fun webDavConfigManager_syncedIds_migrateFromLegacyPrefsAndClear() {
        val prefs = context.getSharedPreferences("webdav_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("synced_media_ids", setOf("101", "102")).commit()

        val firstRead = WebDavConfigManager.getSyncedIds(context)
        assertEquals(setOf("101", "102"), firstRead)

        WebDavConfigManager.markIdAsSynced(context, 103L)
        WebDavConfigManager.markIdsAsSynced(context, listOf(104L, 105L))
        assertEquals(setOf("101", "102", "103", "104", "105"), WebDavConfigManager.getSyncedIds(context))

        WebDavConfigManager.clearSyncedIds(context)
        assertTrue(WebDavConfigManager.getSyncedIds(context).isEmpty())
    }
}
