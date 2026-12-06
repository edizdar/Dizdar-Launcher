package com.example.tvlauncher.ui.main.components

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }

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

    // Shift clock position periodically to prevent OLED burn-in
    val offsets = remember {
        listOf(
            0.dp to 0.dp,
            (-140).dp to (-70).dp,
            140.dp to (-60).dp,
            (-120).dp to 80.dp,
            130.dp to 70.dp
        )
    }
    var stepIndex by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        try { focusRequester.requestFocus() } catch (_: Exception) {}
        while (true) {
            delay(45_000L)
            stepIndex = (stepIndex + 1) % offsets.size
        }
    }

    val targetOffset = offsets[stepIndex]
    val offsetX by animateDpAsState(targetOffset.first, animationSpec = tween(1500), label = "oled_x")
    val offsetY by animateDpAsState(targetOffset.second, animationSpec = tween(1500), label = "oled_y")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .onKeyEvent {
                onDismiss()
                true
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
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

            // Subtle bottom vignette for readable clock overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                            startY = 300f
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 40.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = currentTime,
                    color = TextPrimary,
                    fontSize = 64.sp,
                    fontWeight = FontWeight.Light
                )
                Text(
                    text = currentDate,
                    color = TextPrimary.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        } else {
            // Ultra-lightweight Pure Black OLED Clock Mode
            Column(
                modifier = Modifier.offset(x = offsetX, y = offsetY),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = currentTime,
                    color = TextPrimary.copy(alpha = 0.88f),
                    fontSize = 84.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = currentDate,
                    color = TextSecondary.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Uyanmak için herhangi bir tuşa basın",
                    color = TextSecondary.copy(alpha = 0.35f),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
