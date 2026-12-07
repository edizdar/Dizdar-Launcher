package com.example.tvlauncher.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream

class TvBrowserActivity : ComponentActivity() {

    private var incomingUrlState by mutableStateOf<String?>(null)

    private fun extractUrlFromIntent(intent: Intent?): String? {
        val extra = intent?.getStringExtra("initial_url")?.trim()
        if (!extra.isNullOrBlank()) return extra
        val data = intent?.dataString?.trim()
        if (!data.isNullOrBlank() && (data.startsWith("http://", true) || data.startsWith("https://", true))) {
            return data
        }
        return null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingUrlState = extractUrlFromIntent(intent)
        setContent {
            TvLauncherTheme {
                TvBrowserScreen(
                    initialUrl = incomingUrlState,
                    onCloseBrowser = { finishAndRemoveTask() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractUrlFromIntent(intent)?.let { incomingUrlState = it }
    }

    override fun onDestroy() {
        super.onDestroy()
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TvBrowserScreen(
    initialUrl: String? = null,
    onCloseBrowser: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasLoadedAnyPage by remember { mutableStateOf(false) }
    var addressText by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf("") }
    var currentTitle by remember { mutableStateOf("Dizdar Browser") }
    var loadProgress by remember { mutableStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var addressEditTextRef by remember { mutableStateOf<EditText?>(null) }

    var bookmarks by remember { mutableStateOf(BrowserPrefs.getBookmarks(context)) }
    val detectedStreams = remember { mutableStateListOf<DetectedStream>() }

    var showBookmarksOverlay by remember { mutableStateOf(false) }
    var showStreamsOverlay by remember { mutableStateOf(false) }
    var showIptvOverlay by remember { mutableStateOf(false) }
    var pendingIptvUrl by remember { mutableStateOf<String?>(null) }
    var activePlayerStream by remember { mutableStateOf<DetectedStream?>(null) }
    var showSideStreamPrompt by remember { mutableStateOf(false) }
    var dismissedSidePromptForUrl by remember { mutableStateOf("") }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var lastNormalOkMs by remember { mutableStateOf(0L) }

    var downloadStatus by remember { mutableStateOf<String?>(null) }
    var pendingSslError by remember { mutableStateOf<Pair<SslErrorHandler, String>?>(null) }
    val allowedSslHosts = remember { mutableSetOf<String>() }
    var isCursorMode by remember { mutableStateOf(false) }
    var webAreaSize by remember { mutableStateOf(IntSize(1280, 640)) }
    var cursorX by remember { mutableStateOf(640f) }
    var cursorY by remember { mutableStateOf(300f) }

    val addressBarFocus = remember { FocusRequester() }
    val isCurrentBookmarked = currentUrl.isNotBlank() && bookmarks.any { it.url.equals(currentUrl, ignoreCase = true) }

    // Focus the address / search bar immediately, or open initialUrl if provided (e.g. Cloud Storage or external ACTION_VIEW link)
    LaunchedEffect(initialUrl) {
        delay(250)
        if (!initialUrl.isNullOrBlank()) {
            val targetUrl = StreamSniffer.normalizeInputToUrl(initialUrl)
            addressText = targetUrl
            addressEditTextRef?.setText(targetUrl)
            currentUrl = targetUrl
            hasLoadedAnyPage = true
            isCursorMode = true
            val isDirectApk = targetUrl.substringBefore('?').endsWith(".apk", ignoreCase = true)
            if (isDirectApk) {
                val fileName = URLUtil.guessFileName(targetUrl, null, "application/vnd.android.package-archive")
                    .let { if (!it.endsWith(".apk", ignoreCase = true)) "$it.apk" else it }
                downloadStatus = "İndiriliyor: $fileName (0%)"
                val res = BrowserDownloader.downloadFile(
                    context = context,
                    urlStr = targetUrl,
                    suggestedName = fileName,
                    referer = targetUrl
                ) { pct ->
                    downloadStatus = "İndiriliyor: $fileName ($pct%)"
                }
                res.fold(
                    onSuccess = { file ->
                        downloadStatus = null
                        Toast.makeText(context, "APK indirildi, kurulum açılıyor...", Toast.LENGTH_SHORT).show()
                        BrowserDownloader.installApk(context, file).onFailure { err ->
                            Toast.makeText(context, "Kurulum açılamadı: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    },
                    onFailure = { err ->
                        downloadStatus = null
                        Toast.makeText(context, "İndirme hatası: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
                )
            } else {
                webViewRef?.loadUrl(targetUrl)
            }
        } else {
            try {
                addressEditTextRef?.requestFocus()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(showSideStreamPrompt) {
        if (showSideStreamPrompt) {
            delay(12_000L)
            showSideStreamPrompt = false
        }
    }

    // Pause WebView media & network timers while built-in ExoPlayer is playing so audio/bandwidth never double-play
    LaunchedEffect(activePlayerStream) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (activePlayerStream != null) {
            try {
                wv.evaluateJavascript(
                    "(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){try{m[i].pause();m[i].muted=true;}catch(e){}}})();",
                    null
                )
            } catch (_: Exception) {}
            wv.onPause()
            wv.pauseTimers()
        } else {
            wv.resumeTimers()
            wv.onResume()
            try {
                wv.evaluateJavascript(
                    "(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){try{m[i].muted=false;}catch(e){}}})();",
                    null
                )
            } catch (_: Exception) {}
        }
    }

    fun hideKeyboard() {
        try {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            addressEditTextRef?.windowToken?.let { imm?.hideSoftInputFromWindow(it, 0) }
        } catch (_: Exception) {}
    }

    fun activateCursorMode() {
        if (!hasLoadedAnyPage) return
        hideKeyboard()
        addressEditTextRef?.clearFocus()
        isCursorMode = true
    }

    fun navigateTo(rawInput: String) {
        val text = rawInput.trim()
        if (text.isBlank()) return
        hideKeyboard()
        addressEditTextRef?.clearFocus()
        val targetUrl = StreamSniffer.normalizeInputToUrl(text)
        addressText = targetUrl
        addressEditTextRef?.setText(targetUrl)
        currentUrl = targetUrl
        detectedStreams.clear()
        showSideStreamPrompt = false
        dismissedSidePromptForUrl = ""
        showBookmarksOverlay = false
        hasLoadedAnyPage = true
        isCursorMode = true
        webViewRef?.loadUrl(targetUrl)
    }

    fun startApkDownload(url: String, contentDisposition: String?, mimeType: String?) {
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .let { if (!it.endsWith(".apk", ignoreCase = true) && url.contains(".apk", ignoreCase = true)) "$it.apk" else it }
        scope.launch {
            downloadStatus = "İndiriliyor: $fileName (0%)"
            val res = BrowserDownloader.downloadFile(
                context = context,
                urlStr = url,
                suggestedName = fileName,
                referer = currentUrl
            ) { pct ->
                downloadStatus = "İndiriliyor: $fileName ($pct%)"
            }
            res.fold(
                onSuccess = { file ->
                    downloadStatus = null
                    if (file.name.endsWith(".apk", ignoreCase = true)) {
                        Toast.makeText(context, "APK indirildi, kurulum açılıyor...", Toast.LENGTH_SHORT).show()
                        BrowserDownloader.installApk(context, file).onFailure { err ->
                            Toast.makeText(context, "Kurulum açılamadı: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(context, "Dosya indirildi: ${file.name}", Toast.LENGTH_LONG).show()
                    }
                },
                onFailure = { err ->
                    downloadStatus = null
                    Toast.makeText(context, "İndirme hatası: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    BackHandler(enabled = true) {
        when {
            customFullscreenView != null -> {
                customFullscreenCallback?.onCustomViewHidden()
                customFullscreenView = null
                customFullscreenCallback = null
            }
            activePlayerStream != null -> activePlayerStream = null
            showSideStreamPrompt -> {
                showSideStreamPrompt = false
                dismissedSidePromptForUrl = currentUrl
            }
            showBookmarksOverlay -> showBookmarksOverlay = false
            showStreamsOverlay -> showStreamsOverlay = false
            showIptvOverlay -> {
                showIptvOverlay = false
                pendingIptvUrl = null
            }
            isCursorMode -> {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) {
                    wv.goBack()
                } else {
                    isCursorMode = false
                    addressEditTextRef?.requestFocus()
                }
            }
            else -> onCloseBrowser()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgStart, BgEnd)))
            .onPreviewKeyEvent { keyEvent ->
                if (!hasLoadedAnyPage || showBookmarksOverlay || showStreamsOverlay || showIptvOverlay || activePlayerStream != null || showSideStreamPrompt || customFullscreenView != null || pendingSslError != null) {
                    return@onPreviewKeyEvent false
                }
                val native = keyEvent.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false

                // Pressing DPAD_DOWN from the top toolbar always re-activates the virtual mouse cursor
                if (!isCursorMode) {
                    if (native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                        activateCursorMode()
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                val step = if (native.repeatCount > 3) 44f else 24f
                val maxX = (webAreaSize.width - 12).coerceAtLeast(100).toFloat()
                val maxY = (webAreaSize.height - 12).coerceAtLeast(100).toFloat()

                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        cursorX = (cursorX - step).coerceIn(8f, maxX)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        cursorX = (cursorX + step).coerceIn(8f, maxX)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (cursorY <= 24f) {
                            val wv = webViewRef
                            if (wv != null && wv.scrollY > 0) {
                                wv.scrollBy(0, -140)
                            } else {
                                isCursorMode = false
                                addressEditTextRef?.requestFocus()
                            }
                        } else {
                            cursorY = (cursorY - step).coerceIn(8f, maxY)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (cursorY >= maxY - 24f) {
                            webViewRef?.scrollBy(0, 140)
                        } else {
                            cursorY = (cursorY + step).coerceIn(8f, maxY)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        val clickNow = SystemClock.uptimeMillis()
                        val isDoubleOk = (clickNow - lastNormalOkMs) in 60L..380L
                        lastNormalOkMs = clickNow
                        webViewRef?.let { wv ->
                            val down = MotionEvent.obtain(clickNow, clickNow, MotionEvent.ACTION_DOWN, cursorX, cursorY, 0)
                            val up = MotionEvent.obtain(clickNow, clickNow + 35, MotionEvent.ACTION_UP, cursorX, cursorY, 0)
                            wv.dispatchTouchEvent(down)
                            wv.dispatchTouchEvent(up)
                            down.recycle()
                            up.recycle()
                            if (isDoubleOk) {
                                // Double-OK on a video enters fullscreen just like mouse double-click
                                val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
                                val cssX = (cursorX / density).toInt()
                                val cssY = (cursorY / density).toInt()
                                wv.evaluateJavascript(
                                    """
                                    (function(){
                                      var el = document.elementFromPoint($cssX, $cssY);
                                      if (!el) return;
                                      var v = el.tagName === 'VIDEO' ? el : (el.closest ? el.closest('video') : null);
                                      if (!v) {
                                        var vids = document.querySelectorAll('video');
                                        for (var i=0; i<vids.length; i++){
                                          var r = vids[i].getBoundingClientRect();
                                          if ($cssX >= r.left && $cssX <= r.right && $cssY >= r.top && $cssY <= r.bottom) { v = vids[i]; break; }
                                        }
                                      }
                                      if (v) {
                                        if (v.requestFullscreen) { v.requestFullscreen(); }
                                        else if (v.webkitEnterFullscreen) { v.webkitEnterFullscreen(); }
                                      }
                                    })();
                                    """.trimIndent(),
                                    null
                                )
                            }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_MENU -> {
                        isCursorMode = false
                        addressEditTextRef?.requestFocus()
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Standard Browser Bar (Native TV EditText for guaranteed D-pad & Keyboard support)
            Surface(
                color = Color(0xF5080B11),
                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolbarButton(
                        text = "←",
                        onClick = { webViewRef?.let { if (it.canGoBack()) it.goBack() } }
                    )
                    ToolbarButton(
                        text = "→",
                        onClick = { webViewRef?.let { if (it.canGoForward()) it.goForward() } }
                    )
                    ToolbarButton(
                        text = "↻",
                        onClick = { webViewRef?.reload() }
                    )
                    ToolbarButton(
                        text = "⌂",
                        onClick = {
                            hideKeyboard()
                            try {
                                webViewRef?.stopLoading()
                                webViewRef?.loadUrl("about:blank")
                            } catch (_: Exception) {}
                            detectedStreams.clear()
                            showSideStreamPrompt = false
                            dismissedSidePromptForUrl = ""
                            currentUrl = ""
                            addressText = ""
                            addressEditTextRef?.setText("")
                            isCursorMode = false
                            hasLoadedAnyPage = false
                            addressEditTextRef?.requestFocus()
                        }
                    )

                    // Native Android EditText — works reliably with every Android TV remote & Gboard TV
                    AndroidView(
                        factory = { ctx ->
                            EditText(ctx).apply {
                                addressEditTextRef = this
                                hint = "Google'da ara veya site adresi yaz (örn: youtube.com)..."
                                setHintTextColor(0xFF94A3B8.toInt())
                                setTextColor(0xFFFFFFFF.toInt())
                                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                                setSingleLine(true)
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(24, 12, 24, 12)
                                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                                imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                                isFocusable = true
                                isFocusableInTouchMode = true

                                val bgNormal = GradientDrawable().apply {
                                    setColor(0xFF141B29.toInt())
                                    cornerRadius = 18f
                                    setStroke(2, 0x44FFFFFF)
                                }
                                val bgFocused = GradientDrawable().apply {
                                    setColor(0xFF1A2438.toInt())
                                    cornerRadius = 18f
                                    setStroke(4, 0xFF00E5FF.toInt())
                                }
                                background = bgNormal

                                setOnFocusChangeListener { v, hasFocus ->
                                    background = if (hasFocus) bgFocused else bgNormal
                                    if (hasFocus) {
                                        isCursorMode = false
                                    }
                                }

                                setOnClickListener {
                                    requestFocus()
                                    selectAll()
                                    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                                }

                                setOnEditorActionListener { v, actionId, event ->
                                    if (actionId == EditorInfo.IME_ACTION_GO ||
                                        actionId == EditorInfo.IME_ACTION_SEARCH ||
                                        actionId == EditorInfo.IME_ACTION_DONE ||
                                        (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
                                    ) {
                                        val q = v.text?.toString() ?: ""
                                        addressText = q
                                        navigateTo(q)
                                        true
                                    } else {
                                        false
                                    }
                                }

                                setOnKeyListener { v, keyCode, event ->
                                    if (event.action == KeyEvent.ACTION_DOWN) {
                                        when (keyCode) {
                                            KeyEvent.KEYCODE_DPAD_CENTER -> {
                                                (v as? EditText)?.selectAll()
                                                val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                                imm?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
                                                true
                                            }
                                            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                val q = (v as EditText).text?.toString() ?: ""
                                                addressText = q
                                                navigateTo(q)
                                                true
                                            }
                                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                                if (hasLoadedAnyPage) {
                                                    activateCursorMode()
                                                    true
                                                } else false
                                            }
                                            else -> false
                                        }
                                    } else false
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .focusRequester(addressBarFocus)
                    )

                    ToolbarButton(
                        text = "⌫",
                        onClick = {
                            addressText = ""
                            addressEditTextRef?.let { et ->
                                et.setText("")
                                et.requestFocus()
                                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
                            }
                        }
                    )

                    ToolbarButton(
                        text = "Ara / Git",
                        highlight = true,
                        onClick = {
                            val q = addressEditTextRef?.text?.toString() ?: addressText
                            addressText = q
                            navigateTo(q)
                        }
                    )

                    ToolbarButton(
                        text = if (isCurrentBookmarked) "★" else "☆",
                        highlight = isCurrentBookmarked,
                        onClick = {
                            if (currentUrl.isNotBlank()) {
                                val updated = if (isCurrentBookmarked) {
                                    bookmarks.filterNot { it.url.equals(currentUrl, ignoreCase = true) }
                                } else {
                                    bookmarks + BookmarkItem(currentTitle.ifBlank { currentUrl }, currentUrl)
                                }
                                bookmarks = updated
                                BrowserPrefs.saveBookmarks(context, updated)
                                Toast.makeText(
                                    context,
                                    if (isCurrentBookmarked) "Yer imlerinden çıkarıldı" else "Yer imlerine eklendi",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(context, "Önce bir site açın, sonra ★ ile yer imlerine ekleyin.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )

                    ToolbarButton(
                        text = "Yer İmleri (${bookmarks.size})",
                        onClick = {
                            isCursorMode = false
                            showBookmarksOverlay = true
                        }
                    )

                    ToolbarButton(
                        text = "IPTV",
                        onClick = {
                            isCursorMode = false
                            pendingIptvUrl = null
                            showIptvOverlay = true
                        }
                    )

                    ToolbarButton(
                        text = "🧹",
                        onClick = {
                            try {
                                webViewRef?.apply {
                                    stopLoading()
                                    clearHistory()
                                    clearCache(true)
                                    clearFormData()
                                }
                                CookieManager.getInstance().removeAllCookies(null)
                                CookieManager.getInstance().flush()
                                WebStorage.getInstance().deleteAllData()
                            } catch (_: Exception) {}
                            allowedSslHosts.clear()
                            detectedStreams.clear()
                            showSideStreamPrompt = false
                            hasLoadedAnyPage = false
                            isCursorMode = false
                            currentUrl = ""
                            currentTitle = "Dizdar Browser"
                            addressText = ""
                            addressEditTextRef?.setText("")
                            Toast.makeText(context, "Geçmiş, çerezler ve önbellek tamamen temizlendi.", Toast.LENGTH_LONG).show()
                        }
                    )

                    ToolbarButton(text = "✕", onClick = onCloseBrowser)
                }
            }

            // Loading / Download Progress
            if (loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    color = AccentCyan,
                    trackColor = Color.Transparent,
                    modifier = Modifier.fillMaxWidth().height(2.dp)
                )
            }
            if (downloadStatus != null) {
                Surface(color = Color(0xCC004D40), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = downloadStatus ?: "",
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            // Main Content Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onSizeChanged { webAreaSize = it }
            ) {
                // Lazy-mount WebView only once user actually navigates to a URL/search (instant startup!)
                if (hasLoadedAnyPage) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewRef = this
                                isFocusable = false
                                isFocusableInTouchMode = false
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowContentAccess = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                settings.setSupportMultipleWindows(false)
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                settings.userAgentString =
                                    "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) currentTitle = title
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view != null) {
                                            customFullscreenView = view
                                            customFullscreenCallback = callback
                                            showSideStreamPrompt = false
                                        }
                                    }

                                    override fun onHideCustomView() {
                                        customFullscreenView = null
                                        customFullscreenCallback = null
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val reqUrl = request?.url?.toString() ?: return null
                                        if (StreamSniffer.isBlockedAdUrl(reqUrl)) {
                                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                                        }
                                        val streamType = StreamSniffer.classifyStreamUrl(reqUrl)
                                        if (streamType != null) {
                                            val ref = request.requestHeaders?.get("Referer") ?: currentUrl
                                            post {
                                                if (detectedStreams.none { it.url == reqUrl }) {
                                                    detectedStreams.add(
                                                        0,
                                                        DetectedStream(
                                                            url = reqUrl,
                                                            type = streamType,
                                                            referer = ref,
                                                            title = currentTitle
                                                        )
                                                    )
                                                    if (dismissedSidePromptForUrl != currentUrl &&
                                                        activePlayerStream == null &&
                                                        !showStreamsOverlay &&
                                                        !showIptvOverlay &&
                                                        customFullscreenView == null
                                                    ) {
                                                        showSideStreamPrompt = true
                                                    }
                                                }
                                            }
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val url = request?.url?.toString() ?: return false
                                        if (StreamSniffer.isBlockedAdUrl(url)) return true
                                        if (url.lowercase().substringBefore('?').endsWith(".apk")) {
                                            startApkDownload(url, null, "application/vnd.android.package-archive")
                                            return true
                                        }
                                        val streamType = StreamSniffer.classifyStreamUrl(url)
                                        if (streamType == "IPTV (M3U)") {
                                            pendingIptvUrl = url
                                            showIptvOverlay = true
                                            isCursorMode = false
                                            return true
                                        }
                                        currentUrl = url
                                        addressText = url
                                        addressEditTextRef?.setText(url)
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) {
                                            currentUrl = url
                                            addressText = url
                                            addressEditTextRef?.setText(url)
                                        }
                                    }

                                    override fun onReceivedSslError(
                                        view: WebView?,
                                        handler: SslErrorHandler?,
                                        error: SslError?
                                    ) {
                                        if (handler == null) return
                                        val errUrl = error?.url ?: currentUrl
                                        val host = runCatching { Uri.parse(errUrl).host?.lowercase() }.getOrNull() ?: ""
                                        if (host.isNotBlank() && allowedSslHosts.contains(host)) {
                                            handler.proceed()
                                            return
                                        }
                                        post {
                                            pendingSslError?.first?.cancel()
                                            isCursorMode = false
                                            pendingSslError = handler to errUrl
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        if (request?.isForMainFrame == true) {
                                            val desc = error?.description?.toString() ?: "Bağlantı hatası"
                                            post {
                                                Toast.makeText(context, "Sayfa yüklenemedi: $desc", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                }

                                setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                                    startApkDownload(url, contentDisposition, mimeType)
                                }

                                if (currentUrl.isNotBlank()) {
                                    loadUrl(currentUrl)
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isCursorMode) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(
                                color = AccentCyan.copy(alpha = 0.25f),
                                radius = 18.dp.toPx(),
                                center = Offset(cursorX, cursorY)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 7.dp.toPx(),
                                center = Offset(cursorX, cursorY)
                            )
                            drawCircle(
                                color = AccentCyan,
                                radius = 9.dp.toPx(),
                                center = Offset(cursorX, cursorY),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                        }
                    }
                } else {
                    // Clean empty start screen — no pre-populated sites!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 48.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "DİZDAR BROWSER",
                            color = AccentCyan,
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Yukarıdaki adres çubuğunda OK tuşuna basarak Google'da arama yapabilir veya site adresi yazabilirsiniz.",
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "• Bir sitedeyken ★ ile kendi yer imlerinize ekleyin   • Sayfadaki M3U8/MP4 videolar otomatik yakalanır   • MENU tuşuyla üst çubuğa dönün",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // User's Own Bookmarks Overlay (Empty until user adds their own!)
        if (showBookmarksOverlay) {
            BookmarksOverlay(
                bookmarks = bookmarks,
                onOpenUrl = { url -> navigateTo(url) },
                onDeleteBookmark = { bm ->
                    val updated = bookmarks.filterNot { it.url == bm.url }
                    bookmarks = updated
                    BrowserPrefs.saveBookmarks(context, updated)
                },
                onDismiss = { showBookmarksOverlay = false }
            )
        }

        // BrowseHere-style Automatic Side Prompt when a video/M3U stream is caught
        if (showSideStreamPrompt && detectedStreams.isNotEmpty() && activePlayerStream == null && !showStreamsOverlay) {
            val latestStream = detectedStreams.first()
            val playBtnFocus = remember { FocusRequester() }
            LaunchedEffect(latestStream.url) {
                delay(120)
                try { playBtnFocus.requestFocus() } catch (_: Exception) {}
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .width(290.dp)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xF2080B11),
                border = BorderStroke(1.5.dp, AccentCyan)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "▶ VİDEO AKIŞI YAKALANDI",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "${latestStream.type} • ${latestStream.title.ifBlank { "Yayın" }}",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "İsterseniz reklamsız tam ekran oynatıcıda açın, isterseniz sitedeki oynatıcıdan devam edin.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )

                    OverlaySmallButton(
                        text = "▶ Sadece Videoyu Oynat",
                        highlight = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(playBtnFocus),
                        onClick = {
                            showSideStreamPrompt = false
                            activePlayerStream = latestStream
                        }
                    )
                    OverlaySmallButton(
                        text = "🌐 Siteden Devam Et",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            showSideStreamPrompt = false
                            dismissedSidePromptForUrl = currentUrl
                            activateCursorMode()
                        }
                    )
                    if (detectedStreams.size > 1) {
                        OverlaySmallButton(
                            text = "📋 Tüm Yayınlar (${detectedStreams.size})",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                showSideStreamPrompt = false
                                showStreamsOverlay = true
                            }
                        )
                    }
                }
            }
        }

        // WebView Native In-Page Fullscreen Video Support (Hybrid: D-pad Seek/Play + Double-OK Exit + Up/Down Virtual Mouse!)
        val fsView = customFullscreenView
        if (fsView != null) {
            val fsFocusRequester = remember { FocusRequester() }
            var fsSize by remember { mutableStateOf(IntSize(1920, 1080)) }
            var fsCursorX by remember { mutableStateOf(960f) }
            var fsCursorY by remember { mutableStateOf(540f) }
            var showFsCursor by remember { mutableStateOf(false) }
            var fsCursorActivityNonce by remember { mutableStateOf(0) }
            var fsHudText by remember { mutableStateOf<String?>(null) }
            var fsHudNonce by remember { mutableStateOf(0) }
            var lastFsOkMs by remember { mutableStateOf(0L) }

            fun formatFsSec(sec: Int): String {
                val s = sec.coerceAtLeast(0)
                val h = s / 3600
                val m = (s % 3600) / 60
                val r = s % 60
                return if (h > 0) String.format("%d:%02d:%02d", h, m, r) else String.format("%02d:%02d", m, r)
            }

            fun sendFsVideoControl(action: String, fallbackKeyCode: Int? = null) {
                val wv = webViewRef ?: return
                val js = """
                    (function(){
                      function findVideos(doc){
                        var list = [];
                        try {
                          var vs = doc.querySelectorAll('video');
                          for (var i=0; i<vs.length; i++) list.push(vs[i]);
                          var ifr = doc.querySelectorAll('iframe');
                          for (var j=0; j<ifr.length; j++){
                            try { if (ifr[j].contentDocument) list = list.concat(findVideos(ifr[j].contentDocument)); } catch(e){}
                          }
                        } catch(e){}
                        return list;
                      }
                      var vids = findVideos(document);
                      var v = null;
                      for (var i=0; i<vids.length; i++){ if (!vids[i].paused || vids[i].readyState > 0) { v = vids[i]; break; } }
                      if (!v && vids.length > 0) v = vids[0];
                      if (!v) return "NONE";
                      var act = "$action";
                      if (act === "seek_fwd") {
                        var dur = isFinite(v.duration) ? v.duration : (v.currentTime + 60);
                        v.currentTime = Math.min(dur, v.currentTime + 10);
                      } else if (act === "seek_back") {
                        v.currentTime = Math.max(0, v.currentTime - 10);
                      } else if (act === "toggle") {
                        if (v.paused) { try { v.play(); } catch(e){} } else { try { v.pause(); } catch(e){} }
                      }
                      var cur = Math.floor(v.currentTime || 0);
                      var total = isFinite(v.duration) ? Math.floor(v.duration) : 0;
                      return "OK|" + (v.paused ? "1" : "0") + "|" + cur + "|" + total;
                    })();
                """.trimIndent()
                wv.evaluateJavascript(js) { raw ->
                    val cleaned = raw?.trim()?.removeSurrounding("\"") ?: "NONE"
                    if (cleaned.startsWith("OK|")) {
                        val parts = cleaned.split("|")
                        val paused = parts.getOrNull(1) == "1"
                        val cur = parts.getOrNull(2)?.toIntOrNull() ?: 0
                        val total = parts.getOrNull(3)?.toIntOrNull() ?: 0
                        val timeStr = if (total > 0) "${formatFsSec(cur)} / ${formatFsSec(total)}" else formatFsSec(cur)
                        fsHudText = when (action) {
                            "seek_fwd" -> "⏩ +10 sn  •  $timeStr"
                            "seek_back" -> "⏪ -10 sn  •  $timeStr"
                            else -> if (paused) "⏸ Duraklatıldı  •  $timeStr" else "▶ Oynatılıyor  •  $timeStr"
                        }
                        fsHudNonce++
                    } else if (fallbackKeyCode != null) {
                        try {
                            fsView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, fallbackKeyCode))
                            fsView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, fallbackKeyCode))
                        } catch (_: Exception) {}
                        fsHudText = when (action) {
                            "seek_fwd" -> "⏩ +10 sn"
                            "seek_back" -> "⏪ -10 sn"
                            else -> "⏯ Oynat / Duraklat"
                        }
                        fsHudNonce++
                    }
                }
            }

            LaunchedEffect(fsView) {
                fsHudText = "◀ -10s  •  OK Oynat/Duraklat  •  Çift OK: Çık  •  ▲▼: Fare İmleci"
                fsHudNonce++
                delay(100)
                runCatching { fsFocusRequester.requestFocus() }
            }
            LaunchedEffect(fsHudNonce) {
                if (fsHudText != null) {
                    delay(2500L)
                    fsHudText = null
                }
            }
            LaunchedEffect(fsCursorActivityNonce) {
                if (fsCursorActivityNonce > 0) {
                    showFsCursor = true
                    delay(4000L)
                    showFsCursor = false
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .onSizeChanged {
                        fsSize = it
                        if (fsCursorX > it.width || fsCursorY > it.height) {
                            fsCursorX = (it.width / 2f).coerceAtLeast(10f)
                            fsCursorY = (it.height / 2f).coerceAtLeast(10f)
                        }
                    }
                    .focusRequester(fsFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { ev ->
                        val native = ev.nativeKeyEvent
                        if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        val step = if (native.repeatCount > 3) 44f else 24f
                        val maxX = (fsSize.width - 12).coerceAtLeast(100).toFloat()
                        val maxY = (fsSize.height - 12).coerceAtLeast(100).toFloat()

                        fun sendHoverMove() {
                            try {
                                val now = SystemClock.uptimeMillis()
                                val hover = MotionEvent.obtain(now, now, MotionEvent.ACTION_HOVER_MOVE, fsCursorX, fsCursorY, 0)
                                fsView.dispatchGenericMotionEvent(hover)
                                hover.recycle()
                            } catch (_: Exception) {}
                        }

                        when (native.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                if (showFsCursor) {
                                    fsCursorX = (fsCursorX - step).coerceIn(8f, maxX)
                                    fsCursorActivityNonce++
                                    sendHoverMove()
                                } else {
                                    sendFsVideoControl("seek_back", KeyEvent.KEYCODE_DPAD_LEFT)
                                }
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                if (showFsCursor) {
                                    fsCursorX = (fsCursorX + step).coerceIn(8f, maxX)
                                    fsCursorActivityNonce++
                                    sendHoverMove()
                                } else {
                                    sendFsVideoControl("seek_fwd", KeyEvent.KEYCODE_DPAD_RIGHT)
                                }
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_REWIND -> {
                                sendFsVideoControl("seek_back", KeyEvent.KEYCODE_DPAD_LEFT)
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                                sendFsVideoControl("seek_fwd", KeyEvent.KEYCODE_DPAD_RIGHT)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_UP -> {
                                if (showFsCursor) {
                                    fsCursorY = (fsCursorY - step).coerceIn(8f, maxY)
                                }
                                fsCursorActivityNonce++
                                sendHoverMove()
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_DOWN -> {
                                if (showFsCursor) {
                                    fsCursorY = (fsCursorY + step).coerceIn(8f, maxY)
                                }
                                fsCursorActivityNonce++
                                sendHoverMove()
                                true
                            }
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                                sendFsVideoControl("toggle", KeyEvent.KEYCODE_SPACE)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                val clickNow = SystemClock.uptimeMillis()
                                val isDoubleOk = (clickNow - lastFsOkMs) in 60L..380L
                                lastFsOkMs = clickNow
                                if (isDoubleOk) {
                                    // Double-OK exits fullscreen just like mouse double-click
                                    customFullscreenCallback?.onCustomViewHidden()
                                    customFullscreenView = null
                                    customFullscreenCallback = null
                                } else if (showFsCursor) {
                                    fsCursorActivityNonce++
                                    try {
                                        val down = MotionEvent.obtain(clickNow, clickNow, MotionEvent.ACTION_DOWN, fsCursorX, fsCursorY, 0)
                                        val up = MotionEvent.obtain(clickNow, clickNow + 40, MotionEvent.ACTION_UP, fsCursorX, fsCursorY, 0)
                                        fsView.dispatchTouchEvent(down)
                                        fsView.dispatchTouchEvent(up)
                                        down.recycle()
                                        up.recycle()
                                    } catch (_: Exception) {}
                                } else {
                                    sendFsVideoControl("toggle", KeyEvent.KEYCODE_SPACE)
                                }
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                AndroidView(
                    factory = { fsView },
                    modifier = Modifier.fillMaxSize()
                )
                val hud = fsHudText
                if (hud != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xCC060A14),
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.7f))
                    ) {
                        Text(
                            text = hud,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                        )
                    }
                }
                if (showFsCursor) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color(0x5500E5FF),
                            radius = 18f,
                            center = Offset(fsCursorX, fsCursorY)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 9f,
                            center = Offset(fsCursorX, fsCursorY)
                        )
                        drawCircle(
                            color = AccentCyan,
                            radius = 9f,
                            center = Offset(fsCursorX, fsCursorY),
                            style = Stroke(width = 3f)
                        )
                    }
                }
            }
        }

        if (showStreamsOverlay) {
            DetectedStreamsOverlay(
                streams = detectedStreams.toList(),
                onPlayStream = { stream ->
                    showStreamsOverlay = false
                    activePlayerStream = stream
                },
                onLoadAsM3u = { url ->
                    showStreamsOverlay = false
                    pendingIptvUrl = url
                    showIptvOverlay = true
                },
                onDismiss = { showStreamsOverlay = false }
            )
        }

        if (showIptvOverlay) {
            IptvPanelOverlay(
                initialM3uUrl = pendingIptvUrl,
                onPlayChannel = { ch ->
                    showIptvOverlay = false
                    pendingIptvUrl = null
                    activePlayerStream = DetectedStream(url = ch.url, type = "IPTV", title = ch.name)
                },
                onDismiss = {
                    showIptvOverlay = false
                    pendingIptvUrl = null
                }
            )
        }

        val sslPrompt = pendingSslError
        if (sslPrompt != null) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = {
                    sslPrompt.first.cancel()
                    pendingSslError = null
                    activateCursorMode()
                }
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.5.dp, Color(0xFFFFAB40)),
                    modifier = Modifier.width(420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "⚠ SSL Sertifika Uyarısı",
                            color = Color(0xFFFFAB40),
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Bu sitenin güvenlik sertifikası cihaz tarafından doğrulanamadı (eski Android kök sertifikası, geçersiz sertifika veya ISP erişim yönlendirmesi olabilir).",
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = sslPrompt.second,
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ToolbarButton(
                                    text = "← Geri Dön (Güvenli)",
                                    highlight = true,
                                    onClick = {
                                        sslPrompt.first.cancel()
                                        pendingSslError = null
                                        activateCursorMode()
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                ToolbarButton(
                                    text = "⚠ Yine de Devam Et",
                                    onClick = {
                                        val host = runCatching { Uri.parse(sslPrompt.second).host?.lowercase() }.getOrNull()
                                        if (!host.isNullOrBlank()) allowedSslHosts.add(host)
                                        sslPrompt.first.proceed()
                                        pendingSslError = null
                                        activateCursorMode()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        val streamToPlay = activePlayerStream
        if (streamToPlay != null) {
            StreamPlayerOverlay(
                streamUrl = streamToPlay.url,
                title = streamToPlay.title.ifBlank { streamToPlay.type },
                referer = streamToPlay.referer,
                onClose = {
                    activePlayerStream = null
                    activateCursorMode()
                }
            )
        }
    }
}

@Composable
private fun BookmarksOverlay(
    bookmarks: List<BookmarkItem>,
    onOpenUrl: (String) -> Unit,
    onDeleteBookmark: (BookmarkItem) -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    BackHandler(enabled = true) { onDismiss() }
    LaunchedEffect(Unit) {
        delay(100)
        try { closeFocus.requestFocus() } catch (_: Exception) {}
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .fillMaxHeight(0.72f),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "YER İMLERİM (${bookmarks.size})",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium
                    )
                    OverlaySmallButton(
                        text = "Kapat",
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Henüz yer imi eklemediniz. Bir siteyi açtıktan sonra üst çubuktaki ☆ tuşuna basarak ekleyebilirsiniz.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(bookmarks.size, key = { bookmarks[it].url }) { idx ->
                            val bm = bookmarks[idx]
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SearchBarBg,
                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                        Text(bm.title, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(bm.url, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OverlaySmallButton(text = "Aç", highlight = true, onClick = { onOpenUrl(bm.url) })
                                        OverlaySmallButton(text = "Sil", onClick = { onDeleteBookmark(bm) })
                                    }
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
private fun ToolbarButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        shape = RoundedCornerShape(8.dp),
        color = when {
            isFocused -> AccentCyan
            highlight -> Color(0x3300E5FF)
            else -> SearchBarBg
        },
        border = BorderStroke(1.dp, if (isFocused || highlight) AccentCyan else Color(0x22FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (isFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1
            )
        }
    }
}
