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

    data class MediaStoreDeleteResult(
        val deletedRows: Int = 0,
        val errorMessage: String? = null,
        val securityException: SecurityException? = null
    )

    data class PurgeResult(
        val success: Boolean,
        val mediaStoreDeleted: Int = 0,
        val needsSystemDelete: Boolean = false,
        val errorDetail: String? = null
    )

    fun deleteFromMediaStoreAndRescanDetailed(
        context: Context,
        item: MediaItem,
        rethrowRecoverable: Boolean = true
    ): MediaStoreDeleteResult {
        var totalDeleted = 0
        var lastError: String? = null
        var lastSecurity: SecurityException? = null

        fun tryDelete(uri: Uri) {
            try {
                totalDeleted += context.contentResolver.delete(uri, null, null).coerceAtLeast(0)
            } catch (r: RecoverableSecurityException) {
                if (rethrowRecoverable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) throw r
                lastSecurity = r
                lastError = r.message ?: "RecoverableSecurityException"
            } catch (s: SecurityException) {
                lastSecurity = s
                lastError = s.message ?: "SecurityException"
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
            }
        }

        if (item.uri.scheme == ContentResolver.SCHEME_CONTENT) {
            tryDelete(item.uri)
        }
        val mediaUri = getMediaProviderUri(item)
        if (mediaUri != item.uri && mediaUri.scheme == ContentResolver.SCHEME_CONTENT) {
            tryDelete(mediaUri)
        }

        if (item.path.isNotBlank()) {
            try {
                MediaScannerConnection.scanFile(context, arrayOf(item.path), null, null)
            } catch (_: Exception) {}
        }

        return MediaStoreDeleteResult(
            deletedRows = totalDeleted,
            errorMessage = lastError,
            securityException = lastSecurity
        )
    }

    fun deleteFromMediaStoreAndRescan(
        context: Context,
        item: MediaItem,
        rethrowRecoverable: Boolean = true
    ) {
        deleteFromMediaStoreAndRescanDetailed(context, item, rethrowRecoverable)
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

    suspend fun purgePhysicalAndStoreDetailed(
        context: Context,
        item: MediaItem,
        secureShred: Boolean,
        rethrowRecoverable: Boolean = true,
        onShredProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)? = null
    ): PurgeResult {
        var trashCopyFailed = false
        var physicalError: String? = null
        val baseDir = context.filesDir
        if (baseDir != null) {
            val trashDir = File(baseDir, TRASH_DIR_NAME)
            if (trashDir.exists()) {
                trashDir.listFiles { _, name -> name.startsWith("${item.id}_") }?.forEach { tf ->
                    try {
                        val shredded = if (secureShred) {
                            FileShredderUtil.shredFile(tf, onProgress = onShredProgress)
                        } else {
                            false
                        }
                        if (!shredded && tf.exists()) {
                            tf.delete()
                        }
                        if (tf.exists()) {
                            trashCopyFailed = true
                            physicalError = "Failed to remove internal trash copy: ${tf.name}"
                        }
                    } catch (e: Exception) {
                        try { if (tf.exists()) tf.delete() } catch (_: Exception) {}
                        if (tf.exists()) {
                            trashCopyFailed = true
                            physicalError = e.message ?: e.javaClass.simpleName
                        }
                    }
                }
            }
        }

        if (item.path.isNotBlank()) {
            val srcFile = File(item.path)
            if (srcFile.exists()) {
                try {
                    val shredded = if (secureShred && srcFile.canWrite()) {
                        FileShredderUtil.shredFile(srcFile, onProgress = onShredProgress)
                    } else {
                        false
                    }
                    if (!shredded && srcFile.exists()) {
                        srcFile.delete()
                    }
                } catch (e: Exception) {
                    try { if (srcFile.exists()) srcFile.delete() } catch (_: Exception) {}
                    physicalError = physicalError ?: e.message ?: e.javaClass.simpleName
                }
            }
        }

        // Always attempt MediaStore deletion BEFORE deciding success/failure.
        // Under Scoped Storage / FUSE / SD cards, direct File.delete() can fail while
        // ContentResolver.delete() succeeds cleanly.
        val storeResult = deleteFromMediaStoreAndRescanDetailed(
            context = context,
            item = item,
            rethrowRecoverable = rethrowRecoverable
        )

        val srcStillExists = item.path.isNotBlank() && File(item.path).let { it.exists() && it.length() > 0L }
        val trashStillExists = trashCopyFailed || hasLocalTrashBackup(context, item)
        val isMediaStoreBacked = item.id > 0L && item.uri.scheme == ContentResolver.SCHEME_CONTENT
        val mediaStoreRefused = storeResult.securityException != null && storeResult.deletedRows == 0 && (srcStillExists || isMediaStoreBacked)
        val success = !trashStillExists && !srcStillExists && !mediaStoreRefused
        val needsSystemDelete = !success && isMediaStoreBacked && (storeResult.securityException != null || srcStillExists)
        val errorDetail = if (success) {
            null
        } else {
            storeResult.errorMessage
                ?: physicalError
                ?: if (srcStillExists) "File still exists on storage" else "Failed to remove trash item"
        }

        return PurgeResult(
            success = success,
            mediaStoreDeleted = storeResult.deletedRows,
            needsSystemDelete = needsSystemDelete,
            errorDetail = errorDetail
        )
    }

    suspend fun purgePhysicalAndStore(
        context: Context,
        item: MediaItem,
        secureShred: Boolean,
        rethrowRecoverable: Boolean = true
    ): Boolean = purgePhysicalAndStoreDetailed(
        context = context,
        item = item,
        secureShred = secureShred,
        rethrowRecoverable = rethrowRecoverable
    ).success
}
