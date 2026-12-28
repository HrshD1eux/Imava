package com.hrshd1eux.imava.core.util

import java.util.Locale

object FormatUtils {

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0

        return when {
            gb >= 1.0 -> String.format(Locale.getDefault(), "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.getDefault(), "%.2f MB", mb)
            kb >= 1.0 -> {
                if (kb == kb.toLong().toDouble()) {
                    "${kb.toLong()} KB"
                } else {
                    String.format(Locale.getDefault(), "%.1f KB", kb)
                }
            }
            else -> "$bytes B"
        }
    }

    /**
     * Formats a media duration in milliseconds as `H:MM:SS` when 1 hour or longer,
     * or `M:SS` / `MM:SS` under 1 hour (controlled by [padMinutes]).
     */
    fun formatDuration(
        ms: Long,
        padMinutes: Boolean = false,
        includeTenths: Boolean = false
    ): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val seconds = totalSeconds % 60L
        val minutes = (totalSeconds / 60L) % 60L
        val hours = totalSeconds / 3600L
        val tenths = (safeMs % 1000L) / 100L
        val locale = Locale.getDefault()

        val base = when {
            hours > 0L -> String.format(locale, "%d:%02d:%02d", hours, minutes, seconds)
            padMinutes -> String.format(locale, "%02d:%02d", minutes, seconds)
            else -> String.format(locale, "%d:%02d", minutes, seconds)
        }
        return if (includeTenths) "$base.$tenths" else base
    }
}
