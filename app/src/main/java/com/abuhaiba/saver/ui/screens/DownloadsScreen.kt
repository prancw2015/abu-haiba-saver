package com.abuhaiba.saver.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.abuhaiba.saver.data.DownloadStatus
import com.abuhaiba.saver.data.DownloadTask
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.HistoryItem
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Transform
import com.abuhaiba.saver.data.ConverterMode
import com.abuhaiba.saver.engine.YtDlpEngine
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.ui.components.EmptyStateCard
import com.abuhaiba.saver.ui.components.PlatformBadge
import com.abuhaiba.saver.ui.theme.EmeraldPrimary

@Composable
fun DownloadsScreen(
    tasks: List<DownloadTask>,
    history: List<HistoryItem>,
    onStartTaskNow: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onCancelAllTasks: () -> Unit,
    onRetryTask: (String) -> Unit,
    onRemoveTask: (String) -> Unit,
    onClearFinishedTasks: () -> Unit,
    onRedownloadHistory: (HistoryItem) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onOpenLoginForPlatform: (SocialPlatform?) -> Unit,
    onSendToConverter: (String, ConverterMode) -> Unit,
    onOpenStudio: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var platformFilter by remember { mutableStateOf<SocialPlatform?>(null) }

    val activeCount = tasks.count {
        it.status == DownloadStatus.QUEUED ||
            it.status == DownloadStatus.SCHEDULED ||
            it.status == DownloadStatus.WAITING_WIFI ||
            it.status == DownloadStatus.DOWNLOADING ||
            it.status == DownloadStatus.MERGING
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "التنزيلات والسجل",
                style = MaterialTheme.typography.headlineMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val failedTasks = if (selectedTab == 0) {
                    tasks.filter {
                        it.status == DownloadStatus.FAILED || it.status == DownloadStatus.CANCELLED
                    }
                } else emptyList()
                if (selectedTab == 0 && failedTasks.isNotEmpty()) {
                    TextButton(onClick = { failedTasks.forEach { onRetryTask(it.id) } }) {
                        Text("إعادة الفاشل (${failedTasks.size})", color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (selectedTab == 0 && activeCount > 1) {
                    TextButton(onClick = onCancelAllTasks) {
                        Text("إلغاء الكل", color = MaterialTheme.colorScheme.error)
                    }
                }
                if (selectedTab == 0 && tasks.any {
                        it.status == DownloadStatus.COMPLETED ||
                            it.status == DownloadStatus.CANCELLED ||
                            it.status == DownloadStatus.FAILED
                    }
                ) {
                    TextButton(onClick = onClearFinishedTasks) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("تنظيف")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Text(
                        if (activeCount > 0) "قائمة الانتظار ($activeCount)"
                        else "قائمة الانتظار (${tasks.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("السجل (${history.size})", fontWeight = FontWeight.Bold) }
            )
        }

        if (selectedTab == 0) {
            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    EmptyStateCard(
                        icon = Icons.Rounded.Download,
                        title = "لا توجد تنزيلات حالية",
                        subtitle = "ألصق أي رابط من الصفحة الرئيسية أو شارك الفيديو مباشرة إلى ABU HAIBA SAVER وسيظهر تقدم التنزيل هنا."
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tasks, key = { it.id }) { task ->
                        DownloadTaskCard(
                            task = task,
                            onStartNow = { onStartTaskNow(task.id) },
                            onCancel = { onCancelTask(task.id) },
                            onRetry = { onRetryTask(task.id) },
                            onRemove = { onRemoveTask(task.id) },
                            onOpen = {
                                task.outputPath?.let { MediaSaverUtils.openFile(context, it) }
                            },
                            onShare = {
                                task.outputPath?.let { MediaSaverUtils.shareFile(context, it) }
                            },
                            onSendViaSender = {
                                task.outputPath?.let { MediaSaverUtils.shareViaAbuHaibaSender(context, it) }
                            },
                            onConvert = {
                                task.outputPath?.let { p ->
                                    val cMode = when (task.mode) {
                                        MediaMode.VIDEO -> ConverterMode.VIDEO
                                        MediaMode.AUDIO -> ConverterMode.AUDIO
                                        MediaMode.IMAGES -> ConverterMode.IMAGE
                                    }
                                    onSendToConverter(p, cMode)
                                }
                            },
                            onOpenStudio = onOpenStudio,
                            onOpenLogin = { p -> onOpenLoginForPlatform(p) }
                        )
                    }
                }
            }
        } else {
            val filteredHistory = remember(history, searchQuery, platformFilter) {
                history.filter { item ->
                    val matchesPlatform = platformFilter == null || item.platform == platformFilter
                    val matchesQuery = searchQuery.isBlank() ||
                        item.title.contains(searchQuery, true) ||
                        item.url.contains(searchQuery, true)
                    matchesPlatform && matchesQuery
                }
            }

            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    placeholder = { Text("ابحث في سجل التنزيلات...") },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = platformFilter == null,
                        onClick = { platformFilter = null },
                        label = { Text("الكل") }
                    )
                    listOf(
                        SocialPlatform.YOUTUBE,
                        SocialPlatform.FACEBOOK,
                        SocialPlatform.INSTAGRAM,
                        SocialPlatform.THREADS,
                        SocialPlatform.TIKTOK,
                        SocialPlatform.X_TWITTER,
                        SocialPlatform.REDDIT
                    ).forEach { platform ->
                        FilterChip(
                            selected = platformFilter == platform,
                            onClick = {
                                platformFilter = if (platformFilter == platform) null else platform
                            },
                            label = { Text(platform.displayNameAr) }
                        )
                    }
                }

                if (filteredHistory.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                    ) {
                        EmptyStateCard(
                            icon = Icons.Rounded.History,
                            title = "السجل فارغ",
                            subtitle = "كل الملفات التي تكتمل عملية تنزيلها تُحفظ تلقائياً في السجل مع إمكانية الفتح والمشاركة وإعادة التنزيل."
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredHistory, key = { it.id }) { item ->
                            HistoryItemCard(
                                item = item,
                                onOpen = {
                                    if (item.filePath.isNotBlank()) {
                                        MediaSaverUtils.openFile(context, item.filePath)
                                    }
                                },
                                onShare = {
                                    if (item.filePath.isNotBlank()) {
                                        MediaSaverUtils.shareFile(context, item.filePath)
                                    }
                                },
                                onSendViaSender = {
                                    if (item.filePath.isNotBlank()) {
                                        MediaSaverUtils.shareViaAbuHaibaSender(context, item.filePath)
                                    }
                                },
                                onConvert = {
                                    if (item.filePath.isNotBlank()) {
                                        val cMode = when (item.mode) {
                                            MediaMode.VIDEO -> ConverterMode.VIDEO
                                            MediaMode.AUDIO -> ConverterMode.AUDIO
                                            MediaMode.IMAGES -> ConverterMode.IMAGE
                                        }
                                        onSendToConverter(item.filePath, cMode)
                                    }
                                },
                                onCopyLink = {
                                    MediaSaverUtils.copyToClipboard(context, item.url)
                                },
                                onRedownload = { onRedownloadHistory(item) },
                                onDelete = { onDeleteHistory(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTask,
    onStartNow: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSendViaSender: () -> Unit,
    onConvert: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenLogin: (SocialPlatform) -> Unit
) {
    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> EmeraldPrimary
        DownloadStatus.FAILED -> MaterialTheme.colorScheme.error
        DownloadStatus.CANCELLED -> Color(0xFF94A3B8)
        DownloadStatus.MERGING -> Color(0xFF0284C7)
        DownloadStatus.SCHEDULED, DownloadStatus.WAITING_WIFI -> Color(0xFFF59E0B)
        else -> MaterialTheme.colorScheme.primary
    }
    val loginPlatform = if (task.status == DownloadStatus.FAILED) {
        YtDlpEngine.detectLoginPlatform(task.errorMessage, task.url)
    } else null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!task.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = task.thumbnailUrl,
                            contentDescription = task.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = when (task.mode) {
                                MediaMode.VIDEO -> Icons.Rounded.Videocam
                                MediaMode.AUDIO -> Icons.Rounded.GraphicEq
                                MediaMode.IMAGES -> Icons.Rounded.Image
                            },
                            contentDescription = null,
                            tint = task.platform.color
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlatformBadge(platform = task.platform, compact = true)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = task.qualityBadge,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (task.status == DownloadStatus.DOWNLOADING ||
                task.status == DownloadStatus.MERGING ||
                task.status == DownloadStatus.QUEUED
            ) {
                if (task.progress > 0f) {
                    LinearProgressIndicator(
                        progress = { (task.progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = statusColor
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = statusColor
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    when (task.status) {
                        DownloadStatus.COMPLETED -> Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp)
                        )
                        DownloadStatus.FAILED -> Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp)
                        )
                        else -> Unit
                    }
                    Text(
                        text = task.errorMessage ?: task.statusDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.SCHEDULED || task.status == DownloadStatus.WAITING_WIFI) statusColor
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (task.status) {
                        DownloadStatus.SCHEDULED, DownloadStatus.WAITING_WIFI -> {
                            TextButton(onClick = onStartNow) {
                                Text("بدء الآن")
                            }
                            IconButton(onClick = onCancel) {
                                Icon(
                                    Icons.Rounded.Cancel,
                                    contentDescription = "إلغاء",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING, DownloadStatus.MERGING -> {
                            IconButton(onClick = onCancel) {
                                Icon(
                                    Icons.Rounded.Cancel,
                                    contentDescription = "إلغاء",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        DownloadStatus.COMPLETED -> {
                            IconButton(onClick = onOpen) {
                                Icon(
                                    Icons.Rounded.FolderOpen,
                                    contentDescription = "فتح",
                                    tint = EmeraldPrimary
                                )
                            }
                            IconButton(onClick = onSendViaSender) {
                                Icon(
                                    Icons.Rounded.Send,
                                    contentDescription = "إرسال عبر Abu Haiba Sender",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = onConvert) {
                                Icon(
                                    Icons.Rounded.Transform,
                                    contentDescription = "تحويل الصيغة"
                                )
                            }
                            IconButton(onClick = onShare) {
                                Icon(Icons.Rounded.Share, contentDescription = "مشاركة")
                            }
                        }
                        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> {
                            IconButton(onClick = onRetry) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = "إعادة المحاولة",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = onRemove) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف")
                            }
                        }
                    }
                }
            }

            if (loginPlatform != null) {
                TextButton(onClick = { onOpenLogin(loginPlatform) }) {
                    Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("سجّل الدخول إلى ${loginPlatform.displayNameAr}")
                }
            } else if (task.status == DownloadStatus.COMPLETED && task.mode != MediaMode.IMAGES) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onOpenStudio) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("قص / نغمة")
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    item: HistoryItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSendViaSender: () -> Unit,
    onConvert: () -> Unit,
    onCopyLink: () -> Unit,
    onRedownload: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!item.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = when (item.mode) {
                                MediaMode.VIDEO -> Icons.Rounded.Videocam
                                MediaMode.AUDIO -> Icons.Rounded.GraphicEq
                                MediaMode.IMAGES -> Icons.Rounded.Image
                            },
                            contentDescription = null,
                            tint = item.platform.color
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlatformBadge(platform = item.platform, compact = true)
                        Text(
                            text = "${item.qualityBadge} • ${FormatUtils.formatBytes(item.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = FormatUtils.formatDateTime(item.completedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onOpen) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = "فتح",
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onSendViaSender) {
                    Icon(
                        Icons.Rounded.Send,
                        contentDescription = "إرسال عبر Abu Haiba Sender",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onConvert) {
                    Icon(
                        Icons.Rounded.Transform,
                        contentDescription = "تحويل الصيغة",
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onShare) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = "مشاركة",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onCopyLink) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "نسخ الرابط",
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(onClick = onRedownload) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "إعادة تنزيل",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "حذف من السجل",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
