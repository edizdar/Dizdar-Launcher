package com.example.tvlauncher.ui.main.components

import androidx.compose.runtime.Composable
import com.example.tvlauncher.screensaver.ScreensaverSlideshowView

@Composable
fun OledScreensaverOverlay(
    currentTime: String,
    currentDate: String,
    folderRef: String?,
    isEnglish: Boolean = false,
    onDismiss: () -> Unit
) {
    // Delegates to shared single-source ScreensaverSlideshowView so launcher idle mode
    // and system DreamService always match strictly.
    ScreensaverSlideshowView(
        currentTime = currentTime,
        currentDate = currentDate,
        isEnglish = isEnglish,
        onDismiss = onDismiss
    )
}
