package com.abuhaiba.saver.cookies

import android.content.Context
import android.webkit.CookieManager
import java.io.File

object CookiesManager {

    private val cookieDomains = listOf(
        "https://www.instagram.com",
        "https://i.instagram.com",
        "https://www.facebook.com",
        "https://m.facebook.com",
        "https://www.threads.net",
        "https://www.youtube.com",
        "https://m.youtube.com",
        "https://accounts.google.com",
        "https://www.tiktok.com",
        "https://x.com",
        "https://twitter.com",
        "https://www.reddit.com"
    )

    fun cookiesFile(context: Context): File =
        File(context.noBackupFilesDir, "cookies.txt")

    fun hasCookies(context: Context): Boolean {
        val f = cookiesFile(context)
        return f.exists() && f.length() > 30L
    }

    fun exportAllFromWebView(context: Context): Int {
        val cm = CookieManager.getInstance()
        cm.flush()
        val lines = linkedSetOf<String>()
        val expires = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 365L

        for (url in cookieDomains) {
            val raw = cm.getCookie(url) ?: continue
            val host = url.removePrefix("https://").removePrefix("http://").substringBefore('/')
            val domain = if (host.startsWith("www.") || host.startsWith("m.") || host.startsWith("i.")) {
                ".${host.substringAfter('.')}"
            } else {
                ".$host"
            }
            raw.split(';').forEach { pair ->
                val trimmed = pair.trim()
                val eq = trimmed.indexOf('=')
                if (eq <= 0) return@forEach
                val name = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (name.isEmpty()) return@forEach
                // Netscape HTTP Cookie File format required by yt-dlp
                lines.add("$domain\tTRUE\t/\tTRUE\t$expires\t$name\t$value")
            }
        }

        val out = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Exported by ABU HAIBA SAVER")
            lines.forEach { appendLine(it) }
        }
        cookiesFile(context).writeText(out)
        return lines.size
    }

    fun importCustomCookiesText(context: Context, text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        val content = if (trimmed.startsWith("# Netscape")) trimmed
        else "# Netscape HTTP Cookie File\n$trimmed"
        cookiesFile(context).writeText(content)
        return content.lineSequence().count { it.isNotBlank() && !it.startsWith("#") }
    }

    fun getCookieLineCount(context: Context): Int {
        val f = cookiesFile(context)
        if (!f.exists()) return 0
        return f.useLines { seq ->
            seq.count { it.isNotBlank() && !it.startsWith("#") }
        }
    }

    fun clearAllCookies(context: Context) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        runCatching { cookiesFile(context).delete() }
    }
}
