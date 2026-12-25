package com.abuhaiba.saver.whatsapp

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.abuhaiba.saver.data.WhatsAppStatusItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object WhatsAppStatusManager {

    private const val WA_DOCUMENT_ID = "primary:Android/media/com.whatsapp/WhatsApp/Media/.Statuses"
    private const val WAB_DOCUMENT_ID = "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"
    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    private val supportedImages = setOf("jpg", "jpeg", "png", "webp")
    private val supportedVideos = setOf("mp4", "3gp", "mkv", "mov")

    fun buildPermissionIntent(isBusiness: Boolean): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val docId = if (isBusiness) WAB_DOCUMENT_ID else WA_DOCUMENT_ID
                val initialUri = DocumentsContract.buildDocumentUri(
                    EXTERNAL_STORAGE_AUTHORITY,
                    docId
                )
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
            }
        }
        return intent
    }

    fun persistTreePermission(context: Context, uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    suspend fun loadStatuses(
        context: Context,
        whatsappTreeUri: String?,
        whatsappBusinessTreeUri: String?
    ): List<WhatsAppStatusItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<WhatsAppStatusItem>()

        if (!whatsappTreeUri.isNullOrBlank()) {
            items.addAll(loadFromTreeUri(context, Uri.parse(whatsappTreeUri), isBusiness = false))
        }
        if (!whatsappBusinessTreeUri.isNullOrBlank()) {
            items.addAll(
                loadFromTreeUri(context, Uri.parse(whatsappBusinessTreeUri), isBusiness = true)
            )
        }

        // Legacy fallback for Android 10 and below or devices allowing direct read
        if (items.isEmpty()) {
            val legacyDirs = listOf(
                File(
                    Environment.getExternalStorageDirectory(),
                    "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"
                ) to false,
                File(
                    Environment.getExternalStorageDirectory(),
                    "WhatsApp/Media/.Statuses"
                ) to false,
                File(
                    Environment.getExternalStorageDirectory(),
                    "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"
                ) to true,
                File(
                    Environment.getExternalStorageDirectory(),
                    "WhatsApp Business/Media/.Statuses"
                ) to true
            )
            for ((dir, isBiz) in legacyDirs) {
                if (!dir.exists() || !dir.canRead()) continue
                dir.listFiles().orEmpty().forEach { file ->
                    if (!file.isFile || file.name.startsWith(".")) return@forEach
                    val ext = file.extension.lowercase()
                    val isVideo = ext in supportedVideos
                    val isImage = ext in supportedImages
                    if (!isVideo && !isImage) return@forEach
                    items.add(
                        WhatsAppStatusItem(
                            id = file.absolutePath,
                            name = file.name,
                            uriString = Uri.fromFile(file).toString(),
                            isVideo = isVideo,
                            sizeBytes = file.length(),
                            lastModified = file.lastModified(),
                            isBusiness = isBiz
                        )
                    )
                }
            }
        }

        items.distinctBy { it.name + "_" + it.sizeBytes }
            .sortedByDescending { it.lastModified }
    }

    private fun loadFromTreeUri(
        context: Context,
        treeUri: Uri,
        isBusiness: Boolean
    ): List<WhatsAppStatusItem> {
        val result = mutableListOf<WhatsAppStatusItem>()
        val root = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
            ?: return emptyList()
        if (!root.canRead()) return emptyList()

        root.listFiles().forEach { doc ->
            val name = doc.name ?: return@forEach
            if (!doc.isFile || name.startsWith(".") || name.equals(".nomedia", true)) {
                return@forEach
            }
            val ext = name.substringAfterLast('.', "").lowercase()
            val isVideo = ext in supportedVideos || doc.type?.startsWith("video/") == true
            val isImage = ext in supportedImages || doc.type?.startsWith("image/") == true
            if (!isVideo && !isImage) return@forEach

            result.add(
                WhatsAppStatusItem(
                    id = doc.uri.toString(),
                    name = name,
                    uriString = doc.uri.toString(),
                    isVideo = isVideo,
                    sizeBytes = doc.length(),
                    lastModified = doc.lastModified(),
                    isBusiness = isBusiness
                )
            )
        }
        return result
    }

    suspend fun saveStatusToGallery(
        context: Context,
        status: WhatsAppStatusItem
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceUri = Uri.parse(status.uriString)
            val mimeType = if (status.isVideo) "video/mp4" else "image/jpeg"
            val outputName = "ABUHAIBA_${status.name}"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val collection = if (status.isVideo) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relativePath = if (status.isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/AbuHaibaSaver"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/AbuHaibaSaver"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, outputName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("تعذر إنشاء ملف الحفظ في المعرض")

                try {
                    resolver.openInputStream(sourceUri)?.use { input ->
                        resolver.openOutputStream(destUri)?.use { output ->
                            input.copyTo(output)
                        } ?: throw IllegalStateException("تعذر فتح مجرى الكتابة")
                    } ?: throw IllegalStateException("تعذر قراءة ملف الحالة")

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(destUri, null, null)
                    throw e
                }
                "$relativePath/$outputName"
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "AbuHaibaSaver/WhatsApp"
                ).apply { mkdirs() }
                val dest = File(dir, outputName)
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("تعذر قراءة ملف الحالة")
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
                dest.absolutePath
            }
        }
    }
}
