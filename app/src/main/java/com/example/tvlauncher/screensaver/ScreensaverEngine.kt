package com.example.tvlauncher.screensaver

import android.content.Context
import android.os.Environment
import com.example.tvlauncher.data.ScreensaverMediaLoader
import java.io.File

object ScreensaverEngine {
    const val DEFAULT_LOCAL_FOLDER_NAME = "DizdarEkranKoruyucu"

    fun ensureDefaultLocalFolder(context: Context): File {
        val publicPictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        if (publicPictures != null) {
            val preferred = File(publicPictures, DEFAULT_LOCAL_FOLDER_NAME)
            try {
                if (!preferred.exists()) preferred.mkdirs()
                if (preferred.exists() && preferred.isDirectory && preferred.canRead()) {
                    return preferred
                }
            } catch (_: Exception) {
                // Fall back to app-specific Pictures directory below
            }
        }

        val fallbackRoot = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val fallback = File(fallbackRoot, DEFAULT_LOCAL_FOLDER_NAME)
        if (!fallback.exists()) {
            runCatching { fallback.mkdirs() }
        }
        return fallback
    }

    fun resolveLocalFolder(context: Context): String {
        val custom = ScreensaverPrefs.getLocalFolderPath(context)
        if (!custom.isNullOrBlank()) return custom
        return ensureDefaultLocalFolder(context).absolutePath
    }

    /**
     * Pure selector enforcing strict single-source isolation.
     * Never mixes sources and never falls back to the other image source.
     */
    internal fun selectImagesForSource(
        source: ScreensaverSource,
        localImagesProvider: () -> List<String>,
        googleImagesProvider: () -> List<String>
    ): List<String> = when (source) {
        ScreensaverSource.OLED_CLOCK -> emptyList()
        ScreensaverSource.LOCAL -> localImagesProvider()
        ScreensaverSource.GOOGLE_PHOTOS -> googleImagesProvider()
    }

    fun loadActiveImages(context: Context): List<String> {
        val source = ScreensaverPrefs.getSource(context)
        val raw = selectImagesForSource(
            source = source,
            localImagesProvider = {
                val folder = resolveLocalFolder(context)
                ScreensaverMediaLoader.listImageUris(context, folder)
            },
            googleImagesProvider = {
                GooglePhotosAlbumSync.listCachedImages(context)
            }
        )
        return if (ScreensaverPrefs.isShuffleEnabled(context) && raw.size > 1) {
            raw.shuffled()
        } else {
            raw
        }
    }
}
