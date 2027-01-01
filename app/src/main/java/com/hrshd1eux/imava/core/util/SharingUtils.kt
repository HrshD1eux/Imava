package com.hrshd1eux.imava.core.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object SharingUtils {

    private const val STALE_CACHE_TTL_MS = 2L * 60L * 60L * 1000L // 2 hours

    private val EXTENSION_TO_MIME = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "jpe" to "image/jpeg",
        "png" to "image/png",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "avif" to "image/avif",
        "bmp" to "image/bmp",
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/quicktime",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "3gp" to "video/3gpp"
    )

    private val MIME_TO_EXTENSION = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "image/avif" to "avif",
        "image/bmp" to "bmp",
        "video/mp4" to "mp4",
        "video/quicktime" to "mov",
        "video/x-matroska" to "mkv",
        "video/webm" to "webm",
        "video/3gpp" to "3gp"
    )

    private val KNOWN_LOWERCASE_IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp"
    )

    internal fun detectImageMimeFromHeader(header: ByteArray): String? {
        if (header.size < 3) return null
        // JPEG: FF D8 FF
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }
        // GIF: GIF8
        if (header.size >= 4 &&
            header[0] == 0x47.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x38.toByte()
        ) {
            return "image/gif"
        }
        // WebP: RIFF....WEBP
        if (header.size >= 12 &&
            header[0] == 0x52.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
            header[8] == 0x57.toByte() && header[9] == 0x45.toByte() &&
            header[10] == 0x42.toByte() && header[11] == 0x50.toByte()
        ) {
            return "image/webp"
        }
        // BMP: BM
        if (header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()) {
            return "image/bmp"
        }
        // ISO BMFF (HEIC/HEIF/AVIF): ....ftyp<brand>
        if (header.size >= 12 &&
            header[4] == 0x66.toByte() && header[5] == 0x74.toByte() &&
            header[6] == 0x79.toByte() && header[7] == 0x70.toByte()
        ) {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
            return when (brand) {
                "heic", "heix", "hevc", "hevx" -> "image/heic"
                "mif1", "msf1" -> "image/heif"
                "avif", "avis" -> "image/avif"
                else -> null
            }
        }
        return null
    }

    internal fun normalizeMimeType(mimeType: String?, fileName: String? = null): String {
        val raw = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val ext = fileName
            ?.substringAfterLast('/')
            ?.substringBefore('?')
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        val fromExt = EXTENSION_TO_MIME[ext]

        return when {
            raw == "image/jpg" -> "image/jpeg"
            raw.isBlank() || raw == "*/*" || raw == "application/octet-stream" -> fromExt ?: "*/*"
            raw == "image/*" -> if (fromExt?.startsWith("image/") == true) fromExt else "image/*"
            raw == "video/*" -> if (fromExt?.startsWith("video/") == true) fromExt else "video/*"
            else -> raw
        }
    }

    internal fun resolveShareIntentType(mimeTypes: List<String>): String {
        val normalized = mimeTypes.map { normalizeMimeType(it) }
        if (normalized.isEmpty()) return "*/*"
        if (normalized.size == 1) return normalized.first()
        val distinct = normalized.toSet()
        if (distinct.size == 1) return distinct.first()
        return when {
            normalized.all { it.startsWith("image/") } -> "image/*"
            normalized.all { it.startsWith("video/") } -> "video/*"
            else -> "*/*"
        }
    }

    internal fun hasLowercaseKnownImageExtension(path: String): Boolean {
        val rawExt = path.substringAfterLast('/').substringAfterLast('.', "")
        return rawExt.isNotEmpty() && rawExt == rawExt.lowercase(Locale.ROOT) && rawExt in KNOWN_LOWERCASE_IMAGE_EXTENSIONS
    }

    internal fun sanitizeShareFileName(
        index: Int,
        id: Long,
        originalPath: String,
        mimeType: String
    ): String {
        val rawName = originalPath
            .substringAfterLast('/')
            .substringBefore('?')
            .ifBlank { "shared_media" }

        val dotIdx = rawName.lastIndexOf('.')
        val rawBase = if (dotIdx > 0) rawName.substring(0, dotIdx) else rawName
        val rawExt = if (dotIdx > 0) rawName.substring(dotIdx + 1).lowercase(Locale.ROOT) else ""

        val safeBase = rawBase
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .replace(Regex("\\.{2,}"), "_")
            .trim('_', '.')
            .ifBlank { "media" }
            .take(64)

        val expectedExt = MIME_TO_EXTENSION[normalizeMimeType(mimeType)]
        val finalExt = when {
            expectedExt != null && expectedExt != rawExt && !(expectedExt == "jpg" && rawExt == "jpeg") -> expectedExt
            rawExt.isNotEmpty() -> rawExt
            expectedExt != null -> expectedExt
            else -> ""
        }

        return if (finalExt.isNotEmpty()) {
            "${index}_${id}_${safeBase}.${finalExt}"
        } else {
            "${index}_${id}_${safeBase}"
        }
    }

    private fun copyStreamBounded(input: java.io.InputStream, output: java.io.OutputStream) {
        val buf = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buf)
            // Treat 0 bytes read (non-standard, e.g. relaxed test mocks) as EOF to prevent spin loops
            if (read <= 0) break
            output.write(buf, 0, read)
        }
    }

    private fun readHeader(file: File): ByteArray {
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArray(16)
                var read = 0
                while (read < buf.size) {
                    val count = input.read(buf, read, buf.size - read)
                    if (count <= 0) break
                    read += count
                }
                if (read == buf.size) buf else buf.copyOf(read)
            }
        } catch (_: Exception) {
            ByteArray(0)
        }
    }

    private fun openInputStreamForItem(context: Context, item: MediaItem): java.io.InputStream? {
        val preferFile = item.uri.scheme == "file" || item.uri.scheme == null
        val file = File(item.path)
        return if (preferFile) {
            if (file.exists() && file.canRead()) {
                runCatching { FileInputStream(file) }.getOrNull()
            } else {
                null
            } ?: runCatching { context.contentResolver.openInputStream(item.uri) }.getOrNull()
        } else {
            runCatching { context.contentResolver.openInputStream(item.uri) }.getOrNull()
                ?: if (file.exists() && file.canRead()) {
                    runCatching { FileInputStream(file) }.getOrNull()
                } else {
                    null
                }
        }
    }

    suspend fun shareMedia(
        context: Context,
        items: List<MediaItem>,
        privacyMode: SharePrivacyMode = SharePrivacyMode.STRIP_ALL
    ) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext

        // Cleanup stale shared cache folders (> 2 hours so delayed target retries stay valid)
        listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { baseDir ->
            try {
                val parentFolder = File(baseDir, if (baseDir == context.cacheDir) "shared_images" else "shared_media")
                if (parentFolder.exists()) {
                    parentFolder.listFiles()?.forEach { file ->
                        if (file.isDirectory && (System.currentTimeMillis() - file.lastModified() > STALE_CACHE_TTL_MS)) {
                            file.deleteRecursively()
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        var sharedFolderCache: File? = null
        var hasUnstrippedVideoWarning = false

        fun getOrCreateShareFolder(targetBaseDir: File): File {
            return sharedFolderCache ?: File(
                File(
                    targetBaseDir,
                    if (targetBaseDir == context.cacheDir) "shared_images" else "shared_media"
                ).apply { mkdirs() },
                "share_${System.currentTimeMillis()}"
            ).apply { mkdirs() }.also { sharedFolderCache = it }
        }

        val resolvedEntries = items.mapIndexedNotNull { index, item ->
            try {
                val declaredMime = normalizeMimeType(item.mimeType, item.path)
                val isVideo = declaredMime.startsWith("video/") || item is MediaItem.Video || item.mimeType.contains("video", ignoreCase = true)
                val isImage = !isVideo && (declaredMime.startsWith("image/") || item.mimeType.contains("image", ignoreCase = true))
                val wantsSanitization = privacyMode != SharePrivacyMode.FULL_METADATA

                fun resolveDirectUri(): Pair<Uri, String>? {
                    if (item.uri != Uri.EMPTY && item.uri.scheme == "content") {
                        return item.uri to declaredMime
                    }
                    val originalFile = File(item.path)
                    val extensionSafe = !isImage || hasLowercaseKnownImageExtension(item.path)
                    if (originalFile.exists() && originalFile.canRead() && originalFile.length() > 0L && extensionSafe) {
                        try {
                            val fpUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                originalFile
                            )
                            return fpUri to declaredMime
                        } catch (_: Exception) {}
                    }
                    return null
                }

                // 1. FAST ZERO-COPY DIRECT URI for unmodified public media
                if (!item.isHidden && !wantsSanitization) {
                    resolveDirectUri()?.let { return@mapIndexedNotNull it }
                }

                // 2. VIDEO SANITIZATION (MP4/MOV/3GP lossless remux; honest warning & direct fallback if unsupported)
                if (isVideo && wantsSanitization && !item.isHidden) {
                    if (ExifSanitizerUtil.isVideoSanitizableMime(declaredMime)) {
                        val targetBaseDir = context.externalCacheDir ?: context.cacheDir
                        val directSource = File(item.path).takeIf { it.exists() && it.canRead() && it.length() > 0L }
                        var tempStage: File? = null
                        val sourceForRemux = directSource ?: run {
                            val folder = getOrCreateShareFolder(targetBaseDir)
                            val tmp = File(folder, "${index}_${item.id}_video_stage.tmp")
                            val inStream = openInputStreamForItem(context, item)
                            if (inStream != null) {
                                inStream.use { input ->
                                    FileOutputStream(tmp).use { output ->
                                        copyStreamBounded(input, output)
                                        output.flush()
                                    }
                                }
                                if (tmp.exists() && tmp.length() > 0L) {
                                    tempStage = tmp
                                    tmp
                                } else {
                                    tmp.delete()
                                    null
                                }
                            } else {
                                null
                            }
                        }

                        if (sourceForRemux != null) {
                            val folder = getOrCreateShareFolder(targetBaseDir)
                            val cleanName = sanitizeShareFileName(index, item.id, item.path, "video/mp4")
                            val sanitizedFile = File(folder, cleanName)
                            val remuxOk = ExifSanitizerUtil.sanitizeVideo(sourceForRemux, sanitizedFile, privacyMode)
                            tempStage?.delete()
                            if (remuxOk && sanitizedFile.exists() && sanitizedFile.length() > 0L) {
                                val fpUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    sanitizedFile
                                )
                                return@mapIndexedNotNull fpUri to "video/mp4"
                            } else {
                                sanitizedFile.delete()
                            }
                        }
                    }

                    hasUnstrippedVideoWarning = true
                    resolveDirectUri()?.let { return@mapIndexedNotNull it }
                }

                // 3. VAULT DECRYPTION, EXIF SANITIZATION, OR EXTENSION/URI NORMALIZATION:
                // Use externalCacheDir for vault/video items (larger quota for 4K media).
                val targetBaseDir = if (item.isHidden || isVideo) {
                    context.externalCacheDir ?: context.cacheDir
                } else {
                    context.cacheDir
                }
                val sharedFolder = getOrCreateShareFolder(targetBaseDir)

                val stagingFile = File(sharedFolder, "${index}_${item.id}_staging.tmp")
                val inputStream = openInputStreamForItem(context, item) ?: return@mapIndexedNotNull null

                val isAlreadyDecryptedCache = item.uri.path?.let { p ->
                    p.contains("/vault_cache/") && File(p).name.startsWith("decrypted_")
                } == true
                inputStream.use { input ->
                    FileOutputStream(stagingFile).use { output ->
                        if (item.isHidden && !isAlreadyDecryptedCache) {
                            // Do NOT fall back to copying encrypted/partial bytes if GCM decrypt fails.
                            VaultCrypto.decrypt(input, output)
                        } else {
                            copyStreamBounded(input, output)
                        }
                        output.flush()
                    }
                }

                if (!stagingFile.exists() || stagingFile.length() == 0L) {
                    stagingFile.delete()
                    return@mapIndexedNotNull null
                }

                if (isVideo && wantsSanitization) {
                    if (ExifSanitizerUtil.isVideoSanitizableMime(declaredMime)) {
                        val cleanName = sanitizeShareFileName(index, item.id, item.path, "video/mp4")
                        val sanitizedFile = File(sharedFolder, cleanName)
                        if (ExifSanitizerUtil.sanitizeVideo(stagingFile, sanitizedFile, privacyMode)) {
                            stagingFile.delete()
                            val fpUri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                sanitizedFile
                            )
                            return@mapIndexedNotNull fpUri to "video/mp4"
                        } else {
                            sanitizedFile.delete()
                        }
                    }
                    hasUnstrippedVideoWarning = true
                }

                val detectedMime = if (isImage) detectImageMimeFromHeader(readHeader(stagingFile)) else null
                val effectiveMime = detectedMime ?: declaredMime

                val finalName = sanitizeShareFileName(index, item.id, item.path, effectiveMime)
                val targetFile = File(sharedFolder, finalName)
                if (targetFile.exists()) targetFile.delete()
                val shareFile = if (stagingFile.renameTo(targetFile)) targetFile else stagingFile

                if (isImage && ExifSanitizerUtil.isExifWritableMime(effectiveMime)) {
                    when (privacyMode) {
                        SharePrivacyMode.STRIP_ALL -> ExifSanitizerUtil.stripMetadata(shareFile)
                        SharePrivacyMode.FUZZ_LOCATION -> ExifSanitizerUtil.fuzzLocation(shareFile)
                        SharePrivacyMode.FULL_METADATA -> { /* Keep original metadata */ }
                    }
                }

                if (!shareFile.exists() || shareFile.length() == 0L) {
                    shareFile.delete()
                    return@mapIndexedNotNull null
                }

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    shareFile
                )
                uri to effectiveMime
            } catch (e: Throwable) {
                e.printStackTrace()
                null
            }
        }

        // Remove empty staging dir when all items resolved to direct URIs or failed
        sharedFolderCache?.let { dir ->
            if (dir.exists() && dir.listFiles().isNullOrEmpty()) {
                dir.deleteRecursively()
                dir.parentFile?.let { parent ->
                    if (parent.listFiles().isNullOrEmpty()) parent.delete()
                }
            }
        }

        if (resolvedEntries.isEmpty()) {
            withContext(Dispatchers.Main) {
                try {
                    Toast.makeText(
                        context,
                        LocaleHelper.getString(context, R.string.share_prepare_failed_toast, "Could not prepare media for sharing."),
                        Toast.LENGTH_SHORT
                    ).show()
                } catch (_: Exception) {}
            }
            return@withContext
        }

        val uris = resolvedEntries.map { it.first }
        val resolvedType = resolveShareIntentType(resolvedEntries.map { it.second })

        val clip = ClipData("media", arrayOf(resolvedType), ClipData.Item(uris.first())).apply {
            for (i in 1 until uris.size) {
                addItem(ClipData.Item(uris[i]))
            }
        }

        val shareIntent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = resolvedType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                clipData = clip
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = resolvedType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                clipData = clip
            }
        }
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val chooser = Intent.createChooser(
            shareIntent,
            LocaleHelper.getString(context, R.string.chooser_share_media, "Share media")
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context.findActivity() == null) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        withContext(Dispatchers.Main) {
            try {
                if (hasUnstrippedVideoWarning) {
                    try {
                        Toast.makeText(
                            context,
                            LocaleHelper.getString(
                                context,
                                R.string.share_video_metadata_unsupported_toast,
                                "Video metadata cannot be stripped for this format; sharing original video."
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    } catch (_: Exception) {}
                }
                AppLockManager.beginExpectedExternalFlow()
                context.startActivity(chooser)
            } catch (e: Throwable) {
                e.printStackTrace()
            }
        }
    }

    suspend fun shareMedia(
        context: Context,
        items: List<MediaItem>,
        stripMetadata: Boolean
    ) {
        shareMedia(
            context = context,
            items = items,
            privacyMode = if (stripMetadata) SharePrivacyMode.STRIP_ALL else SharePrivacyMode.FULL_METADATA
        )
    }
}
