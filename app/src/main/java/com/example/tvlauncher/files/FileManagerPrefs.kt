package com.example.tvlauncher.files

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

object FileManagerPrefs {
    private const val PREFS_NAME = "dizdar_files_prefs"
    private const val KEY_REMOVED = "files_removed"
    private const val KEY_LANG_EN = "files_lang_en"
    const val VIRTUAL_PACKAGE = "com.example.tvlauncher.internal.files"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isRemoved(context: Context): Boolean = prefs(context).getBoolean(KEY_REMOVED, false)

    fun remove(context: Context) {
        prefs(context).edit().clear().putBoolean(KEY_REMOVED, true).commit()
        try {
            val comp = ComponentName(context, TvFileManagerActivity::class.java)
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
            val comp = ComponentName(context, TvFileManagerActivity::class.java)
            context.packageManager.setComponentEnabledSetting(
                comp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        } catch (_: Exception) {}
    }

    fun getSavedEnglishPref(context: Context): Boolean? {
        val p = prefs(context)
        return if (p.contains(KEY_LANG_EN)) p.getBoolean(KEY_LANG_EN, false) else null
    }

    fun saveEnglishPref(context: Context, isEnglish: Boolean) {
        prefs(context).edit().putBoolean(KEY_LANG_EN, isEnglish).apply()
    }
}
