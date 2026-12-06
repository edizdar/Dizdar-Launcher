package com.example.tvlauncher.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
  primary = AccentCyan,
  secondary = AccentBlue,
  background = BgStart,
  surface = CardBg,
  onBackground = TextPrimary,
  onSurface = TextPrimary,
  onPrimary = BgStart,
  onSecondary = TextPrimary
)

@Composable
fun TvLauncherTheme(
  darkTheme: Boolean = true,
  dynamicColor: Boolean = false,
  content: @Composable () -> Unit,
) {
  // Always use the customized DarkColorScheme for the Android TV Launcher
  MaterialTheme(
    colorScheme = DarkColorScheme,
    typography = Typography,
    content = content
  )
}
