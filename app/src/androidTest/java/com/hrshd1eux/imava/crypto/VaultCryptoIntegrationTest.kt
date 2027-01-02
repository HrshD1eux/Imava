package com.hrshd1eux.imava.crypto

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.hrshd1eux.imava.core.util.VaultCrypto
import com.hrshd1eux.imava.core.util.VaultFetcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class VaultCryptoIntegrationTest {

    @Test
    fun testEncryptionAndDecryptionCycle() {
        val originalText = "Top secret media content for gallery vault testing!"
        val originalBytes = originalText.toByteArray(Charsets.UTF_8)

        val encryptedStream = ByteArrayOutputStream()
        VaultCrypto.encrypt(ByteArrayInputStream(originalBytes), encryptedStream)
        val encryptedBytes = encryptedStream.toByteArray()

        assertFalse(String(encryptedBytes, Charsets.UTF_8).contains(originalText))

        val decryptedStream = ByteArrayOutputStream()
        VaultCrypto.decrypt(ByteArrayInputStream(encryptedBytes), decryptedStream)
        val decryptedBytes = decryptedStream.toByteArray()

        assertArrayEquals(originalBytes, decryptedBytes)
        assertEquals(originalText, String(decryptedBytes, Charsets.UTF_8))
    }

    @Test
    fun testPinHashingWithSalt() {
        val pin = "1234"
        val salt = VaultCrypto.generateSalt()

        assertEquals(16, salt.size)

        val hash1 = VaultCrypto.hashPin(pin, salt)
        val hash2 = VaultCrypto.hashPin(pin, salt)

        assertNotNull(hash1)
        assertEquals(hash1, hash2)

        val wrongHash = VaultCrypto.hashPin("4321", salt)
        assertFalse(hash1 == wrongHash)
    }

    @Test
    fun testRealKeystoreVaultFetcherAndCoilDecode_jpegAndPng() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val formats = listOf(
            "jpg" to Bitmap.CompressFormat.JPEG,
            "png" to Bitmap.CompressFormat.PNG
        )
        val imageLoader = Coil.imageLoader(context)

        formats.forEachIndexed { idx, (label, compressFormat) ->
            val bmp = Bitmap.createBitmap(1024, 768, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(if (idx == 0) Color.BLUE else Color.GREEN)
            val plainBytes = ByteArrayOutputStream().use { bos ->
                assertTrue(bmp.compress(compressFormat, 92, bos))
                bos.toByteArray()
            }
            bmp.recycle()

            val vaultFile = File(vaultDir, "vault_test_${System.nanoTime()}_$label")
            try {
                vaultFile.outputStream().use { out ->
                    VaultCrypto.encrypt(ByteArrayInputStream(plainBytes), out)
                }
                assertTrue("Encrypted vault file must be non-empty", vaultFile.length() > plainBytes.size)

                // Verify VaultFetcher factory matches this internal vault URI
                val uri = Uri.fromFile(vaultFile)
                val dummyOptions = coil.request.Options(context)
                val fetcher = VaultFetcher.Factory().create(uri, dummyOptions, imageLoader)
                assertNotNull("VaultFetcher.Factory MUST handle $uri", fetcher)

                val fetchResult = fetcher!!.fetch()
                assertNotNull("VaultFetcher.fetch() MUST return SourceResult for $label", fetchResult)
                val fetchedBytes = (fetchResult as coil.fetch.SourceResult).source.source().readByteArray()
                assertEquals(
                    "VaultFetcher decrypted byte length MUST match plaintext ($label)",
                    plainBytes.size,
                    fetchedBytes.size
                )
                assertArrayEquals("VaultFetcher decrypted bytes MUST match plaintext ($label)", plainBytes, fetchedBytes)

                val directBmp = android.graphics.BitmapFactory.decodeByteArray(fetchedBytes, 0, fetchedBytes.size)
                assertNotNull("BitmapFactory.decodeByteArray MUST succeed on fetched $label bytes", directBmp)
                directBmp?.recycle()

                val loaderComponents = imageLoader.components.fetcherFactories.map { it.first.javaClass.name }

                // Verify full Coil pipeline decodes the encrypted image cleanly
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .crossfade(false)
                    .allowHardware(false)
                    .size(320, 240)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .precision(Precision.INEXACT)
                    .build()
                val result = imageLoader.execute(request)
                if (result !is SuccessResult) {
                    val err = (result as? coil.request.ErrorResult)?.throwable
                    val stack = err?.stackTraceToString() ?: "no throwable"
                    org.junit.Assert.fail("Coil MUST decode encrypted $label via VaultFetcher | fetchers=$loaderComponents | cause=$stack")
                }
                val drawable = (result as SuccessResult).drawable
                assertTrue("Decoded drawable width must be > 0", drawable.intrinsicWidth > 0)
                assertTrue("Decoded drawable height must be > 0", drawable.intrinsicHeight > 0)
            } finally {
                vaultFile.delete()
            }
        }
    }
}
