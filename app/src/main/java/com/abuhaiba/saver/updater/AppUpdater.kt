package com.abuhaiba.saver.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val versionName: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val htmlUrl: String,
    val sha256: String = ""
)

enum class InstallLaunchResult {
    LAUNCHED,
    NEED_PERMISSION,
    FAILED
}

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data object UpToDate : UpdateCheckState
    data class Available(val info: AppUpdateInfo) : UpdateCheckState
    data class Downloading(val info: AppUpdateInfo, val progress: Float, val detail: String) : UpdateCheckState
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

object AppUpdater {

    private const val GITHUB_OWNER = "prancw2015"
    private const val GITHUB_REPO = "abu-haiba-saver"
    private const val VERSION_JSON_URL = "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/releases/version.json"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

    @Volatile
    private var cancelRequested = false

    fun cancelDownload() {
        cancelRequested = true
    }

    fun canInstallPackages(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun getCachedVerifiedApk(context: Context, info: AppUpdateInfo): File? {
        val updatesDir = File(context.cacheDir, "updates")
        val target = File(updatesDir, info.assetName.ifBlank { "update-${info.versionName}.apk" })
        if (!target.exists() || target.length() < 100_000L) return null
        if (info.sha256.isNotBlank()) {
            val actual = runCatching { computeSha256(target) }.getOrNull() ?: return null
            if (!actual.equals(info.sha256.trim(), ignoreCase = true)) {
                target.delete()
                return null
            }
        }
        return target
    }

    suspend fun checkForUpdate(currentVersion: String): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val fromManifest = runCatching { fetchFromVersionJson(currentVersion) }.getOrNull()
            if (fromManifest != null) {
                return@runCatching fromManifest.takeIf { isNewerVersion(it.versionName, currentVersion) }
            }

            val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ABU-HAIBA-SAVER/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code == 404) return@runCatching null
                if (code !in 200..299) {
                    throw IllegalStateException("تعذر الاتصال بخادم التحديثات (HTTP $code)")
                }
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").trim()
                val remoteVersion = tag.removePrefix("v").removePrefix("V").trim()
                if (remoteVersion.isBlank() || !isNewerVersion(remoteVersion, currentVersion)) {
                    return@runCatching null
                }

                val assets = json.optJSONArray("assets")
                val chosenAsset = selectBestApkAsset(assets)
                    ?: throw IllegalStateException("تم العثور على إصدار $remoteVersion لكن لا يوجد ملف APK متوافق مع معمارية هاتفك")

                AppUpdateInfo(
                    versionName = remoteVersion,
                    releaseTitle = json.optString("name").ifBlank { "الإصدار $remoteVersion" },
                    releaseNotes = json.optString("body").ifBlank { "تحسينات عامة وإصلاحات للأخطاء." },
                    downloadUrl = chosenAsset.getString("browser_download_url"),
                    assetName = chosenAsset.getString("name"),
                    assetSizeBytes = chosenAsset.optLong("size", 0L),
                    htmlUrl = json.optString("html_url")
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun fetchFromVersionJson(currentVersion: String): AppUpdateInfo? {
        val conn = (URL("$VERSION_JSON_URL?t=${System.currentTimeMillis()}").openConnection() as HttpURLConnection).apply {
            connectTimeout = 12000
            readTimeout = 12000
            useCaches = false
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Pragma", "no-cache")
            setRequestProperty("User-Agent", "ABU-HAIBA-SAVER/$currentVersion")
        }
        return try {
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val remoteVersion = json.optString("versionName").removePrefix("v").removePrefix("V").trim()
            if (remoteVersion.isBlank()) return null
            val chosen = selectBestApkAsset(json.optJSONArray("assets")) ?: return null
            val url = chosen.optString("url").ifBlank { chosen.optString("browser_download_url") }
            if (url.isBlank()) return null
            AppUpdateInfo(
                versionName = remoteVersion,
                releaseTitle = json.optString("releaseTitle").ifBlank { "الإصدار $remoteVersion" },
                releaseNotes = json.optString("releaseNotes").ifBlank { "تحسينات عامة وإصلاحات للأخطاء." },
                downloadUrl = url,
                assetName = chosen.optString("name"),
                assetSizeBytes = chosen.optLong("size", 0L),
                htmlUrl = json.optString("htmlUrl"),
                sha256 = chosen.optString("sha256", "")
            )
        } finally {
            conn.disconnect()
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Float, String) -> Unit
    ): Result<Pair<File, InstallLaunchResult>> = withContext(Dispatchers.IO) {
        cancelRequested = false
        runCatching {
            // Reuse already downloaded & SHA-256 verified APK without re-downloading ~72MB
            val cached = getCachedVerifiedApk(context, info)
            if (cached != null) {
                val res = withContext(Dispatchers.Main) { launchInstaller(context, cached) }
                return@runCatching cached to res
            }

            val updatesDir = File(context.cacheDir, "updates").apply {
                mkdirs()
            }
            val apkName = info.assetName.ifBlank { "update-${info.versionName}.apk" }
            val apkFile = File(updatesDir, apkName)
            val partFile = File(updatesDir, "$apkName.part")

            // Clean unrelated stale files in updates/ while preserving our .part for resume
            updatesDir.listFiles()?.forEach { f ->
                if (f.name != apkFile.name && f.name != partFile.name) {
                    runCatching { f.delete() }
                }
            }

            val maxAttempts = 4
            var attempt = 0
            var total = info.assetSizeBytes

            while (attempt < maxAttempts) {
                attempt++
                if (cancelRequested) {
                    partFile.delete()
                    throw IllegalStateException("تم إلغاء تنزيل التحديث")
                }

                val existingBytes = if (partFile.exists()) partFile.length() else 0L
                val conn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 25000
                    readTimeout = 60000
                    setRequestProperty("User-Agent", "ABU-HAIBA-SAVER")
                    if (existingBytes > 0L) {
                        setRequestProperty("Range", "bytes=$existingBytes-")
                    }
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299 && code != 206) {
                        if (code == 416 && existingBytes > 100_000L) {
                            break
                        }
                        throw IllegalStateException("فشل تنزيل التحديث (HTTP $code)")
                    }
                    val resumed = (code == 206 && existingBytes > 0L)
                    if (!resumed && partFile.exists()) {
                        partFile.delete()
                    }
                    val respLen = conn.contentLengthLong
                    total = when {
                        resumed && respLen > 0L -> existingBytes + respLen
                        respLen > 0L -> respLen
                        else -> info.assetSizeBytes
                    }
                    var downloaded = if (resumed) existingBytes else 0L
                    val buf = ByteArray(32 * 1024)
                    conn.inputStream.use { input ->
                        java.io.FileOutputStream(partFile, resumed).use { output ->
                            while (true) {
                                if (cancelRequested) {
                                    partFile.delete()
                                    throw IllegalStateException("تم إلغاء تنزيل التحديث")
                                }
                                val n = input.read(buf)
                                if (n == -1) break
                                output.write(buf, 0, n)
                                downloaded += n
                                val pct = if (total > 0L) (downloaded * 100f / total).coerceIn(0f, 100f) else 0f
                                val dlMb = String.format(java.util.Locale.US, "%.1f", downloaded / (1024.0 * 1024.0))
                                val totMb = if (total > 0L) String.format(java.util.Locale.US, "%.1f", total / (1024.0 * 1024.0)) else "?"
                                onProgress(pct, "${pct.toInt()}% • $dlMb / $totMb MB")
                            }
                        }
                    }
                    if (total <= 0L || partFile.length() >= total) {
                        break
                    }
                    throw java.io.IOException("Incomplete download")
                } catch (e: Exception) {
                    if (cancelRequested) throw e
                    if (attempt >= maxAttempts) {
                        throw IllegalStateException(friendlyNetworkError(e))
                    }
                    val pct = if (total > 0L && partFile.exists()) (partFile.length() * 100f / total).coerceIn(0f, 99f) else 0f
                    onProgress(pct, "انقطع الاتصال — جاري استكمال التنزيل ($attempt/$maxAttempts)...")
                    kotlinx.coroutines.delay(1500L * attempt)
                } finally {
                    conn.disconnect()
                }
            }

            if (!partFile.exists() || partFile.length() < 100_000L) {
                throw IllegalStateException("ملف التحديث غير مكتمل، أعد المحاولة")
            }
            if (apkFile.exists()) apkFile.delete()
            if (!partFile.renameTo(apkFile)) {
                partFile.copyTo(apkFile, overwrite = true)
                partFile.delete()
            }
            if (info.sha256.isNotBlank()) {
                val actual = computeSha256(apkFile)
                if (!actual.equals(info.sha256.trim(), ignoreCase = true)) {
                    apkFile.delete()
                    throw IllegalStateException("فشل التحقق من سلامة ملف التحديث (SHA-256)")
                }
            }
            val res = withContext(Dispatchers.Main) { launchInstaller(context, apkFile) }
            apkFile to res
        }
    }

    private fun friendlyNetworkError(e: Exception): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            msg.contains("connection abort") || msg.contains("broken pipe") || msg.contains("connection reset") ->
                "انقطع الاتصال أثناء تنزيل التحديث (قد يوقفه النظام عند الخروج من التطبيق). أعد المحاولة وسيكمل من حيث توقف."
            msg.contains("timeout") ->
                "انتهت مهلة الاتصال بالخادم — تحقق من سرعة الإنترنت وحاول مرة أخرى."
            msg.contains("unable to resolve host") || msg.contains("unknownhost") ->
                "لا يوجد اتصال بالإنترنت حالياً."
            e.message?.isNotBlank() == true -> e.message!!
            else -> "تعذر تنزيل التحديث — تحقق من الاتصال وأعد المحاولة."
        }
    }

    private fun computeSha256(file: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun launchInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) return InstallLaunchResult.FAILED
        if (!canInstallPackages(context)) {
            Toast.makeText(
                context,
                "اسمح بتثبيت التطبيقات ثم ارجع — سيبدأ التثبيت تلقائياً بدون إعادة التنزيل",
                Toast.LENGTH_LONG
            ).show()
            return runCatching {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(settingsIntent)
                InstallLaunchResult.NEED_PERMISSION
            }.getOrDefault(InstallLaunchResult.FAILED)
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.LAUNCHED
        }.getOrDefault(InstallLaunchResult.FAILED)
    }

    private fun selectBestApkAsset(assets: org.json.JSONArray?): JSONObject? {
        if (assets == null) return null
        val apks = mutableListOf<JSONObject>()
        for (i in 0 until assets.length()) {
            val obj = assets.optJSONObject(i) ?: continue
            val name = obj.optString("name").lowercase()
            if (name.endsWith(".apk")) apks.add(obj)
        }
        if (apks.isEmpty()) return null

        for (abi in Build.SUPPORTED_ABIS) {
            val abiLower = abi.lowercase()
            val match = apks.firstOrNull { it.optString("name").lowercase().contains(abiLower) }
            if (match != null) return match
        }
        return apks.firstOrNull {
            val n = it.optString("name").lowercase()
            n.contains("universal") || (!n.contains("arm64") && !n.contains("armeabi") && !n.contains("x86"))
        } ?: apks.first()
    }

    fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(Regex("[^0-9]+")).filter { it.isNotBlank() }.map { it.toIntOrNull() ?: 0 }
        val lParts = local.split(Regex("[^0-9]+")).filter { it.isNotBlank() }.map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
