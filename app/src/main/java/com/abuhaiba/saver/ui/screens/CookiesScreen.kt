package com.abuhaiba.saver.ui.screens

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.abuhaiba.saver.cookies.CookiesManager
import com.abuhaiba.saver.data.CookieSitePreset
import com.abuhaiba.saver.ui.theme.EmeraldPrimary

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CookiesScreen(
    cookiesCount: Int,
    onBack: () -> Unit,
    onExportCookies: () -> Unit,
    onImportCookiesText: (String) -> Unit,
    onClearCookies: () -> Unit
) {
    val context = LocalContext.current
    var selectedSite by remember { mutableStateOf(CookieSitePreset.INSTAGRAM) }
    var desktopMode by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(selectedSite.url) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var loggedInSites by remember(cookiesCount) {
        mutableStateOf(CookiesManager.getLoggedInSites(context))
    }
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var autoSavedHint by remember { mutableStateOf<String?>(null) }
    var autoSavedSites by remember { mutableStateOf(setOf<CookieSitePreset>()) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    fun applyUserAgentAndReload(wv: WebView?, isDesktop: Boolean, targetUrl: String? = null) {
        if (wv == null) return
        wv.settings.userAgentString = if (isDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
        wv.settings.useWideViewPort = true
        wv.settings.loadWithOverviewMode = true
        if (targetUrl != null) {
            wv.loadUrl(targetUrl)
        } else {
            wv.reload()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع")
                        }
                        Column {
                            Text(
                                "تسجيل الدخول والكوكيز",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                when {
                                    autoSavedHint != null -> autoSavedHint!!
                                    loggedInSites.isNotEmpty() ->
                                        "متصل بـ: ${loggedInSites.joinToString("، ") { it.titleAr }} ($cookiesCount كوكيز)"
                                    cookiesCount > 0 -> "$cookiesCount كوكيز محفوظة (سجّل دخولك لتفعيل القصص/الخاص)"
                                    else -> "سجّل دخولك لتنزيل القصص والمنشورات الخاصة"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (loggedInSites.isNotEmpty()) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = { showImportDialog = true }) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = "استيراد ملف كوكيز")
                        }
                        if (cookiesCount > 0) {
                            IconButton(onClick = {
                                autoSavedHint = null
                                onClearCookies()
                                loggedInSites = emptySet()
                                webViewRef?.reload()
                            }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "مسح", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                // Site chips with live ✓ badge for active login sessions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CookieSitePreset.entries.forEach { preset ->
                        val isConnected = loggedInSites.contains(preset)
                        FilterChip(
                            selected = selectedSite == preset,
                            onClick = {
                                selectedSite = preset
                                errorBanner = null
                                autoSavedHint = null
                                val target = if (desktopMode) preset.desktopUrl else preset.url
                                webViewRef?.loadUrl(target)
                            },
                            leadingIcon = if (isConnected) {
                                {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = { Text(preset.titleAr) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Mini browser toolbar (back / forward / reload / desktop toggle)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "رجوع بالمتصفح",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = canGoForward,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "تقدم بالمتصفح",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            errorBanner = null
                            webViewRef?.reload()
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "إعادة تحميل", modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = currentUrl.removePrefix("https://").removePrefix("http://"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    )
                    FilterChip(
                        selected = desktopMode,
                        onClick = {
                            desktopMode = !desktopMode
                            errorBanner = null
                            val target = if (desktopMode) selectedSite.desktopUrl else selectedSite.url
                            applyUserAgentAndReload(webViewRef, desktopMode, target)
                        },
                        leadingIcon = {
                            Icon(
                                if (desktopMode) Icons.Rounded.Computer else Icons.Rounded.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (desktopMode) "كمبيوتر" else "جوال") }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onExportCookies()
                            loggedInSites = CookiesManager.getLoggedInSites(context)
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حفظ واستخراج Cookies", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showImportDialog = true },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("لصق/استيراد")
                    }
                }

                if (selectedSite == CookieSitePreset.YOUTUBE) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ملاحظة: قد تحظر Google تسجيل الدخول من داخل التطبيق أحياناً — إن حدث ذلك استخدم زر «لصق/استيراد» لكوكيز المتصفح.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (errorBanner != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = errorBanner!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = EmeraldPrimary
            )
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            @Suppress("DEPRECATION")
                            databaseEnabled = true
                            javaScriptCanOpenWindowsAutomatically = true
                            setSupportMultipleWindows(true)
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            cacheMode = WebSettings.LOAD_DEFAULT
                            userAgentString = if (desktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            // Handle OAuth / 2FA popups (Facebook, Google, X, TikTok) inside the same WebView
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val tempView = WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean {
                                            val popupUrl = request?.url?.toString() ?: return true
                                            if (popupUrl.startsWith("http://") || popupUrl.startsWith("https://")) {
                                                view?.loadUrl(popupUrl)
                                            }
                                            v?.destroy()
                                            return true
                                        }
                                    }
                                }
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                transport.webView = tempView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onJsAlert(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                result?.confirm()
                                return true
                            }

                            override fun onJsConfirm(
                                view: WebView?,
                                url: String?,
                                message: String?,
                                result: JsResult?
                            ): Boolean {
                                result?.confirm()
                                return true
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme == "http" || scheme == "https") {
                                    return false
                                }
                                // Keep login inside WebView instead of ERR_UNKNOWN_URL_SCHEME on fb:// / instagram:// / intent://
                                if (scheme == "intent") {
                                    val fallback = runCatching {
                                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                                            .getStringExtra("browser_fallback_url")
                                    }.getOrNull()
                                    if (!fallback.isNullOrBlank() &&
                                        (fallback.startsWith("http://") || fallback.startsWith("https://"))
                                    ) {
                                        view?.loadUrl(fallback)
                                    }
                                }
                                return true
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                errorBanner = null
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                runCatching { CookieManager.getInstance().flush() }

                                // Auto-detect real login session and auto-save cookies once per site
                                val activeNow = CookiesManager.hasActiveLoginForUrl(url)
                                if (activeNow && !autoSavedSites.contains(selectedSite)) {
                                    val savedCount = CookiesManager.exportAllFromWebView(ctx)
                                    loggedInSites = CookiesManager.getLoggedInSites(ctx)
                                    if (savedCount > 0) {
                                        autoSavedSites = autoSavedSites + selectedSite
                                        autoSavedHint = "✓ تم تسجيل الدخول وحفظ $savedCount كوكيز تلقائياً"
                                        onExportCookies()
                                    }
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    val desc = error?.description?.toString().orEmpty()
                                    if (!desc.contains("ERR_UNKNOWN_URL_SCHEME", ignoreCase = true)) {
                                        errorBanner = "تعذر تحميل الصفحة ($desc) — جرّب زر «كمبيوتر» أو إعادة التحميل"
                                    }
                                }
                            }
                        }

                        loadUrl(selectedSite.url)
                        webViewRef = this
                    }
                }
            )
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("استيراد Cookies (Netscape أو JSON)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "يمكنك لصق محتوى ملف cookies.txt بصيغة Netscape أو JSON من إضافة Cookie-Editor.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        placeholder = { Text("# Netscape HTTP Cookie File\nأو [{ \"domain\": ... }]") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportCookiesText(importText)
                        loggedInSites = CookiesManager.getLoggedInSites(context)
                        importText = ""
                        showImportDialog = false
                    }
                ) {
                    Text("استيراد")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
