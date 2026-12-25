package com.abuhaiba.saver.data

import android.net.Uri
import java.util.regex.Pattern

object PlatformDetector {

    private val urlPattern = Pattern.compile(
        "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)",
        Pattern.CASE_INSENSITIVE
    )

    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val matcher = urlPattern.matcher(rawText.trim())
        return if (matcher.find()) {
            matcher.group(1)?.trimEnd('.', ',', ')', ']', '>', '"', '\'')
        } else {
            null
        }
    }

    fun isValidUrl(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val trimmed = text.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        return runCatching {
            val host = Uri.parse(trimmed).host
            !host.isNullOrBlank() && host.contains(".")
        }.getOrDefault(false)
    }

    fun detect(url: String?): SocialPlatform {
        if (url.isNullOrBlank()) return SocialPlatform.OTHER
        val host = runCatching {
            Uri.parse(url.trim()).host?.lowercase().orEmpty()
        }.getOrDefault("")
            .removePrefix("www.")

        return SocialPlatform.entries.firstOrNull { platform ->
            platform.domains.any { domain ->
                host == domain || host.endsWith(".$domain")
            }
        } ?: SocialPlatform.OTHER
    }

    fun isLikelyPlaylist(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("list=") || lower.contains("/playlist") || lower.contains("/sets/")
    }
}
