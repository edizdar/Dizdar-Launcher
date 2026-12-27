package com.example.tvlauncher.ui.main.components

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.tvlauncher.R
import com.example.tvlauncher.data.AppFolder
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.GitHubApkApp
import com.example.tvlauncher.data.PrivateDnsManager
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

/**
 * Compact system status strip shown inside the Settings drawer (Network, DoT DNS, USB, BT Remote Battery).
 */
@Composable
fun SettingsStatusStrip(
    isEnglish: Boolean,
    networkLabel: String,
    networkColor: Color,
    isPrivateDnsActive: Boolean,
    hasUsbStorage: Boolean,
    remoteDeviceName: String?,
    remoteBatteryPercent: Int?,
    modifier: Modifier = Modifier
) {
    val summaryDesc = buildString {
        append(if (isEnglish) "Status: Network $networkLabel" else "Durum: Ağ $networkLabel")
        if (isPrivateDnsActive) append(", Private DNS DoT")
        if (hasUsbStorage) append(", USB")
        if (remoteBatteryPercent != null) {
            val dev = remoteDeviceName?.takeIf { it.isNotBlank() } ?: if (isEnglish) "Remote" else "Kumanda"
            append(", $dev $remoteBatteryPercent%")
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xCC0D1322),
        border = BorderStroke(1.dp, Color(0x24FFFFFF)),
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = summaryDesc }
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                SettingsStatusChip(label = networkLabel, accentColor = networkColor)
                if (isPrivateDnsActive) {
                    SettingsStatusChip(label = "DoT DNS", accentColor = SuccessGreen)
                }
                if (hasUsbStorage) {
                    SettingsStatusChip(label = "USB", accentColor = AccentCyan)
                }
            }
            if (remoteBatteryPercent != null) {
                val devName = remoteDeviceName?.takeIf { it.isNotBlank() }
                    ?: if (isEnglish) "BT Remote" else "BT Kumanda"
                val batColor = when {
                    remoteBatteryPercent <= 20 -> DangerRedBright
                    remoteBatteryPercent <= 40 -> WarningAmber
                    else -> SuccessGreen
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "🎮 $devName",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Text(
                        text = if (isEnglish) "Battery: $remoteBatteryPercent%" else "Pil: %$remoteBatteryPercent",
                        color = batColor,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsStatusChip(
    label: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .background(Color(0x99060913), RoundedCornerShape(6.dp))
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(accentColor, CircleShape)
        )
        Text(
            text = label,
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

/**
 * Clean Android TV Settings-style top-level category menu.
 */
fun LazyListScope.settingsMainCategoryMenu(
    isEnglish: Boolean,
    gridColumns: Int,
    presetTheme: String,
    screensaverTimeoutMin: Int,
    dnsSummary: String,
    appVersion: String,
    hasUpdateAvailable: Boolean,
    customFoldersCount: Int = 0,
    firstFocusRequester: FocusRequester,
    onSelectCategory: (String) -> Unit
) {
    val ssSub = if (screensaverTimeoutMin <= 0) {
        if (isEnglish) "Off" else "Kapalı"
    } else {
        if (isEnglish) "${screensaverTimeoutMin}m" else "$screensaverTimeoutMin dk"
    }
    val foldersSub = if (customFoldersCount == 0) {
        if (isEnglish) "No folders yet" else "Henüz klasör yok"
    } else {
        if (isEnglish) "$customFoldersCount folders" else "$customFoldersCount klasör"
    }

    val categories = listOf(
        Triple(
            "appearance",
            if (isEnglish) "🎨 Appearance & Theme" else "🎨 Görünüm & Tema",
            if (isEnglish) "$gridColumns cols • $presetTheme" else "$gridColumns sütun • $presetTheme"
        ),
        Triple(
            "apps",
            if (isEnglish) "📱 Apps & Dizdar Store" else "📱 Uygulamalar & Mağaza",
            if (isEnglish) "Hide apps, GitHub APK store, Media Viewer" else "Gizle, GitHub APK mağazası, Media Viewer"
        ),
        Triple(
            "folders",
            if (isEnglish) "📁 Custom Folders" else "📁 Özel Klasörler",
            foldersSub
        ),
        Triple(
            "screensaver",
            if (isEnglish) "🌙 Screensaver" else "🌙 Ekran Koruyucu",
            ssSub
        ),
        Triple(
            "private_dns",
            if (isEnglish) "🛡 Private DNS (DoT)" else "🛡 Özel DNS (DoT)",
            dnsSummary
        ),
        Triple(
            "language",
            if (isEnglish) "🌐 Language / Dil" else "🌐 Dil / Language",
            if (isEnglish) "English (EN)" else "Türkçe (TR)"
        ),
        Triple(
            "system",
            if (isEnglish) "⚙ System & Default" else "⚙ Sistem & Varsayılan",
            if (isEnglish) "Default launcher, Backup, RAM, Restart" else "Varsayılan yap, Yedekle, RAM, Yeniden başlat"
        ),
        Triple(
            "about",
            if (isEnglish) "ℹ Updates & About" else "ℹ Güncelleme & Hakkında",
            if (hasUpdateAvailable) {
                if (isEnglish) "⬆ Update available • v$appVersion" else "⬆ Yeni sürüm var • v$appVersion"
            } else {
                "v$appVersion • Erol Dizdar"
            }
        )
    )

    items(categories.size, key = { "cat_${categories[it].first}" }) { idx ->
        val (id, title, subtitle) = categories[idx]
        var isFocused by remember { mutableStateOf(false) }
        val scale by animateFloatAsState(
            targetValue = if (isFocused) 1.02f else 1.0f,
            animationSpec = tween(120),
            label = "cat_scale"
        )
        val isHighlighted = id == "about" && hasUpdateAvailable
        val mod = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier

        Surface(
            onClick = { onSelectCategory(id) },
            modifier = mod
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .onFocusChanged { isFocused = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            color = when {
                isFocused -> CardBgFocused
                isHighlighted -> Color(0x2400E5FF)
                else -> SurfaceGlass
            },
            border = BorderStroke(
                width = if (isFocused) 2.5.dp else if (isHighlighted) 1.5.dp else 1.dp,
                color = when {
                    isFocused -> FocusRingWhite
                    isHighlighted -> AccentCyan
                    else -> Color(0x22FFFFFF)
                }
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = if (isFocused) AccentCyan else TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = if (isFocused || isHighlighted) AccentCyan else TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "›",
                    color = if (isFocused) FocusRingWhite else TextSecondary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

fun LazyListScope.appsManagementSection(
    isEnglish: Boolean,
    isBrowserRemoved: Boolean,
    isFileManagerRemoved: Boolean,
    isScreensaverRemoved: Boolean = false,
    isMediaViewerInstalled: Boolean,
    mediaViewerStatus: String?,
    focusRequester: FocusRequester,
    onOpenHideApps: () -> Unit,
    onOpenGithubApps: () -> Unit,
    onMediaViewerClick: () -> Unit,
    onToggleBrowserRemoved: () -> Unit,
    onToggleFileManagerRemoved: () -> Unit,
    onToggleScreensaverRemoved: () -> Unit = {}
) {
    item(key = "apps_mgmt") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LightweightSettingsButton(
                text = if (isEnglish) "📦 Erol Dizdar Apps (GitHub APK)" else "📦 Erol Dizdar Uygulamaları (GitHub APK)",
                onClick = onOpenGithubApps,
                modifier = Modifier.focusRequester(focusRequester),
                highlight = true
            )
            LightweightSettingsButton(
                text = if (isEnglish) "👁 Hide / Show Apps" else "👁 Uygulamaları Gizle / Göster",
                onClick = onOpenHideApps
            )
            LightweightSettingsButton(
                text = when {
                    isMediaViewerInstalled && isEnglish -> "▶ Open Media Viewer"
                    isMediaViewerInstalled -> "▶ Media Viewer'ı Aç"
                    isEnglish -> "⬇ Install Media Viewer (Latest)"
                    else -> "⬇ Media Viewer'ı İndir & Kur (Son Sürüm)"
                },
                onClick = onMediaViewerClick,
                highlight = !isMediaViewerInstalled
            )
            if (!mediaViewerStatus.isNullOrBlank()) {
                Text(
                    text = mediaViewerStatus,
                    color = AccentCyan,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isEnglish) "BUILT-IN MODULES" else "DAHİLİ MODÜLLER",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            LightweightSettingsButton(
                text = when {
                    isBrowserRemoved && isEnglish -> "Restore Built-in Browser"
                    isBrowserRemoved -> "Dahili Browser'ı Geri Yükle"
                    isEnglish -> "Remove Built-in Browser (Clear Data)"
                    else -> "Dahili Browser'ı Kaldır (Verileri Sil)"
                },
                onClick = onToggleBrowserRemoved,
                highlight = isBrowserRemoved,
                isDanger = !isBrowserRemoved
            )
            LightweightSettingsButton(
                text = when {
                    isFileManagerRemoved && isEnglish -> "Restore Built-in File Manager"
                    isFileManagerRemoved -> "Dahili Dosya Yöneticisini Geri Yükle"
                    isEnglish -> "Remove Built-in File Manager"
                    else -> "Dahili Dosya Yöneticisini Kaldır"
                },
                onClick = onToggleFileManagerRemoved,
                highlight = isFileManagerRemoved,
                isDanger = !isFileManagerRemoved
            )
        }
    }
}

fun LazyListScope.screensaverSubMenuSection(
    isEnglish: Boolean,
    screensaverTimeoutMin: Int,
    screensaverFolder: String?,
    focusRequester: FocusRequester,
    onScreensaverTimeoutSelected: (Int) -> Unit,
    onOpenFolderSettings: () -> Unit,
    onOpenScreensaverApp: () -> Unit = {},
    onStartScreensaverNow: () -> Unit
) {
    item(key = "screensaver_sub") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isEnglish) "INACTIVITY TIMEOUT" else "BEKLEME SÜRESİ",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            val timeouts = if (isEnglish) {
                listOf(0 to "Off", 2 to "2m", 5 to "5m", 10 to "10m", 15 to "15m")
            } else {
                listOf(0 to "Kapalı", 2 to "2 dk", 5 to "5 dk", 10 to "10 dk", 15 to "15 dk")
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                timeouts.forEachIndexed { idx, (mins, label) ->
                    val isSelected = screensaverTimeoutMin == mins
                    var isFocused by remember { mutableStateOf(false) }
                    val scale by animateFloatAsState(
                        targetValue = if (isFocused) 1.05f else 1.0f,
                        animationSpec = tween(120),
                        label = "ss_chip_scale"
                    )
                    val mod = if (idx == 0) Modifier.focusRequester(focusRequester) else Modifier
                    Surface(
                        onClick = { onScreensaverTimeoutSelected(mins) },
                        modifier = mod
                            .weight(1f)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .onFocusChanged { isFocused = it.isFocused },
                        shape = RoundedCornerShape(6.dp),
                        color = when {
                            isFocused -> AccentCyan
                            isSelected -> Color(0x3300E5FF)
                            else -> SurfaceGlass
                        },
                        border = BorderStroke(
                            width = if (isFocused) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                                isFocused -> FocusRingWhite
                                isSelected -> AccentCyan
                                else -> Color(0x22FFFFFF)
                            }
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isFocused) BgStart else if (isSelected) AccentCyan else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            val folderLabel = if (screensaverFolder.isNullOrBlank()) {
                if (isEnglish) "Not Selected (OLED Clock)" else "Seçilmedi (Siyah OLED Saat)"
            } else {
                ScreensaverMediaLoader.formatFolderLabel(screensaverFolder)
            }
            LightweightSettingsButton(
                text = if (isEnglish) "🖼 Open Screensaver App (Source & Album)" else "🖼 Ekran Koruyucu Uygulamasını Aç (Kaynak & Albüm)",
                onClick = onOpenScreensaverApp,
                highlight = true
            )
            LightweightSettingsButton(
                text = if (isEnglish) "📁 Photo Folder: $folderLabel" else "📁 Fotoğraf Dizini: $folderLabel",
                onClick = onOpenFolderSettings
            )
            LightweightSettingsButton(
                text = if (isEnglish) "▶ Start Screensaver Now" else "▶ Ekran Koruyucuyu Şimdi Başlat",
                onClick = onStartScreensaverNow
            )
        }
    }
}

fun LazyListScope.languageSettingsSection(
    isEnglish: Boolean,
    focusRequester: FocusRequester,
    onLanguageSelected: (String) -> Unit
) {
    item(key = "language_sub") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("tr" to "Türkçe (TR)", "en" to "English (EN)").forEachIndexed { idx, (code, label) ->
                val isSelected = (code == "en") == isEnglish
                LightweightSettingsButton(
                    text = if (isSelected) "✓ $label" else label,
                    onClick = { onLanguageSelected(code) },
                    modifier = if (idx == 0) Modifier.focusRequester(focusRequester) else Modifier,
                    highlight = isSelected
                )
            }
        }
    }
}

fun LazyListScope.aboutAndUpdatesSection(
    isEnglish: Boolean,
    updateStatusMessage: String?,
    availableRelease: ReleaseInfo?,
    isCheckingUpdate: Boolean,
    focusRequester: FocusRequester,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    item(key = "about_sub") {
        val curVer = UpdateChecker.getCurrentVersionName(LocalContext.current)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LightweightSettingsButton(
                text = when {
                    isCheckingUpdate && isEnglish -> "Checking for updates..."
                    isCheckingUpdate -> "Kontrol ediliyor..."
                    isEnglish -> "↻ Check for Updates (GitHub)"
                    else -> "↻ Güncellemeleri Kontrol Et (GitHub)"
                },
                onClick = onCheckUpdates,
                modifier = Modifier.focusRequester(focusRequester)
            )

            if (!updateStatusMessage.isNullOrBlank()) {
                Text(
                    text = updateStatusMessage,
                    color = if (availableRelease?.isUpdateAvailable == true) AccentCyan else TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            if (availableRelease?.isUpdateAvailable == true && !availableRelease.apkDownloadUrl.isNullOrBlank()) {
                LightweightSettingsButton(
                    text = if (isEnglish) "⬇ Download & Install v${availableRelease.versionName}" else "⬇ v${availableRelease.versionName} İndir ve Kur",
                    onClick = onInstallUpdate,
                    highlight = true
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceGlass,
                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher),
                        contentDescription = "Dizdar Launcher Logo",
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Dizdar Launcher v$curVer",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (isEnglish) "Developed by Erol Dizdar" else "Geliştirici: Erol Dizdar",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = "https://www.eroldizdar.tr",
                            color = AccentCyan,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

fun LazyListScope.privateDnsSettingsSection(
    isEnglish: Boolean,
    focusRequester: FocusRequester
) {
    item(key = "private_dns_sub") {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var dnsState by remember { mutableStateOf(PrivateDnsManager.readState(context)) }
        var latencies by remember { mutableStateOf<Map<String, Long?>>(emptyMap()) }
        var isTesting by remember { mutableStateOf(false) }
        var customHost by remember { mutableStateOf(dnsState.specifier.ifBlank { "one.one.one.one" }) }

        fun refresh() {
            dnsState = PrivateDnsManager.readState(context)
        }

        fun applyHost(host: String) {
            PrivateDnsManager.applyHostname(context, host).fold(
                onSuccess = {
                    refresh()
                    Toast.makeText(
                        context,
                        if (isEnglish) "Private DNS active: $host" else "Özel DNS aktif: $host",
                        Toast.LENGTH_SHORT
                    ).show()
                    scope.launch { delay(700); refresh() }
                },
                onFailure = { err ->
                    refresh()
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: if (isEnglish) {
                        "Invalid hostname or ADB permission required (WRITE_SECURE_SETTINGS)."
                    } else {
                        "Geçersiz sunucu adı veya ADB izni gerekli (WRITE_SECURE_SETTINGS)."
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            )
        }

        fun applyMode(mode: String) {
            PrivateDnsManager.applyMode(context, mode).fold(
                onSuccess = {
                    refresh()
                    Toast.makeText(
                        context,
                        if (mode == PrivateDnsManager.MODE_OFF) {
                            if (isEnglish) "Private DNS off" else "Özel DNS kapatıldı"
                        } else {
                            if (isEnglish) "Private DNS Automatic" else "Özel DNS Otomatik"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    scope.launch { delay(700); refresh() }
                },
                onFailure = {
                    refresh()
                    Toast.makeText(
                        context,
                        if (isEnglish) "Permission required (WRITE_SECURE_SETTINGS)." else "İzin gerekli (WRITE_SECURE_SETTINGS).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceGlass,
                border = BorderStroke(1.dp, if (dnsState.mode == PrivateDnsManager.MODE_HOSTNAME) AccentCyan else Color(0x22FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val statusTitle = when {
                        !dnsState.isSupported -> if (isEnglish) "Requires Android 9+" else "Android 9+ gereklidir"
                        dnsState.mode == PrivateDnsManager.MODE_HOSTNAME -> "DoT: ${dnsState.specifier}"
                        dnsState.mode == PrivateDnsManager.MODE_OFF -> if (isEnglish) "Off" else "Kapalı"
                        else -> if (isEnglish) "Automatic (System)" else "Otomatik (Sistem)"
                    }
                    Text(text = statusTitle, color = AccentCyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    val verifiedText = if (dnsState.networkActive) {
                        if (isEnglish) "✓ Verified on active network" else "✓ Aktif ağda doğrulandı"
                    } else {
                        if (isEnglish) "Standard ISP DNS" else "Standart ISS DNS"
                    }
                    Text(
                        text = verifiedText,
                        color = if (dnsState.networkActive) SuccessGreen else TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (dnsState.isSupported && !dnsState.hasPermission) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0x28FFAB40),
                    border = BorderStroke(1.dp, WarningAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "⚠ ADB: adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS",
                        color = WarningAmber,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    LightweightSettingsButton(
                        text = if (isTesting) "..." else (if (isEnglish) "⚡ Speed Test" else "⚡ Hız Testi"),
                        onClick = {
                            if (!isTesting) {
                                scope.launch {
                                    isTesting = true
                                    latencies = PrivateDnsManager.presets.map { p ->
                                        async { p.hostname to PrivateDnsManager.testDotLatencyMs(p.hostname) }
                                    }.awaitAll().toMap()
                                    isTesting = false
                                }
                            }
                        },
                        modifier = Modifier.focusRequester(focusRequester),
                        highlight = true
                    )
                }
                Box(modifier = Modifier.weight(0.75f)) {
                    LightweightSettingsButton(
                        text = if (isEnglish) "Auto" else "Oto",
                        highlight = dnsState.mode == PrivateDnsManager.MODE_AUTO,
                        onClick = { applyMode(PrivateDnsManager.MODE_AUTO) }
                    )
                }
                Box(modifier = Modifier.weight(0.75f)) {
                    LightweightSettingsButton(
                        text = if (isEnglish) "Off" else "Kapalı",
                        highlight = dnsState.mode == PrivateDnsManager.MODE_OFF,
                        onClick = { applyMode(PrivateDnsManager.MODE_OFF) }
                    )
                }
            }

            PrivateDnsManager.presets.forEach { preset ->
                val isActive = dnsState.mode == PrivateDnsManager.MODE_HOSTNAME &&
                    dnsState.specifier.equals(preset.hostname, ignoreCase = true)
                val ms = latencies[preset.hostname]
                val msSuffix = if (latencies.containsKey(preset.hostname)) {
                    if (ms != null) " (${ms}ms)" else if (isEnglish) " (N/A)" else " (Yok)"
                } else ""
                val prefix = if (isActive) "✓ " else ""
                LightweightSettingsButton(
                    text = "$prefix${preset.name} • ${preset.hostname}$msSuffix",
                    highlight = isActive,
                    onClick = { applyHost(preset.hostname) }
                )
            }

            OutlinedTextField(
                value = customHost,
                onValueChange = { customHost = it },
                placeholder = { Text("dns.nextdns.io", color = TextSecondary) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedBorderColor = AccentCyan,
                    unfocusedBorderColor = Color(0x33FFFFFF)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            LightweightSettingsButton(
                text = if (isEnglish) "Apply Custom Server" else "Özel Sunucuyu Uygula",
                highlight = true,
                onClick = { applyHost(customHost) }
            )
        }
    }
}

fun LazyListScope.screensaverFolderSection(
    isEnglish: Boolean,
    currentFolder: String?,
    browsingPath: String?,
    hasStorageAccess: Boolean,
    storageRoots: List<Pair<String, String>>,
    quickPresets: List<Pair<String, String>>,
    subDirs: List<File>,
    imageCount: Int,
    isLoadingDirs: Boolean,
    focusRequester: FocusRequester,
    onNavigateToPath: (String?) -> Unit,
    onRequestStoragePermission: () -> Unit,
    onOpenSystemFolderPicker: () -> Unit,
    onSelectPresetFolder: (String?) -> Unit
) {
    val selectedFolderDisplay = if (currentFolder.isNullOrBlank()) {
        if (isEnglish) "Not Selected (OLED Clock)" else "Seçilmedi (Siyah OLED Saat)"
    } else {
        ScreensaverMediaLoader.formatFolderLabel(currentFolder)
    }

    item(key = "folder_header") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isEnglish) "SCREENSAVER PHOTO FOLDER" else "EKRAN KORUYUCU FOTOĞRAF DİZİNİ",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = if (isEnglish) "Selected: $selectedFolderDisplay" else "Seçili: $selectedFolderDisplay",
                color = AccentCyan,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!hasStorageAccess) {
                LightweightSettingsButton(
                    text = if (isEnglish) "⚠ Grant Storage Access (For Photos)" else "⚠ Depolama İznini Aç (Fotoğraflar İçin)",
                    onClick = onRequestStoragePermission,
                    highlight = true
                )
            }
            LightweightSettingsButton(
                text = if (isEnglish) "Black OLED Clock (No Folder)" else "Siyah OLED Saat (Dizin Kullanma)",
                onClick = { onSelectPresetFolder(null) },
                modifier = if (browsingPath == null) Modifier.focusRequester(focusRequester) else Modifier,
                highlight = currentFolder.isNullOrBlank()
            )
        }
    }

    if (isLoadingDirs) {
        item(key = "folder_loading") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = AccentCyan, modifier = Modifier.size(28.dp))
            }
        }
        return
    }

    if (browsingPath != null) {
        item(key = "browser_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isEnglish) "PATH: $browsingPath" else "KONUM: $browsingPath",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                LightweightSettingsButton(
                    text = if (isEnglish) "✓ Select This Folder ($imageCount photos)" else "✓ Bu Dizini Seç ($imageCount fotoğraf)",
                    onClick = { onSelectPresetFolder(browsingPath) },
                    modifier = Modifier.focusRequester(focusRequester),
                    highlight = true
                )
                val parent = File(browsingPath).parentFile
                LightweightSettingsButton(
                    text = if (isEnglish) "↑ Up to Parent Folder" else "↑ Üst Dizine Çık",
                    onClick = {
                        if (parent != null && parent.absolutePath != "/storage" && parent.absolutePath != "/") {
                            onNavigateToPath(parent.absolutePath)
                        } else {
                            onNavigateToPath(null)
                        }
                    }
                )
            }
        }

        items(subDirs.size, key = { "subdir_${subDirs[it].absolutePath}" }) { idx ->
            val dir = subDirs[idx]
            LightweightSettingsButton(
                text = "📁 ${dir.name}",
                onClick = { onNavigateToPath(dir.absolutePath) }
            )
        }
    } else {
        item(key = "storage_roots_label") {
            Text(
                text = if (isEnglish) "FOLDER BROWSER (INTERNAL & USB)" else "DİZİN GEZGİNİ (DAHİLİ & USB)",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
        }

        items(storageRoots.size, key = { "root_${storageRoots[it].second}" }) { idx ->
            val (label, path) = storageRoots[idx]
            LightweightSettingsButton(
                text = "💾 $label",
                onClick = { onNavigateToPath(path) }
            )
        }

        item(key = "preset_folders_label") {
            Text(
                text = if (isEnglish) "QUICK FOLDERS" else "HIZLI DİZİNLER",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
        }

        items(quickPresets.size, key = { "preset_${quickPresets[it].second}" }) { idx ->
            val (label, path) = quickPresets[idx]
            val isSelected = currentFolder == path
            LightweightSettingsButton(
                text = if (isSelected) "✓ $label" else "📁 $label",
                onClick = { onSelectPresetFolder(path) },
                highlight = isSelected
            )
        }

        item(key = "saf_picker") {
            LightweightSettingsButton(
                text = if (isEnglish) "System Folder Picker (If Available)" else "Sistem Dosya Seçicisi (Varsa)",
                onClick = onOpenSystemFolderPicker
            )
        }
    }
}

fun LazyListScope.githubApkAppsSection(
    isEnglish: Boolean,
    apps: List<GitHubApkApp>,
    isLoading: Boolean,
    statusMessage: String?,
    downloadingRepo: String?,
    focusRequester: FocusRequester,
    onRefresh: () -> Unit,
    onInstallApp: (GitHubApkApp) -> Unit
) {
    item(key = "gh_apps_header") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isEnglish) "EROL DIZDAR GITHUB APK APPS" else "EROL DİZDAR GİTHUB APK UYGULAMALARI",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = if (isEnglish) {
                    "Automatically lists all public APK releases from github.com/edizdar."
                } else {
                    "github.com/edizdar üzerindeki APK yayınlı tüm uygulamalar otomatik listelenir."
                },
                color = TextSecondary,
                style = MaterialTheme.typography.labelSmall
            )
            LightweightSettingsButton(
                text = when {
                    isLoading && isEnglish -> "Scanning GitHub..."
                    isLoading -> "GitHub taranıyor..."
                    isEnglish -> "↻ Refresh List"
                    else -> "↻ Listeyi Yenile"
                },
                onClick = onRefresh,
                modifier = Modifier.focusRequester(focusRequester),
                highlight = true
            )
            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage,
                    color = AccentCyan,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    items(apps.size, key = { "gh_app_${apps[it].repoName}" }) { idx ->
        val app = apps[idx]
        val isDownloading = downloadingRepo == app.repoName
        val sizeText = if (app.sizeBytes > 0L) " • ${formatApkSize(app.sizeBytes)}" else ""
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SurfaceGlass,
            border = BorderStroke(1.dp, Color(0x22FFFFFF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.displayName,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${app.versionTag}$sizeText",
                        color = AccentCyan,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (app.description.isNotBlank()) {
                    Text(
                        text = app.description,
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                LightweightSettingsButton(
                    text = when {
                        isDownloading && isEnglish -> "Downloading..."
                        isDownloading -> "İndiriliyor..."
                        isEnglish -> "⬇ Download & Install"
                        else -> "⬇ İndir ve Kur"
                    },
                    onClick = { onInstallApp(app) },
                    highlight = !isDownloading
                )
            }
        }
    }
}

fun LazyListScope.customFoldersSection(
    isEnglish: Boolean,
    folders: List<AppFolder>,
    focusRequester: FocusRequester,
    onCreateFolder: (String) -> Unit,
    onRenameFolder: (AppFolder, String) -> Unit,
    onManageFolderApps: (AppFolder) -> Unit,
    onDeleteFolder: (AppFolder) -> Unit
) {
    item(key = "folders_create") {
        var newFolderName by remember { mutableStateOf("") }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isEnglish) "CREATE NEW FOLDER" else "YENİ KLASÖR OLUŞTUR",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            OutlinedTextField(
                value = newFolderName,
                onValueChange = { newFolderName = it },
                placeholder = {
                    Text(
                        text = if (isEnglish) "e.g. Streaming, Games..." else "ör. Spor, Filmler, Oyunlar...",
                        color = TextSecondary
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedBorderColor = AccentCyan,
                    unfocusedBorderColor = Color(0x33FFFFFF)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            LightweightSettingsButton(
                text = if (isEnglish) "➕ Create Folder" else "➕ Klasör Oluştur",
                modifier = Modifier.focusRequester(focusRequester),
                highlight = true,
                onClick = {
                    val trimmed = newFolderName.trim()
                    if (trimmed.isNotEmpty()) {
                        onCreateFolder(trimmed)
                        newFolderName = ""
                    }
                }
            )
        }
    }

    item(key = "folders_list_header") {
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (isEnglish) "EXISTING FOLDERS (${folders.size})" else "MEVCUT KLASÖRLER (${folders.size})",
            color = TextSecondary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelSmall
        )
    }

    if (folders.isEmpty()) {
        item(key = "folders_empty") {
            Text(
                text = if (isEnglish) {
                    "No custom folders yet. Create one above to group apps on your home screen."
                } else {
                    "Henüz özel klasör yok. Ana ekranda uygulamaları gruplamak için yukarıdan klasör oluşturun."
                },
                color = TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 6.dp)
            )
        }
    } else {
        items(folders.size, key = { "folder_item_${folders[it].id}" }) { idx ->
            val folder = folders[idx]
            var isRenaming by remember(folder.id) { mutableStateOf(false) }
            var renameDraft by remember(folder.id, folder.name) { mutableStateOf(folder.name) }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceGlass,
                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📁 ${folder.name}",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (isEnglish) "${folder.packageNames.size} apps" else "${folder.packageNames.size} uyg.",
                            color = AccentCyan,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (isRenaming) {
                        OutlinedTextField(
                            value = renameDraft,
                            onValueChange = { renameDraft = it },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary,
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = Color(0x33FFFFFF)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                LightweightSettingsButton(
                                    text = if (isEnglish) "✓ Save" else "✓ Kaydet",
                                    highlight = true,
                                    onClick = {
                                        val clean = renameDraft.trim()
                                        if (clean.isNotEmpty()) {
                                            onRenameFolder(folder, clean)
                                        }
                                        isRenaming = false
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                LightweightSettingsButton(
                                    text = if (isEnglish) "Cancel" else "İptal",
                                    onClick = {
                                        renameDraft = folder.name
                                        isRenaming = false
                                    }
                                )
                            }
                        }
                    } else {
                        LightweightSettingsButton(
                            text = if (isEnglish) "📱 Manage Apps" else "📱 Uygulamaları Yönet",
                            highlight = true,
                            onClick = { onManageFolderApps(folder) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                LightweightSettingsButton(
                                    text = if (isEnglish) "✏ Rename" else "✏ Yeniden Adlandır",
                                    onClick = {
                                        renameDraft = folder.name
                                        isRenaming = true
                                    }
                                )
                            }
                            Box(modifier = Modifier.weight(0.85f)) {
                                LightweightSettingsButton(
                                    text = if (isEnglish) "🗑 Delete" else "🗑 Sil",
                                    isDanger = true,
                                    onClick = { onDeleteFolder(folder) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.folderAppsManagementSection(
    isEnglish: Boolean,
    folder: AppFolder,
    allApps: List<AppInfo>,
    focusRequester: FocusRequester,
    onToggleAppInFolder: (String) -> Unit
) {
    item(key = "folder_apps_header") {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "📁 ${folder.name}",
                color = AccentCyan,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = if (isEnglish) {
                    "Select apps to include in this folder (${folder.packageNames.size} selected)."
                } else {
                    "Bu klasörde görünecek uygulamaları seçin (${folder.packageNames.size} seçili)."
                },
                color = TextSecondary,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }

    items(allApps.size, key = { "fapp_${folder.id}_${allApps[it].packageName}" }) { idx ->
        val app = allApps[idx]
        val isMember = folder.packageNames.contains(app.packageName)
        var isRowFocused by remember { mutableStateOf(false) }
        val mod = if (idx == 0) Modifier.focusRequester(focusRequester) else Modifier
        val toggleDesc = if (isMember) {
            if (isEnglish) "Remove ${app.label} from ${folder.name}" else "${app.label} uygulamasını ${folder.name} klasöründen çıkar"
        } else {
            if (isEnglish) "Add ${app.label} to ${folder.name}" else "${app.label} uygulamasını ${folder.name} klasörüne ekle"
        }

        Surface(
            onClick = { onToggleAppInFolder(app.packageName) },
            modifier = mod
                .fillMaxWidth()
                .semantics { contentDescription = toggleDesc }
                .onFocusChanged { isRowFocused = it.isFocused },
            shape = RoundedCornerShape(8.dp),
            color = when {
                isRowFocused -> CardBgFocused
                isMember -> Color(0x2200E5FF)
                else -> SurfaceGlass
            },
            border = BorderStroke(
                width = if (isRowFocused) 2.5.dp else 1.dp,
                color = when {
                    isRowFocused -> FocusRingWhite
                    isMember -> AccentCyan.copy(alpha = 0.7f)
                    else -> Color(0x1EFFFFFF)
                }
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    AndroidView(
                        factory = { ctx -> android.widget.ImageView(ctx).apply { contentDescription = app.label } },
                        update = { it.setImageDrawable(app.icon) },
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = app.label,
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(
                            color = if (isMember) AccentCyan else Color(0x1EFFFFFF),
                            shape = RoundedCornerShape(5.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isMember) FocusRingWhite else Color.White.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(5.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isMember) {
                        Text(
                            text = "✓",
                            color = BgStart,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LightweightSettingsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    isDanger: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.02f else 1.0f,
        animationSpec = tween(120),
        label = "settings_btn_scale"
    )
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused },
        shape = RoundedCornerShape(8.dp),
        color = when {
            isDanger && isFocused -> DangerRed
            isDanger -> Color(0x28C62828)
            highlight && isFocused -> AccentCyan
            highlight -> Color(0x2600E5FF)
            isFocused -> CardBgFocused
            else -> SurfaceGlass
        },
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else if (highlight || isDanger) 1.dp else 1.dp,
            color = when {
                isFocused -> FocusRingWhite
                isDanger -> DangerRedBright.copy(alpha = 0.65f)
                highlight -> AccentCyan.copy(alpha = 0.75f)
                else -> Color(0x22FFFFFF)
            }
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = text,
                color = when {
                    highlight && isFocused && !isDanger -> BgStart
                    isDanger && isFocused -> Color.White
                    else -> TextPrimary
                },
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
