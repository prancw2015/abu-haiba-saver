package com.abuhaiba.saver.library

import android.content.Context
import android.os.Environment
import com.abuhaiba.saver.data.AudioPlaylist
import com.abuhaiba.saver.data.LibraryMediaItem
import com.abuhaiba.saver.data.MediaMode
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MediaLibraryManager(context: Context) {

    private val appContext = context.applicationContext
    private val gson = Gson()
    private val playlistsFile = File(appContext.filesDir, "audio_playlists.json")

    private val videoExts = setOf("mp4", "mkv", "webm", "mov", "avi", "3gp", "gif")
    private val audioExts = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac")
    private val imageExts = setOf("jpg", "jpeg", "png", "webp")

    private val _playlists = MutableStateFlow(loadPlaylists())
    val playlists: StateFlow<List<AudioPlaylist>> = _playlists.asStateFlow()

    suspend fun scanLibrary(): List<LibraryMediaItem> = withContext(Dispatchers.IO) {
        val downloadsRoot = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AbuHaibaSaver"
        )
        val folders = listOf(
            File(downloadsRoot, "Video") to "فيديو",
            File(downloadsRoot, "Audio") to "صوتيات",
            File(downloadsRoot, "Images") to "صور",
            File(downloadsRoot, "Converted") to "محوّل",
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "AbuHaibaSaver"
            ) to "حالات (صور)",
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                "AbuHaibaSaver"
            ) to "حالات (فيديو)"
        )

        val items = mutableListOf<LibraryMediaItem>()
        for ((dir, label) in folders) {
            if (!dir.exists() || !dir.canRead()) continue
            dir.listFiles().orEmpty().forEach { file ->
                if (!file.isFile || file.name.startsWith(".")) return@forEach
                val ext = file.extension.lowercase()
                val mode = when (ext) {
                    in videoExts -> MediaMode.VIDEO
                    in audioExts -> MediaMode.AUDIO
                    in imageExts -> MediaMode.IMAGES
                    else -> return@forEach
                }
                items.add(
                    LibraryMediaItem(
                        path = file.absolutePath,
                        name = file.nameWithoutExtension,
                        mode = mode,
                        sizeBytes = file.length(),
                        lastModified = file.lastModified(),
                        folderLabel = label
                    )
                )
            }
        }
        items.sortedByDescending { it.lastModified }
    }

    fun createPlaylist(name: String): AudioPlaylist {
        val clean = name.trim().ifBlank { "قائمة جديدة" }
        val playlist = AudioPlaylist(id = UUID.randomUUID().toString(), name = clean)
        val updated = listOf(playlist) + _playlists.value
        _playlists.value = updated
        savePlaylists(updated)
        return playlist
    }

    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id }
        _playlists.value = updated
        savePlaylists(updated)
    }

    fun addTrackToPlaylist(playlistId: String, trackPath: String) {
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId && trackPath !in pl.trackPaths) {
                pl.copy(trackPaths = pl.trackPaths + trackPath)
            } else pl
        }
        _playlists.value = updated
        savePlaylists(updated)
    }

    fun removeTrackFromPlaylist(playlistId: String, trackPath: String) {
        val updated = _playlists.value.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(trackPaths = pl.trackPaths.filterNot { it == trackPath })
            } else pl
        }
        _playlists.value = updated
        savePlaylists(updated)
    }

    private fun loadPlaylists(): List<AudioPlaylist> {
        if (!playlistsFile.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<AudioPlaylist>>() {}.type
            gson.fromJson<List<AudioPlaylist>>(playlistsFile.readText(), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun savePlaylists(list: List<AudioPlaylist>) {
        runCatching { playlistsFile.writeText(gson.toJson(list)) }
    }
}
