package com.abuhaiba.saver.vault

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.VaultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

object VaultManager {

    private val videoExts = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")
    private val audioExts = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac")

    fun vaultDir(context: Context): File =
        File(context.filesDir, "vault").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }

    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("abuhaiba_vault:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(inputPin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        return hashPin(inputPin) == storedHash
    }

    suspend fun listVaultItems(context: Context): List<VaultItem> = withContext(Dispatchers.IO) {
        val dir = vaultDir(context)
        dir.listFiles().orEmpty()
            .filter { it.isFile && !it.name.startsWith(".") }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val ext = file.extension.lowercase()
                val mode = when (ext) {
                    in videoExts -> MediaMode.VIDEO
                    in audioExts -> MediaMode.AUDIO
                    else -> MediaMode.IMAGES
                }
                VaultItem(
                    fileName = file.name,
                    displayName = file.nameWithoutExtension,
                    path = file.absolutePath,
                    mode = mode,
                    sizeBytes = file.length(),
                    addedAt = file.lastModified()
                )
            }
    }

    suspend fun moveFileIntoVault(context: Context, sourcePath: String): Result<VaultItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(sourcePath)
                if (!src.exists()) throw IllegalStateException("الملف غير موجود")
                val destName = "${FormatUtils.sanitizeFileName(src.nameWithoutExtension)}_${System.currentTimeMillis() % 10000}.${src.extension}"
                val dest = File(vaultDir(context), destName)
                src.copyTo(dest, overwrite = true)
                src.delete()
                MediaScannerConnection.scanFile(context, arrayOf(src.absolutePath), null, null)
                val ext = dest.extension.lowercase()
                VaultItem(
                    fileName = dest.name,
                    displayName = dest.nameWithoutExtension,
                    path = dest.absolutePath,
                    mode = when (ext) {
                        in videoExts -> MediaMode.VIDEO
                        in audioExts -> MediaMode.AUDIO
                        else -> MediaMode.IMAGES
                    },
                    sizeBytes = dest.length(),
                    addedAt = dest.lastModified()
                )
            }
        }

    suspend fun importUriIntoVault(context: Context, uri: Uri, suggestedName: String): Result<VaultItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safe = FormatUtils.sanitizeFileName(suggestedName)
                val dest = File(vaultDir(context), safe)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("تعذر قراءة الملف المختار")
                val ext = dest.extension.lowercase()
                VaultItem(
                    fileName = dest.name,
                    displayName = dest.nameWithoutExtension,
                    path = dest.absolutePath,
                    mode = when (ext) {
                        in videoExts -> MediaMode.VIDEO
                        in audioExts -> MediaMode.AUDIO
                        else -> MediaMode.IMAGES
                    },
                    sizeBytes = dest.length(),
                    addedAt = dest.lastModified()
                )
            }
        }

    suspend fun restoreFromVault(context: Context, item: VaultItem): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val src = File(item.path)
                if (!src.exists()) throw IllegalStateException("الملف غير موجود في الخزنة")
                val sub = when (item.mode) {
                    MediaMode.VIDEO -> "Video"
                    MediaMode.AUDIO -> "Audio"
                    MediaMode.IMAGES -> "Images"
                }
                val destDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "AbuHaibaSaver/$sub"
                ).apply { mkdirs() }
                val dest = File(destDir, item.fileName)
                src.copyTo(dest, overwrite = true)
                src.delete()
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
                dest
            }
        }

    suspend fun deleteVaultItem(item: VaultItem): Boolean = withContext(Dispatchers.IO) {
        File(item.path).delete()
    }
}
