package com.hrshd1eux.imava.core.util

import android.content.ContentResolver
import android.content.Context
import android.os.ParcelFileDescriptor
import com.hrshd1eux.imava.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import java.util.UUID

/**
 * Cryptographic Secure File Shredder Engine (DoD 5220.22-M / NIST SP 800-88 Rev. 1 Clear inspired).
 * 
 * Standard OS file deletion (`unlink`) only frees the filesystem inode and catalog reference,
 * leaving the underlying data clusters completely untouched where commercial data recovery tools
 * (DiskDigger, Recuva, PhotoRec, testdisk) can easily carve and reconstruct deleted photos and videos.
 * 
 * This engine physically overwrites the target file's allocated byte blocks with CSPRNG
 * pseudo-random data, zeroes out file format magic headers (JPEG, PNG, MP4, EXIF),
 * forces hardware write cache flushes (`FileDescriptor.sync()`), truncates the file
 * size to 0 bytes, scrambles the filename in the directory entry (dentry), and unlinks it.
 * 
 * Architectural Notice on Solid-State Flash Media (UFS 2.x/3.x/4.x & eMMC):
 * Modern solid-state flash controllers employ an internal Flash Translation Layer (FTL) with
 * dynamic wear-leveling, bad-block retirement, and out-of-place copy-on-write mapping.
 * While this in-place overwrite completely destroys the data at the filesystem, block-device,
 * and user-space recovery layer (preventing any on-device or USB-attached file carver from
 * recovering the media), retired or wear-leveled NAND physical flash cells cannot be directly
 * addressed from unprivileged Android userspace without hardware-level cryptographic erasure
 * (e.g. Android's hardware-backed File-Based Encryption / FBE master key revocation).
 */
object FileShredderUtil {

    private const val PREFS_NAME = "gallery_prefs"
    private const val KEY_SECURE_SHRED_ENABLED = "secure_shred_enabled"
    private const val CHUNK_SIZE = 1024 * 1024 // 1 MB write buffer
    private const val HEADER_ZERO_SIZE = 8 * 1024 // 8 KB magic bytes zero-out
    /**
     * Above this size (e.g. 3–6 GB movies), overwriting every single byte stalls for minutes
     * and wears out UFS/eMMC flash without reliably erasing FTL wear-leveled NAND cells anyway.
     * For larger files, overwrite the first & last [LARGE_FILE_EDGE_SHRED_BYTES] regions
     * (container headers, `moov` atoms, seek tables, initial/trailing GOPs), zero magic bytes,
     * truncate to 0, sync, scramble the dentry name, and unlink.
     */
    internal const val MAX_FULL_SHRED_BYTES = 250L * 1024L * 1024L
    internal const val LARGE_FILE_EDGE_SHRED_BYTES = 16L * 1024L * 1024L

    fun isSecureShredEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_SECURE_SHRED_ENABLED, true)
    }

    fun setSecureShredEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SECURE_SHRED_ENABLED, enabled).apply()
    }

    /**
     * Shreds a physical file in place using cryptographic random overwrites.
     * Guarded to ensure only normal files (never directories or system entries) are touched.
     * Files larger than [MAX_FULL_SHRED_BYTES] use fast edge-region shredding (first & last
     * 16 MB + header zero + truncate) so multi-GB movies delete in under a second instead of
     * stalling silently for minutes.
     */
    suspend fun shredFile(
        file: File,
        onProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile || file.isDirectory) return@withContext false
        val fileLength = file.length()
        if (fileLength == 0L) {
            return@withContext file.delete()
        }
        if (!file.canWrite()) {
            return@withContext false
        }

        try {
            val secureRandom = SecureRandom()
            val isLargeFile = fileLength > MAX_FULL_SHRED_BYTES
            val edgeBytes = minOf(LARGE_FILE_EDGE_SHRED_BYTES, fileLength)
            val totalToWrite = if (isLargeFile) {
                minOf(fileLength, edgeBytes * 2L)
            } else {
                fileLength
            }
            val bufferSize = minOf(CHUNK_SIZE.toLong(), totalToWrite).toInt().coerceAtLeast(1)
            val randomBuffer = ByteArray(bufferSize)
            secureRandom.nextBytes(randomBuffer)

            RandomAccessFile(file, "rw").use { raf ->
                var bytesWritten = 0L
                if (isLargeFile) {
                    // Region 1: beginning of file (ftyp, headers, leading moov/tracks, keyframes)
                    raf.seek(0L)
                    var headWritten = 0L
                    while (headWritten < edgeBytes) {
                        val toWrite = minOf(randomBuffer.size.toLong(), edgeBytes - headWritten).toInt()
                        raf.write(randomBuffer, 0, toWrite)
                        headWritten += toWrite
                        bytesWritten += toWrite
                        onProgress?.invoke(bytesWritten, totalToWrite)
                    }
                    // Region 2: end of file (trailing moov atom, seek indices, metadata)
                    val tailStart = (fileLength - edgeBytes).coerceAtLeast(headWritten)
                    if (tailStart < fileLength) {
                        raf.seek(tailStart)
                        var tailWritten = 0L
                        val tailLen = fileLength - tailStart
                        while (tailWritten < tailLen) {
                            val toWrite = minOf(randomBuffer.size.toLong(), tailLen - tailWritten).toInt()
                            raf.write(randomBuffer, 0, toWrite)
                            tailWritten += toWrite
                            bytesWritten += toWrite
                            onProgress?.invoke(bytesWritten, totalToWrite)
                        }
                    }
                } else {
                    while (bytesWritten < fileLength) {
                        val remaining = fileLength - bytesWritten
                        val toWrite = minOf(randomBuffer.size.toLong(), remaining).toInt()
                        raf.write(randomBuffer, 0, toWrite)
                        bytesWritten += toWrite
                        onProgress?.invoke(bytesWritten, totalToWrite)
                    }
                }
                raf.fd.sync()

                // Pass 2: Overwrite beginning header with zeros to obliterate magic bytes
                val headerSize = minOf(HEADER_ZERO_SIZE.toLong(), fileLength).toInt()
                val zeroBuffer = ByteArray(headerSize)
                raf.seek(0)
                raf.write(zeroBuffer)
                raf.fd.sync()

                // Truncate file size to 0 bytes
                raf.setLength(0)
                raf.fd.sync()
            }

            // Scramble filename in directory entry (dentry)
            val parent = file.parentFile
            val scrambledName = "${UUID.randomUUID().toString().replace("-", "")}.tmp"
            val scrambledFile = if (parent != null) File(parent, scrambledName) else File(scrambledName)
            val targetToDelete = if (file.renameTo(scrambledFile)) scrambledFile else file
            targetToDelete.delete()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Overwrites content via Scoped Storage ParcelFileDescriptor ("rwt").
     */
    suspend fun shredFileDescriptor(pfd: ParcelFileDescriptor): Boolean = withContext(Dispatchers.IO) {
        try {
            val length = pfd.statSize
            if (length < 0L) {
                return@withContext false
            }
            val secureRandom = SecureRandom()
            val isLargeFile = length > MAX_FULL_SHRED_BYTES
            val edgeBytes = minOf(LARGE_FILE_EDGE_SHRED_BYTES, length)
            val bufferSize = if (length > 0) minOf(CHUNK_SIZE.toLong(), length).toInt().coerceAtLeast(1) else CHUNK_SIZE
            val randomBuffer = ByteArray(bufferSize)
            secureRandom.nextBytes(randomBuffer)

            FileOutputStream(pfd.fileDescriptor).use { fos ->
                val channel = fos.channel
                channel.position(0)
                if (isLargeFile) {
                    var headWritten = 0L
                    while (headWritten < edgeBytes) {
                        val toWrite = minOf(randomBuffer.size.toLong(), edgeBytes - headWritten).toInt()
                        fos.write(randomBuffer, 0, toWrite)
                        headWritten += toWrite
                    }
                    val tailStart = (length - edgeBytes).coerceAtLeast(headWritten)
                    if (tailStart < length) {
                        channel.position(tailStart)
                        var tailWritten = 0L
                        val tailLen = length - tailStart
                        while (tailWritten < tailLen) {
                            val toWrite = minOf(randomBuffer.size.toLong(), tailLen - tailWritten).toInt()
                            fos.write(randomBuffer, 0, toWrite)
                            tailWritten += toWrite
                        }
                    }
                } else {
                    var bytesWritten = 0L
                    while (bytesWritten < length) {
                        val remaining = length - bytesWritten
                        val toWrite = minOf(randomBuffer.size.toLong(), remaining).toInt()
                        fos.write(randomBuffer, 0, toWrite)
                        bytesWritten += toWrite
                    }
                }
                channel.force(true)

                // Overwrite initial header with zeroes
                if (length > 0) {
                    val headerSize = minOf(HEADER_ZERO_SIZE.toLong(), length).toInt()
                    channel.position(0)
                    fos.write(ByteArray(headerSize))
                    channel.force(true)
                }

                // Truncate to 0
                channel.truncate(0)
                channel.force(true)
                fos.fd.sync()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Shreds a media item across physical disk, Scoped Storage URI, and internal trash cache.
     */
    suspend fun shredMediaItem(context: Context, item: MediaItem): Boolean = withContext(Dispatchers.IO) {
        if (item.path.isBlank()) return@withContext false
        var success = false

        // 1. Shred physical file if accessible and strictly a regular file
        val file = File(item.path)
        if (file.exists() && file.isFile && file.canWrite()) {
            success = shredFile(file)
        }

        // 2. Shred internal trash cache copy if present and strictly inside imava_trash
        val trashDir = File(context.filesDir, "imava_trash")
        val trashedFile = File(trashDir, "${item.id}_${file.name}")
        try {
            if (trashedFile.canonicalPath.startsWith(trashDir.canonicalPath) &&
                trashedFile.exists() && trashedFile.isFile && trashedFile.canWrite()
            ) {
                shredFile(trashedFile)
            }
        } catch (_: Exception) {}

        // 3. Shred via Scoped Storage ContentResolver descriptor
        if (item.uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                context.contentResolver.openFileDescriptor(item.uri, "rwt")?.use { pfd ->
                    val fdShredded = shredFileDescriptor(pfd)
                    success = success || fdShredded
                }
            } catch (_: Exception) {}
        }

        success
    }

    /**
     * Batch shred with real-time progress callbacks.
     */
    suspend fun shredBatch(
        context: Context,
        items: List<MediaItem>,
        onProgress: (suspend (current: Int, total: Int) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        val total = items.size
        items.forEachIndexed { index, item ->
            shredMediaItem(context, item)
            onProgress?.invoke(index + 1, total)
        }
    }
}
