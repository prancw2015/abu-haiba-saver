package com.abuhaiba.saver.cookies

import android.content.Context
import android.webkit.CookieManager
import com.abuhaiba.saver.data.CookieSitePreset
import org.json.JSONArray
import java.io.File

object CookiesManager {

    private val cookieDomains = listOf(
        "https://www.instagram.com",
        "https://instagram.com",
        "https://i.instagram.com",
        "https://www.facebook.com",
        "https://facebook.com",
        "https://m.facebook.com",
        "https://web.facebook.com",
        "https://mbasic.facebook.com",
        "https://touch.facebook.com",
        "https://business.facebook.com",
        "https://www.threads.com",
        "https://threads.com",
        "https://www.threads.net",
        "https://threads.net",
        "https://www.youtube.com",
        "https://m.youtube.com",
        "https://music.youtube.com",
        "https://youtube.com",
        "https://accounts.google.com",
        "https://www.google.com",
        "https://www.tiktok.com",
        "https://m.tiktok.com",
        "https://tiktok.com",
        "https://vm.tiktok.com",
        "https://x.com",
        "https://mobile.x.com",
        "https://twitter.com",
        "https://mobile.twitter.com",
        "https://www.reddit.com",
        "https://old.reddit.com",
        "https://reddit.com"
    )

    fun cookiesFile(context: Context): File =
        File(context.noBackupFilesDir, "cookies.txt")

    fun hasCookies(context: Context): Boolean {
        val f = cookiesFile(context)
        return f.exists() && f.length() > 30L
    }

    /**
     * Normalizes any subdomain URL (e.g. accounts.google.com, web.facebook.com, m.youtube.com)
     * to its proper root domain with leading dot so yt-dlp sends cookies to all subdomains.
     */
    private fun rootCookieDomain(url: String): String {
        val host = url
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore(':')
            .lowercase()
            .trim('.')
        return when {
            host.endsWith("facebook.com") -> ".facebook.com"
            host.endsWith("instagram.com") -> ".instagram.com"
            host.endsWith("threads.com") -> ".threads.com"
            host.endsWith("threads.net") -> ".threads.net"
            host.endsWith("youtube.com") -> ".youtube.com"
            host.endsWith("google.com") -> ".google.com"
            host.endsWith("tiktok.com") -> ".tiktok.com"
            host.endsWith("x.com") -> ".x.com"
            host.endsWith("twitter.com") -> ".twitter.com"
            host.endsWith("reddit.com") -> ".reddit.com"
            else -> ".$host"
        }
    }

    fun exportAllFromWebView(context: Context): Int {
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }
        // Deduplicate by (domain, name) keeping latest non-empty value
        val cookieMap = linkedMapOf<Pair<String, String>, String>()
        val expires = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 365L

        for (url in cookieDomains) {
            val raw = runCatching { cm.getCookie(url) }.getOrNull() ?: continue
            if (raw.isBlank()) continue
            val domain = rootCookieDomain(url)
            raw.split(';').forEach { pair ->
                val trimmed = pair.trim()
                val eq = trimmed.indexOf('=')
                if (eq <= 0) return@forEach
                val name = trimmed.substring(0, eq).trim()
                val value = trimmed.substring(eq + 1).trim()
                if (name.isEmpty() || value.isEmpty()) return@forEach
                cookieMap[domain to name] = value
                // Also mirror Google auth cookies onto .youtube.com for yt-dlp reliability
                if (domain == ".google.com" && (name == "SID" || name == "HSID" || name == "SSID" ||
                        name == "APISID" || name == "SAPISID" || name.startsWith("__Secure-1P") ||
                        name.startsWith("__Secure-3P"))
                ) {
                    cookieMap.putIfAbsent(".youtube.com" to name, value)
                }
            }
        }

        val out = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Exported by ABU HAIBA SAVER")
            for ((key, value) in cookieMap) {
                val (domain, name) = key
                appendLine("$domain\tTRUE\t/\tTRUE\t$expires\t$name\t$value")
            }
        }
        cookiesFile(context).writeText(out)
        return cookieMap.size
    }

    /**
     * Checks live WebView cookies AND saved cookies.txt to report which platforms
     * actually have active login session tokens (not just anonymous tracking cookies).
     */
    fun getLoggedInSites(context: Context): Set<CookieSitePreset> {
        val pairs = mutableListOf<Pair<String, String>>()
        val cm = CookieManager.getInstance()
        for (url in cookieDomains) {
            val raw = runCatching { cm.getCookie(url) }.getOrNull() ?: continue
            val domain = rootCookieDomain(url)
            raw.split(';').forEach { item ->
                val eq = item.indexOf('=')
                if (eq > 0) {
                    val k = item.substring(0, eq).trim()
                    val v = item.substring(eq + 1).trim()
                    if (k.isNotEmpty() && v.isNotEmpty()) pairs.add(domain to k)
                }
            }
        }
        val f = cookiesFile(context)
        if (f.exists()) {
            runCatching {
                f.forEachLine { line ->
                    if (line.isBlank() || line.startsWith("#")) return@forEachLine
                    val p = line.split('\t')
                    if (p.size >= 7 && p[5].isNotBlank() && p[6].isNotBlank()) {
                        pairs.add(p[0].lowercase() to p[5])
                    }
                }
            }
        }

        fun has(domainPart: String, vararg names: String): Boolean =
            pairs.any { (d, n) -> d.contains(domainPart) && names.contains(n) }

        val result = linkedSetOf<CookieSitePreset>()
        if (has("instagram.com", "sessionid", "ds_user_id")) result.add(CookieSitePreset.INSTAGRAM)
        if (has("facebook.com", "c_user", "xs")) result.add(CookieSitePreset.FACEBOOK)
        if (has("threads.com", "sessionid") || has("threads.net", "sessionid")) result.add(CookieSitePreset.THREADS)
        if (has("youtube.com", "LOGIN_INFO", "SAPISID", "__Secure-1PSID", "__Secure-3PSID") ||
            has("google.com", "SAPISID", "__Secure-1PSID", "SID")
        ) result.add(CookieSitePreset.YOUTUBE)
        if (has("tiktok.com", "sessionid", "sessionid_ss", "sid_tt")) result.add(CookieSitePreset.TIKTOK)
        if (has("x.com", "auth_token", "ct0") || has("twitter.com", "auth_token", "ct0")) result.add(CookieSitePreset.X_TWITTER)
        if (has("reddit.com", "reddit_session", "token_v2")) result.add(CookieSitePreset.REDDIT)
        return result
    }

    fun hasActiveLoginForUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val cm = CookieManager.getInstance()
        val domain = rootCookieDomain("https://${url.removePrefix("https://").removePrefix("http://")}")
        val raw = runCatching { cm.getCookie("https://${domain.trimStart('.')}") }.getOrNull()
            ?: runCatching { cm.getCookie(url) }.getOrNull()
            ?: return false
        val names = raw.split(';').mapNotNull {
            val eq = it.indexOf('=')
            if (eq > 0 && it.substring(eq + 1).trim().isNotEmpty()) it.substring(0, eq).trim() else null
        }.toSet()
        return when {
            domain.contains("facebook.com") -> names.contains("c_user") && names.contains("xs")
            domain.contains("instagram.com") -> names.contains("sessionid")
            domain.contains("threads.") -> names.contains("sessionid")
            domain.contains("youtube.com") || domain.contains("google.com") ->
                names.contains("SAPISID") || names.contains("__Secure-1PSID") || names.contains("LOGIN_INFO")
            domain.contains("tiktok.com") -> names.contains("sessionid") || names.contains("sessionid_ss")
            domain.contains("x.com") || domain.contains("twitter.com") -> names.contains("auth_token")
            domain.contains("reddit.com") -> names.contains("reddit_session") || names.contains("token_v2")
            else -> false
        }
    }

    /**
     * Supports BOTH Netscape cookies.txt AND JSON array exports (e.g. Cookie-Editor extension).
     */
    fun importCustomCookiesText(context: Context, text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        val defaultExpires = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 365L

        val content = if (trimmed.startsWith("[")) {
            runCatching {
                val arr = JSONArray(trimmed)
                buildString {
                    appendLine("# Netscape HTTP Cookie File")
                    appendLine("# Imported from JSON by ABU HAIBA SAVER")
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val domain = obj.optString("domain").trim()
                        val name = obj.optString("name").trim()
                        if (domain.isNotEmpty() && name.isNotEmpty()) {
                            val includeSub = if (domain.startsWith(".")) "TRUE" else "FALSE"
                            val path = obj.optString("path").ifEmpty { "/" }
                            val secure = if (obj.optBoolean("secure", true)) "TRUE" else "FALSE"
                            val exp = obj.optLong("expirationDate", defaultExpires).let { if (it <= 0L) defaultExpires else it }
                            val value = obj.optString("value")
                            appendLine("$domain\t$includeSub\t$path\t$secure\t$exp\t$name\t$value")
                        }
                    }
                }
            }.getOrElse {
                if (trimmed.startsWith("# Netscape")) trimmed else "# Netscape HTTP Cookie File\n$trimmed"
            }
        } else {
            if (trimmed.startsWith("# Netscape")) trimmed
            else "# Netscape HTTP Cookie File\n$trimmed"
        }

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
