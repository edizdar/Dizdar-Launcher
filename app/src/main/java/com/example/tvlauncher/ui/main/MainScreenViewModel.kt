package com.example.tvlauncher.ui.main

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.role.RoleManager
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tvlauncher.MainActivity
import com.example.tvlauncher.R
import com.example.tvlauncher.browser.BrowserPrefs
import com.example.tvlauncher.browser.TvBrowserActivity
import com.example.tvlauncher.data.AppFolder
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.DataRepository
import com.example.tvlauncher.data.GitHubApkApp
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.files.FileManagerPrefs
import com.example.tvlauncher.files.TvFileManagerActivity
import com.example.tvlauncher.screensaver.DizdarScreensaverActivity
import com.example.tvlauncher.screensaver.ScreensaverPrefs
import com.example.tvlauncher.services.LauncherAccessibilityService
import com.example.tvlauncher.ui.main.MainScreenUiState.Success
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID

data class TvInputData(
  val id: String,
  val label: String,
  val isPassthrough: Boolean,
  val type: Int,
  val isConnected: Boolean
)

internal data class LauncherSettingsBackup(
  val favorites: Set<String> = emptySet(),
  val hiddenApps: Set<String> = emptySet(),
  val customOrder: List<String> = emptyList(),
  val gridColumns: Int = 10,
  val sortType: String = "custom",
  val backgroundType: String = "preset",
  val presetTheme: String = "obsidian",
  val customBgStart: String = "#0A0E17",
  val customBgEnd: String = "#05070A",
  val iconSizeSetting: String = "standard",
  val screensaverTimeoutMin: Int = 5,
  val screensaverFolder: String? = null,
  val appLanguage: String = "tr",
  val customFolders: List<AppFolder> = emptyList()
)

class MainScreenViewModel(
  private val dataRepository: DataRepository,
  context: Context
) : ViewModel() {

  // Always retain applicationContext only, preventing Activity leaks
  @SuppressLint("StaticFieldLeak")
  private val appContext: Context = context.applicationContext

  private val sharedPrefs = appContext.getSharedPreferences("dizdar_launcher_prefs", Context.MODE_PRIVATE)

  val isLiveTvDevice: Boolean = runCatching {
    appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LIVE_TV)
  }.getOrDefault(false)

  private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())
  private val _hasLoadedApps = MutableStateFlow(false)
  private val _loadError = MutableStateFlow<Throwable?>(null)
  private var appsCollectorJob: Job? = null
  private var loadCustomBgJob: Job? = null

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _customFolders = MutableStateFlow<List<AppFolder>>(
    parseFoldersJson(sharedPrefs.getString("custom_folders_json", null))
  )
  val customFolders: StateFlow<List<AppFolder>> = _customFolders.asStateFlow()

  private val _selectedFolderId = MutableStateFlow<String?>(null)
  val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

  private val _remoteBatteryPercent = MutableStateFlow<Int?>(null)
  val remoteBatteryPercent: StateFlow<Int?> = _remoteBatteryPercent.asStateFlow()

  private val _remoteDeviceName = MutableStateFlow<String?>(null)
  val remoteDeviceName: StateFlow<String?> = _remoteDeviceName.asStateFlow()

  private val _homeIntentCounter = MutableStateFlow(0L)
  val homeIntentCounter: StateFlow<Long> = _homeIntentCounter.asStateFlow()

  private val _mediaViewerPromptDismissed = MutableStateFlow(
    sharedPrefs.getBoolean("media_viewer_prompt_dismissed", false)
  )
  val mediaViewerPromptDismissed: StateFlow<Boolean> = _mediaViewerPromptDismissed.asStateFlow()

  private val _favorites = MutableStateFlow<Set<String>>(
    sharedPrefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
  )
  val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

  private val _customOrder = MutableStateFlow<List<String>>(
    sharedPrefs.getString("custom_order", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
  )

  private val _gridColumns = MutableStateFlow(sharedPrefs.getInt("grid_columns", 10))
  val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

  private val _sortType = MutableStateFlow(sharedPrefs.getString("sort_type", "custom") ?: "custom")
  val sortType: StateFlow<String> = _sortType.asStateFlow()

  private val _backgroundType = MutableStateFlow(sharedPrefs.getString("background_type", "preset") ?: "preset")
  val backgroundType: StateFlow<String> = _backgroundType.asStateFlow()

  private val _presetTheme = MutableStateFlow(sharedPrefs.getString("preset_theme", "obsidian") ?: "obsidian")
  val presetTheme: StateFlow<String> = _presetTheme.asStateFlow()

  private val _customImageUri = MutableStateFlow(sharedPrefs.getString("custom_image_uri", null))
  val customImageUri: StateFlow<String?> = _customImageUri.asStateFlow()

  private val _customBgVersion = MutableStateFlow(0L)
  val customBgVersion: StateFlow<Long> = _customBgVersion.asStateFlow()

  private val _customBgBitmap = MutableStateFlow<Bitmap?>(null)
  val customBgBitmap: StateFlow<Bitmap?> = _customBgBitmap.asStateFlow()

  private val _hiddenApps = MutableStateFlow<Set<String>>(
    sharedPrefs.getStringSet("hidden_apps", emptySet())?.toSet() ?: emptySet()
  )
  val hiddenApps: StateFlow<Set<String>> = _hiddenApps.asStateFlow()

  private val _customBgStart = MutableStateFlow(sharedPrefs.getString("custom_bg_start", "#0A0E17") ?: "#0A0E17")
  val customBgStart: StateFlow<String> = _customBgStart.asStateFlow()

  private val _customBgEnd = MutableStateFlow(sharedPrefs.getString("custom_bg_end", "#05070A") ?: "#05070A")
  val customBgEnd: StateFlow<String> = _customBgEnd.asStateFlow()

  private val _iconSizeSetting = MutableStateFlow(sharedPrefs.getString("app_icon_size", "standard") ?: "standard")
  val iconSizeSetting: StateFlow<String> = _iconSizeSetting.asStateFlow()

  val allAppsList: StateFlow<List<AppInfo>> = _allApps.asStateFlow()

  private val _isDefaultLauncherState = MutableStateFlow(true)
  val isDefaultLauncherState: StateFlow<Boolean> = _isDefaultLauncherState.asStateFlow()

  // Lightweight Screensaver settings (0 background load when idle)
  private val _screensaverTimeoutMin = MutableStateFlow(sharedPrefs.getInt("screensaver_timeout_min", 5))
  val screensaverTimeoutMin: StateFlow<Int> = _screensaverTimeoutMin.asStateFlow()

  private val _screensaverFolder = MutableStateFlow<String?>(sharedPrefs.getString("screensaver_folder", null))
  val screensaverFolder: StateFlow<String?> = _screensaverFolder.asStateFlow()

  // Language (TR / EN) and Manual Update Check state (zero background load)
  private val _appLanguage = MutableStateFlow(sharedPrefs.getString("app_language", "tr") ?: "tr")
  val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

  private val _isCheckingUpdate = MutableStateFlow(false)
  val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

  private val _isDownloadingUpdate = MutableStateFlow(false)
  private val _isDownloadingMediaViewer = MutableStateFlow(false)

  private val _availableRelease = MutableStateFlow<ReleaseInfo?>(null)
  val availableRelease: StateFlow<ReleaseInfo?> = _availableRelease.asStateFlow()

  private val _updateStatusMessage = MutableStateFlow<String?>(null)
  val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

  private val _isBrowserRemoved = MutableStateFlow(BrowserPrefs.isBrowserRemoved(appContext))
  val isBrowserRemoved: StateFlow<Boolean> = _isBrowserRemoved.asStateFlow()

  private val _isFileManagerRemoved = MutableStateFlow(FileManagerPrefs.isRemoved(appContext))
  val isFileManagerRemoved: StateFlow<Boolean> = _isFileManagerRemoved.asStateFlow()

  private val _isScreensaverRemoved = MutableStateFlow(ScreensaverPrefs.isRemoved(appContext))
  val isScreensaverRemoved: StateFlow<Boolean> = _isScreensaverRemoved.asStateFlow()

  private val _isMediaViewerInstalled = MutableStateFlow(
    UpdateChecker.isPackageInstalled(appContext, UpdateChecker.MEDIA_VIEWER_PACKAGE)
  )
  val isMediaViewerInstalled: StateFlow<Boolean> = _isMediaViewerInstalled.asStateFlow()

  private val _mediaViewerStatus = MutableStateFlow<String?>(null)
  val mediaViewerStatus: StateFlow<String?> = _mediaViewerStatus.asStateFlow()

  private val _githubApps = MutableStateFlow<List<GitHubApkApp>>(emptyList())
  val githubApps: StateFlow<List<GitHubApkApp>> = _githubApps.asStateFlow()

  private val _isLoadingGithubApps = MutableStateFlow(false)
  val isLoadingGithubApps: StateFlow<Boolean> = _isLoadingGithubApps.asStateFlow()

  private val _githubAppsStatus = MutableStateFlow<String?>(null)
  val githubAppsStatus: StateFlow<String?> = _githubAppsStatus.asStateFlow()

  private val _downloadingGithubRepo = MutableStateFlow<String?>(null)
  val downloadingGithubRepo: StateFlow<String?> = _downloadingGithubRepo.asStateFlow()

  private var silentUpdateChecked = false

  private val _tvInputs = MutableStateFlow<List<TvInputData>>(emptyList())
  val tvInputs: StateFlow<List<TvInputData>> = _tvInputs.asStateFlow()

  private val _showInputsDialog = MutableStateFlow(false)
  val showInputsDialog: StateFlow<Boolean> = _showInputsDialog.asStateFlow()

  private val _showUsbDialog = MutableStateFlow(false)
  val showUsbDialog: StateFlow<Boolean> = _showUsbDialog.asStateFlow()

  init {
    checkDefaultLauncher()
    startAppsCollection()
    viewModelScope.launch {
      MainActivity.homeIntentCounter.drop(1).collect {
        onHomeIntentReceived()
      }
    }
  }

  private fun startAppsCollection() {
    appsCollectorJob?.cancel()
    appsCollectorJob = viewModelScope.launch {
      dataRepository.data
        .catch { err ->
          _loadError.value = err
          _hasLoadedApps.value = true
        }
        .collectLatest { apps ->
          _loadError.value = null
          _allApps.value = apps
          _hasLoadedApps.value = true
        }
    }
  }

  fun retryLoadApps() {
    _loadError.value = null
    _hasLoadedApps.value = false
    startAppsCollection()
    dataRepository.refresh()
  }

  fun setSearchQuery(query: String) {
    _searchQuery.value = query
  }

  fun searchInDizdarBrowser(rawQuery: String) {
    val url = buildGoogleSearchUrl(rawQuery)
    if (url.isBlank()) return
    val isEn = _appLanguage.value == "en"
    if (!_isBrowserRemoved.value) {
      try {
        val intent = Intent(appContext, TvBrowserActivity::class.java).apply {
          action = Intent.ACTION_VIEW
          data = url.toUri()
          putExtra("is_english", isEn)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        return
      } catch (_: Exception) {
        // Fallback to external browser below
      }
    }
    try {
      val fallbackIntent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      appContext.startActivity(fallbackIntent)
    } catch (_: Exception) {
      // Ignore if no browser available
    }
  }

  fun selectFolder(folderId: String?) {
    if (folderId == null || _customFolders.value.any { it.id == folderId }) {
      _selectedFolderId.value = folderId
    } else {
      _selectedFolderId.value = null
    }
  }

  fun createFolder(name: String): String {
    val cleanName = name.trim()
    if (cleanName.isEmpty()) return ""
    val id = "folder_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
    val updated = applyCreateFolder(_customFolders.value, id, cleanName)
    _customFolders.value = updated
    persistCustomFolders(updated)
    return id
  }

  fun renameFolder(folderId: String, newName: String) {
    val updated = applyRenameFolder(_customFolders.value, folderId, newName)
    if (updated != _customFolders.value) {
      _customFolders.value = updated
      persistCustomFolders(updated)
    }
  }

  fun deleteFolder(folderId: String) {
    val updated = applyDeleteFolder(_customFolders.value, folderId)
    if (updated != _customFolders.value) {
      _customFolders.value = updated
      if (_selectedFolderId.value == folderId) {
        _selectedFolderId.value = null
      }
      persistCustomFolders(updated)
    }
  }

  fun toggleAppInFolder(folderId: String, packageName: String) {
    val updated = applyToggleAppInFolder(_customFolders.value, folderId, packageName)
    if (updated != _customFolders.value) {
      _customFolders.value = updated
      persistCustomFolders(updated)
    }
  }

  private fun persistCustomFolders(folders: List<AppFolder>) {
    sharedPrefs.edit {
      putString("custom_folders_json", serializeFoldersJson(folders))
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshRemoteBattery() {
    viewModelScope.launch(Dispatchers.IO) {
      val result = readConnectedBluetoothRemoteBattery()
      _remoteDeviceName.value = result?.first
      _remoteBatteryPercent.value = result?.second
    }
  }

  @SuppressLint("MissingPermission")
  private fun readConnectedBluetoothRemoteBattery(): Pair<String, Int>? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
      ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      return null
    }
    return try {
      val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
      val adapter = btManager?.adapter ?: return null
      if (!adapter.isEnabled) return null
      val bonded = adapter.bondedDevices ?: return null

      val getBatteryMethod = BluetoothDevice::class.java.getMethod("getBatteryLevel")
      val isConnectedMethod = runCatching {
        BluetoothDevice::class.java.getMethod("isConnected")
      }.getOrNull()

      var fallbackCandidate: Pair<String, Int>? = null
      for (device in bonded) {
        val connected = try {
          (isConnectedMethod?.invoke(device) as? Boolean) ?: true
        } catch (_: Exception) {
          true
        }
        if (!connected) continue

        val level = try {
          (getBatteryMethod.invoke(device) as? Int) ?: -1
        } catch (_: Exception) {
          -1
        }
        if (level !in 0..100) continue

        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth Remote"
        val majorClass = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
        val lowerName = name.lowercase(Locale.ROOT)
        val isLikelyRemote = majorClass == BluetoothClass.Device.Major.PERIPHERAL ||
          lowerName.contains("remote") ||
          lowerName.contains("kumanda") ||
          lowerName.contains("rc") ||
          lowerName.contains("controller") ||
          lowerName.contains("tv")

        if (isLikelyRemote) {
          return name to level
        }
        if (fallbackCandidate == null) {
          fallbackCandidate = name to level
        }
      }
      fallbackCandidate
    } catch (_: SecurityException) {
      null
    } catch (_: Exception) {
      null
    }
  }

  fun onHomeIntentReceived() {
    _homeIntentCounter.update { it + 1L }
  }

  fun dismissMediaViewerPrompt() {
    _mediaViewerPromptDismissed.value = true
    sharedPrefs.edit { putBoolean("media_viewer_prompt_dismissed", true) }
  }

  fun getRoleHomeIntent(): Intent? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
    return try {
      val roleManager = appContext.getSystemService(RoleManager::class.java)
      if (roleManager != null &&
        roleManager.isRoleAvailable(RoleManager.ROLE_HOME) &&
        !roleManager.isRoleHeld(RoleManager.ROLE_HOME)
      ) {
        roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
      } else {
        null
      }
    } catch (_: Exception) {
      null
    }
  }

  fun loadCustomBackground(context: Context, uriStr: String?) {
    val resolverContext = context.applicationContext
    loadCustomBgJob?.cancel()
    loadCustomBgJob = viewModelScope.launch(Dispatchers.IO) {
      if (uriStr.isNullOrBlank()) {
        _customBgBitmap.value = null
        return@launch
      }
      try {
        val bitmap = if (uriStr.startsWith("file:") || uriStr.startsWith("/")) {
          val path = if (uriStr.startsWith("file:")) {
            uriStr.toUri().path ?: uriStr.substringAfter("file:")
          } else {
            uriStr
          }
          val file = File(path)
          if (file.exists()) {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) {
              null
            } else {
              options.inSampleSize = calculateInSampleSize(options, 1280, 720)
              options.inJustDecodeBounds = false
              BitmapFactory.decodeFile(file.absolutePath, options)
            }
          } else {
            Log.e("TvLauncher", "Background file does not exist: $path")
            null
          }
        } else {
          val uri = uriStr.toUri()
          val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
          resolverContext.contentResolver.openInputStream(uri)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, options)
          }
          if (options.outWidth <= 0 || options.outHeight <= 0) {
            null
          } else {
            options.inSampleSize = calculateInSampleSize(options, 1280, 720)
            options.inJustDecodeBounds = false
            resolverContext.contentResolver.openInputStream(uri)?.use { inputStream ->
              BitmapFactory.decodeStream(inputStream, null, options)
            }
          }
        }
        _customBgBitmap.value = bitmap
      } catch (oom: OutOfMemoryError) {
        Log.e("TvLauncher", "OOM loading custom background bitmap", oom)
        _customBgBitmap.value = null
      } catch (e: Exception) {
        Log.e("TvLauncher", "Error loading custom background bitmap", e)
        _customBgBitmap.value = null
      }
    }
  }

  private fun calculateInSampleSize(
    options: BitmapFactory.Options,
    reqWidth: Int,
    reqHeight: Int
  ): Int {
    val height = options.outHeight
    val width = options.outWidth
    var inSampleSize = 1

    if (height > reqHeight || width > reqWidth) {
      val halfHeight = height / 2
      val halfWidth = width / 2
      while (halfHeight / inSampleSize >= reqHeight || halfWidth / inSampleSize >= reqWidth) {
        inSampleSize *= 2
      }
    }
    return inSampleSize
  }

  fun copyImageToLocal(context: Context, uri: Uri, onComplete: (String?) -> Unit) {
    val resolverContext = context.applicationContext
    viewModelScope.launch(Dispatchers.IO) {
      val localPath = try {
        val inputStream = if (uri.scheme == "file") {
          val path = uri.path
          if (path != null) FileInputStream(File(path)) else null
        } else {
          resolverContext.contentResolver.openInputStream(uri)
        }
        if (inputStream != null) {
          val outFile = File(resolverContext.filesDir, "custom_background_${System.currentTimeMillis()}.jpg")
          inputStream.use { input ->
            FileOutputStream(outFile).use { output ->
              input.copyTo(output)
            }
          }
          // Clean up older custom_background*.jpg files after successful write
          resolverContext.filesDir.listFiles()?.forEach { existing ->
            if (existing.isFile &&
              existing.name.startsWith("custom_background") &&
              existing.name.endsWith(".jpg") &&
              existing.absolutePath != outFile.absolutePath
            ) {
              runCatching { existing.delete() }
            }
          }
          _customBgVersion.update { it + 1L }
          outFile.absolutePath
        } else {
          null
        }
      } catch (e: Exception) {
        Log.e("TvLauncher", "Error copying image to local storage", e)
        null
      }

      withContext(Dispatchers.Main) {
        onComplete(localPath)
      }
    }
  }

  fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return try {
      val componentName = ComponentName(context, "com.example.tvlauncher.services.LauncherAccessibilityService")
      val expectedShortId = componentName.flattenToShortString()
      val expectedLongId = componentName.flattenToString()
      val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
      ) ?: return false
      enabledServices.split(":").any { service ->
        service.equals(expectedShortId, ignoreCase = true) ||
          service.equals(expectedLongId, ignoreCase = true) ||
          (service.contains(context.packageName) && service.contains("LauncherAccessibilityService"))
      }
    } catch (_: Exception) {
      false
    }
  }

  fun checkDefaultLauncher() {
    val isSystemDefault = isDefaultLauncher(appContext)
    val isAccessibilityEnabled = isAccessibilityServiceEnabled(appContext)
    _isDefaultLauncherState.value = isSystemDefault || isAccessibilityEnabled
    _isMediaViewerInstalled.value = UpdateChecker.isPackageInstalled(appContext, UpdateChecker.MEDIA_VIEWER_PACKAGE)
  }

  private val baseAppsFlow = combine(
    _allApps,
    _customOrder,
    _sortType,
    _hiddenApps,
    _searchQuery
  ) { apps, order, sort, hidden, query ->
    AppFilterInput(apps, order, sort, hidden, query)
  }

  private val statusFlagsFlow = combine(
    _isBrowserRemoved,
    _isFileManagerRemoved,
    _isScreensaverRemoved,
    _hasLoadedApps,
    _loadError
  ) { browserRemoved, filesRemoved, screensaverRemoved, hasLoaded, loadError ->
    AppStatusFlags(browserRemoved, filesRemoved, screensaverRemoved, hasLoaded, loadError)
  }

  private val folderPackagesFlow = combine(
    _customFolders,
    _selectedFolderId
  ) { folders, selectedId ->
    if (selectedId == null) null
    else folders.firstOrNull { it.id == selectedId }?.packageNames?.toSet()
  }

  val uiState: StateFlow<MainScreenUiState> = combine(
    baseAppsFlow,
    statusFlagsFlow,
    folderPackagesFlow
  ) { input, flags, folderPackages ->
    val error = flags.loadError
    if (error != null) {
      MainScreenUiState.Error(error)
    } else if (!flags.hasLoaded) {
      MainScreenUiState.Loading
    } else {
      val visibleApps = computeVisibleOrderedApps(
        apps = input.apps,
        order = input.order,
        sort = input.sort,
        hidden = input.hidden,
        browserRemoved = flags.browserRemoved,
        filesRemoved = flags.filesRemoved,
        screensaverRemoved = flags.screensaverRemoved,
        query = "",
        folderPackages = folderPackages
      )
      Success(visibleApps)
    }
  }.catch { emit(MainScreenUiState.Error(it)) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainScreenUiState.Loading)

  fun removeInternalBrowser(ctx: Context) {
    val safeCtx = ctx.applicationContext
    // Do NOT invoke WebView CookieManager/WebStorage from the main process (TvBrowserActivity runs in :browser).
    // Clear browser preferences, download cache, and browser WebView directory safely on disk instead.
    safeCtx.getSharedPreferences("dizdar_browser_prefs", Context.MODE_PRIVATE).edit {
      clear()
      putBoolean("browser_removed", true)
    }
    viewModelScope.launch(Dispatchers.IO) {
      runCatching { File(safeCtx.cacheDir, "browser_downloads").deleteRecursively() }
      runCatching { File(safeCtx.dataDir, "app_webview_browser").deleteRecursively() }
    }
    try {
      val component = ComponentName(safeCtx, TvBrowserActivity::class.java)
      safeCtx.packageManager.setComponentEnabledSetting(
        component,
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP
      )
    } catch (_: Exception) {}

    _isBrowserRemoved.value = true
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Browser removed and all browser data cleared." else "Dizdar Browser kaldırıldı ve tüm tarayıcı verileri silindi.",
      Toast.LENGTH_LONG
    ).show()
  }

  fun removeInternalFileManager(ctx: Context) {
    FileManagerPrefs.remove(ctx.applicationContext)
    _isFileManagerRemoved.value = true
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Dosya removed." else "Dizdar Dosya kaldırıldı.",
      Toast.LENGTH_SHORT
    ).show()
  }

  fun restoreInternalFileManager(ctx: Context) {
    val safeCtx = ctx.applicationContext
    FileManagerPrefs.restore(safeCtx)
    _isFileManagerRemoved.value = false
    val hasStandaloneFiles = _allApps.value.any { it.packageName == "com.eroldizdar.dizdardosya" }
    if (!hasStandaloneFiles && _allApps.value.none { it.packageName == FileManagerPrefs.VIRTUAL_PACKAGE }) {
      val icon = ContextCompat.getDrawable(safeCtx, R.drawable.ic_dizdar_files)
      val banner = ContextCompat.getDrawable(safeCtx, R.drawable.banner_dizdar_files)
      if (icon != null) {
        _allApps.value = _allApps.value + AppInfo(
          label = "Dizdar Dosya",
          packageName = FileManagerPrefs.VIRTUAL_PACKAGE,
          activityName = "com.example.tvlauncher.files.TvFileManagerActivity",
          icon = icon,
          banner = banner,
          cardBackgroundColor = 0xFF071A1C.toInt()
        )
      }
    }
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Dosya restored." else "Dizdar Dosya geri yüklendi.",
      Toast.LENGTH_SHORT
    ).show()
  }

  fun removeInternalScreensaver(ctx: Context) {
    ScreensaverPrefs.remove(ctx.applicationContext)
    _isScreensaverRemoved.value = true
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Screensaver removed." else "Dizdar Ekran Koruyucu kaldırıldı.",
      Toast.LENGTH_SHORT
    ).show()
  }

  fun restoreInternalScreensaver(ctx: Context) {
    val safeCtx = ctx.applicationContext
    ScreensaverPrefs.restore(safeCtx)
    _isScreensaverRemoved.value = false
    if (_allApps.value.none { it.packageName == ScreensaverPrefs.VIRTUAL_PACKAGE }) {
      val icon = ContextCompat.getDrawable(safeCtx, R.drawable.ic_dizdar_screensaver)
      val banner = ContextCompat.getDrawable(safeCtx, R.drawable.banner_dizdar_screensaver)
      if (icon != null) {
        _allApps.value = _allApps.value + AppInfo(
          label = "Dizdar Ekran Koruyucu",
          packageName = ScreensaverPrefs.VIRTUAL_PACKAGE,
          activityName = "com.example.tvlauncher.screensaver.DizdarScreensaverActivity",
          icon = icon,
          banner = banner,
          cardBackgroundColor = 0xFF0A1730.toInt()
        )
      }
    }
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Screensaver restored." else "Dizdar Ekran Koruyucu geri yüklendi.",
      Toast.LENGTH_SHORT
    ).show()
  }

  fun openScreensaverApp(ctx: Context) {
    val isEn = _appLanguage.value == "en"
    try {
      val intent = Intent(ctx, DizdarScreensaverActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      ctx.startActivity(intent)
    } catch (e: Exception) {
      Toast.makeText(
        ctx,
        if (isEn) "Could not launch screensaver app: ${e.localizedMessage}" else "Ekran koruyucu uygulaması başlatılamadı: ${e.localizedMessage}",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  fun openOrInstallMediaViewer(ctx: Context) {
    val isEn = _appLanguage.value == "en"
    val pm = appContext.packageManager
    val launchIntent = pm.getLeanbackLaunchIntentForPackage(UpdateChecker.MEDIA_VIEWER_PACKAGE)
      ?: pm.getLaunchIntentForPackage(UpdateChecker.MEDIA_VIEWER_PACKAGE)
    if (launchIntent != null) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      try {
        ctx.startActivity(launchIntent)
      } catch (_: Exception) {
        Toast.makeText(
          ctx,
          if (isEn) "Could not open Media Viewer." else "Media Viewer açılamadı.",
          Toast.LENGTH_SHORT
        ).show()
      }
      return
    }

    if (_isDownloadingMediaViewer.value) return
    viewModelScope.launch {
      _isDownloadingMediaViewer.value = true
      try {
        _mediaViewerStatus.value = if (isEn) "Fetching latest Media Viewer..." else "Media Viewer son sürüm alınıyor..."
        val releaseRes = UpdateChecker.fetchLatestReleaseApk(UpdateChecker.MEDIA_VIEWER_REPO, isEn)
        releaseRes.fold(
          onSuccess = { (tag, apkUrl) ->
            _mediaViewerStatus.value = if (isEn) "Downloading Media Viewer ($tag)..." else "Media Viewer indiriliyor ($tag)..."
            val installRes = UpdateChecker.downloadAndInstallApk(appContext, apkUrl, "MediaViewer-update.apk")
            installRes.fold(
              onSuccess = {
                _mediaViewerStatus.value = if (isEn) "Opening installer..." else "Kurulum ekranı açılıyor..."
              },
              onFailure = { err ->
                _mediaViewerStatus.value = if (isEn) "Download error: ${err.localizedMessage}" else "İndirme hatası: ${err.localizedMessage}"
              }
            )
          },
          onFailure = { err ->
            _mediaViewerStatus.value = err.localizedMessage
          }
        )
      } finally {
        _isDownloadingMediaViewer.value = false
      }
    }
  }

  fun restoreInternalBrowser(ctx: Context) {
    val safeCtx = ctx.applicationContext
    BrowserPrefs.restoreBrowser(safeCtx)
    _isBrowserRemoved.value = false
    val hasStandaloneBrowser = _allApps.value.any { it.packageName == "com.eroldizdar.dizdartvbrowser" }
    if (!hasStandaloneBrowser && _allApps.value.none { it.packageName == BrowserPrefs.VIRTUAL_PACKAGE }) {
      val icon = ContextCompat.getDrawable(safeCtx, R.drawable.ic_dizdar_browser)
      val banner = ContextCompat.getDrawable(safeCtx, R.drawable.banner_dizdar_browser)
      if (icon != null) {
        _allApps.value = _allApps.value + AppInfo(
          label = "Dizdar Browser",
          packageName = BrowserPrefs.VIRTUAL_PACKAGE,
          activityName = "com.example.tvlauncher.browser.TvBrowserActivity",
          icon = icon,
          banner = banner,
          cardBackgroundColor = 0xFF0B223D.toInt()
        )
      }
    }
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Browser restored." else "Dizdar Browser geri yüklendi.",
      Toast.LENGTH_SHORT
    ).show()
  }

  fun setScreensaverTimeout(minutes: Int) {
    _screensaverTimeoutMin.value = minutes
    sharedPrefs.edit { putInt("screensaver_timeout_min", minutes) }
  }

  fun setScreensaverFolder(folderRef: String?) {
    _screensaverFolder.value = folderRef
    sharedPrefs.edit {
      if (folderRef.isNullOrBlank()) {
        remove("screensaver_folder")
      } else {
        putString("screensaver_folder", folderRef)
      }
    }
  }

  fun setAppLanguage(lang: String) {
    val normalized = if (lang == "en") "en" else "tr"
    _appLanguage.value = normalized
    sharedPrefs.edit { putString("app_language", normalized) }
  }

  fun checkForUpdatesSilently(ctx: Context) {
    if (silentUpdateChecked || _isCheckingUpdate.value) return
    silentUpdateChecked = true
    val isEn = _appLanguage.value == "en"
    viewModelScope.launch {
      val result = UpdateChecker.checkLatestRelease(appContext, isEn)
      result.onSuccess { release ->
        if (release.isUpdateAvailable) {
          _availableRelease.value = release
        }
      }
    }
  }

  fun loadGithubApkApps(forceRefresh: Boolean = false) {
    if (_isLoadingGithubApps.value) return
    if (!forceRefresh && _githubApps.value.isNotEmpty()) return
    val isEn = _appLanguage.value == "en"
    viewModelScope.launch {
      _isLoadingGithubApps.value = true
      _githubAppsStatus.value = if (isEn) "Fetching APK apps from GitHub..." else "GitHub'daki APK uygulamaları taranıyor..."
      val result = UpdateChecker.fetchDeveloperApkApps("edizdar", isEn, forceRefresh)
      _isLoadingGithubApps.value = false
      result.fold(
        onSuccess = { list ->
          _githubApps.value = list
          _githubAppsStatus.value = if (list.isEmpty()) {
            if (isEn) "No APK releases found." else "İndirilebilir APK sürümü bulunamadı."
          } else null
        },
        onFailure = { err ->
          _githubAppsStatus.value = err.localizedMessage
        }
      )
    }
  }

  fun installGithubApkApp(ctx: Context, app: GitHubApkApp) {
    if (_downloadingGithubRepo.value != null) return
    val isEn = _appLanguage.value == "en"
    viewModelScope.launch {
      _downloadingGithubRepo.value = app.repoName
      _githubAppsStatus.value = if (isEn) "Downloading ${app.displayName} (${app.versionTag})..." else "${app.displayName} (${app.versionTag}) indiriliyor..."
      val res = UpdateChecker.downloadAndInstallApk(appContext, app.apkUrl, app.apkName)
      _downloadingGithubRepo.value = null
      res.fold(
        onSuccess = {
          _githubAppsStatus.value = if (isEn) "Opening installer for ${app.displayName}..." else "${app.displayName} için kurulum açılıyor..."
        },
        onFailure = { err ->
          _githubAppsStatus.value = if (isEn) "Download failed: ${err.localizedMessage}" else "İndirme hatası: ${err.localizedMessage}"
        }
      )
    }
  }

  fun checkForUpdates(ctx: Context) {
    if (_isCheckingUpdate.value) return
    val isEn = _appLanguage.value == "en"
    viewModelScope.launch {
      _isCheckingUpdate.value = true
      _updateStatusMessage.value = if (isEn) "Checking for updates..." else "Güncellemeler kontrol ediliyor..."
      val result = UpdateChecker.checkLatestRelease(appContext, isEn)
      _isCheckingUpdate.value = false
      result.fold(
        onSuccess = { release ->
          _availableRelease.value = release
          _updateStatusMessage.value = if (release.isUpdateAvailable) {
            if (isEn) "New version available: v${release.versionName}" else "Yeni sürüm mevcut: v${release.versionName}"
          } else {
            val cur = UpdateChecker.getCurrentVersionName(appContext)
            if (isEn) "You are up to date (v$cur)" else "En güncel sürümü kullanıyorsunuz (v$cur)"
          }
        },
        onFailure = { err ->
          _updateStatusMessage.value = err.localizedMessage
        }
      )
    }
  }

  fun downloadAndInstallUpdate(ctx: Context) {
    if (_isDownloadingUpdate.value) return
    val isEn = _appLanguage.value == "en"
    val apkUrl = _availableRelease.value?.apkDownloadUrl
    if (apkUrl.isNullOrBlank()) {
      Toast.makeText(ctx, if (isEn) "No downloadable APK found." else "İndirilebilir APK bulunamadı.", Toast.LENGTH_SHORT).show()
      return
    }
    viewModelScope.launch {
      _isDownloadingUpdate.value = true
      try {
        _updateStatusMessage.value = if (isEn) "Downloading update..." else "Güncelleme indiriliyor..."
        val result = UpdateChecker.downloadAndInstallApk(appContext, apkUrl)
        result.fold(
          onSuccess = {
            _updateStatusMessage.value = if (isEn) "Opening installer..." else "Kurulum ekranı açılıyor..."
          },
          onFailure = { err ->
            _updateStatusMessage.value = if (isEn) "Download failed: ${err.localizedMessage}" else "İndirme hatası: ${err.localizedMessage}"
          }
        )
      } finally {
        _isDownloadingUpdate.value = false
      }
    }
  }

  fun setGridColumns(columns: Int) {
    _gridColumns.value = columns
    sharedPrefs.edit { putInt("grid_columns", columns) }
  }

  fun setSortType(type: String) {
    _sortType.value = type
    sharedPrefs.edit { putString("sort_type", type) }
  }

  fun setBackgroundType(type: String) {
    _backgroundType.value = type
    sharedPrefs.edit { putString("background_type", type) }
    if (type != "custom_image") {
      loadCustomBgJob?.cancel()
      _customBgBitmap.value = null
    }
  }

  fun setPresetTheme(theme: String) {
    _presetTheme.value = theme
    sharedPrefs.edit { putString("preset_theme", theme) }
  }

  fun setCustomImageUri(uri: String?) {
    _customImageUri.value = uri
    _customBgVersion.update { it + 1L }
    sharedPrefs.edit {
      if (uri != null) {
        putString("custom_image_uri", uri)
      } else {
        remove("custom_image_uri")
      }
    }
    if (uri == null) {
      loadCustomBgJob?.cancel()
      _customBgBitmap.value = null
    }
  }

  fun setIconSizeSetting(size: String) {
    _iconSizeSetting.value = size
    sharedPrefs.edit { putString("app_icon_size", size) }
  }

  fun exportSettingsBackup(context: Context): Result<String> {
    return try {
      val backup = LauncherSettingsBackup(
        favorites = _favorites.value,
        hiddenApps = _hiddenApps.value,
        customOrder = _customOrder.value,
        gridColumns = _gridColumns.value,
        sortType = _sortType.value,
        backgroundType = _backgroundType.value,
        presetTheme = _presetTheme.value,
        customBgStart = _customBgStart.value,
        customBgEnd = _customBgEnd.value,
        iconSizeSetting = _iconSizeSetting.value,
        screensaverTimeoutMin = _screensaverTimeoutMin.value,
        screensaverFolder = _screensaverFolder.value,
        appLanguage = _appLanguage.value,
        customFolders = _customFolders.value
      )
      val json = serializeBackupJson(backup)
      val targetFile = resolveBackupFile(context.applicationContext, forWrite = true)
      targetFile.parentFile?.mkdirs()
      targetFile.writeText(json, Charsets.UTF_8)
      Result.success(targetFile.absolutePath)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun importSettingsBackup(context: Context): Result<String> {
    return try {
      val sourceFile = resolveBackupFile(context.applicationContext, forWrite = false)
      if (!sourceFile.exists() || !sourceFile.isFile) {
        val isEn = _appLanguage.value == "en"
        return Result.failure(
          IllegalStateException(
            if (isEn) "No backup file found." else "Yedek dosyası bulunamadı."
          )
        )
      }
      val json = sourceFile.readText(Charsets.UTF_8)
      val restored = parseBackupJson(json)

      _favorites.value = restored.favorites
      _hiddenApps.value = restored.hiddenApps
      _customOrder.value = restored.customOrder
      _gridColumns.value = restored.gridColumns.coerceIn(4, 12)
      _sortType.value = if (restored.sortType == "alphabetical") "alphabetical" else "custom"
      _backgroundType.value = when (restored.backgroundType) {
        "preset", "custom_color", "custom_image" -> restored.backgroundType
        else -> "preset"
      }
      _presetTheme.value = restored.presetTheme.ifBlank { "obsidian" }
      _customBgStart.value = restored.customBgStart.ifBlank { "#0A0E17" }
      _customBgEnd.value = restored.customBgEnd.ifBlank { "#05070A" }
      _iconSizeSetting.value = when (restored.iconSizeSetting) {
        "small", "standard", "large", "extra_large" -> restored.iconSizeSetting
        else -> "standard"
      }
      _screensaverTimeoutMin.value = restored.screensaverTimeoutMin.coerceAtLeast(0)
      _screensaverFolder.value = restored.screensaverFolder?.takeIf { it.isNotBlank() }
      _appLanguage.value = if (restored.appLanguage == "en") "en" else "tr"
      _customFolders.value = restored.customFolders
      if (_selectedFolderId.value != null && restored.customFolders.none { it.id == _selectedFolderId.value }) {
        _selectedFolderId.value = null
      }

      sharedPrefs.edit {
        putStringSet("favorites", _favorites.value)
        putStringSet("hidden_apps", _hiddenApps.value)
        putString("custom_order", _customOrder.value.joinToString(","))
        putInt("grid_columns", _gridColumns.value)
        putString("sort_type", _sortType.value)
        putString("background_type", _backgroundType.value)
        putString("preset_theme", _presetTheme.value)
        putString("custom_bg_start", _customBgStart.value)
        putString("custom_bg_end", _customBgEnd.value)
        putString("app_icon_size", _iconSizeSetting.value)
        putInt("screensaver_timeout_min", _screensaverTimeoutMin.value)
        val folder = _screensaverFolder.value
        if (folder.isNullOrBlank()) remove("screensaver_folder") else putString("screensaver_folder", folder)
        putString("app_language", _appLanguage.value)
        putString("custom_folders_json", serializeFoldersJson(_customFolders.value))
      }

      if (_backgroundType.value != "custom_image") {
        loadCustomBgJob?.cancel()
        _customBgBitmap.value = null
      }

      Result.success(sourceFile.absolutePath)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun resolveBackupFile(ctx: Context, forWrite: Boolean): File {
    val fileName = "dizdar_launcher_backup.json"
    val downloadsDir = runCatching {
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    }.getOrNull()
    val appExternalDir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
    val internalDir = ctx.filesDir

    val candidates = listOfNotNull(downloadsDir, appExternalDir, internalDir)
    if (!forWrite) {
      for (dir in candidates) {
        val f = File(dir, fileName)
        if (f.exists() && f.canRead()) return f
      }
      return File(appExternalDir ?: internalDir, fileName)
    }

    if (downloadsDir != null && downloadsDir.exists() && downloadsDir.canWrite()) {
      return File(downloadsDir, fileName)
    }
    val fallbackDir = appExternalDir ?: internalDir
    return File(fallbackDir, fileName)
  }

  fun clearRamAndCache(context: Context) {
    val isEn = _appLanguage.value == "en"
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val runtime = Runtime.getRuntime()
        val beforeMemory = runtime.totalMemory() - runtime.freeMemory()

        // Clear cache entries while preserving active APK update & browser download directories
        try {
          appContext.cacheDir.listFiles()?.forEach { child ->
            if (child.name != UpdateChecker.APK_UPDATES_DIR && child.name != "browser_downloads") {
              child.deleteRecursively()
            }
          }
        } catch (_: Exception) {
          // Ignore cache deletion errors
        }

        // Kill background processes where permitted (restricted to own app on Android 14+)
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          try {
            val pm = appContext.packageManager
            val packages = pm.getInstalledPackages(0)
            for (pkg in packages) {
              if (pkg.packageName != appContext.packageName) {
                runCatching { am.killBackgroundProcesses(pkg.packageName) }
              }
            }
          } catch (_: Exception) {
            // Ignore package query/kill errors
          }
        }

        System.gc()

        val afterMemory = runtime.totalMemory() - runtime.freeMemory()
        val freedKb = (beforeMemory - afterMemory) / 1024
        val freedMb = freedKb / 1024.0

        val msg = if (freedKb > 0) {
          if (isEn) {
            String.format(Locale.getDefault(), "Boost complete! %.2f MB RAM freed.", freedMb)
          } else {
            String.format(Locale.getDefault(), "Hızlandırma başarılı! %.2f MB RAM boşaltıldı.", freedMb)
          }
        } else {
          if (isEn) "System cache cleaned and optimized!" else "Sistem hızlandırıldı ve önbellek temizlendi!"
        }
        withContext(Dispatchers.Main) {
          Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
        }
      } catch (e: Exception) {
        withContext(Dispatchers.Main) {
          val errPrefix = if (isEn) "Optimization error" else "Hızlandırma hatası"
          Toast.makeText(appContext, "$errPrefix: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  fun restartLauncher(context: Context) {
    try {
      val pm = appContext.packageManager
      val intent = pm.getLaunchIntentForPackage(appContext.packageName)
      if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        appContext.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
      }
    } catch (e: Exception) {
      val isEn = _appLanguage.value == "en"
      Toast.makeText(
        context,
        if (isEn) "Could not restart: ${e.localizedMessage}" else "Yeniden başlatılamadı: ${e.localizedMessage}",
        Toast.LENGTH_LONG
      ).show()
    }
  }

  fun launchScreenMirroring(context: Context): Boolean {
    val intentsToTry = listOf(
      Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
      Intent("android.settings.CAST_SETTINGS"),
      Intent(Settings.ACTION_WIRELESS_SETTINGS)
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
      } catch (_: Exception) {
        // Try next
      }
    }

    val castingPackages = listOf(
      "com.apowersoft.letsview.tv",
      "com.apowersoft.letsview",
      "com.ionitech.airscreen",
      "com.xiaomi.mitv.smartshare",
      "com.google.android.apps.tv.chromecast.receiver",
      "com.lango.tcast",
      "com.suntec.tcast",
      "com.hpplay.happycast",
      "com.mediatek.miracast",
      "com.mediatek.wfd",
      "com.mstar.miracast",
      "com.realtek.wfd"
    )

    val pm = appContext.packageManager
    for (pkg in castingPackages) {
      try {
        val launchIntent = pm.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
          launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(launchIntent)
          return true
        }
      } catch (_: Exception) {
        // Try next
      }
    }

    return false
  }

  fun toggleFavorite(packageName: String) {
    val current = _favorites.value.toMutableSet()
    if (current.contains(packageName)) {
      current.remove(packageName)
    } else {
      current.add(packageName)
    }
    _favorites.value = current
    sharedPrefs.edit { putStringSet("favorites", current) }
  }

  fun moveApp(packageName: String, step: Int) {
    val visibleOrdered = computeVisibleOrderedApps(
      apps = _allApps.value,
      order = _customOrder.value,
      sort = "custom",
      hidden = _hiddenApps.value,
      browserRemoved = _isBrowserRemoved.value,
      filesRemoved = _isFileManagerRemoved.value,
      screensaverRemoved = _isScreensaverRemoved.value,
      query = ""
    ).map { it.packageName }

    val updatedOrder = computeMovedOrder(
      visiblePackages = visibleOrdered,
      currentOrder = _customOrder.value,
      packageName = packageName,
      step = step
    )
    if (updatedOrder != _customOrder.value) {
      _customOrder.value = updatedOrder
      sharedPrefs.edit { putString("custom_order", updatedOrder.joinToString(",")) }
    }
  }

  fun toggleAppVisibility(packageName: String) {
    val current = _hiddenApps.value.toMutableSet()
    if (current.contains(packageName)) {
      current.remove(packageName)
    } else {
      current.add(packageName)
    }
    _hiddenApps.value = current
    sharedPrefs.edit { putStringSet("hidden_apps", current) }
  }

  fun setCustomBgColors(startHex: String, endHex: String) {
    _customBgStart.value = startHex
    _customBgEnd.value = endHex
    sharedPrefs.edit {
      putString("custom_bg_start", startHex)
      putString("custom_bg_end", endHex)
    }
  }

  fun openAppInfo(context: Context, packageName: String) {
    val targetPkg = if (
      packageName == BrowserPrefs.VIRTUAL_PACKAGE ||
      packageName == FileManagerPrefs.VIRTUAL_PACKAGE ||
      packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE
    ) {
      appContext.packageName
    } else {
      packageName
    }
    try {
      val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = "package:$targetPkg".toUri()
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (_: Exception) {
      val isEn = _appLanguage.value == "en"
      Toast.makeText(
        context,
        if (isEn) "Could not open app info." else "Uygulama bilgisi açılamadı.",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  fun uninstallApp(context: Context, packageName: String) {
    if (packageName == BrowserPrefs.VIRTUAL_PACKAGE) {
      removeInternalBrowser(context)
      return
    }
    if (packageName == FileManagerPrefs.VIRTUAL_PACKAGE) {
      removeInternalFileManager(context)
      return
    }
    if (packageName == ScreensaverPrefs.VIRTUAL_PACKAGE) {
      removeInternalScreensaver(context)
      return
    }
    if (packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE) {
      toggleAppVisibility(packageName)
      val isEn = _appLanguage.value == "en"
      Toast.makeText(
        context,
        if (isEn) "Dizdar Store hidden. Restore anytime from Settings > Hide Apps." else "Dizdar Mağaza gizlendi. Ayarlar > Uygulamaları Gizle bölümünden geri getirebilirsiniz.",
        Toast.LENGTH_LONG
      ).show()
      return
    }
    try {
      val intent = Intent(Intent.ACTION_DELETE).apply {
        data = "package:$packageName".toUri()
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (_: Exception) {
      val isEn = _appLanguage.value == "en"
      Toast.makeText(
        context,
        if (isEn) "Could not open uninstall screen." else "Uygulama kaldırma ekranı açılamadı.",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  fun launchApp(context: Context, app: AppInfo) {
    val isEn = _appLanguage.value == "en"
    if (app.packageName == BrowserPrefs.VIRTUAL_PACKAGE) {
      try {
        val intent = Intent(context, TvBrowserActivity::class.java).apply {
          putExtra("is_english", isEn)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (e: Exception) {
        Toast.makeText(
          context,
          if (isEn) "Could not launch browser: ${e.localizedMessage}" else "Tarayıcı başlatılamadı: ${e.localizedMessage}",
          Toast.LENGTH_SHORT
        ).show()
      }
      return
    }
    if (app.packageName == FileManagerPrefs.VIRTUAL_PACKAGE) {
      try {
        val intent = Intent(context, TvFileManagerActivity::class.java).apply {
          putExtra("is_english", isEn)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (e: Exception) {
        Toast.makeText(
          context,
          if (isEn) "Could not launch file manager: ${e.localizedMessage}" else "Dosya yöneticisi başlatılamadı: ${e.localizedMessage}",
          Toast.LENGTH_SHORT
        ).show()
      }
      return
    }
    if (app.packageName == ScreensaverPrefs.VIRTUAL_PACKAGE) {
      openScreensaverApp(context)
      return
    }
    try {
      val pm = appContext.packageManager
      var intent = pm.getLeanbackLaunchIntentForPackage(app.packageName)
      if (intent == null) {
        intent = pm.getLaunchIntentForPackage(app.packageName)
      }

      if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        context.startActivity(intent)
      } else {
        Toast.makeText(
          context,
          if (isEn) "Could not launch app!" else "Uygulama başlatılamadı!",
          Toast.LENGTH_SHORT
        ).show()
      }
    } catch (e: Exception) {
      Toast.makeText(
        context,
        if (isEn) "Error: ${e.message}" else "Hata: ${e.message}",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  fun launchSettings(context: Context) {
    try {
      LauncherAccessibilityService.markSettingsClicked()
    } catch (_: Exception) {}

    val intentsToTry = listOf(
      Intent(Settings.ACTION_SETTINGS),
      Intent("android.settings.SETTINGS"),
      Intent().apply { setComponent(ComponentName("com.android.tv.settings", "com.android.tv.settings.MainActivity")) },
      Intent().apply { setComponent(ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings")) },
      Intent().apply { setComponent(ComponentName("com.google.android.tv.settings", "com.google.android.tv.settings.MainActivity")) },
      Intent().apply { setComponent(ComponentName("com.android.settings", "com.android.settings.Settings")) },
      Intent().apply { setComponent(ComponentName("com.android.settings", "com.android.settings.MainActivity")) },
      Intent().apply { setComponent(ComponentName("com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.MainActivity")) },
      Intent().apply { setComponent(ComponentName("com.tcl.settings", "com.tcl.settings.MainActivity")) }
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return
      } catch (_: Exception) {}
    }

    try {
      val pm = appContext.packageManager
      val resolveInfos = pm.queryIntentActivities(Intent(Settings.ACTION_SETTINGS), 0)
      for (info in resolveInfos) {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
          setComponent(ComponentName(info.activityInfo.packageName, info.activityInfo.name))
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
          context.startActivity(intent)
          return
        } catch (_: Exception) {}
      }
    } catch (_: Exception) {}

    try {
      val intent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
      val pm = appContext.packageManager
      val resolveInfos = pm.queryIntentActivities(intent, 0)
      for (info in resolveInfos) {
        val pkg = info.activityInfo.packageName.lowercase(Locale.ROOT)
        if (pkg.contains("settings") || pkg.contains("ayar") || pkg.contains("config")) {
          val launchIntent = pm.getLaunchIntentForPackage(info.activityInfo.packageName)
          if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            return
          }
        }
      }
    } catch (_: Exception) {}

    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      context,
      if (isEn) "Could not open device settings!" else "Cihaz ayarları açılamadı!",
      Toast.LENGTH_LONG
    ).show()
  }

  fun launchHomeSettings(context: Context) {
    // 1. Try to open standard HOME settings (RoleManager is handled via getRoleHomeIntent() + ActivityResultLauncher)
    try {
      val intent = Intent(Settings.ACTION_HOME_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      return
    } catch (_: Exception) {}

    // 2. Try to open default Android TV / Google TV launcher's App Details page
    val isEn = _appLanguage.value == "en"
    val packagesToTry = listOf(
      "com.google.android.tvlauncher",
      "com.google.android.apps.tv.launcherx",
      "com.google.android.tv"
    )
    for (pkg in packagesToTry) {
      try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = "package:$pkg".toUri()
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Toast.makeText(
          context,
          if (isEn) "Clear defaults under 'Open by default' to change the home launcher." else "Varsayılan Başlatıcıyı değiştirmek için lütfen 'Varsayılan Olarak Aç' seçeneğindeki varsayılanları temizleyin.",
          Toast.LENGTH_LONG
        ).show()
        return
      } catch (_: Exception) {}
    }

    // 3. General settings fallback
    try {
      val intent = Intent(Settings.ACTION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      Toast.makeText(
        context,
        if (isEn) "Go to Apps -> Default Apps -> Home App." else "Lütfen Uygulamalar -> Varsayılan Uygulamalar -> Ana Ekran (Home App) ayarını bulun.",
        Toast.LENGTH_LONG
      ).show()
    } catch (_: Exception) {
      Toast.makeText(
        context,
        if (isEn) "Could not open settings!" else "Ayarlar açılamadı!",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  fun launchAccessibilitySettings(context: Context, forDefault: Boolean = true) {
    val isEn = _appLanguage.value == "en"
    val intentsToTry = listOf(
      Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
      Intent("android.settings.ACCESSIBILITY_SETTINGS"),
      Intent(Settings.ACTION_SETTINGS),
      Intent().apply { setComponent(ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings")) }
    )

    var success = false
    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        success = true
        break
      } catch (_: Exception) {}
    }

    if (success) {
      val msg = when {
        forDefault && isEn -> "Enable Dizdar Launcher under Accessibility to set it as default."
        forDefault -> "Dizdar Launcher'ı varsayılan yapmak için lütfen Erişilebilirlik (Accessibility) menüsünden servisi bulup AÇIK konuma getirin."
        isEn -> "Turn OFF Dizdar Launcher under Accessibility to restore the stock home screen."
        else -> "Orijinal arayüze dönmek için lütfen listeden Dizdar Launcher servisini KAPALI konuma getirin."
      }
      Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    } else {
      Toast.makeText(
        context,
        if (isEn) "Could not open Settings! Please open Accessibility from TV Settings." else "Ayarlar ekranı açılamadı! Lütfen TV Ayarlarından Erişilebilirlik menüsüne gidin.",
        Toast.LENGTH_LONG
      ).show()
    }
  }

  fun restoreOriginalLauncher(context: Context) {
    val isAccessibilityEnabled = isAccessibilityServiceEnabled(context)
    if (isAccessibilityEnabled) {
      launchAccessibilitySettings(context, forDefault = false)
    } else {
      launchHomeSettings(context)
      val isEn = _appLanguage.value == "en"
      Toast.makeText(
        context,
        if (isEn) "Change the default Home app or clear defaults to return to the stock launcher." else "Orijinal arayüze dönmek için lütfen varsayılan ana ekran uygulamasını değiştirin veya varsayılanları temizleyin.",
        Toast.LENGTH_LONG
      ).show()
    }
  }

  fun hasAllFilesAccess(context: Context): Boolean {
    return when {
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
        Environment.isExternalStorageManager() ||
          ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_MEDIA_IMAGES) ==
          PackageManager.PERMISSION_GRANTED
      }
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
        Environment.isExternalStorageManager()
      }
      else -> {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
          PackageManager.PERMISSION_GRANTED
      }
    }
  }

  fun launchAllFilesAccessSettings(context: Context) {
    val isEn = _appLanguage.value == "en"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      try {
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
          data = "package:${context.packageName}".toUri()
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Toast.makeText(
          context,
          if (isEn) "Please enable All Files Access for Dizdar Launcher." else "Lütfen 'Dizdar Launcher' için dosya erişim iznini açın.",
          Toast.LENGTH_LONG
        ).show()
      } catch (_: Exception) {
        try {
          val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
          context.startActivity(intent)
        } catch (_: Exception) {
          Toast.makeText(
            context,
            if (isEn) "Could not open permission screen!" else "İzin ekranı açılamadı!",
            Toast.LENGTH_SHORT
          ).show()
        }
      }
    } else {
      try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = "package:${context.packageName}".toUri()
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (_: Exception) {
        Toast.makeText(
          context,
          if (isEn) "Could not open permission screen!" else "İzin ekranı açılamadı!",
          Toast.LENGTH_SHORT
        ).show()
      }
    }
  }

  fun openInputsDialog(context: Context) {
    loadTvInputs(context)
    _showInputsDialog.value = true
  }

  fun dismissInputsDialog() {
    _showInputsDialog.value = false
  }

  fun loadTvInputs(context: Context) {
    viewModelScope.launch(Dispatchers.IO) {
      val computed = try {
        val tvInputManager = appContext.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
        val resultList = mutableListOf<TvInputData>()

        if (tvInputManager != null) {
          val list = tvInputManager.tvInputList
            .filter { input ->
              val pkg = input.id.lowercase(Locale.ROOT)
              !pkg.contains("org.videolan.vlc") && !pkg.contains("vlc")
            }
            .map { input ->
              val state = try {
                tvInputManager.getInputState(input.id)
              } catch (_: Exception) {
                TvInputManager.INPUT_STATE_CONNECTED
              }
              val isConnected = state != TvInputManager.INPUT_STATE_DISCONNECTED

              var cleanLabel = input.loadLabel(appContext)?.toString() ?: ""
              if (cleanLabel.isBlank() || cleanLabel.contains("/") || cleanLabel.contains(".")) {
                val id = input.id.lowercase(Locale.ROOT)
                cleanLabel = when {
                  id.contains("hdmi1") -> "HDMI 1"
                  id.contains("hdmi2") -> "HDMI 2"
                  id.contains("hdmi3") -> "HDMI 3"
                  id.contains("hdmi4") -> "HDMI 4"
                  id.contains("hdmi") -> {
                    val num = id.lastOrNull { it.isDigit() }?.toString() ?: ""
                    "HDMI $num".trim()
                  }
                  id.contains("tuner") || id.contains("dtv") || id.contains("atv") -> "TV"
                  id.contains("composite") || id.contains("av") -> "AV"
                  id.contains("component") -> "Component"
                  else -> {
                    when (input.type) {
                      TvInputInfo.TYPE_HDMI -> "HDMI"
                      TvInputInfo.TYPE_TUNER -> "TV"
                      TvInputInfo.TYPE_COMPOSITE -> "AV"
                      TvInputInfo.TYPE_COMPONENT -> "Component"
                      else -> cleanLabel.ifBlank { "Giriş" }
                    }
                  }
                }
              }

              TvInputData(
                id = input.id,
                label = cleanLabel,
                isPassthrough = input.isPassthroughInput,
                type = input.type,
                isConnected = isConnected
              )
            }
          resultList.addAll(list)
        }

        // Only synthesize fallback HDMI/AV inputs on genuine Live TV devices
        val hasPassthrough = resultList.any { it.isPassthrough }
        if (!hasPassthrough && isLiveTvDevice) {
          resultList.add(TvInputData("virtual_hdmi1", "HDMI 1", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true))
          resultList.add(TvInputData("virtual_hdmi2", "HDMI 2", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true))
          resultList.add(TvInputData("virtual_hdmi3", "HDMI 3", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true))
          resultList.add(TvInputData("virtual_av", "AV", isPassthrough = true, type = TvInputInfo.TYPE_COMPOSITE, isConnected = true))
        }

        resultList.add(TvInputData("virtual_usb", "USB", isPassthrough = false, type = -1, isConnected = true))
        resultList.sortedWith(compareBy({ it.id == "virtual_usb" }, { it.label }))
      } catch (_: Exception) {
        if (isLiveTvDevice) {
          listOf(
            TvInputData("virtual_hdmi1", "HDMI 1", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true),
            TvInputData("virtual_hdmi2", "HDMI 2", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true),
            TvInputData("virtual_hdmi3", "HDMI 3", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true),
            TvInputData("virtual_av", "AV", isPassthrough = true, type = TvInputInfo.TYPE_COMPOSITE, isConnected = true),
            TvInputData("virtual_usb", "USB", isPassthrough = false, type = -1, isConnected = true)
          )
        } else {
          listOf(TvInputData("virtual_usb", "USB", isPassthrough = false, type = -1, isConnected = true))
        }
      }
      _tvInputs.value = computed
    }
  }

  fun selectTvInput(context: Context, input: TvInputData) {
    dismissInputsDialog()
    val isEn = _appLanguage.value == "en"

    if (input.id == "virtual_usb") {
      launchMediaManager(context)
      return
    }

    if (input.id.startsWith("virtual_hdmi") || input.id == "virtual_av") {
      Toast.makeText(
        context,
        if (isEn) "Opening system input menu..." else "Giriş kaynağını seçmek için sistem menüsü açılıyor...",
        Toast.LENGTH_LONG
      ).show()
      launchTvInputs(context)
      return
    }

    try {
      val intent = if (input.isPassthrough) {
        val uri = TvContract.buildChannelUriForPassthroughInput(input.id)
        Intent(Intent.ACTION_VIEW, uri)
      } else {
        val uri = runCatching { TvContract.buildChannelsUriForInput(input.id) }
          .getOrElse { "content://android.media.tv/channel".toUri() }
        Intent(Intent.ACTION_VIEW, uri)
      }
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    } catch (_: Exception) {
      launchTvInputs(context)
    }
  }

  fun launchTvInputs(context: Context) {
    val isEn = _appLanguage.value == "en"
    val intentsToTry = listOf(
      Intent("com.android.tv.action.VIEW_INPUTS"),
      Intent("android.intent.action.TV_INPUT"),
      Intent().apply { setComponent(ComponentName("com.sony.dtv.tvinputsource", "com.sony.dtv.tvinputsource.TvInputSourceActivity")) },
      Intent().apply { setComponent(ComponentName("com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.InputSourceActivity")) },
      Intent().apply { setComponent(ComponentName("com.xiaomi.mitv.tvinputs", "com.xiaomi.mitv.tvinputs.TvInputActivity")) }
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return
      } catch (_: Exception) {}
    }

    Toast.makeText(
      context,
      if (isEn) "Could not open input list! Use the Source/Input button on your remote." else "Giriş listesi açılamadı! Lütfen kumandanızdaki Source/Input tuşunu kullanın.",
      Toast.LENGTH_LONG
    ).show()
  }

  fun isDefaultLauncher(context: Context): Boolean {
    return try {
      val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
      }
      val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
      resolveInfo?.activityInfo?.packageName == context.packageName
    } catch (_: Exception) {
      false
    }
  }

  fun setUsbMounted(mounted: Boolean) {
    _showUsbDialog.value = mounted
  }

  fun dismissUsbDialog() {
    _showUsbDialog.value = false
  }

  fun launchMediaManager(context: Context) {
    dismissUsbDialog()
    val isEn = _appLanguage.value == "en"
    val pm = appContext.packageManager

    val commonPackages = listOf(
      UpdateChecker.MEDIA_VIEWER_PACKAGE,
      "org.videolan.vlc",
      "com.mxtech.videoplayer.ad",
      "com.mxtech.videoplayer.pro",
      "org.xbmc.kodi",
      "com.archos.mediacenter.video",
      "com.alphainventor.filemanager",
      "com.cxinventor.file.explorer",
      "com.lonelycatgames.Xplore",
      "com.android.providers.downloads.ui"
    )

    for (pkg in commonPackages) {
      val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg)
      if (intent != null) {
        try {
          intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(intent)
          return
        } catch (_: Exception) {
          // Try next package safely
        }
      }
    }

    // Try built-in Dizdar File Manager if available
    if (!_isFileManagerRemoved.value) {
      try {
        val intent = Intent(context, TvFileManagerActivity::class.java).apply {
          putExtra("is_english", isEn)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return
      } catch (_: Exception) {}
    }

    val state = uiState.value
    if (state is Success) {
      val keywords = listOf("dosya", "file", "media", "medya", "player", "video", "gallery", "explorer", "manager")
      val matchingApp = state.data.firstOrNull { app ->
        if (app.packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE) return@firstOrNull false
        val nameLower = app.label.lowercase(Locale.ROOT)
        val pkgLower = app.packageName.lowercase(Locale.ROOT)
        keywords.any { keyword -> nameLower.contains(keyword) || pkgLower.contains(keyword) }
      }

      if (matchingApp != null) {
        launchApp(context, matchingApp)
        return
      }
    }

    try {
      val intent = Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      Toast.makeText(
        context,
        if (isEn) "No media manager found, opening storage settings." else "Medya yöneticisi bulunamadı, depolama ayarları açılıyor.",
        Toast.LENGTH_LONG
      ).show()
    } catch (_: Exception) {
      Toast.makeText(
        context,
        if (isEn) "No media or file manager app found." else "Medya veya dosya yöneticisi uygulaması bulunamadı.",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  private data class AppFilterInput(
    val apps: List<AppInfo>,
    val order: List<String>,
    val sort: String,
    val hidden: Set<String>,
    val query: String
  )

  private data class AppStatusFlags(
    val browserRemoved: Boolean,
    val filesRemoved: Boolean,
    val screensaverRemoved: Boolean,
    val hasLoaded: Boolean,
    val loadError: Throwable?
  )

  companion object {
    private val BARE_DOMAIN_REGEX = Regex("""^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+(?:/.*)?$""")

    fun buildGoogleSearchUrl(rawQuery: String): String {
      val trimmed = rawQuery.trim()
      if (trimmed.isEmpty()) return ""
      if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
      ) {
        return trimmed
      }
      if (!trimmed.contains(" ") && BARE_DOMAIN_REGEX.matches(trimmed)) {
        return "https://$trimmed"
      }
      return "https://www.google.com/search?q=${URLEncoder.encode(trimmed, "UTF-8")}"
    }

    internal fun applyCreateFolder(
      folders: List<AppFolder>,
      id: String,
      name: String
    ): List<AppFolder> {
      val cleanName = name.trim()
      if (cleanName.isEmpty()) return folders
      return folders + AppFolder(id = id, name = cleanName, packageNames = emptyList())
    }

    internal fun applyRenameFolder(
      folders: List<AppFolder>,
      folderId: String,
      newName: String
    ): List<AppFolder> {
      val cleanName = newName.trim()
      if (cleanName.isEmpty()) return folders
      return folders.map { folder ->
        if (folder.id == folderId) folder.copy(name = cleanName) else folder
      }
    }

    internal fun applyDeleteFolder(
      folders: List<AppFolder>,
      folderId: String
    ): List<AppFolder> = folders.filterNot { it.id == folderId }

    internal fun applyToggleAppInFolder(
      folders: List<AppFolder>,
      folderId: String,
      packageName: String
    ): List<AppFolder> {
      if (packageName.isBlank()) return folders
      return folders.map { folder ->
        if (folder.id != folderId) {
          folder
        } else {
          val updatedPkgs = if (folder.packageNames.contains(packageName)) {
            folder.packageNames.filterNot { it == packageName }
          } else {
            folder.packageNames + packageName
          }
          folder.copy(packageNames = updatedPkgs)
        }
      }
    }

    internal fun computeVisibleOrderedApps(
      apps: List<AppInfo>,
      order: List<String>,
      sort: String,
      hidden: Set<String>,
      browserRemoved: Boolean,
      filesRemoved: Boolean,
      query: String,
      folderPackages: Set<String>? = null,
      screensaverRemoved: Boolean = false
    ): List<AppInfo> {
      val trimmedQuery = query.trim().lowercase(Locale.ROOT)
      val visibleApps = apps.filter { app ->
        !hidden.contains(app.packageName) &&
          !(browserRemoved && app.packageName == BrowserPrefs.VIRTUAL_PACKAGE) &&
          !(filesRemoved && app.packageName == FileManagerPrefs.VIRTUAL_PACKAGE) &&
          !(screensaverRemoved && app.packageName == ScreensaverPrefs.VIRTUAL_PACKAGE) &&
          (folderPackages == null || folderPackages.contains(app.packageName)) &&
          (trimmedQuery.isEmpty() ||
            app.label.lowercase(Locale.ROOT).contains(trimmedQuery) ||
            app.packageName.lowercase(Locale.ROOT).contains(trimmedQuery))
      }

      return if (sort == "alphabetical") {
        visibleApps.sortedWith { a, b ->
          a.label.lowercase(Locale.ROOT).compareTo(b.label.lowercase(Locale.ROOT))
        }
      } else {
        val orderMap = order.mapIndexed { index, pkg -> pkg to index }.toMap()
        visibleApps.sortedWith { a, b ->
          val indexA = orderMap[a.packageName] ?: Int.MAX_VALUE
          val indexB = orderMap[b.packageName] ?: Int.MAX_VALUE
          if (indexA != indexB) {
            indexA.compareTo(indexB)
          } else {
            a.label.lowercase(Locale.ROOT).compareTo(b.label.lowercase(Locale.ROOT))
          }
        }
      }
    }

    internal fun computeMovedOrder(
      visiblePackages: List<String>,
      currentOrder: List<String>,
      packageName: String,
      step: Int
    ): List<String> {
      val visibleIndex = visiblePackages.indexOf(packageName)
      if (visibleIndex == -1 || step == 0) return currentOrder

      val targetVisibleIndex = (visibleIndex + step).coerceIn(0, visiblePackages.lastIndex)
      if (targetVisibleIndex == visibleIndex) return currentOrder

      val reorderedVisible = visiblePackages.toMutableList()
      val moved = reorderedVisible.removeAt(visibleIndex)
      reorderedVisible.add(targetVisibleIndex, moved)

      // Preserve any hidden/unlisted packages in customOrder while applying the new visible sequence
      val hiddenOrExtra = currentOrder.filter { !visiblePackages.contains(it) }
      return reorderedVisible + hiddenOrExtra
    }

    private fun escapeJsonString(s: String): String = buildString(s.length + 2) {
      append('"')
      for (ch in s) {
        when (ch) {
          '"' -> append("\\\"")
          '\\' -> append("\\\\")
          '\n' -> append("\\n")
          '\r' -> append("\\r")
          '\t' -> append("\\t")
          else -> if (ch.code < 0x20) {
            append(String.format(Locale.ROOT, "\\u%04x", ch.code))
          } else {
            append(ch)
          }
        }
      }
      append('"')
    }

    private fun serializeStringArray(items: Collection<String>): String =
      items.joinToString(prefix = "[", postfix = "]") { escapeJsonString(it) }

    internal fun serializeFoldersJson(folders: List<AppFolder>): String {
      return folders.joinToString(prefix = "[", postfix = "]") { folder ->
        "{\"id\":${escapeJsonString(folder.id)},\"name\":${escapeJsonString(folder.name)},\"package_names\":${serializeStringArray(folder.packageNames)}}"
      }
    }

    internal fun parseFoldersJson(raw: String?): List<AppFolder> {
      if (raw.isNullOrBlank()) return emptyList()
      return try {
        val parsed = JsonMiniParser(raw.trim()).parseValue() as? List<*> ?: return emptyList()
        extractFoldersFromList(parsed)
      } catch (_: Exception) {
        emptyList()
      }
    }

    private fun extractFoldersFromList(rawList: List<*>): List<AppFolder> {
      return rawList.mapNotNull { entry ->
        val obj = entry as? Map<*, *> ?: return@mapNotNull null
        val id = (obj["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val name = (obj["name"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val pkgs = (obj["package_names"] as? List<*>)
          ?.mapNotNull { (it as? String)?.takeIf { pkg -> pkg.isNotBlank() } }
          ?.distinct()
          ?: emptyList()
        AppFolder(id = id, name = name, packageNames = pkgs)
      }
    }

    internal fun serializeBackupJson(backup: LauncherSettingsBackup): String {
      return buildString {
        append("{\n")
        append("  \"version\": 2,\n")
        append("  \"favorites\": ").append(serializeStringArray(backup.favorites.sorted())).append(",\n")
        append("  \"hidden_apps\": ").append(serializeStringArray(backup.hiddenApps.sorted())).append(",\n")
        append("  \"custom_order\": ").append(serializeStringArray(backup.customOrder)).append(",\n")
        append("  \"grid_columns\": ").append(backup.gridColumns).append(",\n")
        append("  \"sort_type\": ").append(escapeJsonString(backup.sortType)).append(",\n")
        append("  \"background_type\": ").append(escapeJsonString(backup.backgroundType)).append(",\n")
        append("  \"preset_theme\": ").append(escapeJsonString(backup.presetTheme)).append(",\n")
        append("  \"custom_bg_start\": ").append(escapeJsonString(backup.customBgStart)).append(",\n")
        append("  \"custom_bg_end\": ").append(escapeJsonString(backup.customBgEnd)).append(",\n")
        append("  \"app_icon_size\": ").append(escapeJsonString(backup.iconSizeSetting)).append(",\n")
        append("  \"screensaver_timeout_min\": ").append(backup.screensaverTimeoutMin).append(",\n")
        append("  \"screensaver_folder\": ").append(backup.screensaverFolder?.let { escapeJsonString(it) } ?: "null").append(",\n")
        append("  \"app_language\": ").append(escapeJsonString(backup.appLanguage)).append(",\n")
        append("  \"custom_folders\": ").append(serializeFoldersJson(backup.customFolders)).append("\n")
        append("}")
      }
    }

    internal fun parseBackupJson(json: String): LauncherSettingsBackup {
      val trimmed = json.trim()
      require(trimmed.startsWith("{") && trimmed.endsWith("}")) { "Invalid backup JSON format" }
      val entries = JsonMiniParser(trimmed).parseObject()

      fun strVal(key: String, default: String): String =
        (entries[key] as? String) ?: default

      fun nullableStrVal(key: String): String? =
        entries[key] as? String

      fun intVal(key: String, default: Int): Int =
        (entries[key] as? Number)?.toInt() ?: default

      fun listVal(key: String): List<String> =
        (entries[key] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

      val parsedFolders = (entries["custom_folders"] as? List<*>)
        ?.let { extractFoldersFromList(it) }
        ?: emptyList()

      return LauncherSettingsBackup(
        favorites = listVal("favorites").toSet(),
        hiddenApps = listVal("hidden_apps").toSet(),
        customOrder = listVal("custom_order"),
        gridColumns = intVal("grid_columns", 10),
        sortType = strVal("sort_type", "custom"),
        backgroundType = strVal("background_type", "preset"),
        presetTheme = strVal("preset_theme", "obsidian"),
        customBgStart = strVal("custom_bg_start", "#0A0E17"),
        customBgEnd = strVal("custom_bg_end", "#05070A"),
        iconSizeSetting = strVal("app_icon_size", "standard"),
        screensaverTimeoutMin = intVal("screensaver_timeout_min", 5),
        screensaverFolder = nullableStrVal("screensaver_folder"),
        appLanguage = strVal("app_language", "tr"),
        customFolders = parsedFolders
      )
    }

    private class JsonMiniParser(private val src: String) {
      private var pos = 0
      private val len = src.length

      private fun skipWs() {
        while (pos < len && src[pos].isWhitespace()) pos++
      }

      fun parseObject(): Map<String, Any?> {
        val result = mutableMapOf<String, Any?>()
        skipWs()
        require(pos < len && src[pos] == '{') { "Expected '{' at $pos" }
        pos++
        skipWs()
        if (pos < len && src[pos] == '}') {
          pos++
          return result
        }
        while (pos < len) {
          skipWs()
          val key = parseString()
          skipWs()
          require(pos < len && src[pos] == ':') { "Expected ':' after $key" }
          pos++
          result[key] = parseValue()
          skipWs()
          if (pos < len && src[pos] == ',') {
            pos++
          } else if (pos < len && src[pos] == '}') {
            pos++
            break
          } else {
            throw IllegalArgumentException("Expected ',' or '}' at $pos")
          }
        }
        return result
      }

      fun parseArray(): List<Any?> {
        val list = mutableListOf<Any?>()
        skipWs()
        require(pos < len && src[pos] == '[') { "Expected '[' at $pos" }
        pos++
        skipWs()
        if (pos < len && src[pos] == ']') {
          pos++
          return list
        }
        while (pos < len) {
          skipWs()
          list.add(parseValue())
          skipWs()
          if (pos < len && src[pos] == ',') {
            pos++
          } else if (pos < len && src[pos] == ']') {
            pos++
            break
          } else {
            throw IllegalArgumentException("Expected ',' or ']' at $pos")
          }
        }
        return list
      }

      fun parseString(): String {
        skipWs()
        require(pos < len && src[pos] == '"') { "Expected string at $pos" }
        pos++
        val sb = StringBuilder()
        while (pos < len) {
          val c = src[pos++]
          if (c == '"') return sb.toString()
          if (c == '\\') {
            require(pos < len) { "Unterminated escape" }
            when (val esc = src[pos++]) {
              '"' -> sb.append('"')
              '\\' -> sb.append('\\')
              '/' -> sb.append('/')
              'n' -> sb.append('\n')
              'r' -> sb.append('\r')
              't' -> sb.append('\t')
              'b' -> sb.append('\b')
              'f' -> sb.append('\u000C')
              'u' -> {
                require(pos + 4 <= len) { "Invalid unicode escape" }
                val hex = src.substring(pos, pos + 4)
                sb.append(hex.toInt(16).toChar())
                pos += 4
              }
              else -> sb.append(esc)
            }
          } else {
            sb.append(c)
          }
        }
        throw IllegalArgumentException("Unterminated JSON string")
      }

      fun parseValue(): Any? {
        skipWs()
        require(pos < len) { "Unexpected end of JSON" }
        return when (src[pos]) {
          '{' -> parseObject()
          '[' -> parseArray()
          '"' -> parseString()
          'n' -> {
            require(src.startsWith("null", pos)) { "Expected null at $pos" }
            pos += 4
            null
          }
          't' -> {
            require(src.startsWith("true", pos)) { "Expected true at $pos" }
            pos += 4
            true
          }
          'f' -> {
            require(src.startsWith("false", pos)) { "Expected false at $pos" }
            pos += 5
            false
          }
          else -> {
            val start = pos
            while (pos < len && (src[pos].isDigit() || src[pos] == '-' || src[pos] == '.')) pos++
            val token = src.substring(start, pos)
            token.toLongOrNull() ?: token.toDoubleOrNull()
              ?: throw IllegalArgumentException("Invalid number '$token'")
          }
        }
      }
    }
  }
}

sealed interface MainScreenUiState {
  object Loading : MainScreenUiState

  data class Error(val throwable: Throwable) : MainScreenUiState

  data class Success(val data: List<AppInfo>) : MainScreenUiState
}
