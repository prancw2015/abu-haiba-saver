package com.abuhaiba.saver.engine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

object MediaSaverUtils {

    fun openFile(context: Context, path: String) {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(context, "الملف غير موجود أو تم نقله", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = uriForFile(context, file)
        val mime = guessMimeType(file.name)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "فتح الملف عبر"))
        }.onFailure {
            Toast.makeText(context, "لا يوجد تطبيق لفتح هذا النوع من الملفات", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFile(context: Context, path: String) {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(context, "الملف غير موجود", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = uriForFile(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = guessMimeType(file.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "مشاركة عبر"))
        }
    }

    fun shareUri(context: Context, uriString: String, isVideo: Boolean) {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = if (isVideo) "video/*" else "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "إعادة نشر / مشاركة"))
        }
    }

    const val SENDER_PACKAGE = "com.quickbeam.share"

    fun isAbuHaibaSenderInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(SENDER_PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun shareViaAbuHaibaSender(context: Context, path: String) {
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(context, "الملف غير موجود", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = uriForFile(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = guessMimeType(file.name)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (isAbuHaibaSenderInstalled(context)) {
                setPackage(SENDER_PACKAGE)
            }
        }
        runCatching {
            if (isAbuHaibaSenderInstalled(context)) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent.createChooser(intent, "إرسال الملف عبر"))
            }
        }.onFailure {
            shareFile(context, path)
        }
    }

    fun copyToClipboard(context: Context, text: String, toastMessage: String = "تم نسخ الرابط") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("url", text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun readClipboardText(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0)?.coerceToText(context)?.toString()
    }

    private fun uriForFile(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "mp4", "mkv", "webm", "mov" -> "video/*"
            "mp3", "m4a", "opus", "wav", "ogg" -> "audio/*"
            "jpg", "jpeg", "png", "webp" -> "image/*"
            else -> "*/*"
        }
    }
}
