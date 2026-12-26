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
  onSecondary = TextPrimary,
  error = DangerRedBright,
  onError = TextPrimary
)

@Composable
fun TvLauncherTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = DarkColorScheme,
    typography = Typography,
    content = content
  )
}
