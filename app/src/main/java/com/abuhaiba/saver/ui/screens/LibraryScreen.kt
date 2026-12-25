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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.abuhaiba.saver.data.AudioPlaylist
import com.abuhaiba.saver.data.ConverterMode
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.LibraryMediaItem
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.ui.components.EmptyStateCard
import java.io.File

private enum class LibraryFilter(val labelAr: String) {
    ALL("الكل"),
    VIDEO("فيديو"),
    AUDIO("صوتيات"),
    IMAGES("صور"),
    PLAYLISTS("قوائم الصوت")
}

@Composable
fun LibraryScreen(
    items: List<LibraryMediaItem>,
    playlists: List<AudioPlaylist>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onPlayAudio: (String, List<String>) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onAddTrackToPlaylist: (String, String) -> Unit,
    onSendToConverter: (String, ConverterMode) -> Unit,
    onMoveToVault: (String) -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var trackToAdd by remember { mutableStateOf<String?>(null) }

    val audioPaths = remember(items) { items.filter { it.mode == MediaMode.AUDIO }.map { it.path } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Column {
                    Text("المكتبة والمشغل", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${items.size} ملف محفوظ داخل التطبيق",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row {
                if (filter == LibraryFilter.PLAYLISTS) {
                    IconButton(onClick = { showCreatePlaylist = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = "قائمة جديدة", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LibraryFilter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(f.labelAr) }
                )
            }
        }

        if (filter == LibraryFilter.PLAYLISTS) {
            if (playlists.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "لا توجد قوائم تشغيل صوتية بعد",
                    subtitle = "أنشئ قائمة جديدة وأضف إليها الصوتيات المحمّلة لتشغيلها بالتتابع داخل المشغل المدمج.",
                    action = {
                        Button(onClick = { showCreatePlaylist = true }, shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إنشاء قائمة تشغيل")
                        }
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(playlists, key = { it.id }) { pl ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${pl.trackPaths.size} مقطع صوتي",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (pl.trackPaths.isNotEmpty()) {
                                    IconButton(onClick = { onPlayAudio(pl.trackPaths.first(), pl.trackPaths) }) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "تشغيل", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val filtered = remember(items, filter) {
                items.filter { item ->
                    when (filter) {
                        LibraryFilter.ALL -> true
                        LibraryFilter.VIDEO -> item.mode == MediaMode.VIDEO
                        LibraryFilter.AUDIO -> item.mode == MediaMode.AUDIO
                        LibraryFilter.IMAGES -> item.mode == MediaMode.IMAGES
                        LibraryFilter.PLAYLISTS -> false
                    }
                }
            }
            if (filtered.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "المكتبة فارغة في هذا القسم",
                    subtitle = "أي فيديو أو صوت أو صورة يتم تنزيلها أو تحويلها أو حفظها من حالات واتساب ستظهر هنا تلقائياً."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(filtered, key = { it.path }) { item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (item.mode == MediaMode.AUDIO) {
                                        onPlayAudio(item.path, audioPaths)
                                    } else {
                                        MediaSaverUtils.openFile(context, item.path)
                                    }
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.mode == MediaMode.AUDIO) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    } else {
                                        AsyncImage(
                                            model = File(item.path),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        item.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${item.folderLabel} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (item.mode == MediaMode.AUDIO) {
                                    IconButton(onClick = { trackToAdd = item.path }) {
                                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "إضافة لقائمة", modifier = Modifier.size(20.dp))
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val cm = when (item.mode) {
                                            MediaMode.VIDEO -> ConverterMode.VIDEO
                                            MediaMode.AUDIO -> ConverterMode.AUDIO
                                            MediaMode.IMAGES -> ConverterMode.IMAGE
                                        }
                                        onSendToConverter(item.path, cm)
                                    }
                                ) {
                                    Icon(Icons.Rounded.Transform, contentDescription = "تحويل الصيغة", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { onMoveToVault(item.path) }) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "نقل للخزنة", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { MediaSaverUtils.shareFile(context, item.path) }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "مشاركة", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = { showCreatePlaylist = false },
            title = { Text("إنشاء قائمة تشغيل صوتية") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("اسم القائمة") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreatePlaylist(newPlaylistName)
                        newPlaylistName = ""
                        showCreatePlaylist = false
                    }
                ) { Text("إنشاء") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylist = false }) { Text("إلغاء") }
            }
        )
    }

    trackToAdd?.let { path ->
        AlertDialog(
            onDismissRequest = { trackToAdd = null },
            title = { Text("إضافة المقطع إلى قائمة") },
            text = {
                if (playlists.isEmpty()) {
                    Text("لا توجد قوائم تشغيل بعد، أنشئ قائمة من تبويب \"قوائم الصوت\".")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        playlists.forEach { pl ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddTrackToPlaylist(pl.id, path)
                                        trackToAdd = null
                                    },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(pl.name, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackToAdd = null }) { Text("إغلاق") }
            }
        )
    }
}
