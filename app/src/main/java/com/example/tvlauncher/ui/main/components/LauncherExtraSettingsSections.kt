package com.example.tvlauncher.ui.main.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvlauncher.R
import com.example.tvlauncher.data.GitHubApkApp
import com.example.tvlauncher.data.PrivateDnsManager
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.files.LocalWifiFileServer
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Clean Android TV Settings-style top-level category menu (7 clear categories, no scrolling clutter).
 */
fun LazyListScope.settingsMainCategoryMenu(
    isEnglish: Boolean,
    gridColumns: Int,
    presetTheme: String,
    screensaverTimeoutMin: Int,
    dnsSummary: String,
    appVersion: String,
    hasUpdateAvailable: Boolean,
    firstFocusRequester: FocusRequester,
    onSelectCategory: (String) -> Unit
) {
    val ssSub = if (screensaverTimeoutMin <= 0) {
        if (isEnglish) "Off" else "Kapalı"
    } else {
        if (isEnglish) "${screensaverTimeoutMin}m" else "$screensaverTimeoutMin dk"
    }

    val categories = listOf(
        Triple("appearance", if (isEnglish) "🎨 Appearance & Theme" else "🎨 Görünüm & Tema", if (isEnglish) "$gridColumns cols • $presetTheme" else "$gridColumns sütun • $presetTheme"),
        Triple("apps", if (isEnglish) "📱 Apps & Dizdar Store" else "📱 Uygulamalar & Mağaza", if (isEnglish) "Hide apps, GitHub APK store, Media Viewer" else "Gizle, GitHub APK mağazası, Media Viewer"),
        Triple("screensaver", if (isEnglish) "🌙 Screensaver" else "🌙 Ekran Koruyucu", ssSub),
        Triple("private_dns", if (isEnglish) "🛡 Private DNS (DoT)" else "🛡 Özel DNS (DoT)", dnsSummary),
        Triple("language", if (isEnglish) "🌐 Language / Dil" else "🌐 Dil / Language", if (isEnglish) "English (EN)" else "Türkçe (TR)"),
        Triple("system", if (isEnglish) "⚙ System & Default" else "⚙ Sistem & Varsayılan", if (isEnglish) "Default launcher, RAM, Restart" else "Varsayılan yap, RAM temizle, Yeniden başlat"),
        Triple("about", if (isEnglish) "ℹ Updates & About" else "ℹ Güncelleme & Hakkında", if (hasUpdateAvailable) (if (isEnglish) "⬆ Update available • v$appVersion" else "⬆ Yeni sürüm var • v$appVersion") else "v$appVersion • Erol Dizdar")
    )

    items(categories.size, key = { "cat_${categories[it].first}" }) { idx ->
        val (id, title, subtitle) = categories[idx]
        var isFocused by remember { mutableStateOf(false) }
        val isHighlighted = id == "about" && hasUpdateAvailable
        val mod = if (idx == 0) Modifier.focusRequester(firstFocusRequester) else Modifier

        Surface(
            onClick = { onSelectCategory(id) },
            modifier = mod
                .fillMaxWidth()
                .onFocusChanged { isFocused = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            color = when {
                isFocused -> CardBgFocused
                isHighlighted -> Color(0x2400E5FF)
                else -> SearchBarBg
            },
            border = BorderStroke(
                width = if (isFocused || isHighlighted) 1.5.dp else 1.dp,
                color = if (isFocused || isHighlighted) AccentCyan else Color(0x16FFFFFF)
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
                        color = if (isHighlighted) AccentCyan else TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "›",
                    color = if (isFocused) AccentCyan else TextSecondary,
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
    isMediaViewerInstalled: Boolean,
    mediaViewerStatus: String?,
    focusRequester: FocusRequester,
    onOpenHideApps: () -> Unit,
    onOpenGithubApps: () -> Unit,
    onMediaViewerClick: () -> Unit,
    onToggleBrowserRemoved: () -> Unit,
    onToggleFileManagerRemoved: () -> Unit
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
                    isEnglish -> "Remove Built-in Browser"
                    else -> "Dahili Browser'ı Kaldır (Verileri Sil)"
                },
                onClick = onToggleBrowserRemoved,
                highlight = isBrowserRemoved
            )
            LightweightSettingsButton(
                text = when {
                    isFileManagerRemoved && isEnglish -> "Restore Built-in File Manager"
                    isFileManagerRemoved -> "Dahili Dosya Yöneticisini Geri Yükle"
                    isEnglish -> "Remove Built-in File Manager"
                    else -> "Dahili Dosya Yöneticisini Kaldır"
                },
                onClick = onToggleFileManagerRemoved,
                highlight = isFileManagerRemoved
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
                    val mod = if (idx == 0) Modifier.focusRequester(focusRequester) else Modifier
                    Surface(
                        onClick = { onScreensaverTimeoutSelected(mins) },
                        modifier = mod
                            .weight(1f)
                            .onFocusChanged { isFocused = it.isFocused },
                        shape = RoundedCornerShape(6.dp),
                        color = when {
                            isSelected -> AccentCyan
                            isFocused -> CardBgFocused
                            else -> SearchBarBg
                        },
                        border = BorderStroke(1.dp, if (isFocused || isSelected) AccentCyan else Color(0x11FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) BgStart else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            val folderLabel = ScreensaverMediaLoader.formatFolderLabel(screensaverFolder)
            LightweightSettingsButton(
                text = if (isEnglish) "📁 Photo Folder: $folderLabel" else "📁 Fotoğraf Dizini: $folderLabel",
                onClick = onOpenFolderSettings
            )
            LightweightSettingsButton(
                text = if (isEnglish) "▶ Start Screensaver Now" else "▶ Ekran Koruyucuyu Şimdi Başlat",
                onClick = onStartScreensaverNow,
                highlight = true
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
                color = SearchBarBg,
                border = BorderStroke(1.dp, Color(0x1EFFFFFF)),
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
                    Toast.makeText(context, if (isEnglish) "Private DNS active: $host" else "Özel DNS aktif: $host", Toast.LENGTH_SHORT).show()
                    scope.launch { delay(700); refresh() }
                },
                onFailure = {
                    refresh()
                    Toast.makeText(context, if (isEnglish) "ADB permission required (WRITE_SECURE_SETTINGS)." else "ADB izni gerekli (WRITE_SECURE_SETTINGS).", Toast.LENGTH_LONG).show()
                }
            )
        }

        fun applyMode(mode: String) {
            PrivateDnsManager.applyMode(context, mode).fold(
                onSuccess = {
                    refresh()
                    Toast.makeText(
                        context,
                        if (mode == PrivateDnsManager.MODE_OFF) (if (isEnglish) "Private DNS off" else "Özel DNS kapatıldı")
                        else (if (isEnglish) "Private DNS Automatic" else "Özel DNS Otomatik"),
                        Toast.LENGTH_SHORT
                    ).show()
                    scope.launch { delay(700); refresh() }
                },
                onFailure = {
                    refresh()
                    Toast.makeText(context, "İzin gerekli (WRITE_SECURE_SETTINGS).", Toast.LENGTH_LONG).show()
                }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SearchBarBg,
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
                    Text(text = verifiedText, color = if (dnsState.networkActive) Color(0xFF10B981) else TextSecondary, fontSize = 11.sp)
                }
            }

            if (dnsState.isSupported && !dnsState.hasPermission) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0x28FFAB40),
                    border = BorderStroke(1.dp, Color(0xFFFFAB40)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "⚠ ADB: adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS",
                        color = Color(0xFFFFAB40),
                        fontSize = 10.sp,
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
                    if (ms != null) " (${ms}ms)" else " (Yok)"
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
    currentFolder: String?,
    browsingPath: String?,
    hasStorageAccess: Boolean,
    focusRequester: FocusRequester,
    onNavigateToPath: (String?) -> Unit,
    onRequestStoragePermission: () -> Unit,
    onOpenSystemFolderPicker: () -> Unit,
    onSelectPresetFolder: (String?) -> Unit
) {
    item(key = "folder_header") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "EKRAN KORUYUCU FOTOĞRAF DİZİNİ",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = "Seçili: ${ScreensaverMediaLoader.formatFolderLabel(currentFolder)}",
                color = AccentCyan,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!hasStorageAccess) {
                LightweightSettingsButton(
                    text = "⚠ Depolama İznini Aç (Fotoğraflar İçin)",
                    onClick = onRequestStoragePermission,
                    highlight = true
                )
            }
            LightweightSettingsButton(
                text = "Siyah OLED Saat (Dizin Kullanma)",
                onClick = { onSelectPresetFolder(null) },
                modifier = if (browsingPath == null) Modifier.focusRequester(focusRequester) else Modifier,
                highlight = currentFolder.isNullOrBlank()
            )
        }
    }

    if (browsingPath != null) {
        val imageCount = ScreensaverMediaLoader.countImagesInDir(browsingPath)
        val subDirs = ScreensaverMediaLoader.listSubDirectories(browsingPath)

        item(key = "browser_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "KONUM: $browsingPath",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                LightweightSettingsButton(
                    text = "✓ Bu Dizini Seç ($imageCount fotoğraf)",
                    onClick = { onSelectPresetFolder(browsingPath) },
                    modifier = Modifier.focusRequester(focusRequester),
                    highlight = true
                )
                val parent = java.io.File(browsingPath).parentFile
                LightweightSettingsButton(
                    text = "↑ Üst Dizine Çık",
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
                text = "DİZİN GEZGİNİ (DAHİLİ & USB)",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
        }

        val roots = ScreensaverMediaLoader.getStorageRoots()
        items(roots.size, key = { "root_${roots[it].second}" }) { idx ->
            val (label, path) = roots[idx]
            LightweightSettingsButton(
                text = "💾 $label",
                onClick = { onNavigateToPath(path) }
            )
        }

        item(key = "preset_folders_label") {
            Text(
                text = "HIZLI DİZİNLER",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
        }

        val presets = ScreensaverMediaLoader.getQuickFolderPresets()
        items(presets.size, key = { "preset_${presets[it].second}" }) { idx ->
            val (label, path) = presets[idx]
            val isSelected = currentFolder == path
            LightweightSettingsButton(
                text = if (isSelected) "✓ $label" else "📁 $label",
                onClick = { onSelectPresetFolder(path) },
                highlight = isSelected
            )
        }

        item(key = "saf_picker") {
            LightweightSettingsButton(
                text = "Sistem Dosya Seçicisi (Varsa)",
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
                text = if (isEnglish) "Automatically lists all public APK releases from github.com/edizdar." else "github.com/edizdar üzerindeki APK yayınlı tüm uygulamalar otomatik listelenir.",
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
        val sizeText = if (app.sizeBytes > 0L) " • ${LocalWifiFileServer.formatBytes(app.sizeBytes)}" else ""
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SearchBarBg,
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

@Composable
private fun LightweightSettingsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        shape = RoundedCornerShape(8.dp),
        color = when {
            highlight && isFocused -> AccentCyan
            highlight -> Color(0x2800E5FF)
            isFocused -> CardBgFocused
            else -> SearchBarBg
        },
        border = BorderStroke(1.dp, if (isFocused || highlight) AccentCyan else Color(0x11FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = text,
                color = if (highlight && isFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
