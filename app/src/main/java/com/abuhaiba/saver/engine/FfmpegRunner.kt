package com.abuhaiba.saver.engine

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Unified, cancellable FFmpeg execution helper shared by MediaConverter and RingtoneStudioEngine.
 */
object FfmpegRunner {

    private val activeProcesses = ConcurrentHashMap<String, Process>()
    private val cancelledKeys = ConcurrentHashMap.newKeySet<String>()

    fun ffmpegBinary(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    fun ffmpegEnv(context: Context): Map<String, String> {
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

    fun cancel(key: String) {
        cancelledKeys.add(key)
        activeProcesses.remove(key)?.let { proc ->
            runCatching { proc.destroyForcibly() }
        }
    }

    fun run(
        context: Context,
        key: String,
        args: List<String>,
        durationMs: Long,
        progressLabel: String = "جاري المعالجة...",
        onProgress: (Float, String) -> Unit
    ) {
        cancelledKeys.remove(key)
        FFmpeg.getInstance().init(context.applicationContext)

        val pb = ProcessBuilder(args).redirectErrorStream(true)
        pb.environment().putAll(ffmpegEnv(context))
        val process = pb.start()
        activeProcesses[key] = process

        val timeRegex = Regex("time=(\\d{2}):(\\d{2}):(\\d{2})\\.(\\d{2})")
        val tailLog = StringBuilder()

        try {
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (cancelledKeys.contains(key)) {
                        runCatching { process.destroyForcibly() }
                        return@forEach
                    }
                    if (tailLog.length > 1200) tailLog.delete(0, 500)
                    tailLog.appendLine(line)
                    val match = timeRegex.find(line)
                    if (match != null && durationMs > 0L) {
                        val (hh, mm, ss, cs) = match.destructured
                        val currentMs = (hh.toLong() * 3600 + mm.toLong() * 60 + ss.toLong()) * 1000 + cs.toLong() * 10
                        val pct = (currentMs.toFloat() / durationMs.toFloat() * 100f).coerceIn(1f, 99f)
                        onProgress(pct, "${pct.toInt()}% • $progressLabel")
                    }
                }
            }
            val exitCode = process.waitFor()
            if (cancelledKeys.remove(key)) {
                throw IllegalStateException("تم إلغاء العملية.")
            }
            if (exitCode != 0) {
                val hint = tailLog.toString().lineSequence().lastOrNull { it.isNotBlank() } ?: "Exit $exitCode"
                throw IllegalStateException("فشلت المعالجة: $hint")
            }
            onProgress(100f, "اكتملت المعالجة 100%")
        } finally {
            activeProcesses.remove(key)
            cancelledKeys.remove(key)
        }
    }
}
