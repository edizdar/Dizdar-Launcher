package com.example.tvlauncher.data

import android.graphics.drawable.Drawable

data class AppInfo(
    val label: String,
    val packageName: String,
    val activityName: String,
    val icon: Drawable,
    val banner: Drawable? = null,
    val cardBackgroundColor: Int = 0xFF1F2633.toInt()
)

data class AppFolder(
    val id: String,
    val name: String,
    val packageNames: List<String> = emptyList()
)
