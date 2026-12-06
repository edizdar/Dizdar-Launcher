package com.example.tvlauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import androidx.core.content.ContextCompat
import com.example.tvlauncher.R
import com.example.tvlauncher.browser.BrowserPrefs
import com.example.tvlauncher.files.FileManagerPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.util.Locale
import android.graphics.drawable.Drawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor

interface DataRepository {
  val data: Flow<List<AppInfo>>
}

class DefaultDataRepository(private val context: Context) : DataRepository {

  private fun loadApps(): List<AppInfo> {
    val pm = context.packageManager
    val myPackageName = context.packageName
    
    // Get all installed packages
    val installedApps = try {
      pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA)
    } catch (e: Exception) {
      emptyList()
    }
    
    // Query TV launcher apps to identify TV-optimized apps
    val tvIntent = Intent(Intent.ACTION_MAIN, null).apply {
      addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
    }
    val tvApps = pm.queryIntentActivities(tvIntent, 0)
    val tvPackageNames = tvApps.map { it.activityInfo.packageName }.toSet()
    
    val appInfos = mutableListOf<AppInfo>()
    
    for (app in installedApps) {
      val pkg = app.packageName
      if (pkg == myPackageName) continue
      
      // Determine if the app has a valid launch intent (Leanback or Standard)
      val tvLaunchIntent = try { pm.getLeanbackLaunchIntentForPackage(pkg) } catch (e: Exception) { null }
      val standardLaunchIntent = try { pm.getLaunchIntentForPackage(pkg) } catch (e: Exception) { null }
      
      if (tvLaunchIntent == null && standardLaunchIntent == null) {
        continue // Not launchable, hide background services
      }
      
      val isTvApp = tvPackageNames.contains(pkg)
      val isSystemApp = (app.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
      
      val label = try { app.loadLabel(pm).toString() } catch (e: Exception) { "" }
      val labelLower = label.lowercase(Locale.getDefault())

      val pkgLower = pkg.lowercase(Locale.getDefault())
      
      // Exempt vital packages from blacklist completely
      val isExemptFromBlacklist = pkgLower == "com.android.providers.downloads.ui"
          
      // Blacklist core background system services and developer tools that shouldn't appear
      val isCoreSystemBlacklisted = !isExemptFromBlacklist && (
          pkgLower == "com.android.documentsui" ||
          (pkgLower.startsWith("com.android.providers") && pkgLower != "com.android.providers.downloads.ui") || 
          pkgLower.startsWith("com.android.systemui") || 
          pkgLower == "android" ||
          pkgLower == "com.google.android.tv.fallbacklauncher" ||
          pkgLower == "com.mediatek.wwtv.mediaplayer" ||
          pkgLower.contains("inputmethod") ||
          pkgLower.contains("bluetooth") ||
          pkgLower.contains("setupwizard") ||
          pkgLower.contains("printspooler") ||
          pkgLower.contains("overscan") ||
          pkgLower.contains("captiveportal") ||
          pkgLower == "com.android.settings" ||
          pkgLower.contains("webview") || 
          pkgLower.contains("disclaimer") || 
          pkgLower.contains("factory") || 
          pkgLower.contains("test") ||
          pkgLower.contains("telephony") ||
          pkgLower.contains("partner") ||
          pkgLower.contains("overlay") ||
          pkgLower.contains("leanbacklauncher.partnercustomizer") ||
          pkgLower.contains("tv.remote.service") ||
          labelLower.contains("webview") ||
          labelLower.contains("disclaimer") ||
          labelLower.contains("factory") ||
          labelLower.contains("fabrika") ||
          labelLower.contains("test") ||
          labelLower.contains("sistem") ||
          labelLower.contains("uyarı") ||
          labelLower.contains("yasal")
      )
          
      // Show app if it's user installed (non-system), TV-optimized,
      // OR a system app that is launchable and contains media/utility keywords
      val isSystemUtility = isSystemApp && (
          pkgLower.contains("file") || pkgLower.contains("gallery") || (pkgLower.contains("media") && !pkgLower.contains("mediatek")) ||
          pkgLower.contains("video") || pkgLower.contains("explorer") || pkgLower.contains("manager") ||
          pkgLower.contains("player") || pkgLower.contains("photo") || pkgLower.contains("music") ||
          pkgLower.contains("download") || pkgLower.contains("browser") ||
          pkgLower.contains("documentsui") || pkgLower.contains("document") ||
          pkgLower == "com.mediatek.wwtv.tvcenter" || // Live TV
          pkgLower.contains("tvcenter") || // Live TV
          labelLower.contains("dosya") || labelLower.contains("galeri") || 
          labelLower.contains("medya") || labelLower.contains("resim") || 
          labelLower.contains("müzik") || labelLower.contains("video") || 
          labelLower.contains("oynatıcı") || labelLower.contains("tarayıcı") ||
          labelLower.contains("explorer") || labelLower.contains("manager") || 
          labelLower.contains("files") || labelLower.contains("downloads") ||
          labelLower.contains("documents")
      )

      val shouldAdd = (isTvApp || !isSystemApp || isSystemUtility) && !isCoreSystemBlacklisted
      
      if (shouldAdd) {
        val icon = try {
          app.loadIcon(pm)
        } catch (e: Exception) {
          try { pm.defaultActivityIcon } catch (ex: Exception) { null }
        }
        if (icon != null) {
          val activityComponent = tvLaunchIntent?.component ?: standardLaunchIntent?.component
          val banner = if (activityComponent != null) {
            try {
              pm.getActivityBanner(activityComponent) ?: pm.getApplicationBanner(pkg)
            } catch (e: Exception) {
              try { pm.getApplicationBanner(pkg) } catch (ex: Exception) { null }
            }
          } else {
            try { pm.getApplicationBanner(pkg) } catch (e: Exception) { null }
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
      a.label.lowercase(Locale.getDefault()).compareTo(b.label.lowercase(Locale.getDefault()))
    }
  }

  override val data: Flow<List<AppInfo>> = callbackFlow {
    // Emit initial apps
    trySend(loadApps())

    val receiver = object : android.content.BroadcastReceiver() {
      override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        android.util.Log.d("TvLauncher", "Package broadcast received action=$action")
        if (action == Intent.ACTION_PACKAGE_ADDED || 
            action == Intent.ACTION_PACKAGE_REMOVED || 
            action == Intent.ACTION_PACKAGE_REPLACED) {
          launch(Dispatchers.IO) {
            trySend(loadApps())
          }
        }
      }
    }

    val filter = android.content.IntentFilter().apply {
      addAction(Intent.ACTION_PACKAGE_ADDED)
      addAction(Intent.ACTION_PACKAGE_REMOVED)
      addAction(Intent.ACTION_PACKAGE_REPLACED)
      addDataScheme("package")
    }

    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
    } else {
      context.registerReceiver(receiver, filter)
    }

    awaitClose {
      try {
        context.unregisterReceiver(receiver)
      } catch (e: Exception) {
        // Ignore
      }
    }
  }.flowOn(Dispatchers.IO)

  private val brandColors = mapOf(
    "com.google.android.youtube" to 0xFFFF0000.toInt(),          // YouTube Red
    "com.google.android.youtube.tv" to 0xFFFF0000.toInt(),       // YouTube Red
    "com.google.android.tv" to 0xFF1E88E5.toInt(),               // Google TV Blue
    "com.netflix.mediaclient" to 0xFFE50914.toInt(),             // Netflix Red
    "com.netflix.ninja" to 0xFFE50914.toInt(),                  // Netflix Red (Android TV)
    "com.amazon.amazonvideo.livingroom" to 0xFF00A8E1.toInt(),   // Prime Video Blue
    "com.amazon.avod" to 0xFF00A8E1.toInt(),                     // Prime Video Blue
    "com.spotify.music" to 0xFF1DB954.toInt(),                   // Spotify Green
    "com.spotify.tv.android" to 0xFF1DB954.toInt(),              // Spotify Green (Android TV)
    "com.google.android.videos" to 0xFFE53935.toInt(),           // Play Movies Red
    "com.google.android.play.games" to 0xFF00C853.toInt(),       // Play Games Green
    "com.android.vending" to 0xFFFFFFFF.toInt(),                 // Play Store White
    "com.google.android.apps.photos" to 0xFFFFFFFF.toInt(),      // Photos White
    "com.google.android.music" to 0xFFFF5722.toInt(),            // Play Music Orange
    "com.google.android.youtube.kids" to 0xFFFF5722.toInt(),     // YouTube Kids
    "com.xiaomi.mitv.gallery" to 0xFFFF9800.toInt(),             // Gallery Orange
    "com.android.gallery3d" to 0xFFFF9800.toInt(),               // Gallery Orange
    "com.android.gallery" to 0xFFFF9800.toInt(),                 // Gallery Orange
    "com.hotstar.gb" to 0xFF0F172A.toInt(),                      // Hotstar Dark Blue/Slate
    "com.hotstar" to 0xFF0F172A.toInt(),                         // Hotstar
    "com.disney.disneyplus" to 0xFF001E50.toInt(),               // Disney+ Dark Blue
    "org.xbmc.kodi" to 0xFF17B2E7.toInt(),                       // Kodi Blue
    "com.mxtech.videoplayer.ad" to 0xFF0066FF.toInt(),           // MX Player Blue
    "com.mxtech.videoplayer.pro" to 0xFF0066FF.toInt(),          // MX Player Blue
    "com.plexapp.android" to 0xFFE5A93B.toInt(),                 // Plex Orange
    "com.ted.android.tv" to 0xFFE62B1E.toInt(),                  // TED Red
    "com.vlcplayer.android" to 0xFFFF9800.toInt()                // VLC Orange
  )

  private fun getDominantColorFromDrawable(drawable: Drawable, packageName: String): Int {
    // 1. Check brandColors map first
    val cleanPkg = packageName.trim().lowercase()
    for ((pkg, color) in brandColors) {
      if (cleanPkg.contains(pkg) || pkg.contains(cleanPkg)) {
        return color
      }
    }

    // 2. Dynamic extraction fallback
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
          drawable.setBounds(0, 0, canvas.width, canvas.height)
          drawable.draw(canvas)
          bmp
        }
      }
      if (bitmap == null || bitmap.isRecycled) {
        return getHashColor(packageName)
      }
      
      // Scale to 1x1 to average the pixels
      val scaledBitmap = Bitmap.createScaledBitmap(bitmap, 1, 1, true)
      val color = scaledBitmap.getPixel(0, 0)
      if (scaledBitmap != bitmap) {
        scaledBitmap.recycle()
      }
      createdTempBitmap?.recycle()
      createdTempBitmap = null
      
      // Extract components
      val alpha = AndroidColor.alpha(color)
      if (alpha < 30) {
        return getHashColor(packageName)
      }
      
      val hsv = FloatArray(3)
      AndroidColor.colorToHSV(color, hsv)
      
      // If saturation is too low, it's black/white/grey.
      if (hsv[1] < 0.1f) {
        if (hsv[2] < 0.2f) {
          return 0xFF1F2633.toInt() // Default dark slate
        }
        if (hsv[2] > 0.85f) {
          return 0xFFFFFFFF.toInt() // White
        }
      }
      
      // Boost dark colors to be more visible on a dark background launcher
      if (hsv[2] < 0.25f) {
        hsv[2] = 0.35f
      }
      
      return AndroidColor.HSVToColor(hsv)
    } catch (e: Exception) {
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
}
