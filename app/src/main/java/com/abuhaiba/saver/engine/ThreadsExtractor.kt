package com.abuhaiba.saver.engine

import android.content.Context
import android.media.MediaScannerConnection
import android.util.Log
import com.abuhaiba.saver.cookies.CookiesManager
import com.abuhaiba.saver.converter.MediaConverter
import com.abuhaiba.saver.data.DownloadTask
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.MediaInfo
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.data.VideoFormatOption
import com.abuhaiba.saver.vault.VaultManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ThreadsPostMedia(
    val canonicalUrl: String,
    val postCode: String,
    val title: String,
    val uploader: String,
    val thumbnailUrl: String?,
    val videoCandidates: List<ThreadsVideoCandidate>,
    val imageUrl: String?
)

data class ThreadsVideoCandidate(
    val url: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long? = null
)

object ThreadsExtractor {

    private const val TAG = "ThreadsExtractor"
    private const val CRAWLER_UA = "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    private const val BROWSER_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val postCodeRegex = Regex("""/(?:post|t)/([A-Za-z0-9_-]+)""")
    private val ogImageRegex = Regex("""property="og:image"\s+content="([^"]+)"""")
    private val ogTitleRegex = Regex("""property="og:title"\s+content="([^"]+)"""")
    private val ogDescRegex = Regex("""property="og:description"\s+content="([^"]+)"""")
    private val ogVideoRegex = Regex("""property="og:video(?::secure_url)?"\s+content="([^"]+)"""")

    @Volatile
    private var activeCancelledIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun cancel(taskId: String) {
        activeCancelledIds.add(taskId)
    }

    suspend fun fetchMediaInfo(
        context: Context,
        rawUrl: String,
        useCookies: Boolean
    ): Result<MediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val media = resolvePost(context, rawUrl, useCookies)
            val formats = if (media.videoCandidates.isNotEmpty()) {
                val bestByHeight = linkedMapOf<Int, VideoFormatOption>()
                media.videoCandidates
                    .sortedByDescending { it.height * it.width }
                    .forEach { cand ->
                        val h = if (cand.height > 0) cand.height else 720
                        val existing = bestByHeight[h]
                        val size = cand.sizeBytes ?: fetchContentLength(cand.url)
                        if (existing == null || (size ?: 0L) > (existing.estimatedSizeBytes ?: 0L)) {
                            val label = when {
                                h >= 1440 -> "2K HD"
                                h >= 1080 -> "Full HD"
                                h >= 720 -> "HD"
                                else -> "SD"
                            }
                            bestByHeight[h] = VideoFormatOption(
                                height = h,
                                label = label,
                                badge = "${h}p",
                                ext = "mp4",
                                estimatedSizeBytes = size
                            )
                        }
                    }
                bestByHeight.values.sortedByDescending { it.height }
            } else {
                listOf(VideoFormatOption(1080, "صورة HD", "HD", "jpg"))
            }

            MediaInfo(
                url = media.canonicalUrl,
                title = media.title,
                uploader = media.uploader,
                durationSec = 0L,
                thumbnailUrl = media.thumbnailUrl ?: media.imageUrl,
                platform = SocialPlatform.THREADS,
                isPlaylist = false,
                availableVideoFormats = formats,
                imageCount = if (media.videoCandidates.isEmpty() && media.imageUrl != null) 1 else 0
            )
        }
    }

    suspend fun downloadTask(
        context: Context,
        task: DownloadTask,
        useCookies: Boolean,
        baseDownloadDir: File,
        onProgress: (progress: Float, etaSeconds: Long, detail: String) -> Unit
    ): Result<DownloadResult> = withContext(Dispatchers.IO) {
        activeCancelledIds.remove(task.id)
        runCatching {
            onProgress(2f, -1L, "جاري تحليل رابط ثريدز...")
            val media = resolvePost(context, task.url, useCookies)

            val subFolder = when (task.mode) {
                MediaMode.VIDEO -> "Video"
                MediaMode.AUDIO -> "Audio"
                MediaMode.IMAGES -> "Images"
            }
            val targetDir = if (task.saveToVault) {
                VaultManager.vaultDir(context).apply { mkdirs() }
            } else {
                File(baseDownloadDir, subFolder).apply { mkdirs() }
            }

            val baseName = FormatUtils.sanitizeFileName(
                if (task.title.isNotBlank() && !task.title.startsWith("ميديا من")) task.title else media.title
            )
            val idSuffix = media.postCode.ifBlank { "${System.currentTimeMillis() % 100000}" }

            val wantImage = task.mode == MediaMode.IMAGES || media.videoCandidates.isEmpty()
            val finalFile: File

            if (wantImage) {
                val imgUrl = media.imageUrl ?: media.thumbnailUrl
                    ?: throw IllegalStateException("لم يتم العثور على صورة أو فيديو في منشور ثريدز هذا")
                finalFile = File(targetDir, "$baseName [$idSuffix].jpg")
                downloadDirectFile(task.id, imgUrl, finalFile, onProgress)
            } else {
                // Pick video candidate closest to requested height (or highest available)
                val sorted = media.videoCandidates.sortedByDescending { it.height }
                val chosen = if (task.videoHeight > 0) {
                    sorted.firstOrNull { it.height <= task.videoHeight } ?: sorted.last()
                } else {
                    sorted.first()
                }

                if (task.mode == MediaMode.VIDEO && task.trimStart.isBlank() && task.trimEnd.isBlank()) {
                    finalFile = File(targetDir, "$baseName [$idSuffix].mp4")
                    downloadDirectFile(task.id, chosen.url, finalFile, onProgress)
                } else {
                    // Download to temp MP4 then run FFmpeg for Audio extraction or Trimming
                    val tempVideo = File(context.cacheDir, "threads_${task.id}.mp4")
                    try {
                        downloadDirectFile(task.id, chosen.url, tempVideo) { pct, eta, detail ->
                            onProgress((pct * 0.8f).coerceIn(0f, 80f), eta, detail)
                        }
                        if (task.mode == MediaMode.AUDIO) {
                            onProgress(85f, -1L, "جاري تحويل الصوت إلى ${task.audioFormat.label}...")
                            val outFmt = when (task.audioFormat) {
                                com.abuhaiba.saver.data.AudioFormat.MP3 -> com.abuhaiba.saver.data.AudioOutputFormat.MP3
                                com.abuhaiba.saver.data.AudioFormat.M4A -> com.abuhaiba.saver.data.AudioOutputFormat.M4A
                                com.abuhaiba.saver.data.AudioFormat.OPUS -> com.abuhaiba.saver.data.AudioOutputFormat.OPUS
                                com.abuhaiba.saver.data.AudioFormat.WAV -> com.abuhaiba.saver.data.AudioOutputFormat.WAV
                            }
                            val conv = MediaConverter.convertAudio(
                                context = context,
                                inputFile = tempVideo,
                                outputFormat = outFmt,
                                bitrate = task.audioBitrate,
                                trimStart = task.trimStart,
                                trimEnd = task.trimEnd
                            ) { pct, detail ->
                                onProgress(80f + pct * 0.19f, -1L, detail)
                            }.getOrThrow()
                            finalFile = File(targetDir, "$baseName [$idSuffix].${outFmt.ext}")
                            conv.copyTo(finalFile, overwrite = true)
                            conv.delete()
                        } else {
                            onProgress(85f, -1L, "جاري قص الفيديو...")
                            val conv = MediaConverter.convertVideo(
                                context = context,
                                inputFile = tempVideo,
                                outputFormat = com.abuhaiba.saver.data.VideoOutputFormat.MP4,
                                scaleHeight = 0,
                                trimStart = task.trimStart,
                                trimEnd = task.trimEnd
                            ) { pct, detail ->
                                onProgress(80f + pct * 0.19f, -1L, detail)
                            }.getOrThrow()
                            finalFile = File(targetDir, "$baseName [$idSuffix].mp4")
                            conv.copyTo(finalFile, overwrite = true)
                            conv.delete()
                        }
                    } finally {
                        tempVideo.delete()
                    }
                }
            }

            if (finalFile.exists() && !task.saveToVault) {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(finalFile.absolutePath),
                    null,
                    null
                )
            }
            DownloadResult(outputFile = finalFile, fileSizeBytes = finalFile.length())
        }.also {
            activeCancelledIds.remove(task.id)
        }
    }

    private fun resolvePost(context: Context, rawUrl: String, useCookies: Boolean): ThreadsPostMedia {
        val cleanInput = rawUrl.trim()
            .replace("http://", "https://")
        val cookieHeader = if (useCookies && CookiesManager.hasCookies(context)) {
            buildCookieHeader(context)
        } else null

        val (finalUrl, html) = fetchHtmlFollowingRedirects(cleanInput, cookieHeader)
        if (html.isBlank()) {
            throw IllegalStateException("تعذر قراءة صفحة ثريدز، تحقق من الاتصال بالإنترنت")
        }

        val canonicalUrl = finalUrl.substringBefore("?xmt=").substringBefore("&xmt=")
        val postCode = postCodeRegex.find(finalUrl)?.groupValues?.get(1)
            ?: postCodeRegex.find(cleanInput)?.groupValues?.get(1)
            ?: ""

        val ogTitle = ogTitleRegex.find(html)?.groupValues?.get(1)?.let(::decodeHtml)
        val ogDesc = ogDescRegex.find(html)?.groupValues?.get(1)?.let(::decodeHtml)
        val ogImage = ogImageRegex.find(html)?.groupValues?.get(1)?.let(::decodeHtml)
        val ogVideo = ogVideoRegex.find(html)?.groupValues?.get(1)?.let(::decodeHtml)

        val uploader = ogTitle
            ?.replace(" on Threads", "", ignoreCase = true)
            ?.trim()
            ?.ifBlank { "Threads" }
            ?: "Threads"

        val title = ogDesc
            ?.lineSequence()
            ?.firstOrNull { it.isNotBlank() }
            ?.take(90)
            ?: ogTitle
            ?: "منشور من ثريدز"

        val videoCandidates = extractTargetVideoVersions(html, postCode).toMutableList()
        if (videoCandidates.isEmpty() && !ogVideo.isNullOrBlank()) {
            videoCandidates.add(ThreadsVideoCandidate(ogVideo, 0, 0))
        }

        if (videoCandidates.isEmpty() && ogImage.isNullOrBlank()) {
            throw IllegalStateException(
                "لم يتم العثور على فيديو أو صورة عامة في هذا المنشور — قد يكون الحساب خاصاً (جرّب تسجيل الدخول عبر الكوكيز في تبويب الأدوات)."
            )
        }

        Log.d(TAG, "Resolved Threads post=$postCode videos=${videoCandidates.size} hasImg=${!ogImage.isNullOrBlank()}")
        return ThreadsPostMedia(
            canonicalUrl = canonicalUrl,
            postCode = postCode,
            title = title,
            uploader = uploader,
            thumbnailUrl = ogImage,
            videoCandidates = videoCandidates,
            imageUrl = ogImage
        )
    }

    private fun extractTargetVideoVersions(html: String, postCode: String): List<ThreadsVideoCandidate> {
        val candidates = mutableListOf<ThreadsVideoCandidate>()

        // Narrow search right before the target post's `"code":"<postCode>"` so we never grab replies
        val searchSlice = if (postCode.isNotBlank()) {
            val codeToken = "\"code\":\"$postCode\""
            val codeIdx = html.indexOf(codeToken)
            if (codeIdx > 0) {
                html.substring(maxOf(0, codeIdx - 12000), codeIdx)
            } else {
                html
            }
        } else {
            html
        }

        val marker = "\"video_versions\":["
        val startIdx = if (postCode.isNotBlank()) {
            searchSlice.lastIndexOf(marker)
        } else {
            searchSlice.indexOf(marker)
        }
        val arrayStart = if (startIdx >= 0) {
            startIdx + marker.length - 1
        } else {
            // Fallback to first video_versions anywhere in page
            val fallback = html.indexOf(marker)
            if (fallback < 0) return emptyList()
            return parseVideoVersionsArray(html, fallback + marker.length - 1)
        }

        candidates.addAll(parseVideoVersionsArray(searchSlice, arrayStart))
        return candidates
    }

    private fun parseVideoVersionsArray(source: String, openBracketIdx: Int): List<ThreadsVideoCandidate> {
        val list = mutableListOf<ThreadsVideoCandidate>()
        var depth = 0
        var endIdx = -1
        var inString = false
        var escaped = false
        for (i in openBracketIdx until source.length) {
            val c = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '[') depth++
                else if (c == ']') {
                    depth--
                    if (depth == 0) {
                        endIdx = i
                        break
                    }
                }
            }
        }
        if (endIdx <= openBracketIdx) return emptyList()

        runCatching {
            val arr = JSONArray(source.substring(openBracketIdx, endIdx + 1))
            val seenUrls = hashSetOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.startsWith("http") && seenUrls.add(url)) {
                    list.add(
                        ThreadsVideoCandidate(
                            url = url,
                            width = obj.optInt("width", 0),
                            height = obj.optInt("height", 0)
                        )
                    )
                }
            }
        }.onFailure {
            Log.w(TAG, "Failed parsing Threads video_versions JSON", it)
        }
        return list
    }

    private fun fetchHtmlFollowingRedirects(startUrl: String, cookieHeader: String?): Pair<String, String> {
        var currentUrl = startUrl
        repeat(8) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("User-Agent", CRAWLER_UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return currentUrl to ""
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    conn.disconnect()
                } else {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    return currentUrl to body
                }
            } finally {
                conn.disconnect()
            }
        }
        return currentUrl to ""
    }

    private fun downloadDirectFile(
        taskId: String,
        mediaUrl: String,
        outFile: File,
        onProgress: (Float, Long, String) -> Unit
    ) {
        val conn = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20000
            readTimeout = 45000
            setRequestProperty("User-Agent", BROWSER_UA)
        }
        try {
            val total = conn.contentLengthLong
            val startTime = System.currentTimeMillis()
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)
            conn.inputStream.use { input ->
                outFile.outputStream().use { output ->
                    while (true) {
                        if (activeCancelledIds.contains(taskId)) {
                            outFile.delete()
                            throw IllegalStateException("تم إلغاء التنزيل.")
                        }
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.1)
                        val speed = downloaded / elapsedSec
                        val pct = if (total > 0L) (downloaded * 100f / total).coerceIn(0f, 100f) else 0f
                        val eta = if (total > 0L && speed > 1.0) ((total - downloaded) / speed).toLong() else -1L
                        val etaText = if (eta > 0) " • متبقي ${FormatUtils.formatEta(eta)}" else ""
                        val sizeText = if (total > 0L) {
                            "${FormatUtils.formatBytes(downloaded)} / ${FormatUtils.formatBytes(total)}"
                        } else FormatUtils.formatBytes(downloaded)
                        onProgress(pct, eta, "${pct.toInt()}% • $sizeText$etaText")
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchContentLength(mediaUrl: String): Long? {
        return runCatching {
            val conn = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("User-Agent", BROWSER_UA)
            }
            try {
                conn.contentLengthLong.takeIf { it > 0L }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun buildCookieHeader(context: Context): String? {
        val file = CookiesManager.cookiesFile(context)
        if (!file.exists()) return null
        val pairs = mutableListOf<String>()
        runCatching {
            file.forEachLine { line ->
                if (line.isBlank() || line.startsWith("#")) return@forEachLine
                val parts = line.split('\t')
                if (parts.size >= 7) {
                    val domain = parts[0].lowercase()
                    if (domain.contains("threads") || domain.contains("instagram")) {
                        pairs.add("${parts[5]}=${parts[6]}")
                    }
                }
            }
        }
        return pairs.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    private fun decodeHtml(raw: String): String {
        return raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#064;", "@")
            .replace("&#x27;", "'")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
            }
            .replace(Regex("&#x([0-9a-fA-F]+);")) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
            }
    }
}
