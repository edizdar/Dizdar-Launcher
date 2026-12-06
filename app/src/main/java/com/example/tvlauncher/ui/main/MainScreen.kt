package com.example.tvlauncher.ui.main

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import android.view.KeyEvent
import android.net.Uri
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.activity.compose.BackHandler
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import com.example.tvlauncher.data.AppInfo
import com.example.tvlauncher.data.DefaultDataRepository
import com.example.tvlauncher.data.GitHubApkApp
import com.example.tvlauncher.data.PrivateDnsManager
import com.example.tvlauncher.data.ReleaseInfo
import com.example.tvlauncher.data.UpdateChecker
import com.example.tvlauncher.theme.*
import com.example.tvlauncher.ui.main.components.OledScreensaverOverlay
import com.example.tvlauncher.ui.main.components.aboutAndUpdatesSection
import com.example.tvlauncher.ui.main.components.appsManagementSection
import com.example.tvlauncher.ui.main.components.githubApkAppsSection
import com.example.tvlauncher.ui.main.components.languageSettingsSection
import com.example.tvlauncher.ui.main.components.privateDnsSettingsSection
import com.example.tvlauncher.ui.main.components.screensaverFolderSection
import com.example.tvlauncher.ui.main.components.screensaverSubMenuSection
import com.example.tvlauncher.ui.main.components.settingsMainCategoryMenu
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import android.graphics.BitmapFactory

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

@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current.applicationContext
  val viewModel: MainScreenViewModel = viewModel { MainScreenViewModel(DefaultDataRepository(context), context) }
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  // Dynamic BroadcastReceiver to detect USB media connection
  DisposableEffect(Unit) {
    val receiver = object : android.content.BroadcastReceiver() {
      override fun onReceive(ctx: android.content.Context, intent: android.content.Intent) {
        val action = intent.action
        if (android.content.Intent.ACTION_MEDIA_MOUNTED == action || "android.hardware.usb.action.USB_DEVICE_ATTACHED" == action) {
          viewModel.setUsbMounted(true)
        }
      }
    }
    
    val mediaFilter = android.content.IntentFilter().apply {
      addAction(android.content.Intent.ACTION_MEDIA_MOUNTED)
      addDataScheme("file")
    }
    val usbFilter = android.content.IntentFilter().apply {
      addAction("android.hardware.usb.action.USB_DEVICE_ATTACHED")
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(receiver, mediaFilter, android.content.Context.RECEIVER_EXPORTED)
      context.registerReceiver(receiver, usbFilter, android.content.Context.RECEIVER_EXPORTED)
    } else {
      context.registerReceiver(receiver, mediaFilter)
      context.registerReceiver(receiver, usbFilter)
    }
    
    onDispose {
      try {
        context.unregisterReceiver(receiver)
      } catch (e: Exception) {
        // Ignore
      }
    }
  }

  // Render USB Connection Popup Dialog
  val showUsbDialog by viewModel.showUsbDialog.collectAsStateWithLifecycle()
  if (showUsbDialog) {
    AlertDialog(
      onDismissRequest = { viewModel.dismissUsbDialog() },
      title = {
        Text(
          text = "USB Sürücüsü Algılandı",
          color = TextPrimary,
          fontWeight = FontWeight.Bold
        )
      },
      text = {
        Text(
          text = "Bir USB bellek bağlandı. Medya veya dosya yöneticisi uygulamasını açmak ister misiniz?",
          color = TextSecondary
        )
      },
      confirmButton = {
        Button(
          onClick = { viewModel.launchMediaManager(context) },
          colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = BgStart)
        ) {
          Text(text = "Aç", fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(
          onClick = { viewModel.dismissUsbDialog() },
          colors = ButtonDefaults.textButtonColors(contentColor = TextSecondary)
        ) {
          Text(text = "Kapat")
        }
      },
      containerColor = CardBgFocused,
      shape = RoundedCornerShape(16.dp)
    )
  }

  // Inputs dialog rendering is handled inside MainScreen Box directly for native D-pad navigation
  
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
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(colors = listOf(BgStart, BgEnd))),
        contentAlignment = Alignment.Center
      ) {
        Text(
          text = "Uygulamalar yüklenirken hata oluştu:\n${(state as MainScreenUiState.Error).throwable.message}",
          color = Color.Red,
          textAlign = TextAlign.Center
        )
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
  
  val gridColumns by viewModel.gridColumns.collectAsStateWithLifecycle()
  val sortType by viewModel.sortType.collectAsStateWithLifecycle()
  val backgroundType by viewModel.backgroundType.collectAsStateWithLifecycle()
  val presetTheme by viewModel.presetTheme.collectAsStateWithLifecycle()
  val customImageUri by viewModel.customImageUri.collectAsStateWithLifecycle()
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
  val isMediaViewerInstalled by viewModel.isMediaViewerInstalled.collectAsStateWithLifecycle()
  val mediaViewerStatus by viewModel.mediaViewerStatus.collectAsStateWithLifecycle()
  val githubApps by viewModel.githubApps.collectAsStateWithLifecycle()
  val isLoadingGithubApps by viewModel.isLoadingGithubApps.collectAsStateWithLifecycle()
  val githubAppsStatus by viewModel.githubAppsStatus.collectAsStateWithLifecycle()
  val downloadingGithubRepo by viewModel.downloadingGithubRepo.collectAsStateWithLifecycle()
  var updateBannerDismissed by remember { mutableStateOf(false) }
  var mediaViewerPromptDismissed by remember { mutableStateOf(false) }

  // One-shot non-blocking startup update notification check (zero background polling)
  LaunchedEffect(Unit) {
    viewModel.checkForUpdatesSilently(context)
  }

  val iconBoxSize = when (iconSizeSetting) {
    "small" -> 64.dp
    "large" -> 90.dp
    "extra_large" -> 102.dp
    else -> 78.dp
  }
  val iconImageSize = when (iconSizeSetting) {
    "small" -> 48.dp
    "large" -> 72.dp
    "extra_large" -> 84.dp
    else -> 60.dp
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
  val firstAppFocusRequester = remember { FocusRequester() }
  val topBarFocusRequester = remember { FocusRequester() }
  val bannerFocusRequester = remember { FocusRequester() }
  var showDefaultPromptDialog by remember { mutableStateOf(false) }
  var showMirroringHelpDialog by remember { mutableStateOf(false) }
  var favoriteToggleTrigger by remember { mutableStateOf(0) }
  var showScreensaver by remember { mutableStateOf(false) }
  var lastInteractionTime by remember { mutableStateOf(System.currentTimeMillis()) }

  // Lightweight Screensaver inactivity watcher
  LaunchedEffect(screensaverTimeoutMin, lastInteractionTime, showScreensaver) {
    if (screensaverTimeoutMin > 0 && !showScreensaver) {
      kotlinx.coroutines.delay(screensaverTimeoutMin * 60_000L)
      val idleMs = System.currentTimeMillis() - lastInteractionTime
      if (idleMs >= screensaverTimeoutMin * 60_000L - 1000L) {
        showScreensaver = true
      }
    }
  }

  var isClickEnabled by remember { mutableStateOf(false) }
  LaunchedEffect(showOptionsDialog, showInputsDialog, showLauncherSettingsDialog) {
    isClickEnabled = false
    kotlinx.coroutines.delay(500) // 500ms cooldown to block ghost clicks
    isClickEnabled = true
  }

  LaunchedEffect(isDefaultLauncher) {
    if (!isDefaultLauncher) {
      showDefaultPromptDialog = true
    }
  }

  LaunchedEffect(showPhotoChooserDialog) {
    if (!showPhotoChooserDialog && showLauncherSettingsDialog) {
      resumeTrigger++
    }
  }

  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
      if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        viewModel.checkDefaultLauncher()
        resumeTrigger++
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  LaunchedEffect(
    isSortEditMode,
    showLauncherSettingsDialog,
    showInputsDialog,
    favoriteToggleTrigger,
    isDefaultLauncher,
    backgroundType,
    customBitmap,
    resumeTrigger
  ) {
    kotlinx.coroutines.delay(200)
    if (!showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog) {
      val targetRequester = if (!isDefaultLauncher) bannerFocusRequester else firstAppFocusRequester
      try {
        targetRequester.requestFocus()
      } catch (e: Exception) {}
      
      // If requesting first app card, retry after a short delay in case measuring was in progress
      if (targetRequester == firstAppFocusRequester) {
        kotlinx.coroutines.delay(100)
        try {
          targetRequester.requestFocus()
        } catch (e: Exception) {
          // Fallback to top bar settings button if first app cannot be focused
          try {
            topBarFocusRequester.requestFocus()
          } catch (ex: Exception) {}
        }
      }
    }
  }

  BackHandler(enabled = true) {
    when {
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

  // Real-time updating clock and date
  var currentTime by remember { mutableStateOf("") }
  var currentDate by remember { mutableStateOf("") }
  LaunchedEffect(appLanguage) {
    val timeFormatter = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
    val dateLocale = if (appLanguage == "en") java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("tr")
    val dateFormatter = java.text.SimpleDateFormat("dd MMMM yyyy, EEEE", dateLocale)
    while (true) {
      val calendar = java.util.Calendar.getInstance()
      currentTime = timeFormatter.format(calendar.time)
      currentDate = dateFormatter.format(calendar.time)
      kotlinx.coroutines.delay(15_000)
    }
  }

  val favoritesList = remember(data, favorites) {
    data.filter { favorites.contains(it.packageName) }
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
      } catch (e: Exception) {
        ThemesMap["obsidian"]!!
      }
    } else {
      ThemesMap[presetTheme] ?: ThemesMap["obsidian"]!!
    }
  }

  LaunchedEffect(customImageUri, backgroundType) {
    if (backgroundType == "custom_image") {
      viewModel.loadCustomBackground(context, customImageUri)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .onPreviewKeyEvent {
        lastInteractionTime = System.currentTimeMillis()
        if (showScreensaver) {
          showScreensaver = false
          return@onPreviewKeyEvent true
        }
        false
      }
  ) {
    val bitmap = customBitmap
    if (backgroundType == "custom_image" && bitmap != null) {
      androidx.compose.foundation.Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black.copy(alpha = 0.65f))
      )
    } else if (backgroundType == "preset" && presetTheme == "obsidian") {
      androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = com.example.tvlauncher.R.drawable.bg_default_obsidian),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop
      )
      // Subtle centered Dizdar Launcher brand emblem watermark
      androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = com.example.tvlauncher.R.drawable.ic_launcher),
        contentDescription = null,
        modifier = Modifier
          .size(220.dp)
          .align(Alignment.Center)
          .graphicsLayer { alpha = 0.08f }
      )
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Brush.verticalGradient(colors = listOf(currentTheme.startColor, currentTheme.endColor)))
      )
    }

    // Ambient mesh light background overlay for a luxury smart TV look
    Canvas(modifier = Modifier.fillMaxSize()) {
      // Soft glow 1
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(currentTheme.glow1, Color.Transparent),
          center = Offset(0f, 0f),
          radius = size.width * 0.4f
        ),
        radius = size.width * 0.4f,
        center = Offset(0f, 0f)
      )
      // Soft glow 2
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
        .padding(horizontal = 24.dp, vertical = 12.dp) // Reduced outer margins
        .focusProperties { canFocus = !showInputsDialog && !showLauncherSettingsDialog && !showMirroringHelpDialog }
    ) {
      // Top Dashboard Header
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 12.dp), // Tighter header space
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        // Left side: Clock and Date Display
        Column(
          horizontalAlignment = Alignment.Start
        ) {
          Text(
            text = currentTime,
            color = TextPrimary,
            style = MaterialTheme.typography.displaySmall.copy( // Refined clock size
              fontWeight = FontWeight.Bold
            )
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = currentDate,
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium // Refined date text
          )
        }
        
        // Right side: TV Inputs and Settings Row
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp), // Reduced button spacing
          modifier = Modifier.focusProperties { 
            canFocus = !isSortEditMode 
            down = if (!isDefaultLauncher) bannerFocusRequester else firstAppFocusRequester
          }
        ) {
          InputsButton(
            onInputsClick = { viewModel.openInputsDialog(context) },
            modifier = Modifier
              .focusRequester(topBarFocusRequester)
              .focusProperties { canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog }
          )

          LauncherSettingsButton(
            onSettingsClick = {
              if (isClickEnabled) {
                initialSettingsSection = "main"
                showLauncherSettingsDialog = true
              }
            },
            modifier = Modifier.focusProperties { canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog }
          )

          SettingsButton(
            onSettingsClick = { viewModel.launchSettings(context) },
            modifier = Modifier.focusProperties { canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog }
          )
        }
      }

      // Update Available Notification Banner (shown only when a newer GitHub Release exists)
      val updateRel = availableRelease
      if (updateRel != null && updateRel.isUpdateAvailable && !updateBannerDismissed) {
        var isUpdateBtnFocused by remember { mutableStateOf(false) }
        var isDismissBtnFocused by remember { mutableStateOf(false) }
        Surface(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
          shape = RoundedCornerShape(12.dp),
          color = Color(0x2200E5FF),
          border = BorderStroke(1.dp, AccentCyan)
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isEnglish) "New Dizdar Launcher Update: v${updateRel.versionName}" else "Yeni Dizdar Launcher Güncellemesi: v${updateRel.versionName}",
                color = AccentCyan,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
              )
              if (!updateStatusMessage.isNullOrBlank()) {
                Text(
                  text = updateStatusMessage ?: "",
                  color = TextSecondary,
                  style = MaterialTheme.typography.labelSmall
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Surface(
                onClick = { viewModel.downloadAndInstallUpdate(context) },
                modifier = Modifier.onFocusChanged { isUpdateBtnFocused = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = if (isUpdateBtnFocused) Color.White else AccentCyan
              ) {
                Text(
                  text = if (isEnglish) "Download & Install" else "İndir & Kur",
                  color = BgStart,
                  fontWeight = FontWeight.Black,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
              }
              Surface(
                onClick = { updateBannerDismissed = true },
                modifier = Modifier.onFocusChanged { isDismissBtnFocused = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = if (isDismissBtnFocused) CardBgFocused else SearchBarBg,
                border = BorderStroke(1.dp, if (isDismissBtnFocused) AccentCyan else Color(0x22FFFFFF))
              ) {
                Text(
                  text = "✕",
                  color = TextPrimary,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.labelMedium,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
              }
            }
          }
        }
      }

      // Default Launcher Warning Banner (Onboarding)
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
              down = firstAppFocusRequester
              up = topBarFocusRequester
              canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog
            },
          shape = RoundedCornerShape(12.dp),
          color = Color(0x1AFFF3E0), // Amber translucent warning background
          border = BorderStroke(
            width = if (isBannerFocused) 2.dp else 1.dp,
            color = if (isBannerFocused) AccentCyan else Color(0x33FF9100)
          )
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.weight(1f)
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
                  text = "Dizdar Launcher Varsayılan Ana Ekran Değil",
                  color = Color(0xFFFFB74D),
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.bodyMedium
                )
                Text(
                  text = "Home tuşuna basınca bu ekranın kalması için Erişilebilirlik iznini açın.",
                  color = TextSecondary,
                  style = MaterialTheme.typography.bodySmall
                )
              }
            }
            Surface(
              onClick = { viewModel.launchAccessibilitySettings(context) },
              shape = RoundedCornerShape(6.dp),
              color = if (isBannerFocused) AccentCyan else Color(0x1AFFFFFF),
              border = BorderStroke(1.dp, if (isBannerFocused) AccentCyan else Color(0x33FFFFFF))
            ) {
              Box(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = "Varsayılan Yap",
                  color = if (isBannerFocused) BgStart else TextPrimary,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.bodySmall
                )
              }
            }
          }
        }
      }

      if (data.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = "Yüklü uygulama bulunamadı.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyLarge
          )
        }
      } else {
        // Dynamically configured Grid of App Cards
        LazyVerticalGrid(
          columns = GridCells.Fixed(gridColumns), 
          contentPadding = PaddingValues(bottom = 16.dp), 
          horizontalArrangement = Arrangement.spacedBy(5.dp), 
          verticalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
          // 1. Favorites Row Section (if not empty)
          if (favoritesList.isNotEmpty()) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 8.dp, start = 4.dp, top = 8.dp)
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
                    letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified
                  )
                )
              }
            }

            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
              androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
              ) {
                items(favoritesList.size, key = { "fav_${favoritesList[it].packageName}" }) { index ->
                  val app = favoritesList[index]
                  val fallbackFavRequester = remember { FocusRequester() }
                  val favFocusRequester = if (index == 0) firstAppFocusRequester else fallbackFavRequester
                  val favCardWidth = when (iconSizeSetting) {
                    "small" -> 80.dp
                    "large" -> 116.dp
                    "extra_large" -> 130.dp
                    else -> 98.dp
                  }
                  AppCard(
                    app = app,
                    index = index,
                    onClick = {
                      if (isClickEnabled) {
                        if (isSortEditMode) {
                          // Do not launch apps in sort mode
                        } else {
                          if (movingAppPackageName != null) {
                            movingAppPackageName = null
                          } else if (app.packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE) {
                            initialSettingsSection = "github_apps"
                            viewModel.loadGithubApkApps(false)
                            showLauncherSettingsDialog = true
                          } else {
                            viewModel.launchApp(context, app)
                          }
                        }
                      }
                    },
                    onLongClick = {
                      if (!isSortEditMode && movingAppPackageName == null) {
                        selectedApp = app
                        showOptionsDialog = true
                      }
                    },
                    isFavoriteCard = true,
                    isSortEditMode = isSortEditMode,
                    focusRequester = favFocusRequester,
                    iconBoxSize = iconBoxSize,
                    iconImageSize = iconImageSize,
                    modifier = Modifier
                      .width(favCardWidth)
                      .focusProperties {
                        up = if (!isDefaultLauncher) bannerFocusRequester else topBarFocusRequester
                        canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog
                      }
                  )
                }
              }
            }

            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
              Spacer(modifier = Modifier.height(6.dp))
            }
          }

          // 3. All Apps Grid (with key mapping and D-pad move support)
          items(data.size, key = { data[it].packageName }) { index ->
            val app = data[index]
            val isMoving = movingAppPackageName == app.packageName
            val fallbackItemRequester = remember { FocusRequester() }
            val itemFocusRequester = if (favoritesList.isEmpty() && index == 0) firstAppFocusRequester else fallbackItemRequester
            val cardModifier = if (favoritesList.isEmpty() && index < gridColumns) {
              Modifier.focusProperties {
                up = if (!isDefaultLauncher) bannerFocusRequester else topBarFocusRequester
                canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog
              }
            } else {
              Modifier.focusProperties {
                canFocus = !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog
              }
            }
            AppCard(
              app = app,
              index = index,
              onClick = {
                if (isClickEnabled) {
                  if (isSortEditMode) {
                    if (movingAppPackageName == app.packageName) {
                      movingAppPackageName = null // Release
                    } else {
                      movingAppPackageName = app.packageName // Select to move
                    }
                  } else {
                    if (movingAppPackageName != null) {
                      movingAppPackageName = null // Exit move mode
                    } else if (app.packageName == UpdateChecker.DIZDAR_STORE_VIRTUAL_PACKAGE) {
                      initialSettingsSection = "github_apps"
                      viewModel.loadGithubApkApps(false)
                      showLauncherSettingsDialog = true
                    } else {
                      viewModel.launchApp(context, app)
                    }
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
              gridColumns = gridColumns,
              focusRequester = itemFocusRequester,
              iconBoxSize = iconBoxSize,
              iconImageSize = iconImageSize,
              modifier = cardModifier
            )
          }
        }
        
        if (isSortEditMode) {
          Spacer(modifier = Modifier.height(10.dp))
          Surface(
            color = Color(0xF2080B11), // Obsidian Glass
            border = BorderStroke(1.dp, AccentCyan),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(8.dp)
                    .background(AccentCyan, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "UYGULAMA SIRALAMA MODU AKTİF",
                  color = AccentCyan,
                  fontWeight = FontWeight.Black,
                  style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = "• OK Tuşu: Uygulamayı Seçer/Bırakır  • Kumanda Sol/Sağ: Taşı",
                  color = TextPrimary,
                  style = MaterialTheme.typography.bodyMedium
                )
              }
              Surface(
                onClick = {
                  isSortEditMode = false
                  movingAppPackageName = null
                },
                shape = RoundedCornerShape(6.dp),
                color = AccentCyan
              ) {
                Box(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                  contentAlignment = Alignment.Center
                ) {
                  Text(
                    text = "Kaydet ve Kapat",
                    color = BgStart,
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

    // Custom Inputs Drawer Overlay inside main Box for native D-pad remote navigation
    if (showInputsDialog) {
      InputsDrawer(
        inputs = tvInputs,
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
        onDismiss = { showMirroringHelpDialog = false }
      )
    }

    if (showDefaultPromptDialog && !isDefaultLauncher) {
      val dialogFocusRequester = remember { FocusRequester() }
      LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(300)
        try { dialogFocusRequester.requestFocus() } catch(e: Exception) {}
      }
      
      AlertDialog(
        onDismissRequest = { showDefaultPromptDialog = false },
        title = {
          Text(
            text = "Varsayılan Ana Ekran Yap",
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge
          )
        },
        text = {
          Text(
            text = "Kumandanızın Home (Ana Sayfa) tuşuna bastığınızda her zaman bu ekranın açılması için lütfen Dizdar Launcher Erişilebilirlik Hizmetini aktif hale getirin.",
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
              containerColor = if (isConfirmFocused) AccentCyan else Color(0x11FFFFFF),
              contentColor = if (isConfirmFocused) BgStart else TextPrimary
            ),
            border = BorderStroke(1.dp, if (isConfirmFocused) AccentCyan else Color(0x1EFFFFFF))
          ) {
            Text(text = "Varsayılan Olarak Ayarla", fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          var isDismissFocused by remember { mutableStateOf(false) }
          TextButton(
            onClick = { showDefaultPromptDialog = false },
            modifier = Modifier.onFocusChanged { isDismissFocused = it.isFocused },
            colors = ButtonDefaults.textButtonColors(
              contentColor = if (isDismissFocused) AccentCyan else TextSecondary
            )
          ) {
            Text(text = "Daha Sonra")
          }
        },
        containerColor = Color(0xF2080B11), // Obsidian Glass
        shape = RoundedCornerShape(16.dp),
        properties = androidx.compose.ui.window.DialogProperties(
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
        onToggleFavorite = {
          viewModel.toggleFavorite(targetPkg)
          favoriteToggleTrigger++
        },
        onMoveApp = {
          viewModel.setSortType("custom") // Auto-switch to custom sorting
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
          isClickEnabled = false // Synchronous lock
          showOptionsDialog = false
          selectedApp = null
        }
      )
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
              android.widget.Toast.makeText(context, "Fotoğraf yüklenemedi!", android.widget.Toast.LENGTH_SHORT).show()
            }
          }
        }
      }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
      if (isGranted) {
        try {
          val apps = getChooserApps(context)
          if (apps.isNotEmpty()) {
            photoChooserApps = apps
            showPhotoChooserDialog = true
          } else {
            val intent = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
              type = "image/*"
              addCategory(android.content.Intent.CATEGORY_OPENABLE)
            }
            val chooser = android.content.Intent.createChooser(intent, "Resim Seçici Uygulamayı Seçin")
            photoPickerLauncher.launch(chooser)
          }
        } catch (e: Exception) {
          android.widget.Toast.makeText(context, "Resim seçici açılamadı: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
        }
      } else {
        android.widget.Toast.makeText(context, "Fotoğraf seçebilmek için depolama izni gereklidir.", android.widget.Toast.LENGTH_LONG).show()
      }
    }

    if (showPhotoChooserDialog) {
      CustomPhotoPickerChooserDialog(
        apps = photoChooserApps,
        onAppSelected = { app ->
          showPhotoChooserDialog = false
          try {
            val intent = android.content.Intent(app.intentAction).apply {
              type = "image/*"
              if (app.intentAction == android.content.Intent.ACTION_GET_CONTENT ||
                  app.intentAction == android.content.Intent.ACTION_OPEN_DOCUMENT) {
                addCategory(android.content.Intent.CATEGORY_OPENABLE)
              }
              component = android.content.ComponentName(app.packageName, app.activityName)
            }
            photoPickerLauncher.launch(intent)
          } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Uygulama başlatılamadı: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
          }
        },
        onDismiss = { showPhotoChooserDialog = false }
      )
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
      if (treeUri != null) {
        try {
          context.contentResolver.takePersistableUriPermission(
            treeUri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
          )
        } catch (_: Exception) {
          // Some TV file managers may not grant persistable permission
        }
        viewModel.setScreensaverFolder(treeUri.toString())
        android.widget.Toast.makeText(context, "Ekran koruyucu dizini kaydedildi.", android.widget.Toast.LENGTH_SHORT).show()
      }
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
        onSelectPhotoClick = {
          val launchPhotoChooserFlow = {
            try {
              val apps = getChooserApps(context)
              if (apps.isNotEmpty()) {
                photoChooserApps = apps
                showPhotoChooserDialog = true
              } else {
                val intent = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
                  type = "image/*"
                  addCategory(android.content.Intent.CATEGORY_OPENABLE)
                }
                val chooser = android.content.Intent.createChooser(intent, "Resim Seçici Uygulamayı Seçin")
                photoPickerLauncher.launch(chooser)
              }
            } catch (e: Exception) {
              android.widget.Toast.makeText(context, "Resim seçici açılamadı: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
            }
          }

          launchPhotoChooserFlow()
        },
        onRemovePhotoClick = {
          viewModel.setCustomImageUri(null)
          viewModel.setBackgroundType("preset")
        },
        onToggleHideApp = { pkg ->
          viewModel.toggleAppVisibility(pkg)
        },
        onSetDefaultLauncher = {
          isClickEnabled = false
          showLauncherSettingsDialog = false
          viewModel.launchHomeSettings(context)
        },
        onOpenAccessibilitySettings = {
          isClickEnabled = false
          showLauncherSettingsDialog = false
          viewModel.launchAccessibilitySettings(context, forDefault = true)
        },
        onRestoreOriginalLauncher = {
          isClickEnabled = false
          showLauncherSettingsDialog = false
          viewModel.restoreOriginalLauncher(context)
        },
        onClearRamClick = {
          viewModel.clearRamAndCache(context)
        },
        onRestartLauncherClick = {
          viewModel.restartLauncher(context)
        },
        screensaverTimeoutMin = screensaverTimeoutMin,
        screensaverFolder = screensaverFolder,
        hasStorageAccess = viewModel.hasAllFilesAccess(context),
        isEnglish = isEnglish,
        isBrowserRemoved = isBrowserRemoved,
        isFileManagerRemoved = isFileManagerRemoved,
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
            viewModel.removeInternalBrowser(context)
          }
        },
        onToggleFileManagerRemoved = {
          if (isFileManagerRemoved) {
            viewModel.restoreInternalFileManager(context)
          } else {
            viewModel.removeInternalFileManager(context)
          }
        },
        onMediaViewerClick = { viewModel.openOrInstallMediaViewer(context) },
        onLoadGithubApps = { force -> viewModel.loadGithubApkApps(force) },
        onInstallGithubApp = { app -> viewModel.installGithubApkApp(context, app) },
        initialSection = initialSettingsSection,
        onScreensaverTimeoutSelected = { viewModel.setScreensaverTimeout(it) },
        onRequestStoragePermission = { viewModel.launchAllFilesAccessSettings(context) },
        onCheckUpdates = { viewModel.checkForUpdates(context) },
        onInstallUpdate = { viewModel.downloadAndInstallUpdate(context) },
        onOpenSystemFolderPicker = {
          try {
            folderPickerLauncher.launch(null)
          } catch (e: Exception) {
            android.widget.Toast.makeText(
              context,
              "Sistem dizin seçici desteklenmiyor, hazır dizinlerden seçebilirsiniz.",
              android.widget.Toast.LENGTH_LONG
            ).show()
          }
        },
        onSelectScreensaverFolder = { folder ->
          viewModel.setScreensaverFolder(folder)
          android.widget.Toast.makeText(
            context,
            if (folder == null) "Siyah OLED Saat modu seçildi." else "Ekran koruyucu dizini kaydedildi.",
            android.widget.Toast.LENGTH_SHORT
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

    // Automatic Media Viewer check & install prompt when not yet installed on the TV
    if (!isMediaViewerInstalled && !mediaViewerPromptDismissed && !showLauncherSettingsDialog && !showInputsDialog && !showOptionsDialog && !showScreensaver) {
      val mvInstallFocus = remember { FocusRequester() }
      LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(180)
        runCatching { mvInstallFocus.requestFocus() }
      }
      androidx.compose.ui.window.Dialog(onDismissRequest = { mediaViewerPromptDismissed = true }) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color(0xF5080D1B),
          border = BorderStroke(1.5.dp, AccentCyan),
          modifier = Modifier.width(440.dp)
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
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
                color = if (isInstallFoc) Color.White else AccentCyan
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
                onClick = { mediaViewerPromptDismissed = true },
                modifier = Modifier
                  .weight(0.8f)
                  .onFocusChanged { isLaterFoc = it.isFocused },
                shape = RoundedCornerShape(10.dp),
                color = if (isLaterFoc) CardBgFocused else SearchBarBg,
                border = BorderStroke(1.dp, if (isLaterFoc) AccentCyan else Color(0x28FFFFFF))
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

    // Lightweight Photo / OLED Screensaver Overlay
    if (showScreensaver) {
      OledScreensaverOverlay(
        currentTime = currentTime,
        currentDate = currentDate,
        folderRef = screensaverFolder,
        onDismiss = {
          showScreensaver = false
          lastInteractionTime = System.currentTimeMillis()
        }
      )
    }
  }
}


@Composable
fun AppCard(
  app: AppInfo,
  index: Int,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  isFavoriteCard: Boolean = false,
  isMoving: Boolean = false,
  isSortEditMode: Boolean = false,
  onMove: (Int) -> Unit = {},
  onExitMoveMode: () -> Unit = {},
  modifier: Modifier = Modifier,
  gridColumns: Int = 10,
  focusRequester: FocusRequester = remember { FocusRequester() },
  iconBoxSize: androidx.compose.ui.unit.Dp = 78.dp,
  iconImageSize: androidx.compose.ui.unit.Dp = 60.dp
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused || isMoving) 1.12f else 1.0f,
    animationSpec = tween(durationMillis = 150),
    label = "card_scale"
  )

  val pulseAlpha = if (isMoving) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val animatedAlpha by infiniteTransition.animateFloat(
      initialValue = 0.4f,
      targetValue = 1.0f,
      animationSpec = infiniteRepeatable(
        animation = tween(1000),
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

  // Fixed reordering focus: removed 'index' key so moving cards doesn't interrupt/lose focus
  LaunchedEffect(isMoving) {
    if (isMoving) {
      kotlinx.coroutines.delay(200) // Delay to let dialog dismiss fully before stealing focus
      try {
        focusRequester.requestFocus()
      } catch (e: Exception) {}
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
      // 1. Support Menu button to open options instantly
      if (keyCode == KeyEvent.KEYCODE_MENU) {
        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
          onLongClick()
        }
        return@onKeyEvent true
      }
      
      // 2. D-pad Center or Enter key handling with long press detection (supports all standard confirm keys)
      val isConfirm = keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                      keyCode == KeyEvent.KEYCODE_ENTER ||
                      keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                      keyCode == KeyEvent.KEYCODE_BUTTON_A ||
                      keyCode == KeyEvent.KEYCODE_BUTTON_SELECT
      if (isConfirm) {
        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
          val isJobActive = keyHoldJob.value?.isActive == true
          if (!isJobActive && !isLongPressed) {
            isLongPressed = false
            keyHoldJob.value?.cancel()
            keyHoldJob.value = scope.launch {
              kotlinx.coroutines.delay(400) // Shorter hold threshold (400ms) for faster response
              isLongPressed = true
              onLongClick()
            }
          }
          return@onKeyEvent true
        } else if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
          keyHoldJob.value?.cancel()
          if (!isLongPressed) {
            onClick()
          }
          isLongPressed = false
          return@onKeyEvent true
        }
      }
      false
    }
  }

  val isSmall = iconBoxSize < 70.dp
  val isLarge = iconBoxSize > 80.dp && iconBoxSize < 95.dp
  val isExtraLarge = iconBoxSize >= 95.dp

  val cardHeight = when {
    isSmall -> 46.dp
    isLarge -> 66.dp
    isExtraLarge -> 74.dp
    else -> 56.dp
  }

  val iconSize = when {
    isSmall -> 36.dp
    isLarge -> 52.dp
    isExtraLarge -> 60.dp
    else -> 44.dp
  }

  Column(
    modifier = modifier
      .focusRequester(focusRequester)
      .onFocusChanged { 
        isFocused = it.isFocused 
        if (it.isFocused) {
          isLongPressed = false
        }
      }
      .then(moveModifier)
      .clickable(
        onClick = {
          if (!isLongPressed) {
            onClick()
          }
        },
        indication = null,
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
      ),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    // Rectangular Icon Card Container with Ambient Glow when focused
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1.77f) // Keep perfect 16:9 aspect ratio
        .padding(vertical = 4.dp, horizontal = 2.dp), // Prevent scaling/glow clipping
      contentAlignment = Alignment.Center
    ) {
      if (isFocused || isMoving) {
        val alphaVal = if (isMoving) pulseAlpha else 0.35f
        // Soft glowing rectangular backdrop glow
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
              RoundedCornerShape(6.dp)
            )
        )
      }

      // App Icon Card (Rectangular with premium brand background color)
      Surface(
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer {
            scaleX = scale
            scaleY = scale
          },
        shape = RoundedCornerShape(6.dp),
        color = Color(app.cardBackgroundColor), // Solid app branding background color
        border = when {
          isMoving -> BorderStroke(2.dp, AccentCyan)
          isFocused && isSortEditMode -> BorderStroke(1.5.dp, AccentCyan.copy(alpha = 0.5f))
          isFocused -> BorderStroke(1.5.dp, AccentCyan)
          else -> BorderStroke(1.dp, Color(0x15FFFFFF)) // Premium subtle outline
        }
      ) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center
        ) {
          if (app.banner != null) {
            AndroidView(
              factory = { context ->
                android.widget.ImageView(context).apply {
                  scaleType = android.widget.ImageView.ScaleType.FIT_XY
                }
              },
              update = { imageView ->
                imageView.setImageDrawable(app.banner)
              },
              modifier = Modifier.fillMaxSize()
            )
          } else {
            AndroidView(
              factory = { context ->
                android.widget.ImageView(context).apply {
                  scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
                }
              },
              update = { imageView ->
                imageView.setImageDrawable(app.icon)
              },
              modifier = Modifier
                .fillMaxHeight(0.6f)
                .aspectRatio(1f)
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(2.dp))

    // Show labels always to avoid empty spaces and gaps (secondary color for unfocused, primary for focused)
    Text(
      text = app.label,
      color = if (isFocused) TextPrimary else TextSecondary,
      fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal,
      style = MaterialTheme.typography.labelMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier
        .padding(horizontal = 2.dp)
        .fillMaxWidth()
    )
  }
}

@Composable
fun SettingsButton(
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 150),
    label = "settings_scale"
  )

  Surface(
    onClick = onSettingsClick,
    modifier = modifier
      .size(40.dp) // Reduced size from 48
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = if (isFocused) CardBgFocused else SearchBarBg,
    border = BorderStroke(
      width = if (isFocused) 2.dp else 1.dp,
      color = if (isFocused) AccentCyan else Color(0x1EFFFFFF)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      SettingsIcon(
        tint = if (isFocused) AccentCyan else TextPrimary,
        modifier = Modifier.size(20.dp) // Reduced size from 24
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

    // Draw inner circle
    drawCircle(
      color = tint,
      radius = innerRadius,
      center = Offset(cx, cy),
      style = Stroke(width = strokeWidth)
    )
    
    // Draw outer circle
    drawCircle(
      color = tint,
      radius = outerRadius,
      center = Offset(cx, cy),
      style = Stroke(width = strokeWidth)
    )

    // Draw teeth (8 cogs)
    val teethCount = 8
    val teethLength = 3.5.dp.toPx()
    for (i in 0 until teethCount) {
      val angle = (i * 2 * Math.PI / teethCount).toFloat()
      val startX = cx + (outerRadius) * Math.cos(angle.toDouble()).toFloat()
      val startY = cy + (outerRadius) * Math.sin(angle.toDouble()).toFloat()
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
  onInputsClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 150),
    label = "inputs_scale"
  )

  Surface(
    onClick = onInputsClick,
    modifier = modifier
      .size(40.dp) // Reduced size from 48
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = if (isFocused) CardBgFocused else SearchBarBg,
    border = BorderStroke(
      width = if (isFocused) 2.dp else 1.dp,
      color = if (isFocused) AccentCyan else Color(0x1EFFFFFF)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      InputsIcon(
        tint = if (isFocused) AccentCyan else TextPrimary,
        modifier = Modifier.size(20.dp) // Reduced size from 24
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
    
    // Draw screen border
    drawRoundRect(
      color = tint,
      topLeft = Offset(screenLeft, screenTop),
      size = Size(screenWidth, screenHeight),
      cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
      style = Stroke(width = strokeWidth)
    )
    
    // Draw stand neck
    val neckWidth = 6.dp.toPx()
    val neckHeight = 8.dp.toPx()
    drawLine(
      color = tint,
      start = Offset(cx, screenTop + screenHeight),
      end = Offset(cx, screenTop + screenHeight + neckHeight),
      strokeWidth = neckWidth
    )
    
    // Draw stand base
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
  onInputSelected: (TvInputData) -> Unit,
  onDismiss: () -> Unit,
  onSystemInputsClick: () -> Unit,
  onScreenMirroringClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val firstItemFocusRequester = remember { FocusRequester() }
  val systemMenuFocusRequester = remember { FocusRequester() }
  
  // BackHandler will close the drawer overlay when back button is pressed
  BackHandler(enabled = true) {
    onDismiss()
  }

  LaunchedEffect(inputs) {
    kotlinx.coroutines.delay(150)
    try {
      if (inputs.isNotEmpty()) {
        firstItemFocusRequester.requestFocus()
      } else {
        systemMenuFocusRequester.requestFocus()
      }
    } catch (e: Exception) {
      try { systemMenuFocusRequester.requestFocus() } catch (ex: Exception) {}
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x66000000)) // Dimmed background overlay
      .clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null
      ) { onDismiss() }
      .focusProperties { canFocus = false }, // Crucial: Prevents this overlay backdrop from stealing D-pad focus
    contentAlignment = Alignment.CenterEnd
  ) {
    // Sleek Right Slide-out Drawer Panel (inline overlay, shrunk width from 300 to 260)
    Surface(
      modifier = modifier
        .fillMaxHeight()
        .width(260.dp)
        .clickable(
          interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
          indication = null,
          enabled = true
        ) { /* Stop propagation */ },
      color = Color(0xF2080B11), // Obsidian Glass
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.horizontalGradient(listOf(Color(0x3D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 12.dp, vertical = 16.dp), // Tighter padding from 20/24
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          modifier = Modifier.weight(1f) // Ensure this top section handles its own height to allow list scrolling
        ) {
          // Header with Icon
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 12.dp)
          ) {
            InputsIcon(
              tint = AccentCyan,
              modifier = Modifier.size(18.dp) // Refined icon size from 20
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "GİRİŞ KAYNAKLARI",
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
                text = "Giriş kaynağı algılanamadı.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          } else {
            // Scrollable list of inputs (weight(1f) tells Compose to allow it to scroll and not push footer out of bounds!)
            LazyColumn(
              verticalArrangement = Arrangement.spacedBy(6.dp), // Tighter item spacing from 8
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
            ) {
              items(inputs.size, key = { inputs[it].id }) { index ->
                val input = inputs[index]
                var isFocused by remember { mutableStateOf(false) }
                val scale by animateFloatAsState(
                  targetValue = if (isFocused) 1.04f else 1.0f,
                  animationSpec = tween(durationMillis = 150),
                  label = "input_scale"
                )

                val itemModifier = if (index == 0) {
                  Modifier.focusRequester(firstItemFocusRequester)
                } else {
                  Modifier
                }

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
                  color = if (isFocused) CardBgFocused else SearchBarBg,
                  border = BorderStroke(
                    width = if (isFocused) 1.5.dp else 1.dp, // Thinner border
                    color = if (isFocused) AccentCyan else Color(0x11FFFFFF)
                  )
                ) {
                  Row(
                    modifier = Modifier
                      .padding(horizontal = 10.dp, vertical = 8.dp) // Reduced padding from 12/10
                      .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Box(
                        modifier = Modifier
                          .size(28.dp) // Reduced size from 32
                          .background(
                            color = if (isFocused) Color(0x2200E5FF) else Color(0x0AFFFFFF),
                            shape = CircleShape
                          ),
                        contentAlignment = Alignment.Center
                      ) {
                        if (input.isPassthrough) {
                          Text(
                            text = "HDMI",
                            color = if (isFocused) AccentCyan else TextSecondary,
                            style = MaterialTheme.typography.labelSmall.copy(
                              fontWeight = FontWeight.Bold,
                              fontSize = 9.sp // Precision font size
                            )
                          )
                        } else {
                          InputsIcon(
                            tint = if (isFocused) AccentCyan else TextSecondary,
                            modifier = Modifier.size(12.dp) // Reduced size from 14
                          )
                        }
                      }

                      Spacer(modifier = Modifier.width(10.dp))

                      Column {
                        Text(
                          text = input.label,
                          color = TextPrimary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodySmall // Reduced from bodyMedium
                        )
                        Text(
                          text = if (input.isConnected) "Sinyal Aktif" else "Sinyal Yok",
                          color = if (input.isConnected) Color(0xFF4285F4) else TextSecondary,
                          style = MaterialTheme.typography.labelSmall // Reduced from bodySmall
                        )
                      }
                    }

                    // Neon status indicator
                    Box(
                      modifier = Modifier
                        .size(5.dp) // Reduced from 6
                        .background(
                          color = if (input.isConnected) AccentCyan else Color(0x22FFFFFF),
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

        // Footer buttons as sleek Surface cards (takes up far less space and looks premium)
        Column(
          verticalArrangement = Arrangement.spacedBy(6.dp), // Tighter button spacing from 8
          modifier = Modifier.fillMaxWidth()
        ) {
          var isMirrorFocused by remember { mutableStateOf(false) }
          Surface(
            onClick = onScreenMirroringClick,
            modifier = Modifier
              .fillMaxWidth()
              .onFocusChanged { isMirrorFocused = it.isFocused },
            shape = RoundedCornerShape(8.dp),
            color = if (isMirrorFocused) AccentCyan else Color(0x0CFFFFFF),
            border = BorderStroke(1.dp, if (isMirrorFocused) AccentCyan else Color(0x11FFFFFF))
          ) {
            Box(
              modifier = Modifier.padding(vertical = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "Ekran Yansıtma (Mirror)", 
                color = if (isMirrorFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }

          var isSysFocused by remember { mutableStateOf(false) }
          Surface(
            onClick = onSystemInputsClick,
            modifier = Modifier
              .fillMaxWidth()
              .focusRequester(systemMenuFocusRequester)
              .onFocusChanged { isSysFocused = it.isFocused },
            shape = RoundedCornerShape(8.dp),
            color = if (isSysFocused) AccentCyan else Color(0x0CFFFFFF),
            border = BorderStroke(1.dp, if (isSysFocused) AccentCyan else Color(0x11FFFFFF))
          ) {
            Box(
              modifier = Modifier.padding(vertical = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "Sistem Menüsünü Aç", 
                color = if (isSysFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }

          var isCloseFocused by remember { mutableStateOf(false) }
          Surface(
            onClick = onDismiss,
            modifier = Modifier
              .fillMaxWidth()
              .onFocusChanged { isCloseFocused = it.isFocused },
            shape = RoundedCornerShape(8.dp),
            color = if (isCloseFocused) AccentCyan else Color(0x0CFFFFFF),
            border = BorderStroke(1.dp, if (isCloseFocused) AccentCyan else Color(0x11FFFFFF))
          ) {
            Box(
              modifier = Modifier.padding(vertical = 8.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "Kapat", 
                color = if (isCloseFocused) BgStart else TextPrimary,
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

data class ChooserApp(
  val name: String,
  val packageName: String,
  val activityName: String,
  val icon: android.graphics.drawable.Drawable,
  val intentAction: String
)

fun getChooserApps(context: android.content.Context): List<ChooserApp> {
  val pm = context.packageManager
  val apps = mutableListOf<ChooserApp>()

  // Query ACTION_GET_CONTENT
  try {
    val intent = android.content.Intent(android.content.Intent.ACTION_GET_CONTENT).apply {
      type = "image/*"
      addCategory(android.content.Intent.CATEGORY_OPENABLE)
    }
    val resolveInfos = pm.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
    for (ri in resolveInfos) {
      val name = ri.loadLabel(pm).toString()
      val pkg = ri.activityInfo.packageName
      val act = ri.activityInfo.name
      val icon = ri.loadIcon(pm)
      apps.add(ChooserApp(name, pkg, act, icon, android.content.Intent.ACTION_GET_CONTENT))
    }
  } catch (e: Exception) {
    android.util.Log.e("TvLauncher", "Error querying ACTION_GET_CONTENT", e)
  }

  // Query ACTION_PICK
  try {
    val intent = android.content.Intent(android.content.Intent.ACTION_PICK).apply {
      type = "image/*"
    }
    val resolveInfos = pm.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
    for (ri in resolveInfos) {
      val name = ri.loadLabel(pm).toString()
      val pkg = ri.activityInfo.packageName
      val act = ri.activityInfo.name
      val icon = ri.loadIcon(pm)
      apps.add(ChooserApp(name, pkg, act, icon, android.content.Intent.ACTION_PICK))
    }
  } catch (e: Exception) {
    android.util.Log.e("TvLauncher", "Error querying ACTION_PICK", e)
  }

  // Query ACTION_OPEN_DOCUMENT
  try {
    val intent = android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
      type = "image/*"
      addCategory(android.content.Intent.CATEGORY_OPENABLE)
    }
    val resolveInfos = pm.queryIntentActivities(intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
    for (ri in resolveInfos) {
      val name = ri.loadLabel(pm).toString()
      val pkg = ri.activityInfo.packageName
      val act = ri.activityInfo.name
      val icon = ri.loadIcon(pm)
      apps.add(ChooserApp(name, pkg, act, icon, android.content.Intent.ACTION_OPEN_DOCUMENT))
    }
  } catch (e: Exception) {
    android.util.Log.e("TvLauncher", "Error querying ACTION_OPEN_DOCUMENT", e)
  }

  // Remove duplicates based on package name and activity name
  return apps.distinctBy { "${it.packageName}/${it.activityName}" }
}

@Composable
fun CustomPhotoPickerChooserDialog(
  apps: List<ChooserApp>,
  onAppSelected: (ChooserApp) -> Unit,
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier
        .width(360.dp)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF2080B11), // Obsidian Glass
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(Color(0x3D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .padding(16.dp)
          .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        Text(
          text = "Resim Seçici Uygulama Seçin",
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (apps.isEmpty()) {
          Text(
            text = "Yüklü resim seçici uygulama bulunamadı!",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 16.dp)
          )
          
          var isButtonFocused by remember { mutableStateOf(false) }
          val buttonFocusRequester = remember { FocusRequester() }
          LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(100)
            try { buttonFocusRequester.requestFocus() } catch(e: Exception) {}
          }
          
          Surface(
            onClick = onDismiss,
            modifier = Modifier
              .fillMaxWidth()
              .focusRequester(buttonFocusRequester)
              .onFocusChanged { isButtonFocused = it.isFocused },
            shape = RoundedCornerShape(8.dp),
            color = if (isButtonFocused) AccentCyan else Color(0x0CFFFFFF),
            border = BorderStroke(1.dp, if (isButtonFocused) AccentCyan else Color(0x11FFFFFF))
          ) {
            Box(
              modifier = Modifier.padding(vertical = 10.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "Kapat",
                color = if (isButtonFocused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium
              )
            }
          }
        } else {
          val firstItemFocusRequester = remember { FocusRequester() }
          LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(100)
            try { firstItemFocusRequester.requestFocus() } catch(e: Exception) {}
          }

          Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 300.dp)
              .verticalScroll(rememberScrollState())
          ) {
            apps.forEachIndexed { index, app ->
              var isFocused by remember { mutableStateOf(false) }
              val itemModifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier

              Surface(
                onClick = {
                  onAppSelected(app)
                },
                modifier = itemModifier
                  .fillMaxWidth()
                  .onFocusChanged { isFocused = it.isFocused },
                shape = RoundedCornerShape(8.dp),
                color = if (isFocused) AccentCyan else Color(0x0CFFFFFF),
                border = BorderStroke(1.dp, if (isFocused) AccentCyan else Color(0x11FFFFFF))
              ) {
                Row(
                  modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  AndroidView(
                    factory = { context -> android.widget.ImageView(context) },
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
                      color = if (isFocused) BgStart.copy(alpha = 0.7f) else TextSecondary,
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
  }
}

@Composable
fun AppOptionsDialog(
  app: AppInfo,
  isFavorite: Boolean,
  onToggleFavorite: () -> Unit,
  onMoveApp: () -> Unit,
  onAppInfo: () -> Unit,
  onUninstall: () -> Unit,
  onDismiss: () -> Unit
) {
  var isClickEnabled by remember { mutableStateOf(false) }
  LaunchedEffect(Unit) {
    kotlinx.coroutines.delay(800) // Increased cooldown (800ms) to block ghost clicks on dialog open
    isClickEnabled = true
  }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier
        .width(280.dp)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF2080B11), // Obsidian Glass
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(Color(0x3D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .padding(16.dp)
          .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        // App Icon
        AndroidView(
          factory = { context -> android.widget.ImageView(context) },
          update = { it.setImageDrawable(app.icon) },
          modifier = Modifier.size(48.dp)
        )
        
        Spacer(modifier = Modifier.height(8.dp))

        // App Label
        Text(
          text = app.label,
          color = TextPrimary,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Options List
        val options = listOf(
          if (isFavorite) "Favorilerden Çıkar" else "Favorilere Ekle",
          "Uygulamayı Taşı",
          "Uygulama Bilgisi",
          "Kaldır (Uninstall)"
        )

        val firstItemFocusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
          kotlinx.coroutines.delay(100)
          try { firstItemFocusRequester.requestFocus() } catch(e: Exception) {}
        }

        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          options.forEachIndexed { index, option ->
            var isOptionFocused by remember { mutableStateOf(false) }
            var isDownReceivedOnItem by remember { mutableStateOf(false) }
            val itemModifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier
            val optionClickAction = {
              if (isClickEnabled) {
                isClickEnabled = false // Synchronous lock
                when (index) {
                  0 -> onToggleFavorite()
                  1 -> onMoveApp()
                  2 -> onAppInfo()
                  3 -> onUninstall()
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
              color = if (isOptionFocused) AccentCyan else Color(0x0CFFFFFF),
              border = BorderStroke(1.dp, if (isOptionFocused) AccentCyan else Color(0x11FFFFFF))
            ) {
              Box(
                modifier = Modifier.padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
              ) {
                Text(
                  text = option,
                  color = if (isOptionFocused) BgStart else TextPrimary,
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
  onSettingsClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  var isFocused by remember { mutableStateOf(false) }
  val scale by animateFloatAsState(
    targetValue = if (isFocused) 1.1f else 1.0f,
    animationSpec = tween(durationMillis = 150),
    label = "launcher_settings_scale"
  )

  Surface(
    onClick = onSettingsClick,
    modifier = modifier
      .size(40.dp)
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .onFocusChanged { isFocused = it.isFocused },
    shape = CircleShape,
    color = if (isFocused) CardBgFocused else SearchBarBg,
    border = BorderStroke(
      width = if (isFocused) 2.dp else 1.dp,
      color = if (isFocused) AccentCyan else Color(0x1EFFFFFF)
    )
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      Canvas(modifier = Modifier.size(20.dp)) {
        val strokeWidth = 2.dp.toPx()
        val tint = if (isFocused) AccentCyan else TextPrimary
        
        // Slider icon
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
  onClearRamClick: () -> Unit,
  onRestartLauncherClick: () -> Unit,
  screensaverTimeoutMin: Int = 5,
  screensaverFolder: String? = null,
  hasStorageAccess: Boolean = true,
  isEnglish: Boolean = false,
  isBrowserRemoved: Boolean = false,
  isFileManagerRemoved: Boolean = false,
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
  var currentSection by remember(initialSection) { mutableStateOf(initialSection) } // "main", "hide_apps", "color_picker", "screensaver_folder", "github_apps"
  var activeColorTarget by remember { mutableStateOf("start") } // "start" or "end"
  var browsingFolderPath by remember { mutableStateOf<String?>(null) }
  
  val mainSectionFocusRequester = remember { FocusRequester() }
  val hideAppsSectionFocusRequester = remember { FocusRequester() }
  val colorPickerSectionFocusRequester = remember { FocusRequester() }
  val extraSectionFocusRequester = remember { FocusRequester() }
  val closeButtonFocusRequester = remember { FocusRequester() }
  var isFirstComposition by remember { mutableStateOf(true) }
  var lastSection by remember { mutableStateOf(currentSection) }
  
  fun navigateBackInSettings() {
    if (currentSection == "main" || (initialSection != "main" && currentSection == initialSection)) {
      onDismiss()
      return
    }
    try { closeButtonFocusRequester.requestFocus() } catch (_: Exception) {}
    currentSection = when (currentSection) {
      "hide_apps", "github_apps" -> "apps"
      "color_picker" -> "appearance"
      "screensaver_folder" -> "screensaver"
      else -> "main"
    }
  }

  BackHandler(enabled = true) {
    navigateBackInSettings()
  }

  LaunchedEffect(currentSection, resumeTrigger) {
    kotlinx.coroutines.delay(35)
    
    val targetRequester = when (currentSection) {
      "hide_apps" -> hideAppsSectionFocusRequester
      "color_picker" -> colorPickerSectionFocusRequester
      "screensaver_folder", "github_apps", "apps", "screensaver", "private_dns", "language", "about", "system" -> extraSectionFocusRequester
      else -> mainSectionFocusRequester
    }

    if (currentSection != lastSection || isFirstComposition) {
      isFirstComposition = false
      lastSection = currentSection
      try {
        targetRequester.requestFocus()
      } catch (e: Exception) {
        try { closeButtonFocusRequester.requestFocus() } catch (ex: Exception) {}
      }
    } else {
      try {
        targetRequester.requestFocus()
      } catch (e: Exception) {
        try { closeButtonFocusRequester.requestFocus() } catch (ex: Exception) {}
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0x66000000))
      .clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null
      ) { onDismiss() }
      .focusProperties { canFocus = false },
    contentAlignment = Alignment.CenterEnd
  ) {
    Surface(
      modifier = modifier
        .fillMaxHeight()
        .width(330.dp)
        .onPreviewKeyEvent { ev ->
          if (ev.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN &&
            ev.nativeKeyEvent.keyCode == android.view.KeyEvent.KEYCODE_BACK
          ) {
            navigateBackInSettings()
            true
          } else false
        }
        .clickable(
          interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
          indication = null,
          enabled = true
        ) { /* Stop propagation */ },
      color = Color(0xF2080B11), // Obsidian Glass
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.horizontalGradient(listOf(Color(0x3D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Column(
          modifier = Modifier.weight(1f)
        ) {
          // Header Row with Close Button
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (currentSection != "main") {
                Surface(
                  onClick = { navigateBackInSettings() },
                  shape = CircleShape,
                  color = Color.Transparent,
                  modifier = Modifier.size(28.dp)
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(text = "←", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                  }
                }
                Spacer(modifier = Modifier.width(6.dp))
              }
              Text(
                text = when (currentSection) {
                  "appearance" -> if (isEnglish) "APPEARANCE & THEME" else "GÖRÜNÜM & TEMA"
                  "apps" -> if (isEnglish) "APPS & STORE" else "UYGULAMALAR & MAĞAZA"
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
                style = MaterialTheme.typography.titleMedium
              )
            }
            
            // Persistent Close Button to trap focus during section changes
            var isCloseFocused by remember { mutableStateOf(false) }
            Surface(
              onClick = { onDismiss() },
              shape = CircleShape,
              color = if (isCloseFocused) CardBgFocused else Color.Transparent,
              modifier = Modifier
                .size(28.dp)
                .focusRequester(closeButtonFocusRequester)
                .onFocusChanged { isCloseFocused = it.isFocused },
              border = BorderStroke(1.dp, if (isCloseFocused) AccentCyan else Color.Transparent)
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(text = "✕", color = if (isCloseFocused) AccentCyan else TextSecondary, fontSize = 14.sp)
              }
            }
          }

          // Options container
          val settingsContext = LocalContext.current
          val dnsLiveSummary = remember(currentSection) {
            val st = PrivateDnsManager.readState(settingsContext)
            when {
              !st.isSupported -> "Android 9+"
              st.mode == PrivateDnsManager.MODE_HOSTNAME && st.specifier.isNotBlank() -> st.specifier
              st.mode == PrivateDnsManager.MODE_OFF -> if (isEnglish) "Off" else "Kapalı"
              else -> if (isEnglish) "Automatic" else "Otomatik"
            }
          }
          val currentAppVersion = remember { UpdateChecker.getCurrentVersionName(settingsContext) }

          LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
          ) {
            if (currentSection == "main") {
              settingsMainCategoryMenu(
                isEnglish = isEnglish,
                gridColumns = currentColumns,
                presetTheme = currentTheme,
                screensaverTimeoutMin = screensaverTimeoutMin,
                dnsSummary = dnsLiveSummary,
                appVersion = currentAppVersion,
                hasUpdateAvailable = availableRelease?.isUpdateAvailable == true,
                firstFocusRequester = mainSectionFocusRequester,
                onSelectCategory = { cat ->
                  try { closeButtonFocusRequester.requestFocus() } catch (_: Exception) {}
                  currentSection = cat
                }
              )
            } else if (currentSection == "appearance") {
              // 1. Grid Size Section
              item(key = "grid_size") {
                Column {
                  Text(
                    text = "IZGARA BOYUTU (SÜTUN)",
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
                          isSelected -> AccentCyan
                          isOptFocused -> CardBgFocused
                          else -> SearchBarBg
                        },
                        border = BorderStroke(1.dp, if (isOptFocused || isSelected) AccentCyan else Color(0x11FFFFFF))
                      ) {
                        Box(
                          modifier = Modifier.padding(vertical = 6.dp),
                          contentAlignment = Alignment.Center
                        ) {
                          Text(
                            text = cols.toString(),
                            color = if (isSelected) BgStart else TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                          )
                        }
                      }
                    }
                  }
                }
              }

              // Uygulama İkon Boyutu Section
              item(key = "icon_size") {
                Column {
                  Text(
                    text = "UYGULAMA İKON BOYUTU",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                  Spacer(modifier = Modifier.height(6.dp))

                  val sizeOptions = listOf(
                    "small" to "Küçük",
                    "standard" to "Standart",
                    "large" to "Büyük",
                    "extra_large" to "Ç. Büyük"
                  )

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
                          isSelected -> AccentCyan
                          isOptFocused -> CardBgFocused
                          else -> SearchBarBg
                        },
                        border = BorderStroke(1.dp, if (isOptFocused || isSelected) AccentCyan else Color(0x11FFFFFF))
                      ) {
                        Box(
                          modifier = Modifier.padding(vertical = 6.dp),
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

              // 2. Sort Type Section
              item(key = "sort_type") {
                Column {
                  Text(
                    text = "UYGULAMA SIRALAMASI",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                  Spacer(modifier = Modifier.height(6.dp))

                  val sortOptions = listOf(
                    "custom" to "Özel Sıralama (Manuel)",
                    "alphabetical" to "Alfabetik (A-Z)"
                  )
                  
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sortOptions.forEach { (type, label) ->
                      var isOptFocused by remember { mutableStateOf(false) }
                      val isSelected = currentSortType == type
                      
                      Surface(
                        onClick = { onSortTypeSelected(type) },
                        modifier = Modifier
                          .fillMaxWidth()
                          .onFocusChanged { isOptFocused = it.isFocused },
                        shape = RoundedCornerShape(8.dp),
                        color = when {
                          isSelected -> AccentCyan
                          isOptFocused -> CardBgFocused
                          else -> SearchBarBg
                        },
                        border = BorderStroke(1.dp, if (isOptFocused || isSelected) AccentCyan else Color(0x11FFFFFF))
                      ) {
                        Box(
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                          contentAlignment = Alignment.CenterStart
                        ) {
                          Text(
                            text = label,
                            color = if (isSelected) BgStart else TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                          )
                        }
                      }
                    }
                  }
                }
              }

              // 3. Background Settings Section
              item(key = "bg_style") {
                Column {
                  Text(
                    text = "ARKAPLAN STİLİ",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                  Spacer(modifier = Modifier.height(6.dp))

                  val bgStyles = listOf(
                    "preset" to "Temalar",
                    "custom_color" to "Özel Renk",
                    "custom_image" to "Fotoğraf"
                  )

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
                          isSelected -> AccentCyan
                          isOptFocused -> CardBgFocused
                          else -> SearchBarBg
                        },
                        border = BorderStroke(1.dp, if (isOptFocused || isSelected) AccentCyan else Color(0x11FFFFFF))
                      ) {
                        Box(
                          modifier = Modifier.padding(vertical = 6.dp),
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

              if (backgroundType == "preset") {
                item(key = "theme_colors") {
                  Column {
                    Text(
                      text = "ARKAPLAN TEMA RENKLERİ",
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
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                      modifier = Modifier.fillMaxWidth()
                    ) {
                      items(themeOptions.size) { idx ->
                        val (themeName, themeLabel) = themeOptions[idx]
                        val isSelected = currentTheme == themeName
                        var isOptFocused by remember { mutableStateOf(false) }

                        Surface(
                          onClick = { onThemeSelected(themeName) },
                          modifier = Modifier
                            .onFocusChanged { isOptFocused = it.isFocused },
                          shape = RoundedCornerShape(6.dp),
                          color = when {
                            isSelected -> AccentCyan
                            isOptFocused -> CardBgFocused
                            else -> SearchBarBg
                          },
                          border = BorderStroke(1.dp, if (isOptFocused || isSelected) AccentCyan else Color(0x11FFFFFF))
                        ) {
                          Box(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                          ) {
                            Text(
                              text = themeLabel,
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
              }

              if (backgroundType == "custom_color") {
                item(key = "custom_color_edit") {
                  var isEditColorsFocused by remember { mutableStateOf(false) }
                  Surface(
                    onClick = {
                      try { closeButtonFocusRequester.requestFocus() } catch (e: Exception) {}
                      currentSection = "color_picker"
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .onFocusChanged { isEditColorsFocused = it.isFocused },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isEditColorsFocused) CardBgFocused else SearchBarBg,
                    border = BorderStroke(1.dp, if (isEditColorsFocused) AccentCyan else Color(0x11FFFFFF))
                  ) {
                    Box(
                      modifier = Modifier.padding(vertical = 8.dp),
                      contentAlignment = Alignment.Center
                    ) {
                      Text(
                        text = "Renk Paletini Düzenle",
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                      )
                    }
                  }
                }
              }

              if (backgroundType == "custom_image") {
                item(key = "custom_image_options") {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    var isSelectFocused by remember { mutableStateOf(false) }
                    Surface(
                      onClick = onSelectPhotoClick,
                      modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isSelectFocused = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = if (isSelectFocused) CardBgFocused else SearchBarBg,
                      border = BorderStroke(1.dp, if (isSelectFocused) AccentCyan else Color(0x11FFFFFF))
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                      ) {
                        Text(
                          text = if (customImageUri != null) "Fotoğrafı Değiştir (Galeri)" else "Fotoğraf Seç (Galeri)",
                          color = TextPrimary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodyMedium
                        )
                      }
                    }

                    if (customImageUri != null) {
                      var isRemoveFocused by remember { mutableStateOf(false) }
                      Surface(
                        onClick = {
                          onRemovePhotoClick()
                          try { mainSectionFocusRequester.requestFocus() } catch (e: Exception) {}
                        },
                        modifier = Modifier
                          .fillMaxWidth()
                          .onFocusChanged { isRemoveFocused = it.isFocused },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isRemoveFocused) Color(0xFFC62828) else SearchBarBg,
                        border = BorderStroke(1.dp, if (isRemoveFocused) Color.Red else Color(0x11FFFFFF))
                      ) {
                        Box(
                          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                          contentAlignment = Alignment.Center
                        ) {
                          Text(
                            text = "Özel Fotoğrafı Kaldır",
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                          )
                        }
                      }
                    }
                  }
                }
              }

            } else if (currentSection == "system") {
              // 5. Default Launcher Manager Options
              item(key = "default_launcher") {
                Column {
                  Text(
                    text = "VARSAYILAN UYGULAMA AYARLARI",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                  Spacer(modifier = Modifier.height(6.dp))

                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Dizdar Launcher Yap Button
                    var isSetDefaultFocused by remember { mutableStateOf(false) }
                    Surface(
                      onClick = onOpenAccessibilitySettings,
                      modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(extraSectionFocusRequester)
                        .onFocusChanged { isSetDefaultFocused = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = if (isSetDefaultFocused) CardBgFocused else SearchBarBg,
                      border = BorderStroke(1.dp, if (isSetDefaultFocused) AccentCyan else Color(0x11FFFFFF))
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                      ) {
                        Text(
                          text = "Dizdar Launcher'ı Varsayılan Yap",
                          color = TextPrimary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodyMedium
                        )
                      }
                    }

                    // Orijinal Arayüze Geri Dön Button
                    var isRestoreOriginalFocused by remember { mutableStateOf(false) }
                    Surface(
                      onClick = onRestoreOriginalLauncher,
                      modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isRestoreOriginalFocused = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = if (isRestoreOriginalFocused) CardBgFocused else SearchBarBg,
                      border = BorderStroke(1.dp, if (isRestoreOriginalFocused) AccentCyan else Color(0x11FFFFFF))
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                      ) {
                        Text(
                          text = "Orijinal Arayüze Geri Dön",
                          color = TextSecondary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodyMedium
                        )
                      }
                    }

                    // Sistem Varsayılan Ayarları Button
                    var isSysDefaultsFocused by remember { mutableStateOf(false) }
                    Surface(
                      onClick = onSetDefaultLauncher,
                      modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isSysDefaultsFocused = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = if (isSysDefaultsFocused) CardBgFocused else SearchBarBg,
                      border = BorderStroke(1.dp, if (isSysDefaultsFocused) AccentCyan else Color(0x11FFFFFF))
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                      ) {
                        Text(
                          text = "Sistem Varsayılan Ayarları (Gelişmiş)",
                          color = TextSecondary.copy(alpha = 0.8f),
                          fontWeight = FontWeight.Normal,
                          style = MaterialTheme.typography.bodySmall
                        )
                      }
                    }
                  }
                }
              }

              // 6. RAM & System Tools Section
              item(key = "system_tools") {
                Column {
                  Text(
                    text = "TANI VE SİSTEM ARAÇLARI",
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall
                  )
                  Spacer(modifier = Modifier.height(6.dp))

                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // RAM Temizliği Button
                    var isRamFocused by remember { mutableStateOf(false) }
                    Surface(
                      onClick = onClearRamClick,
                      modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isRamFocused = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = if (isRamFocused) CardBgFocused else SearchBarBg,
                      border = BorderStroke(1.dp, if (isRamFocused) AccentCyan else Color(0x11FFFFFF))
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                      ) {
                        Text(
                          text = "RAM & CPU Temizliği (Hızlandırma)",
                          color = TextPrimary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodyMedium
                        )
                      }
                    }

                    // Başlatıcıyı Yeniden Başlat Button
                    var isRestartFocused by remember { mutableStateOf(false) }
                    Surface(
                      onClick = onRestartLauncherClick,
                      modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isRestartFocused = it.isFocused },
                      shape = RoundedCornerShape(8.dp),
                      color = if (isRestartFocused) CardBgFocused else SearchBarBg,
                      border = BorderStroke(1.dp, if (isRestartFocused) AccentCyan else Color(0x11FFFFFF))
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                      ) {
                        Text(
                          text = "Başlatıcıyı Yeniden Başlat",
                          color = TextPrimary,
                          fontWeight = FontWeight.Bold,
                          style = MaterialTheme.typography.bodyMedium
                        )
                      }
                    }
                  }
                }
              }

            } else if (currentSection == "apps") {
              appsManagementSection(
                isEnglish = isEnglish,
                isBrowserRemoved = isBrowserRemoved,
                isFileManagerRemoved = isFileManagerRemoved,
                isMediaViewerInstalled = isMediaViewerInstalled,
                mediaViewerStatus = mediaViewerStatus,
                focusRequester = extraSectionFocusRequester,
                onOpenHideApps = {
                  try { closeButtonFocusRequester.requestFocus() } catch (_: Exception) {}
                  currentSection = "hide_apps"
                },
                onOpenGithubApps = {
                  try { closeButtonFocusRequester.requestFocus() } catch (_: Exception) {}
                  currentSection = "github_apps"
                  onLoadGithubApps(false)
                },
                onMediaViewerClick = onMediaViewerClick,
                onToggleBrowserRemoved = onToggleBrowserRemoved,
                onToggleFileManagerRemoved = onToggleFileManagerRemoved
              )
            } else if (currentSection == "screensaver") {
              screensaverSubMenuSection(
                isEnglish = isEnglish,
                screensaverTimeoutMin = screensaverTimeoutMin,
                screensaverFolder = screensaverFolder,
                focusRequester = extraSectionFocusRequester,
                onScreensaverTimeoutSelected = onScreensaverTimeoutSelected,
                onOpenFolderSettings = {
                  try { closeButtonFocusRequester.requestFocus() } catch (_: Exception) {}
                  currentSection = "screensaver_folder"
                },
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
                currentFolder = screensaverFolder,
                browsingPath = browsingFolderPath,
                hasStorageAccess = hasStorageAccess,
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
                  // Start color preview button
                  var isStartFoc by remember { mutableStateOf(false) }
                  val isStartActive = activeColorTarget == "start"
                  val itemMod = Modifier.focusRequester(colorPickerSectionFocusRequester)
                  Surface(
                    onClick = { activeColorTarget = "start" },
                    modifier = itemMod
                      .weight(1f)
                      .onFocusChanged { isStartFoc = it.isFocused },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isStartActive) AccentCyan else if (isStartFoc) CardBgFocused else SearchBarBg,
                    border = BorderStroke(1.dp, if (isStartActive || isStartFoc) AccentCyan else Color(0x11FFFFFF))
                  ) {
                    Column(
                      modifier = Modifier.padding(8.dp),
                      horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                      Text(
                        text = "BAŞLANGIÇ",
                        color = if (isStartActive) BgStart else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                      )
                      Spacer(modifier = Modifier.height(4.dp))
                      val parsedStartColor = remember(customBgStart) {
                        try { Color(android.graphics.Color.parseColor(customBgStart)) } catch (e: Exception) { BgStart }
                      }
                      Box(
                        modifier = Modifier
                          .size(32.dp)
                          .background(parsedStartColor, RoundedCornerShape(6.dp))
                          .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                      )
                    }
                  }

                  // End color preview button
                  var isEndFoc by remember { mutableStateOf(false) }
                  val isEndActive = activeColorTarget == "end"
                  Surface(
                    onClick = { activeColorTarget = "end" },
                    modifier = Modifier
                      .weight(1f)
                      .onFocusChanged { isEndFoc = it.isFocused },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isEndActive) AccentCyan else if (isEndFoc) CardBgFocused else SearchBarBg,
                    border = BorderStroke(1.dp, if (isEndActive || isEndFoc) AccentCyan else Color(0x11FFFFFF))
                  ) {
                    Column(
                      modifier = Modifier.padding(8.dp),
                      horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                      Text(
                        text = "BİTİŞ",
                        color = if (isEndActive) BgStart else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelSmall
                      )
                      Spacer(modifier = Modifier.height(4.dp))
                      val parsedEndColor = remember(customBgEnd) {
                        try { Color(android.graphics.Color.parseColor(customBgEnd)) } catch (e: Exception) { BgEnd }
                      }
                      Box(
                        modifier = Modifier
                          .size(32.dp)
                          .background(parsedEndColor, RoundedCornerShape(6.dp))
                          .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                      )
                    }
                  }
                }
              }

              item(key = "picker_title") {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                  text = if (activeColorTarget == "start") "BAŞLANGIÇ RENGİ SEÇİNİZ" else "BİTİŞ RENGİ SEÇİNİZ",
                  color = TextSecondary,
                  fontWeight = FontWeight.Bold,
                  style = MaterialTheme.typography.labelSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
              }

              val rows = (0 until 4).map { r -> ColorPickerPresets.subList(r * 4, (r + 1) * 4) }
              rows.forEachIndexed { rIndex, rowColors ->
                item(key = "color_row_$rIndex") {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                          .size(42.dp)
                          .onFocusChanged { isColorCircleFocused = it.isFocused },
                        shape = CircleShape,
                        color = colColor,
                        border = BorderStroke(
                          width = if (isColorCircleFocused) 3.dp else if (isSelectedColor) 2.dp else 1.dp,
                          color = if (isColorCircleFocused) AccentCyan else if (isSelectedColor) Color.White else Color.White.copy(alpha = 0.15f)
                        )
                      ) {
                        Box(modifier = Modifier.fillMaxSize())
                      }
                    }
                  }
                }
              }
            } else if (currentSection == "hide_apps") {
              item {
                Text(
                  text = "GİZLENECEK UYGULAMALARI SEÇİN",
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
                  color = if (isAppRowFocused) CardBgFocused else SearchBarBg,
                  border = BorderStroke(1.dp, if (isAppRowFocused) AccentCyan else Color(0x11FFFFFF))
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.weight(1f)
                    ) {
                      AndroidView(
                        factory = { context -> android.widget.ImageView(context) },
                        update = { it.setImageDrawable(app.icon) },
                        modifier = Modifier.size(24.dp)
                      )
                      Spacer(modifier = Modifier.width(8.dp))
                      Text(
                        text = app.label,
                        color = if (isHidden) TextSecondary else TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (isHidden) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
                      )
                    }
                    Box(
                      modifier = Modifier
                        .size(20.dp)
                        .background(
                          color = if (isHidden) Color(0xFFC62828) else Color(0x1AFFFFFF),
                          shape = RoundedCornerShape(4.dp)
                        )
                        .border(
                          width = 1.dp,
                          color = if (isHidden) Color.Red else Color.White.copy(alpha = 0.2f),
                          shape = RoundedCornerShape(4.dp)
                        ),
                      contentAlignment = Alignment.Center
                    ) {
                      if (isHidden) {
                        Text(
                          text = "✕",
                          color = Color.White,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold
                        )
                      } else {
                        Text(
                          text = "✓",
                          color = AccentCyan,
                          fontSize = 10.sp,
                          fontWeight = FontWeight.Bold
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }

        // Footer close button
        var isFooterCloseFocused by remember { mutableStateOf(false) }
        Surface(
          onClick = {
            if (currentSection != "main") {
              currentSection = "main"
            } else {
              onDismiss()
            }
          },
          modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFooterCloseFocused = it.isFocused },
          shape = RoundedCornerShape(8.dp),
          color = if (isFooterCloseFocused) AccentCyan else Color(0x0CFFFFFF),
          border = BorderStroke(1.dp, if (isFooterCloseFocused) AccentCyan else Color(0x11FFFFFF))
        ) {
          Box(
            modifier = Modifier.padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
          ) {
            Text(
              text = if (currentSection != "main") "Geri" else "Kapat",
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
  onDismiss: () -> Unit
) {
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      modifier = Modifier
        .width(420.dp)
        .wrapContentHeight(),
      shape = RoundedCornerShape(16.dp),
      color = Color(0xF2080B11), // Obsidian Glass
      border = BorderStroke(
        width = 1.dp,
        brush = Brush.verticalGradient(listOf(Color(0x3D00E5FF), Color.Transparent))
      )
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        // Title
        Text(
          text = "Ekran Yansıtma Kılavuzu",
          color = AccentCyan,
          fontWeight = FontWeight.Bold,
          style = MaterialTheme.typography.titleLarge,
          textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Info Text
        Text(
          text = "Televizyonunuzda ek bir uygulama yüklemeden ekran yansıtmak için şu yöntemleri kullanabilirsiniz:\n\n" +
              "1. Google Cast (Ücretsiz):\n" +
              "• Bilgisayarınızda Google Chrome veya MS Edge tarayıcısını açın.\n" +
              "• Sağ üstteki menüden 'Yayınla' (Cast) seçeneğine tıklayın.\n" +
              "• Kaynak kısmından 'Ekranı Yayınla' seçip listenizdeki TV'yi seçin.\n\n" +
              "2. Kumanda ile Kablosuz Ekran (Ekran Genişletme):\n" +
              "• Kumandanızdaki 'Source' (Kaynak) tuşuna basın.\n" +
              "• Listeden 'Kablosuz Ekran' (Wireless Display) seçeneğini seçin.\n" +
              "• Bilgisayarınızda Windows + K tuşlarına basarak TV'nizi bulun.\n" +
              "• Bu yöntemle TV'nizi 2. ekran (genişletilmiş masaüstü) olarak kullanabilirsiniz.",
          color = TextSecondary,
          style = MaterialTheme.typography.bodyMedium,
          textAlign = TextAlign.Start
        )

        Spacer(modifier = Modifier.height(20.dp))

        val firstItemFocusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) {
          kotlinx.coroutines.delay(100)
          try { firstItemFocusRequester.requestFocus() } catch(e: Exception) {}
        }

        Column(
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth()
        ) {
          // Close Button
          var isCloseFocused by remember { mutableStateOf(false) }
          Surface(
            onClick = onDismiss,
            modifier = Modifier
              .focusRequester(firstItemFocusRequester)
              .fillMaxWidth()
              .onFocusChanged { isCloseFocused = it.isFocused },
            shape = RoundedCornerShape(8.dp),
            color = if (isCloseFocused) AccentCyan else Color(0x0CFFFFFF),
            border = BorderStroke(1.dp, if (isCloseFocused) AccentCyan else Color(0x11FFFFFF))
          ) {
            Box(
              modifier = Modifier.padding(vertical = 10.dp),
              contentAlignment = Alignment.Center
            ) {
              Text(
                text = "Kapat",
                color = if (isCloseFocused) BgStart else TextPrimary,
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

