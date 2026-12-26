package com.example.tvlauncher.theme

import androidx.compose.ui.graphics.Color

val BgStart = Color(0xFF090A0F)        // Deep dark space blue
val BgEnd = Color(0xFF131722)          // Slate dark navy
val CardBg = Color(0xFF1F2332)         // Dark card background
val CardBgFocused = Color(0xFF2A3045)  // Lighter focused card background
val AccentCyan = Color(0xFF00E5FF)     // Neon cyan accent color for focus
val AccentBlue = Color(0xFF2979FF)     // Royal blue
val TextPrimary = Color(0xFFF1F3F5)    // High readability text
val TextSecondary = Color(0xFFB0BAC9)  // Improved 10-foot contrast secondary text
val SurfaceGlass = Color(0x3D1F2332)   // Translucent glass control surface
val FocusRingWhite = Color(0xFFFFFFFF) // High-contrast focus border for TV D-pad
val DangerRed = Color(0xFFC62828)      // Destructive action surface
val DangerRedBright = Color(0xFFFF5252)// Destructive highlight / border
val SuccessGreen = Color(0xFF10B981)   // Positive status indicator
val WarningAmber = Color(0xFFFFB74D)   // Warning / attention indicator

@Deprecated("Use SurfaceGlass instead", ReplaceWith("SurfaceGlass"))
val SearchBarBg = SurfaceGlass
