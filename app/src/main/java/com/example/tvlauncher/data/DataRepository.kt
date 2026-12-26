package com.example.tvlauncher.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.tvlauncher.R
import com.example.tvlauncher.browser.BrowserPrefs
import com.example.tvlauncher.files.FileManagerPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

interface DataRepository {
  val data: Flow<List<AppInfo>>
  fun refresh() {}
}

class DefaultDataRepository(private val context: Context) : DataRepository {

  private val reloadRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  private val loadGeneration = AtomicLong(0L)
  private val loadMutex = Mutex()

  override fun refresh() {
    reloadRequests.tryEmit(Unit)
  }

  private fun loadApps(): List<AppInfo> {
    val pm = context.packageManager
    val myPackageName = context.packageName

    val installedApps = try {
      pm.getInstalledApplications(PackageManager.GET_META_DATA)
    } catch (_: Exception) {
      emptyList()
    }

    val tvIntent = Intent(Intent.ACTION_MAIN, null).apply {
      addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
    }
    val tvApps = try {
      pm.queryIntentActivities(tvIntent, 0)
    } catch (_: Exception) {
      emptyList()
    }
    val tvPackageNames = tvApps.mapNotNull { it.activityInfo?.packageName }.toSet()

    val appInfos = mutableListOf<AppInfo>()

    for (app in installedApps) {
      val pkg = app.packageName
      if (pkg == myPackageName) continue

      val tvLaunchIntent = try { pm.getLeanbackLaunchIntentForPackage(pkg) } catch (_: Exception) { null }
      val standardLaunchIntent = try { pm.getLaunchIntentForPackage(pkg) } catch (_: Exception) { null }

      if (tvLaunchIntent == null && standardLaunchIntent == null) {
        continue
      }

      val isTvApp = tvPackageNames.contains(pkg)
      val isSystemApp = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
      val label = try { app.loadLabel(pm).toString() } catch (_: Exception) { "" }

      if (shouldIncludeApp(pkg, label, isTvApp, isSystemApp)) {
        val icon = try {
          app.loadIcon(pm)
        } catch (_: Exception) {
          try { pm.defaultActivityIcon } catch (_: Exception) { null }
        }
        if (icon != null) {
          val activityComponent = tvLaunchIntent?.component ?: standardLaunchIntent?.component
          val banner = if (activityComponent != null) {
            try {
              pm.getActivityBanner(activityComponent) ?: pm.getApplicationBanner(pkg)
            } catch (_: Exception) {
              try { pm.getApplicationBanner(pkg) } catch (_: Exception) { null }
            }
          } else {
            try { pm.getApplicationBanner(pkg) } catch (_: Exception) { null }
          }

          val dominantColor = getDominantColorFromDrawable(icon, pkg)
          val activityName = activityComponent?.className ?: ""

          appInfos.add(AppInfo(label, pkg, activityName, icon, banner, dominantColor))
        }
      }
    }

    // Add built-in removable Dizdar Browser unless user removed it OR standalone Dizdar TV Browser is installed
    val hasStandaloneBrowser = appInfos.any { it.packageName == "com.eroldizdar.dizdartvbrowser" }
    if (!BrowserPrefs.isBrowserRemoved(context) && !hasStandaloneBrowser) {
      val browserIcon = ContextCompat.getDrawable(context, R.drawable.ic_dizdar_browser)
      val browserBanner = ContextCompat.getDrawable(context, R.drawable.banner_dizdar_browser)
      if (browserIcon != null) {
        appInfos.add(
          AppInfo(
            label = "Dizdar Browser",
            packageName = BrowserPrefs.VIRTUAL_PACKAGE,
            activityName = "com.example.tvlauncher.browser.TvBrowserActivity",
            icon = browserIcon,
            banner = browserBanner,
            cardBackgroundColor = 0xFF0B223D.toInt()
          )
        )
      }
    }

    // Add built-in removable Dizdar Dosya unless user removed it OR standalone Dizdar Dosya is installed
    val hasStandaloneFiles = appInfos.any { it.packageName == "com.eroldizdar.dizdardosya" }
    if (!FileManagerPrefs.isRemoved(context) && !hasStandaloneFiles) {
      val filesIcon = ContextCompat.getDrawable(context, R.drawable.ic_dizdar_files)
      val filesBanner = ContextCompat.getDrawable(context, R.drawable.banner_dizdar_files)
      if (filesIcon != null) {
        appInfos.add(
          AppInfo(
            label = "Dizdar Dosya",
            packageName = FileManagerPrefs.VIRTUAL_PACKAGE,
            activityName = "com.example.tvlauncher.files.TvFileManagerActivity",
            icon = filesIcon,
            banner = filesBanner,
            cardBackgroundColor = 0xFF071A1C.toInt()
          )
        )
      }
    }

    // Add built-in Erol Dizdar Apps (GitHub APK Store) shortcut directly on the home screen
    val storeIcon = ContextCompat.getDrawable(context, R.drawable.ic_dizdar_store)
    val storeBanner = ContextCompat.getDrawable(context, R.drawable.banner_dizdar_store)
    if (storeIcon != null) {
      appInfos.add(
        AppInfo(
          label = "Dizdar Mağaza",
          packageName = UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE,
          activityName = "internal.store",
          icon = storeIcon,
          banner = storeBanner,
          cardBackgroundColor = 0xFF160E2E.toInt()
        )
      )
    }

    return appInfos.sortedWith { a, b ->
      a.label.lowercase(Locale.ROOT).compareTo(b.label.lowercase(Locale.ROOT))
    }
  }

  override val data: Flow<List<AppInfo>> = callbackFlow {
    suspend fun emitLatest() {
      val gen = loadGeneration.incrementAndGet()
      loadMutex.withLock {
        // Skip superseded reload requests so rapid PACKAGE_REMOVED/ADDED/REPLACED broadcasts
        // never overwrite newer snapshots out of order.
        if (gen != loadGeneration.get()) return@withLock
        val loaded = loadApps()
        if (gen == loadGeneration.get()) {
          trySend(loaded)
        }
      }
    }

    // Emit initial apps
    launch(Dispatchers.IO) {
      emitLatest()
    }

    // Listen to manual refresh() triggers
    val refreshJob = launch(Dispatchers.IO) {
      reloadRequests.collect {
        emitLatest()
      }
    }

    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d("TvLauncher", "Package broadcast received action=$action")
        if (action == Intent.ACTION_PACKAGE_ADDED ||
            action == Intent.ACTION_PACKAGE_REMOVED ||
            action == Intent.ACTION_PACKAGE_REPLACED) {
          reloadRequests.tryEmit(Unit)
        }
      }
    }

    val filter = IntentFilter().apply {
      addAction(Intent.ACTION_PACKAGE_ADDED)
      addAction(Intent.ACTION_PACKAGE_REMOVED)
      addAction(Intent.ACTION_PACKAGE_REPLACED)
      addDataScheme("package")
    }

    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

    awaitClose {
      refreshJob.cancel()
      try {
        context.unregisterReceiver(receiver)
      } catch (_: Exception) {
        // Ignore
      }
    }
  }.flowOn(Dispatchers.IO)

  private fun getDominantColorFromDrawable(drawable: Drawable, packageName: String): Int {
    // 1. Check brandColors map first (exact or package prefix match only)
    lookupBrandColor(packageName)?.let { return it }

    // 2. Dynamic extraction fallback without mutating the live Drawable's bounds
    var createdTempBitmap: Bitmap? = null
    try {
      val bitmap = when (drawable) {
        is BitmapDrawable -> drawable.bitmap
        else -> {
          val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth.coerceAtMost(128) else 64
          val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight.coerceAtMost(128) else 64
          val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
          createdTempBitmap = bmp
          val canvas = Canvas(bmp)
          val cloned = drawable.constantState?.newDrawable()?.mutate()
          if (cloned != null) {
            cloned.setBounds(0, 0, canvas.width, canvas.height)
            cloned.draw(canvas)
          } else {
            val prevBounds = drawable.copyBounds()
            try {
              drawable.setBounds(0, 0, canvas.width, canvas.height)
              drawable.draw(canvas)
            } finally {
              drawable.bounds = prevBounds
            }
          }
          bmp
        }
      }
      if (bitmap == null || bitmap.isRecycled) {
        return getHashColor(packageName)
      }

      val scaledBitmap = Bitmap.createScaledBitmap(bitmap, 1, 1, true)
      val color = scaledBitmap.getPixel(0, 0)
      if (scaledBitmap != bitmap) {
        scaledBitmap.recycle()
      }
      createdTempBitmap?.recycle()
      createdTempBitmap = null

      val alpha = AndroidColor.alpha(color)
      if (alpha < 30) {
        return getHashColor(packageName)
      }

      val hsv = FloatArray(3)
      AndroidColor.colorToHSV(color, hsv)

      if (hsv[1] < 0.1f) {
        if (hsv[2] < 0.2f) {
          return 0xFF1F2633.toInt()
        }
        if (hsv[2] > 0.85f) {
          return 0xFFFFFFFF.toInt()
        }
      }

      if (hsv[2] < 0.25f) {
        hsv[2] = 0.35f
      }

      return AndroidColor.HSVToColor(hsv)
    } catch (_: Exception) {
      createdTempBitmap?.recycle()
      return getHashColor(packageName)
    }
  }

  private fun getHashColor(packageName: String): Int {
    val hash = packageName.hashCode()
    val hues = floatArrayOf(0f, 30f, 60f, 120f, 180f, 210f, 240f, 270f, 300f, 330f)
    val hue = hues[(hash and 0x7fffffff) % hues.size]
    val saturation = 0.6f
    val value = 0.4f
    return AndroidColor.HSVToColor(floatArrayOf(hue, saturation, value))
  }

  companion object {
    private val EXACT_SYSTEM_BLACKLIST = setOf(
      "android",
      "com.android.settings",
      "com.android.tv.settings",
      "com.android.systemui",
      "com.android.documentsui",
      "com.android.bluetooth",
      "com.android.captiveportallogin",
      "com.android.printspooler",
      "com.android.webview",
      "com.google.android.webview",
      "com.google.android.tv.fallbacklauncher",
      "com.google.android.leanbacklauncher.partnercustomizer",
      "com.google.android.tv.remote.service",
      "com.google.android.tungsten.setupwraith",
      "com.google.android.setupwizard",
      "com.mediatek.wwtv.mediaplayer"
    )

    private val SYSTEM_BLACKLIST_PREFIXES = listOf(
      "com.android.providers.",
      "com.android.systemui.",
      "com.android.inputmethod.",
      "com.google.android.inputmethod."
    )

    private val SYSTEM_EXEMPT_PACKAGES = setOf(
      "com.android.providers.downloads.ui"
    )

    internal val BRAND_COLORS = mapOf(
      "com.google.android.youtube" to 0xFFFF0000.toInt(),
      "com.google.android.youtube.tv" to 0xFFFF0000.toInt(),
      "com.google.android.tv" to 0xFF1E88E5.toInt(),
      "com.netflix.mediaclient" to 0xFFE50914.toInt(),
      "com.netflix.ninja" to 0xFFE50914.toInt(),
      "com.amazon.amazonvideo.livingroom" to 0xFF00A8E1.toInt(),
      "com.amazon.avod" to 0xFF00A8E1.toInt(),
      "com.spotify.music" to 0xFF1DB954.toInt(),
      "com.spotify.tv.android" to 0xFF1DB954.toInt(),
      "com.google.android.videos" to 0xFFE53935.toInt(),
      "com.google.android.play.games" to 0xFF00C853.toInt(),
      "com.android.vending" to 0xFFFFFFFF.toInt(),
      "com.google.android.apps.photos" to 0xFFFFFFFF.toInt(),
      "com.google.android.music" to 0xFFFF5722.toInt(),
      "com.google.android.youtube.kids" to 0xFFFF5722.toInt(),
      "com.xiaomi.mitv.gallery" to 0xFFFF9800.toInt(),
      "com.android.gallery3d" to 0xFFFF9800.toInt(),
      "com.android.gallery" to 0xFFFF9800.toInt(),
      "com.hotstar.gb" to 0xFF0F172A.toInt(),
      "com.hotstar" to 0xFF0F172A.toInt(),
      "com.disney.disneyplus" to 0xFF001E50.toInt(),
      "org.xbmc.kodi" to 0xFF17B2E7.toInt(),
      "com.mxtech.videoplayer.ad" to 0xFF0066FF.toInt(),
      "com.mxtech.videoplayer.pro" to 0xFF0066FF.toInt(),
      "com.plexapp.android" to 0xFFE5A93B.toInt(),
      "com.ted.android.tv" to 0xFFE62B1E.toInt(),
      "com.vlcplayer.android" to 0xFFFF9800.toInt()
    )

    internal fun lookupBrandColor(packageName: String): Int? {
      val cleanPkg = packageName.trim().lowercase(Locale.ROOT)
      return BRAND_COLORS[cleanPkg]
    }

    internal fun shouldIncludeApp(
      pkg: String,
      label: String,
      isTvApp: Boolean,
      isSystemApp: Boolean
    ): Boolean {
      val pkgLower = pkg.lowercase(Locale.ROOT)
      val labelLower = label.lowercase(Locale.ROOT)

      // Never hide user-installed (non-system) apps
      if (!isSystemApp) {
        return true
      }

      val isExempt = SYSTEM_EXEMPT_PACKAGES.contains(pkgLower)
      val isSystemBlacklisted = !isExempt && (
        EXACT_SYSTEM_BLACKLIST.contains(pkgLower) ||
        SYSTEM_BLACKLIST_PREFIXES.any { pkgLower.startsWith(it) } ||
        pkgLower.endsWith(".overlay") ||
        pkgLower.contains(".setupwizard") ||
        pkgLower.contains(".factorytest") ||
        pkgLower.contains(".disclaimer")
      )

      if (isSystemBlacklisted) {
        return false
      }

      val isSystemUtility =
        pkgLower.contains("file") ||
        pkgLower.contains("gallery") ||
        (pkgLower.contains("media") && !pkgLower.contains("mediatek")) ||
        pkgLower.contains("video") ||
        pkgLower.contains("explorer") ||
        pkgLower.contains("manager") ||
        pkgLower.contains("player") ||
        pkgLower.contains("photo") ||
        pkgLower.contains("music") ||
        pkgLower.contains("download") ||
        pkgLower.contains("browser") ||
        pkgLower == "com.mediatek.wwtv.tvcenter" ||
        pkgLower.contains("tvcenter") ||
        labelLower.contains("dosya") ||
        labelLower.contains("galeri") ||
        labelLower.contains("medya") ||
        labelLower.contains("resim") ||
        labelLower.contains("müzik") ||
        labelLower.contains("video") ||
        labelLower.contains("oynatıcı") ||
        labelLower.contains("tarayıcı") ||
        labelLower.contains("explorer") ||
        labelLower.contains("manager") ||
        labelLower.contains("files") ||
        labelLower.contains("downloads")

      return isTvApp || isSystemUtility
    }
  }
}
