package com.example.tvlauncher.browser

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BookmarkItem(
    val title: String,
    val url: String
)

data class IptvPlaylistItem(
    val name: String,
    val url: String
)

object BrowserPrefs {
    // Separate state prefs (owned by main process) from user data prefs (owned by :browser process)
    // to prevent cross-process SharedPreferences cache races.
    private const val STATE_PREFS_NAME = "dizdar_browser_state_prefs"
    private const val DATA_PREFS_NAME = "dizdar_browser_prefs"
    private const val KEY_REMOVED = "browser_removed"
    private const val KEY_BOOKMARKS = "bookmarks_json"
    private const val KEY_IPTV_LISTS = "iptv_lists_json"
    private const val KEY_LANG_EN = "browser_lang_en"
    private const val WIPE_SENTINEL_NAME = ".browser_wipe_pending"
    const val VIRTUAL_PACKAGE = "com.example.tvlauncher.internal.browser"

    private fun statePrefs(context: Context) =
        context.getSharedPreferences(STATE_PREFS_NAME, Context.MODE_PRIVATE)

    private fun dataPrefs(context: Context) =
        context.getSharedPreferences(DATA_PREFS_NAME, Context.MODE_PRIVATE)

    fun isBrowserRemoved(context: Context): Boolean {
        val state = statePrefs(context)
        if (state.contains(KEY_REMOVED)) {
            return state.getBoolean(KEY_REMOVED, false)
        }
        // Fallback migration from legacy single prefs file
        return dataPrefs(context).getBoolean(KEY_REMOVED, false)
    }

    /**
     * Safe to call from the main launcher process: NEVER touches CookieManager or WebStorage
     * (which would acquire the default WebView data-dir lock in the main process and crash
     * the `:browser` process on Android 9+). Instead deletes `:browser`'s disk directories
     * directly and drops a wipe sentinel for `:browser` if it is ever restored.
     */
    fun removeBrowser(context: Context) {
        statePrefs(context).edit()
            .putBoolean(KEY_REMOVED, true)
            .commit()

        dataPrefs(context).edit()
            .clear()
            .commit()

        // Mark pending in-process wipe for :browser on next launch
        try {
            File(context.filesDir, WIPE_SENTINEL_NAME).writeText("1")
        } catch (_: Exception) {}

        // Delete :browser WebView data directory & downloads cache on disk without initializing WebView in main process
        try {
            val dataDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context.dataDir
            } else {
                context.filesDir.parentFile
            }
            if (dataDir != null) {
                File(dataDir, "app_webview_browser").deleteRecursively()
                File(dataDir, "app_webview").deleteRecursively()
            }
        } catch (_: Exception) {}

        try {
            File(context.cacheDir, "browser_downloads").deleteRecursively()
        } catch (_: Exception) {}

        // Disable TvBrowserActivity component at OS level
        try {
            val component = ComponentName(context, TvBrowserActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }

    fun restoreBrowser(context: Context) {
        statePrefs(context).edit()
            .putBoolean(KEY_REMOVED, false)
            .commit()
        try {
            val component = ComponentName(context, TvBrowserActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }

    /**
     * Called inside `:browser` process before/on first WebView init to honor a prior main-process wipe.
     */
    fun consumePendingWipe(context: Context): Boolean {
        return try {
            val sentinel = File(context.filesDir, WIPE_SENTINEL_NAME)
            if (sentinel.exists()) {
                sentinel.delete()
                dataPrefs(context).edit().clear().commit()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun getSavedEnglishPref(context: Context): Boolean? {
        val p = dataPrefs(context)
        return if (p.contains(KEY_LANG_EN)) p.getBoolean(KEY_LANG_EN, false) else null
    }

    fun saveEnglishPref(context: Context, isEnglish: Boolean) {
        dataPrefs(context).edit().putBoolean(KEY_LANG_EN, isEnglish).apply()
    }

    fun getBookmarks(context: Context): List<BookmarkItem> {
        val raw = dataPrefs(context).getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<BookmarkItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(BookmarkItem(obj.optString("title", "Site"), obj.optString("url", "")))
            }
            list.filter { it.url.isNotBlank() }.distinctBy { it.url.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBookmarks(context: Context, items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.distinctBy { it.url.lowercase() }.forEach { item ->
            arr.put(JSONObject().apply {
                put("title", item.title)
                put("url", item.url)
            })
        }
        dataPrefs(context).edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    fun getIptvPlaylists(context: Context): List<IptvPlaylistItem> {
        val raw = dataPrefs(context).getString(KEY_IPTV_LISTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<IptvPlaylistItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(IptvPlaylistItem(obj.optString("name", "IPTV"), obj.optString("url", "")))
            }
            list.filter { it.url.isNotBlank() }.distinctBy { it.url.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveIptvPlaylists(context: Context, items: List<IptvPlaylistItem>) {
        val arr = JSONArray()
        items.distinctBy { it.url.lowercase() }.forEach { item ->
            arr.put(JSONObject().apply {
                put("name", item.name)
                put("url", item.url)
            })
        }
        dataPrefs(context).edit().putString(KEY_IPTV_LISTS, arr.toString()).apply()
    }
}
