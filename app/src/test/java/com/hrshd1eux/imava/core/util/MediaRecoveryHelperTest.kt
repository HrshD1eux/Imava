package com.hrshd1eux.imava.core.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MediaRecoveryHelperTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `filename helpers distinguish normal and trashed media cleanly`() {
        assertTrue(MediaRecoveryHelper.isSupportedMediaFilename("family_01.jpg"))
        assertTrue(MediaRecoveryHelper.isSupportedMediaFilename("clip.MP4"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename(".pending-123-family.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename(".trashed-999-family.jpg"))
        assertFalse(MediaRecoveryHelper.isSupportedMediaFilename("notes.txt"))

        assertTrue(MediaRecoveryHelper.isTrashedMediaFilename(".trashed-1735000000-photo.jpg"))
        assertFalse(MediaRecoveryHelper.isTrashedMediaFilename(".trashed-1735000000-doc.pdf"))
        assertEquals("photo.jpg", MediaRecoveryHelper.stripTrashedPrefix(".trashed-1735000000-photo.jpg"))
    }

    @Test
    fun `scanPublicRootsForUnindexed finds unregistered folders, nomedia files, and trashed files`() {
        val picturesRoot = tempFolder.newFolder("Pictures")
        val unregisteredAlbum = File(picturesRoot, "FamilyAlbum").apply { mkdirs() }
        val hiddenNoMediaAlbum = File(picturesRoot, "PrivateTrip").apply { mkdirs() }
        File(hiddenNoMediaAlbum, ".nomedia").writeText("")

        val alreadyIndexed = File(unregisteredAlbum, "indexed.jpg").apply { writeBytes(ByteArray(8_192) { 1 }) }
        val survivingUnindexed = File(unregisteredAlbum, "lost_move.jpg").apply { writeBytes(ByteArray(8_192) { 2 }) }
        val nomediaPhoto = File(hiddenNoMediaAlbum, "hidden_trip.png").apply { writeBytes(ByteArray(8_192) { 3 }) }
        val osTrashedFile = File(unregisteredAlbum, ".trashed-1735001111-deleted.jpg").apply { writeBytes(ByteArray(8_192) { 4 }) }

        val oemTrashDir = tempFolder.newFolder("Pictures_Trash")
        val oemTrashFile = File(oemTrashDir, "oem_recovered.jpg").apply { writeBytes(ByteArray(8_192) { 5 }) }

        // Thumbnail folders must be skipped by normal media recovery
        val thumbDir = File(picturesRoot, ".thumbnails").apply { mkdirs() }
        File(thumbDir, "thumb_123.jpg").apply { writeBytes(ByteArray(8_192) { 6 }) }

        val result = MediaRecoveryHelper.scanPublicRootsForUnindexed(
            roots = listOf(picturesRoot),
            indexedPaths = setOf(alreadyIndexed.absolutePath),
            oemTrashDirs = listOf(oemTrashDir)
        )

        assertEquals(listOf(survivingUnindexed.absolutePath), result.normalFiles.map { it.absolutePath })
        assertEquals(listOf(nomediaPhoto.absolutePath), result.noMediaFiles.map { it.absolutePath })
        val trashedPaths = result.trashedFiles.map { it.absolutePath }.toSet()
        assertTrue(osTrashedFile.absolutePath in trashedPaths)
        assertTrue(oemTrashFile.absolutePath in trashedPaths)
        assertEquals(2, trashedPaths.size)
    }

    @Test
    fun `detectImageExtension and scanPreviewCaches filter valid image signatures over 4KB`() {
        val cacheDir = tempFolder.newFolder("image_cache")
        val validJpegBlob = File(cacheDir, "abcd1234.1").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(5_000))
        }
        val validPngBlob = File(cacheDir, "efgh5678.1").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A) + ByteArray(5_000))
        }
        val metadataFile = File(cacheDir, "abcd1234.0").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(5_000))
        }
        val tinyIcon = File(cacheDir, "tiny.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(512))
        }

        assertEquals("jpg", MediaRecoveryHelper.detectImageExtension(validJpegBlob))
        assertEquals("png", MediaRecoveryHelper.detectImageExtension(validPngBlob))
        assertNull(MediaRecoveryHelper.detectImageExtension(metadataFile))
        assertNull(MediaRecoveryHelper.detectImageExtension(tinyIcon))

        val found = MediaRecoveryHelper.scanPreviewCaches(listOf(cacheDir))
        assertEquals(setOf(validJpegBlob.absolutePath, validPngBlob.absolutePath), found.map { it.absolutePath }.toSet())
    }
}
