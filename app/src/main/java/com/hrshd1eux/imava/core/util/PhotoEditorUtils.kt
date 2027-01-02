package com.hrshd1eux.imava.core.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF

object PhotoEditorUtils {

    fun transformBitmap(
        source: Bitmap,
        rotationDegrees: Float = 0f,
        flipHorizontal: Boolean = false,
        flipVertical: Boolean = false,
        cropRect: RectF? = null,
        brightnessOffset: Float = 0f, // Range: -100 to 100
        contrast: Float = 1.0f,       // Range: 0.5 to 2.0
        saturation: Float = 1.0f,     // Range: 0.0 to 2.0
        warmth: Float = 0f,           // Range: -50 to 50
        preset: String = "none"       // "none", "bw", "sepia", "sunset", "cool", "vivid"
    ): Bitmap {
        val matrix = Matrix()

        val sx = if (flipHorizontal) -1f else 1f
        val sy = if (flipVertical) -1f else 1f
        if (flipHorizontal || flipVertical) {
            matrix.postScale(sx, sy)
        }

        if (rotationDegrees % 360f != 0f) {
            matrix.postRotate(rotationDegrees)
        }

        // Apply matrix transformation to source bitmap
        var intermediate = if (!matrix.isIdentity) {
            Bitmap.createBitmap(
                source,
                0,
                0,
                source.width,
                source.height,
                matrix,
                true
            )
        } else {
            source.copy(source.config ?: Bitmap.Config.ARGB_8888, true)
        }

        if (cropRect != null && cropRect.width() > 0 && cropRect.height() > 0) {
            val left = (cropRect.left * intermediate.width).toInt().coerceIn(0, intermediate.width - 1)
            val top = (cropRect.top * intermediate.height).toInt().coerceIn(0, intermediate.height - 1)
            val right = (cropRect.right * intermediate.width).toInt().coerceIn(left + 1, intermediate.width)
            val bottom = (cropRect.bottom * intermediate.height).toInt().coerceIn(top + 1, intermediate.height)
            
            val cropWidth = right - left
            val cropHeight = bottom - top

            if (cropWidth > 0 && cropHeight > 0) {
                val cropped = Bitmap.createBitmap(intermediate, left, top, cropWidth, cropHeight)
                intermediate = cropped
            }
        }

        val hasColorAdjustment = brightnessOffset != 0f || contrast != 1.0f || saturation != 1.0f || warmth != 0f || preset != "none"
        if (hasColorAdjustment) {
            val result = Bitmap.createBitmap(intermediate.width, intermediate.height, intermediate.config ?: Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            val colorMatrix = buildColorMatrix(brightnessOffset, contrast, saturation, warmth, preset)
            paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
            canvas.drawBitmap(intermediate, 0f, 0f, paint)

            return result
        }

        return intermediate
    }

    fun buildColorMatrix(
        brightness: Float,
        contrast: Float,
        saturation: Float,
        warmth: Float,
        preset: String
    ): ColorMatrix {
        val finalMatrix = ColorMatrix()

        when (preset) {
            "bw" -> {
                val bw = ColorMatrix()
                bw.setSaturation(0f)
                finalMatrix.postConcat(bw)
            }
            "sepia" -> {
                val sepia = ColorMatrix(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f,     0f,     0f,     1f, 0f
                    )
                )
                finalMatrix.postConcat(sepia)
            }
            "sunset" -> {
                val sunset = ColorMatrix(
                    floatArrayOf(
                        1.15f, 0f, 0f, 0f, 15f,
                        0f, 1.0f, 0f, 0f, 5f,
                        0f, 0f, 0.85f, 0f, -10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                finalMatrix.postConcat(sunset)
            }
            "cool" -> {
                val cool = ColorMatrix(
                    floatArrayOf(
                        0.9f, 0f, 0f, 0f, -10f,
                        0f, 0.95f, 0f, 0f, 0f,
                        0f, 0f, 1.15f, 0f, 20f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                finalMatrix.postConcat(cool)
            }
            "vivid" -> {
                val vivid = ColorMatrix()
                vivid.setSaturation(1.4f)
                finalMatrix.postConcat(vivid)
            }
        }

        if (saturation != 1.0f && preset != "bw") {
            val satMatrix = ColorMatrix()
            satMatrix.setSaturation(saturation)
            finalMatrix.postConcat(satMatrix)
        }

        if (contrast != 1.0f || brightness != 0f) {
            val c = contrast
            val t = (-0.5f * c + 0.5f) * 255f + brightness
            val cbMatrix = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            finalMatrix.postConcat(cbMatrix)
        }

        if (warmth != 0f) {
            val warmMatrix = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, warmth,
                    0f, 1f, 0f, 0f, warmth * 0.2f,
                    0f, 0f, 1f, 0f, -warmth,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            finalMatrix.postConcat(warmMatrix)
        }

        return finalMatrix
    }

    private fun capBitmapDimension(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val safeMax = maxDimension.coerceAtLeast(1)
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= safeMax) return bitmap
        val scale = safeMax.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            if (scaled !== bitmap && !bitmap.isRecycled) {
                bitmap.recycle()
            }
            scaled
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }

    private fun decodeWithBoundsAndFallback(
        context: android.content.Context,
        uri: android.net.Uri,
        reqWidth: Int,
        reqHeight: Int,
        maxDimension: Int
    ): Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream, null, bounds)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = calculateInSampleSize(bounds, reqWidth, reqHeight).coerceAtLeast(1)
        repeat(4) {
            try {
                val decodeOptions = android.graphics.BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inJustDecodeBounds = false
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    android.graphics.BitmapFactory.decodeStream(stream, null, decodeOptions)
                }
                if (decoded != null) {
                    return capBitmapDimension(decoded, maxDimension)
                }
                return null
            } catch (_: OutOfMemoryError) {
                sampleSize = (sampleSize * 2).coerceAtLeast(2)
            } catch (e: Exception) {
                e.printStackTrace()
                return null
            }
        }
        return null
    }

    fun decodeSubSampledBitmapFromUri(
        context: android.content.Context,
        uri: android.net.Uri,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        val maxDim = maxOf(reqWidth, reqHeight).coerceAtLeast(1)
        return decodeWithBoundsAndFallback(context, uri, reqWidth, reqHeight, maxDim)
    }

    fun decodeFullBitmapFromUri(
        context: android.content.Context,
        uri: android.net.Uri,
        maxDimension: Int = 4096
    ): Bitmap? {
        return decodeWithBoundsAndFallback(context, uri, maxDimension, maxDimension, maxDimension)
    }

    fun calculateInSampleSize(
        options: android.graphics.BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        val width = options.outWidth
        val height = options.outHeight
        if (width <= 0 || height <= 0 || reqWidth <= 0 || reqHeight <= 0) return 1
        var inSampleSize = 1

        // Use OR (not AND) so wide/tall panoramas (e.g. 15000x4700) are ALWAYS
        // subsampled down safely instead of decoding at inSampleSize = 1 (282 MB OOM).
        while (width / inSampleSize > reqWidth || height / inSampleSize > reqHeight) {
            inSampleSize *= 2
            if (inSampleSize >= 64) break
        }
        return inSampleSize
    }

    fun copyExifAttributes(
        context: android.content.Context,
        sourceUri: android.net.Uri,
        targetUri: android.net.Uri
    ) {
        try {
            val sourceExif = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                androidx.exifinterface.media.ExifInterface(stream)
            } ?: return

            context.contentResolver.openFileDescriptor(targetUri, "rw")?.use { pfd ->
                val targetExif = androidx.exifinterface.media.ExifInterface(pfd.fileDescriptor)

                val attributes = arrayOf(
                    androidx.exifinterface.media.ExifInterface.TAG_MAKE,
                    androidx.exifinterface.media.ExifInterface.TAG_MODEL,
                    androidx.exifinterface.media.ExifInterface.TAG_DATETIME,
                    androidx.exifinterface.media.ExifInterface.TAG_DATETIME_ORIGINAL,
                    androidx.exifinterface.media.ExifInterface.TAG_DATETIME_DIGITIZED,
                    androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME,
                    androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
                    androidx.exifinterface.media.ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
                    androidx.exifinterface.media.ExifInterface.TAG_SUBSEC_TIME,
                    androidx.exifinterface.media.ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
                    androidx.exifinterface.media.ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
                    androidx.exifinterface.media.ExifInterface.TAG_EXPOSURE_TIME,
                    androidx.exifinterface.media.ExifInterface.TAG_F_NUMBER,
                    androidx.exifinterface.media.ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                    androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH,
                    androidx.exifinterface.media.ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
                    androidx.exifinterface.media.ExifInterface.TAG_WHITE_BALANCE,
                    androidx.exifinterface.media.ExifInterface.TAG_FLASH,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_LATITUDE_REF,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_LONGITUDE_REF,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_ALTITUDE,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_ALTITUDE_REF,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_TIMESTAMP,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_DATESTAMP,
                    androidx.exifinterface.media.ExifInterface.TAG_GPS_PROCESSING_METHOD,
                    androidx.exifinterface.media.ExifInterface.TAG_SOFTWARE,
                    androidx.exifinterface.media.ExifInterface.TAG_COPYRIGHT,
                    androidx.exifinterface.media.ExifInterface.TAG_USER_COMMENT
                )

                for (attr in attributes) {
                    val value = sourceExif.getAttribute(attr)
                    if (value != null) {
                        targetExif.setAttribute(attr, value)
                    }
                }

                // reset EXIF orientation
                targetExif.setAttribute(
                    androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                    androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL.toString()
                )
                targetExif.saveAttributes()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    const val DEFAULT_EDITED_RELATIVE_PATH = "Pictures/Edited"

    /**
     * Resolves the MediaStore `RELATIVE_PATH` where an edited copy should be written.
     *
     * Preserves the original photo's album folder when it resides under `DCIM` or
     * `Pictures` (the public roots allowed by Android Scoped Storage for images, and the
     * directories users typically grant under Storage Scopes); falls back to
     * `"Pictures/Edited"` otherwise.
     */
    fun resolveEditedRelativePath(originalPath: String): String {
        val normalized = originalPath.trim().replace('\\', '/')
        if (normalized.isEmpty()) return DEFAULT_EDITED_RELATIVE_PATH

        val lastSlash = normalized.lastIndexOf('/')
        if (lastSlash <= 0) return DEFAULT_EDITED_RELATIVE_PATH
        val parentDir = normalized.substring(0, lastSlash)

        // Strip `/storage/emulated/<userId>/` or `/storage/<volume>/` prefixes.
        val relativeParent = when {
            parentDir.startsWith("/storage/emulated/") -> {
                val afterEmulated = parentDir.removePrefix("/storage/emulated/")
                val userSlash = afterEmulated.indexOf('/')
                if (userSlash >= 0) afterEmulated.substring(userSlash + 1) else ""
            }
            parentDir.startsWith("/storage/") -> {
                val afterStorage = parentDir.removePrefix("/storage/")
                val volSlash = afterStorage.indexOf('/')
                if (volSlash >= 0) afterStorage.substring(volSlash + 1) else ""
            }
            parentDir.startsWith("/") -> parentDir.removePrefix("/")
            else -> parentDir
        }.trim('/')

        if (relativeParent.isEmpty()) return DEFAULT_EDITED_RELATIVE_PATH

        return when {
            relativeParent.equals("dcim", ignoreCase = true) -> "DCIM"
            relativeParent.startsWith("dcim/", ignoreCase = true) ->
                "DCIM/" + relativeParent.substring(5)
            relativeParent.equals("pictures", ignoreCase = true) -> "Pictures"
            relativeParent.startsWith("pictures/", ignoreCase = true) ->
                "Pictures/" + relativeParent.substring(9)
            else -> DEFAULT_EDITED_RELATIVE_PATH
        }
    }
}
