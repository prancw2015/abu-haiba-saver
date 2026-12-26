package com.abuhaiba.saver.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.abuhaiba.saver.data.FormatUtils
import com.abuhaiba.saver.data.MediaMode
import com.abuhaiba.saver.data.VaultItem
import com.abuhaiba.saver.engine.MediaSaverUtils
import com.abuhaiba.saver.ui.components.EmptyStateCard
import java.io.File

@Composable
fun VaultScreen(
    hasPinConfigured: Boolean,
    isUnlocked: Boolean,
    biometricEnabled: Boolean,
    lockoutUntilMs: Long = 0L,
    items: List<VaultItem>,
    onBack: () -> Unit,
    onSetPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onBiometricUnlocked: () -> Unit,
    onLock: () -> Unit,
    onImportUri: (android.net.Uri) -> Unit,
    onRestoreItem: (VaultItem) -> Unit,
    onDeleteItem: (VaultItem) -> Unit
) {
    val context = LocalContext.current
    val importPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportUri(uri)
    }

    if (!hasPinConfigured || !isUnlocked) {
        VaultPinLockScreen(
            isSetupMode = !hasPinConfigured,
            canUseBiometric = hasPinConfigured && biometricEnabled && canAuthenticateBiometric(context),
            lockoutUntilMs = lockoutUntilMs,
            onBack = onBack,
            onPinComplete = { pin ->
                if (!hasPinConfigured) {
                    onSetPin(pin)
                    true
                } else {
                    onVerifyPin(pin)
                }
            },
            onRequestBiometric = {
                val activity = context as? FragmentActivity ?: return@VaultPinLockScreen
                showBiometricPrompt(activity, onBiometricUnlocked)
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                }
                Column {
                    Text("الخزنة السرية", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${items.size} ملف مخفي عن المعرض العام",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { importPicker.launch(arrayOf("video/*", "image/*", "audio/*")) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "إضافة ملف", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onLock) {
                    Icon(Icons.Rounded.Lock, contentDescription = "قفل الخزنة", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (items.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.LockOpen,
                title = "الخزنة فارغة حالياً",
                subtitle = "يمكنك التنزيل مباشرة إلى الخزنة من الصفحة الرئيسية، أو نقل ملفاتك من المكتبة، أو استيراد ملف من جهازك.",
                action = {
                    Button(
                        onClick = { importPicker.launch(arrayOf("video/*", "image/*", "audio/*")) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("إضافة ملف إلى الخزنة")
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(items, key = { it.path }) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { MediaSaverUtils.openFile(context, item.path) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.mode == MediaMode.AUDIO) {
                                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                } else {
                                    AsyncImage(
                                        model = File(item.path),
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${item.mode.labelAr} • ${FormatUtils.formatBytes(item.sizeBytes)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { MediaSaverUtils.shareFile(context, item.path) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "مشاركة", modifier = Modifier.size(19.dp))
                            }
                            IconButton(onClick = { onRestoreItem(item) }) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = "استعادة للمعرض", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { onDeleteItem(item) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultPinLockScreen(
    isSetupMode: Boolean,
    canUseBiometric: Boolean,
    lockoutUntilMs: Long = 0L,
    onBack: () -> Unit,
    onPinComplete: (String) -> Boolean,
    onRequestBiometric: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var remainingLockSec by remember(lockoutUntilMs) {
        mutableStateOf(((lockoutUntilMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0))
    }

    androidx.compose.runtime.LaunchedEffect(lockoutUntilMs) {
        while (true) {
            val rem = ((lockoutUntilMs - System.currentTimeMillis() + 999L) / 1000L).toInt().coerceAtLeast(0)
            remainingLockSec = rem
            if (rem <= 0) break
            kotlinx.coroutines.delay(500L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (isSetupMode) "تعيين رمز PIN للخزنة" else "أدخل رمز PIN لفتح الخزنة",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = if (isSetupMode) "اختر 4 أرقام لحماية ملفاتك السرية" else "جميع الملفات هنا مشفّرة ومخفية عن المعرض",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))

        // PIN Dots
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { idx ->
                val filled = idx < pin.length
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (remainingLockSec > 0) "الخزنة مقفلة مؤقتاً — انتظر $remainingLockSec ثانية" else errorMsg.orEmpty(),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.height(24.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(if (canUseBiometric) "BIO" else "", "0", "DEL")
        )
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                row.forEach { key ->
                    if (key.isEmpty()) {
                        Spacer(modifier = Modifier.size(72.dp))
                    } else {
                        Surface(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable(enabled = remainingLockSec <= 0 || key == "BIO") {
                                    errorMsg = null
                                    when (key) {
                                        "DEL" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                        "BIO" -> onRequestBiometric()
                                        else -> {
                                            if (pin.length < 4) {
                                                pin += key
                                                if (pin.length == 4) {
                                                    val ok = onPinComplete(pin)
                                                    if (!ok) {
                                                        errorMsg = "رمز PIN غير صحيح"
                                                        pin = ""
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                when (key) {
                                    "DEL" -> Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "مسح")
                                    "BIO" -> Icon(Icons.Rounded.Fingerprint, contentDescription = "بصمة", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                                    else -> Text(key, style = MaterialTheme.typography.headlineMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun canAuthenticateBiometric(context: android.content.Context): Boolean {
    val bm = BiometricManager.from(context)
    return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
}

private fun showBiometricPrompt(activity: FragmentActivity, onSuccess: () -> Unit) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle("فتح الخزنة السرية")
        .setSubtitle("استخدم البصمة للدخول إلى ملفاتك المحمية")
        .setNegativeButtonText("استخدام PIN")
        .build()
    prompt.authenticate(info)
}
