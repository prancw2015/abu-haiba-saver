package com.abuhaiba.saver.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class AppRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val historyFile = File(appContext.filesDir, "download_history.json")
    private val recentLinksFile = File(appContext.filesDir, "recent_links.json")
    private val pendingTasksFile = File(appContext.filesDir, "pending_tasks.json")

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow(loadHistory())
    val history: StateFlow<List<HistoryItem>> = _history.asStateFlow()

    private val _recentLinks = MutableStateFlow(loadRecentLinks())
    val recentLinks: StateFlow<List<String>> = _recentLinks.asStateFlow()

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        prefs.edit().putString(KEY_SETTINGS, gson.toJson(updated)).apply()
    }

    fun addHistoryItem(item: HistoryItem) {
        val updated = listOf(item) + _history.value.filterNot { it.id == item.id }
        _history.value = updated.take(MAX_HISTORY_ITEMS)
        saveHistory(_history.value)
    }

    fun removeHistoryItem(id: String) {
        val updated = _history.value.filterNot { it.id == id }
        _history.value = updated
        saveHistory(updated)
    }

    fun clearHistory() {
        _history.value = emptyList()
        saveHistory(emptyList())
    }

    fun addRecentLink(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + _recentLinks.value.filterNot { it == clean })
            .take(MAX_RECENT_LINKS)
        _recentLinks.value = updated
        saveRecentLinks(updated)
    }

    fun removeRecentLink(url: String) {
        val updated = _recentLinks.value.filterNot { it == url }
        _recentLinks.value = updated
        saveRecentLinks(updated)
    }

    fun clearRecentLinks() {
        _recentLinks.value = emptyList()
        saveRecentLinks(emptyList())
    }

    fun loadPendingTasks(): List<DownloadTask> {
        if (!pendingTasksFile.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<DownloadTask>>() {}.type
            gson.fromJson<List<DownloadTask>>(pendingTasksFile.readText(), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun savePendingTasks(tasks: List<DownloadTask>) {
        runCatching {
            val persistable = tasks.filter {
                it.status == DownloadStatus.QUEUED ||
                    it.status == DownloadStatus.SCHEDULED ||
                    it.status == DownloadStatus.WAITING_WIFI ||
                    it.status == DownloadStatus.DOWNLOADING ||
                    it.status == DownloadStatus.MERGING
            }.map { task ->
                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.MERGING) {
                    task.copy(
                        status = DownloadStatus.QUEUED,
                        progress = 0f,
                        etaSeconds = -1L,
                        statusDetail = "بانتظار الاستكمال بعد إعادة التشغيل..."
                    )
                } else {
                    task
                }
            }
            if (persistable.isEmpty()) {
                pendingTasksFile.delete()
            } else {
                pendingTasksFile.writeText(gson.toJson(persistable))
            }
        }
    }

    private fun loadSettings(): AppSettings {
        val json = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching {
            gson.fromJson(json, AppSettings::class.java) ?: AppSettings()
        }.getOrDefault(AppSettings())
    }

    private fun loadHistory(): List<HistoryItem> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<HistoryItem>>() {}.type
            gson.fromJson<List<HistoryItem>>(historyFile.readText(), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun saveHistory(items: List<HistoryItem>) {
        runCatching {
            historyFile.writeText(gson.toJson(items))
        }
    }

    private fun loadRecentLinks(): List<String> {
        if (!recentLinksFile.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(recentLinksFile.readText(), type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun saveRecentLinks(links: List<String>) {
        runCatching {
            recentLinksFile.writeText(gson.toJson(links))
        }
    }

    companion object {
        private const val PREFS_NAME = "abu_haiba_saver_prefs"
        private const val KEY_SETTINGS = "app_settings_json"
        private const val MAX_HISTORY_ITEMS = 300
        private const val MAX_RECENT_LINKS = 12
    }
}
