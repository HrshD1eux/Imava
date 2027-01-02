package com.hrshd1eux.imava.core.util

import android.net.Uri
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.CachePolicy
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import java.io.File

class VaultFetcher(
    private val file: File,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): SourceResult? {
        val resultBuffer: Buffer = withContext(Dispatchers.IO) {
            val decryptedBuffer = Buffer()
            val decryptedOk = try {
                file.inputStream().use { input ->
                    VaultCrypto.decrypt(input, decryptedBuffer.outputStream())
                }
                decryptedBuffer.size > 0L
            } catch (_: Exception) {
                decryptedBuffer.clear()
                false
            }
            if (decryptedOk) {
                decryptedBuffer
            } else {
                // Use a FRESH buffer so partial plaintext from a failed decrypt can NEVER
                // contaminate the legacy unencrypted fallback stream.
                val fallbackBuffer = Buffer()
                val fallbackOk = try {
                    file.inputStream().use { input ->
                        input.copyTo(fallbackBuffer.outputStream())
                    }
                    fallbackBuffer.size > 0L
                } catch (_: Exception) {
                    fallbackBuffer.clear()
                    false
                }
                if (fallbackOk && looksLikeKnownMedia(fallbackBuffer)) {
                    fallbackBuffer
                } else {
                    fallbackBuffer.clear()
                    Buffer()
                }
            }
        }

        if (resultBuffer.size == 0L) return null

        val mimeType = detectMimeType(resultBuffer)
        val imageSource = ImageSource(source = resultBuffer, context = options.context)

        return SourceResult(
            source = imageSource,
            mimeType = mimeType,
            dataSource = DataSource.MEMORY
        )
    }

    private fun looksLikeKnownMedia(buffer: Buffer): Boolean {
        return detectMimeType(buffer) != null
    }

    private fun detectMimeType(buffer: Buffer): String? = when {
        buffer.rangeEquals(0, okio.ByteString.of(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())) -> "image/jpeg"
        buffer.rangeEquals(0, okio.ByteString.of(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte())) -> "image/png"
        buffer.rangeEquals(0, okio.ByteString.of('G'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte())) -> "image/gif"
        buffer.rangeEquals(0, okio.ByteString.of('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte())) -> "image/webp"
        buffer.rangeEquals(0, okio.ByteString.of('B'.code.toByte(), 'M'.code.toByte())) -> "image/bmp"
        buffer.rangeEquals(4, okio.ByteString.of('f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())) -> "image/heif"
        buffer.rangeEquals(0, okio.ByteString.of(0x49.toByte(), 0x49.toByte(), 0x2A.toByte(), 0x00.toByte())) ||
            buffer.rangeEquals(0, okio.ByteString.of(0x4D.toByte(), 0x4D.toByte(), 0x00.toByte(), 0x2A.toByte())) -> "image/tiff"
        else -> null
    }

    companion object {
        internal fun isInternalVaultFile(candidate: File, filesDir: File?): Boolean {
            val path = candidate.path
            if (path.contains("vault_cache") || path.endsWith(".meta")) return false
            val matchesInternalDir = if (filesDir != null) {
                val canonPath = try { candidate.canonicalPath } catch (_: Exception) { candidate.absolutePath }
                val vaultDir = try { File(filesDir, "vault").canonicalPath + File.separator } catch (_: Exception) { null }
                val decoyDir = try { File(filesDir, "decoy_vault").canonicalPath + File.separator } catch (_: Exception) { null }
                (vaultDir != null && canonPath.startsWith(vaultDir)) ||
                    (decoyDir != null && canonPath.startsWith(decoyDir))
            } else {
                false
            }
            return matchesInternalDir ||
                path.contains("/files/vault/") ||
                path.contains("/files/decoy_vault/")
        }

        private fun createForFile(file: File, options: Options): VaultFetcher? {
            if (!file.exists() || !file.isFile) return null
            // Disable all caching so decrypted vault bytes never touch disk or shared memory cache
            val vaultOptions = options.copy(
                diskCachePolicy = CachePolicy.DISABLED,
                memoryCachePolicy = CachePolicy.DISABLED
            )
            return VaultFetcher(file, vaultOptions)
        }
    }

    /**
     * Handles `vault://` URIs directly. Note that Coil's built-in `FileUriMapper` converts
     * `file://` URIs into [File] instances before fetchers run, so [FileFactory] MUST also
     * be registered alongside this factory.
     */
    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val path = data.path ?: return null
            if (path.contains("vault_cache") || path.endsWith(".meta")) return null
            val isVaultScheme = data.scheme == "vault"
            val candidate = File(path)
            if (isVaultScheme || isInternalVaultFile(candidate, options.context.filesDir)) {
                return createForFile(candidate, options)
            }
            return null
        }
    }

    /**
     * Intercepts `file://` vault URIs after Coil's `FileUriMapper` converts them to [File].
     * Without this factory, Coil bypasses [Factory] and feeds raw AES-GCM ciphertext to
     * `FileFetcher` -> `BitmapFactory`, causing every encrypted Vault image to render broken.
     */
    class FileFactory : Fetcher.Factory<File> {
        override fun create(data: File, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (isInternalVaultFile(data, options.context.filesDir)) {
                return createForFile(data, options)
            }
            return null
        }
    }
}
