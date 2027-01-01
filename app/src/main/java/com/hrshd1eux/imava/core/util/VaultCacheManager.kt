package com.hrshd1eux.imava.core.util

import android.content.Context
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object VaultCacheManager {

    private fun getVaultCacheDir(context: Context): File {
        return File(context.cacheDir, "vault_cache").apply { mkdirs() }
    }

    /**
     * Ephemerally provides decrypted media files in isolated app cache while the vault is actively unlocked.
     * All files are strictly deleted on exit and wiped on vault lock/app backgrounding.
     */
    fun getDecryptedFile(context: Context, entity: MediaMetadataEntity): File? {
        if (entity.vaultPath.isBlank()) return null
        val vaultFile = File(entity.vaultPath)
        if (!vaultFile.exists() || vaultFile.length() <= 0) return null

        val cacheDir = getVaultCacheDir(context)
        val ext = when {
            entity.mimeType.contains("png", ignoreCase = true) -> "png"
            entity.mimeType.contains("gif", ignoreCase = true) -> "gif"
            entity.mimeType.contains("webp", ignoreCase = true) -> "webp"
            entity.mimeType.contains("video", ignoreCase = true) || entity.mimeType.contains("mp4", ignoreCase = true) -> "mp4"
            entity.mimeType.contains("mkv", ignoreCase = true) -> "mkv"
            else -> "jpg"
        }
        val cachedFile = File(cacheDir, "decrypted_${entity.mediaId}.$ext")
        if (cachedFile.exists() && cachedFile.length() > 0) {
            cachedFile.deleteOnExit()
            return cachedFile
        }

        val tempFile = File(cacheDir, "decrypted_${entity.mediaId}.tmp")
        tempFile.deleteOnExit()
        return try {
            FileInputStream(vaultFile).use { input ->
                FileOutputStream(tempFile).use { output ->
                    VaultCrypto.decrypt(input, output)
                }
            }
            if (tempFile.exists() && tempFile.length() > 0) {
                val expectedLen = tempFile.length()
                val moved = tempFile.renameTo(cachedFile) || try {
                    tempFile.copyTo(cachedFile, overwrite = true)
                    cachedFile.exists() && cachedFile.length() == expectedLen
                } catch (_: Exception) {
                    false
                }
                if (moved && cachedFile.exists() && cachedFile.length() == expectedLen) {
                    if (tempFile.exists()) tempFile.delete()
                    cachedFile.deleteOnExit()
                    cachedFile
                } else {
                    if (tempFile.exists()) tempFile.delete()
                    null
                }
            } else {
                tempFile.delete()
                null
            }
        } catch (e: Exception) {
            tempFile.delete()
            e.printStackTrace()
            null
        }
    }

    fun removeCachedFile(context: Context, mediaId: Long) {
        try {
            val cacheDir = getVaultCacheDir(context)
            cacheDir.listFiles { _, name -> name.startsWith("decrypted_${mediaId}") }?.forEach {
                it.delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun clearCache(context: Context) {
        try {
            val baseCacheDir = context.cacheDir?.takeIf { !it.path.isNullOrBlank() } ?: return
            val cacheDir = File(baseCacheDir, "vault_cache")
            if (cacheDir.exists()) {
                cacheDir.deleteRecursively()
            }
            // Note: Do NOT delete shared_images here; SharingUtils launches an external chooser/app
            // which fires ON_STOP while the target app still needs to read the FileProvider URI.
            baseCacheDir.listFiles { _, name -> name.startsWith("decrypted_") }?.forEach {
                it.delete()
            }
            try {
                val imageLoader = coil.Coil.imageLoader(context)
                imageLoader.memoryCache?.clear()
            } catch (_: Exception) {}
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Purges staged public/vault share directories. Called on cold startup or vault deletion,
     * never mid-share during transient ON_STOP transitions.
     */
    fun clearShareCache(context: Context) {
        try {
            context.cacheDir?.takeIf { !it.path.isNullOrBlank() }?.let { baseCacheDir ->
                val sharedDir = File(baseCacheDir, "shared_images")
                if (sharedDir.exists()) {
                    sharedDir.deleteRecursively()
                }
            }
            context.externalCacheDir?.takeIf { !it.path.isNullOrBlank() }?.let { extCacheDir ->
                val sharedMediaDir = File(extCacheDir, "shared_media")
                if (sharedMediaDir.exists()) {
                    sharedMediaDir.deleteRecursively()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
