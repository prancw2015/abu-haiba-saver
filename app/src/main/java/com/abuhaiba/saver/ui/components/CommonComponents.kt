package com.abuhaiba.saver.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tag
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abuhaiba.saver.data.SocialPlatform
import com.abuhaiba.saver.engine.EngineState
import com.abuhaiba.saver.ui.theme.EmeraldPrimary
import com.abuhaiba.saver.ui.theme.IndigoAccent

fun platformIcon(platform: SocialPlatform): ImageVector = when (platform) {
    SocialPlatform.YOUTUBE -> Icons.Rounded.PlayArrow
    SocialPlatform.FACEBOOK -> Icons.Rounded.Public
    SocialPlatform.INSTAGRAM -> Icons.Rounded.PhotoCamera
    SocialPlatform.THREADS -> Icons.Rounded.AlternateEmail
    SocialPlatform.TIKTOK -> Icons.Rounded.MusicNote
    SocialPlatform.X_TWITTER -> Icons.Rounded.Tag
    SocialPlatform.REDDIT -> Icons.Rounded.Forum
    SocialPlatform.WHATSAPP -> Icons.AutoMirrored.Rounded.Chat
    SocialPlatform.OTHER -> Icons.Rounded.Link
}

@Composable
fun BrandLogoMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(EmeraldPrimary, IndigoAccent)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Download,
            contentDescription = "ABU HAIBA SAVER",
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
fun PlatformBadge(
    platform: SocialPlatform,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val bgColor = platform.color.copy(alpha = 0.14f)
    val borderColor = platform.color.copy(alpha = 0.35f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(50))
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = platformIcon(platform),
            contentDescription = null,
            tint = platform.color,
            modifier = Modifier.size(if (compact) 12.dp else 14.dp)
        )
        Text(
            text = platform.displayNameAr,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge,
            color = platform.color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun EngineStatusPill(state: EngineState) {
    val (dotColor, label) = when (state) {
        is EngineState.Ready -> EmeraldPrimary to "المحرك جاهز"
        is EngineState.Initializing -> Color(0xFFF59E0B) to "جاري التهيئة..."
        is EngineState.Error -> MaterialTheme.colorScheme.error to "خطأ بالمحرك"
        EngineState.Idle -> Color(0xFF94A3B8) to "بالانتظار"
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = dotColor.copy(alpha = 0.12f),
        border = androidx.compose.foundation.BorderStroke(1.dp, dotColor.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = dotColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(18.dp))
                action()
            }
        }
    }
}
