package com.example.tvlauncher.ui.main

import android.content.Context
import android.content.Intent
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.tvlauncher.browser.BrowserPrefs
import com.example.tvlauncher.browser.TvBrowserActivity
import com.example.tvlauncher.files.FileManagerPrefs
import com.example.tvlauncher.files.TvFileManagerActivity
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.DataRepository
import com.example.tvlauncher.data.GitHubApkApp
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.ui.main.MainScreenUiState.Success
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class TvInputData(
  val id: String,
  val label: String,
  val isPassthrough: Boolean,
  val type: Int,
  val isConnected: Boolean
)


class MainScreenViewModel(
  private val dataRepository: DataRepository,
  private val context: Context
) : ViewModel() {

  private val sharedPrefs = context.getSharedPreferences("dizdar_launcher_prefs", Context.MODE_PRIVATE)

  private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())

  private val _favorites = MutableStateFlow<Set<String>>(
    sharedPrefs.getStringSet("favorites", emptySet()) ?: emptySet()
  )
  val favorites: StateFlow<Set<String>> = _favorites

  private val _customOrder = MutableStateFlow<List<String>>(
    sharedPrefs.getString("custom_order", "")?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
  )

  private val _gridColumns = MutableStateFlow(sharedPrefs.getInt("grid_columns", 10))
  val gridColumns: StateFlow<Int> = _gridColumns

  private val _sortType = MutableStateFlow(sharedPrefs.getString("sort_type", "custom") ?: "custom")
  val sortType: StateFlow<String> = _sortType

  private val _backgroundType = MutableStateFlow(sharedPrefs.getString("background_type", "preset") ?: "preset")
  val backgroundType: StateFlow<String> = _backgroundType

  private val _presetTheme = MutableStateFlow(sharedPrefs.getString("preset_theme", "obsidian") ?: "obsidian")
  val presetTheme: StateFlow<String> = _presetTheme

  private val _customImageUri = MutableStateFlow(sharedPrefs.getString("custom_image_uri", null))
  val customImageUri: StateFlow<String?> = _customImageUri

  private val _customBgBitmap = MutableStateFlow<android.graphics.Bitmap?>(null)
  val customBgBitmap: StateFlow<android.graphics.Bitmap?> = _customBgBitmap

  fun loadCustomBackground(context: Context, uriStr: String?) {
    viewModelScope.launch(Dispatchers.IO) {
      if (uriStr == null) {
        _customBgBitmap.value = null
        return@launch
      }
      try {
        val bitmap = if (uriStr.startsWith("file:") || uriStr.startsWith("/")) {
          val path = if (uriStr.startsWith("file:")) {
            Uri.parse(uriStr).path ?: uriStr.substringAfter("file:")
          } else {
            uriStr
          }
          val file = java.io.File(path)
          if (file.exists()) {
            val options = android.graphics.BitmapFactory.Options().apply {
              inJustDecodeBounds = true
            }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
            options.inSampleSize = calculateInSampleSize(options, 1280, 720)
            options.inJustDecodeBounds = false
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, options)
          } else {
            android.util.Log.e("TvLauncher", "Background file does not exist: $path")
            null
          }
        } else {
          val uri = Uri.parse(uriStr)
          val options = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
          }
          context.contentResolver.openInputStream(uri)?.use { inputStream ->
            android.graphics.BitmapFactory.decodeStream(inputStream, null, options)
          }
          options.inSampleSize = calculateInSampleSize(options, 1280, 720)
          options.inJustDecodeBounds = false
          context.contentResolver.openInputStream(uri)?.use { inputStream ->
            android.graphics.BitmapFactory.decodeStream(inputStream, null, options)
          }
        }
        
        _customBgBitmap.value = bitmap
      } catch (e: Exception) {
        android.util.Log.e("TvLauncher", "Error loading custom background bitmap", e)
        _customBgBitmap.value = null
      }
    }
  }

  private fun calculateInSampleSize(
    options: android.graphics.BitmapFactory.Options,
    reqWidth: Int,
    reqHeight: Int
  ): Int {
    val height = options.outHeight
    val width = options.outWidth
    var inSampleSize = 1

    if (height > reqHeight || width > reqWidth) {
      val halfHeight = height / 2
      val halfWidth = width / 2
      while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
        inSampleSize *= 2
      }
    }
    return inSampleSize
  }

  fun copyImageToLocal(context: Context, uri: Uri, onComplete: (String?) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      val localPath = try {
        val inputStream = if (uri.scheme == "file") {
          val path = uri.path
          if (path != null) {
            java.io.FileInputStream(java.io.File(path))
          } else {
            null
          }
        } else {
          context.contentResolver.openInputStream(uri)
        }
        if (inputStream != null) {
          val outFile = java.io.File(context.filesDir, "custom_background.jpg")
          val outputStream = java.io.FileOutputStream(outFile)
          inputStream.use { input ->
            outputStream.use { output ->
              input.copyTo(output)
            }
          }
          outFile.absolutePath
        } else {
          null
        }
      } catch (e: Exception) {
        android.util.Log.e("TvLauncher", "Error copying image to local storage", e)
        null
      }
      
      withContext(Dispatchers.Main) {
        onComplete(localPath)
      }
    }
  }

  private val _hiddenApps = MutableStateFlow<Set<String>>(
    sharedPrefs.getStringSet("hidden_apps", emptySet()) ?: emptySet()
  )
  val hiddenApps: StateFlow<Set<String>> = _hiddenApps

  private val _customBgStart = MutableStateFlow(sharedPrefs.getString("custom_bg_start", "#0A0E17") ?: "#0A0E17")
  val customBgStart: StateFlow<String> = _customBgStart

  private val _customBgEnd = MutableStateFlow(sharedPrefs.getString("custom_bg_end", "#05070A") ?: "#05070A")
  val customBgEnd: StateFlow<String> = _customBgEnd

  private val _iconSizeSetting = MutableStateFlow(sharedPrefs.getString("app_icon_size", "standard") ?: "standard")
  val iconSizeSetting: StateFlow<String> = _iconSizeSetting

  val allAppsList: StateFlow<List<AppInfo>> = _allApps

  private val _isDefaultLauncherState = MutableStateFlow(true)
  val isDefaultLauncherState: StateFlow<Boolean> = _isDefaultLauncherState

  // Lightweight Screensaver settings (0 background load when idle)
  private val _screensaverTimeoutMin = MutableStateFlow(sharedPrefs.getInt("screensaver_timeout_min", 5))
  val screensaverTimeoutMin: StateFlow<Int> = _screensaverTimeoutMin

  private val _screensaverFolder = MutableStateFlow<String?>(sharedPrefs.getString("screensaver_folder", null))
  val screensaverFolder: StateFlow<String?> = _screensaverFolder

  // Language (TR / EN) and Manual Update Check state (zero background load)
  private val _appLanguage = MutableStateFlow(sharedPrefs.getString("app_language", "tr") ?: "tr")
  val appLanguage: StateFlow<String> = _appLanguage

  private val _isCheckingUpdate = MutableStateFlow(false)
  val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate

  private val _availableRelease = MutableStateFlow<ReleaseInfo?>(null)
  val availableRelease: StateFlow<ReleaseInfo?> = _availableRelease

  private val _updateStatusMessage = MutableStateFlow<String?>(null)
  val updateStatusMessage: StateFlow<String?> = _updateStatusMessage

  private val _isBrowserRemoved = MutableStateFlow(BrowserPrefs.isBrowserRemoved(context))
  val isBrowserRemoved: StateFlow<Boolean> = _isBrowserRemoved

  private val _isFileManagerRemoved = MutableStateFlow(FileManagerPrefs.isRemoved(context))
  val isFileManagerRemoved: StateFlow<Boolean> = _isFileManagerRemoved

  private val _isMediaViewerInstalled = MutableStateFlow(UpdateChecker.isPackageInstalled(context, UpdateChecker.MEDIA_VIEWER_PACKAGE))
  val isMediaViewerInstalled: StateFlow<Boolean> = _isMediaViewerInstalled

  private val _mediaViewerStatus = MutableStateFlow<String?>(null)
  val mediaViewerStatus: StateFlow<String?> = _mediaViewerStatus

  private val _githubApps = MutableStateFlow<List<GitHubApkApp>>(emptyList())
  val githubApps: StateFlow<List<GitHubApkApp>> = _githubApps

  private val _isLoadingGithubApps = MutableStateFlow(false)
  val isLoadingGithubApps: StateFlow<Boolean> = _isLoadingGithubApps

  private val _githubAppsStatus = MutableStateFlow<String?>(null)
  val githubAppsStatus: StateFlow<String?> = _githubAppsStatus

  private val _downloadingGithubRepo = MutableStateFlow<String?>(null)
  val downloadingGithubRepo: StateFlow<String?> = _downloadingGithubRepo

  private var silentUpdateChecked = false

  fun isAccessibilityServiceEnabled(context: Context): Boolean {
    try {
      val componentName = android.content.ComponentName(context, "com.example.tvlauncher.services.LauncherAccessibilityService")
      val expectedShortId = componentName.flattenToShortString()
      val expectedLongId = componentName.flattenToString()
      val enabledServices = android.provider.Settings.Secure.getString(
        context.contentResolver,
        android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
      ) ?: return false
      return enabledServices.split(":").any { service ->
        service.equals(expectedShortId, ignoreCase = true) || 
        service.equals(expectedLongId, ignoreCase = true) ||
        (service.contains(context.packageName) && service.contains("LauncherAccessibilityService"))
      }
    } catch (e: Exception) {
      return false
    }
  }

  fun checkDefaultLauncher() {
    val isSystemDefault = isDefaultLauncher(context)
    val isAccessibilityEnabled = isAccessibilityServiceEnabled(context)
    _isDefaultLauncherState.value = isSystemDefault || isAccessibilityEnabled
    _isMediaViewerInstalled.value = UpdateChecker.isPackageInstalled(context, UpdateChecker.MEDIA_VIEWER_PACKAGE)
  }

  init {
    checkDefaultLauncher()
    viewModelScope.launch {
      dataRepository.data.collectLatest { apps ->
        _allApps.value = apps
      }
    }
  }

  val uiState: StateFlow<MainScreenUiState> = combine(
    combine(_allApps, _favorites, _customOrder, _sortType, _hiddenApps) { apps, favs, order, sort, hidden ->
      arrayOf(apps, favs, order, sort, hidden)
    },
    _isBrowserRemoved,
    _isFileManagerRemoved
  ) { base, browserRemoved, filesRemoved ->
    @Suppress("UNCHECKED_CAST")
    val apps = base[0] as List<AppInfo>
    @Suppress("UNCHECKED_CAST")
    val order = base[2] as List<String>
    val sort = base[3] as String
    @Suppress("UNCHECKED_CAST")
    val hidden = base[4] as Set<String>

    val visibleApps = apps.filter { app ->
      !hidden.contains(app.packageName) &&
        !(browserRemoved && app.packageName == BrowserPrefs.VIRTUAL_PACKAGE) &&
        !(filesRemoved && app.packageName == FileManagerPrefs.VIRTUAL_PACKAGE)
    }
    if (visibleApps.isEmpty() && apps.isNotEmpty()) {
      Success(emptyList())
    } else if (apps.isEmpty()) {
      MainScreenUiState.Loading
    } else {
      val sorted = if (sort == "alphabetical") {
        visibleApps.sortedWith { a, b ->
          a.label.lowercase(Locale.getDefault()).compareTo(b.label.lowercase(Locale.getDefault()))
        }
      } else {
        val orderMap = order.mapIndexed { index, pkg -> pkg to index }.toMap()
        visibleApps.sortedWith { a, b ->
          val indexA = orderMap[a.packageName] ?: Int.MAX_VALUE
          val indexB = orderMap[b.packageName] ?: Int.MAX_VALUE
          if (indexA != indexB) {
            indexA.compareTo(indexB)
          } else {
            a.label.lowercase(Locale.getDefault()).compareTo(b.label.lowercase(Locale.getDefault()))
          }
        }
      }
      Success(sorted)
    }
  }.catch { emit(MainScreenUiState.Error(it)) }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainScreenUiState.Loading)

  fun removeInternalBrowser(ctx: Context) {
    BrowserPrefs.removeBrowser(ctx)
    _isBrowserRemoved.value = true
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Browser removed and all browser data cleared." else "Dizdar Browser kaldırıldı ve tüm tarayıcı verileri silindi.",
      Toast.LENGTH_LONG
    ).show()
  }

  fun removeInternalFileManager(ctx: Context) {
    FileManagerPrefs.remove(ctx)
    _isFileManagerRemoved.value = true
    val isEn = _appLanguage.value == "en"
    Toast.makeText(
      ctx,
      if (isEn) "Dizdar Dosya removed." else "Dizdar Dosya kaldırıldı.",
      Toast.LENGTH_SHORT
    ).show()
  }

  fun restoreInternalFileManager(ctx: Context) {
    FileManagerPrefs.restore(ctx)
    _isFileManagerRemoved.value = false
    if (_allApps.value.none { it.packageName == FileManagerPrefs.VIRTUAL_PACKAGE }) {
      val icon = androidx.core.content.ContextCompat.getDrawable(ctx, com.example.tvlauncher.R.drawable.ic_dizdar_files)
      val banner = androidx.core.content.ContextCompat.getDrawable(ctx, com.example.tvlauncher.R.drawable.banner_dizdar_files)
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

  fun openOrInstallMediaViewer(ctx: Context) {
    val isEn = _appLanguage.value == "en"
    val pm = ctx.packageManager
    val launchIntent = pm.getLeanbackLaunchIntentForPackage(UpdateChecker.MEDIA_VIEWER_PACKAGE)
      ?: pm.getLaunchIntentForPackage(UpdateChecker.MEDIA_VIEWER_PACKAGE)
    if (launchIntent != null) {
      launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      ctx.startActivity(launchIntent)
      return
    }

    // Not installed -> download latest release directly from edizdar/MediaViewer
    viewModelScope.launch {
      _mediaViewerStatus.value = if (isEn) "Fetching latest Media Viewer..." else "Media Viewer son sürüm alınıyor..."
      val releaseRes = UpdateChecker.fetchLatestReleaseApk(UpdateChecker.MEDIA_VIEWER_REPO, isEn)
      releaseRes.fold(
        onSuccess = { (tag, apkUrl) ->
          _mediaViewerStatus.value = if (isEn) "Downloading Media Viewer ($tag)..." else "Media Viewer indiriliyor ($tag)..."
          val installRes = UpdateChecker.downloadAndInstallApk(ctx, apkUrl, "MediaViewer-update.apk")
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
    }
  }

  fun restoreInternalBrowser(ctx: Context) {
    BrowserPrefs.restoreBrowser(ctx)
    _isBrowserRemoved.value = false
    if (_allApps.value.none { it.packageName == BrowserPrefs.VIRTUAL_PACKAGE }) {
      val icon = androidx.core.content.ContextCompat.getDrawable(ctx, com.example.tvlauncher.R.drawable.ic_dizdar_browser)
      val banner = androidx.core.content.ContextCompat.getDrawable(ctx, com.example.tvlauncher.R.drawable.banner_dizdar_browser)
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
    sharedPrefs.edit().putInt("screensaver_timeout_min", minutes).apply()
  }

  fun setScreensaverFolder(folderRef: String?) {
    _screensaverFolder.value = folderRef
    if (folderRef.isNullOrBlank()) {
      sharedPrefs.edit().remove("screensaver_folder").apply()
    } else {
      sharedPrefs.edit().putString("screensaver_folder", folderRef).apply()
    }
  }

  fun setAppLanguage(lang: String) {
    val normalized = if (lang == "en") "en" else "tr"
    _appLanguage.value = normalized
    sharedPrefs.edit().putString("app_language", normalized).apply()
  }

  fun checkForUpdatesSilently(ctx: Context) {
    if (silentUpdateChecked || _isCheckingUpdate.value) return
    silentUpdateChecked = true
    val isEn = _appLanguage.value == "en"
    viewModelScope.launch {
      val result = UpdateChecker.checkLatestRelease(ctx, isEn)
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
      val result = UpdateChecker.fetchDeveloperApkApps("edizdar", isEn)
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
      val res = UpdateChecker.downloadAndInstallApk(ctx, app.apkUrl, app.apkName)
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
      val result = UpdateChecker.checkLatestRelease(ctx, isEn)
      _isCheckingUpdate.value = false
      result.fold(
        onSuccess = { release ->
          _availableRelease.value = release
          _updateStatusMessage.value = if (release.isUpdateAvailable) {
            if (isEn) "New version available: v${release.versionName}" else "Yeni sürüm mevcut: v${release.versionName}"
          } else {
            val cur = UpdateChecker.getCurrentVersionName(ctx)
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
    val isEn = _appLanguage.value == "en"
    val apkUrl = _availableRelease.value?.apkDownloadUrl
    if (apkUrl.isNullOrBlank()) {
      Toast.makeText(ctx, if (isEn) "No downloadable APK found." else "İndirilebilir APK bulunamadı.", Toast.LENGTH_SHORT).show()
      return
    }
    viewModelScope.launch {
      _updateStatusMessage.value = if (isEn) "Downloading update..." else "Güncelleme indiriliyor..."
      val result = UpdateChecker.downloadAndInstallApk(ctx, apkUrl)
      result.fold(
        onSuccess = {
          _updateStatusMessage.value = if (isEn) "Opening installer..." else "Kurulum ekranı açılıyor..."
        },
        onFailure = { err ->
          _updateStatusMessage.value = if (isEn) "Download failed: ${err.localizedMessage}" else "İndirme hatası: ${err.localizedMessage}"
        }
      )
    }
  }

  fun setGridColumns(columns: Int) {
    _gridColumns.value = columns
    sharedPrefs.edit().putInt("grid_columns", columns).apply()
  }

  fun setSortType(type: String) {
    _sortType.value = type
    sharedPrefs.edit().putString("sort_type", type).apply()
  }

  fun setBackgroundType(type: String) {
    _backgroundType.value = type
    sharedPrefs.edit().putString("background_type", type).apply()
  }

  fun setPresetTheme(theme: String) {
    _presetTheme.value = theme
    sharedPrefs.edit().putString("preset_theme", theme).apply()
  }

  fun setCustomImageUri(uri: String?) {
    _customImageUri.value = uri
    if (uri != null) {
      sharedPrefs.edit().putString("custom_image_uri", uri).apply()
    } else {
      _customBgBitmap.value = null
      sharedPrefs.edit().remove("custom_image_uri").apply()
    }
  }

  fun setIconSizeSetting(size: String) {
    _iconSizeSetting.value = size
    sharedPrefs.edit().putString("app_icon_size", size).apply()
  }

  fun clearRamAndCache(context: Context) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val runtime = Runtime.getRuntime()
        val beforeMemory = runtime.totalMemory() - runtime.freeMemory()
        
        // Clear cache directory
        try {
          context.cacheDir.deleteRecursively()
        } catch (e: Exception) {
          // Ignore cache deletion errors
        }

        // Kill background processes of other apps to optimize CPU usage
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        if (am != null) {
          try {
            val pm = context.packageManager
            val packages = pm.getInstalledPackages(0)
            for (pkg in packages) {
              if (pkg.packageName != context.packageName) {
                am.killBackgroundProcesses(pkg.packageName)
              }
            }
          } catch (e: Exception) {
            // Ignore package query/kill errors
          }
        }
        
        // Trigger garbage collection
        System.gc()
        Runtime.getRuntime().runFinalization()
        System.gc()
        
        val afterMemory = runtime.totalMemory() - runtime.freeMemory()
        val freedKb = (beforeMemory - afterMemory) / 1024
        val freedMb = freedKb / 1024.0
        
        val msg = if (freedKb > 0) {
          String.format("Hızlandırma başarılı! Arka plan CPU işlemleri kapatıldı ve %.2f MB RAM boşaltıldı.", freedMb)
        } else {
          "Sistem hızlandırıldı ve arka plan CPU işlemleri temizlendi!"
        }
        withContext(Dispatchers.Main) {
          Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
      } catch (e: Exception) {
        withContext(Dispatchers.Main) {
          Toast.makeText(context, "Hızlandırma hatası: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  fun restartLauncher(context: Context) {
    try {
      val pm = context.packageManager
      val intent = pm.getLaunchIntentForPackage(context.packageName)
      if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
      }
    } catch (e: Exception) {
      Toast.makeText(context, "Yeniden başlatılamadı: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
    }
  }

  fun launchScreenMirroring(context: Context): Boolean {
    val intentsToTry = listOf(
      Intent("android.settings.WIFI_DISPLAY_SETTINGS"),
      Intent("android.settings.CAST_SETTINGS"),
      Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
      } catch (e: Exception) {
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

    val pm = context.packageManager
    for (pkg in castingPackages) {
      try {
        val launchIntent = pm.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
          launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(launchIntent)
          return true
        }
      } catch (e: Exception) {
        // Try next
      }
    }

    return false
  }

  fun openPlayStoreForAirScreen(context: Context) {
    try {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.ionitech.airscreen")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (e: Exception) {
      try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.ionitech.airscreen")).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (ex: Exception) {
        Toast.makeText(context, "Market açılamadı!", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun openPlayStoreForLetsView(context: Context) {
    try {
      val intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.apowersoft.letsview")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (e: Exception) {
      try {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.apowersoft.letsview")).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (ex: Exception) {
        Toast.makeText(context, "Market açılamadı!", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun toggleFavorite(packageName: String) {
    val current = _favorites.value.toMutableSet()
    if (current.contains(packageName)) {
      current.remove(packageName)
    } else {
      current.add(packageName)
    }
    _favorites.value = current
    sharedPrefs.edit().putStringSet("favorites", current).apply()
  }

  fun moveApp(packageName: String, step: Int) {
    val appsList = _allApps.value
    val currentOrder = _customOrder.value.toMutableList()
    
    if (currentOrder.isEmpty()) {
      currentOrder.addAll(appsList.map { it.packageName })
    } else {
      val missing = appsList.map { it.packageName }.filter { !currentOrder.contains(it) }
      currentOrder.addAll(missing)
    }

    val index = currentOrder.indexOf(packageName)
    if (index != -1) {
      val newIndex = (index + step).coerceIn(0, currentOrder.size - 1)
      if (newIndex != index) {
        val temp = currentOrder[index]
        currentOrder.removeAt(index)
        currentOrder.add(newIndex, temp)
        _customOrder.value = currentOrder
        sharedPrefs.edit().putString("custom_order", currentOrder.joinToString(",")).apply()
      }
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
    sharedPrefs.edit().putStringSet("hidden_apps", current).apply()
  }

  fun setCustomBgColors(startHex: String, endHex: String) {
    _customBgStart.value = startHex
    _customBgEnd.value = endHex
    sharedPrefs.edit()
      .putString("custom_bg_start", startHex)
      .putString("custom_bg_end", endHex)
      .apply()
  }

  fun openAppInfo(context: Context, packageName: String) {
    val targetPkg = if (
      packageName == BrowserPrefs.VIRTUAL_PACKAGE ||
      packageName == FileManagerPrefs.VIRTUAL_PACKAGE ||
      packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE
    ) {
      context.packageName
    } else {
      packageName
    }
    try {
      val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:$targetPkg")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (e: Exception) {
      Toast.makeText(context, "Uygulama bilgisi açılamadı.", Toast.LENGTH_SHORT).show()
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
        data = Uri.parse("package:$packageName")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (e: Exception) {
      Toast.makeText(context, "Uygulama kaldırma ekranı açılamadı.", Toast.LENGTH_SHORT).show()
    }
  }

  fun launchApp(context: Context, app: AppInfo) {
    if (app.packageName == BrowserPrefs.VIRTUAL_PACKAGE) {
      try {
        val intent = Intent(context, TvBrowserActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (e: Exception) {
        Toast.makeText(context, "Tarayıcı başlatılamadı: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
      }
      return
    }
    if (app.packageName == FileManagerPrefs.VIRTUAL_PACKAGE) {
      try {
        val intent = Intent(context, TvFileManagerActivity::class.java).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (e: Exception) {
        Toast.makeText(context, "Dosya yöneticisi başlatılamadı: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
      }
      return
    }
    try {
      val pm = context.packageManager
      // Try to get Leanback launch intent first
      var intent = pm.getLeanbackLaunchIntentForPackage(app.packageName)
      if (intent == null) {
        // Fallback to standard launch intent
        intent = pm.getLaunchIntentForPackage(app.packageName)
      }
      
      if (intent != null) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        context.startActivity(intent)
      } else {
        Toast.makeText(context, "Uygulama başlatılamadı!", Toast.LENGTH_SHORT).show()
      }
    } catch (e: Exception) {
      Toast.makeText(context, "Hata: ${e.message}", Toast.LENGTH_SHORT).show()
    }
  }

  fun launchSearch(context: Context) {
    try {
      val intent = Intent(Intent.ACTION_ASSIST).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
    } catch (e: Exception) {
      try {
        val searchIntent = Intent("android.search.action.GLOBAL_SEARCH").apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(searchIntent)
      } catch (ex: Exception) {
        Toast.makeText(context, "Sesli Arama başlatılamadı!", Toast.LENGTH_SHORT).show()
      }
    }
  }

  fun launchSettings(context: Context) {
    // Notify Accessibility Service to bypass redirection when Settings is launched
    try {
      com.example.tvlauncher.services.LauncherAccessibilityService.markSettingsClicked()
    } catch (e: Exception) {
      // Ignore
    }

    val intentsToTry = listOf(
      Intent(android.provider.Settings.ACTION_SETTINGS),
      Intent("android.settings.SETTINGS"),
      Intent().apply {
        setComponent(android.content.ComponentName("com.android.tv.settings", "com.android.tv.settings.MainActivity"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.google.android.tv.settings", "com.google.android.tv.settings.MainActivity"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.android.settings", "com.android.settings.Settings"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.android.settings", "com.android.settings.MainActivity"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.xiaomi.mitv.settings", "com.xiaomi.mitv.settings.MainActivity"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.tcl.settings", "com.tcl.settings.MainActivity"))
      }
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        android.util.Log.d("TvLauncher", "Successfully launched settings using: $intent")
        return
      } catch (e: Exception) {
        // Try next
      }
    }

    // Dynamic fallback: Query the Package Manager for any activity resolving ACTION_SETTINGS
    try {
      val pm = context.packageManager
      val resolveInfos = pm.queryIntentActivities(Intent(android.provider.Settings.ACTION_SETTINGS), 0)
      for (info in resolveInfos) {
        val intent = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
          setComponent(android.content.ComponentName(info.activityInfo.packageName, info.activityInfo.name))
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
          context.startActivity(intent)
          android.util.Log.d("TvLauncher", "Successfully launched settings from resolved intent: $intent")
          return
        } catch (e: Exception) {
          // Try next
        }
      }
    } catch (e: Exception) {
      // Ignore
    }

    // Dynamic fallback 2: search all launcher packages for any setting/settings/ayar apps
    try {
      val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
      }
      val pm = context.packageManager
      val resolveInfos = pm.queryIntentActivities(intent, 0)
      for (info in resolveInfos) {
        val pkg = info.activityInfo.packageName.lowercase()
        if (pkg.contains("settings") || pkg.contains("ayar") || pkg.contains("config")) {
          val launchIntent = pm.getLaunchIntentForPackage(info.activityInfo.packageName)
          if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            android.util.Log.d("TvLauncher", "Successfully launched settings dynamically from package: $pkg")
            return
          }
        }
      }
    } catch (e: Exception) {
      // Ignore
    }

    Toast.makeText(context, "Cihaz ayarları açılamadı!", Toast.LENGTH_LONG).show()
  }

  fun performTextSearch(context: Context, query: String) {
    val intentsToTry = listOf(
      // 1. Google TV Search app (Katniss) with search action
      Intent(Intent.ACTION_SEARCH).apply {
        setPackage("com.google.android.katniss")
        putExtra(android.app.SearchManager.QUERY, query)
      },
      // 2. Standard Search intent
      Intent(Intent.ACTION_SEARCH).apply {
        putExtra(android.app.SearchManager.QUERY, query)
      },
      // 3. Web Search intent
      Intent(Intent.ACTION_WEB_SEARCH).apply {
        putExtra(android.app.SearchManager.QUERY, query)
      },
      // 4. View intent in browser
      Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=${java.net.URLEncoder.encode(query, "UTF-8")}"))
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return // Success!
      } catch (e: Exception) {
        // Try next
      }
    }
    
    Toast.makeText(context, "Arama motoru bulunamadı!", Toast.LENGTH_SHORT).show()
  }

  fun launchHomeSettings(context: Context) {
    // 0. Try Android 10+ RoleManager ROLE_HOME request if available
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
      try {
        val roleManager = context.getSystemService(android.app.role.RoleManager::class.java)
        if (roleManager != null &&
          roleManager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) &&
          !roleManager.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)
        ) {
          val roleIntent = roleManager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)
          roleIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          context.startActivity(roleIntent)
          return
        }
      } catch (e: Exception) {
        // Fallback to standard HOME settings
      }
    }

    // 1. Try to open standard HOME settings
    try {
      val intent = Intent(android.provider.Settings.ACTION_HOME_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      return
    } catch (e: Exception) {
      // Fallback
    }

    // 2. Try to open the default Android TV / Google TV launcher's App Details page so user can "Clear Defaults"
    val packagesToTry = listOf(
      "com.google.android.tvlauncher",
      "com.google.android.apps.tv.launcherx",
      "com.google.android.tv"
    )
    for (pkg in packagesToTry) {
      try {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.parse("package:$pkg")
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Toast.makeText(context, "Varsayılan Başlatıcıyı değiştirmek için lütfen 'Varsayılan Olarak Aç' seçeneğindeki varsayılanları temizleyin.", Toast.LENGTH_LONG).show()
        return
      } catch (e: Exception) {
        // Try next
      }
    }

    // 3. General settings fallback
    try {
      val intent = Intent(android.provider.Settings.ACTION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      Toast.makeText(context, "Lütfen Uygulamalar -> Varsayılan Uygulamalar -> Ana Ekran (Home App) ayarını bulun.", Toast.LENGTH_LONG).show()
    } catch (ex: Exception) {
      Toast.makeText(context, "Ayarlar açılamadı!", Toast.LENGTH_SHORT).show()
    }
  }

  fun launchAccessibilitySettings(context: Context, forDefault: Boolean = true) {
    val intentsToTry = listOf(
      Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS),
      Intent("android.settings.ACCESSIBILITY_SETTINGS"),
      Intent(android.provider.Settings.ACTION_SETTINGS),
      Intent().apply {
        setComponent(android.content.ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings"))
      }
    )

    var success = false
    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        success = true
        break
      } catch (e: Exception) {
        // Try next fallback
      }
    }

    if (success) {
      val msg = if (forDefault) {
        "Dizdar Launcher'ı varsayılan yapmak için lütfen Erişilebilirlik (Accessibility) menüsünden servisi bulup AÇIK konuma getirin."
      } else {
        "Orijinal arayüze dönmek için lütfen listeden Dizdar Launcher servisini KAPALI konuma getirin."
      }
      Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    } else {
      Toast.makeText(context, "Ayarlar ekranı açılamadı! Lütfen TV Ayarlarından Erişilebilirlik menüsüne gidin.", Toast.LENGTH_LONG).show()
    }
  }

  fun restoreOriginalLauncher(context: Context) {
    val isAccessibilityEnabled = isAccessibilityServiceEnabled(context)
    if (isAccessibilityEnabled) {
      launchAccessibilitySettings(context, forDefault = false)
    } else {
      launchHomeSettings(context)
      Toast.makeText(context, "Orijinal arayüze dönmek için lütfen varsayılan ana ekran uygulamasını değiştirin veya varsayılanları temizleyin.", Toast.LENGTH_LONG).show()
    }
  }


  fun hasAllFilesAccess(context: Context): Boolean {
    return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
      android.os.Environment.isExternalStorageManager()
    } else {
      androidx.core.content.ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.READ_EXTERNAL_STORAGE
      ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
  }

  fun launchAllFilesAccessSettings(context: Context) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
      try {
        val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
          data = Uri.parse("package:${context.packageName}")
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Toast.makeText(context, "Lütfen 'Dizdar Launcher' için dosya erişim iznini açın.", Toast.LENGTH_LONG).show()
      } catch (e: Exception) {
        try {
          val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
          context.startActivity(intent)
        } catch (ex: Exception) {
          Toast.makeText(context, "İzin ekranı açılamadı!", Toast.LENGTH_SHORT).show()
        }
      }
    } else {
      try {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
          data = Uri.parse("package:${context.packageName}")
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
      } catch (e: Exception) {
        Toast.makeText(context, "İzin ekranı açılamadı!", Toast.LENGTH_SHORT).show()
      }
    }
  }

  private val _tvInputs = kotlinx.coroutines.flow.MutableStateFlow<List<TvInputData>>(emptyList())
  val tvInputs: StateFlow<List<TvInputData>> = _tvInputs

  private val _showInputsDialog = kotlinx.coroutines.flow.MutableStateFlow(false)
  val showInputsDialog: StateFlow<Boolean> = _showInputsDialog

  fun openInputsDialog(context: Context) {
    loadTvInputs(context)
    _showInputsDialog.value = true
  }

  fun dismissInputsDialog() {
    _showInputsDialog.value = false
  }

  fun loadTvInputs(context: Context) {
    try {
      val tvInputManager = context.getSystemService(Context.TV_INPUT_SERVICE) as? TvInputManager
      val resultList = mutableListOf<TvInputData>()

      if (tvInputManager != null) {
        val list = tvInputManager.tvInputList
          .filter { input -> 
            val pkg = input.id.lowercase()
            // Filter out VLC so it doesn't appear as a strange input source
            !pkg.contains("org.videolan.vlc") && !pkg.contains("vlc")
          }
          .map { input ->
            val state = try {
              tvInputManager.getInputState(input.id)
            } catch (e: Exception) {
              TvInputManager.INPUT_STATE_CONNECTED
            }
            val isConnected = state != TvInputManager.INPUT_STATE_DISCONNECTED
            
            var cleanLabel = input.loadLabel(context)?.toString() ?: ""
            if (cleanLabel.isBlank() || cleanLabel.contains("/") || cleanLabel.contains(".")) {
              val id = input.id.lowercase()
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

      // Check if there are any physical hardware (passthrough) inputs returned
      val hasPassthrough = resultList.any { it.isPassthrough }
      if (!hasPassthrough) {
        // Add default virtual inputs (HDMI 1, HDMI 2, HDMI 3, AV)
        resultList.add(TvInputData("virtual_hdmi1", "HDMI 1", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true))
        resultList.add(TvInputData("virtual_hdmi2", "HDMI 2", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true))
        resultList.add(TvInputData("virtual_hdmi3", "HDMI 3", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true))
        resultList.add(TvInputData("virtual_av", "AV", isPassthrough = true, type = TvInputInfo.TYPE_COMPOSITE, isConnected = true))
      }

      // Always append USB to the inputs list
      resultList.add(TvInputData("virtual_usb", "USB", isPassthrough = false, type = -1, isConnected = true))

      _tvInputs.value = resultList.sortedWith(compareBy({ it.id == "virtual_usb" }, { it.label }))
    } catch (e: Exception) {
      val fallbackList = listOf(
        TvInputData("virtual_hdmi1", "HDMI 1", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true),
        TvInputData("virtual_hdmi2", "HDMI 2", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true),
        TvInputData("virtual_hdmi3", "HDMI 3", isPassthrough = true, type = TvInputInfo.TYPE_HDMI, isConnected = true),
        TvInputData("virtual_av", "AV", isPassthrough = true, type = TvInputInfo.TYPE_COMPOSITE, isConnected = true),
        TvInputData("virtual_usb", "USB", isPassthrough = false, type = -1, isConnected = true)
      )
      _tvInputs.value = fallbackList
    }
  }

  fun selectTvInput(context: Context, input: TvInputData) {
    dismissInputsDialog()
    
    if (input.id == "virtual_usb") {
      val pm = context.packageManager
      val packagesToTry = listOf(
        UpdateChecker.MEDIA_VIEWER_PACKAGE,
        "org.videolan.vlc",
        "com.android.providers.downloads.ui",
        "com.google.android.documentsui",
        "com.mediatek.filemanager",
        "com.softwinner.sharedfilemanager",
        "com.android.filemanager"
      )
      
      for (pkg in packagesToTry) {
        val intent = pm.getLaunchIntentForPackage(pkg)
        if (intent != null) {
          try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Toast.makeText(context, "Medya oynatıcı başlatılıyor...", Toast.LENGTH_SHORT).show()
            return
          } catch (e: Exception) {
            // Try next
          }
        }
      }
      
      // Fallback: Open internal storage/media settings
      try {
        val intent = Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        Toast.makeText(context, "Dosya Yöneticisi bulunamadı, depolama ayarları açılıyor.", Toast.LENGTH_LONG).show()
      } catch (e: Exception) {
        Toast.makeText(context, "Medya veya dosya yöneticisi başlatılamadı!", Toast.LENGTH_SHORT).show()
      }
      return
    }

    if (input.id.startsWith("virtual_hdmi") || input.id == "virtual_av") {
      Toast.makeText(context, "Giriş kaynağını seçmek için sistem menüsü açılıyor...", Toast.LENGTH_LONG).show()
      launchTvInputs(context)
      return
    }

    try {
      val intent = if (input.isPassthrough) {
        val uri = TvContract.buildChannelUriForPassthroughInput(input.id)
        Intent(Intent.ACTION_VIEW, uri)
      } else {
        Intent(Intent.ACTION_VIEW).apply {
          setData(Uri.parse("content://android.media.tv/channel"))
        }
      }
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
    } catch (e: Exception) {
      launchTvInputs(context)
    }
  }

  fun launchTvInputs(context: Context) {
    val intentsToTry = listOf(
      Intent("com.android.tv.action.VIEW_INPUTS"),
      Intent("android.intent.action.TV_INPUT"),
      Intent().apply {
        setComponent(android.content.ComponentName("com.sony.dtv.tvinputsource", "com.sony.dtv.tvinputsource.TvInputSourceActivity"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.InputSourceActivity"))
      },
      Intent().apply {
        setComponent(android.content.ComponentName("com.xiaomi.mitv.tvinputs", "com.xiaomi.mitv.tvinputs.TvInputActivity"))
      }
    )

    for (intent in intentsToTry) {
      try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return
      } catch (e: Exception) {
        // Try next
      }
    }

    Toast.makeText(context, "Giriş listesi açılamadı! Lütfen kumandanızdaki Source/Input tuşunu kullanın.", Toast.LENGTH_LONG).show()
  }

  fun isDefaultLauncher(context: Context): Boolean {
    try {
      val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
      }
      val resolveInfo = context.packageManager.resolveActivity(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
      return resolveInfo?.activityInfo?.packageName == context.packageName
    } catch (e: Exception) {
      return false
    }
  }

  private val _showUsbDialog = kotlinx.coroutines.flow.MutableStateFlow(false)
  val showUsbDialog: StateFlow<Boolean> = _showUsbDialog

  fun setUsbMounted(mounted: Boolean) {
    _showUsbDialog.value = mounted
  }

  fun dismissUsbDialog() {
    _showUsbDialog.value = false
  }

  fun launchMediaManager(context: Context) {
    dismissUsbDialog()
    val pm = context.packageManager
    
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
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return
      }
    }

    val state = uiState.value
    if (state is MainScreenUiState.Success) {
      val keywords = listOf("dosya", "file", "media", "medya", "player", "video", "gallery", "explorer", "manager")
      val matchingApp = state.data.firstOrNull { app ->
        val nameLower = app.label.lowercase()
        val pkgLower = app.packageName.lowercase()
        keywords.any { keyword -> nameLower.contains(keyword) || pkgLower.contains(keyword) }
      }
      
      if (matchingApp != null) {
        launchApp(context, matchingApp)
        return
      }
    }

    try {
      val intent = Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(intent)
      Toast.makeText(context, "Medya yöneticisi bulunamadı, depolama ayarları açılıyor.", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
      Toast.makeText(context, "Medya veya dosya yöneticisi uygulaması bulunamadı.", Toast.LENGTH_SHORT).show()
    }
  }
}

sealed interface MainScreenUiState {
  object Loading : MainScreenUiState

  data class Error(val throwable: Throwable) : MainScreenUiState

  data class Success(val data: List<AppInfo>) : MainScreenUiState
}
