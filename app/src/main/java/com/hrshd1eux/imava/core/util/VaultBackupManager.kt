package com.hrshd1eux.imava.core.util

import android.content.Context
import com.hrshd1eux.imava.R
import com.hrshd1eux.imava.data.database.GalleryDatabase
import com.hrshd1eux.imava.data.database.MediaMetadataEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultBackupManager {

    private val MAGIC_HEADER_V1 = "IMAVABAK".toByteArray(Charsets.UTF_8)
    private val MAGIC_HEADER_V2 = "IMAVABK2".toByteArray(Charsets.UTF_8)
    private const val PBKDF2_ITERATIONS = 250_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128
    private const val TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8
    private const val STREAM_CHUNK_SIZE = 64 * 1024 // 64 KB constant-heap streaming chunks

    data class BackupResult(val success: Boolean, val itemsCount: Int, val message: String)

    private fun localizedContext(context: Context): Context {
        return try {
            LocaleHelper.localizedContext(context)
        } catch (_: Exception) {
            context
        }
    }

    private fun localizedMessage(
        locCtx: Context,
        resId: Int,
        fallback: String,
        vararg formatArgs: Any
    ): String {
        return try {
            val resolved = if (formatArgs.isEmpty()) {
                locCtx.getString(resId)
            } else {
                locCtx.getString(resId, *formatArgs)
            }
            resolved.takeIf { it.isNotBlank() } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun deriveBackupKey(passphrase: CharArray, salt: ByteArray): SecretKey {
        val keySpec = PBEKeySpec(passphrase, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val secretKeyFactory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val keyBytes = secretKeyFactory.generateSecret(keySpec).encoded
            try {
                SecretKeySpec(keyBytes, "AES")
            } finally {
                keyBytes.fill(0)
            }
        } finally {
            keySpec.clearPassword()
        }
    }

    private fun deriveChunkNonce(baseNonce: ByteArray, chunkIndex: Long): ByteArray {
        val nonce = baseNonce.copyOf()
        for (b in 0 until 8) {
            val shift = (7 - b) * 8
            nonce[4 + b] = (nonce[4 + b].toInt() xor ((chunkIndex ushr shift).toInt() and 0xFF)).toByte()
        }
        return nonce
    }

    private fun buildChunkAad(chunkIndex: Long, isFinal: Boolean): ByteArray {
        val aad = ByteArray(9)
        for (b in 0 until 8) {
            val shift = (7 - b) * 8
            aad[b] = ((chunkIndex ushr shift) and 0xFFL).toByte()
        }
        aad[8] = if (isFinal) 1 else 0
        return aad
    }

    /**
     * Wraps a ZipOutputStream with authenticated 64 KB AES-256-GCM chunks so multi-GB vaults
     * export safely with ~64 KB heap while binding chunk order and final EOF against tampering.
     */
    private class ChunkedGcmOutputStream(
        target: OutputStream,
        private val secretKey: SecretKey,
        private val baseNonce: ByteArray
    ) : OutputStream() {
        private val dataOut = DataOutputStream(target)
        private val buffer = ByteArray(STREAM_CHUNK_SIZE)
        private var buffered = 0
        private var chunkIndex = 0L
        private var closed = false

        override fun write(b: Int) {
            if (closed) throw IOException("Stream closed")
            buffer[buffered++] = b.toByte()
            if (buffered == buffer.size) {
                emitChunk(isFinal = false)
            }
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (closed) throw IOException("Stream closed")
            if (len == 0) return
            var srcOff = off
            var remaining = len
            while (remaining > 0) {
                val space = buffer.size - buffered
                val toCopy = minOf(space, remaining)
                System.arraycopy(b, srcOff, buffer, buffered, toCopy)
                buffered += toCopy
                srcOff += toCopy
                remaining -= toCopy
                if (buffered == buffer.size) {
                    emitChunk(isFinal = false)
                }
            }
        }

        private fun emitChunk(isFinal: Boolean) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val nonce = deriveChunkNonce(baseNonce, chunkIndex)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, nonce))
            cipher.updateAAD(buildChunkAad(chunkIndex, isFinal))
            val encrypted = cipher.doFinal(buffer, 0, buffered)
            dataOut.writeByte(if (isFinal) 1 else 0)
            dataOut.writeInt(encrypted.size)
            dataOut.write(encrypted)
            chunkIndex++
            buffered = 0
        }

        override fun flush() {
            if (!closed) {
                dataOut.flush()
            }
        }

        override fun close() {
            if (closed) return
            try {
                emitChunk(isFinal = true)
                dataOut.flush()
            } finally {
                closed = true
                buffer.fill(0)
                dataOut.close()
            }
        }
    }

    private class ChunkedGcmInputStream(
        source: InputStream,
        private val secretKey: SecretKey,
        private val baseNonce: ByteArray
    ) : InputStream() {
        private val dataIn = DataInputStream(source)
        private var plainChunk = ByteArray(0)
        private var plainPos = 0
        private var chunkIndex = 0L
        private var eofReached = false

        override fun read(): Int {
            val single = ByteArray(1)
            val count = read(single, 0, 1)
            return if (count == -1) -1 else (single[0].toInt() and 0xFF)
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            while (plainPos >= plainChunk.size) {
                if (eofReached) return -1
                if (!readNextChunk()) return -1
            }
            val avail = plainChunk.size - plainPos
            val toCopy = minOf(avail, len)
            System.arraycopy(plainChunk, plainPos, b, off, toCopy)
            plainPos += toCopy
            return toCopy
        }

        private fun readNextChunk(): Boolean {
            val flag = dataIn.read()
            if (flag == -1) {
                throw AEADBadTagException("Backup stream ended without authenticated EOF marker.")
            }
            if (flag != 0 && flag != 1) {
                throw IOException("Corrupt backup chunk marker.")
            }
            val isFinal = (flag == 1)
            val cipherLen = dataIn.readInt()
            if (cipherLen < TAG_LENGTH_BYTES || cipherLen > STREAM_CHUNK_SIZE + TAG_LENGTH_BYTES) {
                throw IOException("Invalid encrypted chunk size: $cipherLen")
            }
            val cipherBytes = ByteArray(cipherLen)
            dataIn.readFully(cipherBytes)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val nonce = deriveChunkNonce(baseNonce, chunkIndex)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, nonce))
            cipher.updateAAD(buildChunkAad(chunkIndex, isFinal))
            plainChunk = cipher.doFinal(cipherBytes)
            plainPos = 0
            chunkIndex++
            if (isFinal) {
                eofReached = true
                // Reject unexpected garbage trailing after the authenticated final chunk
                if (dataIn.read() != -1) {
                    throw AEADBadTagException("Unexpected trailing bytes after authenticated backup EOF.")
                }
            }
            return plainChunk.isNotEmpty() || !eofReached
        }

        /**
         * ZipInputStream may stop right after reading the ZIP central directory terminator,
         * before consuming the trailing empty 0x01 EOF chunk. Drain remaining chunks to verify full authentication.
         */
        fun verifyAuthenticatedEof() {
            while (!eofReached) {
                readNextChunk()
            }
        }

        override fun close() {
            plainChunk.fill(0)
            dataIn.close()
        }
    }

    private class NonClosingOutputStream(target: OutputStream) : FilterOutputStream(target) {
        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
        }

        override fun close() {
            out.flush()
        }
    }

    private class NonClosingInputStream(source: InputStream) : FilterInputStream(source) {
        override fun close() {
            // Keep underlying ZipInputStream positioned for subsequent entries
        }
    }

    private fun sanitizeField(value: String): String {
        return value.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
    }

    private fun serializeManifest(entities: List<MediaMetadataEntity>): String {
        val sb = StringBuilder()
        entities.forEach { entity ->
            sb.append(entity.mediaId).append('\t')
                .append(sanitizeField(entity.originalPath)).append('\t')
                .append(sanitizeField(entity.vaultPath)).append('\t')
                .append(sanitizeField(entity.mimeType)).append('\t')
                .append(entity.dateTaken).append('\t')
                .append(entity.size).append('\t')
                .append(entity.width).append('\t')
                .append(entity.height).append('\t')
                .append(entity.bucketId).append('\t')
                .append(sanitizeField(entity.bucketName)).append('\t')
                .append(entity.durationMs).append('\t')
                .append(entity.isFavorite).append('\t')
                .append(sanitizeField(entity.tags)).append('\n')
        }
        return sb.toString()
    }

    private fun resolveSourceVaultFile(vaultDir: File, entity: MediaMetadataEntity): File? {
        val byId = File(vaultDir, "vault_${entity.mediaId}")
        if (byId.exists() && byId.isFile) return byId
        if (entity.vaultPath.isNotBlank()) {
            val byPath = File(entity.vaultPath)
            // Keep Main Vault exports scoped to Main Vault (never leak Decoy Vault items into main backups).
            if (byPath.exists() && byPath.isFile && !entity.vaultPath.contains("decoy_vault")) {
                return byPath
            }
        }
        return null
    }

    private fun writeLocalMetaSidecar(vaultFile: File, entity: MediaMetadataEntity) {
        val metaFile = File(vaultFile.absolutePath + ".meta")
        try {
            val props = Properties().apply {
                setProperty("mediaId", entity.mediaId.toString())
                setProperty("isFavorite", entity.isFavorite.toString())
                setProperty("isHidden", entity.isHidden.toString())
                setProperty("isTrashed", entity.isTrashed.toString())
                setProperty("originalPath", entity.originalPath)
                setProperty("vaultPath", entity.vaultPath)
                setProperty("mimeType", entity.mimeType)
                setProperty("dateTaken", entity.dateTaken.toString())
                setProperty("size", entity.size.toString())
                setProperty("width", entity.width.toString())
                setProperty("height", entity.height.toString())
                setProperty("bucketId", entity.bucketId.toString())
                setProperty("bucketName", entity.bucketName)
                setProperty("durationMs", entity.durationMs.toString())
                setProperty("tags", entity.tags)
            }
            val bytesOut = ByteArrayOutputStream()
            props.store(bytesOut, "Vault Metadata Sidecar")
            FileOutputStream(metaFile).use { out ->
                VaultCrypto.encrypt(ByteArrayInputStream(bytesOut.toByteArray()), out)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private suspend fun allocateNonCollidingVaultId(
        preferredId: Long,
        vaultDir: File,
        database: GalleryDatabase,
        reservedIds: MutableSet<Long>
    ): Long {
        fun idTaken(candidate: Long): Boolean {
            if (candidate in reservedIds) return true
            if (File(vaultDir, "vault_$candidate").exists()) return true
            return false
        }

        if (!idTaken(preferredId) && database.metadataDao().getMetadataForMedia(preferredId) == null) {
            reservedIds.add(preferredId)
            return preferredId
        }

        var candidate = -kotlin.math.abs(System.currentTimeMillis() * 1000L + kotlin.random.Random.nextLong(1, 1000))
        while (candidate == 0L || idTaken(candidate) || database.metadataDao().getMetadataForMedia(candidate) != null) {
            candidate -= 1L
        }
        reservedIds.add(candidate)
        return candidate
    }

    suspend fun exportVaultBackup(
        context: Context,
        database: GalleryDatabase,
        targetOutputStream: OutputStream,
        passphrase: CharArray
    ): BackupResult = withContext(Dispatchers.IO) {
        val locCtx = localizedContext(context)
        try {
            val vaultDir = File(context.filesDir, "vault")
            if (!vaultDir.exists()) {
                return@withContext BackupResult(
                    false,
                    0,
                    localizedMessage(locCtx, R.string.vault_backup_no_dir, "No vault directory found on this device.")
                )
            }

            val hiddenEntities = database.metadataDao().getHiddenMetadata()
                .filter { !it.vaultPath.contains("decoy_vault") }
            if (hiddenEntities.isEmpty()) {
                return@withContext BackupResult(
                    false,
                    0,
                    localizedMessage(locCtx, R.string.vault_backup_empty, "Vault is empty. Nothing to export.")
                )
            }

            val random = SecureRandom()
            val salt = ByteArray(SALT_LENGTH_BYTES).apply { random.nextBytes(this) }
            val baseNonce = ByteArray(IV_LENGTH_BYTES).apply { random.nextBytes(this) }
            val secretKey = deriveBackupKey(passphrase, salt)

            var exportedCount = 0
            val exportedEntities = mutableListOf<MediaMetadataEntity>()

            targetOutputStream.use { rawOut ->
                rawOut.write(MAGIC_HEADER_V2)
                rawOut.write(salt)
                rawOut.write(baseNonce)
                rawOut.flush()

                ChunkedGcmOutputStream(rawOut, secretKey, baseNonce).use { gcmOut ->
                    ZipOutputStream(gcmOut).use { zipOut ->
                        // Decrypt each AndroidKeyStore-bound vault payload into portable plaintext
                        // inside the PBKDF2+AES-GCM backup stream so restore works on any device.
                        for (entity in hiddenEntities) {
                            val vaultFile = resolveSourceVaultFile(vaultDir, entity) ?: continue
                            zipOut.putNextEntry(ZipEntry("files/vault_${entity.mediaId}"))
                            FileInputStream(vaultFile).use { fileIn ->
                                VaultCrypto.decrypt(fileIn, NonClosingOutputStream(zipOut))
                            }
                            zipOut.closeEntry()
                            exportedEntities.add(entity)
                            exportedCount++
                        }

                        if (exportedCount == 0) {
                            throw IllegalStateException("No readable vault media files found to export.")
                        }

                        zipOut.putNextEntry(ZipEntry("manifest.tsv"))
                        zipOut.write(serializeManifest(exportedEntities).toByteArray(Charsets.UTF_8))
                        zipOut.closeEntry()
                    }
                }
            }

            BackupResult(
                true,
                exportedCount,
                localizedMessage(
                    locCtx,
                    R.string.vault_backup_exported_fmt,
                    "Successfully exported $exportedCount vault items.",
                    exportedCount
                )
            )
        } catch (e: Exception) {
            e.printStackTrace()
            val errMsg = e.localizedMessage ?: e.javaClass.simpleName
            BackupResult(
                false,
                0,
                localizedMessage(
                    locCtx,
                    R.string.vault_backup_export_failed_fmt,
                    "Export failed: $errMsg",
                    errMsg
                )
            )
        }
    }

    suspend fun restoreVaultBackup(
        context: Context,
        database: GalleryDatabase,
        inputStream: InputStream,
        passphrase: CharArray
    ): BackupResult = withContext(Dispatchers.IO) {
        val locCtx = localizedContext(context)
        val bufferedInput = BufferedInputStream(inputStream)
        val vaultDir = File(context.filesDir, "vault").apply { mkdirs() }
        val tempFilesToClean = mutableListOf<File>()

        try {
            bufferedInput.use { stream ->
                val header = ByteArray(MAGIC_HEADER_V2.size)
                val headerRead = readExact(stream, header)
                if (headerRead < header.size) {
                    return@withContext BackupResult(
                        false,
                        0,
                        localizedMessage(locCtx, R.string.vault_backup_corrupt_file, "Invalid or corrupted backup file.")
                    )
                }

                when {
                    header.contentEquals(MAGIC_HEADER_V2) -> {
                        restoreV2PortableBackup(locCtx, vaultDir, database, stream, passphrase, tempFilesToClean)
                    }
                    header.contentEquals(MAGIC_HEADER_V1) -> {
                        restoreV1LegacyBackup(locCtx, vaultDir, database, stream, passphrase, tempFilesToClean)
                    }
                    else -> {
                        BackupResult(
                            false,
                            0,
                            localizedMessage(locCtx, R.string.vault_backup_invalid_container, "Not a valid .imava backup container.")
                        )
                    }
                }
            }
        } catch (e: Exception) {
            tempFilesToClean.forEach { runCatching { it.delete() } }
            e.printStackTrace()
            val errMsg = e.localizedMessage ?: e.javaClass.simpleName
            BackupResult(
                false,
                0,
                localizedMessage(
                    locCtx,
                    R.string.vault_backup_restore_failed_fmt,
                    "Restore failed: $errMsg",
                    errMsg
                )
            )
        }
    }

    private fun readExact(stream: InputStream, dst: ByteArray): Int {
        var total = 0
        while (total < dst.size) {
            val count = stream.read(dst, total, dst.size - total)
            if (count == -1) break
            total += count
        }
        return total
    }

    private fun parseSafeMediaFileId(entryName: String): Long? {
        if (!entryName.startsWith("files/vault_") || entryName.contains("..") || entryName.endsWith(".meta")) {
            return null
        }
        val suffix = entryName.removePrefix("files/vault_")
        return suffix.toLongOrNull()
    }

    private fun parseManifestLines(lines: List<String>): List<MediaMetadataEntity> {
        val result = mutableListOf<MediaMetadataEntity>()
        for (line in lines) {
            val parts = line.split('\t')
            if (parts.isEmpty()) continue
            val mediaId = parts[0].toLongOrNull() ?: continue
            result.add(
                MediaMetadataEntity(
                    mediaId = mediaId,
                    isFavorite = parts.getOrElse(11) { "false" }.toBoolean(),
                    isHidden = true,
                    isTrashed = false,
                    trashTime = 0L,
                    originalPath = parts.getOrElse(1) { "" },
                    vaultPath = parts.getOrElse(2) { "" },
                    mimeType = parts.getOrElse(3) { "image/jpeg" },
                    dateTaken = parts.getOrElse(4) { System.currentTimeMillis().toString() }.toLongOrNull() ?: System.currentTimeMillis(),
                    size = parts.getOrElse(5) { "0" }.toLongOrNull() ?: 0L,
                    width = parts.getOrElse(6) { "0" }.toIntOrNull() ?: 0,
                    height = parts.getOrElse(7) { "0" }.toIntOrNull() ?: 0,
                    bucketId = parts.getOrElse(8) { "0" }.toLongOrNull() ?: 0L,
                    bucketName = parts.getOrElse(9) { "" },
                    durationMs = parts.getOrElse(10) { "0" }.toLongOrNull() ?: 0L,
                    tags = parts.getOrElse(12) { "" }
                )
            )
        }
        return result
    }

    private suspend fun restoreV2PortableBackup(
        locCtx: Context,
        vaultDir: File,
        database: GalleryDatabase,
        stream: InputStream,
        passphrase: CharArray,
        tempFilesToClean: MutableList<File>
    ): BackupResult {
        val salt = ByteArray(SALT_LENGTH_BYTES)
        val baseNonce = ByteArray(IV_LENGTH_BYTES)
        if (readExact(stream, salt) < SALT_LENGTH_BYTES || readExact(stream, baseNonce) < IV_LENGTH_BYTES) {
            return BackupResult(
                false,
                0,
                localizedMessage(locCtx, R.string.vault_backup_corrupt_file, "Invalid or corrupted backup file.")
            )
        }

        val secretKey = deriveBackupKey(passphrase, salt)
        val stagedEncryptedFiles = linkedMapOf<Long, File>()
        val manifestLines = mutableListOf<String>()
        val batchSuffix = System.currentTimeMillis()

        try {
            ChunkedGcmInputStream(stream, secretKey, baseNonce).use { gcmIn ->
                ZipInputStream(gcmIn).use { zipIn ->
                    var entry = zipIn.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (name == "manifest.tsv") {
                            val reader = NonClosingInputStream(zipIn).bufferedReader(Charsets.UTF_8)
                            var line = reader.readLine()
                            while (line != null) {
                                if (line.isNotBlank()) manifestLines.add(line)
                                line = reader.readLine()
                            }
                        } else {
                            val entryMediaId = parseSafeMediaFileId(name)
                            if (entryMediaId != null) {
                                val stagedFile = File(vaultDir, ".restore_${batchSuffix}_${entryMediaId}.tmp")
                                tempFilesToClean.add(stagedFile)
                                // Re-encrypt plaintext entry immediately using target device's AndroidKeyStore key
                                FileOutputStream(stagedFile).use { fileOut ->
                                    VaultCrypto.encrypt(NonClosingInputStream(zipIn), fileOut)
                                }
                                stagedEncryptedFiles[entryMediaId] = stagedFile
                            }
                        }
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                    }
                }
                gcmIn.verifyAuthenticatedEof()
            }
        } catch (e: AEADBadTagException) {
            tempFilesToClean.forEach { runCatching { it.delete() } }
            return BackupResult(
                false,
                0,
                localizedMessage(locCtx, R.string.vault_backup_wrong_pass, "Incorrect password or corrupt backup file.")
            )
        } catch (e: EOFException) {
            tempFilesToClean.forEach { runCatching { it.delete() } }
            return BackupResult(
                false,
                0,
                localizedMessage(locCtx, R.string.vault_backup_corrupt_file, "Invalid or corrupted backup file.")
            )
        }

        val manifestEntities = parseManifestLines(manifestLines).associateBy { it.mediaId }
        val reservedIds = mutableSetOf<Long>()
        var restoredCount = 0

        for ((origId, stagedFile) in stagedEncryptedFiles) {
            if (!stagedFile.exists()) continue
            val targetId = allocateNonCollidingVaultId(origId, vaultDir, database, reservedIds)
            val finalVaultFile = File(vaultDir, "vault_$targetId")
            if (!stagedFile.renameTo(finalVaultFile)) {
                stagedFile.copyTo(finalVaultFile, overwrite = true)
                stagedFile.delete()
            }
            tempFilesToClean.remove(stagedFile)

            val baseMeta = manifestEntities[origId]
            val finalEntity = (baseMeta ?: MediaMetadataEntity(mediaId = targetId, isHidden = true)).copy(
                mediaId = targetId,
                isHidden = true,
                isTrashed = false,
                trashTime = 0L,
                vaultPath = finalVaultFile.absolutePath,
                size = baseMeta?.size?.takeIf { it > 0L } ?: finalVaultFile.length()
            )
            writeLocalMetaSidecar(finalVaultFile, finalEntity)
            database.metadataDao().insertOrUpdate(finalEntity)
            restoredCount++
        }

        return BackupResult(
            true,
            restoredCount,
            localizedMessage(
                locCtx,
                R.string.vault_backup_restored_fmt,
                "Successfully restored $restoredCount items into Vault.",
                restoredCount
            )
        )
    }

    private suspend fun restoreV1LegacyBackup(
        locCtx: Context,
        vaultDir: File,
        database: GalleryDatabase,
        stream: InputStream,
        passphrase: CharArray,
        tempFilesToClean: MutableList<File>
    ): BackupResult {
        val remaining = stream.readBytes()
        if (remaining.size < SALT_LENGTH_BYTES + IV_LENGTH_BYTES + TAG_LENGTH_BYTES) {
            return BackupResult(
                false,
                0,
                localizedMessage(locCtx, R.string.vault_backup_corrupt_file, "Invalid or corrupted backup file.")
            )
        }

        val salt = remaining.copyOfRange(0, SALT_LENGTH_BYTES)
        val iv = remaining.copyOfRange(SALT_LENGTH_BYTES, SALT_LENGTH_BYTES + IV_LENGTH_BYTES)
        val ciphertext = remaining.copyOfRange(SALT_LENGTH_BYTES + IV_LENGTH_BYTES, remaining.size)
        val secretKey = deriveBackupKey(passphrase, salt)

        val decryptedZipBytes = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            return BackupResult(
                false,
                0,
                localizedMessage(locCtx, R.string.vault_backup_wrong_pass, "Incorrect password or corrupt backup file.")
            )
        }

        val stagedFiles = linkedMapOf<Long, File>()
        val manifestLines = mutableListOf<String>()
        val batchSuffix = System.currentTimeMillis()

        ZipInputStream(ByteArrayInputStream(decryptedZipBytes)).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                val name = entry.name
                if (name == "manifest.tsv") {
                    val reader = NonClosingInputStream(zipIn).bufferedReader(Charsets.UTF_8)
                    var line = reader.readLine()
                    while (line != null) {
                        if (line.isNotBlank()) manifestLines.add(line)
                        line = reader.readLine()
                    }
                } else {
                    val origId = parseSafeMediaFileId(name)
                    if (origId != null) {
                        val staged = File(vaultDir, ".restore_v1_${batchSuffix}_${origId}.tmp")
                        tempFilesToClean.add(staged)
                        FileOutputStream(staged).use { out ->
                            NonClosingInputStream(zipIn).copyTo(out)
                        }
                        stagedFiles[origId] = staged
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }

        // Verify legacy v1 payloads can actually be decrypted by this device's KeyStore before committing
        val drainOut = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {}
        }
        try {
            for (staged in stagedFiles.values) {
                FileInputStream(staged).use { input ->
                    VaultCrypto.decrypt(input, drainOut)
                }
            }
        } catch (_: Exception) {
            tempFilesToClean.forEach { runCatching { it.delete() } }
            return BackupResult(
                false,
                0,
                localizedMessage(
                    locCtx,
                    R.string.vault_backup_legacy_incompatible,
                    "This legacy backup is bound to another device's hardware key and cannot be restored here. Re-export on the original device."
                )
            )
        }

        val manifestEntities = parseManifestLines(manifestLines).associateBy { it.mediaId }
        val reservedIds = mutableSetOf<Long>()
        var restoredCount = 0

        for ((origId, stagedFile) in stagedFiles) {
            val targetId = allocateNonCollidingVaultId(origId, vaultDir, database, reservedIds)
            val finalVaultFile = File(vaultDir, "vault_$targetId")
            if (!stagedFile.renameTo(finalVaultFile)) {
                stagedFile.copyTo(finalVaultFile, overwrite = true)
                stagedFile.delete()
            }
            tempFilesToClean.remove(stagedFile)

            val baseMeta = manifestEntities[origId]
            val finalEntity = (baseMeta ?: MediaMetadataEntity(mediaId = targetId, isHidden = true)).copy(
                mediaId = targetId,
                isHidden = true,
                isTrashed = false,
                trashTime = 0L,
                vaultPath = finalVaultFile.absolutePath
            )
            writeLocalMetaSidecar(finalVaultFile, finalEntity)
            database.metadataDao().insertOrUpdate(finalEntity)
            restoredCount++
        }

        return BackupResult(
            true,
            restoredCount,
            localizedMessage(
                locCtx,
                R.string.vault_backup_restored_fmt,
                "Successfully restored $restoredCount items into Vault.",
                restoredCount
            )
        )
    }
}
