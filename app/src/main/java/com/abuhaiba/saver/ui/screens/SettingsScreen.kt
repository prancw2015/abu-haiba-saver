package com.abuhaiba.saver.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abuhaiba.saver.BuildConfig
import com.abuhaiba.saver.data.AppSettings
import com.abuhaiba.saver.data.AudioBitrate
import com.abuhaiba.saver.data.AudioFormat
import com.abuhaiba.saver.data.ThemeMode
import com.abuhaiba.saver.data.VideoQualityPreset
import com.abuhaiba.saver.engine.EngineState
import com.abuhaiba.saver.ui.components.BrandLogoMark
import com.abuhaiba.saver.ui.components.EngineStatusPill
import com.abuhaiba.saver.updater.AppUpdateInfo
import com.abuhaiba.saver.updater.UpdateCheckState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.abuhaiba.saver.ui.theme.EmeraldPrimary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    engineState: EngineState,
    isUpdatingEngine: Boolean,
    updateState: UpdateCheckState,
    onCheckAppUpdate: () -> Unit,
    onStartAppUpdate: (AppUpdateInfo) -> Unit,
    onInstallReadyUpdate: (java.io.File) -> Unit,
    onCancelAppUpdate: () -> Unit,
    onThemeChanged: (ThemeMode) -> Unit,
    onDefaultVideoQualityChanged: (VideoQualityPreset) -> Unit,
    onDefaultAudioFormatChanged: (AudioFormat) -> Unit,
    onDefaultAudioBitrateChanged: (AudioBitrate) -> Unit,
    onUpdateSetting: ((AppSettings) -> AppSettings) -> Unit,
    onUpdateEngine: (Boolean) -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "الإعدادات",
                style = MaterialTheme.typography.headlineMedium
            )
        }

        // In-App Online Updater Card (GitHub Releases)
        item {
            SettingsSectionCard(title = "تحديث التطبيق أونلاين") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "الإصدار الحالي: ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = when (updateState) {
                            UpdateCheckState.Idle -> "فحص تلقائي وإشعارات كل 12 ساعة من GitHub"
                            UpdateCheckState.Checking -> "جاري التحقق من وجود تحديث جديد..."
                            UpdateCheckState.UpToDate -> "لديك أحدث إصدار متاح"
                            is UpdateCheckState.Available -> "يتوفر الإصدار ${updateState.info.versionName} الآن!"
                            is UpdateCheckState.ReadyToInstall -> "تم تنزيل الإصدار ${updateState.info.versionName} والتحقق منه — جاهز للتثبيت"
                            is UpdateCheckState.Downloading -> updateState.detail
                            is UpdateCheckState.Error -> updateState.message
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = when (updateState) {
                                is UpdateCheckState.Available,
                                is UpdateCheckState.ReadyToInstall,
                                UpdateCheckState.UpToDate -> EmeraldPrimary
                                is UpdateCheckState.Error -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                when (updateState) {
                    is UpdateCheckState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { (updateState.progress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = EmeraldPrimary
                        )
                        OutlinedButton(
                            onClick = onCancelAppUpdate,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("إلغاء تنزيل التحديث")
                        }
                    }
                    is UpdateCheckState.ReadyToInstall -> {
                        Button(
                            onClick = { onInstallReadyUpdate(updateState.apkFile) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تثبيت الآن (${updateState.info.versionName})")
                        }
                    }
                    is UpdateCheckState.Available -> {
                        if (updateState.info.releaseNotes.isNotBlank()) {
                            Text(
                                text = updateState.info.releaseNotes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { onStartAppUpdate(updateState.info) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تحديث الآن (${updateState.info.versionName})")
                        }
                    }
                    else -> {
                        Button(
                            onClick = onCheckAppUpdate,
                            enabled = updateState !is UpdateCheckState.Checking,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (updateState is UpdateCheckState.Checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جاري الفحص...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdateAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("التحقق من وجود تحديثات")
                            }
                        }
                    }
                }
                Text(
                    text = "إشعارات التحديثات التلقائية مفعّلة كل 12 ساعة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Theme
        item {
            SettingsSectionCard(title = "المظهر") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeChanged(mode) },
                            label = { Text(mode.labelAr) }
                        )
                    }
                }
                if (settings.themeMode == ThemeMode.SCHEDULED) {
                    Text(
                        text = "يتحوّل تلقائياً إلى الفاتح من 06:00 صباحاً وإلى الداكن من 06:00 مساءً.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Default Quality
        item {
            SettingsSectionCard(title = "الجودة الافتراضية") {
                Text(
                    text = "جودة الفيديو الافتراضية",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    VideoQualityPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.defaultVideoQuality == preset,
                            onClick = { onDefaultVideoQualityChanged(preset) },
                            label = { Text(preset.badge) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "صيغة وجودة الصوت الافتراضية",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AudioFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = settings.defaultAudioFormat == fmt,
                            onClick = { onDefaultAudioFormatChanged(fmt) },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AudioBitrate.entries.forEach { bitrate ->
                        FilterChip(
                            selected = settings.defaultAudioBitrate == bitrate,
                            onClick = { onDefaultAudioBitrateChanged(bitrate) },
                            label = { Text(bitrate.labelAr) }
                        )
                    }
                }
            }
        }

        // Smart Features
        item {
            SettingsSectionCard(title = "الميزات الذكية") {
                SettingsToggleRow(
                    title = "تسريع التنزيل عبر Aria2c",
                    subtitle = "يستخدم اتصالات متعددة لتسريع تنزيل الفيديو والصوت",
                    checked = settings.useAria2c,
                    onCheckedChange = { checked -> onUpdateSetting { it.copy(useAria2c = checked) } }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "تضمين الغلاف والبيانات في الصوت",
                    subtitle = "يحفظ صورة الفيديو واسم القناة داخل ملف MP3/M4A",
                    checked = settings.embedAudioMetadata,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(embedAudioMetadata = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "اكتشاف الروابط تلقائياً من الحافظة",
                    subtitle = "يلتقط آخر رابط منسوخ عند فتح التطبيق",
                    checked = settings.autoDetectClipboard,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(autoDetectClipboard = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "تيك توك بدون علامة مائية",
                    subtitle = "يفضّل النسخة النظيفة بدون شعار حيثما توفرت",
                    checked = settings.tikTokNoWatermark,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(tikTokNoWatermark = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "تضمين الترجمة (Subtitles) تلقائياً",
                    subtitle = "ينزل الترجمة العربية أو الإنجليزية إن توفرت",
                    checked = settings.downloadSubtitles,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(downloadSubtitles = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "التنزيل عبر شبكة Wi-Fi فقط",
                    subtitle = "ينتظر الاتصال بـ Wi-Fi قبل بدء التنزيل لحماية باقتك",
                    checked = settings.wifiOnly,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(wifiOnly = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "فرز التنزيلات حسب المنصة",
                    subtitle = "يحفظ الملفات داخل مجلد فرعي باسم المنصة (YouTube / Instagram / ...)",
                    checked = settings.organizeByPlatform,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(organizeByPlatform = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "تفعيل SponsorBlock ليوتيوب افتراضياً",
                    subtitle = "يزيل المقدمات والإعلانات الداخلية تلقائياً أثناء التنزيل",
                    checked = settings.sponsorBlockEnabled,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(sponsorBlockEnabled = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "استخدام ملف Cookies عند التنزيل",
                    subtitle = "ضروري للقصص والمنشورات الخاصة (${settings.cookiesCount} كوكيز محفوظة)",
                    checked = settings.useCookies,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(useCookies = checked) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "فتح الخزنة السرية بالبصمة",
                    subtitle = "يسمح باستخدام البصمة بجانب رمز PIN",
                    checked = settings.vaultBiometricEnabled,
                    onCheckedChange = { checked ->
                        onUpdateSetting { it.copy(vaultBiometricEnabled = checked) }
                    }
                )
            }
        }

        // Engine Updater
        item {
            SettingsSectionCard(title = "محرك التنزيل (yt-dlp + FFmpeg)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "إصدار المحرك الحالي",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = (engineState as? EngineState.Ready)?.version
                                ?: settings.ytDlpVersionLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    EngineStatusPill(engineState)
                }
                Text(
                    text = "تحديث المحرك يضمن استمرار دعم يوتيوب وفيسبوك وإنستغرام وثريدز وتيك توك بعد أي تغيير في المنصات.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onUpdateEngine(false) },
                        enabled = !isUpdatingEngine,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isUpdatingEngine) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdateAlt,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تحديث مستقر")
                    }
                    OutlinedButton(
                        onClick = { onUpdateEngine(true) },
                        enabled = !isUpdatingEngine,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("نسخة Nightly")
                    }
                }
            }
        }

        // Storage & History
        item {
            SettingsSectionCard(title = "التخزين والبيانات") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(text = "مسار الحفظ", style = MaterialTheme.typography.labelLarge)
                        Text(
                            text = "Download/AbuHaibaSaver (Video / Audio / Images)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onClearHistory,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("مسح سجل التنزيلات", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        // About
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BrandLogoMark()
                    Column {
                        Text(
                            text = "ABU HAIBA SAVER",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "الإصدار ${BuildConfig.VERSION_NAME} • تطبيق أندرويد شامل لتنزيل الميديا",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
