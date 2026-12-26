package com.abuhaiba.saver.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioOutputFormat
import com.abuhaiba.saver.data.ConverterMode
import com.abuhaiba.saver.data.ImageOutputFormat
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Switch
import com.abuhaiba.saver.data.VideoCompressPreset
import com.abuhaiba.saver.data.VideoOutputFormat
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.ui.theme.EmeraldPrimary
import com.abuhaiba.saver.viewmodel.ConverterUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConverterScreen(
    state: ConverterUiState,
    onBack: () -> Unit,
    onModeChanged: (ConverterMode) -> Unit,
    onFilePicked: (Uri) -> Unit,
    onVideoFormatChanged: (VideoOutputFormat) -> Unit,
    onVideoScaleChanged: (Int) -> Unit,
    onVideoCompressPresetChanged: (VideoCompressPreset) -> Unit,
    onMuteAudioChanged: (Boolean) -> Unit,
    onAudioFormatChanged: (AudioOutputFormat) -> Unit,
    onAudioBitrateChanged: (AudioBitrate) -> Unit,
    onImageFormatChanged: (ImageOutputFormat) -> Unit,
    onImageQualityChanged: (Int) -> Unit,
    onImageMaxWidthChanged: (Int) -> Unit,
    onTrimStartChanged: (String) -> Unit,
    onTrimEndChanged: (String) -> Unit,
    onConvertClick: () -> Unit,
    onCancelConvert: () -> Unit,
    onMoveToVault: (String) -> Unit
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onFilePicked(uri)
    }

    val mimeTypes = when (state.mode) {
        ConverterMode.VIDEO -> arrayOf("video/*")
        ConverterMode.AUDIO -> arrayOf("audio/*", "video/*") // Allows extracting audio directly from video!
        ConverterMode.IMAGE -> arrayOf("image/*")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Column {
                    Text("محوّل الصيغ الشامل", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "تحويل فيديو، صوت، GIF وصور محلياً بدون إنترنت",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Mode Tabs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ConverterMode.entries.forEach { mode ->
                    val selected = mode == state.mode
                    val icon = when (mode) {
                        ConverterMode.VIDEO -> Icons.Rounded.Videocam
                        ConverterMode.AUDIO -> Icons.Rounded.GraphicEq
                        ConverterMode.IMAGE -> Icons.Rounded.Image
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onModeChanged(mode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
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

        // File Picker Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (state.mode == ConverterMode.AUDIO) {
                            "اختر ملف صوت أو فيديو لاستخراج الصوت"
                        } else {
                            "اختر الملف المراد تحويله"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (state.inputDisplayName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.inputDisplayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { picker.launch(mimeTypes) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (state.inputDisplayName.isBlank()) "اختيار ملف من الجهاز" else "تغيير الملف")
                    }
                }
            }
        }

        // Format Options
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (state.mode) {
                        ConverterMode.VIDEO -> {
                            Text("الصيغة المطلوبة", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VideoOutputFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = fmt == state.videoOutputFormat,
                                        onClick = { onVideoFormatChanged(fmt) },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }
                            Text("الدقة (Resize)", style = MaterialTheme.typography.labelLarge)
                            val scales = listOf(0 to "الأصل", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                scales.forEach { (h, label) ->
                                    FilterChip(
                                        selected = state.videoScaleHeight == h,
                                        onClick = { onVideoScaleChanged(h) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            if (state.videoOutputFormat != VideoOutputFormat.GIF) {
                                Text("حجم وضغط الفيديو", style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VideoCompressPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = state.videoCompressPreset == preset,
                                            onClick = { onVideoCompressPresetChanged(preset) },
                                            label = { Text(preset.labelAr) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("إزالة الصوت (Mute)", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = state.muteVideoAudio,
                                        onCheckedChange = onMuteAudioChanged
                                    )
                                }
                            }
                        }

                        ConverterMode.AUDIO -> {
                            Text("صيغة الصوت المطلوبة", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AudioOutputFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = fmt == state.audioOutputFormat,
                                        onClick = { onAudioFormatChanged(fmt) },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }
                            Text("الجودة (Bitrate)", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AudioBitrate.entries.forEach { br ->
                                    FilterChip(
                                        selected = state.audioBitrate == br,
                                        onClick = { onAudioBitrateChanged(br) },
                                        label = { Text(br.labelAr) }
                                    )
                                }
                            }
                        }

                        ConverterMode.IMAGE -> {
                            Text("صيغة الصورة المطلوبة", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ImageOutputFormat.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = fmt == state.imageOutputFormat,
                                        onClick = { onImageFormatChanged(fmt) },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }
                            Text(
                                "جودة الضغط: ${state.imageQuality}%",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Slider(
                                value = state.imageQuality.toFloat(),
                                onValueChange = { onImageQualityChanged(it.toInt()) },
                                valueRange = 20f..100f
                            )
                            Text("أقصى عرض للصورة", style = MaterialTheme.typography.labelLarge)
                            val widths = listOf(0 to "الأصل", 1920 to "1920px", 1280 to "1280px", 800 to "800px")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                widths.forEach { (w, label) ->
                                    FilterChip(
                                        selected = state.imageMaxWidth == w,
                                        onClick = { onImageMaxWidthChanged(w) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }

                    // Trim for Video/Audio
                    if (state.mode != ConverterMode.IMAGE) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("قص اختياري (من - إلى)", style = MaterialTheme.typography.labelLarge)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = state.trimStart,
                                onValueChange = onTrimStartChanged,
                                label = { Text("من (00:10)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = state.trimEnd,
                                onValueChange = onTrimEndChanged,
                                label = { Text("إلى (01:30)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // Convert Button
        item {
            Button(
                onClick = onConvertClick,
                enabled = !state.isConverting && !state.inputFilePath.isNullOrBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimary,
                    contentColor = Color(0xFF022C22)
                )
            ) {
                if (state.isConverting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF022C22)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("جاري التحويل...")
                } else {
                    Icon(Icons.Rounded.Transform, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("بدء التحويل الآن", fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Progress / Result Card
        if (state.isConverting || state.outputFilePath != null || state.errorMessage != null) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        when {
                            state.errorMessage != null -> MaterialTheme.colorScheme.error
                            state.outputFilePath != null -> EmeraldPrimary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.isConverting) {
                            LinearProgressIndicator(
                                progress = { (state.progress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(state.statusText, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(
                                onClick = onCancelConvert,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("إلغاء التحويل", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        state.errorMessage?.let { err ->
                            Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        state.outputFilePath?.let { outPath ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                                Text(state.statusText, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { MediaSaverUtils.openFile(context, outPath) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("فتح")
                                }
                                OutlinedButton(
                                    onClick = { MediaSaverUtils.shareViaAbuHaibaSender(context, outPath) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sender")
                                }
                                OutlinedButton(
                                    onClick = { MediaSaverUtils.shareFile(context, outPath) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(17.dp))
                                }
                                OutlinedButton(
                                    onClick = { onMoveToVault(outPath) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
