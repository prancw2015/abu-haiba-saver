package com.abuhaiba.saver.data

import androidx.compose.ui.graphics.Color

enum class SocialPlatform(
    val displayNameAr: String,
    val displayNameEn: String,
    val colorHex: Long,
    val domains: List<String>
) {
    YOUTUBE(
        displayNameAr = "يوتيوب",
        displayNameEn = "YouTube",
        colorHex = 0xFFFF0033,
        domains = listOf("youtube.com", "youtu.be", "music.youtube.com", "m.youtube.com")
    ),
    FACEBOOK(
        displayNameAr = "فيسبوك",
        displayNameEn = "Facebook",
        colorHex = 0xFF1877F2,
        domains = listOf("facebook.com", "fb.watch", "fb.com", "m.facebook.com", "web.facebook.com")
    ),
    INSTAGRAM(
        displayNameAr = "إنستغرام",
        displayNameEn = "Instagram",
        colorHex = 0xFFE1306C,
        domains = listOf("instagram.com", "instagr.am")
    ),
    THREADS(
        displayNameAr = "ثريدز",
        displayNameEn = "Threads",
        colorHex = 0xFF6B7280,
        domains = listOf("threads.net", "threads.com")
    ),
    TIKTOK(
        displayNameAr = "تيك توك",
        displayNameEn = "TikTok",
        colorHex = 0xFFFE2C55,
        domains = listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com")
    ),
    X_TWITTER(
        displayNameAr = "إكس",
        displayNameEn = "X",
        colorHex = 0xFF1DA1F2,
        domains = listOf("twitter.com", "x.com", "t.co")
    ),
    REDDIT(
        displayNameAr = "ريديت",
        displayNameEn = "Reddit",
        colorHex = 0xFFFF4500,
        domains = listOf("reddit.com", "redd.it", "v.redd.it")
    ),
    WHATSAPP(
        displayNameAr = "واتساب",
        displayNameEn = "WhatsApp",
        colorHex = 0xFF25D366,
        domains = listOf("whatsapp.com")
    ),
    OTHER(
        displayNameAr = "رابط ويب",
        displayNameEn = "Web",
        colorHex = 0xFF10B981,
        domains = emptyList()
    );

    val color: Color get() = Color(colorHex)
}

enum class MediaMode(val labelAr: String) {
    VIDEO("فيديو"),
    AUDIO("صوت فقط"),
    IMAGES("صور")
}

enum class VideoQualityPreset(val height: Int, val labelAr: String, val badge: String) {
    BEST(0, "أفضل جودة متاحة", "BEST"),
    Q2160(2160, "فائق الدقة 4K", "2160p"),
    Q1440(1440, "دقة عالية 2K", "1440p"),
    Q1080(1080, "Full HD", "1080p"),
    Q720(720, "HD", "720p"),
    Q480(480, "متوسطة SD", "480p"),
    Q360(360, "توفير البيانات", "360p");

    companion object {
        fun fromHeight(height: Int): VideoQualityPreset =
            entries.firstOrNull { it.height == height } ?: BEST
    }
}

enum class AudioFormat(val extension: String, val label: String) {
    MP3("mp3", "MP3"),
    M4A("m4a", "M4A"),
    OPUS("opus", "OPUS"),
    WAV("wav", "WAV")
}

enum class AudioBitrate(val kbps: String, val labelAr: String) {
    B320("320", "320 kbps (ممتازة)"),
    B192("192", "192 kbps (عالية)"),
    B128("128", "128 kbps (متوازنة)"),
    B64("64", "64 kbps (حجم صغير)")
}

enum class ThemeMode(val labelAr: String) {
    DARK("داكن"),
    LIGHT("فاتح"),
    SCHEDULED("حسب الوقت"),
    SYSTEM("تلقائي")
}

data class VideoFormatOption(
    val height: Int,
    val label: String,
    val badge: String,
    val ext: String,
    val estimatedSizeBytes: Long? = null,
    val fps: Int? = null
)

data class PlaylistEntry(
    val id: String,
    val title: String,
    val url: String,
    val durationSec: Long = 0,
    val thumbnailUrl: String? = null,
    val uploader: String? = null
)

data class MediaInfo(
    val url: String,
    val title: String,
    val uploader: String,
    val durationSec: Long,
    val thumbnailUrl: String?,
    val platform: SocialPlatform,
    val isPlaylist: Boolean = false,
    val playlistEntries: List<PlaylistEntry> = emptyList(),
    val availableVideoFormats: List<VideoFormatOption> = emptyList(),
    val imageCount: Int = 0
)

enum class DownloadStatus(val labelAr: String) {
    QUEUED("في الانتظار"),
    SCHEDULED("مجدول"),
    WAITING_WIFI("بانتظار Wi-Fi"),
    DOWNLOADING("جاري التنزيل"),
    MERGING("جاري المعالجة والدمج"),
    COMPLETED("مكتمل"),
    FAILED("فشل التنزيل"),
    CANCELLED("ملغي")
}

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val platform: SocialPlatform,
    val mode: MediaMode,
    val videoHeight: Int = 1080,
    val audioFormat: AudioFormat = AudioFormat.MP3,
    val audioBitrate: AudioBitrate = AudioBitrate.B320,
    val downloadSubtitles: Boolean = false,
    val embedMetadata: Boolean = true,
    val watermarkFree: Boolean = true,
    val useAria2c: Boolean = true,
    val sponsorBlock: Boolean = false,
    val trimStart: String = "",
    val trimEnd: String = "",
    val saveToVault: Boolean = false,
    val scheduledAtMillis: Long? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val etaSeconds: Long = -1L,
    val statusDetail: String = "في قائمة الانتظار...",
    val outputPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val qualityBadge: String
        get() {
            val base = when (mode) {
                MediaMode.VIDEO -> if (videoHeight > 0) "${videoHeight}p MP4" else "BEST MP4"
                MediaMode.AUDIO -> "${audioFormat.label} ${audioBitrate.kbps}k"
                MediaMode.IMAGES -> "صور HD"
            }
            return if (trimStart.isNotBlank() || trimEnd.isNotBlank()) "$base • قص" else base
        }
}

data class HistoryItem(
    val id: String,
    val url: String,
    val title: String,
    val thumbnailUrl: String? = null,
    val platform: SocialPlatform,
    val mode: MediaMode,
    val qualityBadge: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val completedAt: Long = System.currentTimeMillis(),
    val inVault: Boolean = false
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultVideoQuality: VideoQualityPreset = VideoQualityPreset.Q1080,
    val defaultAudioFormat: AudioFormat = AudioFormat.MP3,
    val defaultAudioBitrate: AudioBitrate = AudioBitrate.B320,
    val embedAudioMetadata: Boolean = true,
    val useAria2c: Boolean = true,
    val autoDetectClipboard: Boolean = true,
    val tikTokNoWatermark: Boolean = true,
    val downloadSubtitles: Boolean = false,
    val sponsorBlockEnabled: Boolean = false,
    val wifiOnly: Boolean = false,
    val organizeByPlatform: Boolean = false,
    val useCookies: Boolean = true,
    val cookiesCount: Int = 0,
    val vaultPinHash: String? = null,
    val vaultBiometricEnabled: Boolean = true,
    val vaultFailedAttempts: Int = 0,
    val vaultLockoutUntilMs: Long = 0L,
    val maxConcurrentDownloads: Int = 2,
    val whatsappTreeUri: String? = null,
    val whatsappBusinessTreeUri: String? = null,
    val pendingUpdateApkPath: String? = null,
    val pendingUpdateVersion: String? = null,
    val ytDlpVersionLabel: String = "مدمج (جاهز)"
)

data class WhatsAppStatusItem(
    val id: String,
    val name: String,
    val uriString: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val isBusiness: Boolean
)

// v2: Library & Audio Playlists
data class LibraryMediaItem(
    val path: String,
    val name: String,
    val mode: MediaMode,
    val sizeBytes: Long,
    val lastModified: Long,
    val folderLabel: String
)

data class AudioPlaylist(
    val id: String,
    val name: String,
    val trackPaths: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

// v2: Format Converter
enum class ConverterMode(val labelAr: String) {
    VIDEO("فيديو"),
    AUDIO("صوت"),
    IMAGE("صور")
}

enum class VideoCompressPreset(val labelAr: String, val targetSizeMb: Int?, val crf: Int?) {
    ORIGINAL("أصلي", null, 23),
    BALANCED("متوازن", null, 27),
    WHATSAPP_16MB("واتساب 16MB", 15, null),
    TELEGRAM_50MB("تيليجرام 50MB", 48, null)
}

enum class VideoOutputFormat(val ext: String, val label: String) {
    MP4("mp4", "MP4"),
    MKV("mkv", "MKV"),
    WEBM("webm", "WEBM"),
    MOV("mov", "MOV"),
    AVI("avi", "AVI"),
    GIF("gif", "GIF متحرك")
}

enum class AudioOutputFormat(val ext: String, val label: String) {
    MP3("mp3", "MP3"),
    M4A("m4a", "M4A"),
    WAV("wav", "WAV"),
    FLAC("flac", "FLAC"),
    OGG("ogg", "OGG"),
    OPUS("opus", "OPUS"),
    AAC("aac", "AAC")
}

enum class ImageOutputFormat(val ext: String, val label: String) {
    JPG("jpg", "JPG"),
    PNG("png", "PNG"),
    WEBP("webp", "WEBP")
}

enum class CookieSitePreset(val titleAr: String, val url: String, val desktopUrl: String, val platform: SocialPlatform) {
    INSTAGRAM("إنستغرام", "https://www.instagram.com/accounts/login/", "https://www.instagram.com/accounts/login/", SocialPlatform.INSTAGRAM),
    FACEBOOK("فيسبوك", "https://m.facebook.com/login/", "https://www.facebook.com/login/", SocialPlatform.FACEBOOK),
    THREADS("ثريدز", "https://www.threads.com/login", "https://www.threads.com/login", SocialPlatform.THREADS),
    YOUTUBE("يوتيوب", "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2F", "https://www.youtube.com/account", SocialPlatform.YOUTUBE),
    TIKTOK("تيك توك", "https://www.tiktok.com/login", "https://www.tiktok.com/login", SocialPlatform.TIKTOK),
    X_TWITTER("إكس (تويتر)", "https://x.com/i/flow/login", "https://x.com/i/flow/login", SocialPlatform.X_TWITTER),
    REDDIT("ريديت", "https://www.reddit.com/login/", "https://old.reddit.com/login/", SocialPlatform.REDDIT);

    companion object {
        fun forPlatform(platform: SocialPlatform?): CookieSitePreset = when (platform) {
            SocialPlatform.FACEBOOK -> FACEBOOK
            SocialPlatform.INSTAGRAM -> INSTAGRAM
            SocialPlatform.THREADS -> THREADS
            SocialPlatform.YOUTUBE -> YOUTUBE
            SocialPlatform.TIKTOK -> TIKTOK
            SocialPlatform.X_TWITTER -> X_TWITTER
            SocialPlatform.REDDIT -> REDDIT
            else -> INSTAGRAM
        }
    }
}

data class VaultItem(
    val fileName: String,
    val displayName: String,
    val path: String,
    val mode: MediaMode,
    val sizeBytes: Long,
    val addedAt: Long
)
