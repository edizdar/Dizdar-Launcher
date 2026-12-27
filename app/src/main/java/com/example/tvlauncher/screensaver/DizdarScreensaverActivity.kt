package com.example.tvlauncher.screensaver

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvlauncher.R
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.files.PureQrEncoder
import com.example.tvlauncher.theme.AccentCyan
import com.example.tvlauncher.theme.BgEnd
import com.example.tvlauncher.theme.BgStart
import com.example.tvlauncher.theme.CardBgFocused
import com.example.tvlauncher.theme.FocusRingWhite
import com.example.tvlauncher.theme.SuccessGreen
import com.example.tvlauncher.theme.SurfaceGlass
import com.example.tvlauncher.theme.TextPrimary
import com.example.tvlauncher.theme.TextSecondary
import com.example.tvlauncher.theme.TvLauncherTheme
import com.example.tvlauncher.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DizdarScreensaverActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isEnglish = getSharedPreferences("dizdar_launcher_prefs", Context.MODE_PRIVATE)
            .getString("app_language", "tr") == "en"

        // Ensure default local screensaver folder exists as soon as the app opens
        ScreensaverEngine.ensureDefaultLocalFolder(this)

        setContent {
            TvLauncherTheme {
                ScreensaverManagerScreen(
                    isEnglish = isEnglish,
                    onClose = { finish() }
                )
            }
        }
    }
}

@Composable
private fun ScreensaverManagerScreen(
    isEnglish: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeSource by remember { mutableStateOf(ScreensaverPrefs.getSource(context)) }
    var localFolderPath by remember { mutableStateOf(ScreensaverEngine.resolveLocalFolder(context)) }
    var localImageCount by remember { mutableIntStateOf(0) }
    var hasMediaPerm by remember { mutableStateOf(ScreensaverMediaLoader.hasMediaReadPermission(context)) }

    var googleUrlInput by remember { mutableStateOf(ScreensaverPrefs.getGoogleAlbumUrl(context)) }
    var savedGoogleUrl by remember { mutableStateOf(ScreensaverPrefs.getGoogleAlbumUrl(context)) }
    var googleSyncedCount by remember { mutableIntStateOf(GooglePhotosAlbumSync.listCachedImages(context).size) }
    var googleLastSyncMs by remember { mutableStateOf(ScreensaverPrefs.getGoogleLastSyncMs(context)) }
    var googleError by remember { mutableStateOf(ScreensaverPrefs.getGoogleLastError(context)) }
    var isSyncing by remember { mutableStateOf(false) }

    var slideIntervalSec by remember { mutableIntStateOf(ScreensaverPrefs.getSlideIntervalSec(context)) }
    var scaleMode by remember { mutableStateOf(ScreensaverPrefs.getScaleMode(context)) }
    var shuffleEnabled by remember { mutableStateOf(ScreensaverPrefs.isShuffleEnabled(context)) }
    var showClockOverlay by remember { mutableStateOf(ScreensaverPrefs.isShowClockOverlay(context)) }

    var showPreview by remember { mutableStateOf(false) }
    var qrServerUrl by remember { mutableStateOf<String?>(null) }
    var qrServer by remember { mutableStateOf<ScreensaverWebConfigServer?>(null) }

    var refreshTick by remember { mutableIntStateOf(0) }

    fun refreshLocalCount() {
        scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                ScreensaverEngine.resolveLocalFolder(context)
            }
            localFolderPath = resolved
            hasMediaPerm = ScreensaverMediaLoader.hasMediaReadPermission(context)
            localImageCount = withContext(Dispatchers.IO) {
                ScreensaverMediaLoader.listImageUris(context, resolved).size
            }
        }
    }

    fun triggerGoogleSync(urlToSync: String) {
        val clean = urlToSync.trim()
        if (!GooglePhotosAlbumSync.isValidGooglePhotosUrl(clean)) {
            googleError = if (isEnglish) {
                "Enter a valid link (https://photos.app.goo.gl/... or https://photos.google.com/share/...)"
            } else {
                "Geçerli bir link girin (https://photos.app.goo.gl/... veya https://photos.google.com/share/...)"
            }
            return
        }
        ScreensaverPrefs.setGoogleAlbumUrl(context, clean)
        savedGoogleUrl = clean
        googleUrlInput = clean
        isSyncing = true
        googleError = ""
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                GooglePhotosAlbumSync.syncAlbum(context, clean)
            }
            googleSyncedCount = withContext(Dispatchers.IO) {
                GooglePhotosAlbumSync.listCachedImages(context).size
            }
            googleLastSyncMs = ScreensaverPrefs.getGoogleLastSyncMs(context)
            googleError = res.errorMessage
            isSyncing = false
            refreshTick++
            Toast.makeText(
                context,
                if (res.success) {
                    if (isEnglish) "Synced ${res.downloadedCount} photos" else "${res.downloadedCount} fotoğraf eşitlendi"
                } else {
                    res.errorMessage
                },
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshLocalCount()
    }

    DisposableEffect(Unit) {
        onDispose {
            qrServer?.stop()
            qrServer = null
        }
    }

    LaunchedEffect(Unit) {
        refreshLocalCount()
    }

    if (showPreview) {
        var currentTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
        var currentDate by remember {
            val loc = if (isEnglish) Locale.ENGLISH else Locale("tr", "TR")
            mutableStateOf(SimpleDateFormat("dd MMMM EEEE", loc).format(Date()))
        }
        LaunchedEffect(Unit) {
            while (true) {
                currentTime = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                val loc = if (isEnglish) Locale.ENGLISH else Locale("tr", "TR")
                currentDate = SimpleDateFormat("dd MMMM EEEE", loc).format(Date())
                delay(15_000L)
            }
        }
        ScreensaverSlideshowView(
            currentTime = currentTime,
            currentDate = currentDate,
            isEnglish = isEnglish,
            reloadNonce = refreshTick,
            onDismiss = { showPreview = false }
        )
        return
    }

    val bgBrush = remember {
        Brush.verticalGradient(listOf(BgStart, Color(0xFF0A1220), BgEnd))
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .safeDrawingPadding()
    ) {
        val isWide = maxWidth >= 700.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isWide) 28.dp else 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_dizdar_screensaver),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp)
                    )
                    Column {
                        Text(
                            text = if (isEnglish) "Dizdar Screensaver" else "Dizdar Ekran Koruyucu",
                            color = TextPrimary,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isEnglish) {
                                "Only images from the selected source are displayed"
                            } else {
                                "Yalnızca seçili kaynaktaki görseller gösterilir"
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                SsButton(
                    text = if (isEnglish) "Close" else "Kapat",
                    onClick = onClose
                )
            }

            // Section 1: Mutually Exclusive Source Selector
            SectionCard(title = if (isEnglish) "1. IMAGE SOURCE" else "1. GÖRSEL KAYNAĞI") {
                val sources = listOf(
                    Triple(
                        ScreensaverSource.LOCAL,
                        if (isEnglish) "Local Folder" else "Yerel Klasör",
                        if (isEnglish) "$localImageCount images" else "$localImageCount görsel"
                    ),
                    Triple(
                        ScreensaverSource.GOOGLE_PHOTOS,
                        if (isEnglish) "Google Photos Album" else "Google Fotoğraflar Albümü",
                        if (isEnglish) "$googleSyncedCount synced" else "$googleSyncedCount eşitlenmiş"
                    ),
                    Triple(
                        ScreensaverSource.OLED_CLOCK,
                        if (isEnglish) "OLED Clock Only" else "Sadece OLED Saat",
                        if (isEnglish) "Pure black" else "Saf siyah"
                    )
                )

                if (isWide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        sources.forEach { (src, title, sub) ->
                            SourceRadioCard(
                                title = title,
                                subtitle = sub,
                                selected = activeSource == src,
                                onClick = {
                                    activeSource = src
                                    ScreensaverPrefs.setSource(context, src)
                                    if (src == ScreensaverSource.LOCAL) {
                                        refreshLocalCount()
                                    } else {
                                        qrServer?.stop()
                                        qrServer = null
                                        qrServerUrl = null
                                    }
                                    refreshTick++
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        sources.forEach { (src, title, sub) ->
                            SourceRadioCard(
                                title = title,
                                subtitle = sub,
                                selected = activeSource == src,
                                onClick = {
                                    activeSource = src
                                    ScreensaverPrefs.setSource(context, src)
                                    if (src == ScreensaverSource.LOCAL) {
                                        refreshLocalCount()
                                    } else {
                                        qrServer?.stop()
                                        qrServer = null
                                        qrServerUrl = null
                                    }
                                    refreshTick++
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Section 2: Active Source Configuration
            when (activeSource) {
                ScreensaverSource.LOCAL -> {
                    SectionCard(title = if (isEnglish) "2. LOCAL FOLDER SETTINGS" else "2. YEREL KLASÖR AYARLARI") {
                        Text(
                            text = localFolderPath,
                            color = AccentCyan,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (isEnglish) {
                                "Copy jpg/png/webp images into this folder using Dizdar Dosya, FTP, Web Transfer, or USB. Found: $localImageCount image(s)."
                            } else {
                                "Dizdar Dosya, FTP, Web Transfer veya USB ile bu klasöre jpg/png/webp görseller ekleyin. Bulunan: $localImageCount görsel."
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (!hasMediaPerm) {
                            Text(
                                text = if (isEnglish) {
                                    "Storage permission is required to read images from the shared Pictures folder."
                                } else {
                                    "Ortak Pictures klasöründeki görselleri okumak için depolama izni gereklidir."
                                },
                                color = WarningAmber,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            SsButton(
                                text = if (isEnglish) "↻ Refresh Folder" else "↻ Klasörü Yenile",
                                onClick = {
                                    refreshLocalCount()
                                    refreshTick++
                                },
                                highlight = true
                            )
                            if (!hasMediaPerm) {
                                SsButton(
                                    text = if (isEnglish) "Grant Storage Permission" else "Depolama İzni Ver",
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            }
                                            runCatching { context.startActivity(intent) }.onFailure {
                                                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                    Manifest.permission.READ_MEDIA_IMAGES
                                                } else {
                                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                                }
                                                permissionLauncher.launch(arrayOf(perm))
                                            }
                                        } else {
                                            permissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.READ_EXTERNAL_STORAGE,
                                                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                                                )
                                            )
                                        }
                                    }
                                )
                            }
                            if (!ScreensaverPrefs.getLocalFolderPath(context).isNullOrBlank()) {
                                SsButton(
                                    text = if (isEnglish) "Use Default Folder" else "Varsayılan Klasörü Kullan",
                                    onClick = {
                                        ScreensaverPrefs.setLocalFolderPath(context, null)
                                        refreshLocalCount()
                                        refreshTick++
                                    }
                                )
                            }
                        }
                    }
                }

                ScreensaverSource.GOOGLE_PHOTOS -> {
                    SectionCard(title = if (isEnglish) "2. GOOGLE PHOTOS SHARED ALBUM" else "2. GOOGLE FOTOĞRAFLAR PAYLAŞILAN ALBÜMÜ") {
                        Text(
                            text = if (isEnglish) {
                                "Enable 'Link sharing' on an album in Google Photos, then send the link from your phone with QR or paste it below."
                            } else {
                                "Google Fotoğraflar'da bir albümde 'Bağlantı paylaşımı'nı açın; ardından QR ile telefondan gönderin veya aşağıya yapıştırın."
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )

                        if (savedGoogleUrl.isNotBlank()) {
                            val syncInfo = if (googleLastSyncMs > 0L) {
                                val fmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                                if (isEnglish) {
                                    "Synced: $googleSyncedCount photos • Last: ${fmt.format(Date(googleLastSyncMs))}"
                                } else {
                                    "Eşitlenen: $googleSyncedCount fotoğraf • Son: ${fmt.format(Date(googleLastSyncMs))}"
                                }
                            } else {
                                if (isEnglish) "Not synced yet" else "Henüz eşitlenmedi"
                            }
                            Text(
                                text = syncInfo,
                                color = if (googleSyncedCount > 0) SuccessGreen else WarningAmber,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (googleError.isNotBlank()) {
                            Text(
                                text = "⚠ $googleError",
                                color = WarningAmber,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        OutlinedTextField(
                            value = googleUrlInput,
                            onValueChange = { googleUrlInput = it },
                            placeholder = {
                                Text("https://photos.app.goo.gl/...", color = TextSecondary)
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

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            SsButton(
                                text = if (isSyncing) {
                                    if (isEnglish) "Syncing..." else "Eşitleniyor..."
                                } else {
                                    if (isEnglish) "Save & Sync" else "Kaydet ve Eşitle"
                                },
                                highlight = true,
                                onClick = { if (!isSyncing) triggerGoogleSync(googleUrlInput) }
                            )
                            SsButton(
                                text = if (qrServerUrl != null) {
                                    if (isEnglish) "Hide QR" else "QR'ı Kapat"
                                } else {
                                    if (isEnglish) "📱 Send Link via QR" else "📱 QR ile Telefondan Gönder"
                                },
                                onClick = {
                                    if (qrServerUrl != null) {
                                        qrServer?.stop()
                                        qrServer = null
                                        qrServerUrl = null
                                    } else {
                                        val srv = ScreensaverWebConfigServer(
                                            isEnglish = isEnglish,
                                            onAlbumUrlReceived = { url ->
                                                scope.launch(Dispatchers.Main) {
                                                    qrServer?.stop()
                                                    qrServer = null
                                                    qrServerUrl = null
                                                    triggerGoogleSync(url)
                                                }
                                            }
                                        )
                                        val startedUrl = srv.start()
                                        if (startedUrl != null) {
                                            qrServer = srv
                                            qrServerUrl = startedUrl
                                        } else {
                                            Toast.makeText(
                                                context,
                                                if (isEnglish) "Local network (Wi-Fi/LAN) not found" else "Yerel ağ (Wi-Fi/LAN) bulunamadı",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            )
                            if (savedGoogleUrl.isNotBlank()) {
                                SsButton(
                                    text = if (isEnglish) "↻ Refresh Album" else "↻ Albümü Yenile",
                                    onClick = { if (!isSyncing) triggerGoogleSync(savedGoogleUrl) }
                                )
                            }
                            if (isSyncing) {
                                CircularProgressIndicator(
                                    color = AccentCyan,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(28.dp).align(Alignment.CenterVertically)
                                )
                            }
                        }

                        val activeQrUrl = qrServerUrl
                        if (activeQrUrl != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xCC0D1322),
                                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    ScreensaverQrCanvas(content = activeQrUrl, size = 148.dp)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = if (isEnglish) "Scan with your phone" else "Telefonunuzla okutun",
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = activeQrUrl,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = if (isEnglish) {
                                                "Your phone and TV must be on the same Wi-Fi/LAN network."
                                            } else {
                                                "Telefon ve TV aynı Wi-Fi/LAN ağında olmalıdır."
                                            },
                                            color = TextSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ScreensaverSource.OLED_CLOCK -> Unit
            }

            // Section 3: Slideshow Options
            SectionCard(title = if (isEnglish) "3. SLIDESHOW & DISPLAY" else "3. SLAYT VE GÖRÜNÜM") {
                Text(
                    text = if (isEnglish) "Slide Interval" else "Slayt Süresi",
                    color = TextSecondary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    ScreensaverPrefs.VALID_INTERVALS_SEC.forEach { sec ->
                        val label = if (isEnglish) "${sec}s" else "$sec sn"
                        OptionChip(
                            label = label,
                            selected = slideIntervalSec == sec,
                            onClick = {
                                slideIntervalSec = sec
                                ScreensaverPrefs.setSlideIntervalSec(context, sec)
                                refreshTick++
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OptionChip(
                        label = if (isEnglish) "Fill Screen (Crop)" else "Ekranı Doldur (Crop)",
                        selected = scaleMode == "crop",
                        onClick = {
                            scaleMode = "crop"
                            ScreensaverPrefs.setScaleMode(context, "crop")
                            refreshTick++
                        }
                    )
                    OptionChip(
                        label = if (isEnglish) "Fit Image" else "Ekrana Sığdır (Fit)",
                        selected = scaleMode == "fit",
                        onClick = {
                            scaleMode = "fit"
                            ScreensaverPrefs.setScaleMode(context, "fit")
                            refreshTick++
                        }
                    )
                    OptionChip(
                        label = if (shuffleEnabled) {
                            if (isEnglish) "Order: Shuffle" else "Sıra: Karışık"
                        } else {
                            if (isEnglish) "Order: Sequential" else "Sıra: Sıralı"
                        },
                        selected = shuffleEnabled,
                        onClick = {
                            val next = !shuffleEnabled
                            shuffleEnabled = next
                            ScreensaverPrefs.setShuffleEnabled(context, next)
                            refreshTick++
                        }
                    )
                    OptionChip(
                        label = if (showClockOverlay) {
                            if (isEnglish) "Clock: On" else "Saat: Açık"
                        } else {
                            if (isEnglish) "Clock: Off" else "Saat: Kapalı"
                        },
                        selected = showClockOverlay,
                        onClick = {
                            val next = !showClockOverlay
                            showClockOverlay = next
                            ScreensaverPrefs.setShowClockOverlay(context, next)
                            refreshTick++
                        }
                    )
                }
            }

            // Section 4: Actions
            SectionCard(title = if (isEnglish) "4. ACTIONS" else "4. İŞLEMLER") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    SsButton(
                        text = if (isEnglish) "▶ Preview Screensaver" else "▶ Ekran Koruyucuyu Önizle",
                        highlight = true,
                        onClick = { showPreview = true }
                    )
                    SsButton(
                        text = if (isEnglish) "⚙ Set as System Screensaver" else "⚙ Android Sistem Ekran Koruyucusu Yap",
                        onClick = {
                            val dreamIntent = Intent(Settings.ACTION_DREAM_SETTINGS)
                            runCatching {
                                context.startActivity(dreamIntent)
                            }.onFailure {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                                }.onFailure {
                                    Toast.makeText(
                                        context,
                                        if (isEnglish) {
                                            "Open Settings > Device Preferences > Screen saver and pick Dizdar Screensaver."
                                        } else {
                                            "Ayarlar > Cihaz Tercihleri > Ekran Koruyucu menüsünden Dizdar Ekran Koruyucu'yu seçin."
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceGlass,
        border = BorderStroke(1.dp, Color(0x22FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = AccentCyan,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun SourceRadioCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        color = when {
            focused -> CardBgFocused
            selected -> Color(0x2800E5FF)
            else -> Color(0x660D1322)
        },
        border = BorderStroke(
            width = if (focused) 2.5.dp else if (selected) 1.5.dp else 1.dp,
            color = when {
                focused -> FocusRingWhite
                selected -> AccentCyan
                else -> Color(0x22FFFFFF)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = (if (selected) "● " else "○ ") + title,
                color = if (focused || selected) AccentCyan else TextPrimary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier.onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(8.dp),
        color = when {
            focused -> AccentCyan
            selected -> Color(0x3300E5FF)
            else -> Color(0x660D1322)
        },
        border = BorderStroke(
            width = if (focused) 2.5.dp else if (selected) 1.5.dp else 1.dp,
            color = when {
                focused -> FocusRingWhite
                selected -> AccentCyan
                else -> Color(0x22FFFFFF)
            }
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (focused) BgStart else if (selected) AccentCyan else TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SsButton(
    text: String,
    onClick: () -> Unit,
    highlight: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = Modifier.onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(10.dp),
        color = when {
            focused -> AccentCyan
            highlight -> Color(0x3300E5FF)
            else -> Color(0xAA162032)
        },
        border = BorderStroke(
            width = if (focused) 2.5.dp else if (highlight) 1.5.dp else 1.dp,
            color = when {
                focused -> FocusRingWhite
                highlight -> AccentCyan
                else -> Color(0x33FFFFFF)
            }
        )
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (focused) BgStart else TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ScreensaverQrCanvas(content: String, size: Dp) {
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
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}
