package com.hrshd1eux.imava.core.util

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.hrshd1eux.imava.data.model.MediaItem
import com.hrshd1eux.imava.data.model.isVideo
import java.io.File

/**
 * Shared low-level storage, MediaStore, local trash-cache, and shredder helpers
 * extracted from MainViewModel to eliminate duplicated file/ContentResolver blocks.
 */
object MediaFileOperationHelper {

    private const val TRASH_DIR_NAME = "imava_trash"

    fun getTrashDir(context: Context): File? {
        val baseDir = context.filesDir ?: return null
        return File(baseDir, TRASH_DIR_NAME).apply { mkdirs() }
    }

    fun getMediaProviderUri(item: MediaItem): Uri {
        return if (item.uri.scheme == ContentResolver.SCHEME_CONTENT &&
            item.uri.authority == MediaStore.AUTHORITY &&
            (item.uri.toString().contains("/images/") || item.uri.toString().contains("/video/"))
        ) {
            item.uri
        } else if (item.id > 0) {
            val baseUri: Uri? = if (item.isVideo) {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
            val appended: Uri? = if (baseUri != null) {
                ContentUris.withAppendedId(baseUri, item.id)
            } else {
                null
            }
            appended ?: item.uri
        } else {
            item.uri
        }
    }

    fun isItemMissingFromStorage(context: Context, item: MediaItem): Boolean {
        val srcFile = File(item.path)
        if (srcFile.exists()) {
            return srcFile.isFile && srcFile.length() == 0L
        }
        if (item.uri.scheme == ContentResolver.SCHEME_CONTENT && item.id > 0) {
            val readable = runCatching {
                context.contentResolver.openAssetFileDescriptor(getMediaProviderUri(item), "r")?.use { afd ->
                    afd.length != 0L
                } == true
            }.getOrDefault(false)
            if (readable) return false
        }
        return true
    }

    fun hasLocalTrashBackup(context: Context, item: MediaItem): Boolean {
        val baseDir = context.filesDir ?: return false
        val trashDir = File(baseDir, TRASH_DIR_NAME)
        if (!trashDir.exists()) return false
        return !trashDir.listFiles { _, name -> name.startsWith("${item.id}_") }.isNullOrEmpty()
    }

    fun deleteFromMediaStoreAndRescan(
        context: Context,
        item: MediaItem,
        rethrowRecoverable: Boolean = true
    ) {
        try {
            context.contentResolver.delete(item.uri, null, null)
        } catch (r: RecoverableSecurityException) {
            if (rethrowRecoverable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) throw r
        } catch (_: Exception) {}

        val mediaUri = getMediaProviderUri(item)
        if (mediaUri != item.uri) {
            try {
                context.contentResolver.delete(mediaUri, null, null)
            } catch (r: RecoverableSecurityException) {
                if (rethrowRecoverable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) throw r
            } catch (_: Exception) {}
        }

        if (item.path.isNotBlank()) {
            try {
                MediaScannerConnection.scanFile(context, arrayOf(item.path), null, null)
            } catch (_: Exception) {}
        }
    }

    fun movePhysicalToTrashCache(context: Context, item: MediaItem) {
        if (item.path.isBlank()) return
        val trashDir = getTrashDir(context) ?: return
        val srcFile = File(item.path)
        if (!srcFile.exists()) return

        val destFile = File(trashDir, "${item.id}_${srcFile.name}")
        try {
            if (!srcFile.renameTo(destFile)) {
                srcFile.copyTo(destFile, overwrite = true)
                srcFile.delete()
            }
        } catch (_: Exception) {}
    }

    fun restorePhysicalFromTrashCache(context: Context, item: MediaItem) {
        if (item.path.isBlank()) return
        val baseDir = context.filesDir ?: return
        val trashDir = File(baseDir, TRASH_DIR_NAME)
        if (trashDir.exists()) {
            val origFile = File(item.path)
            val candidates = trashDir.listFiles { _, name -> name.startsWith("${item.id}_") }
            val fallbackExact = File(trashDir, "${item.id}_${origFile.name}")
            val filesToRestore = if (!candidates.isNullOrEmpty()) candidates.toList() else listOf(fallbackExact)
            for (tf in filesToRestore) {
                if (tf.exists()) {
                    try {
                        origFile.parentFile?.mkdirs()
                        if (!tf.renameTo(origFile)) {
                            tf.copyTo(origFile, overwrite = true)
                            tf.delete()
                        }
                    } catch (_: Exception) {}
                }
            }
        }
        try {
            MediaScannerConnection.scanFile(context, arrayOf(item.path), null, null)
        } catch (_: Exception) {}
    }

    suspend fun purgePhysicalAndStore(
        context: Context,
        item: MediaItem,
        secureShred: Boolean,
        rethrowRecoverable: Boolean = true
    ): Boolean {
        var anyFailed = false
        val baseDir = context.filesDir
        if (baseDir != null) {
            val trashDir = File(baseDir, TRASH_DIR_NAME)
            if (trashDir.exists()) {
                trashDir.listFiles { _, name -> name.startsWith("${item.id}_") }?.forEach { tf ->
                    try {
                        val shredded = if (secureShred) FileShredderUtil.shredFile(tf) else false
                        if (!shredded && tf.exists()) {
                            tf.delete()
                        }
                        if (tf.exists()) anyFailed = true
                    } catch (_: Exception) {
                        try { if (tf.exists()) tf.delete() } catch (_: Exception) {}
                        if (tf.exists()) anyFailed = true
                    }
                }
            }
        }

        if (item.path.isNotBlank()) {
            val srcFile = File(item.path)
            if (srcFile.exists()) {
                try {
                    val shredded = if (secureShred) FileShredderUtil.shredFile(srcFile) else false
                    if (!shredded && srcFile.exists()) {
                        srcFile.delete()
                    }
                    if (srcFile.exists()) anyFailed = true
                } catch (_: Exception) {
                    try { if (srcFile.exists()) srcFile.delete() } catch (_: Exception) {}
                    if (srcFile.exists()) anyFailed = true
                }
            }
        }

        deleteFromMediaStoreAndRescan(context, item, rethrowRecoverable = rethrowRecoverable)

        val stillExistsOnDisk = item.path.isNotBlank() && File(item.path).let { it.exists() && it.length() > 0L }
        return !anyFailed && !stillExistsOnDisk
    }
}
