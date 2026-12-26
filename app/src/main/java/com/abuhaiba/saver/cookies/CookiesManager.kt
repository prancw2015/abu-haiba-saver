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

    private fun sanitizeToken(raw: String): String =
        raw.replace("\r", "").replace("\n", "").replace("\t", " ").trim()

    private fun rootCookieDomain(url: String): String {
        val host = url
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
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
            else -> if (host.isNotBlank()) ".$host" else ".unknown.local"
        }
    }

    private fun mirrorPairIfNeeded(
        cookieMap: LinkedHashMap<Pair<String, String>, String>,
        domain: String,
        name: String,
        value: String
    ) {
        when (domain) {
            ".google.com" -> {
                if (name == "SID" || name == "HSID" || name == "SSID" ||
                    name == "APISID" || name == "SAPISID" ||
                    name.startsWith("__Secure-1P") || name.startsWith("__Secure-3P")
                ) {
                    cookieMap.putIfAbsent(".youtube.com" to name, value)
                }
            }
            ".youtube.com" -> {
                if (name == "SAPISID" || name == "SID" || name == "HSID" ||
                    name == "SSID" || name == "APISID" ||
                    name.startsWith("__Secure-1P") || name.startsWith("__Secure-3P")
                ) {
                    cookieMap.putIfAbsent(".google.com" to name, value)
                }
            }
            ".threads.com" -> cookieMap.putIfAbsent(".threads.net" to name, value)
            ".threads.net" -> cookieMap.putIfAbsent(".threads.com" to name, value)
            ".x.com" -> {
                if (name == "auth_token" || name == "ct0" || name == "twid") {
                    cookieMap.putIfAbsent(".twitter.com" to name, value)
                }
            }
            ".twitter.com" -> {
                if (name == "auth_token" || name == "ct0" || name == "twid") {
                    cookieMap.putIfAbsent(".x.com" to name, value)
                }
            }
        }
    }

    private fun writeCookieMap(context: Context, cookieMap: LinkedHashMap<Pair<String, String>, String>, header: String) {
        val expires = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 365L
        val out = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine(header)
            for ((key, value) in cookieMap) {
                val (rawDomain, rawName) = key
                val domain = sanitizeToken(rawDomain)
                val name = sanitizeToken(rawName)
                val cleanValue = sanitizeToken(value)
                if (domain.isEmpty() || name.isEmpty() || cleanValue.isEmpty()) continue
                val includeSub = if (domain.startsWith(".")) "TRUE" else "FALSE"
                appendLine("$domain\t$includeSub\t/\tTRUE\t$expires\t$name\t$cleanValue")
            }
        }
        cookiesFile(context).writeText(out)
    }

    fun exportAllFromWebView(context: Context): Int {
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }
        val cookieMap = linkedMapOf<Pair<String, String>, String>()

        for (url in cookieDomains) {
            val raw = runCatching { cm.getCookie(url) }.getOrNull() ?: continue
            if (raw.isBlank()) continue
            val domain = rootCookieDomain(url)
            raw.split(';').forEach { pair ->
                val trimmed = pair.trim()
                val eq = trimmed.indexOf('=')
                if (eq <= 0) return@forEach
                val name = sanitizeToken(trimmed.substring(0, eq))
                val value = sanitizeToken(trimmed.substring(eq + 1))
                if (name.isEmpty() || value.isEmpty()) return@forEach
                cookieMap[domain to name] = value
                mirrorPairIfNeeded(cookieMap, domain, name, value)
            }
        }

        // Preserve any previously imported Netscape/JSON cookies for sites not currently active in WebView
        val f = cookiesFile(context)
        if (f.exists()) {
            runCatching {
                f.forEachLine { line ->
                    if (line.isBlank() || line.startsWith("#")) return@forEachLine
                    val p = line.split('\t')
                    if (p.size >= 7) {
                        val d = sanitizeToken(p[0])
                        val n = sanitizeToken(p[5])
                        val v = sanitizeToken(p[6])
                        if (d.isNotEmpty() && n.isNotEmpty() && v.isNotEmpty()) {
                            cookieMap.putIfAbsent(d to n, v)
                            mirrorPairIfNeeded(cookieMap, d, n, v)
                        }
                    }
                }
            }
        }

        writeCookieMap(context, cookieMap, "# Exported by ABU HAIBA SAVER")
        return cookieMap.size
    }

    fun getLoggedInSites(context: Context): Set<CookieSitePreset> {
        val pairs = mutableListOf<Pair<String, String>>()
        val cm = CookieManager.getInstance()
        for (url in cookieDomains) {
            val raw = runCatching { cm.getCookie(url) }.getOrNull() ?: continue
            val domain = rootCookieDomain(url)
            raw.split(';').forEach { item ->
                val eq = item.indexOf('=')
                if (eq > 0) {
                    val k = sanitizeToken(item.substring(0, eq))
                    val v = sanitizeToken(item.substring(eq + 1))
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
                        pairs.add(p[0].lowercase() to p[5].trim())
                    }
                }
            }
        }

        fun has(domainPart: String, vararg names: String): Boolean =
            pairs.any { (d, n) -> d.contains(domainPart) && names.contains(n) }

        val result = linkedSetOf<CookieSitePreset>()
        if (has("instagram.com", "sessionid", "ds_user_id")) result.add(CookieSitePreset.INSTAGRAM)
        if (has("facebook.com", "c_user") && has("facebook.com", "xs")) result.add(CookieSitePreset.FACEBOOK)
        if (has("threads.com", "sessionid") || has("threads.net", "sessionid")) result.add(CookieSitePreset.THREADS)
        if (has("youtube.com", "LOGIN_INFO", "SAPISID", "__Secure-1PSID", "__Secure-3PSID") ||
            has("google.com", "SAPISID", "__Secure-1PSID", "SID")
        ) result.add(CookieSitePreset.YOUTUBE)
        if (has("tiktok.com", "sessionid", "sessionid_ss", "sid_tt")) result.add(CookieSitePreset.TIKTOK)
        if (has("x.com", "auth_token") || has("twitter.com", "auth_token")) result.add(CookieSitePreset.X_TWITTER)
        if (has("reddit.com", "reddit_session", "token_v2")) result.add(CookieSitePreset.REDDIT)
        return result
    }

    fun hasActiveLoginForUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val cm = CookieManager.getInstance()
        val domain = rootCookieDomain(url)
        val probeUrls = when {
            domain.contains("facebook.com") -> listOf("https://m.facebook.com", "https://www.facebook.com", "https://web.facebook.com", "https://facebook.com")
            domain.contains("instagram.com") -> listOf("https://www.instagram.com", "https://instagram.com", "https://i.instagram.com")
            domain.contains("threads.") -> listOf("https://www.threads.com", "https://www.threads.net", "https://threads.com")
            domain.contains("youtube.com") || domain.contains("google.com") ->
                listOf("https://www.youtube.com", "https://m.youtube.com", "https://accounts.google.com", "https://www.google.com")
            domain.contains("tiktok.com") -> listOf("https://www.tiktok.com", "https://m.tiktok.com", "https://tiktok.com")
            domain.contains("x.com") || domain.contains("twitter.com") ->
                listOf("https://x.com", "https://mobile.x.com", "https://twitter.com")
            domain.contains("reddit.com") -> listOf("https://www.reddit.com", "https://old.reddit.com", "https://reddit.com")
            else -> listOf(url, "https://${domain.trimStart('.')}")
        }
        val names = mutableSetOf<String>()
        for (probe in probeUrls) {
            val raw = runCatching { cm.getCookie(probe) }.getOrNull() ?: continue
            raw.split(';').forEach {
                val eq = it.indexOf('=')
                if (eq > 0 && it.substring(eq + 1).trim().isNotEmpty()) {
                    names.add(sanitizeToken(it.substring(0, eq)))
                }
            }
        }
        return when {
            domain.contains("facebook.com") -> names.contains("c_user") && names.contains("xs")
            domain.contains("instagram.com") -> names.contains("sessionid")
            domain.contains("threads.") -> names.contains("sessionid")
            domain.contains("youtube.com") || domain.contains("google.com") ->
                names.contains("SAPISID") || names.contains("__Secure-1PSID") || names.contains("LOGIN_INFO")
            domain.contains("tiktok.com") -> names.contains("sessionid") || names.contains("sessionid_ss") || names.contains("sid_tt")
            domain.contains("x.com") || domain.contains("twitter.com") -> names.contains("auth_token")
            domain.contains("reddit.com") -> names.contains("reddit_session") || names.contains("token_v2")
            else -> false
        }
    }

    /**
     * Supports BOTH Netscape cookies.txt AND JSON array exports (e.g. Cookie-Editor extension),
     * with newline/tab sanitization and domain mirroring.
     */
    fun importCustomCookiesText(context: Context, text: String): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        val defaultExpires = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 365L

        val cookieLines = mutableListOf<String>()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val rawDomain = sanitizeToken(obj.optString("domain"))
                    val name = sanitizeToken(obj.optString("name"))
                    val value = sanitizeToken(obj.optString("value"))
                    if (rawDomain.isEmpty() || name.isEmpty() || value.isEmpty()) continue
                    val includeSub = if (rawDomain.startsWith(".")) "TRUE" else "FALSE"
                    val path = sanitizeToken(obj.optString("path")).ifEmpty { "/" }
                    val secure = if (obj.optBoolean("secure", true)) "TRUE" else "FALSE"
                    val expRaw = obj.optDouble("expirationDate", defaultExpires.toDouble())
                    val exp = if (expRaw.isNaN() || expRaw <= 0.0) defaultExpires else expRaw.toLong()
                    cookieLines.add("$rawDomain\t$includeSub\t$path\t$secure\t$exp\t$name\t$value")
                    val mirrorMap = linkedMapOf<Pair<String, String>, String>()
                    mirrorPairIfNeeded(mirrorMap, rootCookieDomain(rawDomain), name, value)
                    for ((mk, mv) in mirrorMap) {
                        cookieLines.add("${mk.first}\tTRUE\t/\tTRUE\t$exp\t${mk.second}\t$mv")
                    }
                }
            }
        } else {
            trimmed.lineSequence().forEach { line ->
                val clean = line.trimEnd('\r')
                if (clean.isBlank() || clean.startsWith("#")) return@forEach
                val parts = clean.split('\t')
                if (parts.size >= 7) {
                    val d = sanitizeToken(parts[0])
                    val includeSub = if (d.startsWith(".")) "TRUE" else "FALSE"
                    val path = sanitizeToken(parts[2]).ifEmpty { "/" }
                    val secure = if (parts[3].equals("TRUE", true)) "TRUE" else "FALSE"
                    val exp = parts[4].trim().toLongOrNull()?.takeIf { it > 0L } ?: defaultExpires
                    val n = sanitizeToken(parts[5])
                    val v = sanitizeToken(parts[6])
                    if (d.isNotEmpty() && n.isNotEmpty() && v.isNotEmpty()) {
                        cookieLines.add("$d\t$includeSub\t$path\t$secure\t$exp\t$n\t$v")
                        val mirrorMap = linkedMapOf<Pair<String, String>, String>()
                        mirrorPairIfNeeded(mirrorMap, rootCookieDomain(d), n, v)
                        for ((mk, mv) in mirrorMap) {
                            cookieLines.add("${mk.first}\tTRUE\t/\tTRUE\t$exp\t${mk.second}\t$mv")
                        }
                    }
                }
            }
        }

        val unique = cookieLines.distinct()
        val content = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Imported by ABU HAIBA SAVER")
            unique.forEach { appendLine(it) }
        }
        cookiesFile(context).writeText(content)
        return unique.size
    }

    fun clearCookiesForSite(context: Context, preset: CookieSitePreset): Int {
        val domainPatterns = when (preset) {
            CookieSitePreset.INSTAGRAM -> listOf("instagram.com")
            CookieSitePreset.FACEBOOK -> listOf("facebook.com")
            CookieSitePreset.THREADS -> listOf("threads.com", "threads.net")
            CookieSitePreset.YOUTUBE -> listOf("youtube.com", "google.com")
            CookieSitePreset.TIKTOK -> listOf("tiktok.com")
            CookieSitePreset.X_TWITTER -> listOf("x.com", "twitter.com")
            CookieSitePreset.REDDIT -> listOf("reddit.com")
        }

        // Expire matching cookies inside Android WebView
        val cm = CookieManager.getInstance()
        cookieDomains.filter { url -> domainPatterns.any { url.contains(it) } }.forEach { url ->
            val raw = runCatching { cm.getCookie(url) }.getOrNull() ?: return@forEach
            raw.split(';').forEach { item ->
                val name = item.substringBefore('=').trim()
                if (name.isNotEmpty()) {
                    val host = rootCookieDomain(url)
                    runCatching {
                        cm.setCookie(url, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                        cm.setCookie(url, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Domain=$host; Path=/")
                    }
                }
            }
        }
        runCatching { cm.flush() }

        // Remove matching lines from cookies.txt
        val f = cookiesFile(context)
        if (!f.exists()) return 0
        val kept = f.readLines().filter { line ->
            if (line.isBlank() || line.startsWith("#")) return@filter true
            val domain = line.substringBefore('\t').lowercase()
            domainPatterns.none { domain.contains(it) }
        }
        f.writeText(kept.joinToString("\n") + "\n")
        return getCookieLineCount(context)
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
