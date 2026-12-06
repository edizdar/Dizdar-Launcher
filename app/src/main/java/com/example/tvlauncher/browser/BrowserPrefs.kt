package com.example.tvlauncher.browser

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.webkit.CookieManager
import android.webkit.WebStorage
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
    private const val PREFS_NAME = "dizdar_browser_prefs"
    private const val KEY_REMOVED = "browser_removed"
    private const val KEY_BOOKMARKS = "bookmarks_json"
    private const val KEY_IPTV_LISTS = "iptv_lists_json"
    const val VIRTUAL_PACKAGE = "com.example.tvlauncher.internal.browser"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isBrowserRemoved(context: Context): Boolean {
        return prefs(context).getBoolean(KEY_REMOVED, false)
    }

    fun removeBrowser(context: Context) {
        prefs(context).edit()
            .clear()
            .putBoolean(KEY_REMOVED, true)
            .apply()

        // Clear WebView cache, cookies, and downloaded APKs
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            WebStorage.getInstance().deleteAllData()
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
        prefs(context).edit()
            .putBoolean(KEY_REMOVED, false)
            .apply()
        try {
            val component = ComponentName(context, TvBrowserActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }

    fun getBookmarks(context: Context): List<BookmarkItem> {
        val raw = prefs(context).getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<BookmarkItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(BookmarkItem(obj.optString("title", "Site"), obj.optString("url", "")))
            }
            list.filter { it.url.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveBookmarks(context: Context, items: List<BookmarkItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("title", item.title)
                put("url", item.url)
            })
        }
        prefs(context).edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    fun getIptvPlaylists(context: Context): List<IptvPlaylistItem> {
        val raw = prefs(context).getString(KEY_IPTV_LISTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = mutableListOf<IptvPlaylistItem>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(IptvPlaylistItem(obj.optString("name", "IPTV"), obj.optString("url", "")))
            }
            list.filter { it.url.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveIptvPlaylists(context: Context, items: List<IptvPlaylistItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("name", item.name)
                put("url", item.url)
            })
        }
        prefs(context).edit().putString(KEY_IPTV_LISTS, arr.toString()).apply()
    }
}
