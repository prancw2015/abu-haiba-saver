package com.abuhaiba.saver.converter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioOutputFormat
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.ImageOutputFormat
import com.abuhaiba.saver.data.VideoOutputFormat
import com.yausername.ffmpeg.FFmpeg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object MediaConverter {

    val outputDir: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AbuHaibaSaver/Converted"
        ).apply { mkdirs() }

    private fun ffmpegBinary(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun ffmpegEnv(context: Context): Map<String, String> {
        val packagesDir = File(context.noBackupFilesDir, "youtubedl-android/packages")
        val ffmpegLib = File(packagesDir, "ffmpeg/usr/lib").absolutePath
        val pythonLib = File(packagesDir, "python/usr/lib").absolutePath
        val nativeLib = context.applicationInfo.nativeLibraryDir
        val existing = System.getenv("LD_LIBRARY_PATH").orEmpty()
        val combined = listOf(ffmpegLib, pythonLib, nativeLib, existing)
            .filter { it.isNotBlank() }
            .joinToString(":")
        return mapOf("LD_LIBRARY_PATH" to combined)
    }

    suspend fun copyUriToTemp(context: Context, uri: Uri, fallbackExt: String): File =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val displayName = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            val safeName = FormatUtils.sanitizeFileName(
                displayName ?: "input_${System.currentTimeMillis()}.$fallbackExt"
            )
            val tempFile = File(context.cacheDir, "conv_${System.currentTimeMillis()}_$safeName")
            resolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("تعذر قراءة الملف المختار")
            tempFile
        }

    suspend fun convertVideo(
        context: Context,
        inputFile: File,
        outputFormat: VideoOutputFormat,
        scaleHeight: Int,
        trimStart: String,
        trimEnd: String,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            FFmpeg.getInstance().init(context.applicationContext)
            val durationMs = getMediaDurationMs(inputFile)
            val baseName = FormatUtils.sanitizeFileName(inputFile.nameWithoutExtension)
            val outFile = File(outputDir, "${baseName}_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")

            val args = mutableListOf(ffmpegBinary(context).absolutePath, "-y")
            if (trimStart.isNotBlank()) {
                args.addAll(listOf("-ss", trimStart.trim()))
            }
            args.addAll(listOf("-i", inputFile.absolutePath))
            if (trimEnd.isNotBlank()) {
                args.addAll(listOf("-to", trimEnd.trim()))
            }

            if (outputFormat == VideoOutputFormat.GIF) {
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

            runFfmpeg(context, args, durationMs, onProgress)
            if (!outFile.exists() || outFile.length() == 0L) {
                throw IllegalStateException("لم يتم إنشاء الملف المحوّل")
            }
            scanFile(context, outFile)
            outFile
        }
    }

    suspend fun convertAudio(
        context: Context,
        inputFile: File,
        outputFormat: AudioOutputFormat,
        bitrate: AudioBitrate,
        trimStart: String,
        trimEnd: String,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            FFmpeg.getInstance().init(context.applicationContext)
            val durationMs = getMediaDurationMs(inputFile)
            val baseName = FormatUtils.sanitizeFileName(inputFile.nameWithoutExtension)
            val outFile = File(outputDir, "${baseName}_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")

            val args = mutableListOf(ffmpegBinary(context).absolutePath, "-y")
            if (trimStart.isNotBlank()) {
                args.addAll(listOf("-ss", trimStart.trim()))
            }
            args.addAll(listOf("-i", inputFile.absolutePath))
            if (trimEnd.isNotBlank()) {
                args.addAll(listOf("-to", trimEnd.trim()))
            }
            args.add("-vn")

            when (outputFormat) {
                AudioOutputFormat.MP3 -> args.addAll(listOf("-c:a", "libmp3lame", "-b:a", "${bitrate.kbps}k"))
                AudioOutputFormat.M4A, AudioOutputFormat.AAC -> args.addAll(listOf("-c:a", "aac", "-b:a", "${bitrate.kbps}k"))
                AudioOutputFormat.OPUS -> args.addAll(listOf("-c:a", "libopus", "-b:a", "${bitrate.kbps}k"))
                AudioOutputFormat.OGG -> args.addAll(listOf("-c:a", "libvorbis", "-q:a", "5"))
                AudioOutputFormat.FLAC -> args.addAll(listOf("-c:a", "flac"))
                AudioOutputFormat.WAV -> args.addAll(listOf("-c:a", "pcm_s16le"))
            }
            args.add(outFile.absolutePath)

            runFfmpeg(context, args, durationMs, onProgress)
            if (!outFile.exists() || outFile.length() == 0L) {
                throw IllegalStateException("لم يتم إنشاء ملف الصوت المحوّل")
            }
            scanFile(context, outFile)
            outFile
        }
    }

    suspend fun convertImage(
        context: Context,
        inputFile: File,
        outputFormat: ImageOutputFormat,
        qualityPercent: Int,
        maxWidthPx: Int
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = BitmapFactory.decodeFile(inputFile.absolutePath)
                ?: throw IllegalStateException("تعذر قراءة الصورة المختارة")

            val finalBitmap = if (maxWidthPx > 0 && bitmap.width > maxWidthPx) {
                val ratio = maxWidthPx.toFloat() / bitmap.width.toFloat()
                val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(bitmap, maxWidthPx, newH, true)
            } else {
                bitmap
            }

            val baseName = FormatUtils.sanitizeFileName(inputFile.nameWithoutExtension)
            val outFile = File(outputDir, "${baseName}_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")
            val format = when (outputFormat) {
                ImageOutputFormat.JPG -> Bitmap.CompressFormat.JPEG
                ImageOutputFormat.PNG -> Bitmap.CompressFormat.PNG
                ImageOutputFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
            FileOutputStream(outFile).use { stream ->
                finalBitmap.compress(format, qualityPercent.coerceIn(10, 100), stream)
            }
            if (finalBitmap !== bitmap) finalBitmap.recycle()
            bitmap.recycle()
            scanFile(context, outFile)
            outFile
        }
    }

    private fun runFfmpeg(
        context: Context,
        args: List<String>,
        durationMs: Long,
        onProgress: (Float, String) -> Unit
    ) {
        val pb = ProcessBuilder(args).redirectErrorStream(true)
        pb.environment().putAll(ffmpegEnv(context))
        val process = pb.start()
        val timeRegex = Regex("time=(\\d{2}):(\\d{2}):(\\d{2})\\.(\\d{2})")
        val tailLog = StringBuilder()

        process.inputStream.bufferedReader().useLines { lines ->
            lines.forEach { line ->
                if (tailLog.length > 1000) tailLog.delete(0, 400)
                tailLog.appendLine(line)
                val match = timeRegex.find(line)
                if (match != null && durationMs > 0L) {
                    val (hh, mm, ss, cs) = match.destructured
                    val currentMs = (hh.toLong() * 3600 + mm.toLong() * 60 + ss.toLong()) * 1000 + cs.toLong() * 10
                    val pct = (currentMs.toFloat() / durationMs.toFloat() * 100f).coerceIn(1f, 99f)
                    onProgress(pct, "${pct.toInt()}% • جاري التحويل...")
                }
            }
        }
        val exitCode = process.waitFor()
        if (exitCode != 0) {
            val hint = tailLog.toString().lineSequence().lastOrNull { it.isNotBlank() } ?: "Exit $exitCode"
            throw IllegalStateException("فشل التحويل: $hint")
        }
        onProgress(100f, "اكتمل التحويل 100%")
    }

    private fun getMediaDurationMs(file: File): Long {
        return runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(file.absolutePath)
            val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            d
        }.getOrDefault(0L)
    }

    private fun scanFile(context: Context, file: File) {
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    }
}
