package com.abuhaiba.saver.studio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioOutputFormat
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.VideoOutputFormat
import com.abuhaiba.saver.engine.FfmpegRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

enum class StudioMode(val labelAr: String) {
    RINGTONE("صانع النغمات"),
    VIDEO_TRIM("قص الفيديو"),
    AUDIO_TRIM("قص الصوت")
}

enum class ToneType(val labelAr: String, val ringtoneManagerType: Int) {
    RINGTONE("نغمة رنين", RingtoneManager.TYPE_RINGTONE),
    NOTIFICATION("إشعار", RingtoneManager.TYPE_NOTIFICATION),
    ALARM("منبّه", RingtoneManager.TYPE_ALARM)
}

data class StudioMediaInfo(
    val file: File,
    val displayName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val hasVideo: Boolean,
    val thumbnail: Bitmap?
)

object RingtoneStudioEngine {

    private const val RUNNER_KEY = "ringtone_studio"

    val ringtonesDir: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AbuHaibaSaver/Ringtones"
        ).apply { mkdirs() }

    val editedDir: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AbuHaibaSaver/Edited"
        ).apply { mkdirs() }

    fun cancelCurrent() {
        FfmpegRunner.cancel(RUNNER_KEY)
    }

    suspend fun copyAndProbeUri(context: Context, uri: Uri, fallbackExt: String = "mp4"): Result<StudioMediaInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    ?: "media_${System.currentTimeMillis()}.$fallbackExt"
                val safeName = FormatUtils.sanitizeFileName(displayName)
                val studioCache = File(context.cacheDir, "studio").apply {
                    if (exists()) listFiles()?.forEach { it.delete() }
                    mkdirs()
                }
                val tempFile = File(studioCache, "in_${System.currentTimeMillis()}_$safeName")
                resolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("تعذر قراءة الملف المختار")
                probeFile(tempFile, displayName)
            }
        }

    fun probeFile(file: File, displayName: String = file.name): StudioMediaInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val thumb = if (hasVideo) {
                runCatching {
                    val atUs = if (durationMs > 1000L) 500_000L else 0L
                    retriever.getFrameAtTime(atUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
            } else null
            StudioMediaInfo(
                file = file,
                displayName = displayName,
                durationMs = durationMs.coerceAtLeast(1000L),
                sizeBytes = file.length(),
                width = width,
                height = height,
                hasVideo = hasVideo,
                thumbnail = thumb
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Fast waveform envelope sampling using MediaExtractor packet byte energy
     * (never decodes whole PCM stream, instant on long videos/audio, safe fallback).
     */
    suspend fun extractWaveformAmplitudes(file: File, bars: Int = 56): List<Float> =
        withContext(Dispatchers.IO) {
            val safeBars = bars.coerceIn(16, 120)
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                var audioTrack = -1
                var durationUs = 0L
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrack = i
                        durationUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            fmt.getLong(MediaFormat.KEY_DURATION)
                        } else 0L
                        break
                    }
                }
                if (audioTrack < 0 || durationUs <= 0L) {
                    return@withContext defaultWaveform(file.name, safeBars)
                }
                extractor.selectTrack(audioTrack)
                val buffer = ByteBuffer.allocate(16 * 1024)
                val energies = FloatArray(safeBars)
                val stepUs = (durationUs / safeBars).coerceAtLeast(1L)

                for (i in 0 until safeBars) {
                    val targetUs = i * stepUs
                    extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size > 0) {
                        var sum = 0L
                        val step = (size / 64).coerceAtLeast(1)
                        var count = 0
                        var idx = 0
                        while (idx < size) {
                            sum += abs(buffer.get(idx).toInt())
                            count++
                            idx += step
                        }
                        energies[i] = if (count > 0) sum.toFloat() / count.toFloat() else 0f
                    }
                }
                val maxVal = energies.maxOrNull()?.takeIf { it > 1f } ?: 1f
                energies.map { (it / maxVal).coerceIn(0.14f, 1f) }
            } catch (_: Throwable) {
                defaultWaveform(file.name, safeBars)
            } finally {
                runCatching { extractor.release() }
            }
        }

    private fun defaultWaveform(seed: String, bars: Int): List<Float> {
        val offset = seed.hashCode().and(0xFF) * 0.1f
        return List(bars) { idx ->
            val v = 0.35f + 0.45f * abs(sin((idx * 0.45f + offset).toDouble())).toFloat()
            v.coerceIn(0.18f, 0.95f)
        }
    }

    suspend fun exportAudioOrRingtone(
        context: Context,
        inputFile: File,
        customName: String,
        isRingtone: Boolean,
        outputFormat: AudioOutputFormat,
        bitrate: AudioBitrate,
        startMs: Long,
        endMs: Long,
        fadeIn: Boolean,
        fadeOut: Boolean,
        volumeFactor: Float,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeStart = startMs.coerceAtLeast(0L)
            val clipDurationMs = (endMs - safeStart).coerceAtLeast(500L)
            val clipDurationSec = clipDurationMs / 1000.0

            val defaultBase = inputFile.nameWithoutExtension.removePrefix("in_").substringAfter("_", inputFile.nameWithoutExtension)
            val cleanBase = FormatUtils.sanitizeFileName(customName.trim().ifBlank { defaultBase })
                .ifBlank { if (isRingtone) "ringtone" else "audio_trim" }
            val folder = if (isRingtone) ringtonesDir else editedDir
            val suffix = if (isRingtone) "ring" else "trim"
            val outFile = File(folder, "${cleanBase}_${suffix}_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")

            val args = mutableListOf(
                FfmpegRunner.ffmpegBinary(context).absolutePath,
                "-y",
                "-ss", formatFfmpegTime(safeStart),
                "-i", inputFile.absolutePath,
                "-t", String.format(Locale.US, "%.3f", clipDurationSec),
                "-vn"
            )

            val filters = mutableListOf<String>()
            val clampedVol = volumeFactor.coerceIn(0.3f, 2.5f)
            if (abs(clampedVol - 1.0f) > 0.04f) {
                filters.add(String.format(Locale.US, "volume=%.2f", clampedVol))
            }
            val fadeDur = minOf(1.5, clipDurationSec / 3.0).coerceAtLeast(0.25)
            if (fadeIn) {
                filters.add(String.format(Locale.US, "afade=t=in:st=0:d=%.2f", fadeDur))
            }
            if (fadeOut && clipDurationSec > fadeDur + 0.1) {
                val outStart = (clipDurationSec - fadeDur).coerceAtLeast(0.0)
                filters.add(String.format(Locale.US, "afade=t=out:st=%.2f:d=%.2f", outStart, fadeDur))
            }
            if (filters.isNotEmpty()) {
                args.addAll(listOf("-af", filters.joinToString(",")))
            }

            when (outputFormat) {
                AudioOutputFormat.MP3 -> args.addAll(listOf("-c:a", "libmp3lame", "-b:a", "${bitrate.kbps}k"))
                AudioOutputFormat.M4A, AudioOutputFormat.AAC -> args.addAll(listOf("-c:a", "aac", "-b:a", "${bitrate.kbps}k"))
                AudioOutputFormat.OPUS -> args.addAll(listOf("-c:a", "libopus", "-b:a", "${bitrate.kbps}k"))
                AudioOutputFormat.OGG -> args.addAll(listOf("-c:a", "libvorbis", "-q:a", "5"))
                AudioOutputFormat.FLAC -> args.addAll(listOf("-c:a", "flac"))
                AudioOutputFormat.WAV -> args.addAll(listOf("-c:a", "pcm_s16le"))
            }
            args.add(outFile.absolutePath)

            FfmpegRunner.run(context, RUNNER_KEY, args, clipDurationMs, "جاري المعالجة...", onProgress)
            if (!outFile.exists() || outFile.length() == 0L) {
                throw IllegalStateException("لم يتم إنشاء الملف الصوتي")
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
            outFile
        }
    }

    suspend fun trimVideo(
        context: Context,
        inputFile: File,
        customName: String,
        outputFormat: VideoOutputFormat,
        scaleHeight: Int,
        fastCopy: Boolean,
        startMs: Long,
        endMs: Long,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeStart = startMs.coerceAtLeast(0L)
            val clipDurationMs = (endMs - safeStart).coerceAtLeast(500L)
            val clipDurationSec = clipDurationMs / 1000.0

            val defaultBase = inputFile.nameWithoutExtension.removePrefix("in_").substringAfter("_", inputFile.nameWithoutExtension)
            val cleanBase = FormatUtils.sanitizeFileName(customName.trim().ifBlank { defaultBase })
                .ifBlank { "video_trim" }
            val outFile = File(editedDir, "${cleanBase}_cut_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")

            val canStreamCopy = fastCopy && scaleHeight <= 0 &&
                (outputFormat == VideoOutputFormat.MP4 || outputFormat == VideoOutputFormat.MKV || outputFormat == VideoOutputFormat.MOV)

            val args = mutableListOf(
                FfmpegRunner.ffmpegBinary(context).absolutePath,
                "-y",
                "-ss", formatFfmpegTime(safeStart),
                "-i", inputFile.absolutePath,
                "-t", String.format(Locale.US, "%.3f", clipDurationSec)
            )

            if (canStreamCopy) {
                args.addAll(listOf("-c", "copy", "-avoid_negative_ts", "make_zero"))
            } else if (outputFormat == VideoOutputFormat.GIF) {
                val h = if (scaleHeight > 0) scaleHeight.coerceAtMost(480) else 360
                args.addAll(listOf("-vf", "fps=12,scale=-1:$h:flags=lanczos"))
            } else {
                if (scaleHeight > 0) {
                    args.addAll(listOf("-vf", "scale=-2:$scaleHeight"))
                }
                when (outputFormat) {
                    VideoOutputFormat.MP4, VideoOutputFormat.MOV -> {
                        args.addAll(listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "23", "-c:a", "aac", "-b:a", "192k"))
                    }
                    VideoOutputFormat.WEBM -> {
                        args.addAll(listOf("-c:v", "libvpx-vp9", "-crf", "32", "-b:v", "0", "-c:a", "libopus"))
                    }
                    VideoOutputFormat.MKV, VideoOutputFormat.AVI -> {
                        args.addAll(listOf("-c:v", "mpeg4", "-q:v", "5", "-c:a", "libmp3lame", "-b:a", "192k"))
                    }
                    VideoOutputFormat.GIF -> Unit
                }
            }
            args.add(outFile.absolutePath)

            try {
                FfmpegRunner.run(context, RUNNER_KEY, args, clipDurationMs, "جاري القص...", onProgress)
            } catch (e: Exception) {
                if (e.message?.contains("إلغاء") == true) throw e
                if (canStreamCopy) {
                    val fallbackArgs = mutableListOf(
                        FfmpegRunner.ffmpegBinary(context).absolutePath,
                        "-y",
                        "-ss", formatFfmpegTime(safeStart),
                        "-i", inputFile.absolutePath,
                        "-t", String.format(Locale.US, "%.3f", clipDurationSec),
                        "-c:v", "libx264", "-preset", "veryfast", "-crf", "23",
                        "-c:a", "aac", "-b:a", "192k",
                        outFile.absolutePath
                    )
                    FfmpegRunner.run(context, RUNNER_KEY, fallbackArgs, clipDurationMs, "جاري إعادة الترميز...", onProgress)
                } else {
                    throw e
                }
            }

            if (!outFile.exists() || outFile.length() == 0L) {
                throw IllegalStateException("لم يتم إنشاء الفيديو المقصوص")
            }
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
            outFile
        }
    }

    fun applyAsSystemTone(context: Context, file: File, toneType: ToneType): Result<Boolean> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.System.canWrite(context)) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
            return Result.success(false)
        }

        return runCatching {
            val mime = when (file.extension.lowercase(Locale.US)) {
                "mp3" -> "audio/mpeg"
                "m4a", "aac" -> "audio/mp4"
                "ogg" -> "audio/ogg"
                "opus" -> "audio/opus"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                else -> "audio/mpeg"
            }

            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.TITLE, file.nameWithoutExtension)
                put(MediaStore.Audio.Media.IS_RINGTONE, toneType == ToneType.RINGTONE)
                put(MediaStore.Audio.Media.IS_NOTIFICATION, toneType == ToneType.NOTIFICATION)
                put(MediaStore.Audio.Media.IS_ALARM, toneType == ToneType.ALARM)
                put(MediaStore.Audio.Media.IS_MUSIC, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relDir = when (toneType) {
                        ToneType.RINGTONE -> Environment.DIRECTORY_RINGTONES
                        ToneType.NOTIFICATION -> Environment.DIRECTORY_NOTIFICATIONS
                        ToneType.ALARM -> Environment.DIRECTORY_ALARMS
                    }
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$relDir/AbuHaibaSaver")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val targetUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("تعذر إضافة النغمة إلى النظام")
                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                values.put(MediaStore.MediaColumns.DATA, file.absolutePath)
                resolver.insert(MediaStore.Audio.Media.getContentUriForPath(file.absolutePath)!!, values)
                    ?: throw IllegalStateException("تعذر تسجيل النغمة في النظام")
            }

            RingtoneManager.setActualDefaultRingtoneUri(context, toneType.ringtoneManagerType, targetUri)
            true
        }
    }

    fun formatFfmpegTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val mins = (clamped % 3_600_000L) / 60_000L
        val secs = (clamped % 60_000L) / 1000L
        val millis = clamped % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, millis)
    }

    fun formatDisplayTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSecs = clamped / 1000L
        val hours = totalSecs / 3600L
        val mins = (totalSecs % 3600L) / 60L
        val secs = totalSecs % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
