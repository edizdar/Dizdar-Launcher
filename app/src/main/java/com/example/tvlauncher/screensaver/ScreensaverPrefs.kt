package com.example.tvlauncher.screensaver

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class ScreensaverSource(val id: String) {
    LOCAL("local"),
    GOOGLE_PHOTOS("google_photos"),
    OLED_CLOCK("oled_clock");

    companion object {
        fun fromId(id: String?): ScreensaverSource =
            entries.firstOrNull { it.id == id } ?: LOCAL
    }
}

object ScreensaverPrefs {
    private const val PREFS_NAME = "dizdar_screensaver_prefs"
    private const val KEY_REMOVED = "screensaver_removed"
    private const val KEY_SOURCE = "screensaver_source"
    private const val KEY_LOCAL_FOLDER = "screensaver_local_folder"
    private const val KEY_GOOGLE_ALBUM_URL = "screensaver_google_album_url"
    private const val KEY_GOOGLE_LAST_SYNC_MS = "screensaver_google_last_sync_ms"
    private const val KEY_GOOGLE_LAST_SYNC_COUNT = "screensaver_google_last_sync_count"
    private const val KEY_GOOGLE_LAST_ERROR = "screensaver_google_last_error"
    private const val KEY_SLIDE_INTERVAL_SEC = "screensaver_slide_interval_sec"
    private const val KEY_SCALE_MODE = "screensaver_scale_mode"
    private const val KEY_SHUFFLE = "screensaver_shuffle"
    private const val KEY_SHOW_CLOCK = "screensaver_show_clock"

    const val VIRTUAL_PACKAGE = "com.example.tvlauncher.internal.screensaver"
    val VALID_INTERVALS_SEC = listOf(10, 15, 30, 60)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isRemoved(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REMOVED, false)

    fun remove(context: Context) {
        prefs(context).edit().putBoolean(KEY_REMOVED, true).commit()
        try {
            val comp = ComponentName(context, DizdarScreensaverActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                comp,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }

    fun restore(context: Context) {
        prefs(context).edit().putBoolean(KEY_REMOVED, false).commit()
        try {
            val comp = ComponentName(context, DizdarScreensaverActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                comp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }

    fun getSource(context: Context): ScreensaverSource =
        ScreensaverSource.fromId(prefs(context).getString(KEY_SOURCE, ScreensaverSource.LOCAL.id))

    fun setSource(context: Context, source: ScreensaverSource) {
        prefs(context).edit().putString(KEY_SOURCE, source.id).apply()
    }

    fun getLocalFolderPath(context: Context): String? =
        prefs(context).getString(KEY_LOCAL_FOLDER, null)?.takeIf { it.isNotBlank() }

    fun setLocalFolderPath(context: Context, path: String?) {
        prefs(context).edit().apply {
            if (path.isNullOrBlank()) remove(KEY_LOCAL_FOLDER) else putString(KEY_LOCAL_FOLDER, path.trim())
        }.apply()
    }

    fun getGoogleAlbumUrl(context: Context): String =
        prefs(context).getString(KEY_GOOGLE_ALBUM_URL, "") ?: ""

    fun setGoogleAlbumUrl(context: Context, url: String) {
        prefs(context).edit().putString(KEY_GOOGLE_ALBUM_URL, url.trim()).apply()
    }

    fun getGoogleLastSyncMs(context: Context): Long =
        prefs(context).getLong(KEY_GOOGLE_LAST_SYNC_MS, 0L)

    fun getGoogleLastSyncCount(context: Context): Int =
        prefs(context).getInt(KEY_GOOGLE_LAST_SYNC_COUNT, 0)

    fun getGoogleLastError(context: Context): String =
        prefs(context).getString(KEY_GOOGLE_LAST_ERROR, "") ?: ""

    fun saveGoogleSyncStatus(context: Context, count: Int, error: String) {
        prefs(context).edit()
            .putLong(KEY_GOOGLE_LAST_SYNC_MS, System.currentTimeMillis())
            .putInt(KEY_GOOGLE_LAST_SYNC_COUNT, count)
            .putString(KEY_GOOGLE_LAST_ERROR, error)
            .apply()
    }

    fun getSlideIntervalSec(context: Context): Int {
        val raw = prefs(context).getInt(KEY_SLIDE_INTERVAL_SEC, 15)
        return if (raw in VALID_INTERVALS_SEC) raw else 15
    }

    fun setSlideIntervalSec(context: Context, sec: Int) {
        val safe = if (sec in VALID_INTERVALS_SEC) sec else 15
        prefs(context).edit().putInt(KEY_SLIDE_INTERVAL_SEC, safe).apply()
    }

    fun getScaleMode(context: Context): String =
        if (prefs(context).getString(KEY_SCALE_MODE, "crop") == "fit") "fit" else "crop"

    fun setScaleMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_SCALE_MODE, if (mode == "fit") "fit" else "crop").apply()
    }

    fun isShuffleEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHUFFLE, false)

    fun setShuffleEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHUFFLE, enabled).apply()
    }

    fun isShowClockOverlay(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_CLOCK, true)

    fun setShowClockOverlay(context: Context, show: Boolean) {
        prefs(context).edit().putBoolean(KEY_SHOW_CLOCK, show).apply()
    }
}
