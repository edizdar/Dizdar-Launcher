package com.example.tvlauncher.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

private data class PendingApkRequest(
    val url: String,
    val fileName: String,
    val contentDisposition: String?,
    val mimeType: String?,
    val referer: String?
)

class TvBrowserActivity : ComponentActivity() {

    private var incomingUrlState by mutableStateOf<String?>(null)
    private var incomingIntentNonce by mutableStateOf(0)
    private var isEnglishState by mutableStateOf(false)

    private fun extractUrlFromIntent(intent: Intent?): String? {
        val extra = intent?.getStringExtra("initial_url")?.trim()
        if (!extra.isNullOrBlank() && StreamSniffer.isSafeHttpUrl(extra)) return extra
        val data = intent?.dataString?.trim()
        if (!data.isNullOrBlank() && StreamSniffer.isSafeHttpUrl(data)) return data
        return null
    }

    private fun resolveIsEnglish(intent: Intent?): Boolean {
        if (intent != null && intent.hasExtra("is_english")) {
            val v = intent.getBooleanExtra("is_english", false)
            BrowserPrefs.saveEnglishPref(this, v)
            return v
        }
        return BrowserPrefs.getSavedEnglishPref(this) ?: (Locale.getDefault().language != "tr")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Multi-process WebView fix: set distinct data directory suffix BEFORE any WebView class loads
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { WebView.setDataDirectorySuffix("browser") }
        }
        super.onCreate(savedInstanceState)

        // Honor any wipe requested while browser was removed from the main launcher process
        if (BrowserPrefs.consumePendingWipe(this)) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
            }
        }

        isEnglishState = resolveIsEnglish(intent)
        incomingUrlState = extractUrlFromIntent(intent)
        incomingIntentNonce++

        setContent {
            TvLauncherTheme {
                TvBrowserScreen(
                    initialUrl = incomingUrlState,
                    intentNonce = incomingIntentNonce,
                    isEnglish = isEnglishState,
                    onCloseBrowser = { finishAndRemoveTask() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isEnglishState = resolveIsEnglish(intent)
        val url = extractUrlFromIntent(intent)
        if (!url.isNullOrBlank()) {
            incomingUrlState = url
            incomingIntentNonce++
        }
    }
}

private fun destroyWebViewSafely(wv: WebView?) {
    if (wv == null) return
    runCatching {
        wv.stopLoading()
        wv.setDownloadListener(null)
        wv.webChromeClient = null
        wv.webViewClient = WebViewClient()
        wv.loadUrl("about:blank")
        wv.clearHistory()
        wv.removeAllViews()
        wv.destroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TvBrowserScreen(
    initialUrl: String? = null,
    intentNonce: Int = 0,
    isEnglish: Boolean = false,
    onCloseBrowser: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current.density.coerceAtLeast(1f)
    val scope = rememberCoroutineScope()

    var hasLoadedAnyPage by remember { mutableStateOf(false) }
    var addressText by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf("") }
    var currentTitle by remember { mutableStateOf("Dizdar Browser") }
    var loadProgress by remember { mutableStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var addressEditTextRef by remember { mutableStateOf<EditText?>(null) }

    // Thread-safe snapshots read by WebViewClient.shouldInterceptRequest (background IO thread)
    val currentUrlRef = remember { AtomicReference("") }
    val currentTitleRef = remember { AtomicReference("Dizdar Browser") }
    LaunchedEffect(currentUrl) { currentUrlRef.set(currentUrl) }
    LaunchedEffect(currentTitle) { currentTitleRef.set(currentTitle) }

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
    var pendingApkDownload by remember { mutableStateOf<PendingApkRequest?>(null) }
    var pendingSslError by remember { mutableStateOf<Pair<SslErrorHandler, String>?>(null) }
    val allowedSslHosts = remember { mutableStateSetOf<String>() }
    var showClearConfirm by remember { mutableStateOf(false) }
    var pendingDeleteBookmark by remember { mutableStateOf<BookmarkItem?>(null) }

    var isCursorMode by remember { mutableStateOf(false) }
    var webAreaSize by remember { mutableStateOf(IntSize(1280, 640)) }
    var cursorX by remember { mutableStateOf(640f) }
    var cursorY by remember { mutableStateOf(300f) }

    val addressBarFocus = remember { FocusRequester() }
    val isCurrentBookmarked = currentUrl.isNotBlank() && bookmarks.any { it.url.equals(currentUrl, ignoreCase = true) }

    val anyModalOpen = showBookmarksOverlay ||
        showStreamsOverlay ||
        showIptvOverlay ||
        activePlayerStream != null ||
        customFullscreenView != null ||
        pendingSslError != null ||
        pendingApkDownload != null ||
        showClearConfirm ||
        pendingDeleteBookmark != null

    // Sync WebView focusability & clear toolbar focus glow when entering virtual cursor mode
    LaunchedEffect(isCursorMode, webViewRef) {
        val wv = webViewRef
        if (isCursorMode) {
            focusManager.clearFocus(force = true)
            addressEditTextRef?.clearFocus()
            wv?.isFocusable = false
            wv?.isFocusableInTouchMode = false
        } else {
            wv?.isFocusable = true
            wv?.isFocusableInTouchMode = true
        }
    }

    // Forward Activity ON_PAUSE / ON_RESUME to WebView so media/JS never run in background
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE -> wv.onPause()
                Lifecycle.Event.ON_RESUME -> if (activePlayerStream == null) wv.onResume()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            destroyWebViewSafely(webViewRef)
            webViewRef = null
        }
    }

    fun hideKeyboard() {
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val token = addressEditTextRef?.windowToken ?: webViewRef?.windowToken
            if (token != null) imm?.hideSoftInputFromWindow(token, 0)
        }
    }

    fun activateCursorMode() {
        if (!hasLoadedAnyPage) return
        hideKeyboard()
        addressEditTextRef?.clearFocus()
        focusManager.clearFocus(force = true)
        isCursorMode = true
    }

    fun requestDownloadConfirmation(url: String, contentDisposition: String?, mimeType: String?, referer: String?) {
        val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .let { if (!it.endsWith(".apk", ignoreCase = true) && url.contains(".apk", ignoreCase = true)) "$it.apk" else it }
        val fileName = BrowserDownloader.sanitizeFileName(guessed)
        isCursorMode = false
        pendingApkDownload = PendingApkRequest(
            url = url,
            fileName = fileName,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            referer = referer
        )
    }

    fun executeConfirmedDownload(req: PendingApkRequest) {
        scope.launch {
            downloadStatus = if (isEnglish) "Downloading: ${req.fileName} (0%)" else "İndiriliyor: ${req.fileName} (0%)"
            val res = BrowserDownloader.downloadFile(
                context = context,
                urlStr = req.url,
                suggestedName = req.fileName,
                referer = req.referer
            ) { pct ->
                downloadStatus = if (isEnglish) "Downloading: ${req.fileName} ($pct%)" else "İndiriliyor: ${req.fileName} ($pct%)"
            }
            res.fold(
                onSuccess = { file ->
                    downloadStatus = null
                    if (file.name.endsWith(".apk", ignoreCase = true)) {
                        Toast.makeText(
                            context,
                            if (isEnglish) "APK downloaded, opening installer..." else "APK indirildi, kurulum açılıyor...",
                            Toast.LENGTH_SHORT
                        ).show()
                        BrowserDownloader.installApk(context, file).onFailure { err ->
                            val msg = if (err is InstallPermissionRequiredException) {
                                if (isEnglish) "Please allow 'Install unknown apps' for Dizdar Launcher, then retry."
                                else "Lütfen Dizdar Launcher için 'Bilinmeyen uygulama yükleme' iznini açın."
                            } else {
                                if (isEnglish) "Could not open installer: ${err.localizedMessage}"
                                else "Kurulum açılamadı: ${err.localizedMessage}"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(
                            context,
                            if (isEnglish) "Downloaded: ${file.name}" else "Dosya indirildi: ${file.name}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                onFailure = { err ->
                    downloadStatus = null
                    Toast.makeText(
                        context,
                        if (isEnglish) "Download failed: ${err.localizedMessage}" else "İndirme hatası: ${err.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }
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

        val isDirectApk = targetUrl.substringBefore('?').endsWith(".apk", ignoreCase = true)
        if (isDirectApk) {
            requestDownloadConfirmation(targetUrl, null, "application/vnd.android.package-archive", targetUrl)
            return
        }

        val alreadyMounted = hasLoadedAnyPage
        hasLoadedAnyPage = true
        isCursorMode = true
        // Load directly ONLY if WebView is already mounted; otherwise AndroidView factory loads `currentUrl` once
        if (alreadyMounted) {
            webViewRef?.loadUrl(targetUrl)
        }
    }

    fun goHomeBlank() {
        hideKeyboard()
        destroyWebViewSafely(webViewRef)
        webViewRef = null
        detectedStreams.clear()
        showSideStreamPrompt = false
        dismissedSidePromptForUrl = ""
        currentUrl = ""
        currentTitle = "Dizdar Browser"
        addressText = ""
        addressEditTextRef?.setText("")
        isCursorMode = false
        hasLoadedAnyPage = false
        addressEditTextRef?.requestFocus()
    }

    fun performFullWipe() {
        hideKeyboard()
        destroyWebViewSafely(webViewRef)
        webViewRef = null
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
        }
        detectedStreams.clear()
        showSideStreamPrompt = false
        dismissedSidePromptForUrl = ""
        hasLoadedAnyPage = false
        isCursorMode = false
        currentUrl = ""
        currentTitle = "Dizdar Browser"
        addressText = ""
        addressEditTextRef?.setText("")
        Toast.makeText(
            context,
            if (isEnglish) "History, cookies, and cache cleared." else "Geçmiş, çerezler ve önbellek tamamen temizlendi.",
            Toast.LENGTH_LONG
        ).show()
    }

    // Handle initial or onNewIntent URL cleanly (never double-downloads direct APKs)
    LaunchedEffect(initialUrl, intentNonce) {
        delay(200)
        if (!initialUrl.isNullOrBlank()) {
            val targetUrl = StreamSniffer.normalizeInputToUrl(initialUrl)
            addressText = targetUrl
            addressEditTextRef?.setText(targetUrl)
            currentUrl = targetUrl
            val isDirectApk = targetUrl.substringBefore('?').endsWith(".apk", ignoreCase = true)
            if (isDirectApk) {
                // Do NOT set hasLoadedAnyPage = true so WebView does not load & double-download the same APK
                requestDownloadConfirmation(targetUrl, null, "application/vnd.android.package-archive", targetUrl)
            } else {
                val alreadyMounted = hasLoadedAnyPage
                hasLoadedAnyPage = true
                isCursorMode = true
                if (alreadyMounted) {
                    webViewRef?.loadUrl(targetUrl)
                }
            }
        } else if (!hasLoadedAnyPage) {
            runCatching { addressEditTextRef?.requestFocus() }
        }
    }

    LaunchedEffect(showSideStreamPrompt) {
        if (showSideStreamPrompt) {
            delay(12_000L)
            showSideStreamPrompt = false
        }
    }

    // Pause WebView media & network timers while built-in ExoPlayer is playing
    LaunchedEffect(activePlayerStream) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (activePlayerStream != null) {
            runCatching {
                wv.evaluateJavascript(
                    "(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){try{m[i].pause();m[i].muted=true;}catch(e){}}})();",
                    null
                )
            }
            wv.onPause()
            wv.pauseTimers()
        } else {
            wv.resumeTimers()
            wv.onResume()
            runCatching {
                wv.evaluateJavascript(
                    "(function(){var m=document.querySelectorAll('video,audio');for(var i=0;i<m.length;i++){try{m[i].muted=false;}catch(e){}}})();",
                    null
                )
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showClearConfirm -> showClearConfirm = false
            pendingDeleteBookmark != null -> pendingDeleteBookmark = null
            pendingApkDownload != null -> pendingApkDownload = null
            pendingSslError != null -> {
                pendingSslError?.first?.cancel()
                pendingSslError = null
            }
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
            .safeDrawingPadding()
            .imePadding()
            .onPreviewKeyEvent { keyEvent ->
                if (!hasLoadedAnyPage || anyModalOpen || showSideStreamPrompt) {
                    return@onPreviewKeyEvent false
                }
                val native = keyEvent.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false

                if (!isCursorMode) {
                    // When in native WebView focus mode, MENU returns to address bar cleanly
                    if (native.keyCode == KeyEvent.KEYCODE_MENU) {
                        addressEditTextRef?.requestFocus()
                        return@onPreviewKeyEvent true
                    }
                    if (native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && addressEditTextRef?.hasFocus() == true) {
                        activateCursorMode()
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                // Density-scaled virtual cursor movement speed (dp -> px)
                val step = (if (native.repeatCount > 3) 28f else 15f) * density
                val edgePad = 8f * density
                val topExitThreshold = 20f * density
                val scrollStepPx = (90f * density).toInt()
                val maxX = (webAreaSize.width - edgePad).coerceAtLeast(100f)
                val maxY = (webAreaSize.height - edgePad).coerceAtLeast(100f)

                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        cursorX = (cursorX - step).coerceIn(edgePad, maxX)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        cursorX = (cursorX + step).coerceIn(edgePad, maxX)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (cursorY <= topExitThreshold) {
                            val wv = webViewRef
                            if (wv != null && wv.scrollY > 0) {
                                wv.scrollBy(0, -scrollStepPx)
                            } else {
                                isCursorMode = false
                                addressEditTextRef?.requestFocus()
                            }
                        } else {
                            cursorY = (cursorY - step).coerceIn(edgePad, maxY)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (cursorY >= maxY - topExitThreshold) {
                            webViewRef?.scrollBy(0, scrollStepPx)
                        } else {
                            cursorY = (cursorY + step).coerceIn(edgePad, maxY)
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

                            val cssX = (cursorX / density).toInt()
                            val cssY = (cursorY / density).toInt()
                            if (isDoubleOk) {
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
                            } else {
                                // If user clicked an editable text input, unlock WebView focus & show IME
                                wv.evaluateJavascript(
                                    """
                                    (function(){
                                      var el = document.elementFromPoint($cssX, $cssY);
                                      var ae = document.activeElement;
                                      function isEditable(n){
                                        if (!n) return false;
                                        var t = (n.tagName || '').toUpperCase();
                                        if (t === 'TEXTAREA' || n.isContentEditable) return true;
                                        if (t === 'INPUT') {
                                          var tp = (n.type || 'text').toLowerCase();
                                          return ['button','submit','reset','checkbox','radio','range','color','hidden','image'].indexOf(tp) === -1;
                                        }
                                        return false;
                                      }
                                      return (isEditable(el) || isEditable(ae)) ? "EDIT" : "NO";
                                    })();
                                    """.trimIndent()
                                ) { raw ->
                                    if (raw?.contains("EDIT") == true) {
                                        isCursorMode = false
                                        wv.isFocusable = true
                                        wv.isFocusableInTouchMode = true
                                        wv.requestFocus()
                                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                        imm?.showSoftInput(wv, InputMethodManager.SHOW_IMPLICIT)
                                    }
                                }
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = !anyModalOpen }
        ) {
            BrowserTopToolbar(
                isEnglish = isEnglish,
                isCursorMode = isCursorMode,
                hasLoadedAnyPage = hasLoadedAnyPage,
                isCurrentBookmarked = isCurrentBookmarked,
                bookmarksCount = bookmarks.size,
                detectedStreamsCount = detectedStreams.size,
                addressBarFocus = addressBarFocus,
                onEditTextCreated = { addressEditTextRef = it },
                onBack = { webViewRef?.let { if (it.canGoBack()) it.goBack() } },
                onForward = { webViewRef?.let { if (it.canGoForward()) it.goForward() } },
                onReload = { webViewRef?.reload() },
                onHome = { goHomeBlank() },
                onToggleCursor = {
                    if (hasLoadedAnyPage) {
                        if (isCursorMode) {
                            isCursorMode = false
                            addressEditTextRef?.requestFocus()
                        } else {
                            activateCursorMode()
                        }
                    }
                },
                onAddressChanged = { addressText = it },
                onNavigate = { navigateTo(it) },
                onClearAddress = {
                    addressText = ""
                    addressEditTextRef?.let { et ->
                        et.setText("")
                        et.requestFocus()
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        imm?.showSoftInput(et, InputMethodManager.SHOW_IMPLICIT)
                    }
                },
                onGoClick = {
                    val q = addressEditTextRef?.text?.toString() ?: addressText
                    addressText = q
                    navigateTo(q)
                },
                onToggleBookmark = {
                    if (currentUrl.isNotBlank()) {
                        val wasBookmarked = isCurrentBookmarked
                        val updated = if (wasBookmarked) {
                            bookmarks.filterNot { it.url.equals(currentUrl, ignoreCase = true) }
                        } else {
                            bookmarks + BookmarkItem(currentTitle.ifBlank { currentUrl }, currentUrl)
                        }
                        bookmarks = updated
                        BrowserPrefs.saveBookmarks(context, updated)
                        Toast.makeText(
                            context,
                            if (wasBookmarked) {
                                if (isEnglish) "Removed from bookmarks" else "Yer imlerinden çıkarıldı"
                            } else {
                                if (isEnglish) "Added to bookmarks" else "Yer imlerine eklendi"
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            if (isEnglish) "Open a website first to bookmark it." else "Önce bir site açın, sonra yer imlerine ekleyin.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onOpenBookmarks = {
                    isCursorMode = false
                    showBookmarksOverlay = true
                },
                onOpenStreams = {
                    isCursorMode = false
                    showStreamsOverlay = true
                },
                onOpenIptv = {
                    isCursorMode = false
                    pendingIptvUrl = null
                    showIptvOverlay = true
                },
                onRequestWipe = {
                    isCursorMode = false
                    showClearConfirm = true
                },
                onClose = onCloseBrowser,
                onActivateCursor = { activateCursorMode() }
            )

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

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .onSizeChanged { webAreaSize = it }
            ) {
                if (hasLoadedAnyPage) {
                    BrowserWebContent(
                        initialLoadUrl = currentUrl,
                        isEnglish = isEnglish,
                        isCursorMode = isCursorMode,
                        cursorX = cursorX,
                        cursorY = cursorY,
                        currentUrlRef = currentUrlRef,
                        currentTitleRef = currentTitleRef,
                        onWebViewCreated = { webViewRef = it },
                        onWebViewReleased = { released ->
                            destroyWebViewSafely(released)
                            if (webViewRef === released) webViewRef = null
                        },
                        onProgressChanged = { loadProgress = it },
                        onTitleReceived = { currentTitle = it },
                        onMainFrameUrlChanged = { url ->
                            currentUrl = url
                            addressText = url
                            addressEditTextRef?.setText(url)
                        },
                        onMainFrameStarted = {
                            detectedStreams.clear()
                            showSideStreamPrompt = false
                            dismissedSidePromptForUrl = ""
                        },
                        onStreamDetected = { stream ->
                            if (detectedStreams.none { it.url == stream.url }) {
                                if (detectedStreams.size >= StreamSniffer.MAX_DETECTED_STREAMS) {
                                    detectedStreams.removeAt(detectedStreams.lastIndex)
                                }
                                detectedStreams.add(0, stream)
                                if (dismissedSidePromptForUrl != currentUrl &&
                                    activePlayerStream == null &&
                                    !showStreamsOverlay &&
                                    !showIptvOverlay &&
                                    customFullscreenView == null
                                ) {
                                    showSideStreamPrompt = true
                                }
                            }
                        },
                        onOpenIptvUrl = { url ->
                            pendingIptvUrl = url
                            showIptvOverlay = true
                            isCursorMode = false
                        },
                        onDownloadRequested = { url, disp, mime ->
                            requestDownloadConfirmation(url, disp, mime, currentUrl)
                        },
                        onShowCustomView = { view, cb ->
                            if (customFullscreenView != null && customFullscreenView !== view) {
                                runCatching { customFullscreenCallback?.onCustomViewHidden() }
                            }
                            customFullscreenView = view
                            customFullscreenCallback = cb
                            showSideStreamPrompt = false
                        },
                        onHideCustomView = {
                            customFullscreenView = null
                            customFullscreenCallback = null
                        },
                        onSslError = { handler, errUrl ->
                            val host = runCatching { Uri.parse(errUrl).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
                            if (host.isNotBlank() && allowedSslHosts.contains(host)) {
                                handler.proceed()
                            } else {
                                isCursorMode = false
                                pendingSslError = handler to errUrl
                            }
                        }
                    )
                } else {
                    BrowserStartScreen(isEnglish = isEnglish)
                }
            }
        }

        if (showBookmarksOverlay) {
            BookmarksOverlay(
                bookmarks = bookmarks,
                isEnglish = isEnglish,
                onOpenUrl = { url -> navigateTo(url) },
                onRequestDeleteBookmark = { bm -> pendingDeleteBookmark = bm },
                onDismiss = { showBookmarksOverlay = false }
            )
        }

        if (showSideStreamPrompt && detectedStreams.isNotEmpty() && activePlayerStream == null && !showStreamsOverlay) {
            SideStreamPromptCard(
                latestStream = detectedStreams.first(),
                totalCount = detectedStreams.size,
                isEnglish = isEnglish,
                onPlay = {
                    showSideStreamPrompt = false
                    activePlayerStream = detectedStreams.firstOrNull()
                },
                onContinuePage = {
                    showSideStreamPrompt = false
                    dismissedSidePromptForUrl = currentUrl
                    activateCursorMode()
                },
                onShowAll = {
                    showSideStreamPrompt = false
                    showStreamsOverlay = true
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
            )
        }

        val fsView = customFullscreenView
        if (fsView != null) {
            BrowserFullscreenVideoOverlay(
                fsView = fsView,
                webView = webViewRef,
                isEnglish = isEnglish,
                onExitFullscreen = {
                    customFullscreenCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customFullscreenCallback = null
                }
            )
        }

        if (showStreamsOverlay) {
            DetectedStreamsOverlay(
                streams = detectedStreams.toList(),
                isEnglish = isEnglish,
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
                isEnglish = isEnglish,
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

        val apkReq = pendingApkDownload
        if (apkReq != null) {
            ConfirmActionDialog(
                title = if (isEnglish) "Confirm File Download" else "Dosya İndirme Onayı",
                message = if (isEnglish) {
                    "Download \"${apkReq.fileName}\" from:\n${apkReq.url}\n\nOnly download APK files from sources you trust."
                } else {
                    "\"${apkReq.fileName}\" dosyasını indirmek istiyor musunuz?\n${apkReq.url}\n\nYalnızca güvendiğiniz kaynaklardan APK indirin."
                },
                confirmText = if (isEnglish) "Download" else "İndir",
                cancelText = if (isEnglish) "Cancel" else "İptal",
                destructive = false,
                onConfirm = {
                    pendingApkDownload = null
                    executeConfirmedDownload(apkReq)
                },
                onDismiss = { pendingApkDownload = null }
            )
        }

        val sslPair = pendingSslError
        if (sslPair != null) {
            val (sslHandler, sslUrl) = sslPair
            SslWarningDialog(
                blockedUrl = sslUrl,
                isEnglish = isEnglish,
                onProceed = {
                    val host = runCatching { Uri.parse(sslUrl).host?.lowercase(Locale.US) }.getOrNull().orEmpty()
                    if (host.isNotBlank()) allowedSslHosts.add(host)
                    sslHandler.proceed()
                    pendingSslError = null
                    if (hasLoadedAnyPage) activateCursorMode()
                },
                onDismiss = {
                    sslHandler.cancel()
                    pendingSslError = null
                    if (hasLoadedAnyPage) activateCursorMode()
                }
            )
        }

        if (showClearConfirm) {
            ConfirmActionDialog(
                title = if (isEnglish) "Clear Browser Data?" else "Tarayıcı Verileri Temizlensin mi?",
                message = if (isEnglish) {
                    "This will permanently delete your browsing history, cookies, site logins, and cache."
                } else {
                    "Geçmiş, çerezler, açık oturumlar ve önbellek tamamen silinecek."
                },
                confirmText = if (isEnglish) "Clear All" else "Temizle",
                cancelText = if (isEnglish) "Cancel" else "İptal",
                destructive = true,
                onConfirm = {
                    showClearConfirm = false
                    performFullWipe()
                },
                onDismiss = { showClearConfirm = false }
            )
        }

        val bmToDelete = pendingDeleteBookmark
        if (bmToDelete != null) {
            ConfirmActionDialog(
                title = if (isEnglish) "Delete Bookmark?" else "Yer İmi Silinsin mi?",
                message = if (isEnglish) {
                    "Remove \"${bmToDelete.title}\" from your bookmarks?"
                } else {
                    "\"${bmToDelete.title}\" yer imlerinizden silinsin mi?"
                },
                confirmText = if (isEnglish) "Delete" else "Sil",
                cancelText = if (isEnglish) "Cancel" else "İptal",
                destructive = true,
                onConfirm = {
                    val updated = bookmarks.filterNot { it.url.equals(bmToDelete.url, ignoreCase = true) }
                    bookmarks = updated
                    BrowserPrefs.saveBookmarks(context, updated)
                    pendingDeleteBookmark = null
                },
                onDismiss = { pendingDeleteBookmark = null }
            )
        }

        val streamToPlay = activePlayerStream
        if (streamToPlay != null) {
            StreamPlayerOverlay(
                streamUrl = streamToPlay.url,
                title = streamToPlay.title.ifBlank { streamToPlay.type },
                referer = streamToPlay.referer,
                isEnglish = isEnglish,
                onClose = {
                    activePlayerStream = null
                    activateCursorMode()
                }
            )
        }
    }
}

@Composable
private fun BrowserTopToolbar(
    isEnglish: Boolean,
    isCursorMode: Boolean,
    hasLoadedAnyPage: Boolean,
    isCurrentBookmarked: Boolean,
    bookmarksCount: Int,
    detectedStreamsCount: Int,
    addressBarFocus: FocusRequester,
    onEditTextCreated: (EditText) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onToggleCursor: () -> Unit,
    onAddressChanged: (String) -> Unit,
    onNavigate: (String) -> Unit,
    onClearAddress: () -> Unit,
    onGoClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenStreams: () -> Unit,
    onOpenIptv: () -> Unit,
    onRequestWipe: () -> Unit,
    onClose: () -> Unit,
    onActivateCursor: () -> Unit
) {
    Surface(
        color = Color(0xF5080B11),
        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWideTv = maxWidth >= 900.dp
            val rowMod = if (isWideTv) {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            }
            Row(
                modifier = rowMod,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isWideTv) 4.dp else 6.dp)
            ) {
            ToolbarButton(
                text = "←",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Back" else "Geri",
                onClick = onBack
            )
            ToolbarButton(
                text = "→",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Forward" else "İleri",
                onClick = onForward
            )
            ToolbarButton(
                text = "↻",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Reload" else "Yenile",
                onClick = onReload
            )
            ToolbarButton(
                text = "⌂",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Home" else "Ana Sayfa",
                onClick = onHome
            )

            AndroidView(
                factory = { ctx ->
                    EditText(ctx).apply {
                        onEditTextCreated(this)
                        hint = if (isEnglish) {
                            "Search Google or enter URL (e.g. youtube.com)..."
                        } else {
                            "Google'da ara veya site adresi yaz (örn: youtube.com)..."
                        }
                        setHintTextColor(0xFF94A3B8.toInt())
                        setTextColor(0xFFFFFFFF.toInt())
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setSingleLine(true)
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(20, 10, 20, 10)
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

                        setOnFocusChangeListener { _, hasFocus ->
                            background = if (hasFocus) bgFocused else bgNormal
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
                                onAddressChanged(q)
                                onNavigate(q)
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
                                        onAddressChanged(q)
                                        onNavigate(q)
                                        true
                                    }
                                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                                        if (hasLoadedAnyPage) {
                                            onActivateCursor()
                                            true
                                        } else false
                                    }
                                    else -> false
                                }
                            } else false
                        }
                    }
                },
                modifier = (if (isWideTv) Modifier.weight(1f).widthIn(min = 160.dp) else Modifier.width(220.dp))
                    .height(42.dp)
                    .focusRequester(addressBarFocus)
            )

            ToolbarButton(
                text = "⌫",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Clear address" else "Adresi temizle",
                onClick = onClearAddress
            )
            ToolbarButton(
                text = if (isEnglish) "Go" else "Git",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Search or go to URL" else "Ara veya adrese git",
                highlight = true,
                onClick = onGoClick
            )
            if (hasLoadedAnyPage) {
                ToolbarButton(
                    text = if (isWideTv) {
                        if (isCursorMode) (if (isEnglish) "⊕ ON" else "⊕ AÇIK") else "⊕"
                    } else {
                        if (isCursorMode) (if (isEnglish) "Cursor: ON" else "İmleç: AÇIK") else (if (isEnglish) "Cursor" else "İmleç")
                    },
                    compact = isWideTv,
                    contentDesc = if (isEnglish) "Toggle virtual cursor mode" else "Sanal imleç modunu değiştir",
                    highlight = isCursorMode,
                    onClick = onToggleCursor
                )
            }
            if (detectedStreamsCount > 0) {
                ToolbarButton(
                    text = if (isWideTv) "▶ $detectedStreamsCount" else (if (isEnglish) "Streams ($detectedStreamsCount)" else "Yayın ($detectedStreamsCount)"),
                    compact = isWideTv,
                    contentDesc = if (isEnglish) "Open detected video streams" else "Yakalanan video yayınlarını aç",
                    highlight = true,
                    onClick = onOpenStreams
                )
            }
            ToolbarButton(
                text = if (isCurrentBookmarked) "★" else "☆",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Toggle bookmark" else "Yer imi ekle veya kaldır",
                highlight = isCurrentBookmarked,
                onClick = onToggleBookmark
            )
            ToolbarButton(
                text = if (isWideTv) {
                    if (isEnglish) "Marks ($bookmarksCount)" else "İmler ($bookmarksCount)"
                } else {
                    if (isEnglish) "Bookmarks ($bookmarksCount)" else "Yer İmleri ($bookmarksCount)"
                },
                compact = isWideTv,
                contentDesc = if (isEnglish) "Open bookmarks" else "Yer imlerini aç",
                onClick = onOpenBookmarks
            )
            ToolbarButton(
                text = "IPTV",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Open IPTV M3U player" else "IPTV M3U oynatıcıyı aç",
                onClick = onOpenIptv
            )
            ToolbarButton(
                text = if (isEnglish) "Clear" else "Temizle",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Clear browsing data" else "Tarayıcı verilerini temizle",
                onClick = onRequestWipe
            )
            ToolbarButton(
                text = "✕",
                compact = isWideTv,
                contentDesc = if (isEnglish) "Close browser" else "Tarayıcıyı kapat",
                onClick = onClose
            )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserWebContent(
    initialLoadUrl: String,
    isEnglish: Boolean,
    isCursorMode: Boolean,
    cursorX: Float,
    cursorY: Float,
    currentUrlRef: AtomicReference<String>,
    currentTitleRef: AtomicReference<String>,
    onWebViewCreated: (WebView) -> Unit,
    onWebViewReleased: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onTitleReceived: (String) -> Unit,
    onMainFrameUrlChanged: (String) -> Unit,
    onMainFrameStarted: () -> Unit,
    onStreamDetected: (DetectedStream) -> Unit,
    onOpenIptvUrl: (String) -> Unit,
    onDownloadRequested: (String, String?, String?) -> Unit,
    onShowCustomView: (View, WebChromeClient.CustomViewCallback?) -> Unit,
    onHideCustomView: () -> Unit,
    onSslError: (SslErrorHandler, String) -> Unit
) {
    val context = LocalContext.current

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                onWebViewCreated(this)
                isFocusable = !isCursorMode
                isFocusableInTouchMode = !isCursorMode
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mediaPlaybackRequiresUserGesture = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.userAgentString =
                    "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        onProgressChanged(newProgress)
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (!title.isNullOrBlank()) onTitleReceived(title)
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        if (view != null) onShowCustomView(view, callback)
                    }

                    override fun onHideCustomView() {
                        onHideCustomView()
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
                            val ref = request.requestHeaders?.get("Referer") ?: currentUrlRef.get()
                            val capturedTitle = currentTitleRef.get()
                            post {
                                onStreamDetected(
                                    DetectedStream(
                                        url = reqUrl,
                                        type = streamType,
                                        referer = ref,
                                        title = capturedTitle
                                    )
                                )
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString() ?: return true
                        val lower = url.trim().lowercase(Locale.US)
                        // Block only dangerous external schemes; allow http/https, about:blank, blob:, data: for embedded players
                        if (lower.startsWith("file:") || lower.startsWith("content:") || lower.startsWith("intent:")) {
                            return true
                        }
                        if (lower.startsWith("about:") || lower.startsWith("blob:") || lower.startsWith("data:")) {
                            return false
                        }
                        if (!StreamSniffer.isSafeHttpUrl(url)) return true
                        if (StreamSniffer.isBlockedAdUrl(url)) return true
                        if (url.lowercase(Locale.US).substringBefore('?').endsWith(".apk")) {
                            post { onDownloadRequested(url, null, "application/vnd.android.package-archive") }
                            return true
                        }
                        val streamType = StreamSniffer.classifyStreamUrl(url)
                        if (streamType == "IPTV (M3U)") {
                            post { onOpenIptvUrl(url) }
                            return true
                        }
                        if (request.isForMainFrame) {
                            post { onMainFrameUrlChanged(url) }
                        }
                        return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        if (!url.isNullOrBlank() && StreamSniffer.isSafeHttpUrl(url)) {
                            onMainFrameStarted()
                            onMainFrameUrlChanged(url)
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!url.isNullOrBlank() && StreamSniffer.isSafeHttpUrl(url)) {
                            onMainFrameUrlChanged(url)
                        }
                    }

                    override fun onReceivedSslError(
                        view: WebView?,
                        handler: SslErrorHandler?,
                        error: SslError?
                    ) {
                        if (handler == null) return
                        val errUrl = error?.url ?: currentUrlRef.get()
                        post { onSslError(handler, errUrl) }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            val desc = error?.description?.toString()
                                ?: if (isEnglish) "Connection error" else "Bağlantı hatası"
                            post {
                                Toast.makeText(
                                    context,
                                    if (isEnglish) "Failed to load page: $desc" else "Sayfa yüklenemedi: $desc",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }

                setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                    if (StreamSniffer.isSafeHttpUrl(url)) {
                        onDownloadRequested(url, contentDisposition, mimeType)
                    }
                }

                if (initialLoadUrl.isNotBlank() && StreamSniffer.isSafeHttpUrl(initialLoadUrl)) {
                    loadUrl(initialLoadUrl)
                }
            }
        },
        onRelease = { released ->
            onWebViewReleased(released)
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
}

@Composable
private fun BrowserStartScreen(isEnglish: Boolean) {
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
            text = if (isEnglish)
                "Press OK on the address bar above to search Google or enter a website URL."
            else
                "Yukarıdaki adres çubuğunda OK tuşuna basarak Google'da arama yapabilir veya site adresi yazabilirsiniz.",
            color = TextPrimary,
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isEnglish)
                "• Press ★ to save bookmarks   • M3U8/MP4 streams are detected automatically   • Press MENU to return to toolbar"
            else
                "• Bir sitedeyken ★ ile kendi yer imlerinize ekleyin   • Sayfadaki M3U8/MP4 videolar otomatik yakalanır   • MENU tuşuyla üst çubuğa dönün",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun SideStreamPromptCard(
    latestStream: DetectedStream,
    totalCount: Int,
    isEnglish: Boolean,
    onPlay: () -> Unit,
    onContinuePage: () -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val playBtnFocus = remember { FocusRequester() }
    LaunchedEffect(latestStream.url) {
        delay(120)
        runCatching { playBtnFocus.requestFocus() }
    }

    Surface(
        modifier = modifier
            .width(300.dp)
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
                text = if (isEnglish) "VIDEO STREAM DETECTED" else "VİDEO AKIŞI YAKALANDI",
                color = AccentCyan,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = "${latestStream.type} • ${latestStream.title.ifBlank { if (isEnglish) "Stream" else "Yayın" }}",
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isEnglish)
                    "Open in the ad-free built-in fullscreen player, or continue using the webpage player."
                else
                    "İsterseniz reklamsız tam ekran oynatıcıda açın, isterseniz sitedeki oynatıcıdan devam edin.",
                color = TextSecondary,
                style = MaterialTheme.typography.labelSmall
            )

            OverlaySmallButton(
                text = if (isEnglish) "Play Video Only" else "Sadece Videoyu Oynat",
                highlight = true,
                modifier = Modifier.fillMaxWidth().focusRequester(playBtnFocus),
                onClick = onPlay
            )
            OverlaySmallButton(
                text = if (isEnglish) "Continue on Page" else "Siteden Devam Et",
                modifier = Modifier.fillMaxWidth(),
                onClick = onContinuePage
            )
            if (totalCount > 1) {
                OverlaySmallButton(
                    text = if (isEnglish) "All Streams ($totalCount)" else "Tüm Yayınlar ($totalCount)",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onShowAll
                )
            }
        }
    }
}

@Composable
private fun BrowserFullscreenVideoOverlay(
    fsView: View,
    webView: WebView?,
    isEnglish: Boolean,
    onExitFullscreen: () -> Unit
) {
    val density = LocalDensity.current.density.coerceAtLeast(1f)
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
        val wv = webView ?: return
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
                    "seek_fwd" -> "+10s • $timeStr"
                    "seek_back" -> "-10s • $timeStr"
                    else -> if (paused) {
                        if (isEnglish) "Paused • $timeStr" else "Duraklatıldı • $timeStr"
                    } else {
                        if (isEnglish) "Playing • $timeStr" else "Oynatılıyor • $timeStr"
                    }
                }
                fsHudNonce++
            } else if (fallbackKeyCode != null) {
                runCatching {
                    fsView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, fallbackKeyCode))
                    fsView.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, fallbackKeyCode))
                }
                fsHudText = when (action) {
                    "seek_fwd" -> "+10s"
                    "seek_back" -> "-10s"
                    else -> if (isEnglish) "Play / Pause" else "Oynat / Duraklat"
                }
                fsHudNonce++
            }
        }
    }

    LaunchedEffect(fsView) {
        fsHudText = if (isEnglish)
            "Left/Right: Seek ±10s  •  OK: Play/Pause  •  Double OK: Exit  •  Up/Down: Cursor"
        else
            "Sol/Sağ: ±10s  •  OK: Oynat/Duraklat  •  Çift OK: Çık  •  Yukarı/Aşağı: İmleç"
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
                val step = (if (native.repeatCount > 3) 28f else 15f) * density
                val pad = 8f * density
                val maxX = (fsSize.width - pad).coerceAtLeast(100f)
                val maxY = (fsSize.height - pad).coerceAtLeast(100f)

                fun sendHoverMove() {
                    runCatching {
                        val now = SystemClock.uptimeMillis()
                        val hover = MotionEvent.obtain(now, now, MotionEvent.ACTION_HOVER_MOVE, fsCursorX, fsCursorY, 0)
                        fsView.dispatchGenericMotionEvent(hover)
                        hover.recycle()
                    }
                }

                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (showFsCursor) {
                            fsCursorX = (fsCursorX - step).coerceIn(pad, maxX)
                            fsCursorActivityNonce++
                            sendHoverMove()
                        } else {
                            sendFsVideoControl("seek_back", KeyEvent.KEYCODE_DPAD_LEFT)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (showFsCursor) {
                            fsCursorX = (fsCursorX + step).coerceIn(pad, maxX)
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
                        if (showFsCursor) fsCursorY = (fsCursorY - step).coerceIn(pad, maxY)
                        fsCursorActivityNonce++
                        sendHoverMove()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (showFsCursor) fsCursorY = (fsCursorY + step).coerceIn(pad, maxY)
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
                            onExitFullscreen()
                        } else if (showFsCursor) {
                            fsCursorActivityNonce++
                            runCatching {
                                val down = MotionEvent.obtain(clickNow, clickNow, MotionEvent.ACTION_DOWN, fsCursorX, fsCursorY, 0)
                                val up = MotionEvent.obtain(clickNow, clickNow + 40, MotionEvent.ACTION_UP, fsCursorX, fsCursorY, 0)
                                fsView.dispatchTouchEvent(down)
                                fsView.dispatchTouchEvent(up)
                                down.recycle()
                                up.recycle()
                            }
                        } else {
                            sendFsVideoControl("toggle", KeyEvent.KEYCODE_SPACE)
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        key(fsView) {
            AndroidView(
                factory = { fsView },
                modifier = Modifier.fillMaxSize()
            )
        }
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
                    radius = 16.dp.toPx(),
                    center = Offset(fsCursorX, fsCursorY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(fsCursorX, fsCursorY)
                )
                drawCircle(
                    color = AccentCyan,
                    radius = 9.dp.toPx(),
                    center = Offset(fsCursorX, fsCursorY),
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun SslWarningDialog(
    blockedUrl: String,
    isEnglish: Boolean,
    onProceed: () -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { closeFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.5.dp, Color(0xFFFFAB40)),
            modifier = Modifier.widthIn(min = 320.dp, max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isEnglish) "Connection Not Secure (SSL Warning)" else "Güvenli Olmayan Bağlantı Uyarısı",
                    color = Color(0xFFFFAB40),
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (isEnglish)
                        "This site's SSL certificate could not be verified. Do you want to continue anyway?"
                    else
                        "Bu sitenin SSL sertifikası doğrulanamadı. Yine de devam etmek istiyor musunuz?",
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    text = blockedUrl,
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ToolbarButton(
                        text = if (isEnglish) "Go Back" else "Geri Dön",
                        highlight = true,
                        modifier = Modifier.weight(1f).focusRequester(closeFocus),
                        onClick = onDismiss
                    )
                    ToolbarButton(
                        text = if (isEnglish) "Continue" else "Devam Et",
                        modifier = Modifier.weight(1f),
                        onClick = onProceed
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarksOverlay(
    bookmarks: List<BookmarkItem>,
    isEnglish: Boolean,
    onOpenUrl: (String) -> Unit,
    onRequestDeleteBookmark: (BookmarkItem) -> Unit,
    onDismiss: () -> Unit
) {
    val closeFocus = remember { FocusRequester() }
    val backdropInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    BackHandler(enabled = true) { onDismiss() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { closeFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .safeDrawingPadding()
            .clickable(interactionSource = backdropInteraction, indication = null) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .fillMaxHeight(0.75f)
                .clickable(interactionSource = cardInteraction, indication = null) {},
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
                        text = if (isEnglish) "MY BOOKMARKS (${bookmarks.size})" else "YER İMLERİM (${bookmarks.size})",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium
                    )
                    OverlaySmallButton(
                        text = if (isEnglish) "Close" else "Kapat",
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isEnglish)
                                "No bookmarks yet. Open a website and press ☆ on the top bar to save it."
                            else
                                "Henüz yer imi eklemediniz. Bir siteyi açtıktan sonra üst çubuktaki ☆ tuşuna basarak ekleyebilirsiniz.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(bookmarks.size, key = { idx -> "${idx}_${bookmarks[idx].url}" }) { idx ->
                            val bm = bookmarks[idx]
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SurfaceGlass,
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
                                        OverlaySmallButton(
                                            text = if (isEnglish) "Open" else "Aç",
                                            highlight = true,
                                            onClick = { onOpenUrl(bm.url) }
                                        )
                                        OverlaySmallButton(
                                            text = if (isEnglish) "Delete" else "Sil",
                                            onClick = { onRequestDeleteBookmark(bm) }
                                        )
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
    highlight: Boolean = false,
    compact: Boolean = false,
    contentDesc: String? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { contentDescription = contentDesc ?: text },
        shape = RoundedCornerShape(8.dp),
        color = when {
            isFocused -> AccentCyan
            highlight -> Color(0x3300E5FF)
            else -> SurfaceGlass
        },
        border = BorderStroke(1.dp, if (isFocused || highlight) AccentCyan else Color(0x22FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 7.dp else 8.dp
            ),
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
