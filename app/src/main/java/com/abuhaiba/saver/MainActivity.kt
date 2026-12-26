package com.abuhaiba.saver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abuhaiba.saver.data.PlatformDetector
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abuhaiba.saver.data.CookieSitePreset
import com.abuhaiba.saver.data.DownloadStatus
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.data.ThemeMode
import com.abuhaiba.saver.service.DownloadForegroundService
import com.abuhaiba.saver.service.SaverQuickTileService
import com.abuhaiba.saver.ui.components.MiniAudioPlayerBar
import com.abuhaiba.saver.ui.screens.ConverterScreen
import com.abuhaiba.saver.ui.screens.CookiesScreen
import com.abuhaiba.saver.ui.screens.DownloadsScreen
import com.abuhaiba.saver.ui.screens.HomeScreen
import com.abuhaiba.saver.ui.screens.LibraryScreen
import com.abuhaiba.saver.ui.screens.SettingsScreen
import com.abuhaiba.saver.ui.screens.StudioScreen
import com.abuhaiba.saver.ui.screens.ToolDestination
import com.abuhaiba.saver.ui.screens.ToolsHubScreen
import com.abuhaiba.saver.ui.screens.VaultScreen
import com.abuhaiba.saver.ui.screens.WhatsAppScreen
import com.abuhaiba.saver.ui.theme.AbuHaibaSaverTheme
import com.abuhaiba.saver.updater.UpdateCheckJobService
import com.abuhaiba.saver.updater.UpdateCheckState
import com.abuhaiba.saver.viewmodel.MainViewModel

private enum class AppTab(val labelAr: String, val icon: ImageVector) {
    HOME("الرئيسية", Icons.Rounded.Home),
    WHATSAPP("الحالات", Icons.AutoMirrored.Rounded.Chat),
    DOWNLOADS("التنزيلات", Icons.Rounded.Download),
    TOOLS("الأدوات", Icons.Rounded.Build),
    SETTINGS("الإعدادات", Icons.Rounded.Settings)
}

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val openUpdateTrigger = mutableStateOf(false)

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestRuntimePermissions()
        UpdateCheckJobService.schedule(this)
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            AbuHaibaSaverTheme(themeMode = settings.themeMode) {
                AbuHaibaSaverRoot(
                    viewModel = viewModel,
                    openUpdateSignal = openUpdateTrigger.value,
                    onConsumeOpenUpdate = { openUpdateTrigger.value = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkClipboardOnResume()
        viewModel.onResumeCheckPendingUpdate()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(DownloadForegroundService.EXTRA_OPEN_UPDATE, false) == true) {
            openUpdateTrigger.value = true
            intent.removeExtra(DownloadForegroundService.EXTRA_OPEN_UPDATE)
        }
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        viewModel.handleIncomingSharedText(sharedText)
                    }
                }
            }
            SaverQuickTileService.ACTION_QUICK_PASTE -> {
                viewModel.pasteFromClipboard(autoFetch = true)
            }
        }
    }

    private fun requestRuntimePermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }
    }
}

@Composable
private fun AbuHaibaSaverRoot(
    viewModel: MainViewModel,
    openUpdateSignal: Boolean,
    onConsumeOpenUpdate: () -> Unit
) {
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var activeTool by rememberSaveable { mutableStateOf(ToolDestination.HUB) }
    var targetLoginSite by rememberSaveable { mutableStateOf(CookieSitePreset.INSTAGRAM) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val whatsappState by viewModel.whatsappState.collectAsStateWithLifecycle()
    val converterState by viewModel.converterState.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val recentLinks by viewModel.recentLinks.collectAsStateWithLifecycle()
    val libraryItems by viewModel.libraryItems.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val audioState by viewModel.audioPlayerState.collectAsStateWithLifecycle()
    val vaultItems by viewModel.vaultItems.collectAsStateWithLifecycle()
    val quickShareUrl by viewModel.quickShareUrl.collectAsStateWithLifecycle()
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val isUpdatingEngine by viewModel.isUpdatingEngine.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    var dismissUpdateDialog by rememberSaveable { mutableStateOf(false) }

    val hasAppUpdate = updateState is UpdateCheckState.Available ||
        updateState is UpdateCheckState.Downloading ||
        updateState is UpdateCheckState.ReadyToInstall

    val activeDownloadCount = tasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.SCHEDULED ||
            it.status == DownloadStatus.WAITING_WIFI ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.MERGING
    }

    LaunchedEffect(openUpdateSignal) {
        if (openUpdateSignal) {
            currentTab = AppTab.SETTINGS
            dismissUpdateDialog = false
            viewModel.checkForAppUpdate(manual = true)
            onConsumeOpenUpdate()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // Proper Back navigation inside Tools sub-screens and non-Home tabs
    BackHandler(enabled = currentTab != AppTab.HOME) {
        if (currentTab == AppTab.TOOLS && activeTool != ToolDestination.HUB) {
            activeTool = ToolDestination.HUB
        } else {
            currentTab = AppTab.HOME
        }
    }

    fun openLoginForPlatform(platform: SocialPlatform?) {
        targetLoginSite = CookieSitePreset.forPlatform(platform)
        currentTab = AppTab.TOOLS
        activeTool = ToolDestination.COOKIES
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                MiniAudioPlayerBar(
                    state = audioState,
                    onTogglePlayPause = viewModel::toggleAudioPlayPause,
                    onNext = viewModel::playNextAudio,
                    onPrevious = viewModel::playPreviousAudio,
                    onClose = viewModel::stopAudio
                )
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentTab == tab,
                            onClick = {
                                currentTab = tab
                                if (tab == AppTab.TOOLS) activeTool = ToolDestination.HUB
                            },
                            icon = {
                                when {
                                    tab == AppTab.DOWNLOADS && activeDownloadCount > 0 -> {
                                        BadgedBox(badge = { Badge { Text("$activeDownloadCount") } }) {
                                            Icon(imageVector = tab.icon, contentDescription = tab.labelAr)
                                        }
                                    }
                                    tab == AppTab.SETTINGS && hasAppUpdate -> {
                                        BadgedBox(badge = { Badge() }) {
                                            Icon(imageVector = tab.icon, contentDescription = tab.labelAr)
                                        }
                                    }
                                    else -> {
                                        Icon(imageVector = tab.icon, contentDescription = tab.labelAr)
                                    }
                                }
                            },
                            label = { Text(tab.labelAr) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                AppTab.HOME -> HomeScreen(
                    state = homeState,
                    engineState = engineState,
                    themeMode = settings.themeMode,
                    recentLinks = recentLinks,
                    onToggleTheme = {
                        val next = when (settings.themeMode) {
                            ThemeMode.DARK -> ThemeMode.LIGHT
                            ThemeMode.LIGHT -> ThemeMode.SCHEDULED
                            ThemeMode.SCHEDULED -> ThemeMode.SYSTEM
                            ThemeMode.SYSTEM -> ThemeMode.DARK
                        }
                        viewModel.setThemeMode(next)
                    },
                    onUrlChanged = viewModel::onUrlChanged,
                    onPasteClick = { viewModel.pasteFromClipboard(autoFetch = true) },
                    onBatchEnqueue = viewModel::enqueueBatchUrls,
                    onClearClick = viewModel::clearUrlInput,
                    onFetchClick = { viewModel.fetchMediaInfo() },
                    onQuickDownloadClick = { viewModel.startDownloadFromCurrentState(ignoreDuplicate = false) },
                    onConfirmDuplicate = viewModel::confirmDuplicateDownload,
                    onDismissDuplicate = viewModel::dismissDuplicateWarning,
                    onOpenLoginForPlatform = ::openLoginForPlatform,
                    onModeSelected = viewModel::setMode,
                    onVideoHeightSelected = viewModel::setVideoHeight,
                    onAudioFormatSelected = viewModel::setAudioFormat,
                    onAudioBitrateSelected = viewModel::setAudioBitrate,
                    onToggleEmbedMetadata = viewModel::setEmbedMetadata,
                    onToggleSubtitles = viewModel::setDownloadSubtitles,
                    onToggleWatermarkFree = viewModel::setWatermarkFree,
                    onToggleAria2c = viewModel::setUseAria2c,
                    onToggleSponsorBlock = viewModel::setSponsorBlock,
                    onTrimStartChanged = viewModel::setTrimStart,
                    onTrimEndChanged = viewModel::setTrimEnd,
                    onToggleSaveToVault = viewModel::setSaveToVault,
                    onScheduledTimeChanged = viewModel::setScheduledTime,
                    onTogglePlaylistEntry = viewModel::togglePlaylistEntry,
                    onSelectAllPlaylist = viewModel::selectAllPlaylistEntries,
                    onDismissInfo = viewModel::dismissFetchedInfo,
                    onRecentLinkClick = viewModel::selectRecentLink,
                    onRemoveRecentLink = viewModel::removeRecentLink,
                    onClearRecentLinks = viewModel::clearRecentLinks,
                    onNavigateToWhatsApp = { currentTab = AppTab.WHATSAPP },
                    onNavigateToDownloads = { currentTab = AppTab.DOWNLOADS }
                )

                AppTab.WHATSAPP -> WhatsAppScreen(
                    state = whatsappState,
                    settings = settings,
                    onFolderGranted = viewModel::onWhatsAppFolderGranted,
                    onFilterChanged = viewModel::setWhatsAppFilter,
                    onRefresh = viewModel::refreshWhatsAppStatuses,
                    onSaveStatus = viewModel::saveWhatsAppStatus,
                    onSaveAll = viewModel::saveAllVisibleWhatsAppStatuses
                )

                AppTab.DOWNLOADS -> DownloadsScreen(
                    tasks = tasks,
                    history = history,
                    onStartTaskNow = viewModel::startTaskNow,
                    onCancelTask = viewModel::cancelTask,
                    onCancelAllTasks = viewModel::cancelAllTasks,
                    onRetryTask = viewModel::retryTask,
                    onRemoveTask = viewModel::removeTask,
                    onClearFinishedTasks = viewModel::clearFinishedTasks,
                    onRedownloadHistory = viewModel::redownloadFromHistory,
                    onDeleteHistory = viewModel::deleteHistoryItem,
                    onOpenLoginForPlatform = ::openLoginForPlatform,
                    onSendToConverter = { path, mode ->
                        viewModel.selectConverterInputPath(path, mode)
                        currentTab = AppTab.TOOLS
                        activeTool = ToolDestination.CONVERTER
                    },
                    onOpenStudio = {
                        currentTab = AppTab.TOOLS
                        activeTool = ToolDestination.STUDIO
                    }
                )

                AppTab.TOOLS -> when (activeTool) {
                    ToolDestination.HUB -> ToolsHubScreen(
                        settings = settings,
                        libraryCount = libraryItems.size,
                        onOpenTool = { dest ->
                            if (dest == ToolDestination.LIBRARY) viewModel.refreshLibrary()
                            activeTool = dest
                        }
                    )

                    ToolDestination.STUDIO -> StudioScreen(
                        onBack = { activeTool = ToolDestination.HUB }
                    )

                    ToolDestination.CONVERTER -> ConverterScreen(
                        state = converterState,
                        onBack = { activeTool = ToolDestination.HUB },
                        onModeChanged = viewModel::setConverterMode,
                        onFilePicked = viewModel::selectConverterInputUri,
                        onVideoFormatChanged = viewModel::setVideoOutputFormat,
                        onVideoScaleChanged = viewModel::setVideoScaleHeight,
                        onVideoCompressPresetChanged = viewModel::setVideoCompressPreset,
                        onMuteAudioChanged = viewModel::setMuteVideoAudio,
                        onAudioFormatChanged = viewModel::setAudioOutputFormat,
                        onAudioBitrateChanged = viewModel::setConverterAudioBitrate,
                        onImageFormatChanged = viewModel::setImageOutputFormat,
                        onImageQualityChanged = viewModel::setImageQuality,
                        onImageMaxWidthChanged = viewModel::setImageMaxWidth,
                        onTrimStartChanged = viewModel::setConverterTrimStart,
                        onTrimEndChanged = viewModel::setConverterTrimEnd,
                        onConvertClick = viewModel::runConversion,
                        onCancelConvert = viewModel::cancelConversion,
                        onMoveToVault = viewModel::moveFileToVault
                    )

                    ToolDestination.LIBRARY -> LibraryScreen(
                        items = libraryItems,
                        playlists = playlists,
                        onBack = { activeTool = ToolDestination.HUB },
                        onRefresh = viewModel::refreshLibrary,
                        onPlayAudio = viewModel::playAudioTrack,
                        onCreatePlaylist = viewModel::createAudioPlaylist,
                        onDeletePlaylist = viewModel::deleteAudioPlaylist,
                        onAddTrackToPlaylist = viewModel::addTrackToPlaylist,
                        onSendToConverter = { path, mode ->
                            viewModel.selectConverterInputPath(path, mode)
                            activeTool = ToolDestination.CONVERTER
                        },
                        onMoveToVault = viewModel::moveFileToVault
                    )

                    ToolDestination.VAULT -> VaultScreen(
                        hasPinConfigured = !settings.vaultPinHash.isNullOrBlank(),
                        isUnlocked = isVaultUnlocked,
                        biometricEnabled = settings.vaultBiometricEnabled,
                        lockoutUntilMs = settings.vaultLockoutUntilMs,
                        items = vaultItems,
                        onBack = { activeTool = ToolDestination.HUB },
                        onSetPin = viewModel::setVaultPin,
                        onVerifyPin = viewModel::unlockVaultWithPin,
                        onBiometricUnlocked = viewModel::unlockVaultByBiometric,
                        onLock = viewModel::lockVault,
                        onImportUri = viewModel::importUriToVault,
                        onRestoreItem = viewModel::restoreVaultItem,
                        onDeleteItem = viewModel::deleteVaultItem
                    )

                    ToolDestination.COOKIES -> CookiesScreen(
                        cookiesCount = settings.cookiesCount,
                        initialSite = targetLoginSite,
                        onBack = { activeTool = ToolDestination.HUB },
                        onExportCookies = viewModel::exportCookiesFromWebView,
                        onCookiesCountChanged = viewModel::onCookiesCountUpdated,
                        onImportCookiesText = viewModel::importCookiesText,
                        onClearCookies = viewModel::clearCookies
                    )
                }

                AppTab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    engineState = engineState,
                    isUpdatingEngine = isUpdatingEngine,
                    updateState = updateState,
                    onCheckAppUpdate = {
                        dismissUpdateDialog = false
                        viewModel.checkForAppUpdate(manual = true)
                    },
                    onStartAppUpdate = viewModel::startAppUpdate,
                    onInstallReadyUpdate = viewModel::installReadyUpdate,
                    onCancelAppUpdate = viewModel::cancelAppUpdate,
                    onThemeChanged = viewModel::setThemeMode,
                    onDefaultVideoQualityChanged = viewModel::setDefaultVideoQuality,
                    onDefaultAudioFormatChanged = viewModel::setDefaultAudioFormat,
                    onDefaultAudioBitrateChanged = viewModel::setDefaultAudioBitrate,
                    onUpdateSetting = viewModel::updateSetting,
                    onUpdateEngine = viewModel::updateYtDlpEngine,
                    onClearHistory = viewModel::clearHistory
                )
            }
        }
    }

    val availableUpdate = updateState as? UpdateCheckState.Available
    val readyUpdate = updateState as? UpdateCheckState.ReadyToInstall
    val dialogInfo = availableUpdate?.info ?: readyUpdate?.info
    if (dialogInfo != null && !dismissUpdateDialog) {
        AlertDialog(
            onDismissRequest = { dismissUpdateDialog = true },
            title = { Text("يتوفر تحديث جديد (${dialogInfo.versionName})") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(dialogInfo.releaseNotes, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    dismissUpdateDialog = true
                    currentTab = AppTab.SETTINGS
                    if (readyUpdate != null) {
                        viewModel.installReadyUpdate(readyUpdate.apkFile)
                    } else {
                        viewModel.startAppUpdate(dialogInfo)
                    }
                }) {
                    Text(if (readyUpdate != null) "تثبيت الآن" else "تحديث الآن")
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissUpdateDialog = true }) {
                    Text("لاحقاً")
                }
            }
        )
    }

    val sharedUrl = quickShareUrl
    if (sharedUrl != null) {
        val platform = PlatformDetector.detect(sharedUrl)
        AlertDialog(
            onDismissRequest = { viewModel.dismissQuickShare() },
            title = { Text("تحميل سريع • ${platform.displayNameAr}") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = sharedUrl,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            viewModel.quickDownloadShared(sharedUrl, audioOnly = false)
                            currentTab = AppTab.DOWNLOADS
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تنزيل فيديو الآن")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            viewModel.quickDownloadShared(sharedUrl, audioOnly = true)
                            currentTab = AppTab.DOWNLOADS
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("تنزيل صوت (MP3)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            viewModel.previewShared(sharedUrl)
                            currentTab = AppTab.HOME
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("معاينة واختيار الجودة")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissQuickShare() }) {
                    Text("إلغاء")
                }
            }
        )
    }
}
