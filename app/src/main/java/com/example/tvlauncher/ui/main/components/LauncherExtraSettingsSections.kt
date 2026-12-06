package com.example.tvlauncher.ui.main.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.files.LocalWifiFileServer
import com.example.tvlauncher.theme.*

fun LazyListScope.screensaverMainSettingsItem(
    isEnglish: Boolean,
    isBrowserRemoved: Boolean,
    isFileManagerRemoved: Boolean,
    isMediaViewerInstalled: Boolean,
    mediaViewerStatus: String?,
    screensaverTimeoutMin: Int,
    screensaverFolder: String?,
    updateStatusMessage: String?,
    availableRelease: ReleaseInfo?,
    isCheckingUpdate: Boolean,
    onLanguageSelected: (String) -> Unit,
    onToggleBrowserRemoved: () -> Unit,
    onToggleFileManagerRemoved: () -> Unit,
    onMediaViewerClick: () -> Unit,
    onOpenGithubApps: () -> Unit,
    onScreensaverTimeoutSelected: (Int) -> Unit,
    onOpenFolderSettings: () -> Unit,
    onStartScreensaverNow: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    // Language Switcher (TR / EN)
    item(key = "language_settings") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isEnglish) "LANGUAGE / DİL" else "DİL / LANGUAGE",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf("tr" to "Türkçe (TR)", "en" to "English (EN)").forEach { (code, label) ->
                    val isSelected = (code == "en") == isEnglish
                    var isFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { onLanguageSelected(code) },
                        modifier = Modifier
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
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }

    item(key = "screensaver_settings") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isEnglish) "SCREENSAVER" else "EKRAN KORUYUCU",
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
                timeouts.forEach { (mins, label) ->
                    val isSelected = screensaverTimeoutMin == mins
                    var isFocused by remember { mutableStateOf(false) }
                    Surface(
                        onClick = { onScreensaverTimeoutSelected(mins) },
                        modifier = Modifier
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
                            modifier = Modifier.padding(vertical = 6.dp),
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
                text = if (isEnglish) "Photo Folder: $folderLabel" else "Fotoğraf Dizini: $folderLabel",
                onClick = onOpenFolderSettings
            )

            LightweightSettingsButton(
                text = if (isEnglish) "Start Screensaver Now" else "Ekran Koruyucuyu Şimdi Başlat",
                onClick = onStartScreensaverNow
            )
        }
    }

    // Removable Built-in TV Browser & MediaViewer Integration
    item(key = "internal_browser_management") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isEnglish) "TV BROWSER & MEDIA VIEWER" else "TV TARAYICISI & MEDIA VIEWER",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )
            LightweightSettingsButton(
                text = when {
                    isBrowserRemoved && isEnglish -> "Restore Dizdar Browser"
                    isBrowserRemoved -> "Dizdar Browser'ı Geri Yükle"
                    isEnglish -> "Remove Dizdar Browser (Clear Data)"
                    else -> "Dizdar Browser'ı Kaldır (Verileri Sil)"
                },
                onClick = onToggleBrowserRemoved,
                highlight = isBrowserRemoved
            )
            LightweightSettingsButton(
                text = when {
                    isFileManagerRemoved && isEnglish -> "Restore Dizdar Files"
                    isFileManagerRemoved -> "Dizdar Dosya'yı Geri Yükle"
                    isEnglish -> "Remove Dizdar Files"
                    else -> "Dizdar Dosya'yı Kaldır"
                },
                onClick = onToggleFileManagerRemoved,
                highlight = isFileManagerRemoved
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
            LightweightSettingsButton(
                text = if (isEnglish) "📦 Erol Dizdar Apps (GitHub APK)" else "📦 Erol Dizdar Uygulamaları (GitHub APK)",
                onClick = onOpenGithubApps,
                highlight = true
            )
            if (!mediaViewerStatus.isNullOrBlank()) {
                Text(
                    text = mediaViewerStatus,
                    color = AccentCyan,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }

    // Manual Update Check & About / Developer Credit
    item(key = "about_and_updates") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isEnglish) "UPDATES & ABOUT" else "GÜNCELLEME & HAKKINDA",
                color = TextSecondary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelSmall
            )

            LightweightSettingsButton(
                text = when {
                    isCheckingUpdate && isEnglish -> "Checking for updates..."
                    isCheckingUpdate -> "Kontrol ediliyor..."
                    isEnglish -> "Check for Updates (GitHub)"
                    else -> "Güncellemeleri Kontrol Et (GitHub)"
                },
                onClick = onCheckUpdates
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
                    text = if (isEnglish) "Download & Install v${availableRelease.versionName}" else "v${availableRelease.versionName} İndir ve Kur",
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
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher),
                        contentDescription = "Dizdar Launcher Logo",
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    val curVer = UpdateChecker.getCurrentVersionName(LocalContext.current)
                    Column {
                        Text(
                            text = "Dizdar Launcher v$curVer",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodySmall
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
