package com.example.tvlauncher.screensaver

import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.theme.TextPrimary
import com.example.tvlauncher.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun ScreensaverSlideshowView(
    currentTime: String,
    currentDate: String,
    isEnglish: Boolean = false,
    reloadNonce: Int = 0,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

    val source = remember(reloadNonce) { ScreensaverPrefs.getSource(context) }
    val intervalMs = remember(reloadNonce) { ScreensaverPrefs.getSlideIntervalSec(context) * 1000L }
    val scaleMode = remember(reloadNonce) { ScreensaverPrefs.getScaleMode(context) }
    val showClock = remember(reloadNonce) { ScreensaverPrefs.isShowClockOverlay(context) }

    BackHandler(enabled = true) {
        onDismiss()
    }

    var imageList by remember(source, reloadNonce) { mutableStateOf<List<String>>(emptyList()) }
    var currentImageIndex by remember(source, reloadNonce) { mutableIntStateOf(0) }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(source, reloadNonce) {
        val loaded = withContext(Dispatchers.IO) {
            ScreensaverEngine.loadActiveImages(context)
        }
        imageList = loaded
        currentImageIndex = 0

        // Background refresh ONLY when Google Photos is the active source and cache is empty or stale
        if (source == ScreensaverSource.GOOGLE_PHOTOS) {
            val albumUrl = ScreensaverPrefs.getGoogleAlbumUrl(context)
            val shouldSync = albumUrl.isNotBlank() && (loaded.isEmpty() || GooglePhotosAlbumSync.isSyncDue(context))
            if (shouldSync) {
                val result = withContext(Dispatchers.IO) {
                    GooglePhotosAlbumSync.syncAlbum(context, albumUrl)
                }
                if (result.success) {
                    val refreshed = withContext(Dispatchers.IO) {
                        ScreensaverEngine.loadActiveImages(context)
                    }
                    imageList = refreshed
                    currentImageIndex = 0
                }
            }
        }
    }

    // Load one downsampled photo at a time to keep RAM footprint tiny on 2 GB TV boxes
    LaunchedEffect(imageList, currentImageIndex, intervalMs) {
        if (imageList.isNotEmpty()) {
            val targetRef = imageList[currentImageIndex % imageList.size]
            val bmp = withContext(Dispatchers.IO) {
                ScreensaverMediaLoader.decodeSampledBitmap(context, targetRef, 1280, 720)
            }
            if (bmp != null) {
                currentBitmap = bmp
            }
            if (imageList.size > 1) {
                delay(intervalMs)
                currentImageIndex = (currentImageIndex + 1) % imageList.size
            }
        } else {
            currentBitmap = null
        }
    }

    // Normalized shift steps to prevent OLED burn-in in both pure-black and photo modes
    val normalizedSteps = remember {
        listOf(
            0f to 0f,
            -1f to -0.8f,
            1f to -0.7f,
            -0.85f to 0.9f,
            0.9f to 0.8f
        )
    }
    var stepIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
        while (true) {
            delay(45_000L)
            stepIndex = (stepIndex + 1) % normalizedSteps.size
        }
    }

    val wakeHint = if (isEnglish) {
        "Press any key or tap to wake"
    } else {
        "Uyanmak için herhangi bir tuşa basın veya dokunun"
    }
    val emptySourceHint = when (source) {
        ScreensaverSource.LOCAL -> if (isEnglish) {
            "No images in ${ScreensaverEngine.DEFAULT_LOCAL_FOLDER_NAME} folder"
        } else {
            "${ScreensaverEngine.DEFAULT_LOCAL_FOLDER_NAME} klasöründe görsel yok"
        }
        ScreensaverSource.GOOGLE_PHOTOS -> if (isEnglish) {
            "Google Photos album not configured or empty"
        } else {
            "Google Fotoğraflar albümü ayarlanmadı veya boş"
        }
        ScreensaverSource.OLED_CLOCK -> ""
    }
    val overlayDescription = if (isEnglish) {
        "Screensaver active. $wakeHint"
    } else {
        "Ekran koruyucu etkin. $wakeHint"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .semantics { contentDescription = overlayDescription }
            .onKeyEvent { ev ->
                if (ev.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    onDismiss()
                    true
                } else {
                    true
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        val compactScreen = maxWidth < 500.dp
        val maxShiftX = (maxWidth * 0.12f).coerceIn(12.dp, 120.dp)
        val maxShiftY = (maxHeight * 0.10f).coerceIn(10.dp, 64.dp)
        val step = normalizedSteps[stepIndex]

        val offsetX by animateDpAsState(maxShiftX * step.first, animationSpec = tween(1500), label = "oled_x")
        val offsetY by animateDpAsState(maxShiftY * step.second, animationSpec = tween(1500), label = "oled_y")

        val photoShiftX by animateDpAsState(14.dp * step.first, animationSpec = tween(1500), label = "photo_x")
        val photoShiftY by animateDpAsState(10.dp * step.second, animationSpec = tween(1500), label = "photo_y")

        val bmp = currentBitmap
        if (bmp != null && source != ScreensaverSource.OLED_CLOCK) {
            val contentScale = if (scaleMode == "fit") ContentScale.Fit else ContentScale.Crop
            Crossfade(
                targetState = bmp,
                animationSpec = tween(durationMillis = 900),
                label = "screensaver_photo"
            ) { frame ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = frame.asImageBitmap(),
                        contentDescription = null,
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            if (showClock) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.72f)
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .safeDrawingPadding()
                        .padding(
                            horizontal = if (compactScreen) 20.dp else 40.dp,
                            vertical = if (compactScreen) 20.dp else 32.dp
                        )
                        .offset(x = photoShiftX, y = photoShiftY),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = currentTime,
                        color = TextPrimary,
                        fontSize = if (compactScreen) 48.sp else 64.sp,
                        fontWeight = FontWeight.Light,
                        style = MaterialTheme.typography.displaySmall.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(0f, 3f),
                                blurRadius = 10f
                            )
                        )
                    )
                    Text(
                        text = currentDate,
                        color = TextPrimary.copy(alpha = 0.90f),
                        style = MaterialTheme.typography.titleMedium.copy(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(0f, 2f),
                                blurRadius = 8f
                            )
                        )
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .padding(horizontal = 24.dp)
                    .offset(x = offsetX, y = offsetY),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = currentTime,
                    color = TextPrimary.copy(alpha = 0.90f),
                    fontSize = if (compactScreen) 58.sp else 84.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = currentDate,
                    color = TextSecondary.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.titleMedium
                )
                if (emptySourceHint.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = emptySourceHint,
                        color = TextSecondary.copy(alpha = 0.55f),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = wakeHint,
                    color = TextSecondary.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
