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
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FolderOpen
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
import android.graphics.Color
import android.view.ViewGroup
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.abuhaiba.saver.cookies.CookiesManager
import com.abuhaiba.saver.data.CookieSitePreset
import com.abuhaiba.saver.ui.theme.TealPrimary

private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36"
private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CookiesScreen(
    cookiesCount: Int,
    initialSite: CookieSitePreset = CookieSitePreset.INSTAGRAM,
    onBack: () -> Unit,
    onExportCookies: () -> Unit,
    onCookiesCountChanged: (Int) -> Unit = {},
    onImportCookiesText: (String) -> Unit,
    onClearCookies: () -> Unit
) {
    val context = LocalContext.current
    var selectedSite by remember(initialSite) { mutableStateOf(initialSite) }
    var desktopMode by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var currentUrl by remember(initialSite) { mutableStateOf(initialSite.url) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorBanner by remember { mutableStateOf<String?>(null) }
    var loggedInSites by remember(cookiesCount) {
        mutableStateOf(CookiesManager.getLoggedInSites(context))
    }
    var showImportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var autoSavedHint by remember { mutableStateOf<String?>(null) }
    var lastSavedSignature by remember { mutableStateOf<Map<CookieSitePreset, String>>(emptyMap()) }

    val cookieFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull()?.let { text ->
                if (text.isNotBlank()) {
                    onImportCookiesText(text)
                    loggedInSites = CookiesManager.getLoggedInSites(context)
                    autoSavedHint = "تم استيراد ملف الكوكيز بنجاح"
                }
            }
        }
    }

    fun closePopup() {
        popupWebView?.apply {
            stopLoading()
            destroy()
        }
        popupWebView = null
        runCatching { CookieManager.getInstance().flush() }
    }

    BackHandler(enabled = popupWebView != null || canGoBack) {
        when {
            popupWebView != null -> closePopup()
            webViewRef?.canGoBack() == true -> webViewRef?.goBack()
            else -> onBack()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            closePopup()
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    fun configureWebViewSettings(wv: WebView, isDesktop: Boolean) {
        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(wv, true)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            useWideViewPort = isDesktop
            loadWithOverviewMode = isDesktop
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = 100
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = if (isDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
        }
    }

    fun applyUserAgentAndReload(wv: WebView?, isDesktop: Boolean, targetUrl: String? = null) {
        if (wv == null) return
        configureWebViewSettings(wv, isDesktop)
        if (targetUrl != null) {
            wv.loadUrl(targetUrl)
        } else {
            wv.reload()
        }
    }

    fun handlePossibleLoginSuccess(ctx: android.content.Context, url: String?) {
        runCatching { CookieManager.getInstance().flush() }
        val lower = url.orEmpty().lowercase()
        // Detect Facebook/Instagram checkpoint or challenge screens explicitly
        when {
            lower.contains("checkpoint") || lower.contains("challenge_required") -> {
                errorBanner = "المنصة تطلب تأكيد الهوية أو رمز التحقق (2FA) — أكمل التحقق بالأسفل وسيتم الحفظ تلقائياً."
                return
            }
            lower.contains("consent.youtube.com") || lower.contains("consent.google.com") -> {
                errorBanner = "وافق على سياسة الخصوصية بالأسفل للمتابعة إلى تسجيل الدخول."
                return
            }
        }
        val activeNow = CookiesManager.hasActiveLoginForUrl(url)
        if (!activeNow) return
        val signature = "${selectedSite.name}:${url.orEmpty().substringBefore('?')}"
        if (lastSavedSignature[selectedSite] == signature) return

        val savedCount = CookiesManager.exportAllFromWebView(ctx)
        loggedInSites = CookiesManager.getLoggedInSites(ctx)
        if (savedCount > 0) {
            lastSavedSignature = lastSavedSignature + (selectedSite to signature)
            onCookiesCountChanged(savedCount)
            autoSavedHint = "تم تسجيل الدخول وحفظ $savedCount كوكيز تلقائياً"
        }
    }

    fun handleNonHttpNavigation(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return false
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "http" || scheme == "https") return false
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
                                    cookiesCount > 0 -> "$cookiesCount كوكيز محفوظة (سجّل دخولك لتفعيل القصص والخاص)"
                                    else -> "سجّل دخولك لتنزيل القصص والمنشورات الخاصة"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (loggedInSites.isNotEmpty()) TealPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row {
                        IconButton(onClick = { showImportDialog = true }) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = "استيراد كوكيز")
                        }
                        if (loggedInSites.contains(selectedSite)) {
                            IconButton(onClick = {
                                val remaining = CookiesManager.clearCookiesForSite(context, selectedSite)
                                lastSavedSignature = lastSavedSignature - selectedSite
                                loggedInSites = CookiesManager.getLoggedInSites(context)
                                onCookiesCountChanged(remaining)
                                autoSavedHint = "تم مسح كوكيز ${selectedSite.titleAr} فقط"
                                val target = if (desktopMode) selectedSite.desktopUrl else selectedSite.url
                                webViewRef?.loadUrl(target)
                            }) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "مسح كوكيز هذه المنصة")
                            }
                        }
                        if (cookiesCount > 0) {
                            IconButton(onClick = {
                                autoSavedHint = null
                                lastSavedSignature = emptyMap()
                                onClearCookies()
                                loggedInSites = emptySet()
                                webViewRef?.reload()
                            }) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "مسح كل الكوكيز",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // Site chips with active session indicator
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
                                closePopup()
                                val target = if (desktopMode) preset.desktopUrl else preset.url
                                webViewRef?.loadUrl(target)
                            },
                            leadingIcon = if (isConnected) {
                                {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = TealPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = { Text(preset.titleAr) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Mini browser toolbar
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
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDirection = TextDirection.Ltr
                        ),
                        textAlign = TextAlign.Left,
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
                            autoSavedHint = "تم تحديث وحفظ الكوكيز يدوياً"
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
                        text = "ملاحظة: قد تمنع Google تسجيل الدخول داخل WebView أحياناً — إن حدث ذلك اضغط «لصق/استيراد» واختر ملف cookies.txt من المتصفح.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (errorBanner != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorBanner!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = TealPrimary
            )
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(Color.WHITE)
                        configureWebViewSettings(this, desktopMode)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }

                            // Proper live overlay WebView for OAuth / 2FA popups (Facebook, Google, X, TikTok)
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val overlayWv = WebView(ctx).apply {
                                    configureWebViewSettings(this, desktopMode)
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onCloseWindow(window: WebView?) {
                                            closePopup()
                                        }
                                        override fun onProgressChanged(v: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                        }
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            request: WebResourceRequest?
                                        ): Boolean = handleNonHttpNavigation(v, request)

                                        override fun onPageFinished(v: WebView?, url: String?) {
                                            runCatching { CookieManager.getInstance().flush() }
                                            if (CookiesManager.hasActiveLoginForUrl(url)) {
                                                handlePossibleLoginSuccess(ctx, url)
                                                closePopup()
                                                view?.reload()
                                            }
                                        }

                                        override fun onReceivedHttpError(
                                            v: WebView?,
                                            request: WebResourceRequest?,
                                            errorResponse: WebResourceResponse?
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                val code = errorResponse?.statusCode ?: 0
                                                if (code == 403 || code == 429) {
                                                    errorBanner = "حظرت المنصة الطلب مؤقتاً ($code) — جرّب وضع «كمبيوتر» أو استيراد ملف cookies.txt."
                                                }
                                            }
                                        }
                                    }
                                }
                                popupWebView = overlayWv
                                transport.webView = overlayWv
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onCloseWindow(window: WebView?) {
                                if (window == popupWebView) closePopup()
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
                            ): Boolean = handleNonHttpNavigation(view, request)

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
                                handlePossibleLoginSuccess(ctx, url)
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    when (val code = errorResponse?.statusCode ?: 0) {
                                        403 -> errorBanner = "رفضت المنصة الدخول المؤقت (403) — جرّب تبديل وضع «كمبيوتر / جوال» أو استيراد ملف الكوكيز."
                                        429 -> errorBanner = "طلبات كثيرة (429) — انتظر دقيقة ثم أعد المحاولة."
                                        in 500..599 -> errorBanner = "خطأ مؤقت من خادم المنصة ($code) — أعد التحميل."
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

            // Live OAuth / 2FA popup overlay
            popupWebView?.let { activePopup ->
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "نافذة تحقق / تسجيل الدخول (OAuth / 2FA)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(onClick = { closePopup() }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "إغلاق النافذة")
                            }
                        }
                        AndroidView(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            factory = { activePopup }
                        )
                    }
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("استيراد Cookies (Netscape أو JSON)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "يمكنك لصق محتوى cookies.txt أو JSON من إضافة Cookie-Editor، أو اختيار الملف مباشرة من جهازك.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            cookieFilePicker.launch(arrayOf("text/*", "application/json", "*/*"))
                            showImportDialog = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("اختيار ملف .txt أو .json من الهاتف")
                    }
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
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
