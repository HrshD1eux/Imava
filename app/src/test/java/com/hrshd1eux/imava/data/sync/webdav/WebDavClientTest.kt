package com.hrshd1eux.imava.data.sync.webdav

import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

class WebDavClientTest {

    @Test
    fun testBuildUrl_handlesTrailingAndLeadingSlashes() {
        val url = WebDavClient.buildUrl("https://nas.local:5005/remote.php/webdav/", "/Camera/2024/")
        assertEquals("https://nas.local:5005/remote.php/webdav/Camera/2024", url)
    }

    @Test
    fun testBuildUrl_encodesSpacesAndSpecialCharacters() {
        val url = WebDavClient.buildUrl("http://192.168.1.50:8080/dav", "Summer Vacation/My Photo (1).jpg")
        assertEquals("http://192.168.1.50:8080/dav/Summer%20Vacation/My%20Photo%20%281%29.jpg", url)
    }

    @Test
    fun testBuildUrl_emptyPathReturnsBaseUrl() {
        val url = WebDavClient.buildUrl("http://192.168.1.50:8080/dav/", "")
        assertEquals("http://192.168.1.50:8080/dav", url)
    }

    @Test
    fun testRemoteFileInfo_properties() {
        val info = RemoteFileInfo(exists = true, contentLength = 1048576L, etag = "abcd1234efgh")
        assertTrue(info.exists)
        assertEquals(1048576L, info.contentLength)
        assertEquals("abcd1234efgh", info.etag)

        val notFound = RemoteFileInfo(exists = false)
        assertFalse(notFound.exists)
        assertEquals(-1L, notFound.contentLength)
    }

    @Test
    fun testIsPrivateOrLocalUrl_distinguishesLanAndPublicHosts() {
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://192.168.1.50:8080/dav"))
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://10.0.0.15/remote.php/dav"))
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://172.16.4.10:5005"))
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://100.64.1.2/dav"))
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://localhost:8080"))
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://127.0.0.1:8080"))
        assertTrue(WebDavClient.isPrivateOrLocalUrl("http://synology.local:5005"))

        assertFalse(WebDavClient.isPrivateOrLocalUrl("http://cloud.example.com/dav"))
        assertFalse(WebDavClient.isPrivateOrLocalUrl("http://8.8.8.8/dav"))
        assertFalse(WebDavClient.isPrivateOrLocalUrl("http://172.32.0.1/dav"))
    }

    @Test
    fun testValidateTransportSecurity_blocksRemoteHttpUnlessExplicitlyAllowed() {
        // LAN HTTP succeeds without opt-in
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://192.168.1.50:8080/dav"))

        // Remote HTTPS succeeds
        WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "https://cloud.example.com/dav"))

        // Remote HTTP fails by default
        var blocked = false
        try {
            WebDavClient.validateTransportSecurity(WebDavConfig(serverUrl = "http://cloud.example.com/dav"))
        } catch (_: CleartextNotAllowedException) {
            blocked = true
        }
        assertTrue(blocked)

        // Remote HTTP succeeds only with explicit opt-in
        WebDavClient.validateTransportSecurity(
            WebDavConfig(serverUrl = "http://cloud.example.com/dav", allowCleartextHttp = true)
        )
    }

    @Test
    fun testTofuTrustManager_rejectsUntrustedCertWithFingerprintAndAcceptsPinned() {
        val rejectingSystemTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                throw CertificateException("Untrusted self-signed root")
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val certA = mockk<X509Certificate>(relaxed = true)
        every { certA.encoded } returns "imava-test-cert-A".toByteArray()
        every { certA.subjectX500Principal } returns X500Principal("CN=nas.local")
        every { certA.issuerX500Principal } returns X500Principal("CN=nas.local")

        val certB = mockk<X509Certificate>(relaxed = true)
        every { certB.encoded } returns "imava-test-cert-B".toByteArray()
        every { certB.subjectX500Principal } returns X500Principal("CN=rogue.local")
        every { certB.issuerX500Principal } returns X500Principal("CN=rogue.local")

        val expectedFpA = WebDavClient.computeSha256Fingerprint(certA)

        // Unpinned: throws UntrustedCertificateException carrying exact SHA-256 fingerprint
        val unpinnedTm = WebDavClient.createTofuTrustManager(rejectingSystemTm, "")
        var captured: UntrustedCertificateException? = null
        try {
            unpinnedTm.checkServerTrusted(arrayOf(certA), "RSA")
        } catch (e: UntrustedCertificateException) {
            captured = e
        }
        assertNotNull(captured)
        assertEquals(expectedFpA, captured!!.fingerprintSha256)
        assertEquals("CN=nas.local", captured.subject)

        // Pinned to cert A (even lowercase/without colons): accepts cert A, rejects cert B
        val pinnedTm = WebDavClient.createTofuTrustManager(
            rejectingSystemTm,
            expectedFpA.replace(":", "").lowercase()
        )
        pinnedTm.checkServerTrusted(arrayOf(certA), "RSA")

        var rejectedSwappedCert = false
        try {
            pinnedTm.checkServerTrusted(arrayOf(certB), "RSA")
        } catch (e: UntrustedCertificateException) {
            rejectedSwappedCert = true
            assertEquals(WebDavClient.computeSha256Fingerprint(certB), e.fingerprintSha256)
        }
        assertTrue(rejectedSwappedCert)
    }
}
