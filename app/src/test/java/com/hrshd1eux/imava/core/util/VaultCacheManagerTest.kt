package com.hrshd1eux.imava.core.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultCacheManagerTest {

    private lateinit var context: Context
    private lateinit var vaultDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val kg = KeyGenerator.getInstance("AES").apply { init(256) }
        VaultCrypto.testSecretKey = kg.generateKey()
        vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        VaultCrypto.testSecretKey = null
        vaultDir.deleteRecursively()
        VaultCacheManager.clearCache(context)
        VaultCacheManager.clearShareCache(context)
    }

    @Test
    fun getDecryptedFile_decryptsReusesAndHandlesCorruptOrMissing() {
        val secretBytes = "vault-secret-payload-bytes-12345".toByteArray(Charsets.UTF_8)
        val encryptedFile = File(vaultDir, "vault_777")
        FileOutputStream(encryptedFile).use { out ->
            VaultCrypto.encrypt(ByteArrayInputStream(secretBytes), out)
        }
        val entity = MediaMetadataEntity(
            mediaId = 777L,
            isHidden = true,
            vaultPath = encryptedFile.absolutePath,
            mimeType = "image/png"
        )

        val dec = VaultCacheManager.getDecryptedFile(context, entity)
        assertNotNull(dec)
        assertTrue(dec!!.exists())
        assertEquals("decrypted_777.png", dec.name)
        assertArrayEquals(secretBytes, dec.readBytes())

        // Missing file / blank path / corrupt ciphertext must return null cleanly
        assertNull(VaultCacheManager.getDecryptedFile(context, entity.copy(mediaId = 1L, vaultPath = "")))
        assertNull(VaultCacheManager.getDecryptedFile(context, entity.copy(mediaId = 2L, vaultPath = "/nope/missing")))

        val corrupt = File(vaultDir, "vault_888").apply { writeBytes(ByteArray(64) { (it * 3 + 7).toByte() }) }
        assertNull(VaultCacheManager.getDecryptedFile(context, entity.copy(mediaId = 888L, vaultPath = corrupt.absolutePath)))

        VaultCacheManager.removeCachedFile(context, 777L)
        assertFalse(dec.exists())
    }

    @Test
    fun clearCache_preservesSharedImages_whileClearShareCacheWipesThem() {
        val vaultCache = File(context.cacheDir, "vault_cache").apply { mkdirs() }
        val decFile = File(vaultCache, "decrypted_99.jpg").apply { writeText("secret") }
        val strayDec = File(context.cacheDir, "decrypted_stray.jpg").apply { writeText("secret") }
        val sharedDir = File(context.cacheDir, "shared_images").apply { mkdirs() }
        val sharedFile = File(sharedDir, "outbound.jpg").apply { writeText("share-me") }

        VaultCacheManager.clearCache(context)
        assertFalse("vault_cache must be wiped on clearCache!", decFile.exists())
        assertFalse("stray decrypted_* file must be wiped!", strayDec.exists())
        assertTrue("shared_images MUST survive clearCache() during ON_STOP share!", sharedFile.exists())

        VaultCacheManager.clearShareCache(context)
        assertFalse("shared_images must be wiped on clearShareCache()!", sharedFile.exists())
    }
}
