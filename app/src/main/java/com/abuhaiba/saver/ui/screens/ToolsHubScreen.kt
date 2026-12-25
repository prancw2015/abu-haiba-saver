package com.abuhaiba.saver.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.abuhaiba.saver.data.AppSettings

enum class ToolDestination {
    HUB, STUDIO, CONVERTER, LIBRARY, VAULT, COOKIES
}

@Composable
fun ToolsHubScreen(
    settings: AppSettings,
    libraryCount: Int,
    onOpenTool: (ToolDestination) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "الأدوات المتقدمة",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "استوديو النغمات والقص، تحويل الصيغ، المكتبة، الخزنة، وتسجيل الدخول",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            ToolFeatureCard(
                title = "استوديو النغمات والقص",
                subtitle = "صنع نغمات الرنين (مع معاينة وتدرج ناعم Fade وتعيين كنغمة رنين/إشعار/منبّه) + قص الفيديوهات والصوتيات وحفظها بصيغ متعددة.",
                badge = "جديد ★",
                icon = Icons.Rounded.NotificationsActive,
                gradient = listOf(Color(0xFF0EA5E9), Color(0xFF0284C7)),
                onClick = { onOpenTool(ToolDestination.STUDIO) }
            )
        }

        item {
            ToolFeatureCard(
                title = "محوّل الصيغ الشامل",
                subtitle = "تحويل الفيديو (MP4 / MKV / WEBM / MOV / GIF)، الصوت (MP3 / M4A / WAV / FLAC / OPUS)، والصور (JPG / PNG / WEBP) مع قص الجودة والحجم.",
                badge = "FFmpeg + الصور",
                icon = Icons.Rounded.Transform,
                gradient = listOf(Color(0xFF059669), Color(0xFF10B981)),
                onClick = { onOpenTool(ToolDestination.CONVERTER) }
            )
        }

        item {
            ToolFeatureCard(
                title = "المكتبة والمشغل المدمج",
                subtitle = "تصفح الفيديوهات والصوتيات والصور المحفوظة مع مشغل صوت مدمج وإنشاء قوائم تشغيل صوتية مخصصة.",
                badge = "$libraryCount ملف",
                icon = Icons.Rounded.LibraryMusic,
                gradient = listOf(Color(0xFF4F46E5), Color(0xFF6366F1)),
                onClick = { onOpenTool(ToolDestination.LIBRARY) }
            )
        }

        item {
            ToolFeatureCard(
                title = "الخزنة السرية (Vault)",
                subtitle = "مجلد خاص مخفي عن المعرض العام ومؤمّن برمز PIN وبصمة الإصبع لحفظ الفيديوهات والحالات الحساسة.",
                badge = if (settings.vaultPinHash != null) "مؤمّنة" else "إعداد القفل",
                icon = Icons.Rounded.Lock,
                gradient = listOf(Color(0xFFBE123C), Color(0xFFF43F5E)),
                onClick = { onOpenTool(ToolDestination.VAULT) }
            )
        }

        item {
            ToolFeatureCard(
                title = "تسجيل الدخول والكوكيز",
                subtitle = "متصفح داخلي لاستخراج Cookies تلقائياً من إنستغرام وفيسبوك وثريدز ويوتيوب لتنزيل القصص والمنشورات الخاصة.",
                badge = if (settings.cookiesCount > 0) "${settings.cookiesCount} كوكيز" else "غير متصل",
                icon = Icons.Rounded.Cookie,
                gradient = listOf(Color(0xFFD97706), Color(0xFFF59E0B)),
                onClick = { onOpenTool(ToolDestination.COOKIES) }
            )
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "زر التنزيل السريع في شريط الإشعارات (Quick Tile)",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "اسحب شريط الإشعارات للأعلى ← تعديل (Edit) ← أضف زر \"ABU HAIBA\" للصق أي رابط وتنزيله فوراً بدون مغادرة تطبيقك.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolFeatureCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    gradient: List<Color>,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = gradient.first().copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = gradient.first(),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
