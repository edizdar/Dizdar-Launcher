package com.example.tvlauncher.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DetectedStreamsOverlay(
    streams: List<DetectedStream>,
    isEnglish: Boolean = false,
    onPlayStream: (DetectedStream) -> Unit,
    onLoadAsM3u: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    val backdropInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }
    BackHandler(enabled = true) { onDismiss() }

    LaunchedEffect(Unit) {
        delay(100)
        runCatching { firstFocus.requestFocus() }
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
                .fillMaxWidth(0.78f)
                .fillMaxHeight(0.78f)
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
                        text = if (isEnglish) "DETECTED VIDEO / M3U STREAMS (${streams.size})"
                        else "YAKALANAN VİDEO / M3U YAYINLARI (${streams.size})",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    OverlaySmallButton(
                        text = if (isEnglish) "Close" else "Kapat",
                        contentDesc = if (isEnglish) "Close detected streams" else "Yakalanan yayınları kapat",
                        onClick = onDismiss,
                        modifier = if (streams.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (streams.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isEnglish)
                                "No M3U8 / MP4 stream detected on this page yet. Start playing a video to capture automatically."
                            else
                                "Bu sayfada henüz M3U8 / MP4 akışı yakalanmadı. Video oynatmaya başlayınca otomatik yakalanır.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(streams.size, key = { idx -> "${idx}_${streams[idx].url}" }) { idx ->
                            val item = streams[idx]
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
                                        Text(
                                            text = "${item.type}${if (item.title.isNotBlank()) " • ${item.title}" else ""}",
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text(
                                            text = item.url,
                                            color = TextPrimary,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OverlaySmallButton(
                                            text = if (isEnglish) "Play" else "Oynat",
                                            contentDesc = if (isEnglish) "Play stream" else "Yayını oynat",
                                            onClick = { onPlayStream(item) },
                                            highlight = true,
                                            modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                                        )
                                        if (item.type.contains("M3U")) {
                                            OverlaySmallButton(
                                                text = if (isEnglish) "Open List" else "Liste Aç",
                                                contentDesc = if (isEnglish) "Open as M3U playlist" else "M3U listesi olarak aç",
                                                onClick = { onLoadAsM3u(item.url) }
                                            )
                                        }
                                        OverlaySmallButton(
                                            text = if (isEnglish) "External" else "Harici",
                                            contentDesc = if (isEnglish) "Open in external player" else "Harici oynatıcıda aç",
                                            onClick = { openInExternalPlayer(context, item.url, isEnglish) }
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
fun IptvPanelOverlay(
    initialM3uUrl: String? = null,
    isEnglish: Boolean = false,
    onPlayChannel: (IptvChannel) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf(BrowserPrefs.getIptvPlaylists(context)) }
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf(initialM3uUrl ?: "") }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var pendingDeletePlaylist by remember { mutableStateOf<IptvPlaylistItem?>(null) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    val closeFocus = remember { FocusRequester() }
    val backdropInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    BackHandler(enabled = true) {
        when {
            pendingDeletePlaylist != null -> pendingDeletePlaylist = null
            channels.isNotEmpty() -> {
                channels = emptyList()
                statusText = null
            }
            else -> {
                loadJob?.cancel()
                onDismiss()
            }
        }
    }

    fun loadPlaylist(rawUrl: String) {
        val normalized = StreamSniffer.normalizeInputToUrl(rawUrl)
        loadJob?.cancel()
        loadJob = scope.launch {
            isLoading = true
            statusText = if (isEnglish) "Loading M3U playlist..." else "M3U listesi yükleniyor..."
            val res = StreamSniffer.fetchAndParseM3u(normalized)
            isLoading = false
            res.fold(
                onSuccess = { list ->
                    channels = list
                    statusText = if (isEnglish) "${list.size} channels found" else "${list.size} kanal bulundu"
                },
                onFailure = { err ->
                    statusText = if (isEnglish) "Error: ${err.localizedMessage}" else "Hata: ${err.localizedMessage}"
                }
            )
        }
    }

    LaunchedEffect(initialM3uUrl) {
        if (!initialM3uUrl.isNullOrBlank()) {
            loadPlaylist(initialM3uUrl)
        } else {
            delay(100)
            runCatching { closeFocus.requestFocus() }
        }
    }

    DisposableEffect(Unit) {
        onDispose { loadJob?.cancel() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000))
            .safeDrawingPadding()
            .imePadding()
            .clickable(interactionSource = backdropInteraction, indication = null) {
                if (pendingDeletePlaylist == null) {
                    loadJob?.cancel()
                    onDismiss()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .fillMaxHeight(0.84f)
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
                        text = if (channels.isNotEmpty()) {
                            if (isEnglish) "IPTV CHANNELS (${channels.size})" else "IPTV KANALLARI (${channels.size})"
                        } else {
                            if (isEnglish) "IPTV / M3U PLAYER" else "IPTV / M3U OYNATICI"
                        },
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (channels.isNotEmpty()) {
                            OverlaySmallButton(
                                text = if (isEnglish) "Back to Lists" else "Listelere Dön",
                                onClick = {
                                    channels = emptyList()
                                    statusText = null
                                }
                            )
                        }
                        OverlaySmallButton(
                            text = if (isEnglish) "Close" else "Kapat",
                            contentDesc = if (isEnglish) "Close IPTV panel" else "IPTV panelini kapat",
                            onClick = {
                                loadJob?.cancel()
                                onDismiss()
                            },
                            modifier = Modifier.focusRequester(closeFocus)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (statusText != null) {
                    Text(
                        text = statusText ?: "",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentCyan)
                    }
                } else if (channels.isNotEmpty()) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(channels.size, key = { idx -> "${idx}_${channels[idx].url}" }) { idx ->
                            val ch = channels[idx]
                            var isFocused by remember { mutableStateOf(false) }
                            Surface(
                                onClick = { onPlayChannel(ch) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isFocused = it.isFocused },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isFocused) AccentCyan else SurfaceGlass,
                                border = BorderStroke(1.dp, if (isFocused) AccentCyan else Color(0x1EFFFFFF))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = ch.name,
                                        color = if (isFocused) BgStart else TextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = ch.group,
                                        color = if (isFocused) BgStart.copy(alpha = 0.7f) else TextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = { Text(if (isEnglish) "List Name" else "Liste Adı", color = TextSecondary) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.weight(0.3f)
                        )
                        OutlinedTextField(
                            value = newUrl,
                            onValueChange = { newUrl = it },
                            placeholder = { Text("https://...playlist.m3u", color = TextSecondary) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.weight(0.55f)
                        )
                        OverlaySmallButton(
                            text = if (isEnglish) "Add & Open" else "Ekle & Aç",
                            highlight = true,
                            onClick = {
                                val raw = newUrl.trim()
                                if (raw.isNotBlank()) {
                                    val normalized = StreamSniffer.normalizeInputToUrl(raw)
                                    val defaultLabel = if (isEnglish) "IPTV List ${playlists.size + 1}" else "IPTV Liste ${playlists.size + 1}"
                                    val n = newName.trim().ifBlank { defaultLabel }
                                    val deduped = playlists.filterNot { it.url.equals(normalized, ignoreCase = true) } +
                                        IptvPlaylistItem(n, normalized)
                                    playlists = deduped
                                    BrowserPrefs.saveIptvPlaylists(context, deduped)
                                    newName = ""
                                    newUrl = normalized
                                    loadPlaylist(normalized)
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = if (isEnglish) "SAVED IPTV PLAYLISTS" else "KAYITLI IPTV LİSTELERİ",
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (playlists.isEmpty()) {
                        Text(
                            text = if (isEnglish)
                                "No saved M3U playlists yet. Add an .m3u / .m3u8 URL above or open one from detected streams."
                            else
                                "Henüz kayıtlı M3U listeniz yok. Yukarıdan bir .m3u / .m3u8 adresi ekleyebilir veya tarayıcıda yakalanan yayınlardan açabilirsiniz.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(playlists.size, key = { idx -> "${idx}_${playlists[idx].url}" }) { idx ->
                                val pl = playlists[idx]
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SurfaceGlass,
                                    border = BorderStroke(1.dp, Color(0x1EFFFFFF)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(pl.name, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(pl.url, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OverlaySmallButton(
                                                text = if (isEnglish) "Open" else "Aç",
                                                highlight = true,
                                                onClick = { loadPlaylist(pl.url) }
                                            )
                                            OverlaySmallButton(
                                                text = if (isEnglish) "Delete" else "Sil",
                                                onClick = { pendingDeletePlaylist = pl }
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

    val toDelete = pendingDeletePlaylist
    if (toDelete != null) {
        ConfirmActionDialog(
            title = if (isEnglish) "Delete IPTV Playlist?" else "IPTV Listesi Silinsin mi?",
            message = if (isEnglish)
                "Remove \"${toDelete.name}\" from saved IPTV playlists?"
            else
                "\"${toDelete.name}\" kayıtlı IPTV listelerinden silinsin mi?",
            confirmText = if (isEnglish) "Delete" else "Sil",
            cancelText = if (isEnglish) "Cancel" else "İptal",
            destructive = true,
            onConfirm = {
                val updated = playlists.filterNot { it.url.equals(toDelete.url, ignoreCase = true) }
                playlists = updated
                BrowserPrefs.saveIptvPlaylists(context, updated)
                pendingDeletePlaylist = null
            },
            onDismiss = { pendingDeletePlaylist = null }
        )
    }
}

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    destructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { cancelFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.5.dp, if (destructive) Color(0xFFFF5252) else AccentCyan),
            modifier = Modifier.widthIn(min = 300.dp, max = 440.dp)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    color = if (destructive) Color(0xFFFF8A80) else AccentCyan,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = message,
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OverlaySmallButton(
                        text = cancelText,
                        highlight = true,
                        modifier = Modifier.weight(1f).focusRequester(cancelFocus),
                        onClick = onDismiss
                    )
                    OverlaySmallButton(
                        text = confirmText,
                        modifier = Modifier.weight(1f),
                        onClick = onConfirm
                    )
                }
            }
        }
    }
}

@Composable
fun OverlaySmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (isFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
