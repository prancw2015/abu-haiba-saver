package com.abuhaiba.saver.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.Send
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioOutputFormat
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.VideoOutputFormat
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.studio.RingtoneStudioEngine
import com.abuhaiba.saver.studio.StudioMediaInfo
import com.abuhaiba.saver.studio.StudioMode
import com.abuhaiba.saver.studio.ToneType
import com.abuhaiba.saver.ui.theme.EmeraldPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableStateOf(StudioMode.RINGTONE) }
    var mediaInfo by remember { mutableStateOf<StudioMediaInfo?>(null) }
    var waveformBars by remember { mutableStateOf<List<Float>>(emptyList()) }
    var isLoadingFile by remember { mutableStateOf(false) }

    // Trim range in milliseconds
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(30_000L) }

    // Audio / Ringtone options
    var audioFormat by remember { mutableStateOf(AudioOutputFormat.MP3) }
    var audioBitrate by remember { mutableStateOf(AudioBitrate.B192) }
    var fadeIn by remember { mutableStateOf(true) }
    var fadeOut by remember { mutableStateOf(true) }
    var volumeFactor by remember { mutableFloatStateOf(1.0f) }

    // Video options
    var videoFormat by remember { mutableStateOf(VideoOutputFormat.MP4) }
    var videoScaleHeight by remember { mutableIntStateOf(0) } // 0 = original
    var fastCopy by remember { mutableStateOf(true) }

    // Output state
    var customName by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var progressPct by remember { mutableFloatStateOf(0f) }
    var progressLabel by remember { mutableStateOf("") }
    var outputFile by remember { mutableStateOf<File?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Built-in audio preview player (plays only the selected range!)
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var previewPositionMs by remember { mutableLongStateOf(0L) }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        isPreviewPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    LaunchedEffect(isPreviewPlaying, startMs, endMs) {
        while (isPreviewPlaying && previewPlayer != null) {
            val pos = runCatching { previewPlayer?.currentPosition?.toLong() ?: startMs }.getOrDefault(startMs)
            previewPositionMs = pos
            if (pos >= endMs) {
                runCatching {
                    previewPlayer?.seekTo(startMs.toInt())
                }
            }
            delay(120)
        }
    }

    fun startPreview() {
        val info = mediaInfo ?: return
        stopPreview()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(info.file.absolutePath)
                prepare()
                seekTo(startMs.toInt())
                setVolume(volumeFactor.coerceAtMost(1f), volumeFactor.coerceAtMost(1f))
                setOnCompletionListener { isPreviewPlaying = false }
                start()
            }
            previewPlayer = mp
            isPreviewPlaying = true
            previewPositionMs = startMs
        }.onFailure {
            Toast.makeText(context, "تعذر تشغيل المعاينة لهذا الملف", Toast.LENGTH_SHORT).show()
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            stopPreview()
            isLoadingFile = true
            outputFile = null
            errorMessage = null
            waveformBars = emptyList()
            scope.launch {
                val fallback = if (mode == StudioMode.VIDEO_TRIM) "mp4" else "mp3"
                RingtoneStudioEngine.copyAndProbeUri(context, uri, fallback)
                    .onSuccess { info ->
                        mediaInfo = info
                        startMs = 0L
                        endMs = if (mode == StudioMode.RINGTONE) {
                            minOf(info.durationMs, 30_000L)
                        } else {
                            info.durationMs
                        }
                        customName = info.displayName.substringBeforeLast('.')
                        waveformBars = RingtoneStudioEngine.extractWaveformAmplitudes(info.file, 52)
                    }
                    .onFailure { err ->
                        errorMessage = err.localizedMessage ?: "تعذر قراءة الملف المختار"
                    }
                isLoadingFile = false
            }
        }
    }

    val mimeTypes = if (mode == StudioMode.VIDEO_TRIM) {
        arrayOf("video/*")
    } else {
        arrayOf("audio/*", "video/*")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    stopPreview()
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Column {
                    Text("استوديو النغمات والقص", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "صنع نغمات رنين، قص الفيديو والصوت، والحفظ بصيغ متعددة",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Mode switcher
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StudioMode.entries.forEach { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = {
                            if (mode != m) {
                                stopPreview()
                                mode = m
                                outputFile = null
                                errorMessage = null
                                val cur = mediaInfo
                                if (m == StudioMode.VIDEO_TRIM && cur != null && !cur.hasVideo) {
                                    mediaInfo = null
                                } else if (cur != null && m == StudioMode.RINGTONE) {
                                    startMs = 0L
                                    endMs = minOf(cur.durationMs, 30_000L)
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                when (m) {
                                    StudioMode.RINGTONE -> Icons.Rounded.NotificationsActive
                                    StudioMode.VIDEO_TRIM -> Icons.Rounded.Movie
                                    StudioMode.AUDIO_TRIM -> Icons.Rounded.MusicNote
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(m.labelAr) }
                    )
                }
            }
        }

        // File selector card
        item {
            StudioCard {
                Button(
                    onClick = { filePicker.launch(mimeTypes) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    enabled = !isLoadingFile && !isProcessing
                ) {
                    if (isLoadingFile) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("جاري قراءة الملف...")
                    } else {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (mode == StudioMode.VIDEO_TRIM) "اختيار فيديو من الجهاز"
                            else "اختيار صوت أو فيديو (لاستخراج الصوت)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val info = mediaInfo
                if (info != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (info.thumbnail != null) {
                            Image(
                                bitmap = info.thumbnail.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(EmeraldPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = EmeraldPrimary, modifier = Modifier.size(28.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = info.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val meta = buildString {
                                append("المدة: ${RingtoneStudioEngine.formatDisplayTime(info.durationMs)}")
                                append(" • ${FormatUtils.formatBytes(info.sizeBytes)}")
                                if (info.hasVideo && info.width > 0) {
                                    append(" • ${info.width}×${info.height}")
                                }
                            }
                            Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Interactive trimmer card (shown once a file is loaded)
        val info = mediaInfo
        if (info != null) {
            item {
                val maxDurF = info.durationMs.toFloat().coerceAtLeast(1000f)
                val safeStart = startMs.coerceIn(0L, (info.durationMs - 500L).coerceAtLeast(0L))
                val safeEnd = endMs.coerceIn(safeStart + 500L, info.durationMs)
                val selectedLen = (safeEnd - safeStart).coerceAtLeast(500L)

                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("تحديد المقطع والقص", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = EmeraldPrimary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "المدة: ${RingtoneStudioEngine.formatDisplayTime(selectedLen)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (waveformBars.isNotEmpty()) {
                        val activeColor = EmeraldPrimary
                        val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                        val startFrac = (safeStart.toFloat() / maxDurF).coerceIn(0f, 1f)
                        val endFrac = (safeEnd.toFloat() / maxDurF).coerceIn(startFrac, 1f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = 4.dp)
                        ) {
                            val count = waveformBars.size
                            val gap = 3.dp.toPx()
                            val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
                            val midY = size.height / 2f
                            waveformBars.forEachIndexed { idx, amp ->
                                val frac = idx.toFloat() / count.toFloat()
                                val barH = (amp * size.height * 0.88f).coerceAtLeast(6f)
                                val x = idx * (barW + gap)
                                val color = if (frac in startFrac..endFrac) activeColor else inactiveColor
                                drawRoundRect(
                                    color = color,
                                    topLeft = Offset(x, midY - barH / 2f),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                )
                            }
                        }
                    }

                    RangeSlider(
                        value = safeStart.toFloat()..safeEnd.toFloat(),
                        onValueChange = { range ->
                            val s = range.start.toLong().coerceIn(0L, (info.durationMs - 500L).coerceAtLeast(0L))
                            val e = range.endInclusive.toLong().coerceIn(s + 500L, info.durationMs)
                            startMs = s
                            endMs = e
                        },
                        valueRange = 0f..maxDurF
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("البداية: ${RingtoneStudioEngine.formatDisplayTime(safeStart)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("النهاية: ${RingtoneStudioEngine.formatDisplayTime(safeEnd)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Fine tune ±1s buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { startMs = (startMs - 1000L).coerceAtLeast(0L) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) { Text("بداية -1ث", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { startMs = (startMs + 1000L).coerceAtMost((endMs - 500L).coerceAtLeast(0L)) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) { Text("بداية +1ث", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { endMs = (endMs - 1000L).coerceAtLeast(startMs + 500L) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) { Text("نهاية -1ث", style = MaterialTheme.typography.labelSmall) }
                        OutlinedButton(
                            onClick = { endMs = (endMs + 1000L).coerceAtMost(info.durationMs) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) { Text("نهاية +1ث", style = MaterialTheme.typography.labelSmall) }
                    }

                    // Quick duration presets
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15_000L to "15 ث", 30_000L to "30 ث", 45_000L to "45 ث", 60_000L to "دقيقة").forEach { (len, label) ->
                            if (info.durationMs > len) {
                                FilterChip(
                                    selected = kotlin.math.abs(selectedLen - len) < 1000L,
                                    onClick = {
                                        endMs = (startMs + len).coerceAtMost(info.durationMs)
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        FilterChip(
                            selected = safeStart == 0L && safeEnd == info.durationMs,
                            onClick = {
                                startMs = 0L
                                endMs = info.durationMs
                            },
                            label = { Text("كامل المقطع") }
                        )
                    }

                    // Live preview button (plays trimmed range only)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { if (isPreviewPlaying) stopPreview() else startPreview() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            if (isPreviewPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (isPreviewPlaying) "إيقاف المعاينة (${RingtoneStudioEngine.formatDisplayTime(previewPositionMs)})"
                            else "معاينة المقطع المحدد قبل الحفظ"
                        )
                    }
                }
            }

            // Audio effects (for Ringtone & Audio Trim)
            if (mode != StudioMode.VIDEO_TRIM) {
                item {
                    StudioCard {
                        Text("مؤثرات الصوت للنغمة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تدرج دخول ناعم (Fade In)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = fadeIn, onCheckedChange = { fadeIn = it })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("تدرج خروج ناعم (Fade Out)", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = fadeOut, onCheckedChange = { fadeOut = it })
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "مستوى الصوت: ${(volumeFactor * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = volumeFactor,
                            onValueChange = { volumeFactor = it },
                            valueRange = 0.5f..2.0f
                        )
                    }
                }
            }

            // Output format & quality card
            item {
                StudioCard {
                    Text("صيغة الحفظ والجودة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))

                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("اسم الملف الناتج") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    if (mode == StudioMode.VIDEO_TRIM) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VideoOutputFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = videoFormat == fmt,
                                    onClick = { videoFormat = fmt },
                                    label = { Text(fmt.label) }
                                )
                            }
                        }
                        if (videoFormat == VideoOutputFormat.MP4 || videoFormat == VideoOutputFormat.MKV || videoFormat == VideoOutputFormat.MOV) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("قص سريع فائق (بدون إعادة ترميز)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text("يحافظ على الجودة الأصلية ويُنجز في ثوانٍ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = fastCopy, onCheckedChange = {
                                    fastCopy = it
                                    if (it) videoScaleHeight = 0
                                })
                            }
                        }
                        if (!fastCopy || videoFormat == VideoOutputFormat.GIF || videoFormat == VideoOutputFormat.WEBM || videoFormat == VideoOutputFormat.AVI) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("الدقة:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0 to "الأصلية", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p").forEach { (h, label) ->
                                    FilterChip(
                                        selected = videoScaleHeight == h,
                                        onClick = {
                                            videoScaleHeight = h
                                            if (h > 0) fastCopy = false
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioOutputFormat.entries.forEach { fmt ->
                                FilterChip(
                                    selected = audioFormat == fmt,
                                    onClick = { audioFormat = fmt },
                                    label = { Text(fmt.label) }
                                )
                            }
                        }
                        if (audioFormat != AudioOutputFormat.WAV && audioFormat != AudioOutputFormat.FLAC && audioFormat != AudioOutputFormat.OGG) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("جودة الصوت:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AudioBitrate.entries.forEach { br ->
                                    FilterChip(
                                        selected = audioBitrate == br,
                                        onClick = { audioBitrate = br },
                                        label = { Text("${br.kbps}k") }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            stopPreview()
                            isProcessing = true
                            outputFile = null
                            errorMessage = null
                            progressPct = 0f
                            progressLabel = "جاري تجهيز المعالجة..."
                            scope.launch {
                                val res = if (mode == StudioMode.VIDEO_TRIM) {
                                    RingtoneStudioEngine.trimVideo(
                                        context = context,
                                        inputFile = info.file,
                                        customName = customName,
                                        outputFormat = videoFormat,
                                        scaleHeight = videoScaleHeight,
                                        fastCopy = fastCopy,
                                        startMs = startMs,
                                        endMs = endMs
                                    ) { pct, lbl ->
                                        progressPct = pct
                                        progressLabel = lbl
                                    }
                                } else {
                                    RingtoneStudioEngine.exportAudioOrRingtone(
                                        context = context,
                                        inputFile = info.file,
                                        customName = customName,
                                        isRingtone = mode == StudioMode.RINGTONE,
                                        outputFormat = audioFormat,
                                        bitrate = audioBitrate,
                                        startMs = startMs,
                                        endMs = endMs,
                                        fadeIn = fadeIn,
                                        fadeOut = fadeOut,
                                        volumeFactor = volumeFactor
                                    ) { pct, lbl ->
                                        progressPct = pct
                                        progressLabel = lbl
                                    }
                                }
                                res.onSuccess { file ->
                                    outputFile = file
                                    Toast.makeText(context, "تم الحفظ بنجاح ✓", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    errorMessage = err.localizedMessage ?: "فشلت المعالجة"
                                }
                                isProcessing = false
                            }
                        },
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            when (mode) {
                                StudioMode.RINGTONE -> "إنشاء وحفظ نغمة الرنين (${audioFormat.label})"
                                StudioMode.VIDEO_TRIM -> "قص وحفظ الفيديو (${videoFormat.label})"
                                StudioMode.AUDIO_TRIM -> "قص وحفظ الصوت (${audioFormat.label})"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Progress card
        if (isProcessing) {
            item {
                StudioCard {
                    Text(progressLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (progressPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = EmeraldPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { RingtoneStudioEngine.cancelCurrent() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إلغاء العملية", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Error card
        if (errorMessage != null) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Result card with 1-tap Set as Ringtone / Notification / Alarm!
        val out = outputFile
        if (out != null) {
            item {
                StudioCard(borderColor = EmeraldPrimary) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("تم الحفظ بنجاح!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            Text(
                                "${out.name} • ${FormatUtils.formatBytes(out.length())}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                out.parentFile?.absolutePath.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { MediaSaverUtils.openFile(context, out.absolutePath) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("فتح / تشغيل") }
                        OutlinedButton(
                            onClick = { MediaSaverUtils.shareViaAbuHaibaSender(context, out.absolutePath) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sender")
                        }
                        OutlinedButton(
                            onClick = { MediaSaverUtils.shareFile(context, out.absolutePath) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }

                    if (mode != StudioMode.VIDEO_TRIM) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("تعيين مباشرةً على الهاتف:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                Triple(ToneType.RINGTONE, "نغمة رنين", Icons.Rounded.RingVolume),
                                Triple(ToneType.NOTIFICATION, "إشعار", Icons.Rounded.NotificationsActive),
                                Triple(ToneType.ALARM, "منبّه", Icons.Rounded.Alarm)
                            ).forEach { (toneType, label, icon) ->
                                OutlinedButton(
                                    onClick = {
                                        RingtoneStudioEngine.applyAsSystemTone(context, out, toneType)
                                            .onSuccess { applied ->
                                                if (applied) {
                                                    Toast.makeText(context, "تم التعيين كـ ${toneType.labelAr} ✓", Toast.LENGTH_LONG).show()
                                                } else {
                                                    Toast.makeText(context, "اسمح بـ «تعديل إعدادات النظام» ثم اضغط تعيين مرة أخرى", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(context, err.localizedMessage ?: "تعذر تعيين النغمة", Toast.LENGTH_LONG).show()
                                            }
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(label, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioCard(
    borderColor: Color? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor ?: MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}
