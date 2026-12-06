package com.example.tvlauncher.files

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.LruCache
import android.util.Size
import android.view.KeyEvent
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.tvlauncher.R
import com.example.tvlauncher.browser.TvBrowserActivity
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class TvFileManagerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TvLauncherTheme {
                TvFileManagerScreen(onClose = { finishAndRemoveTask() })
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

private enum class ClipboardMode { COPY, CUT }
private enum class FileSortMode(val label: String) { NAME("Ad"), SIZE("Boyut"), DATE("Tarih") }
private enum class FileManagerView { DASHBOARD, BROWSER, TRASH, REMOTE, BLUETOOTH, ANALYSIS }

private enum class QuickCategory(val label: String, val extensions: Set<String>) {
    IMAGES("Resimler", setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")),
    VIDEOS("Videolar", setOf("mp4", "mkv", "avi", "webm", "mov", "m3u8", "m3u", "ts", "flv")),
    MUSIC("Müzik", setOf("mp3", "wav", "flac", "aac", "ogg", "m4a")),
    DOCUMENTS("Belgeler", setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml")),
    ARCHIVES("Sıkıştırılmış (ZIP)", setOf("zip", "rar", "7z", "tar", "gz")),
    APKS("Tüm APK'lar", setOf("apk")),
    ANALYSIS("Depolama Analizi (En Büyük Dosyalar)", emptySet())
}

private data class NavState(
    val view: FileManagerView,
    val category: QuickCategory?,
    val dir: File,
    val isGrid: Boolean
)

private data class DashboardTile(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val icon: String,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
private fun TvFileManagerScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val internalRoot = remember { Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0") }
    var activeView by remember { mutableStateOf(FileManagerView.DASHBOARD) }
    var currentDir by remember { mutableStateOf(internalRoot) }
    var activeCategory by remember { mutableStateOf<QuickCategory?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var trashEntries by remember { mutableStateOf<List<TrashEntry>>(emptyList()) }
    var analysisReport by remember { mutableStateOf<StorageAnalysisReport?>(null) }
    var isScanning by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortMode by remember { mutableStateOf(FileSortMode.NAME) }
    var isGridView by remember { mutableStateOf(false) }

    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMode by remember { mutableStateOf<ClipboardMode?>(null) }
    var selectedFileForMenu by remember { mutableStateOf<File?>(null) }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renamingFile by remember { mutableStateOf<File?>(null) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var previewImageFile by remember { mutableStateOf<File?>(null) }

    var wifiServerUrl by remember { mutableStateOf<String?>(null) }
    var ftpServerUrl by remember { mutableStateOf<String?>(null) }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val wifiServer = remember {
        LocalWifiFileServer(
            getCurrentDir = { currentDir },
            onFilesChanged = { mainHandler.post { refreshTrigger++ } },
            getAllowedRoots = { ScreensaverMediaLoader.getStorageRoots().map { File(it.second) } }
        )
    }
    val ftpServer = remember {
        LocalFtpServer(
            rootDir = internalRoot,
            onFilesChanged = { mainHandler.post { refreshTrigger++ } }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            wifiServer.stop()
            ftpServer.stop()
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTrigger++ }

    val bluetoothDiscoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        refreshTrigger++
        if (result.resultCode > 0) {
            Toast.makeText(context, "Cihaz ${result.resultCode} saniye boyunca Bluetooth ile görünür.", Toast.LENGTH_LONG).show()
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTrigger++ }

    val hasStoragePermission = remember(refreshTrigger) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !hasStoragePermission) {
            legacyPermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    val storageRoots = remember(refreshTrigger) { ScreensaverMediaLoader.getStorageRoots() }
    val internalSummary = remember(refreshTrigger) { FileOperationsHelper.getStorageSummary(internalRoot.absolutePath) }

    LaunchedEffect(activeView, currentDir, activeCategory, sortMode, refreshTrigger) {
        when (activeView) {
            FileManagerView.ANALYSIS -> {
                isScanning = true
                analysisReport = withContext(Dispatchers.IO) {
                    val roots = storageRoots.map { File(it.second) }
                    FileOperationsHelper.analyzeStorage(roots)
                }
                isScanning = false
            }
            FileManagerView.TRASH -> {
                trashEntries = withContext(Dispatchers.IO) { FileOperationsHelper.listTrash() }
            }
            FileManagerView.BROWSER -> {
                val cat = activeCategory
                if (cat != null) {
                    isScanning = true
                    entries = withContext(Dispatchers.IO) {
                        val roots = storageRoots.map { File(it.second) }
                        if (cat == QuickCategory.ANALYSIS) {
                            FileOperationsHelper.findLargestFiles(roots)
                        } else {
                            FileOperationsHelper.scanStorageByExtensions(roots, cat.extensions)
                        }
                    }
                    isScanning = false
                } else {
                    isScanning = false
                    entries = withContext(Dispatchers.IO) {
                        val raw = try {
                            (currentDir.listFiles() ?: emptyArray()).filter { !it.name.startsWith(".") }
                        } catch (_: Exception) {
                            emptyList()
                        }
                        when (sortMode) {
                            FileSortMode.NAME -> raw.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                            FileSortMode.SIZE -> raw.sortedWith(compareByDescending<File> { it.isDirectory }.thenByDescending { it.length() })
                            FileSortMode.DATE -> raw.sortedWith(compareByDescending<File> { it.isDirectory }.thenByDescending { it.lastModified() })
                        }
                    }
                }
            }
            else -> {}
        }
    }

    val navStack = remember { mutableStateListOf<NavState>() }

    fun navigateTo(
        view: FileManagerView,
        category: QuickCategory? = null,
        dir: File = currentDir,
        grid: Boolean = isGridView
    ) {
        val sameDestination = activeView == view &&
            activeCategory == category &&
            currentDir.absolutePath == dir.absolutePath &&
            isGridView == grid
        if (!sameDestination) {
            navStack.add(NavState(activeView, activeCategory, currentDir, isGridView))
            if (navStack.size > 30) navStack.removeAt(0)
        }
        isSelectionMode = false
        selectedPaths = emptySet()
        activeView = view
        activeCategory = category
        currentDir = dir
        isGridView = grid
    }

    fun goHomeDashboard() {
        navStack.clear()
        isSelectionMode = false
        selectedPaths = emptySet()
        activeCategory = null
        activeView = FileManagerView.DASHBOARD
    }

    fun navigateBack() {
        when {
            previewImageFile != null -> previewImageFile = null
            selectedFileForMenu != null -> selectedFileForMenu = null
            showNewFolderDialog -> showNewFolderDialog = false
            renamingFile != null -> renamingFile = null
            showCloudDialog -> showCloudDialog = false
            isSelectionMode -> {
                isSelectionMode = false
                selectedPaths = emptySet()
            }
            navStack.isNotEmpty() -> {
                val prev = navStack.removeAt(navStack.lastIndex)
                activeView = prev.view
                activeCategory = prev.category
                currentDir = prev.dir
                isGridView = prev.isGrid
            }
            activeView != FileManagerView.DASHBOARD -> goHomeDashboard()
            else -> onClose()
        }
    }

    BackHandler(enabled = true) {
        navigateBack()
    }

    fun openFile(file: File, forceExternal: Boolean = false) {
        val ext = file.extension.lowercase()
        if (ext == "zip") {
            selectedFileForMenu = file
            return
        }
        if (!forceExternal && ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")) {
            previewImageFile = file
            return
        }
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = when (ext) {
                "apk" -> "application/vnd.android.package-archive"
                "mp4", "mkv", "avi", "webm", "m3u8", "m3u", "ts" -> "video/*"
                "mp3", "wav", "flac", "aac", "ogg" -> "audio/*"
                "jpg", "jpeg", "png", "webp", "gif", "bmp" -> "image/*"
                "pdf" -> "application/pdf"
                "txt", "log", "json", "xml" -> "text/plain"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Bu dosyayı açacak uygulama bulunamadı.", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFilesViaSystem(files: List<File>) {
        val validFiles = files.filter { it.isFile && it.exists() }
        if (validFiles.isEmpty()) {
            Toast.makeText(context, "Paylaşmak için en az bir dosya seçin.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uris = ArrayList<Uri>(validFiles.map {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it)
            })
            val intent = if (uris.size == 1) {
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(validFiles.first().extension.lowercase()) ?: "*/*"
                Intent(Intent.ACTION_SEND).apply {
                    type = mime
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, "Paylaş (Bluetooth / Uygulama)"))
        } catch (e: Exception) {
            Toast.makeText(context, "Sistem paylaşımı açılamadı: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestBluetoothDiscoverable() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needed = listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
                .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
            if (needed.isNotEmpty()) {
                bluetoothPermissionLauncher.launch(needed.toTypedArray())
                return
            }
        }
        try {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            }
            bluetoothDiscoverableLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Bu TV cihazında Bluetooth görünürlük isteği desteklenmiyor.", Toast.LENGTH_LONG).show()
        }
    }

    fun openSystemBluetoothSettings() {
        val intents = listOf(
            Intent().apply { setClassName("com.android.tv.settings", "com.android.tv.settings.accessories.AddAccessoryActivity") },
            Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {}
        }
        Toast.makeText(context, "Sistem Bluetooth ayarları açılamadı.", Toast.LENGTH_SHORT).show()
    }

    fun pasteClipboard() {
        if (clipboardFiles.isEmpty()) return
        val mode = clipboardMode ?: return
        val filesToPaste = clipboardFiles.toList()
        scope.launch(Dispatchers.IO) {
            var count = 0
            for (src in filesToPaste) {
                try {
                    val dest = File(currentDir, src.name)
                    val srcCanon = src.canonicalPath
                    val destCanon = dest.canonicalPath
                    if (srcCanon == destCanon || destCanon.startsWith(srcCanon + File.separator)) {
                        continue
                    }
                    val copied = if (src.isDirectory) {
                        src.copyRecursively(dest, overwrite = true)
                    } else {
                        src.copyTo(dest, overwrite = true)
                        dest.exists()
                    }
                    if (copied) {
                        if (mode == ClipboardMode.CUT) src.deleteRecursively()
                        count++
                    }
                } catch (_: Exception) {}
            }
            withContext(Dispatchers.Main) {
                if (mode == ClipboardMode.CUT) {
                    clipboardFiles = emptyList()
                    clipboardMode = null
                }
                refreshTrigger++
                Toast.makeText(context, "$count öğe yapıştırıldı.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun toggleSelect(file: File) {
        val p = file.absolutePath
        selectedPaths = if (selectedPaths.contains(p)) selectedPaths - p else selectedPaths + p
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1024), Color(0xFF050814))))
    ) {
        if (activeView == FileManagerView.DASHBOARD) {
            run {
                val firstTileFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    delay(120)
                    try { firstTileFocus.requestFocus() } catch (_: Exception) {}
                }

                val tiles = buildList {
                    // Internal + USB storage tiles
                    storageRoots.forEach { (label, path) ->
                        val summary = if (path == internalRoot.absolutePath) internalSummary else FileOperationsHelper.getStorageSummary(path)
                        add(DashboardTile("root_$path", label, summary, "💾", Color(0xFFFF5252)) {
                            navigateTo(FileManagerView.BROWSER, category = null, dir = File(path))
                        })
                    }
                    add(DashboardTile("apks", "Tüm APK'lar", "", "📦", Color(0xFFFF9100)) {
                        navigateTo(FileManagerView.BROWSER, category = QuickCategory.APKS)
                    })
                    add(DashboardTile("downloads", "İndirilenler", "", "⬇", Color(0xFF40C4FF)) {
                        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: internalRoot
                        if (!dl.exists()) dl.mkdirs()
                        navigateTo(FileManagerView.BROWSER, category = null, dir = dl)
                    })
                    add(DashboardTile("cloud", "Bulut Sürücü", "Drive / OneDrive", "☁", Color(0xFF2979FF)) {
                        showCloudDialog = true
                    })
                    add(DashboardTile("remote", "Uzaktan Yönetim", "Web & FTP", "📡", Color(0xFFAB47BC)) {
                        navigateTo(FileManagerView.REMOTE)
                    })
                    add(DashboardTile("analysis", "Analiz", "Kategori & Boyut", "📊", Color(0xFF00E676)) {
                        navigateTo(FileManagerView.ANALYSIS)
                    })
                    add(DashboardTile("images", "Resimler", "", "🖼", Color(0xFFFFAB40)) {
                        navigateTo(FileManagerView.BROWSER, category = QuickCategory.IMAGES, grid = true)
                    })
                    add(DashboardTile("videos", "Videolar", "", "🎬", Color(0xFF29B6F6)) {
                        navigateTo(FileManagerView.BROWSER, category = QuickCategory.VIDEOS)
                    })
                    add(DashboardTile("music", "Müzik", "", "🎵", Color(0xFFCE93D8)) {
                        navigateTo(FileManagerView.BROWSER, category = QuickCategory.MUSIC)
                    })
                    add(DashboardTile("docs", "Belgeler", "", "📄", Color(0xFFEF5350)) {
                        navigateTo(FileManagerView.BROWSER, category = QuickCategory.DOCUMENTS)
                    })
                    add(DashboardTile("zip", "Sıkıştırılmış", "ZIP / RAR / 7Z", "🗜", Color(0xFF42A5F5)) {
                        navigateTo(FileManagerView.BROWSER, category = QuickCategory.ARCHIVES)
                    })
                    add(DashboardTile("bluetooth", "Bluetooth", "Al & Gönder", "📶", Color(0xFF448AFF)) {
                        navigateTo(FileManagerView.BLUETOOTH)
                    })
                    add(DashboardTile("trash", "Geri Dönüşüm", "Çöp Kutusu", "🗑", Color(0xFF90A4AE)) {
                        navigateTo(FileManagerView.TRASH)
                    })
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp, vertical = 14.dp)
                ) {
                    // Compact Dashboard Header
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_dizdar_files),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "DİZDAR DOSYA",
                                    color = AccentCyan,
                                    fontWeight = FontWeight.Black,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (internalSummary.isNotBlank()) {
                                    Text(
                                        text = "Dahili Depolama: $internalSummary",
                                        color = TextSecondary,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!hasStoragePermission) {
                                FileActionButton(
                                    text = "⚠ Tüm Dosya İznini Aç",
                                    highlight = true,
                                    modifier = Modifier.wrapContentWidth(),
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            runCatching {
                                                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                                    data = Uri.parse("package:${context.packageName}")
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                })
                                            }
                                        } else {
                                            legacyPermissionLauncher.launch(
                                                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                            )
                                        }
                                    }
                                )
                            }
                            FileActionButton(
                                text = "✕ Kapat",
                                modifier = Modifier.wrapContentWidth(),
                                onClick = onClose
                            )
                        }
                    }

                    // Compact 6-Column Colorful TV Dashboard Grid (all 3 rows fit on 1080p TV without scroll)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(6),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    ) {
                        items(tiles.size, key = { tiles[it].id }) { idx ->
                            val tile = tiles[idx]
                            var isFocused by remember { mutableStateOf(false) }
                            val mod = if (idx == 0) Modifier.focusRequester(firstTileFocus) else Modifier

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    onClick = tile.onClick,
                                    modifier = mod
                                        .size(76.dp)
                                        .onFocusChanged { isFocused = it.isFocused },
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isFocused) tile.accent.copy(alpha = 0.30f) else Color(0xFF141C33),
                                    border = BorderStroke(
                                        width = if (isFocused) 2.5.dp else 1.dp,
                                        color = if (isFocused) Color.White else tile.accent.copy(alpha = 0.40f)
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Text(text = tile.icon, fontSize = 40.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = tile.title,
                                    color = if (isFocused) AccentCyan else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                if (tile.subtitle.isNotBlank()) {
                                    Text(
                                        text = tile.subtitle,
                                        color = TextSecondary,
                                        fontSize = 9.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                // Persistent Left Sidebar for instant switching between sections without returning to Dashboard
                Surface(
                    color = Color(0xE0070B18),
                    border = BorderStroke(1.dp, Color(0x18FFFFFF)),
                    modifier = Modifier.width(196.dp).fillMaxHeight()
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            FileActionButton(
                                text = "⌂ Ana Sayfa",
                                highlight = true,
                                onClick = { goHomeDashboard() }
                            )
                        }
                        item {
                            Text(
                                text = "DEPOLAMA",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                            )
                        }
                        items(storageRoots.size) { i ->
                            val (label, path) = storageRoots[i]
                            val isActive = activeView == FileManagerView.BROWSER && activeCategory == null && currentDir.absolutePath.startsWith(path)
                            FileActionButton(
                                text = "💾 $label",
                                highlight = isActive,
                                onClick = {
                                    navigateTo(FileManagerView.BROWSER, category = null, dir = File(path))
                                }
                            )
                        }
                        item {
                            Text(
                                text = "KATEGORİLER",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                            )
                        }
                        val sideCategories = listOf(
                            Triple("🖼 Resimler", QuickCategory.IMAGES, null),
                            Triple("🎬 Videolar", QuickCategory.VIDEOS, null),
                            Triple("🎵 Müzik", QuickCategory.MUSIC, null),
                            Triple("📄 Belgeler", QuickCategory.DOCUMENTS, null),
                            Triple("🗜 Sıkıştırılmış", QuickCategory.ARCHIVES, null),
                            Triple("📦 Tüm APK'lar", QuickCategory.APKS, null)
                        )
                        items(sideCategories.size) { i ->
                            val (label, cat, _) = sideCategories[i]
                            val isActive = activeView == FileManagerView.BROWSER && activeCategory == cat
                            FileActionButton(
                                text = label,
                                highlight = isActive,
                                onClick = {
                                    navigateTo(
                                        FileManagerView.BROWSER,
                                        category = cat,
                                        grid = if (cat == QuickCategory.IMAGES) true else isGridView
                                    )
                                }
                            )
                        }
                        item {
                            FileActionButton(
                                text = "📊 Analiz",
                                highlight = activeView == FileManagerView.ANALYSIS,
                                onClick = { navigateTo(FileManagerView.ANALYSIS) }
                            )
                        }
                        item {
                            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: internalRoot
                            val isActive = activeView == FileManagerView.BROWSER && activeCategory == null && currentDir.absolutePath == dl.absolutePath
                            FileActionButton(
                                text = "⬇ İndirilenler",
                                highlight = isActive,
                                onClick = {
                                    if (!dl.exists()) dl.mkdirs()
                                    navigateTo(FileManagerView.BROWSER, category = null, dir = dl)
                                }
                            )
                        }
                        item {
                            Text(
                                text = "ARAÇLAR",
                                color = TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp, bottom = 2.dp)
                            )
                        }
                        item {
                            FileActionButton(
                                text = "📡 Web & FTP",
                                highlight = activeView == FileManagerView.REMOTE,
                                onClick = { navigateTo(FileManagerView.REMOTE) }
                            )
                        }
                        item {
                            FileActionButton(
                                text = "📶 Bluetooth",
                                highlight = activeView == FileManagerView.BLUETOOTH,
                                onClick = { navigateTo(FileManagerView.BLUETOOTH) }
                            )
                        }
                        item {
                            FileActionButton(
                                text = "☁ Bulut Sürücü",
                                onClick = { showCloudDialog = true }
                            )
                        }
                        item {
                            FileActionButton(
                                text = "🗑 Geri Dönüşüm",
                                highlight = activeView == FileManagerView.TRASH,
                                onClick = { navigateTo(FileManagerView.TRASH) }
                            )
                        }
                    }
                }

                // Right Main Content Area
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeView) {
                        FileManagerView.DASHBOARD -> {}

                        FileManagerView.ANALYSIS -> {
                            val report = analysisReport
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("DEPOLAMA ANALİZİ", color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FileActionButton(text = "↻ Yenile", modifier = Modifier.wrapContentWidth(), onClick = { refreshTrigger++ })
                                        FileActionButton(text = "⌂ Ana Sayfa", highlight = true, modifier = Modifier.wrapContentWidth(), onClick = { goHomeDashboard() })
                                    }
                                }

                                if (isScanning || report == null) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = AccentCyan)
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text("Depolama ve kategoriler analiz ediliyor...", color = TextSecondary)
                                        }
                                    }
                                } else {
                                    val usedFraction = if (report.totalBytes > 0L) (report.usedBytes.toFloat() / report.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                                    val usedPct = (usedFraction * 100).toInt()

                                    // Disk Usage Summary Card
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color(0xFF121A30),
                                        border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    text = "Dolu: ${LocalWifiFileServer.formatBytes(report.usedBytes)} / ${LocalWifiFileServer.formatBytes(report.totalBytes)} (%$usedPct)",
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                Text(
                                                    text = "Boş: ${LocalWifiFileServer.formatBytes(report.freeBytes)}  •  ${report.scannedFilesCount} dosya (${LocalWifiFileServer.formatBytes(report.scannedTotalBytes)})",
                                                    color = AccentCyan,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(8.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(Color(0x28FFFFFF))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxHeight()
                                                        .fillMaxWidth(usedFraction)
                                                        .background(if (usedPct > 85) Color(0xFFFF5252) else AccentCyan)
                                                )
                                            }
                                        }
                                    }

                                    // Split: Left = Categories Breakdown, Right = Largest Files
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                                        // Categories Breakdown
                                        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("KATEGORİ DAĞILIMI", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            val catColors = mapOf(
                                                "images" to Color(0xFFFFAB40),
                                                "videos" to Color(0xFF29B6F6),
                                                "music" to Color(0xFFCE93D8),
                                                "docs" to Color(0xFFEF5350),
                                                "zip" to Color(0xFF42A5F5),
                                                "apks" to Color(0xFFFF9100),
                                                "other" to Color(0xFF90A4AE)
                                            )
                                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                                                items(report.categories.size) { idx ->
                                                    val cat = report.categories[idx]
                                                    val frac = if (report.scannedTotalBytes > 0L) (cat.totalBytes.toFloat() / report.scannedTotalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                                                    val accent = catColors[cat.id] ?: AccentCyan
                                                    var isFocused by remember { mutableStateOf(false) }
                                                    Surface(
                                                        onClick = {
                                                            val targetCat = when (cat.id) {
                                                                "images" -> QuickCategory.IMAGES
                                                                "videos" -> QuickCategory.VIDEOS
                                                                "music" -> QuickCategory.MUSIC
                                                                "docs" -> QuickCategory.DOCUMENTS
                                                                "zip" -> QuickCategory.ARCHIVES
                                                                "apks" -> QuickCategory.APKS
                                                                else -> null
                                                            }
                                                            if (targetCat != null) {
                                                                navigateTo(
                                                                    FileManagerView.BROWSER,
                                                                    category = targetCat,
                                                                    grid = if (targetCat == QuickCategory.IMAGES) true else isGridView
                                                                )
                                                            } else {
                                                                navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot)
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxWidth().onFocusChanged { isFocused = it.isFocused },
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = if (isFocused) CardBgFocused else SearchBarBg,
                                                        border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) AccentCyan else Color(0x18FFFFFF))
                                                    ) {
                                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                                Text("${cat.icon} ${cat.label}", color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                                                Text("${cat.fileCount} dosya  •  ${LocalWifiFileServer.formatBytes(cat.totalBytes)}", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                            }
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .height(4.dp)
                                                                    .clip(RoundedCornerShape(2.dp))
                                                                    .background(Color(0x22FFFFFF))
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .fillMaxHeight()
                                                                        .fillMaxWidth(frac)
                                                                        .background(accent)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // Largest Files List
                                        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text("EN BÜYÜK DOSYALAR (${report.largestFiles.size})", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            if (report.largestFiles.isEmpty()) {
                                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text("Büyük dosya bulunamadı.", color = TextSecondary)
                                                }
                                            } else {
                                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                                                    items(report.largestFiles.size, key = { report.largestFiles[it].absolutePath }) { idx ->
                                                        val f = report.largestFiles[idx]
                                                        var isFocused by remember { mutableStateOf(false) }
                                                        Surface(
                                                            onClick = { openFile(f) },
                                                            modifier = Modifier.fillMaxWidth().onFocusChanged { isFocused = it.isFocused },
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = if (isFocused) CardBgFocused else SearchBarBg,
                                                            border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) AccentCyan else Color(0x18FFFFFF))
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                                    Text(fileEmoji(f), fontSize = 16.sp)
                                                                    Spacer(modifier = Modifier.width(8.dp))
                                                                    Column {
                                                                        Text(f.name, color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                                        Text(f.parentFile?.name ?: "", color = TextSecondary, fontSize = 10.sp, maxLines = 1)
                                                                    }
                                                                }
                                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                                    Text(LocalWifiFileServer.formatBytes(f.length()), color = Color(0xFFFFAB40), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                                                    FileActionButton(text = "⋮", modifier = Modifier.wrapContentWidth(), onClick = { selectedFileForMenu = f })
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

            FileManagerView.BLUETOOTH -> {
                @Suppress("DEPRECATION")
                val btAdapter = remember(refreshTrigger) { runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull() }
                val hasBtConnect = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                val hasBtScan = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
                val btEnabled = remember(btAdapter, refreshTrigger) { runCatching { btAdapter?.isEnabled == true }.getOrDefault(false) }
                val btName = remember(btAdapter, hasBtConnect, refreshTrigger) {
                    if (!hasBtConnect) "İzin gerekli"
                    else runCatching { btAdapter?.name ?: "Android TV" }.getOrDefault("Android TV")
                }
                val btDiscoverable = remember(btAdapter, hasBtScan, refreshTrigger) {
                    if (!hasBtScan) false
                    else runCatching { btAdapter?.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE }.getOrDefault(false)
                }
                val bondedDevices = remember(btAdapter, hasBtConnect, refreshTrigger) {
                    if (!hasBtConnect || btAdapter == null) emptyList()
                    else runCatching {
                        btAdapter.bondedDevices.map { dev ->
                            (dev.name ?: "Bilinmeyen Cihaz") to (dev.address ?: "")
                        }
                    }.getOrDefault(emptyList())
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("BLUETOOTH DOSYA TRANSFERİ", color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                        FileActionButton(text = "⌂ Ana Sayfa", highlight = true, modifier = Modifier.wrapContentWidth(), onClick = { goHomeDashboard() })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                        // Left Card: Status & Actions
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF121A30),
                            border = BorderStroke(1.dp, if (btEnabled) Color(0xFF448AFF) else Color(0x28FFFFFF)),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("📶 Cihaz Durumu", color = AccentCyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = buildString {
                                        append("Durum: ")
                                        append(when {
                                            btAdapter == null -> "Bluetooth donanımı yok"
                                            btEnabled -> "Açık"
                                            else -> "Kapalı"
                                        })
                                        append("\nCihaz Adı: $btName")
                                        append("\nGörünürlük: ")
                                        append(if (btDiscoverable) "Görünür (Almaya hazır)" else "Standart")
                                    },
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Not: Bazı Android TV kutuları Bluetooth ile dosya almayı (OPP) kısıtlar. Telefonunuz hata verirse Wi-Fi / FTP transferini kullanabilirsiniz.",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                FileActionButton(
                                    text = "📡 Görünür Yap (300 sn)",
                                    highlight = true,
                                    onClick = { requestBluetoothDiscoverable() }
                                )
                                FileActionButton(
                                    text = "📥 Gelen Bluetooth Dosyaları",
                                    onClick = {
                                        val candidates = listOf(
                                            File(internalRoot, "bluetooth"),
                                            File(internalRoot, "Download/bluetooth"),
                                            File(internalRoot, "Bluetooth")
                                        )
                                        val dir = candidates.firstOrNull { it.exists() && it.isDirectory }
                                            ?: File(internalRoot, "bluetooth").apply { mkdirs() }
                                        navigateTo(FileManagerView.BROWSER, category = null, dir = dir)
                                    }
                                )
                                FileActionButton(
                                    text = "📤 Bu Cihazdan Dosya Gönder",
                                    onClick = {
                                        navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot)
                                        isSelectionMode = true
                                        selectedPaths = emptySet()
                                        Toast.makeText(context, "Göndermek istediğiniz dosyaları seçip 'Paylaş' butonuna basın.", Toast.LENGTH_LONG).show()
                                    }
                                )
                                FileActionButton(
                                    text = "📡 Wi-Fi / FTP ile Hızlı Transfer",
                                    onClick = { navigateTo(FileManagerView.REMOTE) }
                                )
                                FileActionButton(
                                    text = "⚙ Sistem Bluetooth Ayarları",
                                    onClick = { openSystemBluetoothSettings() }
                                )
                            }
                        }

                        // Right Card: Paired Devices
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF121A30),
                            border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🔗 Eşleştirilmiş Cihazlar (${bondedDevices.size})", color = Color(0xFF82B1FF), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    FileActionButton(text = "↻", modifier = Modifier.wrapContentWidth(), onClick = { refreshTrigger++ })
                                }
                                if (!hasBtConnect && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    FileActionButton(
                                        text = "Bluetooth İznini Ver",
                                        highlight = true,
                                        onClick = {
                                            bluetoothPermissionLauncher.launch(
                                                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE)
                                            )
                                        }
                                    )
                                } else if (bondedDevices.isEmpty()) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("Eşleştirilmiş Bluetooth cihazı yok.\nYeni cihaz eklemek için Sistem Bluetooth Ayarlarını açabilirsiniz.", color = TextSecondary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                                    }
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                                        items(bondedDevices.size) { idx ->
                                            val (name, addr) = bondedDevices[idx]
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = SearchBarBg,
                                                border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp)) {
                                                    Text(name, color = TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                                    if (addr.isNotBlank()) {
                                                        Text(addr, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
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

            FileManagerView.REMOTE -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("UZAKTAN YÖNETİM (WEB & FTP TRANSFER)", color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
                        FileActionButton(text = "⌂ Ana Sayfa", modifier = Modifier.wrapContentWidth(), onClick = { goHomeDashboard() })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxWidth()) {
                        // Wi-Fi / LAN Web Transfer Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF121A30),
                            border = BorderStroke(1.dp, if (wifiServerUrl != null) AccentCyan else Color(0x28FFFFFF)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("📡 Wi-Fi / LAN Web Transfer", color = AccentCyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Bilgisayar veya telefon tarayıcısından tek tıkla dosya yükleyin ve indirin.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                if (wifiServerUrl != null) {
                                    ServerBadge("Tarayıcıya bu adresi yazın:", wifiServerUrl ?: "")
                                }
                                FileActionButton(
                                    text = if (wifiServerUrl != null) "Durdur" else "Web Transferi Başlat",
                                    highlight = true,
                                    onClick = {
                                        if (wifiServerUrl != null) {
                                            wifiServer.stop()
                                            wifiServerUrl = null
                                        } else {
                                            val started = wifiServer.start()
                                            wifiServerUrl = started
                                            if (started == null) {
                                                Toast.makeText(context, "Web sunucu başlatılamadı (port meşgul).", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // FTP Server Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF121A30),
                            border = BorderStroke(1.dp, if (ftpServerUrl != null) AccentCyan else Color(0x28FFFFFF)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("📂 FTP Sunucusu", color = Color(0xFFCE93D8), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("Windows Gezgini, FileZilla veya mobil FTP uygulamalarıyla tam erişim.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                                if (ftpServerUrl != null) {
                                    ServerBadge("FTP Adresi (Şifresiz / Anonim):", ftpServerUrl ?: "")
                                }
                                FileActionButton(
                                    text = if (ftpServerUrl != null) "FTP Sunucuyu Durdur" else "FTP Sunucusunu Başlat",
                                    highlight = true,
                                    onClick = {
                                        if (ftpServerUrl != null) {
                                            ftpServer.stop()
                                            ftpServerUrl = null
                                        } else {
                                            val started = ftpServer.start()
                                            ftpServerUrl = started
                                            if (started == null) {
                                                Toast.makeText(context, "FTP sunucu başlatılamadı (port meşgul).", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            FileManagerView.TRASH -> {
                Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FileActionButton(text = "⌂ Ana Sayfa", modifier = Modifier.wrapContentWidth(), onClick = { goHomeDashboard() })
                            Text("GERİ DÖNÜŞÜM KUTUSU (${trashEntries.size})", color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        }
                        if (trashEntries.isNotEmpty()) {
                            FileActionButton(
                                text = "🗑 Çöpü Boşalt",
                                highlight = true,
                                modifier = Modifier.wrapContentWidth(),
                                onClick = {
                                    scope.launch(Dispatchers.IO) {
                                        val n = FileOperationsHelper.emptyTrash()
                                        withContext(Dispatchers.Main) {
                                            refreshTrigger++
                                            Toast.makeText(context, "$n öğe kalıcı olarak silindi.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                    }

                    if (trashEntries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Geri dönüşüm kutusu boş.", color = TextSecondary)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                            items(trashEntries.size, key = { trashEntries[it].trashFile.absolutePath }) { idx ->
                                val item = trashEntries[idx]
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SearchBarBg,
                                    border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.originalName, color = TextPrimary, fontWeight = FontWeight.Bold)
                                            Text(item.originalPath.ifBlank { "Eski konum bilinmiyor" }, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FileActionButton(text = "↩ Geri Yükle", highlight = true, modifier = Modifier.wrapContentWidth(), onClick = {
                                                scope.launch(Dispatchers.IO) {
                                                    val ok = FileOperationsHelper.restoreFromTrash(item)
                                                    withContext(Dispatchers.Main) {
                                                        refreshTrigger++
                                                        Toast.makeText(context, if (ok) "Geri yüklendi: ${item.originalName}" else "Geri yüklenemedi.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            })
                                            FileActionButton(text = "Kalıcı Sil", modifier = Modifier.wrapContentWidth(), onClick = {
                                                scope.launch(Dispatchers.IO) {
                                                    FileOperationsHelper.deleteFromTrashPermanently(item)
                                                    withContext(Dispatchers.Main) { refreshTrigger++ }
                                                }
                                            })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            FileManagerView.BROWSER -> {
                Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                    // Browser Top Bar (always includes ⌂ Ana Sayfa!)
                    if (isSelectionMode) {
                        val selectedFiles = entries.filter { selectedPaths.contains(it.absolutePath) }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("${selectedFiles.size} seçili", color = AccentCyan, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                            FileActionButton(
                                text = if (selectedPaths.size == entries.size && entries.isNotEmpty()) "Temizle" else "Tümü",
                                modifier = Modifier.wrapContentWidth(),
                                onClick = {
                                    selectedPaths = if (selectedPaths.size == entries.size) emptySet() else entries.map { it.absolutePath }.toSet()
                                }
                            )
                            FileActionButton(text = "📋 Kopyala", highlight = selectedFiles.isNotEmpty(), modifier = Modifier.wrapContentWidth(), onClick = {
                                if (selectedFiles.isNotEmpty()) {
                                    clipboardFiles = selectedFiles
                                    clipboardMode = ClipboardMode.COPY
                                    isSelectionMode = false
                                    selectedPaths = emptySet()
                                    Toast.makeText(context, "${selectedFiles.size} öğe kopyalandı.", Toast.LENGTH_SHORT).show()
                                }
                            })
                            FileActionButton(text = "✂ Kes", modifier = Modifier.wrapContentWidth(), onClick = {
                                if (selectedFiles.isNotEmpty()) {
                                    clipboardFiles = selectedFiles
                                    clipboardMode = ClipboardMode.CUT
                                    isSelectionMode = false
                                    selectedPaths = emptySet()
                                    Toast.makeText(context, "${selectedFiles.size} öğe kesildi.", Toast.LENGTH_SHORT).show()
                                }
                            })
                            FileActionButton(text = "📤 Paylaş", modifier = Modifier.wrapContentWidth(), onClick = { shareFilesViaSystem(selectedFiles) })
                            FileActionButton(text = "🗑 Çöpe Taşı", modifier = Modifier.wrapContentWidth(), onClick = {
                                val targets = selectedFiles.toList()
                                isSelectionMode = false
                                selectedPaths = emptySet()
                                scope.launch(Dispatchers.IO) {
                                    var count = 0
                                    targets.forEach { if (FileOperationsHelper.moveToTrash(it)) count++ }
                                    withContext(Dispatchers.Main) {
                                        refreshTrigger++
                                        Toast.makeText(context, "$count öğe geri dönüşüme taşındı.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            })
                            FileActionButton(text = "✕", modifier = Modifier.wrapContentWidth(), onClick = {
                                isSelectionMode = false
                                selectedPaths = emptySet()
                            })
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FileActionButton(text = "⌂ Ana Sayfa", highlight = true, modifier = Modifier.wrapContentWidth(), onClick = { goHomeDashboard() })
                            FileActionButton(
                                text = "← Geri",
                                modifier = Modifier.wrapContentWidth(),
                                onClick = { navigateBack() }
                            )
                            Text(
                                text = activeCategory?.label ?: currentDir.absolutePath,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (clipboardFiles.isNotEmpty() && activeCategory == null) {
                                FileActionButton(text = "📋 Yapıştır (${clipboardFiles.size})", highlight = true, modifier = Modifier.wrapContentWidth(), onClick = { pasteClipboard() })
                            }
                            FileActionButton(text = "☑ Seç", modifier = Modifier.wrapContentWidth(), onClick = {
                                isSelectionMode = true
                                selectedPaths = emptySet()
                            })
                            if (activeCategory == null) {
                                FileActionButton(
                                    text = "⇅ ${sortMode.label}",
                                    modifier = Modifier.wrapContentWidth(),
                                    onClick = {
                                        val modes = FileSortMode.entries
                                        sortMode = modes[(modes.indexOf(sortMode) + 1) % modes.size]
                                    }
                                )
                            }
                            FileActionButton(text = if (isGridView) "☰ Liste" else "⊞ Izgara", modifier = Modifier.wrapContentWidth(), onClick = { isGridView = !isGridView })
                            if (activeCategory == null) {
                                FileActionButton(text = "+ Klasör", modifier = Modifier.wrapContentWidth(), onClick = { showNewFolderDialog = true })
                            }
                            FileActionButton(text = "↻", modifier = Modifier.wrapContentWidth(), onClick = { refreshTrigger++ })
                        }
                    }

                    // File List / Grid
                    if (isScanning) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = AccentCyan)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Dosyalar taranıyor...", color = TextSecondary)
                            }
                        }
                    } else if (entries.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (activeCategory != null) "Cihazda bu kategoride dosya bulunamadı." else "Bu klasör boş.",
                                color = TextSecondary
                            )
                        }
                    } else if (isGridView) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(entries.size, key = { entries[it].absolutePath }) { idx ->
                                val file = entries[idx]
                                val isSelected = selectedPaths.contains(file.absolutePath)
                                var isFocused by remember { mutableStateOf(false) }
                                Surface(
                                    onClick = {
                                        if (isSelectionMode) toggleSelect(file)
                                        else if (file.isDirectory) { navigateTo(FileManagerView.BROWSER, category = null, dir = file) }
                                        else openFile(file)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(134.dp)
                                        .onFocusChanged { isFocused = it.isFocused }
                                        .onKeyEvent { ev ->
                                            if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                                                selectedFileForMenu = file
                                                true
                                            } else false
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = when {
                                        isSelected -> Color(0x3300E5FF)
                                        isFocused -> CardBgFocused
                                        else -> SearchBarBg
                                    },
                                    border = BorderStroke(if (isFocused || isSelected) 2.dp else 1.dp, if (isFocused || isSelected) AccentCyan else Color(0x18FFFFFF))
                                ) {
                                    val isMediaThumb = isThumbnailSupported(file)
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (isMediaThumb) {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                FileThumbnailBox(
                                                    file = file,
                                                    emojiSize = 30.sp,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .weight(1f)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .background(Color(0xCC060913))
                                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = file.name,
                                                        color = if (isFocused) AccentCyan else TextPrimary,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier.fillMaxWidth()
                                                    )
                                                }
                                            }
                                        } else {
                                            Column(
                                                modifier = Modifier.align(Alignment.Center).padding(8.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text(fileEmoji(file), fontSize = 32.sp)
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    file.name,
                                                    color = if (isFocused) AccentCyan else TextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                        if (isSelectionMode) {
                                            Text(
                                                text = if (isSelected) "☑" else "☐",
                                                color = if (isSelected) AccentCyan else Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .background(Color(0xAA000000), RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                            items(entries.size, key = { entries[it].absolutePath }) { idx ->
                                val file = entries[idx]
                                val isSelected = selectedPaths.contains(file.absolutePath)
                                var isFocused by remember { mutableStateOf(false) }
                                Surface(
                                    onClick = {
                                        if (isSelectionMode) toggleSelect(file)
                                        else if (file.isDirectory) { navigateTo(FileManagerView.BROWSER, category = null, dir = file) }
                                        else openFile(file)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { isFocused = it.isFocused }
                                        .onKeyEvent { ev ->
                                            if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                                                selectedFileForMenu = file
                                                true
                                            } else false
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isSelected -> Color(0x3300E5FF)
                                        isFocused -> CardBgFocused
                                        else -> SearchBarBg
                                    },
                                    border = BorderStroke(if (isFocused || isSelected) 1.5.dp else 1.dp, if (isFocused || isSelected) AccentCyan else Color(0x18FFFFFF))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            if (isSelectionMode) {
                                                Text(if (isSelected) "☑" else "☐", color = if (isSelected) AccentCyan else TextSecondary, fontSize = 18.sp, modifier = Modifier.padding(end = 10.dp))
                                            }
                                            if (isThumbnailSupported(file)) {
                                                FileThumbnailBox(
                                                    file = file,
                                                    emojiSize = 18.sp,
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                )
                                            } else {
                                                Text(fileEmoji(file), fontSize = 18.sp)
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(file.name, color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (activeCategory != null) {
                                                    Text(file.parentFile?.name ?: "", color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                }
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(if (file.isDirectory) "Klasör" else LocalWifiFileServer.formatBytes(file.length()), color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                                            if (!isSelectionMode) {
                                                FileActionButton(text = "⋮", modifier = Modifier.wrapContentWidth(), onClick = { selectedFileForMenu = file })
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
            }
        }

        // Built-in Full-Screen Image Viewer Overlay (D-pad Left/Right + instant Back)
        val currentPreview = previewImageFile
        if (currentPreview != null) {
            val imageList = remember(entries) {
                entries.filter { it.isFile && it.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") }
            }
            val currentIdx = imageList.indexOfFirst { it.absolutePath == currentPreview.absolutePath }
            var bitmap by remember(currentPreview.absolutePath) { mutableStateOf<Bitmap?>(null) }
            var isLoadingBitmap by remember(currentPreview.absolutePath) { mutableStateOf(true) }
            val viewerFocus = remember { FocusRequester() }

            LaunchedEffect(currentPreview.absolutePath) {
                isLoadingBitmap = true
                bitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(currentPreview, 1920, 1080) }
                isLoadingBitmap = false
            }
            LaunchedEffect(Unit) {
                delay(60)
                runCatching { viewerFocus.requestFocus() }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF804060D))
                    .focusRequester(viewerFocus)
                    .focusable()
                    .onKeyEvent { ev ->
                        if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                            when (ev.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    if (imageList.isNotEmpty() && currentIdx in imageList.indices) {
                                        previewImageFile = imageList[(currentIdx + 1) % imageList.size]
                                    }
                                    true
                                }
                                KeyEvent.KEYCODE_DPAD_LEFT -> {
                                    if (imageList.isNotEmpty() && currentIdx in imageList.indices) {
                                        previewImageFile = imageList[(currentIdx - 1 + imageList.size) % imageList.size]
                                    }
                                    true
                                }
                                else -> false
                            }
                        } else false
                    }
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = currentPreview.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 16.dp, bottom = 70.dp, start = 24.dp, end = 24.dp)
                    )
                } else if (isLoadingBitmap) {
                    CircularProgressIndicator(color = AccentCyan, modifier = Modifier.align(Alignment.Center))
                } else {
                    Text(
                        text = "Resim yüklenemedi veya dosya bozuk.",
                        color = TextSecondary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Bottom Control Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0xCC060913))
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentPreview.name,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val posText = if (currentIdx >= 0 && imageList.size > 1) "${currentIdx + 1} / ${imageList.size}  •  Sol/Sağ ile geçiş" else LocalWifiFileServer.formatBytes(currentPreview.length())
                        Text(text = posText, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (imageList.size > 1 && currentIdx >= 0) {
                            FileActionButton(text = "◀ Önceki", modifier = Modifier.wrapContentWidth(), onClick = {
                                previewImageFile = imageList[(currentIdx - 1 + imageList.size) % imageList.size]
                            })
                            FileActionButton(text = "Sonraki ▶", modifier = Modifier.wrapContentWidth(), onClick = {
                                previewImageFile = imageList[(currentIdx + 1) % imageList.size]
                            })
                        }
                        FileActionButton(text = "↗ Harici Aç", modifier = Modifier.wrapContentWidth(), onClick = {
                            val target = currentPreview
                            previewImageFile = null
                            openFile(target, forceExternal = true)
                        })
                        FileActionButton(text = "✕ Kapat", highlight = true, modifier = Modifier.wrapContentWidth(), onClick = {
                            previewImageFile = null
                        })
                    }
                }
            }
        }

        // File Context Menu Dialog
        val menuFile = selectedFileForMenu
        if (menuFile != null) {
            Dialog(onDismissRequest = { selectedFileForMenu = null }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.width(320.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(menuFile.name, color = AccentCyan, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (menuFile.extension.equals("zip", ignoreCase = true)) {
                            FileActionButton(text = "🗜 Buraya Çıkar (Unzip)", highlight = true, onClick = {
                                val targetParent = menuFile.parentFile ?: currentDir
                                selectedFileForMenu = null
                                scope.launch(Dispatchers.IO) {
                                    val res = FileOperationsHelper.unzipFile(menuFile, targetParent)
                                    withContext(Dispatchers.Main) {
                                        refreshTrigger++
                                        res.fold(
                                            onSuccess = { outDir -> Toast.makeText(context, "Çıkarıldı: ${outDir.name}", Toast.LENGTH_LONG).show() },
                                            onFailure = { err -> Toast.makeText(context, "ZIP hatası: ${err.localizedMessage}", Toast.LENGTH_LONG).show() }
                                        )
                                    }
                                }
                            })
                        }
                        FileActionButton(text = "📤 Paylaş (Bluetooth / Uygulama)", onClick = {
                            selectedFileForMenu = null
                            shareFilesViaSystem(listOf(menuFile))
                        })
                        FileActionButton(text = "📋 Kopyala", onClick = {
                            clipboardFiles = listOf(menuFile)
                            clipboardMode = ClipboardMode.COPY
                            selectedFileForMenu = null
                            Toast.makeText(context, "Kopyalandı: ${menuFile.name}", Toast.LENGTH_SHORT).show()
                        })
                        FileActionButton(text = "✂ Kes (Taşı)", onClick = {
                            clipboardFiles = listOf(menuFile)
                            clipboardMode = ClipboardMode.CUT
                            selectedFileForMenu = null
                            Toast.makeText(context, "Kesildi: ${menuFile.name}", Toast.LENGTH_SHORT).show()
                        })
                        FileActionButton(text = "✏ Yeniden Adlandır", onClick = {
                            renamingFile = menuFile
                            selectedFileForMenu = null
                        })
                        FileActionButton(text = "🗑 Geri Dönüşüme Taşı", onClick = {
                            val target = menuFile
                            selectedFileForMenu = null
                            scope.launch(Dispatchers.IO) {
                                val ok = FileOperationsHelper.moveToTrash(target)
                                withContext(Dispatchers.Main) {
                                    refreshTrigger++
                                    Toast.makeText(context, if (ok) "Geri dönüşüm kutusuna taşındı." else "Taşınamadı.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        })
                        FileActionButton(text = "⚠ Kalıcı Sil", onClick = {
                            val target = menuFile
                            selectedFileForMenu = null
                            scope.launch(Dispatchers.IO) {
                                val ok = runCatching { target.deleteRecursively() }.getOrDefault(false)
                                withContext(Dispatchers.Main) {
                                    refreshTrigger++
                                    Toast.makeText(context, if (ok) "Kalıcı olarak silindi." else "Silinemedi.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        })
                        FileActionButton(text = "İptal", onClick = { selectedFileForMenu = null })
                    }
                }
            }
        }

        if (showNewFolderDialog) {
            SimpleTextInputDialog(
                title = "Yeni Klasör Oluştur",
                initialValue = "",
                placeholder = "Klasör adı...",
                onConfirm = { name ->
                    val trimmed = name.trim()
                    val isValidName = trimmed.isNotBlank() && trimmed != "." && trimmed != ".." && !trimmed.contains('/') && !trimmed.contains('\\')
                    if (isValidName) {
                        val created = File(currentDir, trimmed).mkdirs()
                        refreshTrigger++
                        Toast.makeText(context, if (created) "Klasör oluşturuldu." else "Oluşturulamadı.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Geçersiz klasör adı.", Toast.LENGTH_SHORT).show()
                    }
                    showNewFolderDialog = false
                },
                onDismiss = { showNewFolderDialog = false }
            )
        }

        val targetRename = renamingFile
        if (targetRename != null) {
            SimpleTextInputDialog(
                title = "Yeniden Adlandır",
                initialValue = targetRename.name,
                placeholder = "Yeni ad...",
                onConfirm = { newName ->
                    val trimmed = newName.trim()
                    val isValidName = trimmed.isNotBlank() && trimmed != "." && trimmed != ".." && !trimmed.contains('/') && !trimmed.contains('\\')
                    if (isValidName && trimmed != targetRename.name) {
                        val ok = targetRename.renameTo(File(targetRename.parentFile, trimmed))
                        refreshTrigger++
                        Toast.makeText(context, if (ok) "Ad değiştirildi." else "Değiştirilemedi.", Toast.LENGTH_SHORT).show()
                    } else if (!isValidName) {
                        Toast.makeText(context, "Geçersiz dosya adı.", Toast.LENGTH_SHORT).show()
                    }
                    renamingFile = null
                },
                onDismiss = { renamingFile = null }
            )
        }

        if (showCloudDialog) {
            Dialog(onDismissRequest = { showCloudDialog = false }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.dp, AccentCyan),
                    modifier = Modifier.width(340.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("BULUT DEPOLAMA", color = AccentCyan, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Kurulu uygulama varsa doğrudan açılır; yoksa ekstra SDK/sunucu yükü olmadan yerleşik tarayıcıyla güvenli oturum açılır.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                        listOf(
                            Triple("Google Drive", "com.google.android.apps.docs", "https://drive.google.com"),
                            Triple("Microsoft OneDrive", "com.microsoft.skydrive", "https://onedrive.live.com"),
                            Triple("Dropbox", "com.dropbox.android", "https://www.dropbox.com"),
                            Triple("Yandex Disk", "ru.yandex.disk", "https://disk.yandex.com")
                        ).forEach { (name, pkg, url) ->
                            val installedIntent = remember(pkg) { context.packageManager.getLaunchIntentForPackage(pkg) }
                            val suffix = if (installedIntent != null) " (Uygulama)" else " (Web)"
                            FileActionButton(text = "☁ $name$suffix", onClick = {
                                showCloudDialog = false
                                if (installedIntent != null) {
                                    runCatching { context.startActivity(installedIntent) }
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(context, TvBrowserActivity::class.java).apply {
                                            putExtra("initial_url", url)
                                        })
                                    }.onFailure { Toast.makeText(context, "Dizdar Browser etkin değil.", Toast.LENGTH_SHORT).show() }
                                }
                            })
                        }
                        FileActionButton(text = "Kapat", onClick = { showCloudDialog = false })
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerBadge(label: String, url: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0x2800E5FF),
        border = BorderStroke(1.dp, AccentCyan),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(text = label, color = TextSecondary, fontSize = 11.sp)
            Text(text = url, color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val VIDEO_THUMB_EXTENSIONS = setOf("mp4", "mkv", "avi", "webm", "mov", "ts", "flv")
private val thumbnailCache = LruCache<String, Bitmap>(80)

private fun isThumbnailSupported(file: File): Boolean {
    if (!file.isFile) return false
    val ext = file.extension.lowercase()
    return ext in IMAGE_EXTENSIONS || ext in VIDEO_THUMB_EXTENSIONS
}

@Suppress("DEPRECATION")
private fun loadFileThumbnail(file: File): Bitmap? {
    val key = "${file.absolutePath}_${file.lastModified()}"
    thumbnailCache.get(key)?.let { return it }
    val ext = file.extension.lowercase()
    val bmp = try {
        when {
            ext in IMAGE_EXTENSIONS -> decodeSampledBitmap(file, 260, 180)
            ext in VIDEO_THUMB_EXTENSIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ThumbnailUtils.createVideoThumbnail(file, Size(260, 180), null)
                } else {
                    ThumbnailUtils.createVideoThumbnail(file.absolutePath, MediaStore.Images.Thumbnails.MINI_KIND)
                }
            }
            else -> null
        }
    } catch (_: Throwable) {
        null
    }
    if (bmp != null) {
        thumbnailCache.put(key, bmp)
    }
    return bmp
}

@Composable
private fun FileThumbnailBox(
    file: File,
    emojiSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier
) {
    val key = "${file.absolutePath}_${file.lastModified()}"
    var bitmap by remember(key) { mutableStateOf(thumbnailCache.get(key)) }

    LaunchedEffect(key) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) { loadFileThumbnail(file) }
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF0C1222)),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = file.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (file.extension.lowercase() in VIDEO_THUMB_EXTENSIONS) {
                Text(
                    text = "▶",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .background(Color(0x99000000), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        } else {
            Text(text = fileEmoji(file), fontSize = emojiSize)
        }
    }
}

private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        var inSampleSize = 1
        val (height, width) = options.outHeight to options.outWidth
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    } catch (_: Throwable) {
        null
    }
}

private fun fileEmoji(file: File): String = when {
    file.isDirectory -> "📁"
    file.extension.equals("apk", true) -> "📦"
    file.extension.lowercase() in setOf("mp4", "mkv", "avi", "m3u8", "m3u") -> "🎬"
    file.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp") -> "🖼"
    file.extension.lowercase() in setOf("mp3", "wav", "flac", "aac", "ogg") -> "🎵"
    file.extension.lowercase() in setOf("zip", "rar", "7z") -> "🗜"
    else -> "📄"
}

@Composable
private fun SimpleTextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.dp, AccentCyan),
            modifier = Modifier.width(340.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = title, color = AccentCyan, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    placeholder = { Text(placeholder, color = TextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = Color(0x33FFFFFF)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = "Kaydet", highlight = true, onClick = { onConfirm(value) })
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = "İptal", onClick = onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun FileActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    highlight: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        shape = RoundedCornerShape(8.dp),
        color = when {
            isFocused -> AccentCyan
            highlight -> Color(0x2800E5FF)
            else -> SearchBarBg
        },
        border = BorderStroke(1.dp, if (isFocused || highlight) AccentCyan else Color(0x22FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart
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
