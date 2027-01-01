package com.abuhaiba.saver.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object FormatUtils {

    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes <= 0L) return "غير معروف"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return ""
        val hours = TimeUnit.SECONDS.toHours(seconds)
        val minutes = TimeUnit.SECONDS.toMinutes(seconds) % 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, secs)
        }
    }

    fun formatEta(seconds: Long): String {
        if (seconds <= 0L) return ""
        val m = seconds / 60
        val s = seconds % 60
        return if (m > 0) "${m}د ${s}ث" else "${s}ث"
    }

    fun formatDateTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM • hh:mm a", Locale("ar"))
        return sdf.format(Date(timestamp))
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 100): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(maxLen)
            .trim()
            .ifBlank { "media_${System.currentTimeMillis()}" }
    }
}
