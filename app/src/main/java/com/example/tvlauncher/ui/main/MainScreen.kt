package com.example.tvlauncher.ui.main

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.view.KeyEvent
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.example.tvlauncher.R
import com.example.tvlauncher.data.AppFolder
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.DefaultDataRepository
import com.example.tvlauncher.data.GitHubApkApp
import com.example.tvlauncher.data.PrivateDnsManager
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.theme.*
import com.example.tvlauncher.ui.main.components.LightweightSettingsButton
import com.example.tvlauncher.ui.main.components.OledScreensaverOverlay
import com.example.tvlauncher.ui.main.components.SettingsStatusStrip
import com.example.tvlauncher.ui.main.components.aboutAndUpdatesSection
import com.example.tvlauncher.ui.main.components.appsManagementSection
import com.example.tvlauncher.ui.main.components.customFoldersSection
import com.example.tvlauncher.ui.main.components.folderAppsManagementSection
import com.example.tvlauncher.ui.main.components.githubApkAppsSection
import com.example.tvlauncher.ui.main.components.languageSettingsSection
import com.example.tvlauncher.ui.main.components.privateDnsSettingsSection
import com.example.tvlauncher.ui.main.components.screensaverFolderSection
import com.example.tvlauncher.ui.main.components.screensaverSubMenuSection
import com.example.tvlauncher.ui.main.components.settingsMainCategoryMenu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class ThemeColors(
  val startColor: Color,
  val endColor: Color,
  val glow1: Color,
  val glow2: Color
)

val ThemesMap = mapOf(
  "obsidian" to ThemeColors(
    startColor = Color(0xFF0A0E17),
    endColor = Color(0xFF05070A),
    glow1 = Color(0x0C00E5FF),
    glow2 = Color(0x0C2979FF)
  ),
  "midnight" to ThemeColors(
    startColor = Color(0xFF0D1B2A),
    endColor = Color(0xFF010811),
    glow1 = Color(0x0C2979FF),
    glow2 = Color(0x0C4F46E5)
  ),
  "emerald" to ThemeColors(
    startColor = Color(0xFF062217),
    endColor = Color(0xFF020E0A),
    glow1 = Color(0x0C00E676),
    glow2 = Color(0x0C00B0FF)
  ),
  "sunset" to ThemeColors(
    startColor = Color(0xFF1E0A2B),
    endColor = Color(0xFF0D0214),
    glow1 = Color(0x0CD500F9),
    glow2 = Color(0x0CFF1744)
  ),
  "crimson" to ThemeColors(
    startColor = Color(0xFF2B0A0A),
    endColor = Color(0xFF140202),
    glow1 = Color(0x0CFF1744),
    glow2 = Color(0x0CFFEA00)
  )
)

val ColorPickerPresets = listOf(
  Color(0xFF090A0F), Color(0xFF121620), Color(0xFF0A192F), Color(0xFF0D2B45),
  Color(0xFF002D20), Color(0xFF052F17), Color(0xFF202F05), Color(0xFF2F2205),
  Color(0xFF2F1405), Color(0xFF2F0505), Color(0xFF23052F), Color(0xFF12052F),
  Color(0xFF1A0826), Color(0xFF2A0A1A), Color(0xFF1A1D20), Color(0xFF000000)
)

private data class PendingConfirmAction(
  val title: String,
  val message: String,
  val confirmLabel: String,
  val onConfirm: () -> Unit
)

private enum class NetworkKind { WIFI, ETHERNET, CELLULAR, OFFLINE }

private fun readCurrentNetworkKind(context: Context): NetworkKind {
  return runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
      ?: return NetworkKind.OFFLINE
    val network = cm.activeNetwork ?: return NetworkKind.OFFLINE
    val caps = cm.getNetworkCapabilities(network) ?: return NetworkKind.OFFLINE
    when {
      caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
      caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
      caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR
      else -> NetworkKind.OFFLINE
    }
  }.getOrDefault(NetworkKind.OFFLINE)
}

@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(DefaultDataRepository(context), context) }
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
  val isEnglish = appLanguage == "en"

  // Dynamic BroadcastReceiver to detect USB media connection
  DisposableEffect(Unit) {
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action
        if (Intent.ACTION_MEDIA_MOUNTED == action || "android.hardware.usb.action.USB_DEVICE_ATTACHED" == action) {
          viewModel.setUsbMounted(true)
        }
      }
    }

    val mediaFilter = IntentFilter().apply {
      addAction(Intent.ACTION_MEDIA_MOUNTED)
      addDataScheme("file")
    }
    val usbFilter = IntentFilter().apply {
      addAction("android.hardware.usb.action.USB_DEVICE_ATTACHED")
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(receiver, mediaFilter, Context.RECEIVER_EXPORTED)
      context.registerReceiver(receiver, usbFilter, Context.RECEIVER_EXPORTED)
    } else {
      context.registerReceiver(receiver, mediaFilter)
      context.registerReceiver(receiver, usbFilter)
    }

    onDispose {
      try {
        context.unregisterReceiver(receiver)
      } catch (_: Exception) {}
    }
  }

  // Render USB Connection Popup Dialog (bilingual + crisp D-pad focus)
  val showUsbDialog by viewModel.showUsbDialog.collectAsStateWithLifecycle()
  if (showUsbDialog) {
    val openBtnFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
      delay(120)
      runCatching { openBtnFocus.requestFocus() }
    }
    AlertDialog(
      onDismissRequest = { viewModel.dismissUsbDialog() },
      title = {
        Text(
          text = if (isEnglish) "USB Drive Detected" else "USB Sürücüsü Algılandı",
          color = TextPrimary,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          text = if (isEnglish) {
            "A USB storage device was connected. Would you like to open the media or file manager?"
          } else {
            "Bir USB bellek bağlandı. Medya veya dosya yöneticisi uygulamasını açmak ister misiniz?"
          },
          color = TextSecondary
        )
      },
      confirmButton = {
        var isFoc by remember { mutableStateOf(false) }
        Button(
          onClick = { viewModel.launchMediaManager(context) },
          modifier = Modifier
            .focusRequester(openBtnFocus)
            .onFocusChanged { isFoc = it.isFocused },
          colors = ButtonDefaults.buttonColors(
            containerColor = if (isFoc) FocusRingWhite else AccentCyan,
            contentColor = BgStart
          ),
          border = BorderStroke(if (isFoc) 2.5.dp else 1.dp, if (isFoc) AccentCyan else Color.Transparent)
        ) {
          Text(text = if (isEnglish) "Open" else "Aç", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        var isFoc by remember { mutableStateOf(false) }
        OutlinedButton(
          onClick = { viewModel.dismissUsbDialog() },
          modifier = Modifier.onFocusChanged { isFoc = it.isFocused },
          border = BorderStroke(if (isFoc) 2.5.dp else 1.dp, if (isFoc) FocusRingWhite else Color(0x33FFFFFF)),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isFoc) CardBgFocused else Color.Transparent,
            contentColor = if (isFoc) AccentCyan else TextPrimary
          )
        ) {
          Text(text = if (isEnglish) "Close" else "Kapat", fontWeight = FontWeight.Bold)
        }
      },
      containerColor = Color(0xF5080B11),
      shape = RoundedCornerShape(16.dp)
    )
  }

  when (state) {
    MainScreenUiState.Loading -> {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(colors = listOf(BgStart, BgEnd))),
        contentAlignment = Alignment.Center
      ) {
        CircularProgressIndicator(color = AccentCyan)
      }
    }
    is MainScreenUiState.Success -> {
      MainScreen(
        data = (state as MainScreenUiState.Success).data,
        viewModel = viewModel,
        modifier = modifier
      )
    }
    is MainScreenUiState.Error -> {
      val retryFocus = remember { FocusRequester() }
      LaunchedEffect(Unit) {
        delay(150)
        runCatching { retryFocus.requestFocus() }
      }
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(colors = listOf(BgStart, BgEnd)))
          .safeDrawingPadding()
          .padding(32.dp),
        contentAlignment = Alignment.Center
      ) {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = Color(0xF2080B11),
          border = BorderStroke(1.5.dp, DangerRedBright.copy(alpha = 0.7f)),
          modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(0.92f)
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            Text(
              text = if (isEnglish) "Failed to Load Apps" else "Uygulamalar Yüklenemedi",
              color = DangerRedBright,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center
            )
            Text(
              text = (state as MainScreenUiState.Error).throwable.message
                ?: if (isEnglish) "An unexpected error occurred." else "Beklenmeyen bir hata oluştu.",
              color = TextPrimary,
              style = MaterialTheme.typography.bodyMedium,
              textAlign = TextAlign.Center
            )
            var isRetryFoc by remember { mutableStateOf(false) }
            Surface(
              onClick = { viewModel.retryLoadApps() },
              modifier = Modifier
                .focusRequester(retryFocus)
                .onFocusChanged { isRetryFoc = it.isFocused },
              shape = RoundedCornerShape(10.dp),
              color = if (isRetryFoc) FocusRingWhite else AccentCyan,
              border = BorderStroke(if (isRetryFoc) 2.5.dp else 1.dp, if (isRetryFoc) AccentCyan else Color.Transparent)
            ) {
              Text(
                text = if (isEnglish) "↻ Retry" else "↻ Tekrar Dene",
                color = BgStart,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun MainScreen(
  data: List<AppInfo>,
  viewModel: MainScreenViewModel,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val configuration = LocalConfiguration.current
  val screenWidthDp = configuration.screenWidthDp
  val scope = rememberCoroutineScope()

  val gridColumns by viewModel.gridColumns.collectAsStateWithLifecycle()
  val sortType by viewModel.sortType.collectAsStateWithLifecycle()
  val backgroundType by viewModel.backgroundType.collectAsStateWithLifecycle()
  val presetTheme by viewModel.presetTheme.collectAsStateWithLifecycle()
  val customImageUri by viewModel.customImageUri.collectAsStateWithLifecycle()
  val customBgVersion by viewModel.customBgVersion.collectAsStateWithLifecycle()
  val customBgStart by viewModel.customBgStart.collectAsStateWithLifecycle()
  val customBgEnd by viewModel.customBgEnd.collectAsStateWithLifecycle()
  val hiddenApps by viewModel.hiddenApps.collectAsStateWithLifecycle()
  val allAppsList by viewModel.allAppsList.collectAsStateWithLifecycle()
  val showInputsDialog by viewModel.showInputsDialog.collectAsStateWithLifecycle()
  val tvInputs by viewModel.tvInputs.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val isDefaultLauncher by viewModel.isDefaultLauncherState.collectAsStateWithLifecycle()
  val customBitmap by viewModel.customBgBitmap.collectAsStateWithLifecycle()
  val iconSizeSetting by viewModel.iconSizeSetting.collectAsStateWithLifecycle()
  val screensaverTimeoutMin by viewModel.screensaverTimeoutMin.collectAsStateWithLifecycle()
  val screensaverFolder by viewModel.screensaverFolder.collectAsStateWithLifecycle()
  val appLanguage by viewModel.appLanguage.collectAsStateWithLifecycle()
  val isEnglish = appLanguage == "en"
  val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
  val availableRelease by viewModel.availableRelease.collectAsStateWithLifecycle()
  val updateStatusMessage by viewModel.updateStatusMessage.collectAsStateWithLifecycle()
  val isBrowserRemoved by viewModel.isBrowserRemoved.collectAsStateWithLifecycle()
  val isFileManagerRemoved by viewModel.isFileManagerRemoved.collectAsStateWithLifecycle()
  val isScreensaverRemoved by viewModel.isScreensaverRemoved.collectAsStateWithLifecycle()
  val isMediaViewerInstalled by viewModel.isMediaViewerInstalled.collectAsStateWithLifecycle()
  val mediaViewerStatus by viewModel.mediaViewerStatus.collectAsStateWithLifecycle()
  val mediaViewerPromptDismissed by viewModel.mediaViewerPromptDismissed.collectAsStateWithLifecycle()
  val githubApps by viewModel.githubApps.collectAsStateWithLifecycle()
  val isLoadingGithubApps by viewModel.isLoadingGithubApps.collectAsStateWithLifecycle()
  val githubAppsStatus by viewModel.githubAppsStatus.collectAsStateWithLifecycle()
  val downloadingGithubRepo by viewModel.downloadingGithubRepo.collectAsStateWithLifecycle()
  val homeIntentCounter by viewModel.homeIntentCounter.collectAsStateWithLifecycle()
  val customFolders by viewModel.customFolders.collectAsStateWithLifecycle()
  val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
  val remoteBatteryPercent by viewModel.remoteBatteryPercent.collectAsStateWithLifecycle()
  val remoteDeviceName by viewModel.remoteDeviceName.collectAsStateWithLifecycle()
  val isLiveTvDevice = viewModel.isLiveTvDevice

  var updateBannerDismissed by remember { mutableStateOf(false) }
  var showSearchBar by remember { mutableStateOf(false) }
  var googleQuery by remember { mutableStateOf("") }
  var pendingConfirmAction by remember { mutableStateOf<PendingConfirmAction?>(null) }
  var folderAssignTargetApp by remember { mutableStateOf<AppInfo?>(null) }

  // Responsive grid columns & TV overscan safe margins
  val isCompactScreen = screenWidthDp < 600
  val isWideTvLayout = isLiveTvDevice || screenWidthDp >= 900
  val effectiveColumns = remember(screenWidthDp, gridColumns) {
    when {
      screenWidthDp < 500 -> 3
      screenWidthDp < 720 -> 4
      screenWidthDp < 960 -> minOf(gridColumns, 6).coerceAtLeast(3)
      else -> gridColumns.coerceIn(5, 11)
    }
  }
  val outerHorizontalPadding = if (isWideTvLayout) 36.dp else 16.dp
  val outerVerticalPadding = if (isWideTvLayout) 20.dp else 12.dp

  // Effective app card sizing driven by user's iconSizeSetting on BOTH Favorites & Main Grid
  val gridCardHeight = remember(iconSizeSetting, isCompactScreen) {
    when (iconSizeSetting) {
      "small" -> if (isCompactScreen) 56.dp else 64.dp
      "large" -> if (isCompactScreen) 82.dp else 94.dp
      "extra_large" -> if (isCompactScreen) 96.dp else 110.dp
      else -> if (isCompactScreen) 68.dp else 78.dp
    }
  }
  val iconFillFraction = remember(iconSizeSetting) {
    when (iconSizeSetting) {
      "small" -> 0.50f
      "large" -> 0.74f
      "extra_large" -> 0.84f
      else -> 0.62f
    }
  }
  val favCardWidth = remember(iconSizeSetting, isCompactScreen) {
    when (iconSizeSetting) {
      "small" -> if (isCompactScreen) 96.dp else 112.dp
      "large" -> if (isCompactScreen) 138.dp else 162.dp
      "extra_large" -> if (isCompactScreen) 156.dp else 188.dp
      else -> if (isCompactScreen) 116.dp else 136.dp
    }
  }

  // One-shot non-blocking startup update notification check
  LaunchedEffect(Unit) {
    viewModel.checkForUpdatesSilently(context)
  }

  // System status indicators: Network, Private DNS (DoT), USB mounted
  var networkKind by remember { mutableStateOf(readCurrentNetworkKind(context)) }
  var isPrivateDnsActive by remember { mutableStateOf(false) }
  var hasUsbStorage by remember { mutableStateOf(false) }

  DisposableEffect(Unit) {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    val callback = object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        networkKind = readCurrentNetworkKind(context)
      }
      override fun onLost(network: Network) {
        networkKind = readCurrentNetworkKind(context)
      }
      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
        networkKind = readCurrentNetworkKind(context)
      }
    }
    runCatching { cm?.registerDefaultNetworkCallback(callback) }
    onDispose {
      runCatching { cm?.unregisterNetworkCallback(callback) }
    }
  }

  var isSortEditMode by remember { mutableStateOf(false) }
  var movingAppPackageName by remember { mutableStateOf<String?>(null) }
  var showLauncherSettingsDialog by remember { mutableStateOf(false) }
  var initialSettingsSection by remember { mutableStateOf("main") }
  var selectedApp by remember { mutableStateOf<AppInfo?>(null) }
  var showOptionsDialog by remember { mutableStateOf(false) }
  var showPhotoChooserDialog by remember { mutableStateOf(false) }
  var photoChooserApps by remember { mutableStateOf<List<ChooserApp>>(emptyList()) }
  var resumeTrigger by remember { mutableStateOf(0) }
  var isAppInForeground by remember { mutableStateOf(true) }

  val firstAppFocusRequester = remember { FocusRequester() }
  val topBarFocusRequester = remember { FocusRequester() }
  val bannerFocusRequester = remember { FocusRequester() }
  val updateBannerFocusRequester = remember { FocusRequester() }
  val folderRowFocusRequester = remember { FocusRequester() }
  val searchFieldFocusRequester = remember { FocusRequester() }

  var showDefaultPromptDialog by remember { mutableStateOf(false) }
  var showMirroringHelpDialog by remember { mutableStateOf(false) }
  var favoriteToggleTrigger by remember { mutableStateOf(0) }
  var showScreensaver by remember { mutableStateOf(false) }

  // Non-reactive timestamp holder so every keypress/touch NEVER recomposes MainScreen
  val lastInteractionMs = remember { AtomicLong(System.currentTimeMillis()) }

  // Refresh Private DNS, USB & Bluetooth remote battery when Settings opens or activity resumes
  LaunchedEffect(resumeTrigger, showLauncherSettingsDialog) {
    if (showLauncherSettingsDialog) {
      viewModel.refreshRemoteBattery()
    }
    val (dnsActive, usbPresent) = withContext(Dispatchers.IO) {
      val dnsSt = runCatching { PrivateDnsManager.readState(context) }.getOrNull()
      val active = dnsSt != null && dnsSt.mode == PrivateDnsManager.MODE_HOSTNAME && dnsSt.specifier.isNotBlank()
      val usb = runCatching { ScreensaverMediaLoader.getStorageRoots().size > 1 }.getOrDefault(false)
      active to usb
    }
    isPrivateDnsActive = dnsActive
    hasUsbStorage = usbPresent
    networkKind = readCurrentNetworkKind(context)
  }

  // Lightweight Screensaver inactivity watcher — pauses when app is in background
  LaunchedEffect(screensaverTimeoutMin, isAppInForeground, showScreensaver) {
    if (screensaverTimeoutMin > 0 && isAppInForeground && !showScreensaver) {
      val targetIdleMs = screensaverTimeoutMin * 60_000L
      while (isAppInForeground && !showScreensaver) {
        val elapsed = System.currentTimeMillis() - lastInteractionMs.get()
        val remaining = targetIdleMs - elapsed
        if (remaining <= 0L) {
          showScreensaver = true
          break
        }
        delay(remaining.coerceIn(1_000L, 15_000L))
      }
    }
  }

  // Observe HOME intent signal to close open drawers/dialogs/screensaver and return focus home
  LaunchedEffect(homeIntentCounter) {
    if (homeIntentCounter > 0L) {
      showScreensaver = false
      showLauncherSettingsDialog = false
      showOptionsDialog = false
      selectedApp = null
      showMirroringHelpDialog = false
      showPhotoChooserDialog = false
      folderAssignTargetApp = null
      pendingConfirmAction = null
      isSortEditMode = false
      movingAppPackageName = null
      if (showSearchBar || googleQuery.isNotBlank()) {
        showSearchBar = false
        googleQuery = ""
      }
      viewModel.dismissInputsDialog()
      lastInteractionMs.set(System.currentTimeMillis())
      delay(120)
      runCatching { firstAppFocusRequester.requestFocus() }
    }
  }

  var isClickEnabled by remember { mutableStateOf(false) }
  LaunchedEffect(showOptionsDialog, showInputsDialog, showLauncherSettingsDialog, showScreensaver) {
    isClickEnabled = false
    delay(350) // Cooldown to block ghost clicks across overlay transitions
    isClickEnabled = true
  }

  LaunchedEffect(isDefaultLauncher) {
    if (!isDefaultLauncher) {
      showDefaultPromptDialog = true
    } else {
      showDefaultPromptDialog = false
    }
  }

  LaunchedEffect(showPhotoChooserDialog) {
    if (!showPhotoChooserDialog && showLauncherSettingsDialog) {
      resumeTrigger++
    }
  }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> {
          isAppInForeground = true
          lastInteractionMs.set(System.currentTimeMillis())
          viewModel.checkDefaultLauncher()
          resumeTrigger++
        }
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
          isAppInForeground = false
        }
        else -> {}
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  val isUpdateBannerVisible = availableRelease?.isUpdateAvailable == true && !updateBannerDismissed
  val isAnyOverlayOpen = showLauncherSettingsDialog ||
    showInputsDialog ||
    showOptionsDialog ||
    showMirroringHelpDialog ||
    showScreensaver ||
    folderAssignTargetApp != null ||
    pendingConfirmAction != null

  LaunchedEffect(
    isSortEditMode,
    showLauncherSettingsDialog,
    showInputsDialog,
    showScreensaver,
    favoriteToggleTrigger,
    isDefaultLauncher,
    backgroundType,
    customBitmap,
    resumeTrigger
  ) {
    delay(200)
    // Skip resetting focus while user is actively moving an app card in sort mode
    if (!isAnyOverlayOpen && movingAppPackageName == null && !showSearchBar) {
      val targetRequester = when {
        !isDefaultLauncher -> bannerFocusRequester
        else -> firstAppFocusRequester
      }
      runCatching { targetRequester.requestFocus() }

      if (targetRequester == firstAppFocusRequester) {
        delay(100)
        runCatching { targetRequester.requestFocus() }.onFailure {
          runCatching { topBarFocusRequester.requestFocus() }
        }
      }
    }
  }

  BackHandler(enabled = true) {
    when {
      pendingConfirmAction != null -> pendingConfirmAction = null
      folderAssignTargetApp != null -> folderAssignTargetApp = null
      showScreensaver -> {
        showScreensaver = false
        lastInteractionMs.set(System.currentTimeMillis())
      }
      showSearchBar -> {
        showSearchBar = false
        googleQuery = ""
      }
      isSortEditMode -> {
        isSortEditMode = false
        movingAppPackageName = null
      }
      showInputsDialog -> viewModel.dismissInputsDialog()
      showLauncherSettingsDialog -> showLauncherSettingsDialog = false
      showMirroringHelpDialog -> showMirroringHelpDialog = false
      else -> {
        // Consume back press to keep user on home screen
      }
    }
  }

  // Real-time clock & date aligned to minute boundary (zero 15s drift)
  var currentTime by remember { mutableStateOf("") }
  var currentDate by remember { mutableStateOf("") }
  LaunchedEffect(appLanguage) {
    val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    val dateLocale = if (appLanguage == "en") Locale.ENGLISH else Locale.forLanguageTag("tr")
    val dateFormatter = SimpleDateFormat("dd MMMM yyyy, EEEE", dateLocale)
    while (true) {
      val calendar = Calendar.getInstance()
      currentTime = timeFormatter.format(calendar.time)
      currentDate = dateFormatter.format(calendar.time)
      val msIntoMinute = calendar.get(Calendar.SECOND) * 1000L + calendar.get(Calendar.MILLISECOND)
      val waitMs = (60_000L - msIntoMinute + 50L).coerceIn(1_000L, 60_050L)
      delay(waitMs)
    }
  }

  // Filter apps only by active custom folder (Google Search bar does NOT filter home apps)
  val activeFolder = remember(customFolders, selectedFolderId) {
    if (selectedFolderId == null) null else customFolders.firstOrNull { it.id == selectedFolderId }
  }
  val displayedApps = remember(data, activeFolder) {
    if (activeFolder == null) {
      data
    } else {
      val allowed = activeFolder.packageNames.toSet()
      data.filter { allowed.contains(it.packageName) }
    }
  }

  val favoritesList = remember(displayedApps, favorites, activeFolder) {
    if (activeFolder != null) emptyList()
    else displayedApps.filter { favorites.contains(it.packageName) }
  }

  val currentTheme = remember(presetTheme, backgroundType, customBgStart, customBgEnd) {
    if (backgroundType == "custom_color") {
      try {
        ThemeColors(
          startColor = Color(android.graphics.Color.parseColor(customBgStart)),
          endColor = Color(android.graphics.Color.parseColor(customBgEnd)),
          glow1 = Color(0x0C00E5FF),
          glow2 = Color(0x0C2979FF)
        )
      } catch (_: Exception) {
        ThemesMap["obsidian"]!!
      }
    } else {
      ThemesMap[presetTheme] ?: ThemesMap["obsidian"]!!
    }
  }

  // Key wallpaper loader on customImageUri, customBgVersion AND backgroundType so 2nd wallpaper pick reloads cleanly
  LaunchedEffect(customImageUri, customBgVersion, backgroundType) {
    if (backgroundType == "custom_image") {
      viewModel.loadCustomBackground(context, customImageUri)
    }
  }

  // RoleManager launcher for native Android 10+ Set as Default Home dialog
  val roleHomeLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) {
    viewModel.checkDefaultLauncher()
  }

  fun requestRoleOrHomeSettings() {
    val roleIntent = viewModel.getRoleHomeIntent()
    if (roleIntent != null) {
      runCatching { roleHomeLauncher.launch(roleIntent) }
        .onFailure { viewModel.launchHomeSettings(context) }
    } else {
      viewModel.launchHomeSettings(context)
    }
  }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == android.app.Activity.RESULT_OK) {
      val uri = result.data?.data
      if (uri != null) {
        viewModel.copyImageToLocal(context, uri) { localUriStr ->
          if (localUriStr != null) {
            viewModel.setCustomImageUri(localUriStr)
            viewModel.setBackgroundType("custom_image")
          } else {
            Toast.makeText(
              context,
              if (isEnglish) "Could not load photo!" else "Fotoğraf yüklenemedi!",
              Toast.LENGTH_SHORT
            ).show()
          }
        }
      }
    }
  }

  fun openPhotoChooserAsync() {
    scope.launch {
      try {
        val apps = withContext(Dispatchers.IO) { getChooserApps(context) }
        if (apps.isNotEmpty()) {
          photoChooserApps = apps
          showPhotoChooserDialog = true
        } else {
          val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
          }
          val chooser = Intent.createChooser(
            intent,
            if (isEnglish) "Select Photo Picker App" else "Resim Seçici Uygulamayı Seçin"
          )
          photoPickerLauncher.launch(chooser)
        }
      } catch (e: Exception) {
        Toast.makeText(
          context,
          if (isEnglish) "Failed to open photo picker: ${e.localizedMessage}" else "Resim seçici açılamadı: ${e.localizedMessage}",
          Toast.LENGTH_LONG
        ).show()
      }
    }
  }

  val storagePermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { isGranted ->
    if (isGranted) {
      openPhotoChooserAsync()
    } else {
      // Even if legacy media permission is denied, SAF ACTION_GET_CONTENT can still work on modern Android
      Toast.makeText(
        context,
        if (isEnglish) "Storage permission denied. Opening system picker..." else "Depolama izni verilmedi. Sistem seçici açılıyor...",
        Toast.LENGTH_SHORT
      ).show()
      openPhotoChooserAsync()
    }
  }

  fun requestWallpaperPhotoPick() {
    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      Manifest.permission.READ_MEDIA_IMAGES
    } else {
      Manifest.permission.READ_EXTERNAL_STORAGE
    }
    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
      openPhotoChooserAsync()
    } else {
      storagePermissionLauncher.launch(perm)
    }
  }

  val folderPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocumentTree()
  ) { treeUri ->
    if (treeUri != null) {
      try {
        context.contentResolver.takePersistableUriPermission(
          treeUri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
      } catch (_: Exception) {}
      viewModel.setScreensaverFolder(treeUri.toString())
      Toast.makeText(
        context,
        if (isEnglish) "Screensaver folder saved." else "Ekran koruyucu dizini kaydedildi.",
        Toast.LENGTH_SHORT
      ).show()
    }
  }

  val screensaverStoragePermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      resumeTrigger++
      Toast.makeText(
        context,
        if (isEnglish) "Photo access granted." else "Fotoğraf erişim izni verildi.",
        Toast.LENGTH_SHORT
      ).show()
    } else {
      viewModel.launchAllFilesAccessSettings(context)
    }
  }

  // Compute dynamic up/down focus chain targets for Top Bar -> Update Banner -> Default Banner -> Folder Bar -> Apps
  val hasFolderRow = customFolders.isNotEmpty()
  val belowTopBarTarget = when {
    isUpdateBannerVisible -> updateBannerFocusRequester
    !isDefaultLauncher -> bannerFocusRequester
    hasFolderRow -> folderRowFocusRequester
    else -> firstAppFocusRequester
  }
  val aboveFirstRowTarget = when {
    hasFolderRow -> folderRowFocusRequester
    !isDefaultLauncher -> bannerFocusRequester
    isUpdateBannerVisible -> updateBannerFocusRequester
    else -> topBarFocusRequester
  }
  val (networkStatusLabel, networkStatusColor) = when (networkKind) {
    NetworkKind.ETHERNET -> "LAN" to SuccessGreen
    NetworkKind.WIFI -> "Wi-Fi" to AccentCyan
    NetworkKind.CELLULAR -> "4G/5G" to AccentCyan
    NetworkKind.OFFLINE -> (if (isEnglish) "Offline" else "Çevrimdışı") to WarningAmber
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(Unit) {
        awaitPointerEventScope {
          while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            lastInteractionMs.set(System.currentTimeMillis())
          }
        }
      }
      .onPreviewKeyEvent { ev ->
        lastInteractionMs.set(System.currentTimeMillis())
        if (showScreensaver) {
          if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
            showScreensaver = false
          }
          return@onPreviewKeyEvent true
        }
        false
      }
  ) {
    val bitmap = customBitmap
    if (backgroundType == "custom_image" && bitmap != null) {
      Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              0.0f to Color.Black.copy(alpha = 0.55f),
              0.5f to Color.Black.copy(alpha = 0.45f),
              1.0f to Color.Black.copy(alpha = 0.72f)
            )
          )
      )
    } else if (backgroundType == "preset" && presetTheme == "obsidian") {
      Image(
        painter = painterResource(id = R.drawable.bg_default_obsidian),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
      // Subtle centered Dizdar Launcher brand emblem watermark
      Image(
        painter = painterResource(id = R.drawable.ic_launcher),
        contentDescription = null,
        modifier = Modifier
          .size(200.dp)
          .align(Alignment.Center)
          .graphicsLayer { alpha = 0.06f }
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(colors = listOf(currentTheme.startColor, currentTheme.endColor)))
      )
    }

    // Ambient mesh light background overlay
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(currentTheme.glow1, Color.Transparent),
          center = Offset(0f, 0f),
          radius = size.width * 0.4f
        ),
        radius = size.width * 0.4f,
        center = Offset(0f, 0f)
      )
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(currentTheme.glow2, Color.Transparent),
          center = Offset(size.width, size.height),
          radius = size.width * 0.5f
        ),
        radius = size.width * 0.5f,
        center = Offset(size.width, size.height)
      )
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .safeDrawingPadding()
        .padding(horizontal = outerHorizontalPadding, vertical = outerVerticalPadding)
        .focusProperties { canFocus = !isAnyOverlayOpen }
    ) {
      // Top Dashboard Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Left side: Clean Clock & Date (status badges moved into Settings drawer)
        Column(horizontalAlignment = Alignment.Start) {
          Text(
            text = currentTime,
            color = TextPrimary,
            style = MaterialTheme.typography.displaySmall.copy(
              fontSize = if (isCompactScreen) 30.sp else 38.sp,
              fontWeight = FontWeight.Bold,
              shadow = Shadow(
                color = Color.Black.copy(alpha = 0.75f),
                offset = Offset(0f, 2f),
                blurRadius = 6f
              )
            )
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = currentDate,
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall.copy(
              shadow = Shadow(
                color = Color.Black.copy(alpha = 0.75f),
                offset = Offset(0f, 1f),
                blurRadius = 4f
              )
            )
          )
        }

        // Right side: Search, TV Inputs (Live TV only), Launcher Settings, System Settings
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.focusProperties {
            canFocus = !isSortEditMode && !isAnyOverlayOpen
            down = belowTopBarTarget
          }
        ) {
          SearchAppsButton(
            isActive = showSearchBar,
            contentDesc = if (isEnglish) "Search Google" else "Google'da ara",
            onClick = {
              if (isClickEnabled) {
                showSearchBar = !showSearchBar
                if (!showSearchBar) {
                  googleQuery = ""
                }
              }
            },
            modifier = Modifier
              .then(if (!isLiveTvDevice) Modifier.focusRequester(topBarFocusRequester) else Modifier)
              .focusProperties { canFocus = !isAnyOverlayOpen }
          )

          if (isLiveTvDevice) {
            InputsButton(
              contentDesc = if (isEnglish) "TV input sources" else "TV giriş kaynakları",
              onInputsClick = { viewModel.openInputsDialog(context) },
              modifier = Modifier
                .focusRequester(topBarFocusRequester)
                .focusProperties { canFocus = !isAnyOverlayOpen }
            )
          }

          LauncherSettingsButton(
            contentDesc = if (isEnglish) "Launcher settings" else "Launcher ayarları",
            onSettingsClick = {
              if (isClickEnabled) {
                initialSettingsSection = "main"
                showLauncherSettingsDialog = true
              }
            },
            modifier = Modifier.focusProperties { canFocus = !isAnyOverlayOpen }
          )

          SettingsButton(
            contentDesc = if (isEnglish) "System settings" else "Sistem ayarları",
            onSettingsClick = { viewModel.launchSettings(context) },
            modifier = Modifier.focusProperties { canFocus = !isAnyOverlayOpen }
          )
        }
      }

      // Lightweight Collapsible Google Search Bar -> opens query in Dizdar Browser
      if (showSearchBar) {
        LaunchedEffect(Unit) {
          delay(80)
          runCatching { searchFieldFocusRequester.requestFocus() }
        }
        fun submitGoogleSearch() {
          val q = googleQuery.trim()
          if (q.isNotEmpty()) {
            viewModel.searchInDizdarBrowser(q)
            googleQuery = ""
            showSearchBar = false
          }
        }
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(
            value = googleQuery,
            onValueChange = { googleQuery = it },
            placeholder = {
              Text(
                text = if (isEnglish) "Search Google or enter URL..." else "Google'da ara veya web adresi yaz...",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
              )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
              onSearch = { submitGoogleSearch() },
              onDone = { submitGoogleSearch() }
            ),
            colors = OutlinedTextFieldDefaults.colors(
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
              focusedContainerColor = Color(0xCC0D1322),
              unfocusedContainerColor = Color(0x990D1322),
              focusedBorderColor = AccentCyan,
              unfocusedBorderColor = Color(0x44FFFFFF)
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
              .weight(1f)
              .focusRequester(searchFieldFocusRequester)
              .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                  (ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER ||
                    ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                ) {
                  submitGoogleSearch()
                  true
                } else {
                  false
                }
              }
          )
          var isGoFoc by remember { mutableStateOf(false) }
          val searchBtnLabel = if (isEnglish) "Search" else "Ara"
          Surface(
            onClick = { submitGoogleSearch() },
            modifier = Modifier
              .semantics { contentDescription = if (isEnglish) "Search Google" else "Google'da ara" }
              .onFocusChanged { isGoFoc = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            color = if (isGoFoc) FocusRingWhite else AccentCyan,
            border = BorderStroke(
              width = if (isGoFoc) 2.5.dp else 1.dp,
              color = if (isGoFoc) AccentCyan else Color.Transparent
            )
          ) {
            Text(
              text = searchBtnLabel,
              color = BgStart,
              fontWeight = FontWeight.Black,
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
          }
          var isClearFoc by remember { mutableStateOf(false) }
          val clearDesc = if (isEnglish) "Close search" else "Aramayı kapat"
          Surface(
            onClick = {
              googleQuery = ""
              showSearchBar = false
            },
            modifier = Modifier
              .semantics { contentDescription = clearDesc }
              .onFocusChanged { isClearFoc = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            color = if (isClearFoc) AccentCyan else SurfaceGlass,
            border = BorderStroke(
              width = if (isClearFoc) 2.5.dp else 1.dp,
              color = if (isClearFoc) FocusRingWhite else Color(0x33FFFFFF)
            )
          ) {
            Text(
              text = "✕",
              color = if (isClearFoc) BgStart else TextPrimary,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            )
          }
        }
      }

      // Update Available Notification Banner (D-pad reachable via updateBannerFocusRequester)
      val updateRel = availableRelease
      if (updateRel != null && updateRel.isUpdateAvailable && !updateBannerDismissed) {
        var isUpdateBtnFocused by remember { mutableStateOf(false) }
        var isDismissBtnFocused by remember { mutableStateOf(false) }
        val dismissUpdateDesc = if (isEnglish) "Dismiss update notice" else "Güncelleme bildirimini kapat"
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
          shape = RoundedCornerShape(12.dp),
          color = Color(0x2800E5FF),
          border = BorderStroke(1.5.dp, AccentCyan)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
              Text(
                text = if (isEnglish) {
                  "New Dizdar Launcher Update: v${updateRel.versionName}"
                } else {
                  "Yeni Dizdar Launcher Güncellemesi: v${updateRel.versionName}"
                },
                color = AccentCyan,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
              )
              if (!updateStatusMessage.isNullOrBlank()) {
                Text(
                  text = updateStatusMessage ?: "",
                  color = TextPrimary,
                  style = MaterialTheme.typography.labelSmall
                )
              }
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.focusProperties {
                up = topBarFocusRequester
                down = when {
                  !isDefaultLauncher -> bannerFocusRequester
                  hasFolderRow -> folderRowFocusRequester
                  else -> firstAppFocusRequester
                }
              }
            ) {
              Surface(
                onClick = { viewModel.downloadAndInstallUpdate(context) },
                modifier = Modifier
                  .focusRequester(updateBannerFocusRequester)
                  .onFocusChanged { isUpdateBtnFocused = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = if (isUpdateBtnFocused) FocusRingWhite else AccentCyan,
                border = BorderStroke(
                  width = if (isUpdateBtnFocused) 2.5.dp else 1.dp,
                  color = if (isUpdateBtnFocused) AccentCyan else Color.Transparent
                )
              ) {
                Text(
                  text = if (isEnglish) "Download & Install" else "İndir & Kur",
                  color = BgStart,
                  fontWeight = FontWeight.Black,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
              }
              Surface(
                onClick = { updateBannerDismissed = true },
                modifier = Modifier
                  .semantics { contentDescription = dismissUpdateDesc }
                  .onFocusChanged { isDismissBtnFocused = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = if (isDismissBtnFocused) CardBgFocused else SurfaceGlass,
                border = BorderStroke(
                  width = if (isDismissBtnFocused) 2.5.dp else 1.dp,
                  color = if (isDismissBtnFocused) FocusRingWhite else Color(0x33FFFFFF)
                )
              ) {
                Text(
                  text = "✕",
                  color = TextPrimary,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                )
              }
            }
          }
        }
      }

      // Default Launcher Warning Banner (single clickable surface — no nested focus stop, bilingual)
      if (!isDefaultLauncher) {
        var isBannerFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = { viewModel.launchAccessibilitySettings(context) },
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .focusRequester(bannerFocusRequester)
            .onFocusChanged { isBannerFocused = it.isFocused }
            .focusProperties {
              down = if (hasFolderRow) folderRowFocusRequester else firstAppFocusRequester
              up = if (isUpdateBannerVisible) updateBannerFocusRequester else topBarFocusRequester
              canFocus = !isAnyOverlayOpen
            },
          shape = RoundedCornerShape(12.dp),
          color = if (isBannerFocused) Color(0x33FF9100) else Color(0x1EFFF3E0),
          border = BorderStroke(
            width = if (isBannerFocused) 2.5.dp else 1.dp,
            color = if (isBannerFocused) FocusRingWhite else Color(0x55FF9100)
          )
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f).padding(end = 10.dp)
            ) {
              Box(
                modifier = Modifier
                  .size(24.dp)
                  .background(Color(0xFFFF9100), CircleShape),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = "!",
                  color = Color.Black,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp
                )
              }
              Spacer(modifier = Modifier.width(12.dp))
              Column {
                Text(
                  text = if (isEnglish) {
                    "Dizdar Launcher Is Not Default Home"
                  } else {
                    "Dizdar Launcher Varsayılan Ana Ekran Değil"
                  },
                  color = WarningAmber,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.bodyMedium
                )
                Text(
                  text = if (isEnglish) {
                    "Enable Accessibility service so pressing Home always returns to this screen."
                  } else {
                    "Home tuşuna basınca bu ekranın kalması için Erişilebilirlik iznini açın."
                  },
                  color = TextSecondary,
                  style = MaterialTheme.typography.bodySmall
                )
              }
            }
            // Non-clickable visual CTA pill inside clickable banner Surface (prevents duplicate D-pad focus)
            Box(
              modifier = Modifier
                .background(
                  color = if (isBannerFocused) AccentCyan else Color(0x26FFFFFF),
                  shape = RoundedCornerShape(8.dp)
                )
                .border(
                  width = 1.dp,
                  color = if (isBannerFocused) FocusRingWhite else Color(0x44FFFFFF),
                  shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = if (isEnglish) "Set as Default" else "Varsayılan Yap",
                color = if (isBannerFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
              )
            }
          }
        }
      }

      // Minimal Custom Folder Chip Row (shown ONLY when user has created at least 1 custom folder)
      if (hasFolderRow) {
        val aboveFoldersTarget = when {
          !isDefaultLauncher -> bannerFocusRequester
          isUpdateBannerVisible -> updateBannerFocusRequester
          else -> topBarFocusRequester
        }
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(vertical = 4.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .focusProperties {
              up = aboveFoldersTarget
              down = firstAppFocusRequester
              canFocus = !isAnyOverlayOpen
            }
        ) {
          item(key = "folder_chip_all") {
            val isAllSelected = selectedFolderId == null
            var isFoc by remember { mutableStateOf(false) }
            val allLabel = if (isEnglish) "All" else "Tümü"
            val allDesc = if (isEnglish) "Show all apps" else "Tüm uygulamaları göster"
            Surface(
              onClick = { viewModel.selectFolder(null) },
              modifier = Modifier
                .focusRequester(folderRowFocusRequester)
                .semantics { contentDescription = allDesc }
                .onFocusChanged { isFoc = it.isFocused },
              shape = RoundedCornerShape(20.dp),
              color = when {
                isFoc -> AccentCyan
                isAllSelected -> Color(0x3800E5FF)
                else -> Color(0x880B101E)
              },
              border = BorderStroke(
                width = if (isFoc) 2.5.dp else if (isAllSelected) 1.5.dp else 1.dp,
                color = when {
                  isFoc -> FocusRingWhite
                  isAllSelected -> AccentCyan
                  else -> Color(0x33FFFFFF)
                }
              )
            ) {
              Text(
                text = allLabel,
                color = if (isFoc) BgStart else if (isAllSelected) AccentCyan else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
              )
            }
          }

          items(customFolders.size, key = { "folder_chip_${customFolders[it].id}" }) { idx ->
            val folder = customFolders[idx]
            val isSelected = selectedFolderId == folder.id
            var isFoc by remember { mutableStateOf(false) }
            val chipDesc = if (isEnglish) "Folder ${folder.name}" else "${folder.name} klasörü"
            Surface(
              onClick = { viewModel.selectFolder(folder.id) },
              modifier = Modifier
                .semantics { contentDescription = chipDesc }
                .onFocusChanged { isFoc = it.isFocused },
              shape = RoundedCornerShape(20.dp),
              color = when {
                isFoc -> AccentCyan
                isSelected -> Color(0x3800E5FF)
                else -> Color(0x880B101E)
              },
              border = BorderStroke(
                width = if (isFoc) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                color = when {
                  isFoc -> FocusRingWhite
                  isSelected -> AccentCyan
                  else -> Color(0x33FFFFFF)
                }
              )
            ) {
              Text(
                text = "📁 ${folder.name}",
                color = if (isFoc) BgStart else if (isSelected) AccentCyan else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
              )
            }
          }
        }
      }

      if (displayedApps.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Text(
              text = if (activeFolder != null) {
                if (isEnglish) "No apps in \"${activeFolder.name}\" yet." else "\"${activeFolder.name}\" klasöründe henüz uygulama yok."
              } else {
                if (isEnglish) "No installed apps found." else "Yüklü uygulama bulunamadı."
              },
              color = TextSecondary,
              style = MaterialTheme.typography.bodyLarge
            )
            if (activeFolder != null) {
              var isShowAllFoc by remember { mutableStateOf(false) }
              Surface(
                onClick = { viewModel.selectFolder(null) },
                modifier = Modifier.onFocusChanged { isShowAllFoc = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = if (isShowAllFoc) FocusRingWhite else AccentCyan
              ) {
                Text(
                  text = if (isEnglish) "Show All Apps" else "Tüm Uygulamaları Göster",
                  color = BgStart,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.labelLarge,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
              }
            }
          }
        }
      } else {
        // Dynamically configured Responsive Grid of App Cards
        LazyVerticalGrid(
          columns = GridCells.Fixed(effectiveColumns),
          contentPadding = PaddingValues(top = 4.dp, bottom = 18.dp, start = 2.dp, end = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
          // 1. Favorites Row Section
          if (favoritesList.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 4.dp, start = 4.dp, top = 4.dp)
              ) {
                Box(
                  modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .background(AccentCyan, RoundedCornerShape(1.5.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (isEnglish) "FAVORITE APPS" else "FAVORİ UYGULAMALARIM",
                  color = AccentCyan,
                  style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Black,
                    shadow = Shadow(
                      color = Color.Black.copy(alpha = 0.7f),
                      offset = Offset(0f, 1f),
                      blurRadius = 4f
                    )
                  )
                )
              }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                items(favoritesList.size, key = { "fav_${favoritesList[it].packageName}" }) { index ->
                  val app = favoritesList[index]
                  val fallbackFavRequester = remember { FocusRequester() }
                  val favFocusRequester = if (index == 0) firstAppFocusRequester else fallbackFavRequester
                  AppCard(
                    app = app,
                    onClick = {
                      if (isClickEnabled) {
                        if (isSortEditMode) {
                          // Do not launch apps in sort mode
                        } else if (movingAppPackageName != null) {
                          movingAppPackageName = null
                        } else if (app.packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE) {
                          initialSettingsSection = "github_apps"
                          viewModel.loadGithubApkApps(false)
                          showLauncherSettingsDialog = true
                        } else {
                          viewModel.launchApp(context, app)
                        }
                      }
                    },
                    onLongClick = {
                      if (!isSortEditMode && movingAppPackageName == null) {
                        selectedApp = app
                        showOptionsDialog = true
                      }
                    },
                    isSortEditMode = isSortEditMode,
                    focusRequester = favFocusRequester,
                    cardHeight = gridCardHeight,
                    iconFillFraction = iconFillFraction,
                    modifier = Modifier
                      .width(favCardWidth)
                      .focusProperties {
                        up = aboveFirstRowTarget
                        canFocus = !isAnyOverlayOpen
                      }
                  )
                }
              }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
              Spacer(modifier = Modifier.height(4.dp))
            }
          }

          // 2. All Apps Grid
          items(displayedApps.size, key = { displayedApps[it].packageName }) { index ->
            val app = displayedApps[index]
            val isMoving = movingAppPackageName == app.packageName
            val fallbackItemRequester = remember { FocusRequester() }
            val itemFocusRequester = if (favoritesList.isEmpty() && index == 0) firstAppFocusRequester else fallbackItemRequester
            val cardModifier = if (favoritesList.isEmpty() && index < effectiveColumns) {
              Modifier.focusProperties {
                up = aboveFirstRowTarget
                canFocus = !isAnyOverlayOpen
              }
            } else {
              Modifier.focusProperties {
                canFocus = !isAnyOverlayOpen
              }
            }
            AppCard(
              app = app,
              onClick = {
                if (isClickEnabled) {
                  if (isSortEditMode) {
                    movingAppPackageName = if (movingAppPackageName == app.packageName) null else app.packageName
                  } else if (movingAppPackageName != null) {
                    movingAppPackageName = null
                  } else if (app.packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE) {
                    initialSettingsSection = "github_apps"
                    viewModel.loadGithubApkApps(false)
                    showLauncherSettingsDialog = true
                  } else {
                    viewModel.launchApp(context, app)
                  }
                }
              },
              onLongClick = {
                if (!isSortEditMode && movingAppPackageName == null) {
                  selectedApp = app
                  showOptionsDialog = true
                }
              },
              isMoving = isMoving,
              isSortEditMode = isSortEditMode,
              onMove = { step ->
                viewModel.moveApp(app.packageName, step)
              },
              onExitMoveMode = {
                movingAppPackageName = null
              },
              gridColumns = effectiveColumns,
              focusRequester = itemFocusRequester,
              cardHeight = gridCardHeight,
              iconFillFraction = iconFillFraction,
              modifier = cardModifier
            )
          }
        }

        if (isSortEditMode) {
          Spacer(modifier = Modifier.height(8.dp))
          Surface(
            color = Color(0xF2080B11),
            border = BorderStroke(1.5.dp, AccentCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 10.dp)
              ) {
                Box(
                  modifier = Modifier
                    .size(8.dp)
                    .background(AccentCyan, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                  Text(
                    text = if (isEnglish) "APP REORDER MODE ACTIVE" else "UYGULAMA SIRALAMA MODU AKTİF",
                    color = AccentCyan,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleSmall
                  )
                  Text(
                    text = if (isEnglish) {
                      "OK: Pick / Drop app  •  D-pad Arrows: Move"
                    } else {
                      "OK Tuşu: Uygulamayı Seç/Bırak  •  Yön Tuşları: Taşı"
                    },
                    color = TextPrimary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                // Touch-friendly move buttons when an app is picked up
                val activePkg = movingAppPackageName
                if (activePkg != null) {
                  SortNudgeButton("◀", if (isEnglish) "Move left" else "Sola taşı") {
                    viewModel.moveApp(activePkg, -1)
                  }
                  SortNudgeButton("▶", if (isEnglish) "Move right" else "Sağa taşı") {
                    viewModel.moveApp(activePkg, 1)
                  }
                }
                var isSaveFoc by remember { mutableStateOf(false) }
                Surface(
                  onClick = {
                    isSortEditMode = false
                    movingAppPackageName = null
                  },
                  modifier = Modifier.onFocusChanged { isSaveFoc = it.isFocused },
                  shape = RoundedCornerShape(8.dp),
                  color = if (isSaveFoc) FocusRingWhite else AccentCyan,
                  border = BorderStroke(if (isSaveFoc) 2.5.dp else 1.dp, if (isSaveFoc) AccentCyan else Color.Transparent)
                ) {
                  Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                  ) {
                    Text(
                      text = if (isEnglish) "Save & Close" else "Kaydet ve Kapat",
                      color = BgStart,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.bodySmall
                    )
                  }
                }
              }
            }
          }
        }
      }
    }

    // Custom Inputs Drawer Overlay
    if (showInputsDialog) {
      InputsDrawer(
        inputs = tvInputs,
        isEnglish = isEnglish,
        onInputSelected = {
          isClickEnabled = false
          viewModel.selectTvInput(context, it)
        },
        onDismiss = {
          isClickEnabled = false
          viewModel.dismissInputsDialog()
        },
        onSystemInputsClick = {
          isClickEnabled = false
          viewModel.dismissInputsDialog()
          viewModel.launchTvInputs(context)
        },
        onScreenMirroringClick = {
          isClickEnabled = false
          viewModel.dismissInputsDialog()
          val launched = viewModel.launchScreenMirroring(context)
          if (!launched) {
            showMirroringHelpDialog = true
          }
        }
      )
    }

    if (showMirroringHelpDialog) {
      MirroringHelpDialog(
        isEnglish = isEnglish,
        onDismiss = { showMirroringHelpDialog = false }
      )
    }

    // Serialize startup onboarding dialogs: Default Launcher prompt shows first
    val isDefaultPromptVisible = showDefaultPromptDialog && !isDefaultLauncher
    if (isDefaultPromptVisible) {
      val dialogFocusRequester = remember { FocusRequester() }
      LaunchedEffect(Unit) {
        delay(250)
        runCatching { dialogFocusRequester.requestFocus() }
      }

      AlertDialog(
        onDismissRequest = { showDefaultPromptDialog = false },
        title = {
          Text(
            text = if (isEnglish) "Set as Default Home Screen" else "Varsayılan Ana Ekran Yap",
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge
          )
        },
        text = {
          Text(
            text = if (isEnglish) {
              "Enable Dizdar Launcher Accessibility Service so pressing the Home button on your remote always returns to this screen."
            } else {
              "Kumandanızın Home (Ana Sayfa) tuşuna bastığınızda her zaman bu ekranın açılması için lütfen Dizdar Launcher Erişilebilirlik Hizmetini aktif hale getirin."
            },
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium
          )
        },
        confirmButton = {
          var isConfirmFocused by remember { mutableStateOf(false) }
          Button(
            onClick = {
              showDefaultPromptDialog = false
              viewModel.launchAccessibilitySettings(context)
            },
            modifier = Modifier
              .focusRequester(dialogFocusRequester)
              .onFocusChanged { isConfirmFocused = it.isFocused },
            colors = ButtonDefaults.buttonColors(
              containerColor = if (isConfirmFocused) FocusRingWhite else AccentCyan,
              contentColor = BgStart
            ),
            border = BorderStroke(if (isConfirmFocused) 2.5.dp else 1.dp, if (isConfirmFocused) AccentCyan else Color.Transparent)
          ) {
            Text(
              text = if (isEnglish) "Set as Default" else "Varsayılan Olarak Ayarla",
              fontWeight = FontWeight.Bold
            )
          }
        },
        dismissButton = {
          var isDismissFocused by remember { mutableStateOf(false) }
          OutlinedButton(
            onClick = { showDefaultPromptDialog = false },
            modifier = Modifier.onFocusChanged { isDismissFocused = it.isFocused },
            border = BorderStroke(if (isDismissFocused) 2.5.dp else 1.dp, if (isDismissFocused) FocusRingWhite else Color(0x33FFFFFF)),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = if (isDismissFocused) CardBgFocused else Color.Transparent,
              contentColor = if (isDismissFocused) AccentCyan else TextPrimary
            )
          ) {
            Text(text = if (isEnglish) "Later" else "Daha Sonra", fontWeight = FontWeight.Bold)
          }
        },
        containerColor = Color(0xF5080B11),
        shape = RoundedCornerShape(16.dp),
        properties = DialogProperties(
          dismissOnBackPress = true,
          dismissOnClickOutside = false
        )
      )
    }

    if (showOptionsDialog && selectedApp != null) {
      val targetApp = selectedApp!!
      val targetPkg = targetApp.packageName
      val isFav = favorites.contains(targetPkg)
      AppOptionsDialog(
        app = targetApp,
        isFavorite = isFav,
        isEnglish = isEnglish,
        onToggleFavorite = {
          viewModel.toggleFavorite(targetPkg)
          favoriteToggleTrigger++
        },
        onManageFolders = {
          folderAssignTargetApp = targetApp
        },
        onMoveApp = {
          viewModel.setSortType("custom")
          isSortEditMode = true
          movingAppPackageName = targetPkg
        },
        onAppInfo = {
          viewModel.openAppInfo(context, targetPkg)
        },
        onUninstall = {
          viewModel.uninstallApp(context, targetPkg)
        },
        onDismiss = {
          isClickEnabled = false
          showOptionsDialog = false
          selectedApp = null
        }
      )
    }

    val assignApp = folderAssignTargetApp
    if (assignApp != null) {
      AppFolderAssignDialog(
        app = assignApp,
        folders = customFolders,
        isEnglish = isEnglish,
        onToggleFolder = { folderId ->
          viewModel.toggleAppInFolder(folderId, assignApp.packageName)
        },
        onCreateFolderAndAdd = { name ->
          val newId = viewModel.createFolder(name)
          if (newId.isNotBlank()) {
            viewModel.toggleAppInFolder(newId, assignApp.packageName)
          }
        },
        onDismiss = { folderAssignTargetApp = null }
      )
    }

    if (showPhotoChooserDialog) {
      CustomPhotoPickerChooserDialog(
        apps = photoChooserApps,
        isEnglish = isEnglish,
        onAppSelected = { app ->
          showPhotoChooserDialog = false
          try {
            val intent = Intent(app.intentAction).apply {
              type = "image/*"
              if (app.intentAction == Intent.ACTION_GET_CONTENT ||
                app.intentAction == Intent.ACTION_OPEN_DOCUMENT
              ) {
                addCategory(Intent.CATEGORY_OPENABLE)
              }
              component = ComponentName(app.packageName, app.activityName)
            }
            photoPickerLauncher.launch(intent)
          } catch (e: Exception) {
            Toast.makeText(
              context,
              if (isEnglish) "Could not launch app: ${e.localizedMessage}" else "Uygulama başlatılamadı: ${e.localizedMessage}",
              Toast.LENGTH_LONG
            ).show()
          }
        },
        onDismiss = { showPhotoChooserDialog = false }
      )
    }

    if (showLauncherSettingsDialog) {
      LauncherSettingsDrawer(
        currentColumns = gridColumns,
        currentSortType = sortType,
        currentIconSize = iconSizeSetting,
        backgroundType = backgroundType,
        currentTheme = presetTheme,
        customImageUri = customImageUri,
        customBgStart = customBgStart,
        customBgEnd = customBgEnd,
        allApps = allAppsList,
        hiddenApps = hiddenApps,
        resumeTrigger = resumeTrigger,
        onColumnsSelected = { viewModel.setGridColumns(it) },
        onSortTypeSelected = { type ->
          viewModel.setSortType(type)
          if (type == "custom") {
            isClickEnabled = false
            isSortEditMode = true
            showLauncherSettingsDialog = false
          }
        },
        onIconSizeSelected = { viewModel.setIconSizeSetting(it) },
        onBackgroundTypeSelected = { viewModel.setBackgroundType(it) },
        onThemeSelected = { viewModel.setPresetTheme(it) },
        onCustomBgColorsSelected = { start, end ->
          viewModel.setCustomBgColors(start, end)
          viewModel.setBackgroundType("custom_color")
        },
        onSelectPhotoClick = { requestWallpaperPhotoPick() },
        onRemovePhotoClick = {
          pendingConfirmAction = PendingConfirmAction(
            title = if (isEnglish) "Remove Custom Wallpaper?" else "Özel Fotoğraf Kaldırılsın mı?",
            message = if (isEnglish) {
              "Your custom background photo will be removed and switched back to the Obsidian theme."
            } else {
              "Özel arkaplan fotoğrafınız kaldırılacak ve varsayılan Obsidian temasına dönülecek."
            },
            confirmLabel = if (isEnglish) "Remove" else "Kaldır",
            onConfirm = {
              viewModel.setCustomImageUri(null)
              viewModel.setBackgroundType("preset")
            }
          )
        },
        onToggleHideApp = { pkg -> viewModel.toggleAppVisibility(pkg) },
        onSetDefaultLauncher = {
          isClickEnabled = false
          showLauncherSettingsDialog = false
          requestRoleOrHomeSettings()
        },
        onOpenAccessibilitySettings = {
          isClickEnabled = false
          showLauncherSettingsDialog = false
          viewModel.launchAccessibilitySettings(context, forDefault = true)
        },
        onRestoreOriginalLauncher = {
          pendingConfirmAction = PendingConfirmAction(
            title = if (isEnglish) "Restore Stock Launcher?" else "Orijinal Arayüze Dönülsün mü?",
            message = if (isEnglish) {
              "You will leave Dizdar Launcher as your default home screen and return to the device's stock launcher."
            } else {
              "Dizdar Launcher varsayılan ana ekran olmaktan çıkarılıp cihazın orijinal arayüzüne geri dönülecek."
            },
            confirmLabel = if (isEnglish) "Restore" else "Geri Dön",
            onConfirm = {
              isClickEnabled = false
              showLauncherSettingsDialog = false
              viewModel.restoreOriginalLauncher(context)
            }
          )
        },
        onBackupSettingsClick = {
          scope.launch {
            val res = withContext(Dispatchers.IO) { viewModel.exportSettingsBackup(context) }
            res.fold(
              onSuccess = { path ->
                Toast.makeText(
                  context,
                  if (isEnglish) "Backup saved: $path" else "Yedek kaydedildi: $path",
                  Toast.LENGTH_LONG
                ).show()
              },
              onFailure = { err ->
                Toast.makeText(
                  context,
                  if (isEnglish) "Backup failed: ${err.localizedMessage}" else "Yedekleme başarısız: ${err.localizedMessage}",
                  Toast.LENGTH_LONG
                ).show()
              }
            )
          }
        },
        onRestoreSettingsClick = {
          scope.launch {
            val res = withContext(Dispatchers.IO) { viewModel.importSettingsBackup(context) }
            res.fold(
              onSuccess = { msg ->
                Toast.makeText(
                  context,
                  if (isEnglish) "Backup restored: $msg" else "Yedek geri yüklendi: $msg",
                  Toast.LENGTH_LONG
                ).show()
              },
              onFailure = { err ->
                Toast.makeText(
                  context,
                  if (isEnglish) "Restore failed: ${err.localizedMessage}" else "Geri yükleme başarısız: ${err.localizedMessage}",
                  Toast.LENGTH_LONG
                ).show()
              }
            )
          }
        },
        onClearRamClick = { viewModel.clearRamAndCache(context) },
        onRestartLauncherClick = { viewModel.restartLauncher(context) },
        screensaverTimeoutMin = screensaverTimeoutMin,
        screensaverFolder = screensaverFolder,
        hasStorageAccess = viewModel.hasAllFilesAccess(context),
        isEnglish = isEnglish,
        networkLabel = networkStatusLabel,
        networkColor = networkStatusColor,
        isPrivateDnsActive = isPrivateDnsActive,
        hasUsbStorage = hasUsbStorage,
        remoteDeviceName = remoteDeviceName,
        remoteBatteryPercent = remoteBatteryPercent,
        customFolders = customFolders,
        onCreateFolder = { name -> viewModel.createFolder(name) },
        onRenameFolder = { folderId, newName -> viewModel.renameFolder(folderId, newName) },
        onDeleteFolder = { folder ->
          pendingConfirmAction = PendingConfirmAction(
            title = if (isEnglish) "Delete Folder \"${folder.name}\"?" else "\"${folder.name}\" Klasörü Silinsin mi?",
            message = if (isEnglish) {
              "The folder will be removed. Your installed apps will remain unaffected."
            } else {
              "Klasör kaldırılacak. Yüklü uygulamalarınız etkilenmez."
            },
            confirmLabel = if (isEnglish) "Delete" else "Sil",
            onConfirm = { viewModel.deleteFolder(folder.id) }
          )
        },
        onToggleAppInFolder = { folderId, pkg -> viewModel.toggleAppInFolder(folderId, pkg) },
        isBrowserRemoved = isBrowserRemoved,
        isFileManagerRemoved = isFileManagerRemoved,
        isScreensaverRemoved = isScreensaverRemoved,
        isMediaViewerInstalled = isMediaViewerInstalled,
        mediaViewerStatus = mediaViewerStatus,
        githubApps = githubApps,
        isLoadingGithubApps = isLoadingGithubApps,
        githubAppsStatus = githubAppsStatus,
        downloadingGithubRepo = downloadingGithubRepo,
        updateStatusMessage = updateStatusMessage,
        availableRelease = availableRelease,
        isCheckingUpdate = isCheckingUpdate,
        onLanguageSelected = { viewModel.setAppLanguage(it) },
        onToggleBrowserRemoved = {
          if (isBrowserRemoved) {
            viewModel.restoreInternalBrowser(context)
          } else {
            pendingConfirmAction = PendingConfirmAction(
              title = if (isEnglish) "Remove Built-in Browser?" else "Dahili Browser Kaldırılsın mı?",
              message = if (isEnglish) {
                "Built-in Dizdar Browser will be hidden and all its bookmarks, IPTV lists, and browsing data will be cleared."
              } else {
                "Dahili Dizdar Browser gizlenecek ve yer imleri, IPTV listeleri ile tarama verileri temizlenecek."
              },
              confirmLabel = if (isEnglish) "Remove" else "Kaldır",
              onConfirm = { viewModel.removeInternalBrowser(context) }
            )
          }
        },
        onToggleFileManagerRemoved = {
          if (isFileManagerRemoved) {
            viewModel.restoreInternalFileManager(context)
          } else {
            pendingConfirmAction = PendingConfirmAction(
              title = if (isEnglish) "Remove Built-in File Manager?" else "Dahili Dosya Yöneticisi Kaldırılsın mı?",
              message = if (isEnglish) {
                "Built-in Dizdar File Manager will be removed from the home screen. You can restore it anytime from Settings."
              } else {
                "Dahili Dizdar Dosya Yöneticisi ana ekrandan kaldırılacak. İstediğiniz zaman Ayarlar'dan geri yükleyebilirsiniz."
              },
              confirmLabel = if (isEnglish) "Remove" else "Kaldır",
              onConfirm = { viewModel.removeInternalFileManager(context) }
            )
          }
        },
        onToggleScreensaverRemoved = {
          if (isScreensaverRemoved) {
            viewModel.restoreInternalScreensaver(context)
          } else {
            pendingConfirmAction = PendingConfirmAction(
              title = if (isEnglish) "Remove Built-in Screensaver?" else "Dahili Ekran Koruyucu Kaldırılsın mı?",
              message = if (isEnglish) {
                "Built-in Dizdar Screensaver will be removed from the home screen. You can restore it anytime from Settings."
              } else {
                "Dahili Dizdar Ekran Koruyucu ana ekrandan kaldırılacak. İstediğiniz zaman Ayarlar'dan geri yükleyebilirsiniz."
              },
              confirmLabel = if (isEnglish) "Remove" else "Kaldır",
              onConfirm = { viewModel.removeInternalScreensaver(context) }
            )
          }
        },
        onOpenScreensaverApp = { viewModel.openScreensaverApp(context) },
        onMediaViewerClick = { viewModel.openOrInstallMediaViewer(context) },
        onLoadGithubApps = { force -> viewModel.loadGithubApkApps(force) },
        onInstallGithubApp = { app -> viewModel.installGithubApkApp(context, app) },
        initialSection = initialSettingsSection,
        onScreensaverTimeoutSelected = { viewModel.setScreensaverTimeout(it) },
        onRequestStoragePermission = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val mediaPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              Manifest.permission.READ_MEDIA_IMAGES
            } else {
              Manifest.permission.READ_EXTERNAL_STORAGE
            }
            if (ContextCompat.checkSelfPermission(context, mediaPerm) != PackageManager.PERMISSION_GRANTED) {
              screensaverStoragePermLauncher.launch(mediaPerm)
            } else {
              viewModel.launchAllFilesAccessSettings(context)
            }
          } else {
            screensaverStoragePermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
          }
        },
        onCheckUpdates = { viewModel.checkForUpdates(context) },
        onInstallUpdate = { viewModel.downloadAndInstallUpdate(context) },
        onOpenSystemFolderPicker = {
          try {
            folderPickerLauncher.launch(null)
          } catch (_: Exception) {
            Toast.makeText(
              context,
              if (isEnglish) {
                "System folder picker is not supported; please choose from quick folders."
              } else {
                "Sistem dizin seçici desteklenmiyor, hazır dizinlerden seçebilirsiniz."
              },
              Toast.LENGTH_LONG
            ).show()
          }
        },
        onSelectScreensaverFolder = { folder ->
          viewModel.setScreensaverFolder(folder)
          Toast.makeText(
            context,
            if (folder == null) {
              if (isEnglish) "Black OLED Clock mode selected." else "Siyah OLED Saat modu seçildi."
            } else {
              if (isEnglish) "Screensaver folder saved." else "Ekran koruyucu dizini kaydedildi."
            },
            Toast.LENGTH_SHORT
          ).show()
        },
        onStartScreensaverNow = {
          showLauncherSettingsDialog = false
          showScreensaver = true
        },
        onDismiss = {
          isClickEnabled = false
          showLauncherSettingsDialog = false
        }
      )
    }

    // Automatic Media Viewer install prompt (serialized AFTER Default Launcher dialog + persisted dismiss)
    if (!isMediaViewerInstalled && !mediaViewerPromptDismissed && !isDefaultPromptVisible && !isAnyOverlayOpen) {
      val mvInstallFocus = remember { FocusRequester() }
      LaunchedEffect(Unit) {
        delay(180)
        runCatching { mvInstallFocus.requestFocus() }
      }
      Dialog(onDismissRequest = { viewModel.dismissMediaViewerPrompt() }) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color(0xF5080D1B),
          border = BorderStroke(1.5.dp, AccentCyan),
          modifier = Modifier
            .safeDrawingPadding()
            .widthIn(max = 460.dp)
            .fillMaxWidth(0.92f)
        ) {
          Column(
            modifier = Modifier
              .padding(24.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Text(
              text = if (isEnglish) "🎬 Media Viewer Not Installed" else "🎬 Media Viewer Kurulu Değil",
              color = AccentCyan,
              fontWeight = FontWeight.Black,
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = if (isEnglish) {
                "Media Viewer is recommended for opening USB drives, videos, photos, and media files on your TV. Install the latest version in one click."
              } else {
                "USB bellek, video, fotoğraf ve medya dosyalarını TV'de sorunsuz açmak için Media Viewer uygulamasının kurulması önerilir. Son sürümü tek tıkla indirip kurabilirsiniz."
              },
              color = TextPrimary,
              style = MaterialTheme.typography.bodySmall
            )
            if (!mediaViewerStatus.isNullOrBlank()) {
              Text(
                text = mediaViewerStatus ?: "",
                color = AccentCyan,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              var isInstallFoc by remember { mutableStateOf(false) }
              var isLaterFoc by remember { mutableStateOf(false) }
              Surface(
                onClick = { viewModel.openOrInstallMediaViewer(context) },
                modifier = Modifier
                  .weight(1.4f)
                  .focusRequester(mvInstallFocus)
                  .onFocusChanged { isInstallFoc = it.isFocused },
                shape = RoundedCornerShape(10.dp),
                color = if (isInstallFoc) FocusRingWhite else AccentCyan,
                border = BorderStroke(if (isInstallFoc) 2.5.dp else 1.dp, if (isInstallFoc) AccentCyan else Color.Transparent)
              ) {
                Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                  Text(
                    text = if (isEnglish) "⬇ Download & Install" else "⬇ İndir ve Kur",
                    color = BgStart,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.bodySmall
                  )
                }
              }
              Surface(
                onClick = { viewModel.dismissMediaViewerPrompt() },
                modifier = Modifier
                  .weight(0.8f)
                  .onFocusChanged { isLaterFoc = it.isFocused },
                shape = RoundedCornerShape(10.dp),
                color = if (isLaterFoc) CardBgFocused else SurfaceGlass,
                border = BorderStroke(if (isLaterFoc) 2.5.dp else 1.dp, if (isLaterFoc) FocusRingWhite else Color(0x33FFFFFF))
              ) {
                Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                  Text(
                    text = if (isEnglish) "Later" else "Sonra",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodySmall
                  )
                }
              }
            }
          }
        }
      }
    }

    // Reusable D-pad Confirmation Dialog for Destructive Actions (default focus on Cancel)
    val confirmAct = pendingConfirmAction
    if (confirmAct != null) {
      DestructiveConfirmDialog(
        title = confirmAct.title,
        message = confirmAct.message,
        confirmLabel = confirmAct.confirmLabel,
        cancelLabel = if (isEnglish) "Cancel" else "İptal",
        onConfirm = {
          pendingConfirmAction = null
          confirmAct.onConfirm()
        },
        onDismiss = { pendingConfirmAction = null }
      )
    }

    // Lightweight Photo / OLED Screensaver Overlay
    if (showScreensaver) {
      OledScreensaverOverlay(
        currentTime = currentTime,
        currentDate = currentDate,
        folderRef = screensaverFolder,
        isEnglish = isEnglish,
        onDismiss = {
          showScreensaver = false
          lastInteractionMs.set(System.currentTimeMillis())
        }
      )
    }
  }
}

@Composable
private fun AppFolderAssignDialog(
  app: AppInfo,
  folders: List<AppFolder>,
  isEnglish: Boolean,
  onToggleFolder: (String) -> Unit,
  onCreateFolderAndAdd: (String) -> Unit,
  onDismiss: () -> Unit
) {
  var newFolderName by remember { mutableStateOf("") }
  val firstFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    delay(100)
    runCatching { firstFocus.requestFocus() }
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF5080B11),
      border = BorderStroke(1.5.dp, AccentCyan),
      modifier = Modifier
        .safeDrawingPadding()
        .widthIn(max = 420.dp)
        .fillMaxWidth(0.92f)
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Text(
          text = if (isEnglish) "📁 Folders — ${app.label}" else "📁 Klasörler — ${app.label}",
          color = AccentCyan,
          fontWeight = FontWeight.Black,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )

        if (folders.isEmpty()) {
          Text(
            text = if (isEnglish) {
              "No folders yet. Create your first folder below to add this app."
            } else {
              "Henüz klasör yok. Bu uygulamayı eklemek için aşağıdan ilk klasörünüzü oluşturun."
            },
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            folders.forEachIndexed { idx, folder ->
              val isMember = folder.packageNames.contains(app.packageName)
              var isFoc by remember { mutableStateOf(false) }
              val desc = if (isMember) {
                if (isEnglish) "Remove from ${folder.name}" else "${folder.name} klasöründen çıkar"
              } else {
                if (isEnglish) "Add to ${folder.name}" else "${folder.name} klasörüne ekle"
              }
              Surface(
                onClick = { onToggleFolder(folder.id) },
                modifier = Modifier
                  .then(if (idx == 0) Modifier.focusRequester(firstFocus) else Modifier)
                  .fillMaxWidth()
                  .semantics { contentDescription = desc }
                  .onFocusChanged { isFoc = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = when {
                  isFoc -> AccentCyan
                  isMember -> Color(0x2800E5FF)
                  else -> SurfaceGlass
                },
                border = BorderStroke(
                  width = if (isFoc) 2.5.dp else 1.dp,
                  color = if (isFoc) FocusRingWhite else if (isMember) AccentCyan else Color(0x22FFFFFF)
                )
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Text(
                    text = "📁 ${folder.name}",
                    color = if (isFoc) BgStart else TextPrimary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                  )
                  Text(
                    text = if (isMember) "✓" else "+",
                    color = if (isFoc) BgStart else if (isMember) AccentCyan else TextSecondary,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                  )
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = newFolderName,
          onValueChange = { newFolderName = it },
          placeholder = {
            Text(
              text = if (isEnglish) "New folder name..." else "Yeni klasör adı...",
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

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          Box(modifier = Modifier.weight(1.2f)) {
            LightweightSettingsButton(
              text = if (isEnglish) "➕ Create & Add" else "➕ Oluştur & Ekle",
              modifier = if (folders.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier,
              highlight = true,
              onClick = {
                val trimmed = newFolderName.trim()
                if (trimmed.isNotEmpty()) {
                  onCreateFolderAndAdd(trimmed)
                  newFolderName = ""
                }
              }
            )
          }
          Box(modifier = Modifier.weight(0.8f)) {
            LightweightSettingsButton(
              text = if (isEnglish) "Done" else "Tamam",
              onClick = onDismiss
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SortNudgeButton(
  symbol: String,
  contentDesc: String,
  onClick: () -> Unit
) {
  var isFocused by remember { mutableStateOf(false) }
  Surface(
    onClick = onClick,
    modifier = Modifier
      .semantics { contentDescription = contentDesc }
      .onFocusChanged { isFocused = it.isFocused },
    shape = RoundedCornerShape(6.dp),
    color = if (isFocused) AccentCyan else SurfaceGlass,
    border = BorderStroke(if (isFocused) 2.dp else 1.dp, if (isFocused) FocusRingWhite else Color(0x33FFFFFF))
  ) {
    Text(
      text = symbol,
      color = if (isFocused) BgStart else TextPrimary,
      fontWeight = FontWeight.Bold,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
    )
  }
}

@Composable
private fun DestructiveConfirmDialog(
  title: String,
  message: String,
  confirmLabel: String,
  cancelLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit
) {
  val cancelFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    delay(100)
    runCatching { cancelFocus.requestFocus() }
  }
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF5080B11),
      border = BorderStroke(1.5.dp, DangerRedBright.copy(alpha = 0.8f)),
      modifier = Modifier
        .safeDrawingPadding()
        .widthIn(max = 440.dp)
        .fillMaxWidth(0.92f)
    ) {
      Column(
        modifier = Modifier
          .padding(22.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text(
          text = title,
          color = DangerRedBright,
          fontWeight = FontWeight.Black,
          style = MaterialTheme.typography.titleMedium
        )
        Text(
          text = message,
          color = TextPrimary,
          style = MaterialTheme.typography.bodyMedium
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          var isCancelFoc by remember { mutableStateOf(false) }
          var isConfirmFoc by remember { mutableStateOf(false) }

          Surface(
            onClick = onDismiss,
            modifier = Modifier
              .weight(1f)
              .focusRequester(cancelFocus)
              .onFocusChanged { isCancelFoc = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            color = if (isCancelFoc) AccentCyan else SurfaceGlass,
            border = BorderStroke(
              width = if (isCancelFoc) 2.5.dp else 1.dp,
              color = if (isCancelFoc) FocusRingWhite else Color(0x33FFFFFF)
            )
          ) {
            Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
              Text(
                text = cancelLabel,
                color = if (isCancelFoc) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }

          Surface(
            onClick = onConfirm,
            modifier = Modifier
              .weight(1f)
              .onFocusChanged { isConfirmFoc = it.isFocused },
            shape = RoundedCornerShape(10.dp),
            color = if (isConfirmFoc) DangerRedBright else DangerRed,
            border = BorderStroke(
              width = if (isConfirmFoc) 2.5.dp else 1.dp,
              color = if (isConfirmFoc) FocusRingWhite else DangerRedBright.copy(alpha = 0.5f)
            )
          ) {
            Box(modifier = Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
              Text(
                text = confirmLabel,
                color = Color.White,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCard(
  app: AppInfo,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  isMoving: Boolean = false,
  isSortEditMode: Boolean = false,
  onMove: (Int) -> Unit = {},
  onExitMoveMode: () -> Unit = {},
  modifier: Modifier = Modifier,
  gridColumns: Int = 10,
  focusRequester: FocusRequester = remember { FocusRequester() },
  cardHeight: Dp = 78.dp,
  iconFillFraction: Float = 0.62f
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused || isMoving) 1.06f else 1.0f,
    animationSpec = tween(durationMillis = 140),
    label = "card_scale"
  )

  val pulseAlpha = if (isMoving) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val animatedAlpha by infiniteTransition.animateFloat(
      initialValue = 0.45f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(
        animation = tween(900),
        repeatMode = RepeatMode.Reverse
      ),
      label = "pulse_alpha"
    )
    animatedAlpha
  } else {
    0.35f
  }

  val scope = rememberCoroutineScope()
  val keyHoldJob = remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
  var isLongPressed by remember { mutableStateOf(false) }
  // Track ACTION_DOWN per-card so orphan ACTION_UP (e.g. waking from screensaver with OK) never launches the app
  var isDownReceived by remember { mutableStateOf(false) }

  LaunchedEffect(isMoving) {
    if (isMoving) {
      delay(200)
      runCatching { focusRequester.requestFocus() }
    }
  }

  val moveModifier = if (isMoving) {
    Modifier.onKeyEvent { keyEvent ->
      if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
        when (keyEvent.nativeKeyEvent.keyCode) {
          KeyEvent.KEYCODE_DPAD_LEFT -> {
            onMove(-1)
            return@onKeyEvent true
          }
          KeyEvent.KEYCODE_DPAD_RIGHT -> {
            onMove(1)
            return@onKeyEvent true
          }
          KeyEvent.KEYCODE_DPAD_UP -> {
            onMove(-gridColumns)
            return@onKeyEvent true
          }
          KeyEvent.KEYCODE_DPAD_DOWN -> {
            onMove(gridColumns)
            return@onKeyEvent true
          }
          KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK -> {
            onExitMoveMode()
            return@onKeyEvent true
          }
        }
      }
      false
    }
  } else {
    Modifier.onKeyEvent { keyEvent ->
      val keyCode = keyEvent.nativeKeyEvent.keyCode
      if (keyCode == KeyEvent.KEYCODE_MENU) {
        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
          onLongClick()
        }
        return@onKeyEvent true
      }

      val isConfirm = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == KeyEvent.KEYCODE_ENTER ||
        keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
        keyCode == KeyEvent.KEYCODE_BUTTON_A ||
        keyCode == KeyEvent.KEYCODE_BUTTON_SELECT
      if (isConfirm) {
        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
          if (keyEvent.nativeKeyEvent.repeatCount == 0) {
            isDownReceived = true
            isLongPressed = false
            keyHoldJob.value?.cancel()
            keyHoldJob.value = scope.launch {
              delay(420)
              if (isDownReceived) {
                isLongPressed = true
                onLongClick()
              }
            }
          }
          return@onKeyEvent true
        } else if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
          keyHoldJob.value?.cancel()
          val shouldClick = isDownReceived && !isLongPressed
          isDownReceived = false
          isLongPressed = false
          if (shouldClick) {
            onClick()
          }
          return@onKeyEvent true
        }
      }
      false
    }
  }

  Column(
    modifier = modifier
      .zIndex(if (isFocused || isMoving) 2f else 0f)
      .focusRequester(focusRequester)
      .semantics { contentDescription = app.label }
      .onFocusChanged {
        isFocused = it.isFocused
        if (!it.isFocused) {
          keyHoldJob.value?.cancel()
          isDownReceived = false
          isLongPressed = false
        }
      }
      .then(moveModifier)
      .combinedClickable(
        onClick = {
          if (!isLongPressed) {
            onClick()
          }
        },
        onLongClick = { onLongClick() },
        indication = null,
        interactionSource = remember { MutableInteractionSource() }
      ),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    // Card Container scaled by user's iconSizeSetting with clean non-clipping focus glow
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(cardHeight)
        .padding(4.dp),
      contentAlignment = Alignment.Center
    ) {
      if (isFocused || isMoving) {
        val alphaVal = if (isMoving) pulseAlpha else 0.38f
        Box(
          modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
              scaleX = scale
              scaleY = scale
            }
            .background(
              Brush.radialGradient(
                colors = listOf(AccentCyan.copy(alpha = alphaVal), Color.Transparent),
                radius = 160f
              ),
              RoundedCornerShape(10.dp)
            )
        )
      }

      Surface(
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
          },
        shape = RoundedCornerShape(10.dp),
        color = Color(app.cardBackgroundColor),
        border = when {
          isMoving -> BorderStroke(2.5.dp, FocusRingWhite)
          isFocused && isSortEditMode -> BorderStroke(2.dp, AccentCyan)
          isFocused -> BorderStroke(2.5.dp, AccentCyan)
          else -> BorderStroke(1.dp, Color(0x22FFFFFF))
        }
      ) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          if (app.banner != null) {
            AndroidView(
              factory = { ctx ->
                ImageView(ctx).apply {
                  scaleType = ImageView.ScaleType.CENTER_CROP
                  contentDescription = app.label
                }
              },
              update = { imageView ->
                imageView.setImageDrawable(app.banner)
                imageView.contentDescription = app.label
              },
              modifier = Modifier.fillMaxSize()
            )
          } else {
            AndroidView(
              factory = { ctx ->
                ImageView(ctx).apply {
                  scaleType = ImageView.ScaleType.FIT_CENTER
                  contentDescription = app.label
                }
              },
              update = { imageView ->
                imageView.setImageDrawable(app.icon)
                imageView.contentDescription = app.label
              },
              modifier = Modifier
                .fillMaxHeight(iconFillFraction)
                .aspectRatio(1f)
            )
          }

          // Subtle bottom gradient scrim inside card for polish
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .height(18.dp)
              .align(Alignment.BottomCenter)
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))
                )
              )
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(3.dp))

    // 100% transparent app label — crisp white text with dark drop shadow only (zero pill/box behind title)
    Text(
      text = app.label,
      color = if (isFocused) Color.White else Color(0xFFF1F5F9),
      fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
      style = MaterialTheme.typography.labelMedium.copy(
        fontSize = 12.5.sp,
        shadow = Shadow(
          color = Color.Black.copy(alpha = 0.85f),
          offset = Offset(0f, 1.5f),
          blurRadius = 6f
        )
      ),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 2.dp)
    )
  }
}

@Composable
fun SearchAppsButton(
  isActive: Boolean,
  contentDesc: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 140),
    label = "search_scale"
  )

  Surface(
    onClick = onClick,
    modifier = modifier
      .size(42.dp)
      .semantics { contentDescription = contentDesc }
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = when {
      isFocused -> CardBgFocused
      isActive -> Color(0x3300E5FF)
      else -> SurfaceGlass
    },
    border = BorderStroke(
      width = if (isFocused) 2.5.dp else if (isActive) 1.5.dp else 1.dp,
      color = when {
        isFocused -> FocusRingWhite
        isActive -> AccentCyan
        else -> Color(0x28FFFFFF)
      }
    )
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Canvas(modifier = Modifier.size(18.dp)) {
        val tint = if (isFocused || isActive) AccentCyan else TextPrimary
        val stroke = 2.dp.toPx()
        val r = size.minDimension * 0.32f
        val cx = size.width * 0.42f
        val cy = size.height * 0.42f
        drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = Stroke(width = stroke))
        drawLine(
          color = tint,
          start = Offset(cx + r * 0.72f, cy + r * 0.72f),
          end = Offset(size.width * 0.88f, size.height * 0.88f),
          strokeWidth = stroke * 1.2f
        )
      }
    }
  }
}

@Composable
fun SettingsButton(
  contentDesc: String,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 140),
    label = "settings_scale"
  )

  Surface(
    onClick = onSettingsClick,
    modifier = modifier
      .size(42.dp)
      .semantics { contentDescription = contentDesc }
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = if (isFocused) CardBgFocused else SurfaceGlass,
    border = BorderStroke(
      width = if (isFocused) 2.5.dp else 1.dp,
      color = if (isFocused) FocusRingWhite else Color(0x28FFFFFF)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      SettingsIcon(
        tint = if (isFocused) AccentCyan else TextPrimary,
        modifier = Modifier.size(20.dp)
      )
    }
  }
}

@Composable
fun SettingsIcon(
  tint: Color,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerRadius = size.minDimension * 0.3f
    val innerRadius = size.minDimension * 0.12f
    val strokeWidth = 2.dp.toPx()

    drawCircle(
      color = tint,
      radius = innerRadius,
      center = Offset(cx, cy),
      style = Stroke(width = strokeWidth)
    )
    drawCircle(
      color = tint,
      radius = outerRadius,
      center = Offset(cx, cy),
      style = Stroke(width = strokeWidth)
    )

    val teethCount = 8
    val teethLength = 3.5.dp.toPx()
    for (i in 0 until teethCount) {
      val angle = (i * 2 * Math.PI / teethCount).toFloat()
      val startX = cx + outerRadius * Math.cos(angle.toDouble()).toFloat()
      val startY = cy + outerRadius * Math.sin(angle.toDouble()).toFloat()
      val endX = cx + (outerRadius + teethLength) * Math.cos(angle.toDouble()).toFloat()
      val endY = cy + (outerRadius + teethLength) * Math.sin(angle.toDouble()).toFloat()

      drawLine(
        color = tint,
        start = Offset(startX, startY),
        end = Offset(endX, endY),
        strokeWidth = strokeWidth * 1.5f
      )
    }
  }
}

@Composable
fun InputsButton(
  contentDesc: String,
  onInputsClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 140),
    label = "inputs_scale"
  )

  Surface(
    onClick = onInputsClick,
    modifier = modifier
      .size(42.dp)
      .semantics { contentDescription = contentDesc }
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = if (isFocused) CardBgFocused else SurfaceGlass,
    border = BorderStroke(
      width = if (isFocused) 2.5.dp else 1.dp,
      color = if (isFocused) FocusRingWhite else Color(0x28FFFFFF)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      InputsIcon(
        tint = if (isFocused) AccentCyan else TextPrimary,
        modifier = Modifier.size(20.dp)
      )
    }
  }
}

@Composable
fun InputsIcon(
  tint: Color,
  modifier: Modifier = Modifier
) {
  Canvas(modifier = modifier) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val strokeWidth = 2.dp.toPx()

    val screenWidth = size.width * 0.7f
    val screenHeight = size.height * 0.45f
    val screenLeft = cx - screenWidth / 2f
    val screenTop = cy - screenHeight / 2.2f

    drawRoundRect(
      color = tint,
      topLeft = Offset(screenLeft, screenTop),
      size = Size(screenWidth, screenHeight),
      cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
      style = Stroke(width = strokeWidth)
    )

    val neckWidth = 6.dp.toPx()
    val neckHeight = 8.dp.toPx()
    drawLine(
      color = tint,
      start = Offset(cx, screenTop + screenHeight),
      end = Offset(cx, screenTop + screenHeight + neckHeight),
      strokeWidth = neckWidth
    )

    val baseWidth = size.width * 0.35f
    drawLine(
      color = tint,
      start = Offset(cx - baseWidth / 2f, screenTop + screenHeight + neckHeight),
      end = Offset(cx + baseWidth / 2f, screenTop + screenHeight + neckHeight),
      strokeWidth = strokeWidth * 1.5f
    )
  }
}

@Composable
fun InputsDrawer(
  inputs: List<TvInputData>,
  isEnglish: Boolean,
  onInputSelected: (TvInputData) -> Unit,
  onDismiss: () -> Unit,
  onSystemInputsClick: () -> Unit,
  onScreenMirroringClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val firstItemFocusRequester = remember { FocusRequester() }
  val systemMenuFocusRequester = remember { FocusRequester() }

  BackHandler(enabled = true) {
    onDismiss()
  }

  LaunchedEffect(inputs) {
    delay(140)
    try {
      if (inputs.isNotEmpty()) {
        firstItemFocusRequester.requestFocus()
      } else {
        systemMenuFocusRequester.requestFocus()
      }
    } catch (_: Exception) {
      runCatching { systemMenuFocusRequester.requestFocus() }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x77000000))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) { onDismiss() }
      .focusProperties { canFocus = false },
    contentAlignment = Alignment.CenterEnd
  ) {
    Surface(
      modifier = modifier
        .fillMaxHeight()
        .widthIn(max = 310.dp)
        .fillMaxWidth(0.84f)
        .safeDrawingPadding()
        .imePadding()
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          enabled = true
        ) { /* Stop propagation */ },
      color = Color(0xF5080B11),
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.horizontalGradient(listOf(Color(0x4D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 14.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp)
          ) {
            InputsIcon(tint = AccentCyan, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = if (isEnglish) "INPUT SOURCES" else "GİRİŞ KAYNAKLARI",
              color = AccentCyan,
              fontWeight = FontWeight.Black,
              style = MaterialTheme.typography.titleMedium
            )
          }

          if (inputs.isEmpty()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(150.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = if (isEnglish) "No input sources detected." else "Giriş kaynağı algılanamadı.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          } else {
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
            ) {
              items(inputs.size, key = { inputs[it].id }) { index ->
                val input = inputs[index]
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                  targetValue = if (isFocused) 1.03f else 1.0f,
                  animationSpec = tween(durationMillis = 120),
                  label = "input_scale"
                )
                val itemModifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier

                Surface(
                  onClick = { onInputSelected(input) },
                  modifier = itemModifier
                    .fillMaxWidth()
                    .graphicsLayer {
                      scaleX = scale
                      scaleY = scale
                    }
                    .onFocusChanged { isFocused = it.isFocused },
                  shape = RoundedCornerShape(10.dp),
                  color = if (isFocused) CardBgFocused else SurfaceGlass,
                  border = BorderStroke(
                    width = if (isFocused) 2.5.dp else 1.dp,
                    color = if (isFocused) FocusRingWhite else Color(0x1EFFFFFF)
                  )
                ) {
                  Row(
                    modifier = Modifier
                      .padding(horizontal = 10.dp, vertical = 9.dp)
                      .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                      Box(
                        modifier = Modifier
                          .size(32.dp)
                          .background(
                            color = if (isFocused) Color(0x2800E5FF) else Color(0x14FFFFFF),
                            shape = CircleShape
                          ),
                        contentAlignment = Alignment.Center
                      ) {
                        if (input.isPassthrough) {
                          Text(
                            text = "HD",
                            color = if (isFocused) AccentCyan else TextSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                          )
                        } else {
                          InputsIcon(
                            tint = if (isFocused) AccentCyan else TextSecondary,
                            modifier = Modifier.size(14.dp)
                          )
                        }
                      }

                      Spacer(modifier = Modifier.width(10.dp))

                      Column {
                        Text(
                          text = input.label,
                          color = TextPrimary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                          text = if (input.isConnected) {
                            if (isEnglish) "Signal Active" else "Sinyal Aktif"
                          } else {
                            if (isEnglish) "No Signal" else "Sinyal Yok"
                          },
                          color = if (input.isConnected) SuccessGreen else TextSecondary,
                          style = MaterialTheme.typography.labelSmall
                        )
                      }
                    }

                    Box(
                      modifier = Modifier
                        .size(7.dp)
                        .background(
                          color = if (input.isConnected) AccentCyan else Color(0x33FFFFFF),
                          shape = CircleShape
                        )
                    )
                  }
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          LightweightSettingsButton(
            text = if (isEnglish) "Screen Mirroring (Cast)" else "Ekran Yansıtma (Mirror)",
            onClick = onScreenMirroringClick
          )
          LightweightSettingsButton(
            text = if (isEnglish) "Open System Inputs Menu" else "Sistem Menüsünü Aç",
            onClick = onSystemInputsClick,
            modifier = Modifier.focusRequester(systemMenuFocusRequester)
          )
          LightweightSettingsButton(
            text = if (isEnglish) "Close" else "Kapat",
            onClick = onDismiss,
            highlight = true
          )
        }
      }
    }
  }
}

data class ChooserApp(
  val name: String,
  val packageName: String,
  val activityName: String,
  val icon: Drawable,
  val intentAction: String
)

fun getChooserApps(context: Context): List<ChooserApp> {
  val pm = context.packageManager
  val apps = mutableListOf<ChooserApp>()

  val queries = listOf(
    Intent(Intent.ACTION_GET_CONTENT).apply {
      type = "image/*"
      addCategory(Intent.CATEGORY_OPENABLE)
    } to Intent.ACTION_GET_CONTENT,
    Intent(Intent.ACTION_PICK).apply {
      type = "image/*"
    } to Intent.ACTION_PICK,
    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
      type = "image/*"
      addCategory(Intent.CATEGORY_OPENABLE)
    } to Intent.ACTION_OPEN_DOCUMENT
  )

  for ((intent, action) in queries) {
    try {
      val resolveInfos = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
      for (ri in resolveInfos) {
        val name = ri.loadLabel(pm).toString()
        val pkg = ri.activityInfo.packageName
        val act = ri.activityInfo.name
        val icon = ri.loadIcon(pm)
        apps.add(ChooserApp(name, pkg, act, icon, action))
      }
    } catch (e: Exception) {
      android.util.Log.e("TvLauncher", "Error querying $action", e)
    }
  }

  return apps.distinctBy { "${it.packageName}/${it.activityName}" }
}

@Composable
fun CustomPhotoPickerChooserDialog(
  apps: List<ChooserApp>,
  isEnglish: Boolean,
  onAppSelected: (ChooserApp) -> Unit,
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier
        .safeDrawingPadding()
        .widthIn(max = 420.dp)
        .fillMaxWidth(0.92f)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF5080B11),
      border = BorderStroke(
        width = 1.5.dp,
        brush = Brush.verticalGradient(listOf(Color(0x5500E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Text(
          text = if (isEnglish) "Select Photo Picker App" else "Resim Seçici Uygulama Seçin",
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (apps.isEmpty()) {
          Text(
            text = if (isEnglish) {
              "No installed photo picker app found!"
            } else {
              "Yüklü resim seçici uygulama bulunamadı!"
            },
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
          )

          val buttonFocusRequester = remember { FocusRequester() }
          LaunchedEffect(Unit) {
            delay(100)
            runCatching { buttonFocusRequester.requestFocus() }
          }

          LightweightSettingsButton(
            text = if (isEnglish) "Close" else "Kapat",
            onClick = onDismiss,
            modifier = Modifier.focusRequester(buttonFocusRequester),
            highlight = true
          )
        } else {
          val firstItemFocusRequester = remember { FocusRequester() }
          LaunchedEffect(Unit) {
            delay(100)
            runCatching { firstItemFocusRequester.requestFocus() }
          }

          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 320.dp)
              .verticalScroll(rememberScrollState())
          ) {
            apps.forEachIndexed { index, app ->
              var isFocused by remember { mutableStateOf(false) }
              val itemModifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier

              Surface(
                onClick = { onAppSelected(app) },
                modifier = itemModifier
                  .fillMaxWidth()
                  .onFocusChanged { isFocused = it.isFocused },
                shape = RoundedCornerShape(10.dp),
                color = if (isFocused) AccentCyan else SurfaceGlass,
                border = BorderStroke(
                  width = if (isFocused) 2.5.dp else 1.dp,
                  color = if (isFocused) FocusRingWhite else Color(0x22FFFFFF)
                )
              ) {
                Row(
                  modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  AndroidView(
                    factory = { ctx -> ImageView(ctx).apply { contentDescription = app.name } },
                    update = { it.setImageDrawable(app.icon) },
                    modifier = Modifier.size(36.dp)
                  )

                  Spacer(modifier = Modifier.width(12.dp))

                  Column {
                    Text(
                      text = app.name,
                      color = if (isFocused) BgStart else TextPrimary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                      text = app.packageName,
                      color = if (isFocused) BgStart.copy(alpha = 0.75f) else TextSecondary,
                      style = MaterialTheme.typography.labelSmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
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
fun AppOptionsDialog(
  app: AppInfo,
  isFavorite: Boolean,
  isEnglish: Boolean,
  onToggleFavorite: () -> Unit,
  onManageFolders: () -> Unit = {},
  onMoveApp: () -> Unit,
  onAppInfo: () -> Unit,
  onUninstall: () -> Unit,
  onDismiss: () -> Unit
) {
  var isClickEnabled by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    delay(650) // Cooldown to block ghost key release from long-press OK
    isClickEnabled = true
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier
        .safeDrawingPadding()
        .widthIn(max = 320.dp)
        .fillMaxWidth(0.90f)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF5080B11),
      border = BorderStroke(
        width = 1.5.dp,
        brush = Brush.verticalGradient(listOf(Color(0x5500E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .padding(18.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        AndroidView(
          factory = { ctx -> ImageView(ctx).apply { contentDescription = app.label } },
          update = { it.setImageDrawable(app.icon) },
          modifier = Modifier.size(48.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = app.label,
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        val options = if (isEnglish) {
          listOf(
            if (isFavorite) "Remove from Favorites" else "Add to Favorites",
            "📁 Add to / Remove from Folder",
            "Move App",
            "App Info",
            "Uninstall"
          )
        } else {
          listOf(
            if (isFavorite) "Favorilerden Çıkar" else "Favorilere Ekle",
            "📁 Klasöre Ekle / Çıkar",
            "Uygulamayı Taşı",
            "Uygulama Bilgisi",
            "Kaldır (Uninstall)"
          )
        }

        val firstItemFocusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
          delay(100)
          runCatching { firstItemFocusRequester.requestFocus() }
        }

        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          options.forEachIndexed { index, option ->
            var isOptionFocused by remember { mutableStateOf(false) }
            var isDownReceivedOnItem by remember { mutableStateOf(false) }
            val isDangerOpt = index == 4
            val itemModifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier
            val optionClickAction = {
              if (isClickEnabled) {
                isClickEnabled = false
                when (index) {
                  0 -> onToggleFavorite()
                  1 -> onManageFolders()
                  2 -> onMoveApp()
                  3 -> onAppInfo()
                  4 -> onUninstall()
                }
                onDismiss()
              }
            }

            Surface(
              onClick = optionClickAction,
              modifier = itemModifier
                .fillMaxWidth()
                .onFocusChanged {
                  isOptionFocused = it.isFocused
                  if (!it.isFocused) {
                    isDownReceivedOnItem = false
                  }
                }
                .onKeyEvent { keyEvent ->
                  val keyCode = keyEvent.nativeKeyEvent.keyCode
                  val isConfirm = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    keyCode == KeyEvent.KEYCODE_ENTER ||
                    keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                    keyCode == KeyEvent.KEYCODE_BUTTON_A ||
                    keyCode == KeyEvent.KEYCODE_BUTTON_SELECT
                  if (isConfirm) {
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                      if (keyEvent.nativeKeyEvent.repeatCount == 0) {
                        isDownReceivedOnItem = true
                      }
                      return@onKeyEvent true
                    } else if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
                      if (isDownReceivedOnItem) {
                        optionClickAction()
                      }
                      isDownReceivedOnItem = false
                      return@onKeyEvent true
                    }
                  }
                  false
                },
              shape = RoundedCornerShape(8.dp),
              color = when {
                isDangerOpt && isOptionFocused -> DangerRed
                isOptionFocused -> AccentCyan
                isDangerOpt -> Color(0x22C62828)
                else -> SurfaceGlass
              },
              border = BorderStroke(
                width = if (isOptionFocused) 2.5.dp else 1.dp,
                color = when {
                  isOptionFocused -> FocusRingWhite
                  isDangerOpt -> DangerRedBright.copy(alpha = 0.55f)
                  else -> Color(0x22FFFFFF)
                }
              )
            ) {
              Box(
                modifier = Modifier.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = option,
                  color = when {
                    isDangerOpt && isOptionFocused -> Color.White
                    isOptionFocused -> BgStart
                    else -> TextPrimary
                  },
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.bodyMedium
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
fun LauncherSettingsButton(
  contentDesc: String,
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 140),
    label = "launcher_settings_scale"
  )

  Surface(
    onClick = onSettingsClick,
    modifier = modifier
      .size(42.dp)
      .semantics { contentDescription = contentDesc }
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = if (isFocused) CardBgFocused else SurfaceGlass,
    border = BorderStroke(
      width = if (isFocused) 2.5.dp else 1.dp,
      color = if (isFocused) FocusRingWhite else Color(0x28FFFFFF)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      Canvas(modifier = Modifier.size(20.dp)) {
        val strokeWidth = 2.dp.toPx()
        val tint = if (isFocused) AccentCyan else TextPrimary

        drawLine(tint, Offset(2.dp.toPx(), 5.dp.toPx()), Offset(18.dp.toPx(), 5.dp.toPx()), strokeWidth)
        drawCircle(tint, 2.5.dp.toPx(), Offset(6.dp.toPx(), 5.dp.toPx()))

        drawLine(tint, Offset(2.dp.toPx(), 10.dp.toPx()), Offset(18.dp.toPx(), 10.dp.toPx()), strokeWidth)
        drawCircle(tint, 2.5.dp.toPx(), Offset(14.dp.toPx(), 10.dp.toPx()))

        drawLine(tint, Offset(2.dp.toPx(), 15.dp.toPx()), Offset(18.dp.toPx(), 15.dp.toPx()), strokeWidth)
        drawCircle(tint, 2.5.dp.toPx(), Offset(9.dp.toPx(), 15.dp.toPx()))
      }
    }
  }
}

@Composable
fun LauncherSettingsDrawer(
  currentColumns: Int,
  currentSortType: String,
  currentIconSize: String,
  backgroundType: String,
  currentTheme: String,
  customImageUri: String?,
  customBgStart: String,
  customBgEnd: String,
  allApps: List<AppInfo>,
  hiddenApps: Set<String>,
  resumeTrigger: Int,
  onColumnsSelected: (Int) -> Unit,
  onSortTypeSelected: (String) -> Unit,
  onIconSizeSelected: (String) -> Unit,
  onBackgroundTypeSelected: (String) -> Unit,
  onThemeSelected: (String) -> Unit,
  onCustomBgColorsSelected: (String, String) -> Unit,
  onSelectPhotoClick: () -> Unit,
  onRemovePhotoClick: () -> Unit,
  onToggleHideApp: (String) -> Unit,
  onSetDefaultLauncher: () -> Unit,
  onOpenAccessibilitySettings: () -> Unit,
  onRestoreOriginalLauncher: () -> Unit,
  onBackupSettingsClick: () -> Unit = {},
  onRestoreSettingsClick: () -> Unit = {},
  onClearRamClick: () -> Unit,
  onRestartLauncherClick: () -> Unit,
  screensaverTimeoutMin: Int = 5,
  screensaverFolder: String? = null,
  hasStorageAccess: Boolean = true,
  isEnglish: Boolean = false,
  networkLabel: String = "Wi-Fi",
  networkColor: Color = AccentCyan,
  isPrivateDnsActive: Boolean = false,
  hasUsbStorage: Boolean = false,
  remoteDeviceName: String? = null,
  remoteBatteryPercent: Int? = null,
  customFolders: List<AppFolder> = emptyList(),
  onCreateFolder: (String) -> Unit = {},
  onRenameFolder: (String, String) -> Unit = { _, _ -> },
  onDeleteFolder: (AppFolder) -> Unit = {},
  onToggleAppInFolder: (String, String) -> Unit = { _, _ -> },
  isBrowserRemoved: Boolean = false,
  isFileManagerRemoved: Boolean = false,
  isScreensaverRemoved: Boolean = false,
  isMediaViewerInstalled: Boolean = false,
  mediaViewerStatus: String? = null,
  githubApps: List<GitHubApkApp> = emptyList(),
  isLoadingGithubApps: Boolean = false,
  githubAppsStatus: String? = null,
  downloadingGithubRepo: String? = null,
  updateStatusMessage: String? = null,
  availableRelease: ReleaseInfo? = null,
  isCheckingUpdate: Boolean = false,
  onLanguageSelected: (String) -> Unit = {},
  onToggleBrowserRemoved: () -> Unit = {},
  onToggleFileManagerRemoved: () -> Unit = {},
  onToggleScreensaverRemoved: () -> Unit = {},
  onOpenScreensaverApp: () -> Unit = {},
  onMediaViewerClick: () -> Unit = {},
  onLoadGithubApps: (Boolean) -> Unit = {},
  onInstallGithubApp: (GitHubApkApp) -> Unit = {},
  initialSection: String = "main",
  onScreensaverTimeoutSelected: (Int) -> Unit = {},
  onRequestStoragePermission: () -> Unit = {},
  onCheckUpdates: () -> Unit = {},
  onInstallUpdate: () -> Unit = {},
  onOpenSystemFolderPicker: () -> Unit = {},
  onSelectScreensaverFolder: (String?) -> Unit = {},
  onStartScreensaverNow: () -> Unit = {},
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier
) {
  var currentSection by remember(initialSection) { mutableStateOf(initialSection) }
  var activeColorTarget by remember { mutableStateOf("start") }
  var browsingFolderPath by remember { mutableStateOf<String?>(null) }
  var selectedManageFolderId by remember { mutableStateOf<String?>(null) }

  // Async off-main-thread directory state for screensaverFolderSection
  var storageRoots by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
  var quickPresets by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
  var subDirs by remember { mutableStateOf<List<File>>(emptyList()) }
  var imageCount by remember { mutableStateOf(0) }
  var isLoadingDirs by remember { mutableStateOf(false) }

  LaunchedEffect(currentSection, browsingFolderPath, hasStorageAccess, resumeTrigger) {
    if (currentSection == "screensaver_folder") {
      isLoadingDirs = true
      val path = browsingFolderPath
      if (path != null) {
        val (dirs, count) = withContext(Dispatchers.IO) {
          ScreensaverMediaLoader.listSubDirectories(path) to ScreensaverMediaLoader.countImagesInDir(path)
        }
        subDirs = dirs
        imageCount = count
      } else {
        val (roots, presets) = withContext(Dispatchers.IO) {
          ScreensaverMediaLoader.getStorageRoots() to ScreensaverMediaLoader.getQuickFolderPresets()
        }
        storageRoots = roots
        quickPresets = presets
      }
      isLoadingDirs = false
    }
  }

  val mainSectionFocusRequester = remember { FocusRequester() }
  val hideAppsSectionFocusRequester = remember { FocusRequester() }
  val colorPickerSectionFocusRequester = remember { FocusRequester() }
  val extraSectionFocusRequester = remember { FocusRequester() }
  val closeButtonFocusRequester = remember { FocusRequester() }
  val settingsListState = rememberLazyListState()

  fun navigateBackInSettings() {
    // Pop subdirectory stack first when browsing inside screensaver_folder
    if (currentSection == "screensaver_folder" && browsingFolderPath != null) {
      val parent = File(browsingFolderPath!!).parentFile
      browsingFolderPath = if (parent != null && parent.absolutePath != "/storage" && parent.absolutePath != "/") {
        parent.absolutePath
      } else {
        null
      }
      return
    }
    if (currentSection == "main" || (initialSection != "main" && currentSection == initialSection)) {
      onDismiss()
      return
    }
    runCatching { closeButtonFocusRequester.requestFocus() }
    currentSection = when (currentSection) {
      "hide_apps", "github_apps" -> "apps"
      "folder_apps" -> "folders"
      "color_picker" -> "appearance"
      "screensaver_folder" -> "screensaver"
      else -> "main"
    }
  }

  BackHandler(enabled = true) {
    navigateBackInSettings()
  }

  LaunchedEffect(currentSection, browsingFolderPath, resumeTrigger) {
    delay(45)
    val targetRequester = when (currentSection) {
      "hide_apps" -> hideAppsSectionFocusRequester
      "color_picker" -> colorPickerSectionFocusRequester
      "screensaver_folder", "github_apps", "apps", "folders", "folder_apps", "screensaver", "private_dns", "language", "about", "system" -> extraSectionFocusRequester
      else -> mainSectionFocusRequester
    }
    runCatching { targetRequester.requestFocus() }.onFailure {
      runCatching { closeButtonFocusRequester.requestFocus() }
    }
  }

  val settingsContext = LocalContext.current
  var dnsLiveSummary by remember { mutableStateOf("") }
  LaunchedEffect(currentSection, isEnglish, resumeTrigger) {
    dnsLiveSummary = withContext(Dispatchers.IO) {
      val st = PrivateDnsManager.readState(settingsContext)
      when {
        !st.isSupported -> "Android 9+"
        st.mode == PrivateDnsManager.MODE_HOSTNAME && st.specifier.isNotBlank() -> st.specifier
        st.mode == PrivateDnsManager.MODE_OFF -> if (isEnglish) "Off" else "Kapalı"
        else -> if (isEnglish) "Automatic" else "Otomatik"
      }
    }
  }
  val currentAppVersion = remember { UpdateChecker.getCurrentVersionName(settingsContext) }
  val backDesc = if (isEnglish) "Back" else "Geri"
  val closeDesc = if (isEnglish) "Close settings" else "Ayarları kapat"

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x77000000))
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) { onDismiss() }
      .focusProperties { canFocus = false },
    contentAlignment = Alignment.CenterEnd
  ) {
    Surface(
      modifier = modifier
        .fillMaxHeight()
        .widthIn(max = 370.dp)
        .fillMaxWidth(0.90f)
        .safeDrawingPadding()
        .imePadding()
        .onPreviewKeyEvent { ev ->
          if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
            ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BACK
          ) {
            navigateBackInSettings()
            true
          } else false
        }
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          enabled = true
        ) { /* Stop propagation */ },
      color = Color(0xF5080B11),
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.horizontalGradient(listOf(Color(0x4D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Column(modifier = Modifier.weight(1f)) {
          // Header Row with Visible Focus Rings on ← and ✕
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
              .fillMaxWidth()
              .padding(bottom = 14.dp)
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
              if (currentSection != "main") {
                var isBackArrowFocused by remember { mutableStateOf(false) }
                Surface(
                  onClick = { navigateBackInSettings() },
                  shape = CircleShape,
                  color = if (isBackArrowFocused) CardBgFocused else Color(0x16FFFFFF),
                  border = BorderStroke(
                    width = if (isBackArrowFocused) 2.5.dp else 1.dp,
                    color = if (isBackArrowFocused) FocusRingWhite else Color(0x28FFFFFF)
                  ),
                  modifier = Modifier
                    .size(34.dp)
                    .semantics { contentDescription = backDesc }
                    .onFocusChanged { isBackArrowFocused = it.isFocused }
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = "←",
                      color = if (isBackArrowFocused) FocusRingWhite else AccentCyan,
                      fontWeight = FontWeight.Bold,
                      fontSize = 18.sp
                    )
                  }
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text(
                text = when (currentSection) {
                  "appearance" -> if (isEnglish) "APPEARANCE & THEME" else "GÖRÜNÜM & TEMA"
                  "apps" -> if (isEnglish) "APPS & STORE" else "UYGULAMALAR & MAĞAZA"
                  "folders" -> if (isEnglish) "CUSTOM FOLDERS" else "ÖZEL KLASÖRLER"
                  "folder_apps" -> if (isEnglish) "FOLDER APPS" else "KLASÖR UYGULAMALARI"
                  "screensaver" -> if (isEnglish) "SCREENSAVER" else "EKRAN KORUYUCU"
                  "private_dns" -> if (isEnglish) "PRIVATE DNS (DoT)" else "ÖZEL DNS (DoT)"
                  "language" -> if (isEnglish) "LANGUAGE / DİL" else "DİL / LANGUAGE"
                  "system" -> if (isEnglish) "SYSTEM & DEFAULT" else "SİSTEM & VARSAYILAN"
                  "about" -> if (isEnglish) "UPDATES & ABOUT" else "GÜNCELLEME & HAKKINDA"
                  "hide_apps" -> if (isEnglish) "HIDE APPS" else "UYGULAMALARI GİZLE"
                  "color_picker" -> if (isEnglish) "COLOR PICKER" else "RENK SEÇİCİ"
                  "screensaver_folder" -> if (isEnglish) "SCREENSAVER FOLDER" else "EKRAN KORUYUCU DİZİNİ"
                  "github_apps" -> if (isEnglish) "EROL DIZDAR APPS" else "EROL DİZDAR UYGULAMALARI"
                  else -> if (isEnglish) "LAUNCHER SETTINGS" else "LAUNCHER AYARLARI"
                },
                color = AccentCyan,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }

            var isCloseFocused by remember { mutableStateOf(false) }
            Surface(
              onClick = { onDismiss() },
              shape = CircleShape,
              color = if (isCloseFocused) CardBgFocused else Color(0x16FFFFFF),
              modifier = Modifier
                .size(34.dp)
                .focusRequester(closeButtonFocusRequester)
                .semantics { contentDescription = closeDesc }
                .onFocusChanged { isCloseFocused = it.isFocused },
              border = BorderStroke(
                width = if (isCloseFocused) 2.5.dp else 1.dp,
                color = if (isCloseFocused) FocusRingWhite else Color(0x28FFFFFF)
              )
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = "✕",
                  color = if (isCloseFocused) FocusRingWhite else TextPrimary,
                  fontWeight = FontWeight.Bold,
                  fontSize = 14.sp
                )
              }
            }
          }

          // Scrollable content with subtle bottom fade hint when more items exist below
          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
              state = settingsListState,
              verticalArrangement = Arrangement.spacedBy(10.dp),
              contentPadding = PaddingValues(bottom = 14.dp, top = 2.dp, start = 2.dp, end = 2.dp),
              modifier = Modifier.fillMaxSize()
            ) {
              if (currentSection == "main") {
                item(key = "settings_status_strip_main") {
                  SettingsStatusStrip(
                    isEnglish = isEnglish,
                    networkLabel = networkLabel,
                    networkColor = networkColor,
                    isPrivateDnsActive = isPrivateDnsActive,
                    hasUsbStorage = hasUsbStorage,
                    remoteDeviceName = remoteDeviceName,
                    remoteBatteryPercent = remoteBatteryPercent
                  )
                }
                settingsMainCategoryMenu(
                  isEnglish = isEnglish,
                  gridColumns = currentColumns,
                  presetTheme = currentTheme,
                  screensaverTimeoutMin = screensaverTimeoutMin,
                  dnsSummary = dnsLiveSummary,
                  appVersion = currentAppVersion,
                  hasUpdateAvailable = availableRelease?.isUpdateAvailable == true,
                  customFoldersCount = customFolders.size,
                  firstFocusRequester = mainSectionFocusRequester,
                  onSelectCategory = { cat ->
                    runCatching { closeButtonFocusRequester.requestFocus() }
                    currentSection = cat
                  }
                )
              } else if (currentSection == "appearance") {
                // 1. Grid Size Section
                item(key = "grid_size") {
                  Column {
                    Text(
                      text = if (isEnglish) "GRID COLUMNS" else "IZGARA BOYUTU (SÜTUN)",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val columnsOptions = listOf(6, 7, 8, 9, 10, 11)
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      columnsOptions.forEachIndexed { idx, cols ->
                        var isOptFocused by remember { mutableStateOf(false) }
                        val itemMod = if (idx == 0) Modifier.focusRequester(mainSectionFocusRequester) else Modifier
                        val isSelected = currentColumns == cols

                        Surface(
                          onClick = { onColumnsSelected(cols) },
                          modifier = itemMod
                            .weight(1f)
                            .onFocusChanged { isOptFocused = it.isFocused },
                          shape = RoundedCornerShape(6.dp),
                          color = when {
                            isOptFocused -> AccentCyan
                            isSelected -> Color(0x3300E5FF)
                            else -> SurfaceGlass
                          },
                          border = BorderStroke(
                            width = if (isOptFocused) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                              isOptFocused -> FocusRingWhite
                              isSelected -> AccentCyan
                              else -> Color(0x22FFFFFF)
                            }
                          )
                        ) {
                          Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                          ) {
                            Text(
                              text = cols.toString(),
                              color = if (isOptFocused) BgStart else if (isSelected) AccentCyan else TextPrimary,
                              fontWeight = FontWeight.Bold,
                              style = MaterialTheme.typography.bodySmall
                            )
                          }
                        }
                      }
                    }
                  }
                }

                // 2. App Icon / Card Size Section
                item(key = "icon_size") {
                  Column {
                    Text(
                      text = if (isEnglish) "APP CARD & ICON SIZE" else "UYGULAMA İKON BOYUTU",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val sizeOptions = if (isEnglish) {
                      listOf(
                        "small" to "Small",
                        "standard" to "Std",
                        "large" to "Large",
                        "extra_large" to "XL"
                      )
                    } else {
                      listOf(
                        "small" to "Küçük",
                        "standard" to "Standart",
                        "large" to "Büyük",
                        "extra_large" to "Ç. Büyük"
                      )
                    }

                    Row(
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      sizeOptions.forEach { (sizeKey, label) ->
                        val isSelected = currentIconSize == sizeKey
                        var isOptFocused by remember { mutableStateOf(false) }

                        Surface(
                          onClick = { onIconSizeSelected(sizeKey) },
                          modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isOptFocused = it.isFocused },
                          shape = RoundedCornerShape(6.dp),
                          color = when {
                            isOptFocused -> AccentCyan
                            isSelected -> Color(0x3300E5FF)
                            else -> SurfaceGlass
                          },
                          border = BorderStroke(
                            width = if (isOptFocused) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                              isOptFocused -> FocusRingWhite
                              isSelected -> AccentCyan
                              else -> Color(0x22FFFFFF)
                            }
                          )
                        ) {
                          Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                          ) {
                            Text(
                              text = label,
                              color = if (isOptFocused) BgStart else if (isSelected) AccentCyan else TextPrimary,
                              fontWeight = FontWeight.Bold,
                              fontSize = 12.sp,
                              maxLines = 1
                            )
                          }
                        }
                      }
                    }
                  }
                }

                // 3. Sort Type Section
                item(key = "sort_type") {
                  Column {
                    Text(
                      text = if (isEnglish) "APP SORT ORDER" else "UYGULAMA SIRALAMASI",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val sortOptions = if (isEnglish) {
                      listOf(
                        "custom" to "Custom Order (Manual)",
                        "alphabetical" to "Alphabetical (A–Z)"
                      )
                    } else {
                      listOf(
                        "custom" to "Özel Sıralama (Manuel)",
                        "alphabetical" to "Alfabetik (A-Z)"
                      )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                      sortOptions.forEach { (type, label) ->
                        val isSelected = currentSortType == type
                        LightweightSettingsButton(
                          text = if (isSelected) "✓ $label" else label,
                          highlight = isSelected,
                          onClick = { onSortTypeSelected(type) }
                        )
                      }
                    }
                  }
                }

                // 4. Background Settings Section
                item(key = "bg_style") {
                  Column {
                    Text(
                      text = if (isEnglish) "BACKGROUND STYLE" else "ARKAPLAN STİLİ",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val bgStyles = if (isEnglish) {
                      listOf(
                        "preset" to "Themes",
                        "custom_color" to "Color",
                        "custom_image" to "Photo"
                      )
                    } else {
                      listOf(
                        "preset" to "Temalar",
                        "custom_color" to "Özel Renk",
                        "custom_image" to "Fotoğraf"
                      )
                    }

                    Row(
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      bgStyles.forEach { (type, label) ->
                        val isSelected = backgroundType == type
                        var isOptFocused by remember { mutableStateOf(false) }

                        Surface(
                          onClick = {
                            onBackgroundTypeSelected(type)
                            if (type == "custom_color") {
                              currentSection = "color_picker"
                            }
                          },
                          modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isOptFocused = it.isFocused },
                          shape = RoundedCornerShape(6.dp),
                          color = when {
                            isOptFocused -> AccentCyan
                            isSelected -> Color(0x3300E5FF)
                            else -> SurfaceGlass
                          },
                          border = BorderStroke(
                            width = if (isOptFocused) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                            color = when {
                              isOptFocused -> FocusRingWhite
                              isSelected -> AccentCyan
                              else -> Color(0x22FFFFFF)
                            }
                          )
                        ) {
                          Box(
                            modifier = Modifier.padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                          ) {
                            Text(
                              text = label,
                              color = if (isOptFocused) BgStart else if (isSelected) AccentCyan else TextPrimary,
                              fontWeight = FontWeight.Bold,
                              fontSize = 12.sp,
                              maxLines = 1
                            )
                          }
                        }
                      }
                    }
                  }
                }

                if (backgroundType == "preset") {
                  item(key = "theme_colors") {
                    Column {
                      Text(
                        text = if (isEnglish) "THEME PRESETS" else "ARKAPLAN TEMA RENKLERİ",
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                      )
                      Spacer(modifier = Modifier.height(6.dp))

                      val themeOptions = listOf(
                        "obsidian" to "Obsidian",
                        "midnight" to "Midnight",
                        "emerald" to "Emerald",
                        "sunset" to "Sunset",
                        "crimson" to "Crimson"
                      )

                      LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                      ) {
                        items(themeOptions.size) { idx ->
                          val (themeName, themeLabel) = themeOptions[idx]
                          val isSelected = currentTheme == themeName
                          var isOptFocused by remember { mutableStateOf(false) }

                          Surface(
                            onClick = { onThemeSelected(themeName) },
                            modifier = Modifier.onFocusChanged { isOptFocused = it.isFocused },
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                              isOptFocused -> AccentCyan
                              isSelected -> Color(0x3300E5FF)
                              else -> SurfaceGlass
                            },
                            border = BorderStroke(
                              width = if (isOptFocused) 2.5.dp else if (isSelected) 1.5.dp else 1.dp,
                              color = when {
                                isOptFocused -> FocusRingWhite
                                isSelected -> AccentCyan
                                else -> Color(0x22FFFFFF)
                              }
                            )
                          ) {
                            Box(
                              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                              contentAlignment = Alignment.Center
                            ) {
                              Text(
                                text = themeLabel,
                                color = if (isOptFocused) BgStart else if (isSelected) AccentCyan else TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                              )
                            }
                          }
                        }
                      }
                    }
                  }
                }

                if (backgroundType == "custom_color") {
                  item(key = "custom_color_edit") {
                    LightweightSettingsButton(
                      text = if (isEnglish) "Edit Color Palette" else "Renk Paletini Düzenle",
                      highlight = true,
                      onClick = {
                        runCatching { closeButtonFocusRequester.requestFocus() }
                        currentSection = "color_picker"
                      }
                    )
                  }
                }

                if (backgroundType == "custom_image") {
                  item(key = "custom_image_options") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                      LightweightSettingsButton(
                        text = if (customImageUri != null) {
                          if (isEnglish) "Change Photo (Gallery)" else "Fotoğrafı Değiştir (Galeri)"
                        } else {
                          if (isEnglish) "Select Photo (Gallery)" else "Fotoğraf Seç (Galeri)"
                        },
                        highlight = true,
                        onClick = onSelectPhotoClick
                      )

                      if (customImageUri != null) {
                        LightweightSettingsButton(
                          text = if (isEnglish) "Remove Custom Photo" else "Özel Fotoğrafı Kaldır",
                          isDanger = true,
                          onClick = onRemovePhotoClick
                        )
                      }
                    }
                  }
                }

              } else if (currentSection == "system") {
                item(key = "settings_status_strip_system") {
                  SettingsStatusStrip(
                    isEnglish = isEnglish,
                    networkLabel = networkLabel,
                    networkColor = networkColor,
                    isPrivateDnsActive = isPrivateDnsActive,
                    hasUsbStorage = hasUsbStorage,
                    remoteDeviceName = remoteDeviceName,
                    remoteBatteryPercent = remoteBatteryPercent
                  )
                }
                // Default Launcher Manager Options
                item(key = "default_launcher") {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = if (isEnglish) "DEFAULT LAUNCHER SETTINGS" else "VARSAYILAN UYGULAMA AYARLARI",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "Set Dizdar Launcher as Default (Accessibility)" else "Dizdar Launcher'ı Varsayılan Yap (Erişilebilirlik)",
                      onClick = onOpenAccessibilitySettings,
                      modifier = Modifier.focusRequester(extraSectionFocusRequester),
                      highlight = true
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "System Default Home Settings (Role)" else "Sistem Varsayılan Ana Ekran Ayarı",
                      onClick = onSetDefaultLauncher
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "Restore Original Stock Launcher" else "Orijinal Arayüze Geri Dön",
                      onClick = onRestoreOriginalLauncher,
                      isDanger = true
                    )
                  }
                }

                // Backup & Restore Layout/Settings
                item(key = "backup_restore") {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = if (isEnglish) "BACKUP & RESTORE LAYOUT" else "YEDEKLEME & GERİ YÜKLEME",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "💾 Export Layout & Settings Backup" else "💾 Ayarları ve Düzeni Yedekle",
                      onClick = onBackupSettingsClick,
                      highlight = true
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "📥 Restore Settings from Backup" else "📥 Yedekten Geri Yükle",
                      onClick = onRestoreSettingsClick
                    )
                  }
                }

                // RAM & System Tools
                item(key = "system_tools") {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      text = if (isEnglish) "DIAGNOSTICS & SYSTEM TOOLS" else "TANI VE SİSTEM ARAÇLARI",
                      color = TextSecondary,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.labelSmall
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "RAM & Cache Cleanup (Boost)" else "RAM & Önbellek Temizliği (Hızlandırma)",
                      onClick = onClearRamClick
                    )
                    LightweightSettingsButton(
                      text = if (isEnglish) "Restart Launcher" else "Başlatıcıyı Yeniden Başlat",
                      onClick = onRestartLauncherClick
                    )
                  }
                }

              } else if (currentSection == "apps") {
                appsManagementSection(
                  isEnglish = isEnglish,
                  isBrowserRemoved = isBrowserRemoved,
                  isFileManagerRemoved = isFileManagerRemoved,
                  isScreensaverRemoved = isScreensaverRemoved,
                  isMediaViewerInstalled = isMediaViewerInstalled,
                  mediaViewerStatus = mediaViewerStatus,
                  focusRequester = extraSectionFocusRequester,
                  onOpenHideApps = {
                    runCatching { closeButtonFocusRequester.requestFocus() }
                    currentSection = "hide_apps"
                  },
                  onOpenGithubApps = {
                    runCatching { closeButtonFocusRequester.requestFocus() }
                    currentSection = "github_apps"
                    onLoadGithubApps(false)
                  },
                  onMediaViewerClick = onMediaViewerClick,
                  onToggleBrowserRemoved = onToggleBrowserRemoved,
                  onToggleFileManagerRemoved = onToggleFileManagerRemoved,
                  onToggleScreensaverRemoved = onToggleScreensaverRemoved
                )
              } else if (currentSection == "folders") {
                customFoldersSection(
                  isEnglish = isEnglish,
                  folders = customFolders,
                  focusRequester = extraSectionFocusRequester,
                  onCreateFolder = { name -> onCreateFolder(name) },
                  onRenameFolder = { folder, newName -> onRenameFolder(folder.id, newName) },
                  onManageFolderApps = { folder ->
                    runCatching { closeButtonFocusRequester.requestFocus() }
                    selectedManageFolderId = folder.id
                    currentSection = "folder_apps"
                  },
                  onDeleteFolder = { folder -> onDeleteFolder(folder) }
                )
              } else if (currentSection == "folder_apps") {
                val managedFolder = customFolders.firstOrNull { it.id == selectedManageFolderId }
                if (managedFolder != null) {
                  folderAppsManagementSection(
                    isEnglish = isEnglish,
                    folder = managedFolder,
                    allApps = allApps,
                    focusRequester = extraSectionFocusRequester,
                    onToggleAppInFolder = { pkg -> onToggleAppInFolder(managedFolder.id, pkg) }
                  )
                } else {
                  item(key = "folder_missing") {
                    Text(
                      text = if (isEnglish) "Folder not found." else "Klasör bulunamadı.",
                      color = TextSecondary,
                      style = MaterialTheme.typography.bodySmall
                    )
                  }
                }
              } else if (currentSection == "screensaver") {
                screensaverSubMenuSection(
                  isEnglish = isEnglish,
                  screensaverTimeoutMin = screensaverTimeoutMin,
                  screensaverFolder = screensaverFolder,
                  focusRequester = extraSectionFocusRequester,
                  onScreensaverTimeoutSelected = onScreensaverTimeoutSelected,
                  onOpenFolderSettings = {
                    runCatching { closeButtonFocusRequester.requestFocus() }
                    currentSection = "screensaver_folder"
                  },
                  onOpenScreensaverApp = onOpenScreensaverApp,
                  onStartScreensaverNow = onStartScreensaverNow
                )
              } else if (currentSection == "private_dns") {
                privateDnsSettingsSection(
                  isEnglish = isEnglish,
                  focusRequester = extraSectionFocusRequester
                )
              } else if (currentSection == "language") {
                languageSettingsSection(
                  isEnglish = isEnglish,
                  focusRequester = extraSectionFocusRequester,
                  onLanguageSelected = onLanguageSelected
                )
              } else if (currentSection == "about") {
                aboutAndUpdatesSection(
                  isEnglish = isEnglish,
                  updateStatusMessage = updateStatusMessage,
                  availableRelease = availableRelease,
                  isCheckingUpdate = isCheckingUpdate,
                  focusRequester = extraSectionFocusRequester,
                  onCheckUpdates = onCheckUpdates,
                  onInstallUpdate = onInstallUpdate
                )
              } else if (currentSection == "github_apps") {
                githubApkAppsSection(
                  isEnglish = isEnglish,
                  apps = githubApps,
                  isLoading = isLoadingGithubApps,
                  statusMessage = githubAppsStatus,
                  downloadingRepo = downloadingGithubRepo,
                  focusRequester = extraSectionFocusRequester,
                  onRefresh = { onLoadGithubApps(true) },
                  onInstallApp = onInstallGithubApp
                )
              } else if (currentSection == "screensaver_folder") {
                screensaverFolderSection(
                  isEnglish = isEnglish,
                  currentFolder = screensaverFolder,
                  browsingPath = browsingFolderPath,
                  hasStorageAccess = hasStorageAccess,
                  storageRoots = storageRoots,
                  quickPresets = quickPresets,
                  subDirs = subDirs,
                  imageCount = imageCount,
                  isLoadingDirs = isLoadingDirs,
                  focusRequester = extraSectionFocusRequester,
                  onNavigateToPath = { browsingFolderPath = it },
                  onRequestStoragePermission = onRequestStoragePermission,
                  onOpenSystemFolderPicker = onOpenSystemFolderPicker,
                  onSelectPresetFolder = { folder ->
                    browsingFolderPath = null
                    onSelectScreensaverFolder(folder)
                    currentSection = "screensaver"
                  }
                )
              } else if (currentSection == "color_picker") {
                item(key = "picker_preview") {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                  ) {
                    var isStartFoc by remember { mutableStateOf(false) }
                    val isStartActive = activeColorTarget == "start"
                    Surface(
                      onClick = { activeColorTarget = "start" },
                      modifier = Modifier
                        .focusRequester(colorPickerSectionFocusRequester)
                        .weight(1f)
                        .onFocusChanged { isStartFoc = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = when {
                        isStartFoc -> AccentCyan
                        isStartActive -> Color(0x3300E5FF)
                        else -> SurfaceGlass
                      },
                      border = BorderStroke(
                        width = if (isStartFoc) 2.5.dp else if (isStartActive) 1.5.dp else 1.dp,
                        color = if (isStartFoc) FocusRingWhite else if (isStartActive) AccentCyan else Color(0x22FFFFFF)
                      )
                    ) {
                      Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                      ) {
                        Text(
                          text = if (isEnglish) "START" else "BAŞLANGIÇ",
                          color = if (isStartFoc) BgStart else if (isStartActive) AccentCyan else TextSecondary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val parsedStartColor = remember(customBgStart) {
                          try { Color(android.graphics.Color.parseColor(customBgStart)) } catch (_: Exception) { BgStart }
                        }
                        Box(
                          modifier = Modifier
                            .size(32.dp)
                            .background(parsedStartColor, RoundedCornerShape(6.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        )
                      }
                    }

                    var isEndFoc by remember { mutableStateOf(false) }
                    val isEndActive = activeColorTarget == "end"
                    Surface(
                      onClick = { activeColorTarget = "end" },
                      modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { isEndFoc = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = when {
                        isEndFoc -> AccentCyan
                        isEndActive -> Color(0x3300E5FF)
                        else -> SurfaceGlass
                      },
                      border = BorderStroke(
                        width = if (isEndFoc) 2.5.dp else if (isEndActive) 1.5.dp else 1.dp,
                        color = if (isEndFoc) FocusRingWhite else if (isEndActive) AccentCyan else Color(0x22FFFFFF)
                      )
                    ) {
                      Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                      ) {
                        Text(
                          text = if (isEnglish) "END" else "BİTİŞ",
                          color = if (isEndFoc) BgStart else if (isEndActive) AccentCyan else TextSecondary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.labelSmall
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val parsedEndColor = remember(customBgEnd) {
                          try { Color(android.graphics.Color.parseColor(customBgEnd)) } catch (_: Exception) { BgEnd }
                        }
                        Box(
                          modifier = Modifier
                            .size(32.dp)
                            .background(parsedEndColor, RoundedCornerShape(6.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        )
                      }
                    }
                  }
                }

                item(key = "picker_title") {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = if (activeColorTarget == "start") {
                      if (isEnglish) "SELECT START COLOR" else "BAŞLANGIÇ RENGİ SEÇİNİZ"
                    } else {
                      if (isEnglish) "SELECT END COLOR" else "BİTİŞ RENGİ SEÇİNİZ"
                    },
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                }

                val rows = (0 until 4).map { r -> ColorPickerPresets.subList(r * 4, (r + 1) * 4) }
                rows.forEachIndexed { rIndex, rowColors ->
                  item(key = "color_row_$rIndex") {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      rowColors.forEach { colColor ->
                        var isColorCircleFocused by remember { mutableStateOf(false) }
                        val colorHex = String.format("#%06X", 0xFFFFFF and colColor.toArgb())
                        val currentHex = if (activeColorTarget == "start") customBgStart else customBgEnd
                        val isSelectedColor = currentHex.uppercase() == colorHex.uppercase()

                        Surface(
                          onClick = {
                            if (activeColorTarget == "start") {
                              onCustomBgColorsSelected(colorHex, customBgEnd)
                            } else {
                              onCustomBgColorsSelected(customBgStart, colorHex)
                            }
                          },
                          modifier = Modifier
                            .size(44.dp)
                            .semantics { contentDescription = colorHex }
                            .onFocusChanged { isColorCircleFocused = it.isFocused },
                          shape = CircleShape,
                          color = colColor,
                          border = BorderStroke(
                            width = if (isColorCircleFocused) 3.dp else if (isSelectedColor) 2.dp else 1.dp,
                            color = when {
                              isColorCircleFocused -> FocusRingWhite
                              isSelectedColor -> AccentCyan
                              else -> Color.White.copy(alpha = 0.2f)
                            }
                          )
                        ) {
                          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (isSelectedColor) {
                              Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                          }
                        }
                      }
                    }
                  }
                }
              } else if (currentSection == "hide_apps") {
                item {
                  Text(
                    text = if (isEnglish) "SELECT APPS TO HIDE" else "GİZLENECEK UYGULAMALARI SEÇİN",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                }

                items(allApps.size, key = { "hide_${allApps[it].packageName}" }) { idx ->
                  val app = allApps[idx]
                  val isHidden = hiddenApps.contains(app.packageName)
                  var isAppRowFocused by remember { mutableStateOf(false) }
                  val itemMod = if (idx == 0) Modifier.focusRequester(hideAppsSectionFocusRequester) else Modifier

                  Surface(
                    onClick = { onToggleHideApp(app.packageName) },
                    modifier = itemMod
                      .fillMaxWidth()
                      .onFocusChanged { isAppRowFocused = it.isFocused },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isAppRowFocused) CardBgFocused else SurfaceGlass,
                    border = BorderStroke(
                      width = if (isAppRowFocused) 2.5.dp else 1.dp,
                      color = if (isAppRowFocused) FocusRingWhite else Color(0x1EFFFFFF)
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
                          factory = { ctx -> ImageView(ctx).apply { contentDescription = app.label } },
                          update = { it.setImageDrawable(app.icon) },
                          modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                          text = app.label,
                          color = if (isHidden) TextSecondary else TextPrimary,
                          style = MaterialTheme.typography.bodyMedium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          textDecoration = if (isHidden) TextDecoration.LineThrough else null
                        )
                      }
                      Box(
                        modifier = Modifier
                          .size(22.dp)
                          .background(
                            color = if (isHidden) DangerRed else Color(0x1EFFFFFF),
                            shape = RoundedCornerShape(5.dp)
                          )
                          .border(
                            width = 1.dp,
                            color = if (isHidden) DangerRedBright else Color.White.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(5.dp)
                          ),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          text = if (isHidden) "✕" else "✓",
                          color = if (isHidden) Color.White else AccentCyan,
                          fontSize = 12.sp,
                          fontWeight = FontWeight.Bold
                        )
                      }
                    }
                  }
                }
              }
            }

            // Visible scroll hint gradient when more items exist below viewport
            if (settingsListState.canScrollForward) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(28.dp)
                  .align(Alignment.BottomCenter)
                  .background(
                    Brush.verticalGradient(
                      colors = listOf(Color.Transparent, Color(0xEE080B11))
                    )
                  ),
                contentAlignment = Alignment.BottomCenter
              ) {
                Text(
                  text = "⌄",
                  color = AccentCyan.copy(alpha = 0.85f),
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Footer Back/Close button unified with navigateBackInSettings() + localized
        var isFooterCloseFocused by remember { mutableStateOf(false) }
        val isSubSection = currentSection != "main" && !(initialSection != "main" && currentSection == initialSection && browsingFolderPath == null)
        Surface(
          onClick = { navigateBackInSettings() },
          modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFooterCloseFocused = it.isFocused },
          shape = RoundedCornerShape(8.dp),
          color = if (isFooterCloseFocused) AccentCyan else SurfaceGlass,
          border = BorderStroke(
            width = if (isFooterCloseFocused) 2.5.dp else 1.dp,
            color = if (isFooterCloseFocused) FocusRingWhite else Color(0x28FFFFFF)
          )
        ) {
          Box(
            modifier = Modifier.padding(vertical = 9.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = if (isSubSection) {
                if (isEnglish) "Back" else "Geri"
              } else {
                if (isEnglish) "Close" else "Kapat"
              },
              color = if (isFooterCloseFocused) BgStart else TextPrimary,
              fontWeight = FontWeight.Bold,
              style = MaterialTheme.typography.bodyMedium
            )
          }
        }
      }
    }
  }
}

@Composable
fun MirroringHelpDialog(
  isEnglish: Boolean,
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier
        .safeDrawingPadding()
        .widthIn(max = 460.dp)
        .fillMaxWidth(0.92f)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF5080B11),
      border = BorderStroke(
        width = 1.5.dp,
        brush = Brush.verticalGradient(listOf(Color(0x5500E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .padding(22.dp)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Text(
          text = if (isEnglish) "Screen Mirroring Guide" else "Ekran Yansıtma Kılavuzu",
          color = AccentCyan,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleLarge,
          textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
          text = if (isEnglish) {
            "You can cast or mirror your screen to your TV without installing extra apps:\n\n" +
              "1. Google Cast (Free):\n" +
              "• Open Google Chrome or Microsoft Edge on your PC.\n" +
              "• Open the top-right menu and select 'Cast'.\n" +
              "• Choose 'Cast screen' under Sources and pick your TV.\n\n" +
              "2. Wireless Display (Extended Screen):\n" +
              "• Press the 'Source' button on your TV remote.\n" +
              "• Select 'Wireless Display' / Miracast from the list.\n" +
              "• Press Windows + K on your PC to connect to your TV."
          } else {
            "Televizyonunuzda ek bir uygulama yüklemeden ekran yansıtmak için şu yöntemleri kullanabilirsiniz:\n\n" +
              "1. Google Cast (Ücretsiz):\n" +
              "• Bilgisayarınızda Google Chrome veya MS Edge tarayıcısını açın.\n" +
              "• Sağ üstteki menüden 'Yayınla' (Cast) seçeneğine tıklayın.\n" +
              "• Kaynak kısmından 'Ekranı Yayınla' seçip listenizdeki TV'yi seçin.\n\n" +
              "2. Kumanda ile Kablosuz Ekran (Ekran Genişletme):\n" +
              "• Kumandanızdaki 'Source' (Kaynak) tuşuna basın.\n" +
              "• Listeden 'Kablosuz Ekran' (Wireless Display) seçeneğini seçin.\n" +
              "• Bilgisayarınızda Windows + K tuşlarına basarak TV'nizi bulun.\n" +
              "• Bu yöntemle TV'nizi 2. ekran (genişletilmiş masaüstü) olarak kullanabilirsiniz."
          },
          color = TextSecondary,
          style = MaterialTheme.typography.bodyMedium,
          textAlign = TextAlign.Start
        )

        Spacer(modifier = Modifier.height(18.dp))

        val firstItemFocusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
          delay(100)
          runCatching { firstItemFocusRequester.requestFocus() }
        }

        LightweightSettingsButton(
          text = if (isEnglish) "Close" else "Kapat",
          onClick = onDismiss,
          modifier = Modifier.focusRequester(firstItemFocusRequester),
          highlight = true
        )
      }
    }
  }
}
