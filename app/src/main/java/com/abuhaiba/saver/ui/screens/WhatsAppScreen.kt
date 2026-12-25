package com.abuhaiba.saver.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.abuhaiba.saver.data.AppSettings
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.WhatsAppStatusItem
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.ui.components.EmptyStateCard
import com.abuhaiba.saver.viewmodel.WhatsAppFilter
import com.abuhaiba.saver.viewmodel.WhatsAppUiState
import com.abuhaiba.saver.whatsapp.WhatsAppStatusManager

@Composable
fun WhatsAppScreen(
    state: WhatsAppUiState,
    settings: AppSettings,
    onFolderGranted: (Uri, Boolean) -> Unit,
    onFilterChanged: (WhatsAppFilter) -> Unit,
    onRefresh: () -> Unit,
    onSaveStatus: (WhatsAppStatusItem) -> Unit,
    onSaveAll: () -> Unit
) {
    val context = LocalContext.current
    var previewItem by remember { mutableStateOf<WhatsAppStatusItem?>(null) }

    val waLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.data?.let { uri -> onFolderGranted(uri, false) }
    }
    val wabLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        result.data?.data?.let { uri -> onFolderGranted(uri, true) }
    }

    val filtered = remember(state.statuses, state.filter) {
        state.statuses.filter {
            when (state.filter) {
                WhatsAppFilter.ALL -> true
                WhatsAppFilter.IMAGES -> !it.isVideo
                WhatsAppFilter.VIDEOS -> it.isVideo
            }
        }
    }

    val hasAnyFolder = !settings.whatsappTreeUri.isNullOrBlank() ||
        !settings.whatsappBusinessTreeUri.isNullOrBlank() ||
        state.statuses.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "حالات واتساب",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "WhatsApp & Business Status Saver",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "تحديث الحالات",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Connection Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { waLauncher.launch(WhatsAppStatusManager.buildPermissionIntent(false)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (!settings.whatsappTreeUri.isNullOrBlank()) Color(0xFF25D366)
                    else MaterialTheme.colorScheme.outline
                )
            ) {
                Icon(
                    imageVector = if (!settings.whatsappTreeUri.isNullOrBlank()) {
                        Icons.Rounded.CheckCircle
                    } else Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = Color(0xFF25D366),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (!settings.whatsappTreeUri.isNullOrBlank()) "واتساب متصل" else "ربط واتساب",
                    maxLines = 1
                )
            }
            OutlinedButton(
                onClick = { wabLauncher.launch(WhatsAppStatusManager.buildPermissionIntent(true)) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    1.dp,
                    if (!settings.whatsappBusinessTreeUri.isNullOrBlank()) Color(0xFF25D366)
                    else MaterialTheme.colorScheme.outline
                )
            ) {
                Icon(
                    imageVector = if (!settings.whatsappBusinessTreeUri.isNullOrBlank()) {
                        Icons.Rounded.CheckCircle
                    } else Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = Color(0xFF25D366),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (!settings.whatsappBusinessTreeUri.isNullOrBlank()) "الأعمال متصل" else "واتساب للأعمال",
                    maxLines = 1
                )
            }
        }

        if (!hasAnyFolder && !state.isLoading) {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.Chat,
                title = "اختر مجلد حالات واتساب للبدء",
                subtitle = "بسبب حماية أندرويد الحديثة، اضغط على \"ربط واتساب\" ثم اضغط \"استخدام هذا المجلد\" لمنح إذن القراءة لمرة واحدة فقط. سيتم عرض كل الصور والفيديوهات التي شاهدتها على واتساب.",
                action = {
                    Button(
                        onClick = {
                            waLauncher.launch(WhatsAppStatusManager.buildPermissionIntent(false))
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF25D366),
                            contentColor = Color(0xFF022C22)
                        )
                    ) {
                        Icon(imageVector = Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("منح إذن مجلد الحالات", fontWeight = FontWeight.Bold)
                    }
                }
            )
            return@Column
        }

        // Filter & Save All Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WhatsAppFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.filter == filter,
                        onClick = { onFilterChanged(filter) },
                        label = { Text(filter.labelAr) }
                    )
                }
            }
            if (filtered.isNotEmpty()) {
                Button(
                    onClick = onSaveAll,
                    enabled = !state.savingAll,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (state.savingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("حفظ الكل (${filtered.size})")
                }
            }
        }

        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (filtered.isEmpty()) {
            EmptyStateCard(
                icon = Icons.AutoMirrored.Rounded.Chat,
                title = "لا توجد حالات حالياً",
                subtitle = "شاهد بعض الحالات على واتساب أولاً ثم اضغط زر التحديث لتظهر هنا جاهزة للحفظ.",
                action = {
                    OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(12.dp)) {
                        Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تحديث الآن")
                    }
                }
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    val isSaved = item.id in state.savedIds
                    StatusGridCard(
                        item = item,
                        isSaved = isSaved,
                        onPreview = { previewItem = item },
                        onSave = { onSaveStatus(item) },
                        onShare = { MediaSaverUtils.shareUri(context, item.uriString, item.isVideo) }
                    )
                }
            }
        }
    }

    previewItem?.let { item ->
        StatusPreviewDialog(
            item = item,
            isSaved = item.id in state.savedIds,
            onDismiss = { previewItem = null },
            onSave = { onSaveStatus(item) },
            onShare = { MediaSaverUtils.shareUri(context, item.uriString, item.isVideo) }
        )
    }
}

@Composable
private fun StatusGridCard(
    item: WhatsAppStatusItem,
    isSaved: Boolean,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.8f)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onPreview() },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = Uri.parse(item.uriString),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            if (item.isVideo) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "فيديو",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            if (item.isBusiness) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF065F46).copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "أعمال",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = FormatUtils.formatBytes(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "مشاركة",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onSave,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isSaved) Color(0xFF10B981) else Color(0xFF25D366))
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            contentDescription = "حفظ",
                            tint = Color(0xFF022C22),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPreviewDialog(
    item: WhatsAppStatusItem,
    isSaved: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (item.isVideo) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(Uri.parse(item.uriString))
                            setOnPreparedListener { it.isLooping = true; start() }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                )
            } else {
                AsyncImage(
                    model = Uri.parse(item.uriString),
                    contentDescription = item.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "إغلاق",
                    tint = Color.White
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF25D366),
                        contentColor = Color(0xFF022C22)
                    )
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSaved) "محفوظ بالمعرض" else "حفظ في المعرض", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.weight(0.6f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مشاركة", color = Color.White)
                }
            }
        }
    }
}
