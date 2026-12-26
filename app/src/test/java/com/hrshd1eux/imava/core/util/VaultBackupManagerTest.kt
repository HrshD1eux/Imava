package com.hrshd1eux.imava.core.util

import android.content.Context
import com.hrshd1eux.imava.data.database.GalleryDatabase
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import com.hrshd1eux.imava.data.database.MetadataDao
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.SecretKeySpec

class VaultBackupManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockDatabase = mockk<GalleryDatabase>(relaxed = true)
    private val mockDao = mockk<MetadataDao>(relaxed = true)

    private lateinit var filesDir: File
    private lateinit var vaultDir: File
    private lateinit var keyDeviceA: SecretKey
    private lateinit var keyDeviceB: SecretKey

    private fun generateAesKey(): SecretKey {
        val gen = KeyGenerator.getInstance("AES")
        gen.init(256)
        return gen.generateKey()
    }

    @Before
    fun setup() {
        filesDir = tempFolder.newFolder("files")
        vaultDir = File(filesDir, "vault").apply { mkdirs() }

        keyDeviceA = generateAesKey()
        keyDeviceB = generateAesKey()
        VaultCrypto.testSecretKey = keyDeviceA

        every { mockContext.filesDir } returns filesDir
        every { mockDatabase.metadataDao() } returns mockDao
        coEvery { mockDao.getMetadataForMedia(any()) } returns null
    }

    @After
    fun tearDown() {
        VaultCrypto.testSecretKey = null
    }

    @Test
    fun testExportAndRestoreVaultBackup_crossDeviceMigration_succeeds() = runTest {
        val samplePayload = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) +
            ByteArray(4096) { ((it * 31) and 0xFF).toByte() }

        val vaultFile = File(vaultDir, "vault_101")
        vaultFile.outputStream().use { out ->
            VaultCrypto.encrypt(ByteArrayInputStream(samplePayload), out)
        }

        val entity = MediaMetadataEntity(
            mediaId = 101L,
            isFavorite = true,
            isHidden = true,
            originalPath = "/storage/emulated/0/DCIM/Camera/test.jpg",
            vaultPath = "/old_device/data/user/0/com.hrshd1eux.imava/files/vault/vault_101",
            mimeType = "image/jpeg",
            dateTaken = 1700000000000L,
            size = samplePayload.size.toLong(),
            width = 100,
            height = 100,
            tags = "vacation,beach"
        )

        coEvery { mockDao.getHiddenMetadata() } returns listOf(entity)

        val outputStream = ByteArrayOutputStream()
        val exportResult = VaultBackupManager.exportVaultBackup(
            context = mockContext,
            database = mockDatabase,
            targetOutputStream = outputStream,
            passphrase = "MasterPassword123".toCharArray()
        )

        assertTrue(exportResult.success)
        assertEquals(1, exportResult.itemsCount)
        val archiveBytes = outputStream.toByteArray()
        assertEquals("IMAVABK2", String(archiveBytes.copyOfRange(0, 8), Charsets.UTF_8))

        // Simulate fresh device / reinstall with completely different hardware KeyStore key
        vaultFile.delete()
        VaultCrypto.testSecretKey = keyDeviceB

        val restoreResult = VaultBackupManager.restoreVaultBackup(
            context = mockContext,
            database = mockDatabase,
            inputStream = ByteArrayInputStream(archiveBytes),
            passphrase = "MasterPassword123".toCharArray()
        )

        assertTrue("Restore on second device should succeed: ${restoreResult.message}", restoreResult.success)
        assertEquals(1, restoreResult.itemsCount)

        val restoredVaultFile = File(vaultDir, "vault_101")
        assertTrue(restoredVaultFile.exists())
        assertTrue(File(vaultDir, "vault_101.meta").exists())

        val decryptedOnDeviceB = ByteArrayOutputStream()
        restoredVaultFile.inputStream().use { input ->
            VaultCrypto.decrypt(input, decryptedOnDeviceB)
        }
        assertArrayEquals(samplePayload, decryptedOnDeviceB.toByteArray())

        // Old Device A key must not decrypt the newly re-encrypted Device B vault file
        VaultCrypto.testSecretKey = keyDeviceA
        var failedWithOldKey = false
        try {
            restoredVaultFile.inputStream().use { input ->
                VaultCrypto.decrypt(input, ByteArrayOutputStream())
            }
        } catch (_: Exception) {
            failedWithOldKey = true
        }
        assertTrue("Restored file should be encrypted with new device key", failedWithOldKey)

        coVerify(atLeast = 1) {
            mockDao.insertOrUpdate(match { it.mediaId == 101L && it.vaultPath == restoredVaultFile.absolutePath })
        }
    }

    @Test
    fun testRestoreVaultBackup_wrongPassphrase_failsWithoutLeavingFiles() = runTest {
        val vaultFile = File(vaultDir, "vault_202").apply {
            outputStream().use { VaultCrypto.encrypt(ByteArrayInputStream(byteArrayOf(10, 20, 30, 40)), it) }
        }
        val entity = MediaMetadataEntity(mediaId = 202L, isHidden = true, vaultPath = vaultFile.absolutePath)
        coEvery { mockDao.getHiddenMetadata() } returns listOf(entity)

        val outputStream = ByteArrayOutputStream()
        VaultBackupManager.exportVaultBackup(
            context = mockContext,
            database = mockDatabase,
            targetOutputStream = outputStream,
            passphrase = "CorrectPassword".toCharArray()
        )
        vaultFile.delete()

        val restoreResult = VaultBackupManager.restoreVaultBackup(
            context = mockContext,
            database = mockDatabase,
            inputStream = ByteArrayInputStream(outputStream.toByteArray()),
            passphrase = "WrongPassword".toCharArray()
        )

        assertFalse(restoreResult.success)
        assertTrue(vaultDir.listFiles().isNullOrEmpty())
        assertTrue(restoreResult.message.contains("Incorrect password") || restoreResult.message.contains("failed"))
    }

    @Test
    fun testRestoreVaultBackup_truncatedV2Stream_failsAtomically() = runTest {
        val payload = ByteArray(100_000) { (it % 251).toByte() }
        val vaultFile = File(vaultDir, "vault_303").apply {
            outputStream().use { VaultCrypto.encrypt(ByteArrayInputStream(payload), it) }
        }
        coEvery { mockDao.getHiddenMetadata() } returns listOf(
            MediaMetadataEntity(mediaId = 303L, isHidden = true, vaultPath = vaultFile.absolutePath)
        )

        val outputStream = ByteArrayOutputStream()
        val exportResult = VaultBackupManager.exportVaultBackup(
            context = mockContext,
            database = mockDatabase,
            targetOutputStream = outputStream,
            passphrase = "StreamPassphrase!".toCharArray()
        )
        assertTrue(exportResult.success)
        vaultFile.delete()

        val truncated = outputStream.toByteArray().let { it.copyOfRange(0, it.size - 10) }
        val restoreResult = VaultBackupManager.restoreVaultBackup(
            context = mockContext,
            database = mockDatabase,
            inputStream = ByteArrayInputStream(truncated),
            passphrase = "StreamPassphrase!".toCharArray()
        )

        assertFalse(restoreResult.success)
        assertTrue("Truncated restore must roll back temp/target files", vaultDir.listFiles().isNullOrEmpty())
        coVerify(exactly = 0) { mockDao.insertOrUpdate(any()) }
    }

    @Test
    fun testRestoreVaultBackup_corruptedHeader_fails() = runTest {
        val corruptedBytes = byteArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)
        val restoreResult = VaultBackupManager.restoreVaultBackup(
            context = mockContext,
            database = mockDatabase,
            inputStream = ByteArrayInputStream(corruptedBytes),
            passphrase = "AnyPassword123".toCharArray()
        )

        assertFalse(restoreResult.success)
        assertTrue(restoreResult.message.contains("Not a valid") || restoreResult.message.contains("format") || restoreResult.message.contains("corrupted"))
    }

    @Test
    fun testRestoreVaultBackup_legacyV1CrossDevice_failsCleanlyWithHelpfulError() = runTest {
        // Synthesize a legacy IMAVABAK v1 container holding ciphertext from keyDeviceA
        val encryptedOnDeviceA = ByteArrayOutputStream().also { out ->
            VaultCrypto.encrypt(ByteArrayInputStream(ByteArray(32) { 7 }), out)
        }.toByteArray()

        val rawZipOut = ByteArrayOutputStream()
        ZipOutputStream(rawZipOut).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.tsv"))
            zip.write("505\t/a.jpg\t/v/vault_505\timage/jpeg\t1700000000000\t32\t10\t10\t1\tCam\t0\tfalse\t\n".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("files/vault_505"))
            zip.write(encryptedOnDeviceA)
            zip.closeEntry()
        }

        val salt = ByteArray(16) { 1 }
        val iv = ByteArray(12) { 2 }
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(PBEKeySpec("LegacyPass123".toCharArray(), salt, 250_000, 256)).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val sealedV1 = ByteArrayOutputStream().apply {
            write("IMAVABAK".toByteArray(Charsets.UTF_8))
            write(salt)
            write(iv)
            write(cipher.doFinal(rawZipOut.toByteArray()))
        }.toByteArray()

        // Switch to Device B key before restoring legacy v1 container
        VaultCrypto.testSecretKey = keyDeviceB
        val result = VaultBackupManager.restoreVaultBackup(
            context = mockContext,
            database = mockDatabase,
            inputStream = ByteArrayInputStream(sealedV1),
            passphrase = "LegacyPass123".toCharArray()
        )

        assertFalse(result.success)
        assertTrue(vaultDir.listFiles().isNullOrEmpty())
        coVerify(exactly = 0) { mockDao.insertOrUpdate(any()) }
    }
}
