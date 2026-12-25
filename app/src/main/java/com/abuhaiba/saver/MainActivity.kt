package com.abuhaiba.saver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.abuhaiba.saver.data.DownloadStatus
import com.abuhaiba.saver.data.ThemeMode
import com.abuhaiba.saver.service.SaverQuickTileService
import com.abuhaiba.saver.ui.components.MiniAudioPlayerBar
import com.abuhaiba.saver.ui.screens.ConverterScreen
import com.abuhaiba.saver.ui.screens.CookiesScreen
import com.abuhaiba.saver.ui.screens.DownloadsScreen
import com.abuhaiba.saver.ui.screens.HomeScreen
import com.abuhaiba.saver.ui.screens.LibraryScreen
import com.abuhaiba.saver.ui.screens.SettingsScreen
import com.abuhaiba.saver.ui.screens.ToolDestination
import com.abuhaiba.saver.ui.screens.ToolsHubScreen
import com.abuhaiba.saver.ui.screens.VaultScreen
import com.abuhaiba.saver.ui.screens.WhatsAppScreen
import com.abuhaiba.saver.ui.theme.AbuHaibaSaverTheme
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

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestRuntimePermissions()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            AbuHaibaSaverTheme(themeMode = settings.themeMode) {
                AbuHaibaSaverRoot(viewModel = viewModel)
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
    }

    private fun handleIncomingIntent(intent: Intent?) {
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
private fun AbuHaibaSaverRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(AppTab.HOME) }
    var activeTool by rememberSaveable { mutableStateOf(ToolDestination.HUB) }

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
    val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val isUpdatingEngine by viewModel.isUpdatingEngine.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    var dismissUpdateDialog by rememberSaveable { mutableStateOf(false) }

    val hasAppUpdate = updateState is com.abuhaiba.saver.updater.UpdateCheckState.Available ||
        updateState is com.abuhaiba.saver.updater.UpdateCheckState.Downloading

    val activeDownloadCount = tasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.SCHEDULED ||
            it.status == DownloadStatus.WAITING_WIFI ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.MERGING
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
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
                        val next = if (settings.themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
                        viewModel.setThemeMode(next)
                    },
                    onUrlChanged = viewModel::onUrlChanged,
                    onPasteClick = { viewModel.pasteFromClipboard(autoFetch = true) },
                    onClearClick = viewModel::clearUrlInput,
                    onFetchClick = { viewModel.fetchMediaInfo() },
                    onQuickDownloadClick = viewModel::startDownloadFromCurrentState,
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
                    onRetryTask = viewModel::retryTask,
                    onRemoveTask = viewModel::removeTask,
                    onClearFinishedTasks = viewModel::clearFinishedTasks,
                    onRedownloadHistory = viewModel::redownloadFromHistory,
                    onDeleteHistory = viewModel::deleteHistoryItem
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

                    ToolDestination.STUDIO -> com.abuhaiba.saver.ui.screens.StudioScreen(
                        onBack = { activeTool = ToolDestination.HUB }
                    )

                    ToolDestination.CONVERTER -> ConverterScreen(
                        state = converterState,
                        onBack = { activeTool = ToolDestination.HUB },
                        onModeChanged = viewModel::setConverterMode,
                        onFilePicked = viewModel::selectConverterInputUri,
                        onVideoFormatChanged = viewModel::setVideoOutputFormat,
                        onVideoScaleChanged = viewModel::setVideoScaleHeight,
                        onAudioFormatChanged = viewModel::setAudioOutputFormat,
                        onAudioBitrateChanged = viewModel::setConverterAudioBitrate,
                        onImageFormatChanged = viewModel::setImageOutputFormat,
                        onImageQualityChanged = viewModel::setImageQuality,
                        onImageMaxWidthChanged = viewModel::setImageMaxWidth,
                        onTrimStartChanged = viewModel::setConverterTrimStart,
                        onTrimEndChanged = viewModel::setConverterTrimEnd,
                        onConvertClick = viewModel::runConversion,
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
                        onBack = { activeTool = ToolDestination.HUB },
                        onExportCookies = viewModel::exportCookiesFromWebView,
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

    val availableUpdate = updateState as? com.abuhaiba.saver.updater.UpdateCheckState.Available
    if (availableUpdate != null && !dismissUpdateDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dismissUpdateDialog = true },
            title = { Text("يتوفر تحديث جديد (${availableUpdate.info.versionName})") },
            text = {
                Text(availableUpdate.info.releaseNotes.take(300))
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    dismissUpdateDialog = true
                    currentTab = AppTab.SETTINGS
                    viewModel.startAppUpdate(availableUpdate.info)
                }) { Text("تحديث الآن") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { dismissUpdateDialog = true }) {
                    Text("لاحقاً")
                }
            }
        )
    }
}
