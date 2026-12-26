package com.abuhaiba.saver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioFormat
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.MediaInfo
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.PlatformDetector
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.data.ThemeMode
import com.abuhaiba.saver.data.VideoFormatOption
import com.abuhaiba.saver.data.VideoQualityPreset
import com.abuhaiba.saver.engine.EngineState
import com.abuhaiba.saver.ui.components.BrandLogoMark
import com.abuhaiba.saver.ui.components.EngineStatusPill
import com.abuhaiba.saver.ui.components.PlatformBadge
import com.abuhaiba.saver.ui.components.ShimmerLoadingCard
import com.abuhaiba.saver.ui.components.platformIcon
import com.abuhaiba.saver.ui.theme.EmeraldPrimary
import com.abuhaiba.saver.ui.theme.IndigoAccent
import com.abuhaiba.saver.viewmodel.HomeUiState

@Composable
fun HomeScreen(
    state: HomeUiState,
    engineState: EngineState,
    themeMode: ThemeMode,
    recentLinks: List<String>,
    onToggleTheme: () -> Unit,
    onUrlChanged: (String) -> Unit,
    onPasteClick: () -> Unit,
    onBatchEnqueue: (String) -> Unit,
    onClearClick: () -> Unit,
    onFetchClick: () -> Unit,
    onQuickDownloadClick: () -> Unit,
    onConfirmDuplicate: () -> Unit,
    onDismissDuplicate: () -> Unit,
    onOpenLoginForPlatform: (SocialPlatform?) -> Unit,
    onModeSelected: (MediaMode) -> Unit,
    onVideoHeightSelected: (Int) -> Unit,
    onAudioFormatSelected: (AudioFormat) -> Unit,
    onAudioBitrateSelected: (AudioBitrate) -> Unit,
    onToggleEmbedMetadata: (Boolean) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWatermarkFree: (Boolean) -> Unit,
    onToggleAria2c: (Boolean) -> Unit,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onTrimStartChanged: (String) -> Unit,
    onTrimEndChanged: (String) -> Unit,
    onToggleSaveToVault: (Boolean) -> Unit,
    onScheduledTimeChanged: (Long?) -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylist: (Boolean) -> Unit,
    onDismissInfo: () -> Unit,
    onRecentLinkClick: (String) -> Unit,
    onRemoveRecentLink: (String) -> Unit,
    onClearRecentLinks: () -> Unit = {},
    onNavigateToWhatsApp: () -> Unit,
    onNavigateToDownloads: () -> Unit
) {
    var showBatchDialog by remember { mutableStateOf(false) }
    var batchText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandLogoMark()
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "\u200EABU HAIBA SAVER",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        EngineStatusPill(engineState)
                    }
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Icon(
                        imageVector = when (themeMode) {
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.SCHEDULED -> Icons.Rounded.Schedule
                            ThemeMode.SYSTEM -> Icons.Rounded.AutoAwesome
                        },
                        contentDescription = "تبديل المظهر (${themeMode.labelAr})",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Smart Link Input Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ألصق رابط الفيديو أو الصوت أو الصورة",
                            style = MaterialTheme.typography.titleMedium
                        )
                        state.detectedPlatform?.let { platform ->
                            PlatformBadge(platform = platform, compact = true)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = onUrlChanged,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                "\u200Ehttps://youtube.com/... أو رابط إنستا / فيسبوك / ثريدز",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        leadingIcon = {
                            IconButton(onClick = onPasteClick) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "لصق من الحافظة",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        trailingIcon = {
                            if (state.urlInput.isNotBlank()) {
                                IconButton(onClick = onClearClick) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "مسح الرابط"
                                    )
                                }
                            }
                        }
                    )

                    AnimatedVisibility(visible = state.errorMessage != null) {
                        Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            val loginPlatform = state.errorNeedsLoginPlatform
                            if (loginPlatform != null) {
                                OutlinedButton(
                                    onClick = { onOpenLoginForPlatform(loginPlatform) },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                ) {
                                    Text("سجّل الدخول إلى ${loginPlatform.displayNameAr} الآن")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onFetchClick,
                            enabled = !state.isFetching && state.urlInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            if (state.isFetching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري التحليل...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("جلب الجودات")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onQuickDownloadClick()
                                if (state.duplicateWarningUrl == null) onNavigateToDownloads()
                            },
                            enabled = state.urlInput.isNotBlank() && !state.isFetching,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("تنزيل فوري")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = onPasteClick) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("لصق وتحليل تلقائي")
                        }
                        TextButton(onClick = { showBatchDialog = true }) {
                            Icon(
                                imageVector = Icons.Rounded.PlaylistAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("لصق متعدد")
                        }
                    }
                }
            }
        }

        // Shimmer Skeleton while fetching media metadata
        if (state.isFetching && state.fetchedInfo == null) {
            item { ShimmerLoadingCard() }
        }

        // Media Preview & Format Selector (if fetched)
        item {
            AnimatedVisibility(
                visible = state.fetchedInfo != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                state.fetchedInfo?.let { info ->
                    MediaPreviewCard(
                        info = info,
                        state = state,
                        onDismiss = onDismissInfo,
                        onModeSelected = onModeSelected,
                        onVideoHeightSelected = onVideoHeightSelected,
                        onAudioFormatSelected = onAudioFormatSelected,
                        onAudioBitrateSelected = onAudioBitrateSelected,
                        onToggleEmbedMetadata = onToggleEmbedMetadata,
                        onToggleSubtitles = onToggleSubtitles,
                        onToggleWatermarkFree = onToggleWatermarkFree,
                        onToggleAria2c = onToggleAria2c,
                        onTogglePlaylistEntry = onTogglePlaylistEntry,
                        onSelectAllPlaylist = onSelectAllPlaylist,
                        onStartDownload = {
                            onQuickDownloadClick()
                            onNavigateToDownloads()
                        }
                    )
                }
            }
        }

        if (showBatchDialog) {
            item {
                AlertDialog(
                    onDismissRequest = { showBatchDialog = false },
                    title = { Text("تنزيل متعدد للروابط (Batch)") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "ألصق عدة روابط (رابط في كل سطر أو داخل نص) وسيتم تنزيلها كلها بنفس الإعدادات الحالية.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = batchText,
                                onValueChange = { batchText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp),
                                placeholder = { Text("\u200Ehttps://...\nhttps://...") }
                            )
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            onBatchEnqueue(batchText)
                            batchText = ""
                            showBatchDialog = false
                            onNavigateToDownloads()
                        }) { Text("إضافة للقائمة") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBatchDialog = false }) { Text("إلغاء") }
                    }
                )
            }
        }

        if (state.duplicateWarningUrl != null) {
            item {
                AlertDialog(
                    onDismissRequest = onDismissDuplicate,
                    title = { Text("هذا الرابط موجود بالفعل") },
                    text = {
                        Text(
                            "لقد قمت بتنزيل هذا الرابط مسبقاً أو يوجد في قائمة الانتظار حالياً. هل تريد تنزيله مرة أخرى؟",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            onConfirmDuplicate()
                            onNavigateToDownloads()
                        }) { Text("تنزيل مرة أخرى") }
                    },
                    dismissButton = {
                        TextButton(onClick = onDismissDuplicate) { Text("إلغاء") }
                    }
                )
            }
        }

        // Quality & Mode Quick Card when nothing fetched yet
        if (state.fetchedInfo == null) {
            item {
                QuickOptionsCard(
                    state = state,
                    onModeSelected = onModeSelected,
                    onVideoHeightSelected = onVideoHeightSelected,
                    onAudioFormatSelected = onAudioFormatSelected,
                    onAudioBitrateSelected = onAudioBitrateSelected,
                    onToggleEmbedMetadata = onToggleEmbedMetadata,
                    onToggleSubtitles = onToggleSubtitles,
                    onToggleWatermarkFree = onToggleWatermarkFree,
                    onToggleAria2c = onToggleAria2c
                )
            }
        }

        // v2 Power Options: Trim, SponsorBlock, Vault, Schedule
        item {
            AdvancedDownloadOptionsCard(
                state = state,
                onToggleSponsorBlock = onToggleSponsorBlock,
                onTrimStartChanged = onTrimStartChanged,
                onTrimEndChanged = onTrimEndChanged,
                onToggleSaveToVault = onToggleSaveToVault,
                onScheduledTimeChanged = onScheduledTimeChanged
            )
        }

        // Supported Platforms Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "المنصات المدعومة",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val platforms = listOf(
                        SocialPlatform.YOUTUBE,
                        SocialPlatform.FACEBOOK,
                        SocialPlatform.INSTAGRAM,
                        SocialPlatform.THREADS,
                        SocialPlatform.WHATSAPP,
                        SocialPlatform.TIKTOK,
                        SocialPlatform.X_TWITTER,
                        SocialPlatform.REDDIT
                    )
                    platforms.forEach { platform ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, platform.color.copy(alpha = 0.28f)),
                            modifier = Modifier.clickable {
                                if (platform == SocialPlatform.WHATSAPP) {
                                    onNavigateToWhatsApp()
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(platform.color.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = platformIcon(platform),
                                        contentDescription = null,
                                        tint = platform.color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = platform.displayNameAr,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }

        // WhatsApp Status Saver Shortcut Banner
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToWhatsApp() },
                shape = RoundedCornerShape(20.dp),
                color = Color.Transparent
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color(0xFF065F46), Color(0xFF047857))
                            )
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "حافظ حالات واتساب وواتساب للأعمال",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "احفظ الصور والفيديوهات من الحالات بجودتها الأصلية بنقرة واحدة",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = platformIcon(SocialPlatform.WHATSAPP),
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Links
        if (recentLinks.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "آخر الروابط (${recentLinks.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    TextButton(onClick = onClearRecentLinks) {
                        Text(
                            text = "مسح الكل",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            items(recentLinks, key = { it }) { link ->
                val platform = PlatformDetector.detect(link)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onRecentLinkClick(link) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(platform.color.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = platformIcon(platform),
                                contentDescription = null,
                                tint = platform.color,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = platform.displayNameAr,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = link,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDirection = TextDirection.Ltr
                                ),
                                textAlign = TextAlign.Left,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        IconButton(onClick = { onRemoveRecentLink(link) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "حذف الرابط",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickOptionsCard(
    state: HomeUiState,
    onModeSelected: (MediaMode) -> Unit,
    onVideoHeightSelected: (Int) -> Unit,
    onAudioFormatSelected: (AudioFormat) -> Unit,
    onAudioBitrateSelected: (AudioBitrate) -> Unit,
    onToggleEmbedMetadata: (Boolean) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWatermarkFree: (Boolean) -> Unit,
    onToggleAria2c: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "إعدادات التنزيل السريع",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            ModeSelectorRow(selectedMode = state.selectedMode, onSelect = onModeSelected)

            when (state.selectedMode) {
                MediaMode.VIDEO -> {
                    Text(
                        text = "جودة الفيديو",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VideoQualityPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.selectedVideoHeight == preset.height,
                                onClick = { onVideoHeightSelected(preset.height) },
                                label = { Text(preset.badge) }
                            )
                        }
                    }
                }
                MediaMode.AUDIO -> {
                    AudioSelectorSection(
                        selectedFormat = state.selectedAudioFormat,
                        selectedBitrate = state.selectedAudioBitrate,
                        onFormatSelected = onAudioFormatSelected,
                        onBitrateSelected = onAudioBitrateSelected
                    )
                }
                MediaMode.IMAGES -> {
                    Text(
                        text = "سيتم حفظ الصور أو صورة الغلاف بأعلى دقة متاحة بصيغة JPG.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ExtraOptionChips(
                mode = state.selectedMode,
                embedMetadata = state.embedMetadata,
                downloadSubtitles = state.downloadSubtitles,
                watermarkFree = state.watermarkFree,
                useAria2c = state.useAria2c,
                onToggleEmbedMetadata = onToggleEmbedMetadata,
                onToggleSubtitles = onToggleSubtitles,
                onToggleWatermarkFree = onToggleWatermarkFree,
                onToggleAria2c = onToggleAria2c
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaPreviewCard(
    info: MediaInfo,
    state: HomeUiState,
    onDismiss: () -> Unit,
    onModeSelected: (MediaMode) -> Unit,
    onVideoHeightSelected: (Int) -> Unit,
    onAudioFormatSelected: (AudioFormat) -> Unit,
    onAudioBitrateSelected: (AudioBitrate) -> Unit,
    onToggleEmbedMetadata: (Boolean) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWatermarkFree: (Boolean) -> Unit,
    onToggleAria2c: (Boolean) -> Unit,
    onTogglePlaylistEntry: (String) -> Unit,
    onSelectAllPlaylist: (Boolean) -> Unit,
    onStartDownload: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Thumbnail & Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (!info.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = info.thumbnailUrl,
                        contentDescription = info.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                            )
                        )
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlatformBadge(platform = info.platform, compact = true)
                    if (info.durationSec > 0 && !info.isPlaylist) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.72f)
                        ) {
                            Text(
                                text = FormatUtils.formatDuration(info.durationSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    } else if (info.isPlaylist) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = IndigoAccent
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${info.playlistEntries.size} عنصر",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            Column {
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = info.uploader,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ModeSelectorRow(selectedMode = state.selectedMode, onSelect = onModeSelected)

            when (state.selectedMode) {
                MediaMode.VIDEO -> {
                    Text(
                        text = "اختر جودة الفيديو",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val formats = info.availableVideoFormats
                        formats.forEach { option: VideoFormatOption ->
                            val sizeLabel = option.estimatedSizeBytes?.let {
                                " • ${FormatUtils.formatBytes(it)}"
                            }.orEmpty()
                            FilterChip(
                                selected = state.selectedVideoHeight == option.height,
                                onClick = { onVideoHeightSelected(option.height) },
                                label = {
                                    Text("${option.badge}$sizeLabel")
                                },
                                leadingIcon = if (state.selectedVideoHeight == option.height) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }
                MediaMode.AUDIO -> {
                    AudioSelectorSection(
                        selectedFormat = state.selectedAudioFormat,
                        selectedBitrate = state.selectedAudioBitrate,
                        onFormatSelected = onAudioFormatSelected,
                        onBitrateSelected = onAudioBitrateSelected
                    )
                }
                MediaMode.IMAGES -> {
                    Text(
                        text = "سيتم تنزيل الصورة/الغلاف بأعلى دقة متاحة بصيغة JPG.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ExtraOptionChips(
                mode = state.selectedMode,
                embedMetadata = state.embedMetadata,
                downloadSubtitles = state.downloadSubtitles,
                watermarkFree = state.watermarkFree,
                useAria2c = state.useAria2c,
                onToggleEmbedMetadata = onToggleEmbedMetadata,
                onToggleSubtitles = onToggleSubtitles,
                onToggleWatermarkFree = onToggleWatermarkFree,
                onToggleAria2c = onToggleAria2c
            )

            // Playlist Entries Selector
            if (info.isPlaylist && info.playlistEntries.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "عناصر القائمة (${state.selectedPlaylistIds.size}/${info.playlistEntries.size})",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row {
                                TextButton(onClick = { onSelectAllPlaylist(true) }) {
                                    Text("تحديد الكل")
                                }
                                TextButton(onClick = { onSelectAllPlaylist(false) }) {
                                    Text("إلغاء")
                                }
                            }
                        }
                        info.playlistEntries.take(25).forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onTogglePlaylistEntry(entry.id) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = entry.id in state.selectedPlaylistIds,
                                    onCheckedChange = { onTogglePlaylistEntry(entry.id) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.durationSec > 0) {
                                        Text(
                                            text = FormatUtils.formatDuration(entry.durationSec),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onStartDownload,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color(0xFF022C22)
                )
            ) {
                Icon(imageVector = Icons.Rounded.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                val actionLabel = if (info.isPlaylist) {
                    "تنزيل المحدد (${state.selectedPlaylistIds.size})"
                } else {
                    when (state.selectedMode) {
                        MediaMode.VIDEO -> "تنزيل الفيديو (${if (state.selectedVideoHeight > 0) "${state.selectedVideoHeight}p" else "أفضل جودة"})"
                        MediaMode.AUDIO -> "تنزيل الصوت (${state.selectedAudioFormat.label} ${state.selectedAudioBitrate.kbps}k)"
                        MediaMode.IMAGES -> "حفظ الصورة بأعلى دقة"
                    }
                }
                Text(
                    text = actionLabel,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun ModeSelectorRow(
    selectedMode: MediaMode,
    onSelect: (MediaMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        MediaMode.entries.forEach { mode ->
            val selected = mode == selectedMode
            val icon = when (mode) {
                MediaMode.VIDEO -> Icons.Rounded.Videocam
                MediaMode.AUDIO -> Icons.Rounded.GraphicEq
                MediaMode.IMAGES -> Icons.Rounded.Image
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(mode) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = mode.labelAr,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AudioSelectorSection(
    selectedFormat: AudioFormat,
    selectedBitrate: AudioBitrate,
    onFormatSelected: (AudioFormat) -> Unit,
    onBitrateSelected: (AudioBitrate) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "صيغة الصوت",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AudioFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = fmt == selectedFormat,
                    onClick = { onFormatSelected(fmt) },
                    label = { Text(fmt.label) }
                )
            }
        }
        Text(
            text = "جودة الصوت (Bitrate)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AudioBitrate.entries.forEach { bitrate ->
                FilterChip(
                    selected = bitrate == selectedBitrate,
                    onClick = { onBitrateSelected(bitrate) },
                    label = { Text(bitrate.labelAr) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraOptionChips(
    mode: MediaMode,
    embedMetadata: Boolean,
    downloadSubtitles: Boolean,
    watermarkFree: Boolean,
    useAria2c: Boolean,
    onToggleEmbedMetadata: (Boolean) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onToggleWatermarkFree: (Boolean) -> Unit,
    onToggleAria2c: (Boolean) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilterChip(
            selected = useAria2c,
            onClick = { onToggleAria2c(!useAria2c) },
            label = { Text("تسريع Aria2c") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = IndigoAccent.copy(alpha = 0.2f),
                selectedLabelColor = IndigoAccent
            )
        )
        if (mode == MediaMode.VIDEO) {
            FilterChip(
                selected = watermarkFree,
                onClick = { onToggleWatermarkFree(!watermarkFree) },
                label = { Text("بدون علامة مائية") }
            )
            FilterChip(
                selected = downloadSubtitles,
                onClick = { onToggleSubtitles(!downloadSubtitles) },
                label = { Text("ترجمة تلقائية") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }
        if (mode == MediaMode.AUDIO) {
            FilterChip(
                selected = embedMetadata,
                onClick = { onToggleEmbedMetadata(!embedMetadata) },
                label = { Text("تضمين الغلاف والبيانات") }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedDownloadOptionsCard(
    state: HomeUiState,
    onToggleSponsorBlock: (Boolean) -> Unit,
    onTrimStartChanged: (String) -> Unit,
    onTrimEndChanged: (String) -> Unit,
    onToggleSaveToVault: (Boolean) -> Unit,
    onScheduledTimeChanged: (Long?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "خيارات متقدمة (قص • SponsorBlock • خزنة • جدولة)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = state.sponsorBlock,
                    onClick = { onToggleSponsorBlock(!state.sponsorBlock) },
                    label = { Text("تخطي إعلانات يوتيوب (SponsorBlock)") }
                )
                FilterChip(
                    selected = state.saveToVault,
                    onClick = { onToggleSaveToVault(!state.saveToVault) },
                    label = { Text(if (state.saveToVault) "حفظ في الخزنة ✓" else "حفظ في الخزنة السرية") }
                )
                FilterChip(
                    selected = state.scheduledAtMillis != null,
                    onClick = {
                        if (state.scheduledAtMillis != null) {
                            onScheduledTimeChanged(null)
                        } else {
                            val cal = java.util.Calendar.getInstance().apply {
                                add(java.util.Calendar.MINUTE, 10)
                            }
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    val target = java.util.Calendar.getInstance().apply {
                                        set(java.util.Calendar.HOUR_OF_DAY, hour)
                                        set(java.util.Calendar.MINUTE, minute)
                                        set(java.util.Calendar.SECOND, 0)
                                        if (timeInMillis <= System.currentTimeMillis()) {
                                            add(java.util.Calendar.DAY_OF_MONTH, 1)
                                        }
                                    }
                                    onScheduledTimeChanged(target.timeInMillis)
                                },
                                cal.get(java.util.Calendar.HOUR_OF_DAY),
                                cal.get(java.util.Calendar.MINUTE),
                                false
                            ).show()
                        }
                    },
                    label = {
                        Text(
                            state.scheduledAtMillis?.let {
                                "مجدول: ${FormatUtils.formatDateTime(it)}"
                            } ?: "جدولة التنزيل"
                        )
                    }
                )
            }

            if (state.selectedMode != MediaMode.IMAGES) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.trimStart,
                        onValueChange = onTrimStartChanged,
                        label = { Text("قص من (00:30)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedTextField(
                        value = state.trimEnd,
                        onValueChange = onTrimEndChanged,
                        label = { Text("إلى (01:45)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        }
    }
}
