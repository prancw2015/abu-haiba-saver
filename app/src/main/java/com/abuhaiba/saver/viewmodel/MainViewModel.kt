package com.abuhaiba.saver.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.abuhaiba.saver.AbuHaibaApp
import com.abuhaiba.saver.converter.MediaConverter
import com.abuhaiba.saver.cookies.CookiesManager
import com.abuhaiba.saver.data.AppSettings
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioFormat
import com.abuhaiba.saver.data.AudioOutputFormat
import com.abuhaiba.saver.data.AudioPlaylist
import com.abuhaiba.saver.data.ConverterMode
import com.abuhaiba.saver.data.DownloadStatus
import com.abuhaiba.saver.data.DownloadTask
import com.abuhaiba.saver.data.HistoryItem
import com.abuhaiba.saver.data.ImageOutputFormat
import com.abuhaiba.saver.data.LibraryMediaItem
import com.abuhaiba.saver.data.MediaInfo
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.PlatformDetector
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.data.ThemeMode
import com.abuhaiba.saver.data.VaultItem
import com.abuhaiba.saver.data.VideoCompressPreset
import com.abuhaiba.saver.data.VideoOutputFormat
import com.abuhaiba.saver.data.VideoQualityPreset
import com.abuhaiba.saver.data.WhatsAppStatusItem
import com.abuhaiba.saver.BuildConfig
import com.abuhaiba.saver.engine.EngineState
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.engine.YtDlpEngine
import com.abuhaiba.saver.library.AudioPlayerState
import com.abuhaiba.saver.service.DownloadForegroundService
import com.abuhaiba.saver.updater.AppUpdateInfo
import com.abuhaiba.saver.updater.AppUpdater
import com.abuhaiba.saver.updater.InstallLaunchResult
import com.abuhaiba.saver.updater.UpdateCheckState
import com.abuhaiba.saver.vault.VaultManager
import com.abuhaiba.saver.whatsapp.WhatsAppStatusManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class HomeUiState(
    val urlInput: String = "",
    val detectedPlatform: SocialPlatform? = null,
    val isFetching: Boolean = false,
    val fetchedInfo: MediaInfo? = null,
    val selectedMode: MediaMode = MediaMode.VIDEO,
    val selectedVideoHeight: Int = 1080,
    val selectedAudioFormat: AudioFormat = AudioFormat.MP3,
    val selectedAudioBitrate: AudioBitrate = AudioBitrate.B320,
    val embedMetadata: Boolean = true,
    val downloadSubtitles: Boolean = false,
    val watermarkFree: Boolean = true,
    val useAria2c: Boolean = true,
    val sponsorBlock: Boolean = false,
    val trimStart: String = "",
    val trimEnd: String = "",
    val saveToVault: Boolean = false,
    val scheduledAtMillis: Long? = null,
    val selectedPlaylistIds: Set<String> = emptySet(),
    val errorMessage: String? = null,
    val errorNeedsLoginPlatform: SocialPlatform? = null,
    val duplicateWarningUrl: String? = null
)

data class WhatsAppUiState(
    val isLoading: Boolean = false,
    val statuses: List<WhatsAppStatusItem> = emptyList(),
    val filter: WhatsAppFilter = WhatsAppFilter.ALL,
    val savedIds: Set<String> = emptySet(),
    val savingAll: Boolean = false
)

enum class WhatsAppFilter(val labelAr: String) {
    ALL("الكل"),
    IMAGES("صور"),
    VIDEOS("فيديو")
}

data class ConverterUiState(
    val mode: ConverterMode = ConverterMode.VIDEO,
    val inputFilePath: String? = null,
    val inputDisplayName: String = "",
    val inputIsTemp: Boolean = false,
    val videoOutputFormat: VideoOutputFormat = VideoOutputFormat.MP4,
    val videoScaleHeight: Int = 0, // 0 = original
    val videoCompressPreset: VideoCompressPreset = VideoCompressPreset.ORIGINAL,
    val muteVideoAudio: Boolean = false,
    val audioOutputFormat: AudioOutputFormat = AudioOutputFormat.MP3,
    val audioBitrate: AudioBitrate = AudioBitrate.B320,
    val imageOutputFormat: ImageOutputFormat = ImageOutputFormat.WEBP,
    val imageQuality: Int = 85,
    val imageMaxWidth: Int = 0, // 0 = original
    val trimStart: String = "",
    val trimEnd: String = "",
    val isConverting: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = "",
    val outputFilePath: String? = null,
    val errorMessage: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AbuHaibaApp
    private val repository = app.repository
    private val engine = app.engine
    private val coordinator = app.downloadCoordinator
    private val libraryManager = app.libraryManager
    private val audioPlayer = app.audioPlayer

    val settings: StateFlow<AppSettings> = repository.settings
    val history: StateFlow<List<HistoryItem>> = repository.history
    val recentLinks: StateFlow<List<String>> = repository.recentLinks
    val tasks: StateFlow<List<DownloadTask>> = coordinator.tasks
    val engineState: StateFlow<EngineState> = engine.state
    val playlists: StateFlow<List<AudioPlaylist>> = libraryManager.playlists
    val audioPlayerState: StateFlow<AudioPlayerState> = audioPlayer.state

    private val _homeState = MutableStateFlow(
        HomeUiState(
            selectedVideoHeight = repository.settings.value.defaultVideoQuality.height,
            selectedAudioFormat = repository.settings.value.defaultAudioFormat,
            selectedAudioBitrate = repository.settings.value.defaultAudioBitrate,
            embedMetadata = repository.settings.value.embedAudioMetadata,
            downloadSubtitles = repository.settings.value.downloadSubtitles,
            watermarkFree = repository.settings.value.tikTokNoWatermark,
            useAria2c = repository.settings.value.useAria2c,
            sponsorBlock = repository.settings.value.sponsorBlockEnabled
        )
    )
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _whatsappState = MutableStateFlow(WhatsAppUiState())
    val whatsappState: StateFlow<WhatsAppUiState> = _whatsappState.asStateFlow()

    private val _converterState = MutableStateFlow(ConverterUiState())
    val converterState: StateFlow<ConverterUiState> = _converterState.asStateFlow()

    private val _libraryItems = MutableStateFlow<List<LibraryMediaItem>>(emptyList())
    val libraryItems: StateFlow<List<LibraryMediaItem>> = _libraryItems.asStateFlow()

    private val _vaultItems = MutableStateFlow<List<VaultItem>>(emptyList())
    val vaultItems: StateFlow<List<VaultItem>> = _vaultItems.asStateFlow()

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _isUpdatingEngine = MutableStateFlow(false)
    val isUpdatingEngine: StateFlow<Boolean> = _isUpdatingEngine.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var lastClipboardUrl: String? = null

    init {
        viewModelScope.launch {
            engine.ensureInitialized()
        }
        val cookieCount = CookiesManager.getCookieLineCount(app)
        if (cookieCount != settings.value.cookiesCount) {
            repository.updateSettings { it.copy(cookiesCount = cookieCount) }
        }
        refreshWhatsAppStatuses()
        refreshLibrary()
        checkForAppUpdate(manual = false)
    }

    // ---- HOME / DOWNLOADER ----
    fun onUrlChanged(raw: String) {
        val extracted = PlatformDetector.extractFirstUrl(raw) ?: raw
        val platform = if (PlatformDetector.isValidUrl(extracted)) {
            PlatformDetector.detect(extracted)
        } else null
        _homeState.update {
            it.copy(
                urlInput = raw,
                detectedPlatform = platform,
                errorMessage = null,
                errorNeedsLoginPlatform = null
            )
        }
    }

    fun clearUrlInput() {
        _homeState.update {
            it.copy(
                urlInput = "",
                detectedPlatform = null,
                fetchedInfo = null,
                trimStart = "",
                trimEnd = "",
                scheduledAtMillis = null,
                selectedPlaylistIds = emptySet(),
                errorMessage = null,
                errorNeedsLoginPlatform = null,
                duplicateWarningUrl = null
            )
        }
    }

    fun pasteFromClipboard(autoFetch: Boolean = true) {
        val text = MediaSaverUtils.readClipboardText(app)
        val url = PlatformDetector.extractFirstUrl(text)
        if (url != null) {
            lastClipboardUrl = url
            onUrlChanged(url)
            if (autoFetch) fetchMediaInfo(url)
        } else {
            emitToast("لا يوجد رابط صالح في الحافظة")
        }
    }

    fun checkClipboardOnResume() {
        if (!settings.value.autoDetectClipboard) return
        val text = MediaSaverUtils.readClipboardText(app) ?: return
        val url = PlatformDetector.extractFirstUrl(text) ?: return
        if (url == lastClipboardUrl || url == _homeState.value.urlInput) return
        lastClipboardUrl = url
        onUrlChanged(url)
        emitToast("تم التقاط رابط من الحافظة (${PlatformDetector.detect(url).displayNameAr})")
    }

    private val _quickShareUrl = MutableStateFlow<String?>(null)
    val quickShareUrl: StateFlow<String?> = _quickShareUrl.asStateFlow()

    fun handleIncomingSharedText(sharedText: String) {
        val url = PlatformDetector.extractFirstUrl(sharedText) ?: return
        lastClipboardUrl = url
        onUrlChanged(url)
        _quickShareUrl.value = url
    }

    fun dismissQuickShare() {
        _quickShareUrl.value = null
    }

    fun previewShared(url: String) {
        _quickShareUrl.value = null
        onUrlChanged(url)
        fetchMediaInfo(url)
    }

    fun quickDownloadShared(url: String, audioOnly: Boolean) {
        _quickShareUrl.value = null
        if (!PlatformDetector.isValidUrl(url)) {
            emitToast("رابط غير صالح")
            return
        }
        val s = settings.value
        val hs = _homeState.value
        val platform = PlatformDetector.detect(url)
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = url,
            title = "ميديا من ${platform.displayNameAr}",
            thumbnailUrl = null,
            platform = platform,
            mode = if (audioOnly) MediaMode.AUDIO else MediaMode.VIDEO,
            videoHeight = hs.selectedVideoHeight,
            audioFormat = if (audioOnly) AudioFormat.MP3 else s.defaultAudioFormat,
            audioBitrate = s.defaultAudioBitrate,
            downloadSubtitles = false,
            embedMetadata = hs.embedMetadata,
            watermarkFree = hs.watermarkFree,
            useAria2c = s.useAria2c,
            sponsorBlock = s.sponsorBlockEnabled
        )
        coordinator.enqueue(task)
        emitToast(if (audioOnly) "بدأ تنزيل الصوت (MP3) في الخلفية" else "بدأ تنزيل الفيديو في الخلفية")
    }

    fun selectRecentLink(url: String) {
        onUrlChanged(url)
        fetchMediaInfo(url)
    }

    fun removeRecentLink(url: String) = repository.removeRecentLink(url)

    fun clearRecentLinks() {
        repository.clearRecentLinks()
        emitToast("تم حذف جميع الروابط الأخيرة")
    }

    fun fetchMediaInfo(overrideUrl: String? = null) {
        val raw = overrideUrl ?: _homeState.value.urlInput
        val url = PlatformDetector.extractFirstUrl(raw) ?: raw.trim()
        if (!PlatformDetector.isValidUrl(url)) {
            _homeState.update {
                it.copy(
                    errorMessage = "من فضلك أدخل رابطاً صحيحاً يبدأ بـ https://",
                    errorNeedsLoginPlatform = null
                )
            }
            return
        }
        _homeState.update {
            it.copy(
                urlInput = url,
                detectedPlatform = PlatformDetector.detect(url),
                isFetching = true,
                errorMessage = null,
                errorNeedsLoginPlatform = null
            )
        }
        repository.addRecentLink(url)

        viewModelScope.launch {
            val result = engine.fetchMediaInfo(url, useCookies = settings.value.useCookies)
            result.onSuccess { info ->
                val defaultHeight = info.availableVideoFormats
                    .firstOrNull {
                        it.height <= settings.value.defaultVideoQuality.height ||
                            settings.value.defaultVideoQuality.height == 0
                    }?.height
                    ?: info.availableVideoFormats.firstOrNull()?.height
                    ?: settings.value.defaultVideoQuality.height
                _homeState.update {
                    it.copy(
                        isFetching = false,
                        fetchedInfo = info,
                        selectedVideoHeight = defaultHeight,
                        selectedPlaylistIds = info.playlistEntries.map { e -> e.id }.toSet(),
                        errorMessage = null,
                        errorNeedsLoginPlatform = null
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "تعذر جلب تفاصيل الرابط"
                val loginPlatform = YtDlpEngine.detectLoginPlatform(msg, url)
                _homeState.update {
                    it.copy(
                        isFetching = false,
                        errorMessage = msg,
                        errorNeedsLoginPlatform = loginPlatform
                    )
                }
            }
        }
    }

    fun enqueueBatchUrls(rawText: String) {
        val urls = PlatformDetector.extractAllUrls(rawText)
        if (urls.isEmpty()) {
            emitToast("لم يتم العثور على روابط صالحة")
            return
        }
        val state = _homeState.value
        val batch = urls.map { u ->
            val platform = PlatformDetector.detect(u)
            DownloadTask(
                id = UUID.randomUUID().toString(),
                url = u,
                title = "ميديا من ${platform.displayNameAr}",
                platform = platform,
                mode = state.selectedMode,
                videoHeight = state.selectedVideoHeight,
                audioFormat = state.selectedAudioFormat,
                audioBitrate = state.selectedAudioBitrate,
                downloadSubtitles = state.downloadSubtitles,
                embedMetadata = state.embedMetadata,
                watermarkFree = state.watermarkFree,
                useAria2c = state.useAria2c,
                sponsorBlock = state.sponsorBlock,
                saveToVault = state.saveToVault
            )
        }
        coordinator.enqueueAll(batch)
        emitToast("تمت إضافة ${batch.size} رابط إلى قائمة التنزيل")
    }

    fun dismissFetchedInfo() {
        _homeState.update {
            it.copy(fetchedInfo = null, selectedPlaylistIds = emptySet())
        }
    }

    fun dismissDuplicateWarning() {
        _homeState.update { it.copy(duplicateWarningUrl = null) }
    }

    fun confirmDuplicateDownload() {
        _homeState.update { it.copy(duplicateWarningUrl = null) }
        startDownloadFromCurrentState(ignoreDuplicate = true)
    }

    fun setMode(mode: MediaMode) = _homeState.update { it.copy(selectedMode = mode) }
    fun setVideoHeight(height: Int) = _homeState.update { it.copy(selectedVideoHeight = height) }
    fun setAudioFormat(format: AudioFormat) = _homeState.update { it.copy(selectedAudioFormat = format) }
    fun setAudioBitrate(bitrate: AudioBitrate) = _homeState.update { it.copy(selectedAudioBitrate = bitrate) }
    fun setEmbedMetadata(value: Boolean) = _homeState.update { it.copy(embedMetadata = value) }
    fun setDownloadSubtitles(value: Boolean) = _homeState.update { it.copy(downloadSubtitles = value) }
    fun setWatermarkFree(value: Boolean) = _homeState.update { it.copy(watermarkFree = value) }
    fun setUseAria2c(value: Boolean) = _homeState.update { it.copy(useAria2c = value) }
    fun setSponsorBlock(value: Boolean) = _homeState.update { it.copy(sponsorBlock = value) }
    fun setTrimStart(value: String) = _homeState.update { it.copy(trimStart = value) }
    fun setTrimEnd(value: String) = _homeState.update { it.copy(trimEnd = value) }
    fun setSaveToVault(value: Boolean) = _homeState.update { it.copy(saveToVault = value) }
    fun setScheduledTime(millis: Long?) = _homeState.update { it.copy(scheduledAtMillis = millis) }

    fun togglePlaylistEntry(entryId: String) {
        _homeState.update { state ->
            val updated = if (state.selectedPlaylistIds.contains(entryId)) {
                state.selectedPlaylistIds - entryId
            } else {
                state.selectedPlaylistIds + entryId
            }
            state.copy(selectedPlaylistIds = updated)
        }
    }

    fun selectAllPlaylistEntries(selectAll: Boolean) {
        _homeState.update { state ->
            val ids = if (selectAll) {
                state.fetchedInfo?.playlistEntries?.map { it.id }?.toSet().orEmpty()
            } else emptySet()
            state.copy(selectedPlaylistIds = ids)
        }
    }

    fun startDownloadFromCurrentState(ignoreDuplicate: Boolean = false) {
        val state = _homeState.value
        val info = state.fetchedInfo
        if (info != null && info.isPlaylist && info.playlistEntries.isNotEmpty()) {
            val selected = info.playlistEntries.filter { it.id in state.selectedPlaylistIds }
            if (selected.isEmpty()) {
                emitToast("اختر عنصراً واحداً على الأقل من قائمة التشغيل")
                return
            }
            val batchTasks = selected.map { entry ->
                DownloadTask(
                    id = UUID.randomUUID().toString(),
                    url = entry.url,
                    title = entry.title,
                    thumbnailUrl = entry.thumbnailUrl ?: info.thumbnailUrl,
                    platform = info.platform,
                    mode = state.selectedMode,
                    videoHeight = state.selectedVideoHeight,
                    audioFormat = state.selectedAudioFormat,
                    audioBitrate = state.selectedAudioBitrate,
                    downloadSubtitles = state.downloadSubtitles,
                    embedMetadata = state.embedMetadata,
                    watermarkFree = state.watermarkFree,
                    useAria2c = state.useAria2c,
                    sponsorBlock = state.sponsorBlock,
                    saveToVault = state.saveToVault,
                    scheduledAtMillis = state.scheduledAtMillis
                )
            }
            coordinator.enqueueAll(batchTasks)
            _homeState.update { it.copy(scheduledAtMillis = null) }
            emitToast("تمت إضافة ${batchTasks.size} عنصر إلى قائمة التنزيل")
            return
        }

        val url = info?.url ?: PlatformDetector.extractFirstUrl(state.urlInput) ?: state.urlInput.trim()
        if (!PlatformDetector.isValidUrl(url)) {
            _homeState.update { it.copy(errorMessage = "أدخل رابطاً صحيحاً أولاً") }
            return
        }
        if (!ignoreDuplicate && coordinator.hasRecentDuplicate(url)) {
            _homeState.update { it.copy(duplicateWarningUrl = url) }
            return
        }
        val platform = info?.platform ?: PlatformDetector.detect(url)
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = url,
            title = info?.title ?: "ميديا من ${platform.displayNameAr}",
            thumbnailUrl = info?.thumbnailUrl,
            platform = platform,
            mode = state.selectedMode,
            videoHeight = state.selectedVideoHeight,
            audioFormat = state.selectedAudioFormat,
            audioBitrate = state.selectedAudioBitrate,
            downloadSubtitles = state.downloadSubtitles,
            embedMetadata = state.embedMetadata,
            watermarkFree = state.watermarkFree,
            useAria2c = state.useAria2c,
            sponsorBlock = state.sponsorBlock,
            trimStart = state.trimStart,
            trimEnd = state.trimEnd,
            saveToVault = state.saveToVault,
            scheduledAtMillis = state.scheduledAtMillis
        )
        coordinator.enqueue(task)
        _homeState.update { it.copy(scheduledAtMillis = null) }
        val note = when {
            task.scheduledAtMillis != null -> "تمت جدولة التنزيل بنجاح"
            task.saveToVault -> "بدأ التنزيل مباشرة إلى الخزنة السرية"
            else -> "بدأ التنزيل الآن • ${task.qualityBadge}"
        }
        emitToast(note)
    }

    fun redownloadFromHistory(item: HistoryItem) {
        val s = settings.value
        coordinator.enqueue(
            DownloadTask(
                id = UUID.randomUUID().toString(),
                url = item.url,
                title = item.title,
                thumbnailUrl = item.thumbnailUrl,
                platform = item.platform,
                mode = item.mode,
                videoHeight = s.defaultVideoQuality.height,
                audioFormat = s.defaultAudioFormat,
                audioBitrate = s.defaultAudioBitrate,
                downloadSubtitles = s.downloadSubtitles,
                embedMetadata = s.embedAudioMetadata,
                watermarkFree = s.tikTokNoWatermark,
                useAria2c = s.useAria2c,
                sponsorBlock = s.sponsorBlockEnabled
            )
        )
        emitToast("تمت إعادة إضافة الرابط لقائمة التنزيل")
    }

    fun startTaskNow(taskId: String) = coordinator.startNow(taskId)
    fun cancelTask(taskId: String) = coordinator.cancel(taskId)
    fun cancelAllTasks() = coordinator.cancelAll()
    fun retryTask(taskId: String) = coordinator.retry(taskId)
    fun retryAllFailed() {
        val failedIds = coordinator.tasks.value
            .filter { it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED }
            .map { it.id }
        if (failedIds.isEmpty()) {
            emitToast("لا توجد تنزيلات فاشلة لإعادة المحاولة")
            return
        }
        failedIds.forEach { coordinator.retry(it) }
        emitToast("تمت إعادة محاولة ${failedIds.size} تنزيل")
    }
    fun removeTask(taskId: String) = coordinator.removeTask(taskId)
    fun clearFinishedTasks() = coordinator.clearFinished()

    fun deleteHistoryItem(id: String) = repository.removeHistoryItem(id)
    fun clearHistory() {
        repository.clearHistory()
        emitToast("تم مسح سجل التنزيلات")
    }

    // ---- WHATSAPP STATUS SAVER ----
    fun onWhatsAppFolderGranted(uri: Uri, isBusiness: Boolean) {
        WhatsAppStatusManager.persistTreePermission(app, uri)
        repository.updateSettings {
            if (isBusiness) it.copy(whatsappBusinessTreeUri = uri.toString())
            else it.copy(whatsappTreeUri = uri.toString())
        }
        emitToast(if (isBusiness) "تم ربط واتساب للأعمال بنجاح" else "تم ربط حالات واتساب بنجاح")
        refreshWhatsAppStatuses()
    }

    fun setWhatsAppFilter(filter: WhatsAppFilter) = _whatsappState.update { it.copy(filter = filter) }

    fun refreshWhatsAppStatuses() {
        viewModelScope.launch {
            _whatsappState.update { it.copy(isLoading = true) }
            val s = settings.value
            val list = WhatsAppStatusManager.loadStatuses(
                context = app,
                whatsappTreeUri = s.whatsappTreeUri,
                whatsappBusinessTreeUri = s.whatsappBusinessTreeUri
            )
            _whatsappState.update { it.copy(isLoading = false, statuses = list) }
        }
    }

    fun saveWhatsAppStatus(status: WhatsAppStatusItem) {
        viewModelScope.launch {
            WhatsAppStatusManager.saveStatusToGallery(app, status)
                .onSuccess {
                    _whatsappState.update { s -> s.copy(savedIds = s.savedIds + status.id) }
                    emitToast("تم حفظ الحالة في المعرض بنجاح")
                    refreshLibrary()
                }
                .onFailure { err ->
                    emitToast(err.localizedMessage ?: "تعذر حفظ الحالة")
                }
        }
    }

    fun saveAllVisibleWhatsAppStatuses() {
        val visible = _whatsappState.value.statuses.filter {
            when (_whatsappState.value.filter) {
                WhatsAppFilter.ALL -> true
                WhatsAppFilter.IMAGES -> !it.isVideo
                WhatsAppFilter.VIDEOS -> it.isVideo
            }
        }
        if (visible.isEmpty()) return
        viewModelScope.launch {
            _whatsappState.update { it.copy(savingAll = true) }
            var savedCount = 0
            val newlySaved = mutableSetOf<String>()
            for (item in visible) {
                if (item.id in _whatsappState.value.savedIds) continue
                if (WhatsAppStatusManager.saveStatusToGallery(app, item).isSuccess) {
                    savedCount++
                    newlySaved.add(item.id)
                }
            }
            _whatsappState.update { it.copy(savingAll = false, savedIds = it.savedIds + newlySaved) }
            emitToast(
                if (savedCount > 0) "تم حفظ $savedCount حالة في المعرض"
                else "كل الحالات المعروضة محفوظة بالفعل"
            )
            refreshLibrary()
        }
    }

    // ---- COOKIES ----
    fun exportCookiesFromWebView() {
        val count = CookiesManager.exportAllFromWebView(app)
        repository.updateSettings { it.copy(cookiesCount = count, useCookies = true) }
        emitToast(
            if (count > 0) "تم حفظ $count كوكيز لدعم القصص والمنشورات الخاصة"
            else "لم يتم العثور على جلسة تسجيل دخول بعد، سجّل الدخول أولاً"
        )
    }

    fun importCookiesText(raw: String) {
        val count = CookiesManager.importCustomCookiesText(app, raw)
        repository.updateSettings { it.copy(cookiesCount = count, useCookies = count > 0) }
        emitToast("تم استيراد $count سطر كوكيز بنجاح")
    }

    fun onCookiesCountUpdated(count: Int) {
        repository.updateSettings { it.copy(cookiesCount = count, useCookies = count > 0) }
    }

    fun clearCookies() {
        CookiesManager.clearAllCookies(app)
        repository.updateSettings { it.copy(cookiesCount = 0) }
        emitToast("تم مسح جميع بيانات الجلسة والكوكيز")
    }

    // ---- FORMAT CONVERTER ----
    fun setConverterMode(mode: ConverterMode) = _converterState.update {
        it.copy(mode = mode, outputFilePath = null, errorMessage = null)
    }

    fun selectConverterInputUri(uri: Uri) {
        viewModelScope.launch {
            val fallbackExt = when (_converterState.value.mode) {
                ConverterMode.VIDEO -> "mp4"
                ConverterMode.AUDIO -> "mp3"
                ConverterMode.IMAGE -> "jpg"
            }
            runCatching {
                MediaConverter.copyUriToTemp(app, uri, fallbackExt)
            }.onSuccess { file ->
                _converterState.update {
                    it.copy(
                        inputFilePath = file.absolutePath,
                        inputDisplayName = file.name,
                        inputIsTemp = true,
                        outputFilePath = null,
                        errorMessage = null
                    )
                }
            }.onFailure { err ->
                emitToast(err.localizedMessage ?: "تعذر تحميل الملف")
            }
        }
    }

    fun selectConverterInputPath(path: String, mode: ConverterMode) {
        val file = File(path)
        if (!file.exists()) {
            emitToast("الملف غير موجود")
            return
        }
        _converterState.update {
            it.copy(
                mode = mode,
                inputFilePath = path,
                inputDisplayName = file.name,
                inputIsTemp = false,
                outputFilePath = null,
                errorMessage = null
            )
        }
    }

    fun setVideoOutputFormat(f: VideoOutputFormat) = _converterState.update { it.copy(videoOutputFormat = f) }
    fun setVideoScaleHeight(h: Int) = _converterState.update { it.copy(videoScaleHeight = h) }
    fun setVideoCompressPreset(p: VideoCompressPreset) = _converterState.update { it.copy(videoCompressPreset = p) }
    fun setMuteVideoAudio(m: Boolean) = _converterState.update { it.copy(muteVideoAudio = m) }
    fun setAudioOutputFormat(f: AudioOutputFormat) = _converterState.update { it.copy(audioOutputFormat = f) }
    fun setConverterAudioBitrate(b: AudioBitrate) = _converterState.update { it.copy(audioBitrate = b) }
    fun setImageOutputFormat(f: ImageOutputFormat) = _converterState.update { it.copy(imageOutputFormat = f) }
    fun setImageQuality(q: Int) = _converterState.update { it.copy(imageQuality = q) }
    fun setImageMaxWidth(w: Int) = _converterState.update { it.copy(imageMaxWidth = w) }
    fun setConverterTrimStart(s: String) = _converterState.update { it.copy(trimStart = s) }
    fun setConverterTrimEnd(e: String) = _converterState.update { it.copy(trimEnd = e) }

    fun cancelConversion() {
        MediaConverter.cancelCurrent()
        _converterState.update {
            it.copy(isConverting = false, statusText = "تم إلغاء التحويل")
        }
    }

    fun runConversion() {
        val cs = _converterState.value
        val path = cs.inputFilePath
        if (path.isNullOrBlank()) {
            emitToast("اختر ملفاً للتحويل أولاً")
            return
        }
        val input = File(path)
        if (!input.exists()) {
            emitToast("الملف المحدد غير متاح")
            return
        }
        _converterState.update {
            it.copy(isConverting = true, progress = 0f, statusText = "جاري التحضير...", errorMessage = null, outputFilePath = null)
        }

        viewModelScope.launch {
            val result = when (cs.mode) {
                ConverterMode.VIDEO -> MediaConverter.convertVideo(
                    context = app,
                    inputFile = input,
                    outputFormat = cs.videoOutputFormat,
                    scaleHeight = cs.videoScaleHeight,
                    trimStart = cs.trimStart,
                    trimEnd = cs.trimEnd,
                    compressPreset = cs.videoCompressPreset,
                    muteAudio = cs.muteVideoAudio,
                    deleteInputAfter = false
                ) { pct, label ->
                    _converterState.update { it.copy(progress = pct, statusText = label) }
                }

                ConverterMode.AUDIO -> MediaConverter.convertAudio(
                    context = app,
                    inputFile = input,
                    outputFormat = cs.audioOutputFormat,
                    bitrate = cs.audioBitrate,
                    trimStart = cs.trimStart,
                    trimEnd = cs.trimEnd,
                    deleteInputAfter = false
                ) { pct, label ->
                    _converterState.update { it.copy(progress = pct, statusText = label) }
                }

                ConverterMode.IMAGE -> MediaConverter.convertImage(
                    context = app,
                    inputFile = input,
                    outputFormat = cs.imageOutputFormat,
                    qualityPercent = cs.imageQuality,
                    maxWidthPx = cs.imageMaxWidth,
                    deleteInputAfter = false
                )
            }

            result.onSuccess { outFile ->
                _converterState.update {
                    it.copy(
                        isConverting = false,
                        progress = 100f,
                        statusText = "اكتمل التحويل وحُفظ في Download/AbuHaibaSaver/Converted",
                        outputFilePath = outFile.absolutePath
                    )
                }
                emitToast("تم التحويل بنجاح إلى ${outFile.extension.uppercase()}")
                refreshLibrary()
            }.onFailure { err ->
                _converterState.update {
                    it.copy(
                        isConverting = false,
                        errorMessage = err.localizedMessage ?: "حدث خطأ أثناء التحويل"
                    )
                }
            }
        }
    }

    // ---- LIBRARY & AUDIO PLAYER ----
    fun refreshLibrary() {
        viewModelScope.launch {
            _libraryItems.value = libraryManager.scanLibrary()
        }
    }

    fun playAudioTrack(path: String, queue: List<String>) = audioPlayer.playTrack(path, queue)
    fun toggleAudioPlayPause() = audioPlayer.togglePlayPause()
    fun seekAudio(posMs: Int) = audioPlayer.seekTo(posMs)
    fun playNextAudio() = audioPlayer.playNext()
    fun playPreviousAudio() = audioPlayer.playPrevious()
    fun stopAudio() = audioPlayer.stop()

    fun createAudioPlaylist(name: String) {
        libraryManager.createPlaylist(name)
        emitToast("تم إنشاء القائمة: $name")
    }

    fun deleteAudioPlaylist(id: String) = libraryManager.deletePlaylist(id)

    fun addTrackToPlaylist(playlistId: String, path: String) {
        libraryManager.addTrackToPlaylist(playlistId, path)
        emitToast("تمت إضافة المقطع إلى القائمة")
    }

    fun removeTrackFromPlaylist(playlistId: String, path: String) =
        libraryManager.removeTrackFromPlaylist(playlistId, path)

    // ---- VAULT ----
    fun setVaultPin(newPin: String) {
        val hash = VaultManager.hashPin(newPin)
        repository.updateSettings {
            it.copy(vaultPinHash = hash, vaultFailedAttempts = 0, vaultLockoutUntilMs = 0L)
        }
        _isVaultUnlocked.value = true
        refreshVaultItems()
        emitToast("تم تأمين الخزنة برمز PIN بنجاح")
    }

    fun getVaultLockoutRemainingSec(): Int {
        val until = settings.value.vaultLockoutUntilMs
        val rem = until - System.currentTimeMillis()
        return if (rem > 0L) ((rem + 999L) / 1000L).toInt() else 0
    }

    fun unlockVaultWithPin(pin: String): Boolean {
        val remSec = getVaultLockoutRemainingSec()
        if (remSec > 0) {
            emitToast("الخزنة مقفلة مؤقتاً — انتظر $remSec ثانية")
            return false
        }
        val ok = VaultManager.verifyPin(pin, settings.value.vaultPinHash)
        if (ok) {
            repository.updateSettings { it.copy(vaultFailedAttempts = 0, vaultLockoutUntilMs = 0L) }
            _isVaultUnlocked.value = true
            refreshVaultItems()
        } else {
            val attempts = settings.value.vaultFailedAttempts + 1
            if (attempts >= VaultManager.MAX_FAILED_ATTEMPTS) {
                val lockUntil = System.currentTimeMillis() + VaultManager.LOCKOUT_DURATION_MS
                repository.updateSettings {
                    it.copy(vaultFailedAttempts = 0, vaultLockoutUntilMs = lockUntil)
                }
                emitToast("محاولات خاطئة متكررة — تم القفل لمدة 30 ثانية")
            } else {
                repository.updateSettings { it.copy(vaultFailedAttempts = attempts) }
            }
        }
        return ok
    }

    fun unlockVaultByBiometric() {
        repository.updateSettings { it.copy(vaultFailedAttempts = 0, vaultLockoutUntilMs = 0L) }
        _isVaultUnlocked.value = true
        refreshVaultItems()
    }

    fun lockVault() {
        _isVaultUnlocked.value = false
    }

    fun refreshVaultItems() {
        viewModelScope.launch {
            _vaultItems.value = VaultManager.listVaultItems(app)
        }
    }

    fun moveFileToVault(path: String) {
        viewModelScope.launch {
            VaultManager.moveFileIntoVault(app, path)
                .onSuccess {
                    emitToast("تم نقل الملف إلى الخزنة السرية المشفّرة")
                    refreshLibrary()
                    if (_isVaultUnlocked.value) refreshVaultItems()
                }
                .onFailure { err -> emitToast(err.localizedMessage ?: "تعذر النقل إلى الخزنة") }
        }
    }

    fun importUriToVault(uri: Uri) {
        viewModelScope.launch {
            val name = "vault_${System.currentTimeMillis()}.mp4"
            VaultManager.importUriIntoVault(app, uri, name)
                .onSuccess {
                    emitToast("تم استيراد الملف وتشفيره داخل الخزنة")
                    refreshVaultItems()
                }
                .onFailure { err -> emitToast(err.localizedMessage ?: "تعذر الاستيراد") }
        }
    }

    fun restoreVaultItem(item: VaultItem) {
        viewModelScope.launch {
            VaultManager.restoreFromVault(app, item)
                .onSuccess {
                    emitToast("تمت استعادة الملف إلى التنزيلات")
                    refreshVaultItems()
                    refreshLibrary()
                }
                .onFailure { err -> emitToast(err.localizedMessage ?: "تعذرت الاستعادة") }
        }
    }

    fun deleteVaultItem(item: VaultItem) {
        viewModelScope.launch {
            VaultManager.deleteVaultItem(item)
            refreshVaultItems()
            emitToast("تم حذف الملف من الخزنة")
        }
    }

    // ---- SETTINGS ----
    fun setThemeMode(mode: ThemeMode) = repository.updateSettings { it.copy(themeMode = mode) }

    fun setDefaultVideoQuality(preset: VideoQualityPreset) {
        repository.updateSettings { it.copy(defaultVideoQuality = preset) }
        _homeState.update { it.copy(selectedVideoHeight = preset.height) }
    }

    fun setDefaultAudioFormat(format: AudioFormat) {
        repository.updateSettings { it.copy(defaultAudioFormat = format) }
        _homeState.update { it.copy(selectedAudioFormat = format) }
    }

    fun setDefaultAudioBitrate(bitrate: AudioBitrate) {
        repository.updateSettings { it.copy(defaultAudioBitrate = bitrate) }
        _homeState.update { it.copy(selectedAudioBitrate = bitrate) }
    }

    fun updateSetting(transform: (AppSettings) -> AppSettings) = repository.updateSettings(transform)

    fun updateYtDlpEngine(nightly: Boolean = false) {
        if (_isUpdatingEngine.value) return
        viewModelScope.launch {
            _isUpdatingEngine.value = true
            emitToast("جاري التحقق من تحديثات yt-dlp...")
            val result = engine.updateEngine(nightly)
            _isUpdatingEngine.value = false
            result.onSuccess { message ->
                repository.updateSettings {
                    val v = (engine.state.value as? EngineState.Ready)?.version ?: "محدّث"
                    it.copy(ytDlpVersionLabel = v)
                }
                emitToast(message)
            }.onFailure { err ->
                emitToast("فشل التحديث: ${err.localizedMessage ?: "خطأ غير معروف"}")
            }
        }
    }

    fun checkForAppUpdate(manual: Boolean = true) {
        if (_updateState.value is UpdateCheckState.Checking ||
            _updateState.value is UpdateCheckState.Downloading
        ) return
        if (manual) DownloadForegroundService.resetLastNotifiedUpdate(app)
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Checking
            AppUpdater.checkForUpdate(BuildConfig.VERSION_NAME)
                .onSuccess { info ->
                    if (info != null) {
                        val cached = AppUpdater.getCachedVerifiedApk(app, info)
                        if (cached != null) {
                            _updateState.value = UpdateCheckState.ReadyToInstall(info, cached)
                        } else {
                            _updateState.value = UpdateCheckState.Available(info)
                        }
                        if (!manual) {
                            DownloadForegroundService.showUpdateAvailable(app, info)
                        } else {
                            emitToast("يتوفر تحديث جديد: ${info.versionName}")
                        }
                    } else {
                        DownloadForegroundService.clearUpdateNotification(app)
                        repository.updateSettings {
                            it.copy(pendingUpdateApkPath = null, pendingUpdateVersion = null)
                        }
                        _updateState.value = UpdateCheckState.UpToDate
                        if (manual) emitToast("لديك أحدث إصدار بالفعل (${BuildConfig.VERSION_NAME})")
                    }
                }
                .onFailure { err ->
                    _updateState.value = UpdateCheckState.Error(
                        err.localizedMessage ?: "تعذر التحقق من التحديثات"
                    )
                    if (manual) emitToast(err.localizedMessage ?: "تعذر التحقق من التحديثات")
                }
        }
    }

    fun startAppUpdate(info: AppUpdateInfo) {
        if (_updateState.value is UpdateCheckState.Downloading) return
        viewModelScope.launch {
            _updateState.value = UpdateCheckState.Downloading(info, 0f, "جاري بدء تنزيل التحديث...")
            AppUpdater.downloadAndInstall(app, info) { pct, detail ->
                _updateState.value = UpdateCheckState.Downloading(info, pct, detail)
            }.onSuccess { (apkFile, launchResult) ->
                _updateState.value = UpdateCheckState.ReadyToInstall(info, apkFile)
                if (launchResult == InstallLaunchResult.NEED_PERMISSION) {
                    repository.updateSettings {
                        it.copy(pendingUpdateApkPath = apkFile.absolutePath, pendingUpdateVersion = info.versionName)
                    }
                } else {
                    repository.updateSettings {
                        it.copy(pendingUpdateApkPath = null, pendingUpdateVersion = null)
                    }
                    DownloadForegroundService.clearUpdateNotification(app)
                }
                emitToast(
                    when (launchResult) {
                        InstallLaunchResult.LAUNCHED -> "تم تنزيل التحديث وفتح شاشة التثبيت"
                        InstallLaunchResult.NEED_PERMISSION -> "اسمح بالتثبيت ثم ارجع — سيفتح تلقائياً"
                        InstallLaunchResult.FAILED -> "تم تنزيل التحديث — اضغط «تثبيت الآن»"
                    }
                )
            }.onFailure { err ->
                _updateState.value = UpdateCheckState.Error(err.localizedMessage ?: "فشل تنزيل التحديث")
                emitToast(err.localizedMessage ?: "فشل تنزيل التحديث")
            }
        }
    }

    fun installReadyUpdate(apkFile: File) {
        val res = AppUpdater.launchInstaller(app, apkFile)
        if (res == InstallLaunchResult.LAUNCHED) {
            repository.updateSettings { it.copy(pendingUpdateApkPath = null, pendingUpdateVersion = null) }
            DownloadForegroundService.clearUpdateNotification(app)
        }
    }

    fun onResumeCheckPendingUpdate() {
        val pendingPath = settings.value.pendingUpdateApkPath ?: return
        val file = File(pendingPath)
        if (!file.exists()) {
            repository.updateSettings { it.copy(pendingUpdateApkPath = null, pendingUpdateVersion = null) }
            return
        }
        if (AppUpdater.canInstallPackages(app)) {
            repository.updateSettings { it.copy(pendingUpdateApkPath = null, pendingUpdateVersion = null) }
            AppUpdater.launchInstaller(app, file)
            DownloadForegroundService.clearUpdateNotification(app)
        }
    }

    fun cancelAppUpdate() {
        AppUpdater.cancelDownload()
        val cur = _updateState.value
        if (cur is UpdateCheckState.Downloading) {
            _updateState.value = UpdateCheckState.Available(cur.info)
        }
    }

    private fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    override fun onCleared() {
        audioPlayer.stop()
        super.onCleared()
    }
}
