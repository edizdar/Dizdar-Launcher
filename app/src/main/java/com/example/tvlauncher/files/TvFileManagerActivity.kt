package com.example.tvlauncher.files

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.tvlauncher.R
import com.example.tvlauncher.browser.TvBrowserActivity
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

class TvFileManagerActivity : ComponentActivity() {

    private var activeWifiServer: LocalWifiFileServer? = null
    private var activeFtpServer: LocalFtpServer? = null
    private var isEnglishState by mutableStateOf(false)

    private fun resolveIsEnglish(intent: Intent?): Boolean {
        if (intent != null && intent.hasExtra("is_english")) {
            val v = intent.getBooleanExtra("is_english", false)
            FileManagerPrefs.saveEnglishPref(this, v)
            return v
        }
        return FileManagerPrefs.getSavedEnglishPref(this) ?: (Locale.getDefault().language != "tr")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isEnglishState = resolveIsEnglish(intent)
        setContent {
            TvLauncherTheme {
                TvFileManagerScreen(
                    isEnglish = isEnglishState,
                    onRegisterServers = { wifi, ftp ->
                        activeWifiServer = wifi
                        activeFtpServer = ftp
                    },
                    onClose = { finishAndRemoveTask() }
                )
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_MODERATE) {
            thumbnailCache.evictAll()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onLowMemory() {
        super.onLowMemory()
        thumbnailCache.evictAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Stop servers cleanly without Process.killProcess(myPid())
        activeWifiServer?.stop()
        activeFtpServer?.stop()
        activeWifiServer = null
        activeFtpServer = null
    }
}

private enum class ClipboardMode { COPY, CUT }
private enum class FileSortMode { NAME, SIZE, DATE }
private enum class FileManagerView { DASHBOARD, BROWSER, TRASH, REMOTE, BLUETOOTH, ANALYSIS }

private enum class FileIconKind {
    STORAGE, APK, DOWNLOAD, CLOUD, REMOTE, ANALYSIS, IMAGE, VIDEO, MUSIC, DOC, ARCHIVE, BLUETOOTH, TRASH, FOLDER, FILE
}

private enum class QuickCategory(val extensions: Set<String>, val iconKind: FileIconKind) {
    IMAGES(setOf("jpg", "jpeg", "png", "webp", "gif", "bmp"), FileIconKind.IMAGE),
    VIDEOS(setOf("mp4", "mkv", "avi", "webm", "mov", "m3u8", "m3u", "ts", "flv"), FileIconKind.VIDEO),
    MUSIC(setOf("mp3", "wav", "flac", "aac", "ogg", "m4a"), FileIconKind.MUSIC),
    DOCUMENTS(setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml"), FileIconKind.DOC),
    ARCHIVES(setOf("zip", "rar", "7z", "tar", "gz"), FileIconKind.ARCHIVE),
    APKS(setOf("apk"), FileIconKind.APK),
    ANALYSIS(emptySet(), FileIconKind.ANALYSIS);

    fun label(isEnglish: Boolean): String = when (this) {
        IMAGES -> if (isEnglish) "Images" else "Resimler"
        VIDEOS -> if (isEnglish) "Videos" else "Videolar"
        MUSIC -> if (isEnglish) "Music" else "Müzik"
        DOCUMENTS -> if (isEnglish) "Documents" else "Belgeler"
        ARCHIVES -> if (isEnglish) "Archives (ZIP)" else "Sıkıştırılmış (ZIP)"
        APKS -> if (isEnglish) "All APKs" else "Tüm APK'lar"
        ANALYSIS -> if (isEnglish) "Storage Analysis" else "Depolama Analizi"
    }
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
    val iconKind: FileIconKind,
    val accent: Color,
    val onClick: () -> Unit
)

private data class PreviewImageState(
    val current: File,
    val images: List<File>
)

private sealed class PendingDestructiveAction {
    data class PermanentDeleteFile(val file: File) : PendingDestructiveAction()
    data class PermanentDeleteTrashItem(val entry: TrashEntry) : PendingDestructiveAction()
    data object EmptyTrash : PendingDestructiveAction()
}

@Composable
private fun TvFileManagerScreen(
    isEnglish: Boolean,
    onRegisterServers: (LocalWifiFileServer, LocalFtpServer) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val internalRoot = remember { Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0") }
    var activeView by remember { mutableStateOf(FileManagerView.DASHBOARD) }
    var currentDir by remember { mutableStateOf(internalRoot) }
    val currentDirRef = remember { AtomicReference(internalRoot) }
    LaunchedEffect(currentDir) { currentDirRef.set(currentDir) }

    var activeCategory by remember { mutableStateOf<QuickCategory?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }
    var entries by remember { mutableStateOf<List<File>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var trashEntries by remember { mutableStateOf<List<TrashEntry>>(emptyList()) }
    var analysisReport by remember { mutableStateOf<StorageAnalysisReport?>(null) }
    var isScanning by remember { mutableStateOf(false) }

    var storageRoots by remember {
        mutableStateOf(listOf((if (isEnglish) "Internal Storage" else "Dahili Depolama") to internalRoot.absolutePath))
    }
    var storageSummaries by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val storageRootsRef = remember { AtomicReference(listOf(internalRoot)) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortMode by remember { mutableStateOf(FileSortMode.NAME) }
    var isGridView by remember { mutableStateOf(false) }
    var compactSidebarOpen by remember { mutableStateOf(false) }

    var clipboardFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMode by remember { mutableStateOf<ClipboardMode?>(null) }
    var isBusyOperation by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf<String?>(null) }

    var selectedFileForMenu by remember { mutableStateOf<File?>(null) }
    var pendingDestructive by remember { mutableStateOf<PendingDestructiveAction?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renamingFile by remember { mutableStateOf<File?>(null) }
    var showCloudDialog by remember { mutableStateOf(false) }
    var previewImageState by remember { mutableStateOf<PreviewImageState?>(null) }
    var lastInteractedFilePath by remember { mutableStateOf<String?>(null) }
    var restoreFocusNonce by remember { mutableStateOf(0) }
    var wasOverlayOpen by remember { mutableStateOf(false) }

    var wifiServerUrl by remember { mutableStateOf<String?>(null) }
    var wifiQuickUrl by remember { mutableStateOf<String?>(null) }
    var wifiSessionPin by remember { mutableStateOf("") }
    var ftpServerUrl by remember { mutableStateOf<String?>(null) }
    var ftpSessionPin by remember { mutableStateOf("") }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val wifiServer = remember {
        LocalWifiFileServer(
            getCurrentDir = { currentDirRef.get() },
            onFilesChanged = { mainHandler.post { refreshTrigger++ } },
            getAllowedRoots = { storageRootsRef.get() },
            isEnglishProvider = { isEnglish }
        )
    }
    val ftpServer = remember {
        LocalFtpServer(
            rootDir = internalRoot,
            onFilesChanged = { mainHandler.post { refreshTrigger++ } }
        )
    }

    DisposableEffect(wifiServer, ftpServer) {
        onRegisterServers(wifiServer, ftpServer)
        onDispose {
            wifiServer.stop()
            ftpServer.stop()
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTrigger++ }

    val bluetoothDiscoverableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        refreshTrigger++
        if (result.resultCode > 0) {
            Toast.makeText(
                context,
                if (isEnglish) "Device is Bluetooth discoverable for ${result.resultCode}s."
                else "Cihaz ${result.resultCode} saniye boyunca Bluetooth ile görünür.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTrigger++ }

    val hasStoragePermission = remember(refreshTrigger) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
            else -> ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    // Request scoped/legacy media permissions automatically when needed
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !hasStoragePermission) {
            storagePermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasStoragePermission) {
            val hasMediaImages = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            if (!hasMediaImages) {
                storagePermissionLauncher.launch(arrayOf(Manifest.permission.READ_MEDIA_IMAGES))
            }
        }
    }

    // Load storage roots and StatFs summaries strictly off Main thread
    LaunchedEffect(refreshTrigger, isEnglish) {
        val (loadedRoots, loadedSummaries) = withContext(Dispatchers.IO) {
            val rawRoots = ScreensaverMediaLoader.getStorageRoots().ifEmpty {
                listOf("Dahili Depolama" to internalRoot.absolutePath)
            }.map { (label, path) ->
                val localized = if (isEnglish && label == "Dahili Depolama") {
                    "Internal Storage"
                } else if (isEnglish && label.startsWith("USB / Harici")) {
                    label.replace("USB / Harici", "USB / External")
                } else label
                localized to path
            }
            val summaries = rawRoots.associate { (_, p) -> p to FileOperationsHelper.getStorageSummary(p) }
            rawRoots to summaries
        }
        storageRoots = loadedRoots
        storageSummaries = loadedSummaries
        storageRootsRef.set(loadedRoots.map { File(it.second) })
    }

    // Load view content strictly off Main thread with coroutine cancellation checks
    LaunchedEffect(activeView, currentDir, activeCategory, sortMode, refreshTrigger, storageRoots, isEnglish) {
        when (activeView) {
            FileManagerView.ANALYSIS -> {
                isScanning = true
                analysisReport = withContext(Dispatchers.IO) {
                    val roots = storageRoots.map { File(it.second) }
                    FileOperationsHelper.analyzeStorage(
                        roots = roots,
                        isEnglish = isEnglish,
                        isActive = { isActive }
                    )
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
                            FileOperationsHelper.findLargestFiles(roots, isActive = { isActive })
                        } else {
                            FileOperationsHelper.scanStorageByExtensions(roots, cat.extensions, isActive = { isActive })
                        }
                    }
                    isScanning = false
                } else {
                    isScanning = false
                    entries = withContext(Dispatchers.IO) {
                        val raw = runCatching {
                            (currentDir.listFiles() ?: emptyArray()).filter { !it.name.startsWith(".") }
                        }.getOrDefault(emptyList())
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
        searchQuery = ""
        showSearchBar = false
        compactSidebarOpen = false
        activeView = view
        activeCategory = category
        currentDir = dir
        isGridView = grid
    }

    fun goHomeDashboard() {
        navStack.clear()
        isSelectionMode = false
        selectedPaths = emptySet()
        searchQuery = ""
        showSearchBar = false
        compactSidebarOpen = false
        activeCategory = null
        activeView = FileManagerView.DASHBOARD
    }

    fun navigateBack() {
        when {
            pendingDestructive != null -> pendingDestructive = null
            previewImageState != null -> previewImageState = null
            selectedFileForMenu != null -> selectedFileForMenu = null
            showNewFolderDialog -> showNewFolderDialog = false
            renamingFile != null -> renamingFile = null
            showCloudDialog -> showCloudDialog = false
            compactSidebarOpen -> compactSidebarOpen = false
            showSearchBar -> {
                showSearchBar = false
                searchQuery = ""
            }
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

    BackHandler(enabled = true) { navigateBack() }

    fun requestAllFilesPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val attempts = listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
            for (intent in attempts) {
                try {
                    context.startActivity(intent)
                    return
                } catch (_: ActivityNotFoundException) {
                    // Try next fallback
                } catch (_: Exception) {
                    // Try next fallback
                }
            }
            Toast.makeText(
                context,
                if (isEnglish) "This Android TV firmware does not expose the All Files Access screen. Grant permission via Settings > Apps > Permissions."
                else "Bu Android TV yazılımında Tüm Dosya İzni ekranı bulunmuyor. İzinleri Ayarlar > Uygulamalar > İzinler bölümünden açın.",
                Toast.LENGTH_LONG
            ).show()
        } else {
            storagePermissionLauncher.launch(
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    fun openFile(file: File, forceExternal: Boolean = false, explicitImageList: List<File>? = null) {
        lastInteractedFilePath = file.absolutePath
        val ext = file.extension.lowercase()
        if (ext == "zip") {
            selectedFileForMenu = file
            return
        }
        if (!forceExternal && ext in IMAGE_EXTENSIONS) {
            val imgs = (explicitImageList ?: entries).filter { it.isFile && it.extension.lowercase() in IMAGE_EXTENSIONS }
            previewImageState = PreviewImageState(
                current = file,
                images = if (imgs.any { it.absolutePath == file.absolutePath }) imgs else listOf(file)
            )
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
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                if (isEnglish) "No app found to open this file." else "Bu dosyayı açacak uygulama bulunamadı.",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(
                context,
                if (isEnglish) "Cannot open file: ${e.localizedMessage}" else "Dosya açılamadı: ${e.localizedMessage}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun shareFilesViaSystem(files: List<File>) {
        val validFiles = files.filter { it.isFile && it.exists() }
        if (validFiles.isEmpty()) {
            Toast.makeText(
                context,
                if (isEnglish) "Select at least one file to share." else "Paylaşmak için en az bir dosya seçin.",
                Toast.LENGTH_SHORT
            ).show()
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
            val chooserTitle = if (isEnglish) "Share (Bluetooth / App)" else "Paylaş (Bluetooth / Uygulama)"
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (e: Exception) {
            Toast.makeText(
                context,
                if (isEnglish) "Could not open system share: ${e.localizedMessage}" else "Sistem paylaşımı açılamadı: ${e.localizedMessage}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun requestBluetoothDiscoverable() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val needed = listOf(
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            ).filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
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
            Toast.makeText(
                context,
                if (isEnglish) "This TV does not support Bluetooth discoverability requests."
                else "Bu TV cihazında Bluetooth görünürlük isteği desteklenmiyor.",
                Toast.LENGTH_LONG
            ).show()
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
        Toast.makeText(
            context,
            if (isEnglish) "Could not open Bluetooth settings." else "Sistem Bluetooth ayarları açılamadı.",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun pasteClipboard() {
        if (clipboardFiles.isEmpty() || isBusyOperation) return
        val mode = clipboardMode ?: return
        val filesToPaste = clipboardFiles.toList()
        // Snapshot target directory on Main thread so navigating mid-paste never splits files
        val targetDirSnapshot = currentDir

        isBusyOperation = true
        busyMessage = if (isEnglish) {
            if (mode == ClipboardMode.CUT) "Moving ${filesToPaste.size} item(s)..." else "Copying ${filesToPaste.size} item(s)..."
        } else {
            if (mode == ClipboardMode.CUT) "${filesToPaste.size} öğe taşınıyor..." else "${filesToPaste.size} öğe kopyalanıyor..."
        }

        scope.launch(Dispatchers.IO) {
            val movedSources = mutableSetOf<String>()
            var successCount = 0
            for ((index, src) in filesToPaste.withIndex()) {
                withContext(Dispatchers.Main) {
                    busyMessage = if (isEnglish) {
                        "${if (mode == ClipboardMode.CUT) "Moving" else "Copying"} (${index + 1}/${filesToPaste.size}): ${src.name}"
                    } else {
                        "${if (mode == ClipboardMode.CUT) "Taşınıyor" else "Kopyalanıyor"} (${index + 1}/${filesToPaste.size}): ${src.name}"
                    }
                }
                try {
                    if (!src.exists() || FileOperationsHelper.isSymlink(src)) continue
                    val desiredDest = File(targetDirSnapshot, src.name)
                    val srcCanon = src.canonicalPath
                    val targetDirCanon = targetDirSnapshot.canonicalPath
                    // Prevent copying/moving folder into itself or its own descendant
                    if (targetDirCanon == srcCanon || targetDirCanon.startsWith(srcCanon + File.separator)) {
                        continue
                    }
                    // Never silently overwrite existing files/folders: resolve non-colliding name
                    val dest = FileOperationsHelper.resolveNonCollidingTarget(desiredDest)

                    val ok = if (mode == ClipboardMode.CUT && src.renameTo(dest)) {
                        true
                    } else {
                        val copied = FileOperationsHelper.copySkippingSymlinks(src, dest)
                        if (copied) {
                            if (mode == ClipboardMode.CUT) {
                                val deleted = src.deleteRecursively()
                                if (!deleted) {
                                    dest.deleteRecursively()
                                    false
                                } else true
                            } else true
                        } else {
                            dest.deleteRecursively()
                            false
                        }
                    }
                    if (ok) {
                        successCount++
                        movedSources.add(src.absolutePath)
                    }
                } catch (_: Exception) {}
            }
            withContext(Dispatchers.Main) {
                if (mode == ClipboardMode.CUT) {
                    val remaining = clipboardFiles.filterNot { it.absolutePath in movedSources }
                    clipboardFiles = remaining
                    if (remaining.isEmpty()) clipboardMode = null
                }
                isBusyOperation = false
                busyMessage = null
                refreshTrigger++
                Toast.makeText(
                    context,
                    if (isEnglish) "$successCount item(s) pasted." else "$successCount öğe yapıştırıldı.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun toggleSelect(file: File) {
        val p = file.absolutePath
        selectedPaths = if (selectedPaths.contains(p)) selectedPaths - p else selectedPaths + p
    }

    val anyOverlayOpen = previewImageState != null ||
        selectedFileForMenu != null ||
        pendingDestructive != null ||
        showNewFolderDialog ||
        renamingFile != null ||
        showCloudDialog ||
        isBusyOperation

    LaunchedEffect(anyOverlayOpen) {
        if (wasOverlayOpen && !anyOverlayOpen) {
            restoreFocusNonce++
        }
        wasOverlayOpen = anyOverlayOpen
    }

    val hasActiveServer = wifiServerUrl != null || ftpServerUrl != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1024), Color(0xFF050814))))
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Persistent Active Remote Server Banner (so user never forgets open LAN servers)
            if (hasActiveServer && activeView != FileManagerView.REMOTE) {
                Surface(
                    color = Color(0xCC0D2E38),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val activeInfo = buildString {
                            if (wifiServerUrl != null) append("Web: $wifiServerUrl (PIN: $wifiSessionPin)")
                            if (wifiServerUrl != null && ftpServerUrl != null) append("   •   ")
                            if (ftpServerUrl != null) append("FTP: $ftpServerUrl (PIN: $ftpSessionPin)")
                        }
                        Text(
                            text = if (isEnglish) "Active Server — $activeInfo" else "Aktif Sunucu — $activeInfo",
                            color = AccentCyan,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        FileActionButton(
                            text = if (isEnglish) "Manage" else "Yönet",
                            highlight = true,
                            modifier = Modifier.wrapContentWidth(),
                            onClick = { navigateTo(FileManagerView.REMOTE) }
                        )
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                if (activeView == FileManagerView.DASHBOARD) {
                    FileManagerDashboardView(
                        isEnglish = isEnglish,
                        internalRoot = internalRoot,
                        storageRoots = storageRoots,
                        storageSummaries = storageSummaries,
                        hasStoragePermission = hasStoragePermission,
                        onRequestPermission = { requestAllFilesPermission() },
                        onOpenDir = { dir -> navigateTo(FileManagerView.BROWSER, category = null, dir = dir) },
                        onOpenCategory = { cat, grid -> navigateTo(FileManagerView.BROWSER, category = cat, grid = grid) },
                        onOpenView = { view -> navigateTo(view) },
                        onOpenCloud = { showCloudDialog = true },
                        onClose = onClose
                    )
                } else {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isCompact = maxWidth < 720.dp
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (!isCompact || compactSidebarOpen) {
                                FileManagerSidebar(
                                    isEnglish = isEnglish,
                                    activeView = activeView,
                                    activeCategory = activeCategory,
                                    currentDir = currentDir,
                                    internalRoot = internalRoot,
                                    storageRoots = storageRoots,
                                    onGoHome = { goHomeDashboard() },
                                    onOpenDir = { dir -> navigateTo(FileManagerView.BROWSER, category = null, dir = dir) },
                                    onOpenCategory = { cat ->
                                        navigateTo(
                                            FileManagerView.BROWSER,
                                            category = cat,
                                            grid = if (cat == QuickCategory.IMAGES) true else isGridView
                                        )
                                    },
                                    onOpenView = { view -> navigateTo(view) },
                                    onOpenCloud = {
                                        compactSidebarOpen = false
                                        showCloudDialog = true
                                    }
                                )
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                when (activeView) {
                                    FileManagerView.DASHBOARD -> {}
                                    FileManagerView.ANALYSIS -> {
                                        FileManagerAnalysisView(
                                            isEnglish = isEnglish,
                                            isCompact = isCompact,
                                            report = analysisReport,
                                            isScanning = isScanning,
                                            onToggleSidebar = { compactSidebarOpen = !compactSidebarOpen },
                                            onRefresh = { refreshTrigger++ },
                                            onOpenCategory = { cat ->
                                                if (cat != null) {
                                                    navigateTo(
                                                        FileManagerView.BROWSER,
                                                        category = cat,
                                                        grid = if (cat == QuickCategory.IMAGES) true else isGridView
                                                    )
                                                } else {
                                                    navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot)
                                                }
                                            },
                                            onOpenFile = { f ->
                                                openFile(f, explicitImageList = analysisReport?.largestFiles)
                                            },
                                            onOpenMenu = { selectedFileForMenu = it }
                                        )
                                    }
                                    FileManagerView.BLUETOOTH -> {
                                        FileManagerBluetoothView(
                                            isEnglish = isEnglish,
                                            isCompact = isCompact,
                                            internalRoot = internalRoot,
                                            refreshTrigger = refreshTrigger,
                                            onToggleSidebar = { compactSidebarOpen = !compactSidebarOpen },
                                            onRefresh = { refreshTrigger++ },
                                            onRequestDiscoverable = { requestBluetoothDiscoverable() },
                                            onOpenBtFolder = {
                                                scope.launch(Dispatchers.IO) {
                                                    val candidates = listOf(
                                                        File(internalRoot, "bluetooth"),
                                                        File(internalRoot, "Download/bluetooth"),
                                                        File(internalRoot, "Bluetooth")
                                                    )
                                                    val dir = candidates.firstOrNull { it.exists() && it.isDirectory }
                                                        ?: File(internalRoot, "bluetooth").apply { mkdirs() }
                                                    withContext(Dispatchers.Main) {
                                                        navigateTo(FileManagerView.BROWSER, category = null, dir = dir)
                                                    }
                                                }
                                            },
                                            onSendFiles = {
                                                navigateTo(FileManagerView.BROWSER, category = null, dir = internalRoot)
                                                isSelectionMode = true
                                                selectedPaths = emptySet()
                                                Toast.makeText(
                                                    context,
                                                    if (isEnglish) "Select files to send and tap 'Share'."
                                                    else "Göndermek istediğiniz dosyaları seçip 'Paylaş' butonuna basın.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            },
                                            onOpenRemote = { navigateTo(FileManagerView.REMOTE) },
                                            onOpenBtSettings = { openSystemBluetoothSettings() },
                                            onRequestBtPerms = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    bluetoothPermissionLauncher.launch(
                                                        arrayOf(
                                                            Manifest.permission.BLUETOOTH_CONNECT,
                                                            Manifest.permission.BLUETOOTH_ADVERTISE,
                                                            Manifest.permission.BLUETOOTH_SCAN
                                                        )
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    FileManagerView.REMOTE -> {
                                        FileManagerRemoteView(
                                            isEnglish = isEnglish,
                                            isCompact = isCompact,
                                            wifiServerUrl = wifiServerUrl,
                                            wifiQuickUrl = wifiQuickUrl,
                                            wifiSessionPin = wifiSessionPin,
                                            ftpServerUrl = ftpServerUrl,
                                            ftpUsername = ftpServer.username,
                                            ftpSessionPin = ftpSessionPin,
                                            onToggleSidebar = { compactSidebarOpen = !compactSidebarOpen },
                                            onToggleWifi = {
                                                if (wifiServerUrl != null) {
                                                    scope.launch(Dispatchers.IO) {
                                                        wifiServer.stop()
                                                        withContext(Dispatchers.Main) {
                                                            wifiServerUrl = null
                                                            wifiQuickUrl = null
                                                            wifiSessionPin = ""
                                                        }
                                                    }
                                                } else {
                                                    scope.launch(Dispatchers.IO) {
                                                        val started = wifiServer.start()
                                                        val quick = wifiServer.getQuickConnectUrl()
                                                        val pin = wifiServer.sessionPin
                                                        withContext(Dispatchers.Main) {
                                                            wifiServerUrl = started
                                                            wifiQuickUrl = quick
                                                            wifiSessionPin = pin
                                                            if (started == null) {
                                                                Toast.makeText(
                                                                    context,
                                                                    if (isEnglish) "Could not start Web server (ports busy)."
                                                                    else "Web sunucu başlatılamadı (port meşgul).",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onToggleFtp = {
                                                if (ftpServerUrl != null) {
                                                    scope.launch(Dispatchers.IO) {
                                                        ftpServer.stop()
                                                        withContext(Dispatchers.Main) {
                                                            ftpServerUrl = null
                                                            ftpSessionPin = ""
                                                        }
                                                    }
                                                } else {
                                                    scope.launch(Dispatchers.IO) {
                                                        val started = ftpServer.start()
                                                        val pin = ftpServer.sessionPin
                                                        withContext(Dispatchers.Main) {
                                                            ftpServerUrl = started
                                                            ftpSessionPin = pin
                                                            if (started == null) {
                                                                Toast.makeText(
                                                                    context,
                                                                    if (isEnglish) "Could not start FTP server (ports busy)."
                                                                    else "FTP sunucu başlatılamadı (port meşgul).",
                                                                    Toast.LENGTH_SHORT
                                                                ).show()
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    }
                                    FileManagerView.TRASH -> {
                                        FileManagerTrashView(
                                            isEnglish = isEnglish,
                                            isCompact = isCompact,
                                            trashEntries = trashEntries,
                                            onToggleSidebar = { compactSidebarOpen = !compactSidebarOpen },
                                            onRequestEmptyTrash = { pendingDestructive = PendingDestructiveAction.EmptyTrash },
                                            onRestore = { item ->
                                                scope.launch(Dispatchers.IO) {
                                                    val ok = FileOperationsHelper.restoreFromTrash(
                                                        entry = item,
                                                        allowedRoots = storageRootsRef.get()
                                                    )
                                                    withContext(Dispatchers.Main) {
                                                        refreshTrigger++
                                                        Toast.makeText(
                                                            context,
                                                            if (ok) {
                                                                if (isEnglish) "Restored: ${item.originalName}" else "Geri yüklendi: ${item.originalName}"
                                                            } else {
                                                                if (isEnglish) "Could not restore." else "Geri yüklenemedi."
                                                            },
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            },
                                            onRequestPermanentDelete = { item ->
                                                pendingDestructive = PendingDestructiveAction.PermanentDeleteTrashItem(item)
                                            }
                                        )
                                    }
                                    FileManagerView.BROWSER -> {
                                        val parentDir = remember(currentDir, activeCategory, storageRoots) {
                                            if (activeCategory != null) null
                                            else {
                                                val p = currentDir.parentFile
                                                val roots = storageRoots.map { File(it.second) }
                                                if (p != null && p.canRead() && LocalWifiFileServer.isPathSafeForRoots(p, roots)) p else null
                                            }
                                        }
                                        FileManagerBrowserView(
                                            isEnglish = isEnglish,
                                            isCompact = isCompact,
                                            currentDir = currentDir,
                                            parentDir = parentDir,
                                            activeCategory = activeCategory,
                                            entries = entries,
                                            searchQuery = searchQuery,
                                            showSearchBar = showSearchBar,
                                            isScanning = isScanning,
                                            isSelectionMode = isSelectionMode,
                                            selectedPaths = selectedPaths,
                                            sortMode = sortMode,
                                            isGridView = isGridView,
                                            clipboardCount = clipboardFiles.size,
                                            lastInteractedFilePath = lastInteractedFilePath,
                                            restoreFocusNonce = restoreFocusNonce,
                                            onToggleSidebar = { compactSidebarOpen = !compactSidebarOpen },
                                            onNavigateBack = { navigateBack() },
                                            onGoParent = { p -> navigateTo(FileManagerView.BROWSER, category = null, dir = p) },
                                            onPaste = { pasteClipboard() },
                                            onEnterSelection = {
                                                isSelectionMode = true
                                                selectedPaths = emptySet()
                                            },
                                            onExitSelection = {
                                                isSelectionMode = false
                                                selectedPaths = emptySet()
                                            },
                                            onToggleSelectAll = { visible ->
                                                selectedPaths = if (selectedPaths.size == visible.size && visible.isNotEmpty()) {
                                                    emptySet()
                                                } else {
                                                    visible.map { it.absolutePath }.toSet()
                                                }
                                            },
                                            onCopySelected = { files ->
                                                if (files.isNotEmpty()) {
                                                    clipboardFiles = files
                                                    clipboardMode = ClipboardMode.COPY
                                                    isSelectionMode = false
                                                    selectedPaths = emptySet()
                                                    Toast.makeText(
                                                        context,
                                                        if (isEnglish) "${files.size} item(s) copied." else "${files.size} öğe kopyalandı.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            onCutSelected = { files ->
                                                if (files.isNotEmpty()) {
                                                    clipboardFiles = files
                                                    clipboardMode = ClipboardMode.CUT
                                                    isSelectionMode = false
                                                    selectedPaths = emptySet()
                                                    Toast.makeText(
                                                        context,
                                                        if (isEnglish) "${files.size} item(s) cut." else "${files.size} öğe kesildi.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            onShareSelected = { shareFilesViaSystem(it) },
                                            onTrashSelected = { targets ->
                                                isSelectionMode = false
                                                selectedPaths = emptySet()
                                                scope.launch(Dispatchers.IO) {
                                                    var count = 0
                                                    targets.forEach { if (FileOperationsHelper.moveToTrash(it)) count++ }
                                                    withContext(Dispatchers.Main) {
                                                        refreshTrigger++
                                                        Toast.makeText(
                                                            context,
                                                            if (isEnglish) "$count item(s) moved to Trash." else "$count öğe geri dönüşüme taşındı.",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            },
                                            onCycleSort = {
                                                val modes = FileSortMode.entries
                                                sortMode = modes[(modes.indexOf(sortMode) + 1) % modes.size]
                                            },
                                            onToggleGrid = { isGridView = !isGridView },
                                            onToggleSearch = {
                                                showSearchBar = !showSearchBar
                                                if (!showSearchBar) searchQuery = ""
                                            },
                                            onSearchQueryChange = { searchQuery = it },
                                            onNewFolder = { showNewFolderDialog = true },
                                            onRefresh = { refreshTrigger++ },
                                            onItemClick = { file ->
                                                if (isSelectionMode) toggleSelect(file)
                                                else if (file.isDirectory) navigateTo(FileManagerView.BROWSER, category = null, dir = file)
                                                else openFile(file)
                                            },
                                            onItemMenu = { file ->
                                                lastInteractedFilePath = file.absolutePath
                                                selectedFileForMenu = file
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-Screen Image Viewer Overlay
        val preview = previewImageState
        if (preview != null) {
            FileImagePreviewOverlay(
                state = preview,
                isEnglish = isEnglish,
                onSelectImage = { next -> previewImageState = preview.copy(current = next) },
                onOpenExternal = { target ->
                    previewImageState = null
                    openFile(target, forceExternal = true)
                },
                onClose = { previewImageState = null }
            )
        }

        // File Context Menu Dialog
        val menuFile = selectedFileForMenu
        if (menuFile != null) {
            FileContextMenuDialog(
                menuFile = menuFile,
                isEnglish = isEnglish,
                onUnzip = {
                    val targetParent = menuFile.parentFile ?: currentDir
                    selectedFileForMenu = null
                    if (isBusyOperation) return@FileContextMenuDialog
                    isBusyOperation = true
                    busyMessage = if (isEnglish) "Extracting ${menuFile.name}..." else "${menuFile.name} çıkarılıyor..."
                    scope.launch(Dispatchers.IO) {
                        val res = FileOperationsHelper.unzipFile(menuFile, targetParent, isActive = { isActive })
                        withContext(Dispatchers.Main) {
                            isBusyOperation = false
                            busyMessage = null
                            refreshTrigger++
                            res.fold(
                                onSuccess = { outDir ->
                                    Toast.makeText(
                                        context,
                                        if (isEnglish) "Extracted: ${outDir.name}" else "Çıkarıldı: ${outDir.name}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                },
                                onFailure = { err ->
                                    Toast.makeText(
                                        context,
                                        if (isEnglish) "ZIP error: ${err.localizedMessage}" else "ZIP hatası: ${err.localizedMessage}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            )
                        }
                    }
                },
                onShare = {
                    selectedFileForMenu = null
                    shareFilesViaSystem(listOf(menuFile))
                },
                onCopy = {
                    clipboardFiles = listOf(menuFile)
                    clipboardMode = ClipboardMode.COPY
                    selectedFileForMenu = null
                    Toast.makeText(
                        context,
                        if (isEnglish) "Copied: ${menuFile.name}" else "Kopyalandı: ${menuFile.name}",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onCut = {
                    clipboardFiles = listOf(menuFile)
                    clipboardMode = ClipboardMode.CUT
                    selectedFileForMenu = null
                    Toast.makeText(
                        context,
                        if (isEnglish) "Cut: ${menuFile.name}" else "Kesildi: ${menuFile.name}",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onRename = {
                    renamingFile = menuFile
                    selectedFileForMenu = null
                },
                onMoveToTrash = {
                    val target = menuFile
                    selectedFileForMenu = null
                    scope.launch(Dispatchers.IO) {
                        val ok = FileOperationsHelper.moveToTrash(target)
                        withContext(Dispatchers.Main) {
                            refreshTrigger++
                            Toast.makeText(
                                context,
                                if (ok) {
                                    if (isEnglish) "Moved to Trash." else "Geri dönüşüm kutusuna taşındı."
                                } else {
                                    if (isEnglish) "Could not move to Trash." else "Taşınamadı."
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onRequestPermanentDelete = {
                    val target = menuFile
                    selectedFileForMenu = null
                    pendingDestructive = PendingDestructiveAction.PermanentDeleteFile(target)
                },
                onDismiss = { selectedFileForMenu = null }
            )
        }

        // Destructive Confirmation Dialog (default focus Cancel)
        val destructive = pendingDestructive
        if (destructive != null) {
            val (title, msg) = when (destructive) {
                is PendingDestructiveAction.PermanentDeleteFile -> {
                    if (isEnglish) {
                        "Delete Permanently?" to "\"${destructive.file.name}\" will be permanently deleted and cannot be recovered."
                    } else {
                        "Kalıcı Olarak Silinsin mi?" to "\"${destructive.file.name}\" kalıcı olarak silinecek ve geri alınamayacak."
                    }
                }
                is PendingDestructiveAction.PermanentDeleteTrashItem -> {
                    if (isEnglish) {
                        "Delete Permanently?" to "Permanently remove \"${destructive.entry.originalName}\" from Trash?"
                    } else {
                        "Kalıcı Olarak Silinsin mi?" to "\"${destructive.entry.originalName}\" geri dönüşüm kutusundan kalıcı olarak silinsin mi?"
                    }
                }
                PendingDestructiveAction.EmptyTrash -> {
                    if (isEnglish) {
                        "Empty Trash?" to "All ${trashEntries.size} item(s) in Trash will be permanently deleted."
                    } else {
                        "Çöp Kutusu Boşaltılsın mı?" to "Geri dönüşüm kutusundaki ${trashEntries.size} öğe kalıcı olarak silinecek."
                    }
                }
            }

            FileConfirmDialog(
                title = title,
                message = msg,
                confirmText = if (isEnglish) "Delete Permanently" else "Kalıcı Sil",
                cancelText = if (isEnglish) "Cancel" else "İptal",
                onConfirm = {
                    val act = destructive
                    pendingDestructive = null
                    scope.launch(Dispatchers.IO) {
                        when (act) {
                            is PendingDestructiveAction.PermanentDeleteFile -> {
                                val ok = runCatching { act.file.deleteRecursively() }.getOrDefault(false)
                                withContext(Dispatchers.Main) {
                                    refreshTrigger++
                                    Toast.makeText(
                                        context,
                                        if (ok) (if (isEnglish) "Permanently deleted." else "Kalıcı olarak silindi.")
                                        else (if (isEnglish) "Could not delete." else "Silinemedi."),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            is PendingDestructiveAction.PermanentDeleteTrashItem -> {
                                FileOperationsHelper.deleteFromTrashPermanently(act.entry)
                                withContext(Dispatchers.Main) { refreshTrigger++ }
                            }
                            PendingDestructiveAction.EmptyTrash -> {
                                val n = FileOperationsHelper.emptyTrash()
                                withContext(Dispatchers.Main) {
                                    refreshTrigger++
                                    Toast.makeText(
                                        context,
                                        if (isEnglish) "$n item(s) permanently deleted." else "$n öğe kalıcı olarak silindi.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                },
                onDismiss = { pendingDestructive = null }
            )
        }

        // Async Operation Progress Dialog (Copy / Move / Unzip)
        if (isBusyOperation && busyMessage != null) {
            Dialog(onDismissRequest = {}) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xF5080B11),
                    border = BorderStroke(1.5.dp, AccentCyan),
                    modifier = Modifier.widthIn(min = 280.dp, max = 420.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(color = AccentCyan, modifier = Modifier.size(32.dp))
                        Text(
                            text = busyMessage ?: "",
                            color = TextPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        if (showNewFolderDialog) {
            val targetDirSnap = currentDir
            SimpleTextInputDialog(
                title = if (isEnglish) "Create New Folder" else "Yeni Klasör Oluştur",
                initialValue = "",
                placeholder = if (isEnglish) "Folder name..." else "Klasör adı...",
                confirmLabel = if (isEnglish) "Create" else "Oluştur",
                cancelLabel = if (isEnglish) "Cancel" else "İptal",
                onConfirm = { name ->
                    val trimmed = name.trim()
                    val isValidName = trimmed.isNotBlank() && trimmed != "." && trimmed != ".." &&
                        !trimmed.startsWith(".") && !trimmed.contains('/') && !trimmed.contains('\\')
                    showNewFolderDialog = false
                    if (!isValidName) {
                        Toast.makeText(
                            context,
                            if (isEnglish) "Invalid folder name." else "Geçersiz klasör adı.",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        scope.launch(Dispatchers.IO) {
                            val dirFile = File(targetDirSnap, trimmed)
                            val exists = dirFile.exists()
                            val created = !exists && dirFile.mkdirs()
                            withContext(Dispatchers.Main) {
                                refreshTrigger++
                                Toast.makeText(
                                    context,
                                    when {
                                        created -> if (isEnglish) "Folder created." else "Klasör oluşturuldu."
                                        exists -> if (isEnglish) "Folder already exists." else "Bu isimde bir klasör zaten var."
                                        else -> if (isEnglish) "Could not create folder." else "Oluşturulamadı."
                                    },
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                },
                onDismiss = { showNewFolderDialog = false }
            )
        }

        val targetRename = renamingFile
        if (targetRename != null) {
            SimpleTextInputDialog(
                title = if (isEnglish) "Rename" else "Yeniden Adlandır",
                initialValue = targetRename.name,
                placeholder = if (isEnglish) "New name..." else "Yeni ad...",
                confirmLabel = if (isEnglish) "Save" else "Kaydet",
                cancelLabel = if (isEnglish) "Cancel" else "İptal",
                onConfirm = { newName ->
                    val trimmed = newName.trim()
                    val isValidName = trimmed.isNotBlank() && trimmed != "." && trimmed != ".." &&
                        !trimmed.startsWith(".") && !trimmed.contains('/') && !trimmed.contains('\\')
                    renamingFile = null
                    if (!isValidName) {
                        Toast.makeText(
                            context,
                            if (isEnglish) "Invalid file name." else "Geçersiz dosya adı.",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else if (trimmed != targetRename.name) {
                        scope.launch(Dispatchers.IO) {
                            val parent = targetRename.parentFile
                            val dest = if (parent != null) File(parent, trimmed) else null
                            val resultMsg = when {
                                dest == null -> if (isEnglish) "Could not rename." else "Değiştirilemedi."
                                dest.exists() -> if (isEnglish) "A file with this name already exists." else "Bu isimde bir dosya zaten mevcut."
                                targetRename.renameTo(dest) -> if (isEnglish) "Renamed successfully." else "Ad değiştirildi."
                                else -> if (isEnglish) "Could not rename." else "Değiştirilemedi."
                            }
                            withContext(Dispatchers.Main) {
                                refreshTrigger++
                                Toast.makeText(context, resultMsg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                onDismiss = { renamingFile = null }
            )
        }

        if (showCloudDialog) {
            CloudDriveDialog(
                isEnglish = isEnglish,
                onDismiss = { showCloudDialog = false }
            )
        }
    }
}

@Composable
private fun FileManagerDashboardView(
    isEnglish: Boolean,
    internalRoot: File,
    storageRoots: List<Pair<String, String>>,
    storageSummaries: Map<String, String>,
    hasStoragePermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenDir: (File) -> Unit,
    onOpenCategory: (QuickCategory, Boolean) -> Unit,
    onOpenView: (FileManagerView) -> Unit,
    onOpenCloud: () -> Unit,
    onClose: () -> Unit
) {
    val firstTileFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { firstTileFocus.requestFocus() }
    }

    val internalSummary = storageSummaries[internalRoot.absolutePath] ?: ""
    val tiles = buildList {
        storageRoots.forEach { (label, path) ->
            add(DashboardTile("root_$path", label, storageSummaries[path] ?: "", FileIconKind.STORAGE, Color(0xFFFF5252)) {
                onOpenDir(File(path))
            })
        }
        add(DashboardTile("apks", if (isEnglish) "All APKs" else "Tüm APK'lar", "", FileIconKind.APK, Color(0xFFFF9100)) {
            onOpenCategory(QuickCategory.APKS, false)
        })
        add(DashboardTile("downloads", if (isEnglish) "Downloads" else "İndirilenler", "", FileIconKind.DOWNLOAD, Color(0xFF40C4FF)) {
            val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: internalRoot
            onOpenDir(dl)
        })
        add(DashboardTile("cloud", if (isEnglish) "Cloud Drive" else "Bulut Sürücü", "Drive / OneDrive", FileIconKind.CLOUD, Color(0xFF2979FF)) {
            onOpenCloud()
        })
        add(DashboardTile("remote", if (isEnglish) "Remote Transfer" else "Uzaktan Yönetim", "Web & FTP", FileIconKind.REMOTE, Color(0xFFAB47BC)) {
            onOpenView(FileManagerView.REMOTE)
        })
        add(DashboardTile("analysis", if (isEnglish) "Analysis" else "Analiz", if (isEnglish) "Categories & Size" else "Kategori & Boyut", FileIconKind.ANALYSIS, Color(0xFF00E676)) {
            onOpenView(FileManagerView.ANALYSIS)
        })
        add(DashboardTile("images", if (isEnglish) "Images" else "Resimler", "", FileIconKind.IMAGE, Color(0xFFFFAB40)) {
            onOpenCategory(QuickCategory.IMAGES, true)
        })
        add(DashboardTile("videos", if (isEnglish) "Videos" else "Videolar", "", FileIconKind.VIDEO, Color(0xFF29B6F6)) {
            onOpenCategory(QuickCategory.VIDEOS, false)
        })
        add(DashboardTile("music", if (isEnglish) "Music" else "Müzik", "", FileIconKind.MUSIC, Color(0xFFCE93D8)) {
            onOpenCategory(QuickCategory.MUSIC, false)
        })
        add(DashboardTile("docs", if (isEnglish) "Documents" else "Belgeler", "", FileIconKind.DOC, Color(0xFFEF5350)) {
            onOpenCategory(QuickCategory.DOCUMENTS, false)
        })
        add(DashboardTile("zip", if (isEnglish) "Archives" else "Sıkıştırılmış", "ZIP / RAR / 7Z", FileIconKind.ARCHIVE, Color(0xFF42A5F5)) {
            onOpenCategory(QuickCategory.ARCHIVES, false)
        })
        add(DashboardTile("bluetooth", "Bluetooth", if (isEnglish) "Send & Receive" else "Al & Gönder", FileIconKind.BLUETOOTH, Color(0xFF448AFF)) {
            onOpenView(FileManagerView.BLUETOOTH)
        })
        add(DashboardTile("trash", if (isEnglish) "Recycle Bin" else "Geri Dönüşüm", if (isEnglish) "Trash" else "Çöp Kutusu", FileIconKind.TRASH, Color(0xFF90A4AE)) {
            onOpenView(FileManagerView.TRASH)
        })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Image(
                    painter = painterResource(id = R.drawable.ic_dizdar_files),
                    contentDescription = if (isEnglish) "Dizdar Files icon" else "Dizdar Dosya simgesi",
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (isEnglish) "DIZDAR FILES" else "DİZDAR DOSYA",
                        color = AccentCyan,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (internalSummary.isNotBlank()) {
                        Text(
                            text = if (isEnglish) "Internal Storage: $internalSummary" else "Dahili Depolama: $internalSummary",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!hasStoragePermission) {
                    FileActionButton(
                        text = if (isEnglish) "Grant All Files Access" else "Tüm Dosya İznini Aç",
                        highlight = true,
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onRequestPermission
                    )
                }
                FileActionButton(
                    text = if (isEnglish) "Close" else "Kapat",
                    contentDesc = if (isEnglish) "Close file manager" else "Dosya yöneticisini kapat",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = onClose
                )
            }
        }

        // Responsive adaptive grid (scales cleanly from phone/tablet to 1080p/4K TV)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                            .size(80.dp)
                            .onFocusChanged { isFocused = it.isFocused }
                            .semantics { contentDescription = tile.title },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isFocused) tile.accent.copy(alpha = 0.30f) else Color(0xFF141C33),
                        border = BorderStroke(
                            width = if (isFocused) 2.5.dp else 1.dp,
                            color = if (isFocused) Color.White else tile.accent.copy(alpha = 0.45f)
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            FileVectorIcon(
                                kind = tile.iconKind,
                                tint = if (isFocused) Color.White else tile.accent,
                                size = 38.dp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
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
                            fontSize = 10.sp,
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

@Composable
private fun FileManagerSidebar(
    isEnglish: Boolean,
    activeView: FileManagerView,
    activeCategory: QuickCategory?,
    currentDir: File,
    internalRoot: File,
    storageRoots: List<Pair<String, String>>,
    onGoHome: () -> Unit,
    onOpenDir: (File) -> Unit,
    onOpenCategory: (QuickCategory) -> Unit,
    onOpenView: (FileManagerView) -> Unit,
    onOpenCloud: () -> Unit
) {
    Surface(
        color = Color(0xE0070B18),
        border = BorderStroke(1.dp, Color(0x18FFFFFF)),
        modifier = Modifier.width(196.dp).fillMaxHeight()
    ) {
        val sideCategories = listOf(
            QuickCategory.IMAGES,
            QuickCategory.VIDEOS,
            QuickCategory.MUSIC,
            QuickCategory.DOCUMENTS,
            QuickCategory.ARCHIVES,
            QuickCategory.APKS
        )
        val dl = remember(internalRoot) {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: internalRoot
        }
        val isDlActive = activeView == FileManagerView.BROWSER && activeCategory == null && currentDir.absolutePath == dl.absolutePath
        val activeSidebarItemFocus = remember { FocusRequester() }
        val homeFocus = remember { FocusRequester() }
        val hasSpecificActiveItem = isDlActive ||
            (activeView == FileManagerView.BROWSER && activeCategory == null && storageRoots.any { currentDir.absolutePath.startsWith(it.second) }) ||
            (activeView == FileManagerView.BROWSER && activeCategory in sideCategories) ||
            activeView == FileManagerView.ANALYSIS ||
            activeView == FileManagerView.REMOTE ||
            activeView == FileManagerView.BLUETOOTH ||
            activeView == FileManagerView.TRASH
        LazyColumn(
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .fillMaxSize()
                .focusProperties {
                    onEnter = {
                        val target = if (hasSpecificActiveItem) activeSidebarItemFocus else homeFocus
                        runCatching { target.requestFocus() }
                    }
                }
                .focusGroup()
        ) {
            item {
                FileActionButton(
                    text = if (isEnglish) "Home" else "Ana Sayfa",
                    highlight = false,
                    verticalPadding = 5.dp,
                    modifier = Modifier.fillMaxWidth().focusRequester(homeFocus),
                    onClick = onGoHome
                )
            }
            item {
                Text(
                    text = if (isEnglish) "STORAGE" else "DEPOLAMA",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp, bottom = 1.dp)
                )
            }
            items(storageRoots.size) { idx ->
                val (label, path) = storageRoots[idx]
                val isActive = activeView == FileManagerView.BROWSER && activeCategory == null && !isDlActive && currentDir.absolutePath.startsWith(path)
                FileActionButton(
                    text = label,
                    highlight = isActive,
                    verticalPadding = 5.dp,
                    modifier = if (isActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenDir(File(path)) }
                )
            }
            item {
                Text(
                    text = if (isEnglish) "CATEGORIES" else "KATEGORİLER",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp, bottom = 1.dp)
                )
            }
            items(sideCategories.size) { idx ->
                val cat = sideCategories[idx]
                val isActive = activeView == FileManagerView.BROWSER && activeCategory == cat
                FileActionButton(
                    text = cat.label(isEnglish),
                    highlight = isActive,
                    verticalPadding = 5.dp,
                    modifier = if (isActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenCategory(cat) }
                )
            }
            item {
                val isActive = activeView == FileManagerView.ANALYSIS
                FileActionButton(
                    text = if (isEnglish) "Analysis" else "Analiz",
                    highlight = isActive,
                    verticalPadding = 5.dp,
                    modifier = if (isActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenView(FileManagerView.ANALYSIS) }
                )
            }
            item {
                FileActionButton(
                    text = if (isEnglish) "Downloads" else "İndirilenler",
                    highlight = isDlActive,
                    verticalPadding = 5.dp,
                    modifier = if (isDlActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenDir(dl) }
                )
            }
            item {
                Text(
                    text = if (isEnglish) "TOOLS" else "ARAÇLAR",
                    color = TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp, start = 4.dp, bottom = 1.dp)
                )
            }
            item {
                val isActive = activeView == FileManagerView.REMOTE
                FileActionButton(
                    text = "Web & FTP",
                    highlight = isActive,
                    verticalPadding = 5.dp,
                    modifier = if (isActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenView(FileManagerView.REMOTE) }
                )
            }
            item {
                val isActive = activeView == FileManagerView.BLUETOOTH
                FileActionButton(
                    text = "Bluetooth",
                    highlight = isActive,
                    verticalPadding = 5.dp,
                    modifier = if (isActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenView(FileManagerView.BLUETOOTH) }
                )
            }
            item {
                FileActionButton(
                    text = if (isEnglish) "Cloud Drive" else "Bulut Sürücü",
                    verticalPadding = 5.dp,
                    onClick = onOpenCloud
                )
            }
            item {
                val isActive = activeView == FileManagerView.TRASH
                FileActionButton(
                    text = if (isEnglish) "Recycle Bin" else "Geri Dönüşüm",
                    highlight = isActive,
                    verticalPadding = 5.dp,
                    modifier = if (isActive) Modifier.fillMaxWidth().focusRequester(activeSidebarItemFocus) else Modifier.fillMaxWidth(),
                    onClick = { onOpenView(FileManagerView.TRASH) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileManagerBrowserView(
    isEnglish: Boolean,
    isCompact: Boolean,
    currentDir: File,
    parentDir: File?,
    activeCategory: QuickCategory?,
    entries: List<File>,
    searchQuery: String,
    showSearchBar: Boolean,
    isScanning: Boolean,
    isSelectionMode: Boolean,
    selectedPaths: Set<String>,
    sortMode: FileSortMode,
    isGridView: Boolean,
    clipboardCount: Int,
    lastInteractedFilePath: String?,
    restoreFocusNonce: Int,
    onToggleSidebar: () -> Unit,
    onNavigateBack: () -> Unit,
    onGoParent: (File) -> Unit,
    onPaste: () -> Unit,
    onEnterSelection: () -> Unit,
    onExitSelection: () -> Unit,
    onToggleSelectAll: (List<File>) -> Unit,
    onCopySelected: (List<File>) -> Unit,
    onCutSelected: (List<File>) -> Unit,
    onShareSelected: (List<File>) -> Unit,
    onTrashSelected: (List<File>) -> Unit,
    onCycleSort: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onNewFolder: () -> Unit,
    onRefresh: () -> Unit,
    onItemClick: (File) -> Unit,
    onItemMenu: (File) -> Unit
) {
    val firstContentFocus = remember { FocusRequester() }
    val backBtnFocus = remember { FocusRequester() }
    val filteredEntries = remember(entries, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) entries else entries.filter { it.name.contains(q, ignoreCase = true) }
    }
    val targetFocusIndex = remember(filteredEntries, lastInteractedFilePath) {
        val idx = if (lastInteractedFilePath != null) {
            filteredEntries.indexOfFirst { it.absolutePath == lastInteractedFilePath }
        } else -1
        if (idx >= 0) idx else 0
    }

    LaunchedEffect(currentDir.absolutePath, activeCategory, isScanning, restoreFocusNonce) {
        if (!isScanning) {
            delay(60)
            if (filteredEntries.isNotEmpty()) {
                runCatching { firstContentFocus.requestFocus() }
            } else {
                runCatching { backBtnFocus.requestFocus() }
            }
        }
    }

    val sortLabel = when (sortMode) {
        FileSortMode.NAME -> if (isEnglish) "Name" else "Ad"
        FileSortMode.SIZE -> if (isEnglish) "Size" else "Boyut"
        FileSortMode.DATE -> if (isEnglish) "Date" else "Tarih"
    }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        if (isSelectionMode) {
            val selectedFiles = filteredEntries.filter { selectedPaths.contains(it.absolutePath) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isEnglish) "${selectedFiles.size} selected" else "${selectedFiles.size} seçili",
                    color = AccentCyan,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(end = 8.dp)
                )
                FileActionButton(
                    text = if (selectedPaths.size == filteredEntries.size && filteredEntries.isNotEmpty()) {
                        if (isEnglish) "Clear" else "Temizle"
                    } else {
                        if (isEnglish) "All" else "Tümü"
                    },
                    modifier = Modifier.wrapContentWidth(),
                    onClick = { onToggleSelectAll(filteredEntries) }
                )
                FileActionButton(
                    text = if (isEnglish) "Copy" else "Kopyala",
                    highlight = selectedFiles.isNotEmpty(),
                    modifier = Modifier.wrapContentWidth(),
                    onClick = { onCopySelected(selectedFiles) }
                )
                FileActionButton(
                    text = if (isEnglish) "Cut" else "Kes",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = { onCutSelected(selectedFiles) }
                )
                FileActionButton(
                    text = if (isEnglish) "Share" else "Paylaş",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = { onShareSelected(selectedFiles) }
                )
                FileActionButton(
                    text = if (isEnglish) "Move to Trash" else "Çöpe Taşı",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = { onTrashSelected(selectedFiles) }
                )
                FileActionButton(
                    text = "✕",
                    contentDesc = if (isEnglish) "Exit selection mode" else "Seçim modundan çık",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = onExitSelection
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isCompact) {
                    FileActionButton(
                        text = "☰",
                        contentDesc = if (isEnglish) "Toggle sidebar menu" else "Yan menüyü aç/kapat",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onToggleSidebar
                    )
                }
                FileActionButton(
                    text = if (isEnglish) "← Back" else "← Geri",
                    contentDesc = if (isEnglish) "Navigate back" else "Geri git",
                    modifier = Modifier.wrapContentWidth().focusRequester(backBtnFocus),
                    onClick = onNavigateBack
                )
                if (parentDir != null) {
                    FileActionButton(
                        text = "..",
                        contentDesc = if (isEnglish) "Parent folder" else "Üst klasör",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = { onGoParent(parentDir) }
                    )
                }
                Text(
                    text = activeCategory?.label(isEnglish) ?: currentDir.absolutePath,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = if (isCompact) Modifier.horizontalScroll(rememberScrollState()) else Modifier
                ) {
                    if (clipboardCount > 0 && activeCategory == null) {
                        FileActionButton(
                            text = if (isEnglish) "Paste ($clipboardCount)" else "Yapıştır ($clipboardCount)",
                            highlight = true,
                            modifier = Modifier.wrapContentWidth(),
                            onClick = onPaste
                        )
                    }
                    FileActionButton(
                        text = if (isEnglish) "Search" else "Ara",
                        highlight = showSearchBar,
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onToggleSearch
                    )
                    FileActionButton(
                        text = if (isEnglish) "Select" else "Seç",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onEnterSelection
                    )
                    if (activeCategory == null) {
                        FileActionButton(
                            text = "⇅ $sortLabel",
                            contentDesc = if (isEnglish) "Change sort order" else "Sıralamayı değiştir",
                            modifier = Modifier.wrapContentWidth(),
                            onClick = onCycleSort
                        )
                    }
                    FileActionButton(
                        text = if (isGridView) (if (isEnglish) "List" else "Liste") else (if (isEnglish) "Grid" else "Izgara"),
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onToggleGrid
                    )
                    if (activeCategory == null) {
                        FileActionButton(
                            text = if (isEnglish) "+ Folder" else "+ Klasör",
                            modifier = Modifier.wrapContentWidth(),
                            onClick = onNewFolder
                        )
                    }
                    FileActionButton(
                        text = "↻",
                        contentDesc = if (isEnglish) "Refresh" else "Yenile",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onRefresh
                    )
                }
            }
        }

        if (showSearchBar) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = {
                    Text(
                        if (isEnglish) "Filter files by name..." else "Dosya adına göre filtrele...",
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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            )
        }

        if (isScanning) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AccentCyan)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(if (isEnglish) "Scanning files..." else "Dosyalar taranıyor...", color = TextSecondary)
                }
            }
        } else if (filteredEntries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = when {
                        searchQuery.isNotBlank() -> if (isEnglish) "No files match \"$searchQuery\"." else "\"$searchQuery\" ile eşleşen dosya yok."
                        activeCategory != null -> if (isEnglish) "No files found in this category." else "Cihazda bu kategoride dosya bulunamadı."
                        else -> if (isEnglish) "This folder is empty." else "Bu klasör boş."
                    },
                    color = TextSecondary
                )
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 156.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredEntries.size, key = { filteredEntries[it].absolutePath }) { idx ->
                    val file = filteredEntries[idx]
                    val isSelected = selectedPaths.contains(file.absolutePath)
                    var isFocused by remember { mutableStateOf(false) }
                    val itemMod = if (idx == targetFocusIndex) Modifier.focusRequester(firstContentFocus) else Modifier

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            modifier = itemMod
                                .fillMaxWidth()
                                .height(132.dp)
                                .onFocusChanged { isFocused = it.isFocused }
                                .combinedClickable(
                                    onClick = { onItemClick(file) },
                                    onLongClick = { onItemMenu(file) }
                                )
                                .onKeyEvent { ev ->
                                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                                        onItemMenu(file)
                                        true
                                    } else false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                isSelected -> Color(0x3300E5FF)
                                isFocused -> CardBgFocused
                                else -> SurfaceGlass
                            },
                            border = BorderStroke(
                                if (isFocused || isSelected) 2.dp else 1.dp,
                                if (isFocused || isSelected) AccentCyan else Color(0x18FFFFFF)
                            )
                        ) {
                            val isMediaThumb = isThumbnailSupported(file)
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (isMediaThumb) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        FileThumbnailBox(
                                            file = file,
                                            modifier = Modifier.fillMaxWidth().weight(1f)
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
                                        FileVectorIcon(
                                            kind = fileIconKind(file),
                                            tint = if (isFocused) AccentCyan else fileIconAccent(file),
                                            size = 34.dp
                                        )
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
                                            .padding(horizontal = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // List view with NO nested clickables: file card and options button are sibling focus targets
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                items(filteredEntries.size, key = { filteredEntries[it].absolutePath }) { idx ->
                    val file = filteredEntries[idx]
                    val isSelected = selectedPaths.contains(file.absolutePath)
                    var isFocused by remember { mutableStateOf(false) }
                    val itemMod = if (idx == targetFocusIndex) Modifier.focusRequester(firstContentFocus) else Modifier

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = itemMod
                                .weight(1f)
                                .onFocusChanged { isFocused = it.isFocused }
                                .combinedClickable(
                                    onClick = { onItemClick(file) },
                                    onLongClick = { onItemMenu(file) }
                                )
                                .onKeyEvent { ev ->
                                    if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
                                        onItemMenu(file)
                                        true
                                    } else false
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isSelected -> Color(0x3300E5FF)
                                isFocused -> CardBgFocused
                                else -> SurfaceGlass
                            },
                            border = BorderStroke(
                                if (isFocused || isSelected) 1.5.dp else 1.dp,
                                if (isFocused || isSelected) AccentCyan else Color(0x18FFFFFF)
                            )
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    if (isSelectionMode) {
                                        Text(
                                            if (isSelected) "☑" else "☐",
                                            color = if (isSelected) AccentCyan else TextSecondary,
                                            fontSize = 18.sp,
                                            modifier = Modifier.padding(end = 10.dp)
                                        )
                                    }
                                    if (isThumbnailSupported(file)) {
                                        FileThumbnailBox(
                                            file = file,
                                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(6.dp))
                                        )
                                    } else {
                                        FileVectorIcon(
                                            kind = fileIconKind(file),
                                            tint = if (isFocused) AccentCyan else fileIconAccent(file),
                                            size = 22.dp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            file.name,
                                            color = if (isFocused) AccentCyan else TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (activeCategory != null) {
                                            Text(
                                                file.parentFile?.name ?: "",
                                                color = TextSecondary,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (file.isDirectory) (if (isEnglish) "Folder" else "Klasör")
                                    else LocalWifiFileServer.formatBytes(file.length()),
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        if (!isSelectionMode) {
                            FileActionButton(
                                text = "⋮",
                                contentDesc = if (isEnglish) "More options for ${file.name}" else "${file.name} için seçenekler",
                                modifier = Modifier.wrapContentWidth(),
                                onClick = { onItemMenu(file) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileManagerAnalysisView(
    isEnglish: Boolean,
    isCompact: Boolean,
    report: StorageAnalysisReport?,
    isScanning: Boolean,
    onToggleSidebar: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCategory: (QuickCategory?) -> Unit,
    onOpenFile: (File) -> Unit,
    onOpenMenu: (File) -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(isScanning, report != null) {
        if (!isScanning && report != null) {
            delay(80)
            runCatching { firstFocus.requestFocus() }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCompact) {
                    FileActionButton(
                        text = "☰",
                        contentDesc = if (isEnglish) "Toggle sidebar menu" else "Yan menüyü aç/kapat",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onToggleSidebar
                    )
                }
                Text(
                    text = if (isEnglish) "STORAGE ANALYSIS" else "DEPOLAMA ANALİZİ",
                    color = AccentCyan,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleLarge
                )
            }
            FileActionButton(
                text = if (isEnglish) "↻ Refresh" else "↻ Yenile",
                modifier = Modifier.wrapContentWidth(),
                onClick = onRefresh
            )
        }

        if (isScanning || report == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AccentCyan)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        if (isEnglish) "Analyzing storage and categories..." else "Depolama ve kategoriler analiz ediliyor...",
                        color = TextSecondary
                    )
                }
            }
        } else {
            val usedFraction = if (report.totalBytes > 0L) (report.usedBytes.toFloat() / report.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
            val usedPct = (usedFraction * 100).toInt()

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF121A30),
                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (isEnglish)
                                "Used: ${LocalWifiFileServer.formatBytes(report.usedBytes)} / ${LocalWifiFileServer.formatBytes(report.totalBytes)} ($usedPct%)"
                            else
                                "Dolu: ${LocalWifiFileServer.formatBytes(report.usedBytes)} / ${LocalWifiFileServer.formatBytes(report.totalBytes)} (%$usedPct)",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (isEnglish)
                                "Free: ${LocalWifiFileServer.formatBytes(report.freeBytes)}  •  ${report.scannedFilesCount} files (${LocalWifiFileServer.formatBytes(report.scannedTotalBytes)})"
                            else
                                "Boş: ${LocalWifiFileServer.formatBytes(report.freeBytes)}  •  ${report.scannedFilesCount} dosya (${LocalWifiFileServer.formatBytes(report.scannedTotalBytes)})",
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

            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
                Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isEnglish) "CATEGORY BREAKDOWN" else "KATEGORİ DAĞILIMI",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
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
                            val catMod = if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier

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
                                    onOpenCategory(targetCat)
                                },
                                modifier = catMod.fillMaxWidth().onFocusChanged { isFocused = it.isFocused },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isFocused) CardBgFocused else SurfaceGlass,
                                border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) AccentCyan else Color(0x18FFFFFF))
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(cat.label, color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = if (isEnglish) "${cat.fileCount} files • ${LocalWifiFileServer.formatBytes(cat.totalBytes)}"
                                            else "${cat.fileCount} dosya • ${LocalWifiFileServer.formatBytes(cat.totalBytes)}",
                                            color = accent,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Box(
                                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x22FFFFFF))
                                    ) {
                                        Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(frac).background(accent))
                                    }
                                }
                            }
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (isEnglish) "LARGEST FILES (${report.largestFiles.size})" else "EN BÜYÜK DOSYALAR (${report.largestFiles.size})",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (report.largestFiles.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(if (isEnglish) "No large files found." else "Büyük dosya bulunamadı.", color = TextSecondary)
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                            items(report.largestFiles.size, key = { report.largestFiles[it].absolutePath }) { idx ->
                                val f = report.largestFiles[idx]
                                var isFocused by remember { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        onClick = { onOpenFile(f) },
                                        modifier = Modifier.weight(1f).onFocusChanged { isFocused = it.isFocused },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isFocused) CardBgFocused else SurfaceGlass,
                                        border = BorderStroke(if (isFocused) 1.5.dp else 1.dp, if (isFocused) AccentCyan else Color(0x18FFFFFF))
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                FileVectorIcon(kind = fileIconKind(f), tint = fileIconAccent(f), size = 18.dp)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column {
                                                    Text(f.name, color = if (isFocused) AccentCyan else TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(f.parentFile?.name ?: "", color = TextSecondary, fontSize = 10.sp, maxLines = 1)
                                                }
                                            }
                                            Text(LocalWifiFileServer.formatBytes(f.length()), color = Color(0xFFFFAB40), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    FileActionButton(
                                        text = "⋮",
                                        contentDesc = if (isEnglish) "Options for ${f.name}" else "${f.name} seçenekleri",
                                        modifier = Modifier.wrapContentWidth(),
                                        onClick = { onOpenMenu(f) }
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

@Composable
private fun FileManagerBluetoothView(
    isEnglish: Boolean,
    isCompact: Boolean,
    internalRoot: File,
    refreshTrigger: Int,
    onToggleSidebar: () -> Unit,
    onRefresh: () -> Unit,
    onRequestDiscoverable: () -> Unit,
    onOpenBtFolder: () -> Unit,
    onSendFiles: () -> Unit,
    onOpenRemote: () -> Unit,
    onOpenBtSettings: () -> Unit,
    onRequestBtPerms: () -> Unit
) {
    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    @Suppress("DEPRECATION")
    val btAdapter = remember(refreshTrigger) { runCatching { BluetoothAdapter.getDefaultAdapter() }.getOrNull() }
    val hasBtConnect = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    val hasBtScan = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    val btEnabled = remember(btAdapter, refreshTrigger) { runCatching { btAdapter?.isEnabled == true }.getOrDefault(false) }
    val btName = remember(btAdapter, hasBtConnect, refreshTrigger, isEnglish) {
        if (!hasBtConnect) (if (isEnglish) "Permission required" else "İzin gerekli")
        else runCatching { btAdapter?.name ?: "Android TV" }.getOrDefault("Android TV")
    }
    val btDiscoverable = remember(btAdapter, hasBtScan, refreshTrigger) {
        if (!hasBtScan) false
        else runCatching { btAdapter?.scanMode == BluetoothAdapter.SCAN_MODE_CONNECTABLE_DISCOVERABLE }.getOrDefault(false)
    }
    val bondedDevices = remember(btAdapter, hasBtConnect, refreshTrigger, isEnglish) {
        if (!hasBtConnect || btAdapter == null) emptyList()
        else runCatching {
            btAdapter.bondedDevices.map { dev ->
                (dev.name ?: if (isEnglish) "Unknown Device" else "Bilinmeyen Cihaz") to (dev.address ?: "")
            }
        }.getOrDefault(emptyList())
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isCompact) {
                FileActionButton(
                    text = "☰",
                    contentDesc = if (isEnglish) "Toggle sidebar menu" else "Yan menüyü aç/kapat",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = onToggleSidebar
                )
            }
            Text(
                if (isEnglish) "BLUETOOTH FILE TRANSFER" else "BLUETOOTH DOSYA TRANSFERİ",
                color = AccentCyan,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleLarge
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxWidth().weight(1f)) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF121A30),
                border = BorderStroke(1.dp, if (btEnabled) Color(0xFF448AFF) else Color(0x28FFFFFF)),
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FileVectorIcon(kind = FileIconKind.BLUETOOTH, tint = Color(0xFF448AFF), size = 22.dp)
                        Text(
                            if (isEnglish) "Device Status" else "Cihaz Durumu",
                            color = AccentCyan,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = buildString {
                            append(if (isEnglish) "Status: " else "Durum: ")
                            append(when {
                                btAdapter == null -> if (isEnglish) "No Bluetooth hardware" else "Bluetooth donanımı yok"
                                btEnabled -> if (isEnglish) "On" else "Açık"
                                else -> if (isEnglish) "Off" else "Kapalı"
                            })
                            append(if (isEnglish) "\nDevice Name: $btName" else "\nCihaz Adı: $btName")
                            append(if (isEnglish) "\nVisibility: " else "\nGörünürlük: ")
                            append(
                                if (btDiscoverable) (if (isEnglish) "Discoverable (Ready to receive)" else "Görünür (Almaya hazır)")
                                else (if (isEnglish) "Standard" else "Standart")
                            )
                        },
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = if (isEnglish)
                            "Note: Some Android TV boxes restrict Bluetooth OPP file receiving. If your phone fails to send, use Wi-Fi / FTP transfer instead."
                        else
                            "Not: Bazı Android TV kutuları Bluetooth ile dosya almayı (OPP) kısıtlar. Telefonunuz hata verirse Wi-Fi / FTP transferini kullanabilirsiniz.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                    FileActionButton(
                        text = if (isEnglish) "Make Discoverable (300s)" else "Görünür Yap (300 sn)",
                        highlight = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                        onClick = onRequestDiscoverable
                    )
                    FileActionButton(
                        text = if (isEnglish) "Received Bluetooth Files" else "Gelen Bluetooth Dosyaları",
                        onClick = onOpenBtFolder
                    )
                    FileActionButton(
                        text = if (isEnglish) "Send Files from This Device" else "Bu Cihazdan Dosya Gönder",
                        onClick = onSendFiles
                    )
                    FileActionButton(
                        text = if (isEnglish) "Fast Wi-Fi / FTP Transfer" else "Wi-Fi / FTP ile Hızlı Transfer",
                        onClick = onOpenRemote
                    )
                    FileActionButton(
                        text = if (isEnglish) "System Bluetooth Settings" else "Sistem Bluetooth Ayarları",
                        onClick = onOpenBtSettings
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF121A30),
                border = BorderStroke(1.dp, Color(0x28FFFFFF)),
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isEnglish) "Paired Devices (${bondedDevices.size})" else "Eşleştirilmiş Cihazlar (${bondedDevices.size})",
                            color = Color(0xFF82B1FF),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        FileActionButton(
                            text = "↻",
                            contentDesc = if (isEnglish) "Refresh paired devices" else "Eşleştirilmiş cihazları yenile",
                            modifier = Modifier.wrapContentWidth(),
                            onClick = onRefresh
                        )
                    }
                    if (!hasBtConnect && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        FileActionButton(
                            text = if (isEnglish) "Grant Bluetooth Permission" else "Bluetooth İznini Ver",
                            highlight = true,
                            onClick = onRequestBtPerms
                        )
                    } else if (bondedDevices.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                if (isEnglish) "No paired Bluetooth devices.\nUse System Bluetooth Settings to pair a new device."
                                else "Eşleştirilmiş Bluetooth cihazı yok.\nYeni cihaz eklemek için Sistem Bluetooth Ayarlarını açabilirsiniz.",
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                            items(bondedDevices.size) { idx ->
                                val (name, addr) = bondedDevices[idx]
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SurfaceGlass,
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

@Composable
private fun FileManagerRemoteView(
    isEnglish: Boolean,
    isCompact: Boolean,
    wifiServerUrl: String?,
    wifiQuickUrl: String?,
    wifiSessionPin: String,
    ftpServerUrl: String?,
    ftpUsername: String,
    ftpSessionPin: String,
    onToggleSidebar: () -> Unit,
    onToggleWifi: () -> Unit,
    onToggleFtp: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isCompact) {
                FileActionButton(
                    text = "☰",
                    contentDesc = if (isEnglish) "Toggle sidebar menu" else "Yan menüyü aç/kapat",
                    modifier = Modifier.wrapContentWidth(),
                    onClick = onToggleSidebar
                )
            }
            Text(
                if (isEnglish) "REMOTE TRANSFER (WEB & FTP)" else "UZAKTAN YÖNETİM (WEB & FTP TRANSFER)",
                color = AccentCyan,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleLarge
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.fillMaxWidth()) {
            // Wi-Fi / LAN Web Transfer Card with Session PIN + QR Code
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF121A30),
                border = BorderStroke(1.dp, if (wifiServerUrl != null) AccentCyan else Color(0x28FFFFFF)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FileVectorIcon(kind = FileIconKind.REMOTE, tint = AccentCyan, size = 22.dp)
                        Text(
                            if (isEnglish) "Wi-Fi / LAN Web Transfer" else "Wi-Fi / LAN Web Transfer",
                            color = AccentCyan,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        if (isEnglish) "Upload and download files from any PC or phone browser. Protected with a per-session 6-digit PIN."
                        else "Bilgisayar veya telefon tarayıcısından dosya yükleyin ve indirin. Oturum bazlı 6 haneli PIN ile korunur.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (wifiServerUrl != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ServerBadge(
                                    label = if (isEnglish) "Open in Browser:" else "Tarayıcıya bu adresi yazın:",
                                    url = wifiServerUrl
                                )
                                ServerBadge(
                                    label = if (isEnglish) "Session PIN:" else "Oturum PIN Kodu:",
                                    url = wifiSessionPin
                                )
                            }
                            if (!wifiQuickUrl.isNullOrBlank()) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    QrCodeCanvas(
                                        content = wifiQuickUrl,
                                        size = 118.dp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (isEnglish) "Scan to Connect" else "QR ile Bağlan",
                                        color = TextSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                    FileActionButton(
                        text = if (wifiServerUrl != null) {
                            if (isEnglish) "Stop Web Transfer" else "Web Transferi Durdur"
                        } else {
                            if (isEnglish) "Start Web Transfer" else "Web Transferi Başlat"
                        },
                        highlight = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                        onClick = onToggleWifi
                    )
                }
            }

            // FTP Server Card with Authenticated Credentials
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF121A30),
                border = BorderStroke(1.dp, if (ftpServerUrl != null) AccentCyan else Color(0x28FFFFFF)),
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FileVectorIcon(kind = FileIconKind.FOLDER, tint = Color(0xFFCE93D8), size = 22.dp)
                        Text(
                            if (isEnglish) "FTP Server" else "FTP Sunucusu",
                            color = Color(0xFFCE93D8),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        if (isEnglish) "Connect with Windows Explorer, FileZilla, or mobile FTP apps using the session username and PIN."
                        else "Windows Gezgini, FileZilla veya mobil FTP uygulamalarıyla oturum kullanıcı adı ve şifresiyle bağlanın.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (ftpServerUrl != null) {
                        ServerBadge(
                            label = if (isEnglish) "FTP Address:" else "FTP Adresi:",
                            url = ftpServerUrl
                        )
                        ServerBadge(
                            label = if (isEnglish) "Username / Password:" else "Kullanıcı Adı / Şifre:",
                            url = "$ftpUsername  /  $ftpSessionPin"
                        )
                    }
                    FileActionButton(
                        text = if (ftpServerUrl != null) {
                            if (isEnglish) "Stop FTP Server" else "FTP Sunucuyu Durdur"
                        } else {
                            if (isEnglish) "Start FTP Server" else "FTP Sunucusunu Başlat"
                        },
                        highlight = true,
                        onClick = onToggleFtp
                    )
                }
            }
        }
    }
}

@Composable
private fun FileManagerTrashView(
    isEnglish: Boolean,
    isCompact: Boolean,
    trashEntries: List<TrashEntry>,
    onToggleSidebar: () -> Unit,
    onRequestEmptyTrash: () -> Unit,
    onRestore: (TrashEntry) -> Unit,
    onRequestPermanentDelete: (TrashEntry) -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(trashEntries.size) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCompact) {
                    FileActionButton(
                        text = "☰",
                        contentDesc = if (isEnglish) "Toggle sidebar menu" else "Yan menüyü aç/kapat",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onToggleSidebar
                    )
                }
                Text(
                    if (isEnglish) "RECYCLE BIN (${trashEntries.size})" else "GERİ DÖNÜŞÜM KUTUSU (${trashEntries.size})",
                    color = AccentCyan,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium
                )
            }
            if (trashEntries.isNotEmpty()) {
                FileActionButton(
                    text = if (isEnglish) "Empty Trash" else "Çöpü Boşalt",
                    highlight = true,
                    modifier = Modifier.wrapContentWidth(),
                    onClick = onRequestEmptyTrash
                )
            }
        }

        if (trashEntries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (isEnglish) "Recycle bin is empty." else "Geri dönüşüm kutusu boş.",
                    color = TextSecondary
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(trashEntries.size, key = { trashEntries[it].trashFile.absolutePath }) { idx ->
                    val item = trashEntries[idx]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceGlass,
                        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(item.originalName, color = TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    item.originalPath.ifBlank { if (isEnglish) "Original location unknown" else "Eski konum bilinmiyor" },
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FileActionButton(
                                    text = if (isEnglish) "Restore" else "Geri Yükle",
                                    highlight = true,
                                    modifier = if (idx == 0) Modifier.wrapContentWidth().focusRequester(firstFocus) else Modifier.wrapContentWidth(),
                                    onClick = { onRestore(item) }
                                )
                                FileActionButton(
                                    text = if (isEnglish) "Delete" else "Kalıcı Sil",
                                    modifier = Modifier.wrapContentWidth(),
                                    onClick = { onRequestPermanentDelete(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileImagePreviewOverlay(
    state: PreviewImageState,
    isEnglish: Boolean,
    onSelectImage: (File) -> Unit,
    onOpenExternal: (File) -> Unit,
    onClose: () -> Unit
) {
    val currentPreview = state.current
    val imageList = state.images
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

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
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
                                if (imageList.size > 1 && currentIdx in imageList.indices) {
                                    onSelectImage(imageList[(currentIdx + 1) % imageList.size])
                                }
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                if (imageList.size > 1 && currentIdx in imageList.indices) {
                                    onSelectImage(imageList[(currentIdx - 1 + imageList.size) % imageList.size])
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
                    text = if (isEnglish) "Could not load image or file is corrupted." else "Resim yüklenemedi veya dosya bozuk.",
                    color = TextSecondary,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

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
                    val posText = if (currentIdx >= 0 && imageList.size > 1) {
                        if (isEnglish) "${currentIdx + 1} / ${imageList.size}  •  Left/Right to browse"
                        else "${currentIdx + 1} / ${imageList.size}  •  Sol/Sağ ile geçiş"
                    } else {
                        LocalWifiFileServer.formatBytes(currentPreview.length())
                    }
                    Text(text = posText, color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (imageList.size > 1 && currentIdx >= 0) {
                        FileActionButton(
                            text = if (isEnglish) "◀ Prev" else "◀ Önceki",
                            modifier = Modifier.wrapContentWidth(),
                            onClick = { onSelectImage(imageList[(currentIdx - 1 + imageList.size) % imageList.size]) }
                        )
                        FileActionButton(
                            text = if (isEnglish) "Next ▶" else "Sonraki ▶",
                            modifier = Modifier.wrapContentWidth(),
                            onClick = { onSelectImage(imageList[(currentIdx + 1) % imageList.size]) }
                        )
                    }
                    FileActionButton(
                        text = if (isEnglish) "Open External" else "Harici Aç",
                        modifier = Modifier.wrapContentWidth(),
                        onClick = { onOpenExternal(currentPreview) }
                    )
                    FileActionButton(
                        text = if (isEnglish) "Close" else "Kapat",
                        highlight = true,
                        modifier = Modifier.wrapContentWidth(),
                        onClick = onClose
                    )
                }
            }
        }
    }
}

private fun isConfirmKeyCode(keyCode: Int): Boolean =
    keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
        keyCode == KeyEvent.KEYCODE_BUTTON_A ||
        keyCode == KeyEvent.KEYCODE_BUTTON_SELECT ||
        keyCode == KeyEvent.KEYCODE_SPACE

@Composable
private fun FileContextMenuDialog(
    menuFile: File,
    isEnglish: Boolean,
    onUnzip: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onRename: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRequestPermanentDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    var hasSeenFreshConfirmDown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.dp, AccentCyan),
            modifier = Modifier
                .widthIn(min = 290.dp, max = 360.dp)
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (!isConfirmKeyCode(native.keyCode)) return@onPreviewKeyEvent false
                    when (native.action) {
                        KeyEvent.ACTION_DOWN -> {
                            if (native.repeatCount == 0) {
                                hasSeenFreshConfirmDown = true
                                false
                            } else {
                                true
                            }
                        }
                        KeyEvent.ACTION_UP -> {
                            if (!hasSeenFreshConfirmDown) {
                                true
                            } else {
                                hasSeenFreshConfirmDown = false
                                false
                            }
                        }
                        else -> false
                    }
                }
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(menuFile.name, color = AccentCyan, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val isZip = menuFile.extension.equals("zip", ignoreCase = true)
                if (isZip) {
                    FileActionButton(
                        text = if (isEnglish) "Extract Here (Unzip)" else "Buraya Çıkar (Unzip)",
                        highlight = true,
                        modifier = Modifier.fillMaxWidth().focusRequester(firstFocus),
                        onClick = onUnzip
                    )
                }
                FileActionButton(
                    text = if (isEnglish) "Share (Bluetooth / App)" else "Paylaş (Bluetooth / Uygulama)",
                    modifier = if (!isZip) Modifier.fillMaxWidth().focusRequester(firstFocus) else Modifier.fillMaxWidth(),
                    onClick = onShare
                )
                FileActionButton(text = if (isEnglish) "Copy" else "Kopyala", onClick = onCopy)
                FileActionButton(text = if (isEnglish) "Cut (Move)" else "Kes (Taşı)", onClick = onCut)
                FileActionButton(text = if (isEnglish) "Rename" else "Yeniden Adlandır", onClick = onRename)
                FileActionButton(text = if (isEnglish) "Move to Trash" else "Geri Dönüşüme Taşı", onClick = onMoveToTrash)
                FileActionButton(text = if (isEnglish) "Delete Permanently" else "Kalıcı Sil", onClick = onRequestPermanentDelete)
                FileActionButton(text = if (isEnglish) "Cancel" else "İptal", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun FileConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    cancelText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancelFocus = remember { FocusRequester() }
    var hasSeenFreshConfirmDown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { cancelFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.5.dp, Color(0xFFFF5252)),
            modifier = Modifier
                .widthIn(min = 300.dp, max = 420.dp)
                .onPreviewKeyEvent { ev ->
                    val native = ev.nativeKeyEvent
                    if (!isConfirmKeyCode(native.keyCode)) return@onPreviewKeyEvent false
                    when (native.action) {
                        KeyEvent.ACTION_DOWN -> {
                            if (native.repeatCount == 0) {
                                hasSeenFreshConfirmDown = true
                                false
                            } else {
                                true
                            }
                        }
                        KeyEvent.ACTION_UP -> {
                            if (!hasSeenFreshConfirmDown) {
                                true
                            } else {
                                hasSeenFreshConfirmDown = false
                                false
                            }
                        }
                        else -> false
                    }
                }
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, color = Color(0xFFFF8A80), fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
                Text(message, color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(
                            text = cancelText,
                            highlight = true,
                            modifier = Modifier.fillMaxWidth().focusRequester(cancelFocus),
                            onClick = onDismiss
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = confirmText, onClick = onConfirm)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudDriveDialog(
    isEnglish: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { firstFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.dp, AccentCyan),
            modifier = Modifier.widthIn(min = 300.dp, max = 380.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isEnglish) "CLOUD STORAGE" else "BULUT DEPOLAMA",
                    color = AccentCyan,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = if (isEnglish)
                        "Opens the installed app directly, or signs in safely via Dizdar Browser without extra SDK bloat."
                    else
                        "Kurulu uygulama varsa doğrudan açılır; yoksa ekstra SDK/sunucu yükü olmadan yerleşik tarayıcıyla güvenli oturum açılır.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall
                )
                listOf(
                    Triple("Google Drive", "com.google.android.apps.docs", "https://drive.google.com"),
                    Triple("Microsoft OneDrive", "com.microsoft.skydrive", "https://onedrive.live.com"),
                    Triple("Dropbox", "com.dropbox.android", "https://www.dropbox.com"),
                    Triple("Yandex Disk", "ru.yandex.disk", "https://disk.yandex.com")
                ).forEachIndexed { idx, (name, pkg, url) ->
                    val installedIntent = remember(pkg) { context.packageManager.getLaunchIntentForPackage(pkg) }
                    val suffix = if (installedIntent != null) {
                        if (isEnglish) " (App)" else " (Uygulama)"
                    } else " (Web)"
                    FileActionButton(
                        text = "$name$suffix",
                        modifier = if (idx == 0) Modifier.fillMaxWidth().focusRequester(firstFocus) else Modifier.fillMaxWidth(),
                        onClick = {
                            onDismiss()
                            if (installedIntent != null) {
                                runCatching { context.startActivity(installedIntent) }
                            } else {
                                runCatching {
                                    context.startActivity(Intent(context, TvBrowserActivity::class.java).apply {
                                        putExtra("initial_url", url)
                                        putExtra("is_english", isEnglish)
                                    })
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        if (isEnglish) "Dizdar Browser is disabled." else "Dizdar Browser etkin değil.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    )
                }
                FileActionButton(text = if (isEnglish) "Close" else "Kapat", onClick = onDismiss)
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
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = label, color = TextSecondary, fontSize = 11.sp)
            Text(text = url, color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

/**
 * Pure Compose Canvas ISO/IEC 18004 QR Code (Version 3 / Version 4, Byte mode, EC Level L).
 * Zero third-party dependencies — scannable by standard phone cameras.
 */
@Composable
private fun QrCodeCanvas(content: String, size: Dp) {
    val matrix = remember(content) { PureQrEncoder.encode(content) }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        modifier = Modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val n = matrix.size
            if (n <= 0) return@Canvas
            val cell = this.size.width / n.toFloat()
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(c * cell, r * cell),
                            size = ComposeSize(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}

internal object PureQrEncoder {
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int =
        if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun rsComputeEc(data: ByteArray, ecLen: Int): ByteArray {
        var poly = IntArray(1) { 1 }
        for (i in 0 until ecLen) {
            val next = IntArray(poly.size + 1)
            val root = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], root)
            }
            poly = next
        }
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (j in 0 until ecLen) {
                    rem[j] = rem[j] xor gfMul(poly[j + 1], factor)
                }
            }
        }
        return ByteArray(ecLen) { rem[it].toByte() }
    }

    private fun computeFormatBits(ecBits: Int, mask: Int): Int {
        val data = (ecBits shl 3) or mask
        var rem = data shl 10
        val poly = 0b10100110111
        for (i in 14 downTo 10) {
            if ((rem ushr i) and 1 != 0) {
                rem = rem xor (poly shl (i - 10))
            }
        }
        return ((data shl 10) or rem) xor 0b101010000010010
    }

    fun encode(text: String): Array<BooleanArray> {
        val payload = text.toByteArray(Charsets.UTF_8)
        // Version 3-L (29x29, 55 data, 15 EC) or Version 4-L (33x33, 80 data, 20 EC)
        val (size, dataCap, ecLen, alignPos) = if (payload.size <= 53) {
            intArrayOf(29, 55, 15, 22)
        } else {
            intArrayOf(33, 80, 20, 26)
        }
        val usable = payload.copyOf(minOf(payload.size, dataCap - 2))

        val bits = ArrayList<Boolean>(dataCap * 8)
        fun pushBits(v: Int, len: Int) {
            for (i in len - 1 downTo 0) bits.add(((v ushr i) and 1) != 0)
        }
        pushBits(0b0100, 4) // Byte mode
        pushBits(usable.size, 8)
        for (b in usable) pushBits(b.toInt() and 0xFF, 8)
        val maxBits = dataCap * 8
        repeat(minOf(4, maxBits - bits.size)) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)
        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (bits.size < maxBits) {
            pushBits(padBytes[padIdx % 2], 8)
            padIdx++
        }

        val dataBytes = ByteArray(dataCap) { idx ->
            var v = 0
            for (b in 0 until 8) {
                if (bits[idx * 8 + b]) v = v or (1 shl (7 - b))
            }
            v.toByte()
        }
        val ecBytes = rsComputeEc(dataBytes, ecLen)
        val allCodewords = ByteArray(dataCap + ecLen)
        System.arraycopy(dataBytes, 0, allCodewords, 0, dataCap)
        System.arraycopy(ecBytes, 0, allCodewords, dataCap, ecLen)

        val modules = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = dark
                isFunc[r][c] = true
            }
        }

        fun drawFinder(top: Int, left: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val rr = top + r
                    val cc = left + c
                    if (rr !in 0 until size || cc !in 0 until size) continue
                    val dark = r in 0..6 && c in 0..6 &&
                        (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4))
                    setFunc(rr, cc, dark)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 8 until size - 8) {
            setFunc(6, i, i % 2 == 0)
            setFunc(i, 6, i % 2 == 0)
        }

        // Alignment pattern at (alignPos, alignPos)
        for (dr in -2..2) {
            for (dc in -2..2) {
                val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                setFunc(alignPos + dr, alignPos + dc, dist != 1)
            }
        }

        // Format info & dark module (EC-L = 0b01, Mask 0 = 0b000)
        val fmt = computeFormatBits(0b01, 0)
        for (i in 0..5) setFunc(8, i, ((fmt ushr i) and 1) != 0)
        setFunc(8, 7, ((fmt ushr 6) and 1) != 0)
        setFunc(8, 8, ((fmt ushr 7) and 1) != 0)
        setFunc(7, 8, ((fmt ushr 8) and 1) != 0)
        for (i in 9..14) setFunc(14 - i, 8, ((fmt ushr i) and 1) != 0)

        for (i in 0..7) setFunc(size - 1 - i, 8, ((fmt ushr i) and 1) != 0)
        for (i in 8..14) setFunc(8, size - 15 + i, ((fmt ushr i) and 1) != 0)
        setFunc(size - 8, 8, true) // Dark module

        // Zigzag data placement with Mask 0: (r + c) % 2 == 0
        var bitIndex = 0
        val totalBits = allCodewords.size * 8
        var col = size - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col--
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFunc[r][c]) {
                        val bit = if (bitIndex < totalBits) {
                            val byteVal = allCodewords[bitIndex ushr 3].toInt() and 0xFF
                            ((byteVal ushr (7 - (bitIndex and 7))) and 1) != 0
                        } else false
                        bitIndex++
                        val masked = if ((r + c) % 2 == 0) !bit else bit
                        modules[r][c] = masked
                    }
                }
            }
            upward = !upward
            col -= 2
        }
        return modules
    }
}

/**
 * Pure Compose Canvas crisp vector icons (zero reliance on inconsistent OS emoji fonts or external icon packs).
 */
@Composable
private fun FileVectorIcon(
    kind: FileIconKind,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.085f).coerceAtLeast(2f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (kind) {
            FileIconKind.STORAGE -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.22f), ComposeSize(w * 0.72f, h * 0.56f), CornerRadius(w * 0.1f), style = stroke)
                drawLine(tint, Offset(w * 0.14f, h * 0.56f), Offset(w * 0.86f, h * 0.56f), strokeWidth = sw)
                drawCircle(tint, radius = w * 0.05f, center = Offset(w * 0.72f, h * 0.67f))
            }
            FileIconKind.FOLDER -> {
                val p = Path().apply {
                    moveTo(w * 0.12f, h * 0.28f)
                    lineTo(w * 0.42f, h * 0.28f)
                    lineTo(w * 0.50f, h * 0.36f)
                    lineTo(w * 0.88f, h * 0.36f)
                    lineTo(w * 0.88f, h * 0.78f)
                    lineTo(w * 0.12f, h * 0.78f)
                    close()
                }
                drawPath(p, tint, style = stroke)
            }
            FileIconKind.DOWNLOAD -> {
                drawLine(tint, Offset(w * 0.5f, h * 0.18f), Offset(w * 0.5f, h * 0.64f), strokeWidth = sw, cap = StrokeCap.Round)
                val arrow = Path().apply {
                    moveTo(w * 0.30f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.68f)
                    lineTo(w * 0.70f, h * 0.48f)
                }
                drawPath(arrow, tint, style = stroke)
                drawLine(tint, Offset(w * 0.20f, h * 0.82f), Offset(w * 0.80f, h * 0.82f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            FileIconKind.BLUETOOTH -> {
                val p = Path().apply {
                    moveTo(w * 0.32f, h * 0.32f)
                    lineTo(w * 0.68f, h * 0.66f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.68f, h * 0.34f)
                    lineTo(w * 0.32f, h * 0.68f)
                }
                drawPath(p, tint, style = stroke)
            }
            FileIconKind.REMOTE -> {
                drawArc(tint, -145f, 110f, false, Offset(w * 0.12f, h * 0.24f), ComposeSize(w * 0.76f, h * 0.76f), style = stroke)
                drawArc(tint, -140f, 100f, false, Offset(w * 0.26f, h * 0.40f), ComposeSize(w * 0.48f, h * 0.48f), style = stroke)
                drawCircle(tint, radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.72f))
            }
            FileIconKind.CLOUD -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.46f), ComposeSize(w * 0.72f, h * 0.30f), CornerRadius(w * 0.15f), style = stroke)
                drawArc(tint, 180f, 180f, false, Offset(w * 0.28f, h * 0.24f), ComposeSize(w * 0.44f, h * 0.44f), style = stroke)
            }
            FileIconKind.ANALYSIS -> {
                drawLine(tint, Offset(w * 0.22f, h * 0.80f), Offset(w * 0.22f, h * 0.54f), strokeWidth = sw * 1.3f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.50f, h * 0.80f), Offset(w * 0.50f, h * 0.26f), strokeWidth = sw * 1.3f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.78f, h * 0.80f), Offset(w * 0.78f, h * 0.40f), strokeWidth = sw * 1.3f, cap = StrokeCap.Round)
            }
            FileIconKind.IMAGE -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.20f), ComposeSize(w * 0.72f, h * 0.60f), CornerRadius(w * 0.08f), style = stroke)
                drawCircle(tint, radius = w * 0.07f, center = Offset(w * 0.34f, h * 0.38f))
                val m = Path().apply {
                    moveTo(w * 0.18f, h * 0.74f)
                    lineTo(w * 0.42f, h * 0.52f)
                    lineTo(w * 0.58f, h * 0.64f)
                    lineTo(w * 0.72f, h * 0.48f)
                    lineTo(w * 0.84f, h * 0.74f)
                }
                drawPath(m, tint, style = stroke)
            }
            FileIconKind.VIDEO -> {
                drawRoundRect(tint, Offset(w * 0.14f, h * 0.22f), ComposeSize(w * 0.72f, h * 0.56f), CornerRadius(w * 0.10f), style = stroke)
                val play = Path().apply {
                    moveTo(w * 0.42f, h * 0.36f)
                    lineTo(w * 0.66f, h * 0.50f)
                    lineTo(w * 0.42f, h * 0.64f)
                    close()
                }
                drawPath(play, tint)
            }
            FileIconKind.MUSIC -> {
                drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.32f, h * 0.72f), style = stroke)
                drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.70f, h * 0.64f), style = stroke)
                drawLine(tint, Offset(w * 0.43f, h * 0.72f), Offset(w * 0.43f, h * 0.26f), strokeWidth = sw)
                drawLine(tint, Offset(w * 0.81f, h * 0.64f), Offset(w * 0.81f, h * 0.20f), strokeWidth = sw)
                drawLine(tint, Offset(w * 0.43f, h * 0.26f), Offset(w * 0.81f, h * 0.20f), strokeWidth = sw * 1.2f)
            }
            FileIconKind.APK -> {
                drawArc(tint, 180f, 180f, false, Offset(w * 0.24f, h * 0.24f), ComposeSize(w * 0.52f, h * 0.46f), style = stroke)
                drawLine(tint, Offset(w * 0.24f, h * 0.48f), Offset(w * 0.76f, h * 0.48f), strokeWidth = sw)
                drawRoundRect(tint, Offset(w * 0.24f, h * 0.48f), ComposeSize(w * 0.52f, h * 0.32f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(tint, Offset(w * 0.36f, h * 0.26f), Offset(w * 0.28f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.26f), Offset(w * 0.72f, h * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            FileIconKind.ARCHIVE -> {
                drawRoundRect(tint, Offset(w * 0.18f, h * 0.18f), ComposeSize(w * 0.64f, h * 0.64f), CornerRadius(w * 0.08f), style = stroke)
                drawLine(tint, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.80f), strokeWidth = sw)
                drawLine(tint, Offset(w * 0.40f, h * 0.36f), Offset(w * 0.60f, h * 0.36f), strokeWidth = sw)
                drawLine(tint, Offset(w * 0.40f, h * 0.52f), Offset(w * 0.60f, h * 0.52f), strokeWidth = sw)
                drawLine(tint, Offset(w * 0.40f, h * 0.68f), Offset(w * 0.60f, h * 0.68f), strokeWidth = sw)
            }
            FileIconKind.TRASH -> {
                drawLine(tint, Offset(w * 0.20f, h * 0.28f), Offset(w * 0.80f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.38f, h * 0.18f), Offset(w * 0.62f, h * 0.18f), strokeWidth = sw, cap = StrokeCap.Round)
                val bin = Path().apply {
                    moveTo(w * 0.26f, h * 0.28f)
                    lineTo(w * 0.32f, h * 0.82f)
                    lineTo(w * 0.68f, h * 0.82f)
                    lineTo(w * 0.74f, h * 0.28f)
                }
                drawPath(bin, tint, style = stroke)
            }
            FileIconKind.DOC, FileIconKind.FILE -> {
                val p = Path().apply {
                    moveTo(w * 0.24f, h * 0.16f)
                    lineTo(w * 0.60f, h * 0.16f)
                    lineTo(w * 0.78f, h * 0.34f)
                    lineTo(w * 0.78f, h * 0.84f)
                    lineTo(w * 0.24f, h * 0.84f)
                    close()
                }
                drawPath(p, tint, style = stroke)
                drawLine(tint, Offset(w * 0.36f, h * 0.48f), Offset(w * 0.66f, h * 0.48f), strokeWidth = sw * 0.85f)
                drawLine(tint, Offset(w * 0.36f, h * 0.64f), Offset(w * 0.60f, h * 0.64f), strokeWidth = sw * 0.85f)
            }
        }
    }
}

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
private val VIDEO_THUMB_EXTENSIONS = setOf("mp4", "mkv", "avi", "webm", "mov", "ts", "flv")

// Memory-bounded LruCache (max 16 MB in KB) instead of unbounded item count
private val thumbnailCache = object : LruCache<String, Bitmap>(16 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int {
        return (value.byteCount / 1024).coerceAtLeast(1)
    }
}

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
            FileVectorIcon(kind = fileIconKind(file), tint = fileIconAccent(file), size = 24.dp)
        }
    }
}

private fun decodeSampledBitmap(file: File, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        val height = options.outHeight
        val width = options.outWidth
        if (height <= 0 || width <= 0) return null
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            // Use || so panoramic/tall images (e.g. 10000x300) still downsample cleanly and never OOM
            while (halfHeight / inSampleSize >= reqHeight || halfWidth / inSampleSize >= reqWidth) {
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

private fun fileIconKind(file: File): FileIconKind = when {
    file.isDirectory -> FileIconKind.FOLDER
    file.extension.equals("apk", true) -> FileIconKind.APK
    file.extension.lowercase() in VIDEO_THUMB_EXTENSIONS || file.extension.lowercase() in setOf("m3u8", "m3u") -> FileIconKind.VIDEO
    file.extension.lowercase() in IMAGE_EXTENSIONS -> FileIconKind.IMAGE
    file.extension.lowercase() in setOf("mp3", "wav", "flac", "aac", "ogg", "m4a") -> FileIconKind.MUSIC
    file.extension.lowercase() in setOf("zip", "rar", "7z", "tar", "gz") -> FileIconKind.ARCHIVE
    file.extension.lowercase() in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml") -> FileIconKind.DOC
    else -> FileIconKind.FILE
}

private fun fileIconAccent(file: File): Color = when (fileIconKind(file)) {
    FileIconKind.FOLDER -> Color(0xFFFFCA28)
    FileIconKind.APK -> Color(0xFFFF9100)
    FileIconKind.VIDEO -> Color(0xFF29B6F6)
    FileIconKind.IMAGE -> Color(0xFFFFAB40)
    FileIconKind.MUSIC -> Color(0xFFCE93D8)
    FileIconKind.ARCHIVE -> Color(0xFF42A5F5)
    FileIconKind.DOC -> Color(0xFFEF5350)
    else -> Color(0xFF90A4AE)
}

@Composable
private fun SimpleTextInputDialog(
    title: String,
    initialValue: String,
    placeholder: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { fieldFocus.requestFocus() }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xF5080B11),
            border = BorderStroke(1.dp, AccentCyan),
            modifier = Modifier.widthIn(min = 300.dp, max = 380.dp)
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
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = confirmLabel, highlight = true, onClick = { onConfirm(value) })
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        FileActionButton(text = cancelLabel, onClick = onDismiss)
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
    highlight: Boolean = false,
    verticalPadding: Dp = 8.dp,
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
            highlight -> Color(0x2800E5FF)
            else -> SurfaceGlass
        },
        border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) Color.White else if (highlight) AccentCyan else Color(0x22FFFFFF))
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = verticalPadding),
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
