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
import com.abuhaiba.saver.data.VideoCompressPreset
import com.abuhaiba.saver.data.VideoOutputFormat
import com.abuhaiba.saver.engine.FfmpegRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object MediaConverter {

    private const val RUNNER_KEY = "media_converter"

    val outputDir: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AbuHaibaSaver/Converted"
        ).apply { mkdirs() }

    fun cancelCurrent() {
        FfmpegRunner.cancel(RUNNER_KEY)
    }

    suspend fun copyUriToTemp(context: Context, uri: Uri, fallbackExt: String): File =
        withContext(Dispatchers.IO) {
            cleanupOldTempFiles(context)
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

    private fun cleanupOldTempFiles(context: Context) {
        val cutoff = System.currentTimeMillis() - 30L * 60L * 1000L
        runCatching {
            context.cacheDir.listFiles { f ->
                f.isFile && f.name.startsWith("conv_") && f.lastModified() < cutoff
            }?.forEach { it.delete() }
        }
    }

    suspend fun convertVideo(
        context: Context,
        inputFile: File,
        outputFormat: VideoOutputFormat,
        scaleHeight: Int,
        trimStart: String,
        trimEnd: String,
        compressPreset: VideoCompressPreset = VideoCompressPreset.ORIGINAL,
        muteAudio: Boolean = false,
        deleteInputAfter: Boolean = false,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            runCatching {
                val durationMs = getMediaDurationMs(inputFile)
                val baseName = FormatUtils.sanitizeFileName(inputFile.nameWithoutExtension)
                    .removePrefix("conv_").substringAfter("_", inputFile.nameWithoutExtension)
                val outFile = File(outputDir, "${baseName}_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")

                val args = mutableListOf(FfmpegRunner.ffmpegBinary(context).absolutePath, "-y")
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
                    val targetMb = compressPreset.targetSizeMb
                    val targetVideoKbps = if (targetMb != null && durationMs > 1000L) {
                        val totalKbps = ((targetMb * 8192L) / (durationMs / 1000.0)).toInt()
                        val audioReserve = if (muteAudio) 0 else 96
                        (totalKbps - audioReserve).coerceIn(180, 4500)
                    } else null

                    when (outputFormat) {
                        VideoOutputFormat.MP4, VideoOutputFormat.MOV -> {
                            if (targetVideoKbps != null) {
                                args.addAll(
                                    listOf(
                                        "-c:v", "libx264", "-preset", "veryfast",
                                        "-b:v", "${targetVideoKbps}k",
                                        "-maxrate", "${(targetVideoKbps * 1.2).toInt()}k",
                                        "-bufsize", "${targetVideoKbps * 2}k"
                                    )
                                )
                            } else {
                                args.addAll(
                                    listOf(
                                        "-c:v", "libx264", "-preset", "veryfast",
                                        "-crf", "${compressPreset.crf ?: 23}"
                                    )
                                )
                            }
                            if (muteAudio) {
                                args.add("-an")
                            } else {
                                val aBitrate = if (targetVideoKbps != null) "96k" else "192k"
                                args.addAll(listOf("-c:a", "aac", "-b:a", aBitrate))
                            }
                        }
                        VideoOutputFormat.WEBM -> {
                            if (targetVideoKbps != null) {
                                args.addAll(listOf("-c:v", "libvpx-vp9", "-b:v", "${targetVideoKbps}k"))
                            } else {
                                args.addAll(listOf("-c:v", "libvpx-vp9", "-crf", "32", "-b:v", "0"))
                            }
                            if (muteAudio) args.add("-an") else args.addAll(listOf("-c:a", "libopus"))
                        }
                        VideoOutputFormat.MKV, VideoOutputFormat.AVI -> {
                            args.addAll(listOf("-c:v", "mpeg4", "-q:v", if (compressPreset == VideoCompressPreset.BALANCED) "8" else "5"))
                            if (muteAudio) args.add("-an") else args.addAll(listOf("-c:a", "libmp3lame", "-b:a", "192k"))
                        }
                        VideoOutputFormat.GIF -> Unit
                    }
                }
                args.add(outFile.absolutePath)

                FfmpegRunner.run(context, RUNNER_KEY, args, durationMs, "جاري التحويل...", onProgress)
                if (!outFile.exists() || outFile.length() == 0L) {
                    throw IllegalStateException("لم يتم إنشاء الملف المحوّل")
                }
                scanFile(context, outFile)
                outFile
            }
        } finally {
            if (deleteInputAfter && inputFile.absolutePath.startsWith(context.cacheDir.absolutePath)) {
                runCatching { inputFile.delete() }
            }
        }
    }

    suspend fun convertAudio(
        context: Context,
        inputFile: File,
        outputFormat: AudioOutputFormat,
        bitrate: AudioBitrate,
        trimStart: String,
        trimEnd: String,
        deleteInputAfter: Boolean = false,
        onProgress: (Float, String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            runCatching {
                val durationMs = getMediaDurationMs(inputFile)
                val baseName = FormatUtils.sanitizeFileName(inputFile.nameWithoutExtension)
                    .removePrefix("conv_").substringAfter("_", inputFile.nameWithoutExtension)
                val outFile = File(outputDir, "${baseName}_${System.currentTimeMillis() % 10000}.${outputFormat.ext}")

                val args = mutableListOf(FfmpegRunner.ffmpegBinary(context).absolutePath, "-y")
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

                FfmpegRunner.run(context, RUNNER_KEY, args, durationMs, "جاري التحويل...", onProgress)
                if (!outFile.exists() || outFile.length() == 0L) {
                    throw IllegalStateException("لم يتم إنشاء ملف الصوت المحوّل")
                }
                scanFile(context, outFile)
                outFile
            }
        } finally {
            if (deleteInputAfter && inputFile.absolutePath.startsWith(context.cacheDir.absolutePath)) {
                runCatching { inputFile.delete() }
            }
        }
    }

    suspend fun convertImage(
        context: Context,
        inputFile: File,
        outputFormat: ImageOutputFormat,
        qualityPercent: Int,
        maxWidthPx: Int,
        deleteInputAfter: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            runCatching {
                // Decode bounds first to prevent OOM on large 48MP-200MP camera photos
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(inputFile.absolutePath, bounds)
                val targetW = if (maxWidthPx > 0) maxWidthPx else 4096
                var sampleSize = 1
                if (bounds.outWidth > targetW || bounds.outHeight > targetW) {
                    val halfW = bounds.outWidth / 2
                    val halfH = bounds.outHeight / 2
                    while ((halfW / sampleSize) >= targetW && (halfH / sampleSize) >= targetW) {
                        sampleSize *= 2
                    }
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = BitmapFactory.decodeFile(inputFile.absolutePath, decodeOpts)
                    ?: throw IllegalStateException("تعذر قراءة الصورة المختارة")

                val finalBitmap = if (maxWidthPx > 0 && bitmap.width > maxWidthPx) {
                    val ratio = maxWidthPx.toFloat() / bitmap.width.toFloat()
                    val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(bitmap, maxWidthPx, newH, true)
                } else {
                    bitmap
                }

                val baseName = FormatUtils.sanitizeFileName(inputFile.nameWithoutExtension)
                    .removePrefix("conv_").substringAfter("_", inputFile.nameWithoutExtension)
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
        } finally {
            if (deleteInputAfter && inputFile.absolutePath.startsWith(context.cacheDir.absolutePath)) {
                runCatching { inputFile.delete() }
            }
        }
    }

    private fun getMediaDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scanFile(context: Context, file: File) {
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
    }
}
