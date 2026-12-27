package com.example.tvlauncher.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import android.webkit.CookieManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.delay

private const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

private data class VideoQualityOption(
    val id: String,
    val label: String,
    val height: Int,
    val bitrate: Int,
    val trackGroup: TrackGroup?,
    val trackIndex: Int
)

@OptIn(UnstableApi::class)
@Composable
fun StreamPlayerOverlay(
    streamUrl: String,
    title: String,
    referer: String?,
    isEnglish: Boolean = false,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val autoLabel = if (isEnglish) "Auto" else "Otomatik"

    var isBuffering by remember(streamUrl) { mutableStateOf(true) }
    var isPaused by remember(streamUrl) { mutableStateOf(false) }
    var errorMsg by remember(streamUrl) { mutableStateOf<String?>(null) }
    var showControls by remember(streamUrl) { mutableStateOf(true) }
    var showQualityMenu by remember(streamUrl) { mutableStateOf(false) }
    var interactionNonce by remember(streamUrl) { mutableStateOf(0) }

    val speedOptions = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f) }
    var currentSpeed by remember(streamUrl) { mutableStateOf(1.0f) }

    var qualityOptions by remember(streamUrl, autoLabel) {
        mutableStateOf(listOf(VideoQualityOption("auto", autoLabel, Int.MAX_VALUE, Int.MAX_VALUE, null, -1)))
    }
    var selectedQualityId by remember(streamUrl) { mutableStateOf("auto") }
    val selectedQualityLabel = qualityOptions.firstOrNull { it.id == selectedQualityId }?.label ?: autoLabel

    var currentPositionMs by remember(streamUrl) { mutableStateOf(0L) }
    var durationMs by remember(streamUrl) { mutableStateOf(0L) }

    val rootFocusRequester = remember { FocusRequester() }
    val playPauseBtnFocus = remember { FocusRequester() }
    val errorActionFocus = remember { FocusRequester() }
    val qualityMenuFocus = remember { FocusRequester() }
    val rootClickInteraction = remember { MutableInteractionSource() }

    val exoPlayer = remember(streamUrl, referer) {
        val headers = mutableMapOf<String, String>()
        if (!referer.isNullOrBlank()) {
            headers["Referer"] = referer
            runCatching {
                val uri = Uri.parse(referer)
                if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                    headers["Origin"] = "${uri.scheme}://${uri.host}"
                }
            }
        }
        // Attach cookies for streamUrl or fall back to referer cookies (required by subdomain video CDNs)
        runCatching {
            val cookie = CookieManager.getInstance().getCookie(streamUrl)
                ?: referer?.let { CookieManager.getInstance().getCookie(it) }
            if (!cookie.isNullOrBlank()) {
                headers["Cookie"] = cookie
            }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(BROWSER_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)
            .setDefaultRequestProperties(headers)

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build().apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        when (playbackState) {
                            Player.STATE_BUFFERING -> isBuffering = true
                            Player.STATE_READY -> {
                                isBuffering = false
                                errorMsg = null
                            }
                            Player.STATE_ENDED -> {
                                isBuffering = false
                                showControls = true
                                interactionNonce++
                            }
                            else -> {}
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        isPaused = !isPlaying
                    }

                    override fun onTracksChanged(tracks: Tracks) {
                        val found = mutableListOf<VideoQualityOption>()
                        val seenKeys = mutableSetOf<String>()
                        for (gIdx in 0 until tracks.groups.size) {
                            val group = tracks.groups[gIdx]
                            if (group.type == C.TRACK_TYPE_VIDEO) {
                                for (i in 0 until group.length) {
                                    if (!group.isTrackSupported(i)) continue
                                    val format = group.getTrackFormat(i)
                                    val h = format.height
                                    val br = format.bitrate.coerceAtLeast(0)
                                    if (h > 0) {
                                        val brKbps = br / 1000
                                        val dedupKey = "${h}_${brKbps / 500}"
                                        if (seenKeys.add(dedupKey)) {
                                            val label = if (brKbps > 0) "${h}p (${brKbps}k)" else "${h}p"
                                            found.add(
                                                VideoQualityOption(
                                                    id = "g${gIdx}_t${i}",
                                                    label = label,
                                                    height = h,
                                                    bitrate = br,
                                                    trackGroup = group.mediaTrackGroup,
                                                    trackIndex = i
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        val sorted = found.sortedWith(compareByDescending<VideoQualityOption> { it.height }.thenByDescending { it.bitrate })
                        qualityOptions = listOf(VideoQualityOption("auto", autoLabel, Int.MAX_VALUE, Int.MAX_VALUE, null, -1)) + sorted
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        isBuffering = false
                        errorMsg = if (isEnglish) {
                            "Built-in ExoPlayer could not open stream (${error.errorCodeName}). Try the page player or an external player."
                        } else {
                            "Yerleşik ExoPlayer akışı açamadı (${error.errorCodeName}). Sitedeki oynatıcıyı veya harici oynatıcıyı deneyebilirsiniz."
                        }
                        showControls = true
                    }
                })
                setMediaItem(MediaItem.fromUri(streamUrl))
                playWhenReady = true
                prepare()
            }
    }

    fun seekByDelta(deltaMs: Long) {
        val dur = exoPlayer.duration
        if (dur == C.TIME_UNSET || dur <= 0L || exoPlayer.isCurrentMediaItemLive) return
        val nextPos = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur)
        exoPlayer.seekTo(nextPos)
        currentPositionMs = nextPos
        interactionNonce++
    }

    // Release ExoPlayer cleanly when stream changes or overlay closes
    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    // Pause ExoPlayer on Activity ON_PAUSE / ON_STOP so audio/decoders never leak in background
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler(enabled = true) {
        if (showQualityMenu) {
            showQualityMenu = false
            interactionNonce++
        } else {
            onClose()
        }
    }

    // Poll position/duration keyed on BOTH showControls AND exoPlayer so released instances are never polled
    LaunchedEffect(showControls, exoPlayer) {
        while (showControls) {
            currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.let { if (it == C.TIME_UNSET || it < 0L) 0L else it }
            delay(500L)
        }
    }

    // Reset 6-second auto-hide timer on every key press / button interaction
    LaunchedEffect(showControls, showQualityMenu, errorMsg, interactionNonce) {
        if (showControls && !showQualityMenu && errorMsg == null) {
            delay(6000L)
            showControls = false
        }
    }

    // Focus management: error dialog > quality menu > Play/Pause (never Close!) > root Box
    LaunchedEffect(showControls, showQualityMenu, errorMsg) {
        delay(80)
        when {
            errorMsg != null -> runCatching { errorActionFocus.requestFocus() }
            showQualityMenu -> runCatching { qualityMenuFocus.requestFocus() }
            showControls -> runCatching { playPauseBtnFocus.requestFocus() }
            else -> runCatching { rootFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = rootClickInteraction, indication = null) {
                showControls = !showControls
                interactionNonce++
            }
            .focusRequester(rootFocusRequester)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    val code = ev.nativeKeyEvent.keyCode
                    if (showControls) {
                        interactionNonce++
                    }
                    when (code) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            showControls = true
                            interactionNonce++
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            seekByDelta(10_000L)
                            showControls = true
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            seekByDelta(-10_000L)
                            showControls = true
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (!showControls) {
                                seekByDelta(10_000L)
                                showControls = true
                                return@onPreviewKeyEvent true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (!showControls) {
                                seekByDelta(-10_000L)
                                showControls = true
                                return@onPreviewKeyEvent true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_MENU -> {
                            if (!showControls) {
                                showControls = true
                                interactionNonce++
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                }
                false
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isBuffering && errorMsg == null) {
            CircularProgressIndicator(
                color = AccentCyan,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (errorMsg != null) {
            Surface(
                color = Color(0xF0080B11),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0x66FF5252)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .safeDrawingPadding()
                    .padding(32.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = errorMsg ?: "",
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PlayerActionButton(
                            text = if (isEnglish) "Back to Page Player" else "Sitedeki Oynatıcıyla İzle",
                            modifier = Modifier.focusRequester(errorActionFocus),
                            onClick = onClose
                        )
                        PlayerActionButton(
                            text = if (isEnglish) "External Player (VLC/MX)" else "Harici Oynatıcı (VLC/MX)",
                            onClick = { openInExternalPlayer(context, streamUrl, isEnglish) }
                        )
                    }
                }
            }
        }

        if (showControls && errorMsg == null) {
            // Top Control Bar (responsive horizontal scroll for narrow screens)
            Surface(
                color = Color(0xCC080B11),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = title.ifBlank { if (isEnglish) "Live Stream / Video" else "Canlı Yayın / Video" },
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = streamUrl,
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        PlayerActionButton(
                            text = "-10s",
                            contentDesc = if (isEnglish) "Rewind 10 seconds" else "10 saniye geri sar",
                            onClick = { seekByDelta(-10_000L) }
                        )
                        PlayerActionButton(
                            text = if (isPaused) (if (isEnglish) "Play" else "Devam") else (if (isEnglish) "Pause" else "Duraklat"),
                            contentDesc = if (isPaused) (if (isEnglish) "Play video" else "Videoyu oynat") else (if (isEnglish) "Pause video" else "Videoyu duraklat"),
                            modifier = Modifier.focusRequester(playPauseBtnFocus),
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                interactionNonce++
                            }
                        )
                        PlayerActionButton(
                            text = "+10s",
                            contentDesc = if (isEnglish) "Forward 10 seconds" else "10 saniye ileri sar",
                            onClick = { seekByDelta(10_000L) }
                        )
                        PlayerActionButton(
                            text = formatSpeed(currentSpeed),
                            contentDesc = if (isEnglish) "Change playback speed" else "Oynatma hızını değiştir",
                            onClick = {
                                val nextIdx = (speedOptions.indexOf(currentSpeed) + 1) % speedOptions.size
                                val nextSpeed = speedOptions[nextIdx]
                                currentSpeed = nextSpeed
                                exoPlayer.setPlaybackSpeed(nextSpeed)
                                interactionNonce++
                            }
                        )
                        PlayerActionButton(
                            text = selectedQualityLabel,
                            contentDesc = if (isEnglish) "Select video quality" else "Video kalitesini seç",
                            onClick = {
                                showQualityMenu = !showQualityMenu
                                interactionNonce++
                            }
                        )
                        PlayerActionButton(
                            text = if (isEnglish) "External" else "Harici",
                            contentDesc = if (isEnglish) "Open in external player" else "Harici oynatıcıda aç",
                            onClick = {
                                interactionNonce++
                                openInExternalPlayer(context, streamUrl, isEnglish)
                            }
                        )
                        PlayerActionButton(
                            text = if (isEnglish) "Back to Page" else "Siteye Dön",
                            contentDesc = if (isEnglish) "Close player and return to page" else "Oynatıcıyı kapat ve siteye dön",
                            onClick = onClose
                        )
                    }
                }
            }

            // Bottom Interactive Seekbar (for non-live videos)
            if (durationMs > 0L) {
                Surface(
                    color = Color(0xBB080B11),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .safeDrawingPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatDuration(currentPositionMs),
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = formatDuration(durationMs),
                                color = TextSecondary,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Slider(
                            value = (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { fraction ->
                                val target = (fraction * durationMs).toLong().coerceIn(0L, durationMs)
                                currentPositionMs = target
                                exoPlayer.seekTo(target)
                                interactionNonce++
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = AccentCyan,
                                activeTrackColor = AccentCyan,
                                inactiveTrackColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { ev ->
                                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                        when (ev.nativeKeyEvent.keyCode) {
                                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                seekByDelta(10_000L)
                                                return@onPreviewKeyEvent true
                                            }
                                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                                seekByDelta(-10_000L)
                                                return@onPreviewKeyEvent true
                                            }
                                        }
                                    }
                                    false
                                }
                        )
                    }
                }
            }
        }

        // Scrollable Quality Selector Popup
        if (showQualityMenu) {
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .safeDrawingPadding()
                    .padding(end = 24.dp)
                    .width(240.dp)
                    .heightIn(max = 360.dp),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xF5080B11),
                border = BorderStroke(1.5.dp, AccentCyan)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isEnglish) "VIDEO QUALITY" else "OYNATMA KALİTESİ",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (qualityOptions.size <= 1) {
                        Text(
                            text = if (isEnglish) "Only one quality is available for this stream."
                            else "Bu yayında tek kalite seçeneği bulunuyor.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(qualityOptions.size, key = { qualityOptions[it].id }) { idx ->
                            val opt = qualityOptions[idx]
                            val isSelected = selectedQualityId == opt.id
                            PlayerActionButton(
                                text = if (isSelected) "✓ ${opt.label}" else opt.label,
                                modifier = if (idx == 0) Modifier.fillMaxWidth().focusRequester(qualityMenuFocus) else Modifier.fillMaxWidth(),
                                onClick = {
                                    selectedQualityId = opt.id
                                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                    if (opt.trackGroup != null && opt.trackIndex >= 0) {
                                        builder.addOverride(
                                            TrackSelectionOverride(opt.trackGroup, listOf(opt.trackIndex))
                                        )
                                    }
                                    exoPlayer.trackSelectionParameters = builder.build()
                                    showQualityMenu = false
                                    interactionNonce++
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "${speed.toInt()}.0x" else "${speed}x"
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%02d:%02d", m, s)
}

fun openInExternalPlayer(context: Context, url: String, isEnglish: Boolean = false) {
    if (!StreamSniffer.isSafeStreamScheme(url)) {
        Toast.makeText(
            context,
            if (isEnglish) "Unsupported stream URL scheme." else "Desteklenmeyen yayın adresi.",
            Toast.LENGTH_SHORT
        ).show()
        return
    }
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), "video/*")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val title = if (isEnglish) "Select Player" else "Oynatıcı Seçin"
        context.startActivity(Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } catch (_: Exception) {
        Toast.makeText(
            context,
            if (isEnglish) "No external video player found." else "Harici video oynatıcı bulunamadı.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
private fun PlayerActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDesc: String? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { contentDescription = contentDesc ?: text },
        shape = RoundedCornerShape(8.dp),
        color = if (isFocused) AccentCyan else SurfaceGlass,
        border = BorderStroke(1.dp, if (isFocused) AccentCyan else Color(0x33FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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
