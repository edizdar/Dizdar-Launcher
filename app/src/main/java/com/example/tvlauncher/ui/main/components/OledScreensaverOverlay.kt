package com.example.tvlauncher.ui.main.components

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
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.tvlauncher.data.ScreensaverMediaLoader
import com.example.tvlauncher.theme.TextPrimary
import com.example.tvlauncher.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun OledScreensaverOverlay(
    currentTime: String,
    currentDate: String,
    folderRef: String?,
    isEnglish: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

    BackHandler(enabled = true) {
        onDismiss()
    }

    // Load image list once when screensaver starts (off main thread)
    var imageList by remember(folderRef) { mutableStateOf<List<String>>(emptyList()) }
    var currentImageIndex by remember(folderRef) { mutableStateOf(0) }
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(folderRef) {
        imageList = withContext(Dispatchers.IO) {
            ScreensaverMediaLoader.listImageUris(context, folderRef)
        }
        currentImageIndex = 0
    }

    // Load one downsampled photo at a time to keep memory footprint tiny
    LaunchedEffect(imageList, currentImageIndex) {
        if (imageList.isNotEmpty()) {
            val targetRef = imageList[currentImageIndex % imageList.size]
            val bmp = withContext(Dispatchers.IO) {
                ScreensaverMediaLoader.decodeSampledBitmap(context, targetRef, 1280, 720)
            }
            currentBitmap = bmp
            if (imageList.size > 1) {
                delay(12_000L)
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
    var stepIndex by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (_: Exception) {}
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
                    // Consume orphan ACTION_UP while overlay is visible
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

        val targetOffsetX = maxShiftX * step.first
        val targetOffsetY = maxShiftY * step.second
        val offsetX by animateDpAsState(targetOffsetX, animationSpec = tween(1500), label = "oled_x")
        val offsetY by animateDpAsState(targetOffsetY, animationSpec = tween(1500), label = "oled_y")

        // Subtle pixel shift in photo mode as well so clock never burns into OLED panels
        val photoShiftX by animateDpAsState(14.dp * step.first, animationSpec = tween(1500), label = "photo_x")
        val photoShiftY by animateDpAsState(10.dp * step.second, animationSpec = tween(1500), label = "photo_y")

        val bmp = currentBitmap
        if (bmp != null) {
            // Photo Slideshow Mode from selected device folder
            Crossfade(
                targetState = bmp,
                animationSpec = tween(durationMillis = 900),
                label = "screensaver_photo"
            ) { frame ->
                Image(
                    bitmap = frame.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Density-independent bottom vignette for readable clock overlay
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
                    .padding(horizontal = if (compactScreen) 20.dp else 40.dp, vertical = if (compactScreen) 20.dp else 32.dp)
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
        } else {
            // Ultra-lightweight Pure Black OLED Clock Mode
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
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = wakeHint,
                    color = TextSecondary.copy(alpha = 0.65f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
