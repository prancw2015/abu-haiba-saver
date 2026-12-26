package com.abuhaiba.saver.data

import android.net.Uri
import java.util.regex.Pattern

object PlatformDetector {

    private val urlPattern = Pattern.compile(
        "(https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+)",
        Pattern.CASE_INSENSITIVE
    )

    fun extractFirstUrl(rawText: String?): String? =
        extractAllUrls(rawText).firstOrNull()

    fun extractAllUrls(rawText: String?): List<String> {
        if (rawText.isNullOrBlank()) return emptyList()
        val matcher = urlPattern.matcher(rawText.trim())
        val found = linkedSetOf<String>()
        while (matcher.find()) {
            val cleaned = matcher.group(1)
                ?.trimEnd('.', ',', ')', ']', '>', '"', '\'', '؛', '،')
                ?.trim()
            if (!cleaned.isNullOrBlank() && isValidUrl(cleaned)) {
                found.add(cleaned)
            }
        }
        return found.toList()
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
