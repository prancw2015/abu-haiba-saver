package com.abuhaiba.saver.vault

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.VaultItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

object VaultManager {

    private const val KEY_ALIAS = "abu_haiba_vault_aes_key"
    private const val ENC_SUFFIX = ".ahvenc"
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val PBKDF2_ITERS = 120_000
    const val MAX_FAILED_ATTEMPTS = 5
    const val LOCKOUT_DURATION_MS = 30_000L

    private val videoExts = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp")
    private val audioExts = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac")

    fun vaultDir(context: Context): File =
        File(context.filesDir, "vault").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        }

    /**
     * Salted PBKDF2-HMAC-SHA256 PIN hashing (backward-compatible with legacy SHA-256 hashes).
     */
    fun hashPin(pin: String): String {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val derived = pbkdf2(pin, salt, PBKDF2_ITERS)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "pbkdf2\$$PBKDF2_ITERS\$$saltB64\$$hashB64"
    }

    fun verifyPin(inputPin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank()) return false
        return if (storedHash.startsWith("pbkdf2\$")) {
            val parts = storedHash.split('$')
            if (parts.size != 4) return false
            val iters = parts[1].toIntOrNull() ?: return false
            val salt = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return false
            val expected = runCatching { Base64.decode(parts[3], Base64.NO_WRAP) }.getOrNull() ?: return false
            val actual = pbkdf2(inputPin, salt, iters)
            MessageDigest.isEqual(actual, expected)
        } else {
            // Legacy SHA-256 compatibility with constant-time comparison
            val legacy = MessageDigest.getInstance("SHA-256")
                .digest("abuhaiba_vault:$inputPin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            MessageDigest.isEqual(
                legacy.toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
        }
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encryptStreamToFile(input: java.io.InputStream, dest: File) {
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            tmp.outputStream().use { rawOut ->
                rawOut.write(iv)
                CipherOutputStream(rawOut, cipher).use { encOut ->
                    input.copyTo(encOut)
                }
            }
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun decryptFileToStream(src: File, output: java.io.OutputStream) {
        src.inputStream().use { rawIn ->
            val iv = ByteArray(GCM_IV_LEN)
            DataInputStream(rawIn).readFully(iv)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            CipherInputStream(rawIn, cipher).use { decIn ->
                decIn.copyTo(output)
            }
        }
    }

    private fun logicalFileName(storedName: String): String =
        if (storedName.endsWith(ENC_SUFFIX)) storedName.removeSuffix(ENC_SUFFIX) else storedName

    private fun modeForFileName(name: String): MediaMode {
        val ext = logicalFileName(name).substringAfterLast('.', "").lowercase()
        return when (ext) {
            in videoExts -> MediaMode.VIDEO
            in audioExts -> MediaMode.AUDIO
            else -> MediaMode.IMAGES
        }
    }

    suspend fun listVaultItems(context: Context): List<VaultItem> = withContext(Dispatchers.IO) {
        val dir = vaultDir(context)
        dir.listFiles().orEmpty()
            .filter { it.isFile && !it.name.startsWith(".") && !it.name.endsWith(".tmp") }
            .sortedByDescending { it.lastModified() }
            .map { file ->
                val cleanName = logicalFileName(file.name)
                VaultItem(
                    fileName = cleanName,
                    displayName = cleanName.substringBeforeLast('.', cleanName),
                    path = file.absolutePath,
                    mode = modeForFileName(file.name),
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
                val cleanName = "${FormatUtils.sanitizeFileName(src.nameWithoutExtension)}_${UUID.randomUUID().toString().take(8)}.${src.extension}"
                val encryptedDest = File(vaultDir(context), "$cleanName$ENC_SUFFIX")
                src.inputStream().use { input ->
                    encryptStreamToFile(input, encryptedDest)
                }
                src.delete()
                MediaScannerConnection.scanFile(context, arrayOf(src.absolutePath), null, null)
                VaultItem(
                    fileName = cleanName,
                    displayName = cleanName.substringBeforeLast('.', cleanName),
                    path = encryptedDest.absolutePath,
                    mode = modeForFileName(cleanName),
                    sizeBytes = encryptedDest.length(),
                    addedAt = encryptedDest.lastModified()
                )
            }
        }

    suspend fun importUriIntoVault(context: Context, uri: Uri, suggestedName: String): Result<VaultItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safe = FormatUtils.sanitizeFileName(suggestedName)
                val encryptedDest = File(vaultDir(context), "$safe$ENC_SUFFIX")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    encryptStreamToFile(input, encryptedDest)
                } ?: throw IllegalStateException("تعذر قراءة الملف المختار")
                VaultItem(
                    fileName = safe,
                    displayName = safe.substringBeforeLast('.', safe),
                    path = encryptedDest.absolutePath,
                    mode = modeForFileName(safe),
                    sizeBytes = encryptedDest.length(),
                    addedAt = encryptedDest.lastModified()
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
                val dest = File(destDir, logicalFileName(item.fileName))
                val tmp = File(destDir, ".${dest.name}.tmp")
                try {
                    if (src.name.endsWith(ENC_SUFFIX)) {
                        tmp.outputStream().use { out -> decryptFileToStream(src, out) }
                    } else {
                        src.copyTo(tmp, overwrite = true)
                    }
                    if (!tmp.renameTo(dest)) {
                        tmp.copyTo(dest, overwrite = true)
                        tmp.delete()
                    }
                } catch (t: Throwable) {
                    tmp.delete()
                    throw t
                }
                src.delete()
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
                dest
            }
        }

    suspend fun deleteVaultItem(item: VaultItem): Boolean = withContext(Dispatchers.IO) {
        File(item.path).delete()
    }
}
