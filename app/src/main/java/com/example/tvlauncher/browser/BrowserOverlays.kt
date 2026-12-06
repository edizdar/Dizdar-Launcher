package com.example.tvlauncher.browser

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun DetectedStreamsOverlay(
    streams: List<DetectedStream>,
    onPlayStream: (DetectedStream) -> Unit,
    onLoadAsM3u: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    BackHandler(enabled = true) { onDismiss() }

    LaunchedEffect(Unit) {
        delay(100)
        try { firstFocus.requestFocus() } catch (_: Exception) {}
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.75f)
                .fillMaxHeight(0.75f),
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
                        text = "YAKALANAN VİDEO / M3U YAYINLARI (${streams.size})",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium
                    )
                    OverlaySmallButton(
                        text = "Kapat",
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
                            text = "Bu sayfada henüz M3U8 / MP4 akışı yakalanmadı. Video oynatmaya başlayınca otomatik yakalanır.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(streams.size, key = { streams[it].url }) { idx ->
                            val item = streams[idx]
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
                                        Text(
                                            text = "${item.type} ${if (item.title.isNotBlank()) "• ${item.title}" else ""}",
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
                                            text = "▶ Oynat",
                                            onClick = { onPlayStream(item) },
                                            highlight = true,
                                            modifier = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier
                                        )
                                        if (item.type.contains("M3U")) {
                                            OverlaySmallButton(
                                                text = "Liste Aç",
                                                onClick = { onLoadAsM3u(item.url) }
                                            )
                                        }
                                        OverlaySmallButton(
                                            text = "Harici",
                                            onClick = { openInExternalPlayer(context, item.url) }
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
    val closeFocus = remember { FocusRequester() }

    BackHandler(enabled = true) {
        if (channels.isNotEmpty()) {
            channels = emptyList()
            statusText = null
        } else {
            onDismiss()
        }
    }

    fun loadPlaylist(url: String) {
        scope.launch {
            isLoading = true
            statusText = "M3U listesi yükleniyor..."
            val res = StreamSniffer.fetchAndParseM3u(url)
            isLoading = false
            res.fold(
                onSuccess = { list ->
                    channels = list
                    statusText = "${list.size} kanal bulundu"
                },
                onFailure = { err ->
                    statusText = "Hata: ${err.localizedMessage}"
                }
            )
        }
    }

    LaunchedEffect(initialM3uUrl) {
        if (!initialM3uUrl.isNullOrBlank()) {
            loadPlaylist(initialM3uUrl)
        } else {
            delay(100)
            try { closeFocus.requestFocus() } catch (_: Exception) {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xB3000000)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .fillMaxHeight(0.82f),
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
                        text = if (channels.isNotEmpty()) "IPTV KANALLARI (${channels.size})" else "IPTV / M3U OYNATICI",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (channels.isNotEmpty()) {
                            OverlaySmallButton(text = "← Listelere Dön", onClick = { channels = emptyList() })
                        }
                        OverlaySmallButton(
                            text = "Kapat",
                            onClick = onDismiss,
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
                        items(channels.size) { idx ->
                            val ch = channels[idx]
                            var isFocused by remember { mutableStateOf(false) }
                            Surface(
                                onClick = { onPlayChannel(ch) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { isFocused = it.isFocused },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isFocused) AccentCyan else SearchBarBg,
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
                                        text = "▶ ${ch.name}",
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
                    // Add new M3U playlist row
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = { Text("Liste Adı", color = TextSecondary) },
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
                            text = "Ekle & Aç",
                            highlight = true,
                            onClick = {
                                val u = newUrl.trim()
                                if (u.isNotBlank()) {
                                    val n = newName.trim().ifBlank { "IPTV Liste ${playlists.size + 1}" }
                                    val updated = playlists + IptvPlaylistItem(n, u)
                                    playlists = updated
                                    BrowserPrefs.saveIptvPlaylists(context, updated)
                                    newName = ""
                                    loadPlaylist(u)
                                }
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = "KAYITLI IPTV LİSTELERİ",
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    if (playlists.isEmpty()) {
                        Text(
                            text = "Henüz kayıtlı M3U listeniz yok. Yukarıdan bir .m3u / .m3u8 adresi ekleyebilir veya tarayıcıda yakalanan yayınlardan açabilirsiniz.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(playlists.size) { idx ->
                                val pl = playlists[idx]
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SearchBarBg,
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, color = TextPrimary, fontWeight = FontWeight.Bold)
                                            Text(pl.url, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OverlaySmallButton(text = "Aç", highlight = true, onClick = { loadPlaylist(pl.url) })
                                            OverlaySmallButton(text = "Sil", onClick = {
                                                val updated = playlists.filterNot { it == pl }
                                                playlists = updated
                                                BrowserPrefs.saveIptvPlaylists(context, updated)
                                            })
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
}

@Composable
fun OverlaySmallButton(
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (isFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
