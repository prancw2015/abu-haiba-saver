package com.abuhaiba.saver.engine

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import com.abuhaiba.saver.cookies.CookiesManager
import com.abuhaiba.saver.data.DownloadTask
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.MediaInfo
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.PlatformDetector
import com.abuhaiba.saver.data.PlaylistEntry
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.data.VideoFormatOption
import com.abuhaiba.saver.vault.VaultManager
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

sealed interface EngineState {
    data object Idle : EngineState
    data object Initializing : EngineState
    data class Ready(val version: String) : EngineState
    data class Error(val message: String) : EngineState
}

data class DownloadResult(
    val outputFile: File?,
    val fileSizeBytes: Long
)

class YtDlpEngine(private val context: Context) {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()
    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state.asStateFlow()

    val baseDownloadDir: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AbuHaibaSaver"
        )

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (_state.value is EngineState.Ready) return@withLock true
            _state.value = EngineState.Initializing
            return@withLock try {
                YoutubeDL.getInstance().init(appContext)
                runCatching { FFmpeg.getInstance().init(appContext) }
                    .onFailure { Log.w(TAG, "FFmpeg init warning", it) }
                runCatching { Aria2c.getInstance().init(appContext) }
                    .onFailure { Log.w(TAG, "Aria2c init warning", it) }
                val version = runCatching {
                    YoutubeDL.getInstance().version(appContext)
                }.getOrNull() ?: "مدمج"
                _state.value = EngineState.Ready(version)
                true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize yt-dlp engine", t)
                _state.value = EngineState.Error(
                    "تعذر تهيئة محرك التنزيل: ${t.localizedMessage ?: "خطأ غير معروف"}"
                )
                false
            }
        }
    }

    suspend fun updateEngine(nightly: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        if (!ensureInitialized()) {
            return@withContext Result.failure(IllegalStateException("المحرك غير جاهز بعد"))
        }
        runCatching {
            val channel = if (nightly) {
                YoutubeDL.UpdateChannel._NIGHTLY
            } else {
                YoutubeDL.UpdateChannel._STABLE
            }
            val status = YoutubeDL.getInstance().updateYoutubeDL(appContext, channel)
            val newVersion = runCatching {
                YoutubeDL.getInstance().version(appContext)
            }.getOrNull() ?: "محدّث"
            _state.value = EngineState.Ready(newVersion)
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "تم تحديث المحرك بنجاح ($newVersion)"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "المحرك محدّث بالفعل ($newVersion)"
                else -> "حالة التحديث: ${status?.name ?: "غير معروف"}"
            }
        }
    }

    suspend fun fetchMediaInfo(rawUrl: String, useCookies: Boolean = true): Result<MediaInfo> = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        if (PlatformDetector.detect(cleanUrl) == SocialPlatform.THREADS) {
            return@withContext ThreadsExtractor.fetchMediaInfo(appContext, cleanUrl, useCookies)
        }
        if (!ensureInitialized()) {
            return@withContext Result.failure(IllegalStateException("تعذر تشغيل محرك التحليل"))
        }
        runCatching {
            val request = YoutubeDLRequest(cleanUrl).apply {
                addOption("--dump-single-json")
                addOption("--no-warnings")
                addOption("--ignore-errors")
                if (useCookies && CookiesManager.hasCookies(appContext)) {
                    addOption("--cookies", CookiesManager.cookiesFile(appContext).absolutePath)
                }
                if (PlatformDetector.isLikelyPlaylist(cleanUrl)) {
                    addOption("--flat-playlist")
                } else {
                    addOption("--no-playlist")
                }
            }
            val response = YoutubeDL.getInstance().execute(request)
            val out = response.out.trim()
            if (out.isBlank()) {
                throw IllegalStateException("لم يتم العثور على بيانات لهذا الرابط")
            }
            val jsonLine = out.lineSequence().lastOrNull { it.trim().startsWith("{") } ?: out
            val json = JSONObject(jsonLine)
            parseMediaInfo(cleanUrl, json)
        }.recoverCatching { throwable ->
            throw IllegalStateException(translateError(throwable))
        }
    }

    private fun parseMediaInfo(url: String, json: JSONObject): MediaInfo {
        val platform = PlatformDetector.detect(url)
        val type = json.optString("_type", "")
        val entriesArray = json.optJSONArray("entries")
        val isPlaylist = type == "playlist" || (entriesArray != null && entriesArray.length() > 1)

        if (isPlaylist && entriesArray != null) {
            val entries = mutableListOf<PlaylistEntry>()
            for (i in 0 until entriesArray.length()) {
                val item = entriesArray.optJSONObject(i) ?: continue
                val entryUrl = item.optString("webpage_url").ifBlank {
                    item.optString("url")
                }.let { u ->
                    if (u.startsWith("http")) u
                    else if (platform == SocialPlatform.YOUTUBE && u.isNotBlank()) "https://www.youtube.com/watch?v=$u"
                    else url
                }
                val entryId = item.optString("id", "entry_$i")
                val entryTitle = item.optString("title").ifBlank { "عنصر #${i + 1}" }
                entries.add(
                    PlaylistEntry(
                        id = entryId,
                        title = entryTitle,
                        url = entryUrl,
                        durationSec = item.optLong("duration", 0L),
                        thumbnailUrl = extractBestThumbnail(item),
                        uploader = item.optString("uploader").ifBlank { null }
                    )
                )
            }
            return MediaInfo(
                url = url,
                title = json.optString("title").ifBlank { "قائمة تشغيل (${entries.size} عنصر)" },
                uploader = json.optString("uploader").ifBlank { platform.displayNameAr },
                durationSec = entries.sumOf { it.durationSec },
                thumbnailUrl = extractBestThumbnail(json) ?: entries.firstOrNull()?.thumbnailUrl,
                platform = platform,
                isPlaylist = true,
                playlistEntries = entries,
                availableVideoFormats = defaultFallbackFormats()
            )
        }

        val formats = parseVideoFormats(json.optJSONArray("formats"))
        val title = json.optString("title").ifBlank {
            json.optString("description").lineSequence().firstOrNull()?.take(80)
                ?: "ميديا من ${platform.displayNameAr}"
        }

        return MediaInfo(
            url = json.optString("webpage_url").ifBlank { url },
            title = title,
            uploader = json.optString("uploader")
                .ifBlank { json.optString("channel") }
                .ifBlank { platform.displayNameAr },
            durationSec = json.optLong("duration", 0L),
            thumbnailUrl = extractBestThumbnail(json),
            platform = platform,
            isPlaylist = false,
            availableVideoFormats = formats.ifEmpty { defaultFallbackFormats() },
            imageCount = if (formats.isEmpty() && extractBestThumbnail(json) != null) 1 else 0
        )
    }

    private fun parseVideoFormats(formatsArray: JSONArray?): List<VideoFormatOption> {
        if (formatsArray == null) return emptyList()
        val bestByHeight = linkedMapOf<Int, VideoFormatOption>()
        val targetHeights = listOf(2160, 1440, 1080, 720, 480, 360, 240)

        var bestAudioSize = 0L
        for (i in 0 until formatsArray.length()) {
            val f = formatsArray.optJSONObject(i) ?: continue
            val vcodec = f.optString("vcodec", "none")
            val acodec = f.optString("acodec", "none")
            if (vcodec == "none" && acodec != "none") {
                val sz = f.optLong("filesize", f.optLong("filesize_approx", 0L))
                if (sz > bestAudioSize) bestAudioSize = sz
            }
        }

        for (i in 0 until formatsArray.length()) {
            val f = formatsArray.optJSONObject(i) ?: continue
            val vcodec = f.optString("vcodec", "none")
            if (vcodec == "none") continue
            val rawHeight = f.optInt("height", 0)
            if (rawHeight <= 0) continue

            val bucket = targetHeights.minByOrNull { kotlin.math.abs(it - rawHeight) }
                ?.takeIf { kotlin.math.abs(it - rawHeight) <= 120 }
                ?: rawHeight

            val ext = f.optString("ext", "mp4")
            val acodec = f.optString("acodec", "none")
            val rawSize = f.optLong("filesize", f.optLong("filesize_approx", 0L))
            val totalEst = when {
                rawSize <= 0L -> null
                acodec == "none" && bestAudioSize > 0L -> rawSize + bestAudioSize
                else -> rawSize
            }
            val fps = f.optInt("fps", 0).takeIf { it > 0 }
            val existing = bestByHeight[bucket]
            val shouldReplace = existing == null ||
                (ext == "mp4" && existing.ext != "mp4") ||
                ((totalEst ?: 0L) > (existing.estimatedSizeBytes ?: 0L))

            if (shouldReplace) {
                val label = when {
                    bucket >= 2160 -> "4K Ultra HD"
                    bucket >= 1440 -> "2K Quad HD"
                    bucket >= 1080 -> "Full HD"
                    bucket >= 720 -> "HD"
                    bucket >= 480 -> "SD"
                    else -> "توفير البيانات"
                }
                bestByHeight[bucket] = VideoFormatOption(
                    height = bucket,
                    label = label,
                    badge = "${bucket}p",
                    ext = "mp4",
                    estimatedSizeBytes = totalEst,
                    fps = fps
                )
            }
        }

        return bestByHeight.values.sortedByDescending { it.height }
    }

    private fun extractBestThumbnail(json: JSONObject): String? {
        val direct = json.optString("thumbnail")
        if (direct.startsWith("http")) return direct
        val thumbs = json.optJSONArray("thumbnails") ?: return null
        for (i in thumbs.length() - 1 downTo 0) {
            val url = thumbs.optJSONObject(i)?.optString("url").orEmpty()
            if (url.startsWith("http")) return url
        }
        return null
    }

    private fun defaultFallbackFormats(): List<VideoFormatOption> = listOf(
        VideoFormatOption(2160, "4K Ultra HD", "2160p", "mp4"),
        VideoFormatOption(1440, "2K Quad HD", "1440p", "mp4"),
        VideoFormatOption(1080, "Full HD", "1080p", "mp4"),
        VideoFormatOption(720, "HD", "720p", "mp4"),
        VideoFormatOption(480, "SD", "480p", "mp4"),
        VideoFormatOption(360, "توفير البيانات", "360p", "mp4")
    )

    suspend fun downloadTask(
        task: DownloadTask,
        useCookies: Boolean = true,
        organizeByPlatform: Boolean = false,
        onProgress: (progress: Float, etaSeconds: Long, detail: String) -> Unit
    ): Result<DownloadResult> = withContext(Dispatchers.IO) {
        if (task.platform == SocialPlatform.THREADS || PlatformDetector.detect(task.url) == SocialPlatform.THREADS) {
            val threadsRes = ThreadsExtractor.downloadTask(
                context = appContext,
                task = task,
                useCookies = useCookies,
                baseDownloadDir = baseDownloadDir,
                onProgress = onProgress
            )
            if (threadsRes.isSuccess) return@withContext threadsRes
            return@withContext Result.failure(
                IllegalStateException(
                    threadsRes.exceptionOrNull()?.localizedMessage
                        ?: "تعذر تنزيل منشور ثريدز"
                )
            )
        }
        if (!ensureInitialized()) {
            return@withContext Result.failure(IllegalStateException("محرك التنزيل غير جاهز"))
        }

        val subFolder = when (task.mode) {
            MediaMode.VIDEO -> "Video"
            MediaMode.AUDIO -> "Audio"
            MediaMode.IMAGES -> "Images"
        }
        val targetDir = if (task.saveToVault) {
            VaultManager.vaultDir(appContext).apply { mkdirs() }
        } else if (organizeByPlatform && task.platform != SocialPlatform.OTHER) {
            File(baseDownloadDir, "$subFolder/${task.platform.displayNameEn}").apply { mkdirs() }
        } else {
            File(baseDownloadDir, subFolder).apply { mkdirs() }
        }
        val markerFile = File(appContext.cacheDir, "last_path_${task.id}.txt").apply { delete() }

        val isGenericTitle = task.title.isBlank() ||
            task.title == task.url ||
            task.title.startsWith("ميديا من ") ||
            task.title.matches(Regex("^عنصر #\\d+$"))
        val safeTitle = FormatUtils.sanitizeFileName(task.title).replace("%", "%%")
        val outputTemplate = if (isGenericTitle) {
            "${targetDir.absolutePath}/%(title).100s.%(ext)s"
        } else {
            val uniqueCheck = targetDir.listFiles()?.any { it.nameWithoutExtension.equals(FormatUtils.sanitizeFileName(task.title), ignoreCase = true) } == true
            val finalBase = if (uniqueCheck) "${safeTitle}_${System.currentTimeMillis() % 10000}" else safeTitle
            "${targetDir.absolutePath}/$finalBase.%(ext)s"
        }

        val startTimeMs = System.currentTimeMillis()

        runCatching {
            val request = YoutubeDLRequest(task.url).apply {
                addOption("--no-mtime")
                addOption("--continue")
                addOption("--no-playlist")
                addOption("--newline")
                addOption("--progress")
                addOption("--concurrent-fragments", "8")
                addOption("--socket-timeout", "15")
                addOption("--retries", "3")
                addOption("--fragment-retries", "3")
                addOption("--no-check-certificates")
                addOption("-o", outputTemplate)
                addOption("--print", "after_move:filepath")

                if (useCookies && CookiesManager.hasCookies(appContext)) {
                    addOption("--cookies", CookiesManager.cookiesFile(appContext).absolutePath)
                }

                // Video / Audio trimming (from–to)
                val cleanStart = task.trimStart.trim()
                val cleanEnd = task.trimEnd.trim()
                val hasTrim = cleanStart.isNotEmpty() || cleanEnd.isNotEmpty()
                if (hasTrim && task.mode != MediaMode.IMAGES) {
                    val startExpr = cleanStart.ifEmpty { "00:00" }
                    val endExpr = cleanEnd.ifEmpty { "inf" }
                    addOption("--download-sections", "*$startExpr-$endExpr")
                    addOption("--force-keyframes-at-cuts")
                }

                // YouTube SponsorBlock automatic ad/intro skipping
                if (task.sponsorBlock && task.platform == SocialPlatform.YOUTUBE && task.mode != MediaMode.IMAGES) {
                    addOption("--sponsorblock-remove", "sponsor,intro,outro,selfpromo,interaction")
                }

                if (task.useAria2c && task.mode != MediaMode.IMAGES && !hasTrim) {
                    addOption("--downloader", "libaria2c.so")
                    addOption(
                        "--downloader-args",
                        "aria2c:--min-split-size=1M --max-connection-per-server=16 --split=16 --file-allocation=none --max-tries=3 --retry-wait=1"
                    )
                }

                when (task.mode) {
                    MediaMode.VIDEO -> {
                        val heightExpr = if (task.videoHeight > 0) {
                            "[height<=${task.videoHeight}]"
                        } else {
                            ""
                        }
                        if (task.platform == SocialPlatform.TIKTOK && task.watermarkFree) {
                            addOption(
                                "-f",
                                "bestvideo${heightExpr}[format_note!*=watermark]+bestaudio/best${heightExpr}[format_note!*=watermark]/best${heightExpr}/best"
                            )
                        } else {
                            addOption(
                                "-f",
                                "bestvideo${heightExpr}[ext=mp4]+bestaudio[ext=m4a]/bestvideo${heightExpr}+bestaudio/best${heightExpr}[ext=mp4]/best${heightExpr}/best"
                            )
                        }
                        addOption("--merge-output-format", "mp4")
                        if (task.downloadSubtitles) {
                            addOption("--write-subs")
                            addOption("--write-auto-subs")
                            addOption("--sub-langs", "ar,en")
                            addOption("--embed-subs")
                        }
                    }

                    MediaMode.AUDIO -> {
                        addOption("-x")
                        addOption("--audio-format", task.audioFormat.extension)
                        addOption("--audio-quality", "${task.audioBitrate.kbps}K")
                        if (task.embedMetadata) {
                            addOption("--add-metadata")
                            if (task.audioFormat != com.abuhaiba.saver.data.AudioFormat.WAV) {
                                addOption("--embed-thumbnail")
                            }
                        }
                    }

                    MediaMode.IMAGES -> {
                        addOption("--skip-download")
                        addOption("--write-all-thumbnails")
                        addOption("--convert-thumbnails", "jpg")
                    }
                }
            }

            var printedPath: String? = null
            var lastDetail = "جاري الاتصال بالخادم..."

            YoutubeDL.getInstance().execute(request, task.id) { progress, etaInSeconds, line ->
                val cleanLine = line.orEmpty().trim()
                if (cleanLine.startsWith(targetDir.absolutePath)) {
                    printedPath = cleanLine
                }
                when {
                    cleanLine.contains("[Merger]") || cleanLine.contains("Merging formats") -> {
                        lastDetail = "جاري دمج الفيديو والصوت..."
                        onProgress(progress.coerceAtLeast(95f), etaInSeconds, lastDetail)
                    }
                    cleanLine.contains("[SponsorBlock]") -> {
                        lastDetail = "جاري إزالة المقاطع الدعائية (SponsorBlock)..."
                        onProgress(progress.coerceAtLeast(90f), etaInSeconds, lastDetail)
                    }
                    cleanLine.contains("[ExtractAudio]") -> {
                        lastDetail = "جاري تحويل الصوت إلى ${task.audioFormat.label}..."
                        onProgress(progress.coerceAtLeast(92f), etaInSeconds, lastDetail)
                    }
                    cleanLine.contains("[EmbedThumbnail]") -> {
                        lastDetail = "جاري تضمين صورة الغلاف..."
                        onProgress(98f, etaInSeconds, lastDetail)
                    }
                    cleanLine.contains("Destination:") -> {
                        lastDetail = "جاري بدء الحفظ..."
                        onProgress(progress.coerceAtLeast(0f), etaInSeconds, lastDetail)
                    }
                    progress >= 0f -> {
                        val etaText = if (etaInSeconds > 0) " • متبقي ${FormatUtils.formatEta(etaInSeconds)}" else ""
                        lastDetail = "${progress.toInt()}%$etaText"
                        onProgress(progress.coerceIn(0f, 100f), etaInSeconds, lastDetail)
                    }
                }
            }

            val resolvedFile = printedPath?.let { File(it) }?.takeIf { it.exists() }
                ?: findNewestFile(targetDir, startTimeMs)

            if (resolvedFile != null && resolvedFile.exists() && !task.saveToVault) {
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(resolvedFile.absolutePath),
                    null,
                    null
                )
            }

            markerFile.delete()
            DownloadResult(
                outputFile = resolvedFile,
                fileSizeBytes = resolvedFile?.length() ?: 0L
            )
        }.recoverCatching { throwable ->
            markerFile.delete()
            throw IllegalStateException(translateError(throwable))
        }
    }

    fun cancelDownload(taskId: String) {
        ThreadsExtractor.cancel(taskId)
        runCatching {
            YoutubeDL.getInstance().destroyProcessById(taskId)
        }
    }

    private fun findNewestFile(dir: File, sinceMs: Long): File? {
        return dir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?.filter { it.lastModified() >= sinceMs - 2000L }
            ?.maxByOrNull { it.lastModified() }
    }

    private fun translateError(t: Throwable): String {
        val msg = t.message.orEmpty()
        return when {
            msg.contains("Sign in to confirm you’re not a bot", true) ||
                msg.contains("not a bot", true) ->
                "المنصة تطلب تسجيل الدخول للتحقق (Bot Check) — افتح صفحة تسجيل الدخول والكوكيز ثم أعد المحاولة."
            msg.contains("Private video", true) || msg.contains("login", true) ||
                msg.contains("cookies", true) || msg.contains("Sign in", true) ||
                msg.contains("authentication", true) ->
                "هذا المحتوى خاص أو يتطلب تسجيل الدخول — سجّل دخولك إلى المنصة من داخل التطبيق ثم أعد المحاولة."
            msg.contains("429", true) || msg.contains("Too Many Requests", true) ->
                "تم تجاوز حد الطلبات مؤقتاً (429) — انتظر دقيقة ثم أعد المحاولة."
            msg.contains("403", true) || msg.contains("Forbidden", true) ->
                "رفض الخادم التنزيل (403) — جرّب تحديث محرك yt-dlp من الإعدادات أو تسجيل الدخول بالكوكيز."
            msg.contains("geo", true) || msg.contains("country", true) ->
                "هذا المحتوى مقيّد جغرافياً في منطقتك."
            msg.contains("Unsupported URL", true) ->
                "عذراً، هذا الرابط غير مدعوم حالياً."
            msg.contains("Video unavailable", true) || msg.contains("404", true) ->
                "الفيديو غير متاح أو تم حذفه."
            msg.contains("Unable to resolve host", true) || msg.contains("network", true) ||
                msg.contains("timed out", true) ->
                "تعذر الاتصال بالإنترنت، تحقق من الشبكة وحاول مجدداً."
            msg.contains("Cancelled", true) || msg.contains("destroyed", true) ->
                "تم إلغاء التنزيل."
            msg.isNotBlank() -> msg.take(180)
            else -> "حدث خطأ أثناء التنزيل."
        }
    }

    companion object {
        private const val TAG = "YtDlpEngine"

        fun errorNeedsLogin(errorMessage: String?): Boolean {
            if (errorMessage.isNullOrBlank()) return false
            val lower = errorMessage.lowercase()
            return lower.contains("تسجيل الدخول") ||
                lower.contains("الكوكيز") ||
                lower.contains("login") ||
                lower.contains("cookies") ||
                lower.contains("bot check") ||
                lower.contains("محتوى خاص")
        }

        fun detectLoginPlatform(errorMessage: String?, url: String?): SocialPlatform? {
            if (!errorNeedsLogin(errorMessage)) return null
            val detected = PlatformDetector.detect(url)
            return if (detected != SocialPlatform.OTHER && detected != SocialPlatform.WHATSAPP) detected else null
        }
    }
}
