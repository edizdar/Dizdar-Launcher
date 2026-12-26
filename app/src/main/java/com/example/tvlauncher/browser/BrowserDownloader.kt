package com.example.tvlauncher.browser

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext
import androidx.core.content.FileProvider

class InstallPermissionRequiredException(message: String) : IllegalStateException(message)

object BrowserDownloader {

    private const val MAX_DOWNLOAD_BYTES = 1024L * 1024L * 1024L // 1 GB cap
    private const val MAX_REDIRECTS = 5
    private const val MAX_CACHED_FILES = 5

    fun sanitizeFileName(suggestedName: String, defaultName: String = "download.apk"): String {
        val base = suggestedName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trimStart('.')
        return if (base.isBlank() || base == "." || base == "..") defaultName else base
    }

    private fun pruneOldDownloads(dir: File) {
        try {
            val files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
            files.filter { it.name.endsWith(".tmp") && System.currentTimeMillis() - it.lastModified() > 30 * 60 * 1000L }
                .forEach { it.delete() }
            val completed = files.filter { !it.name.endsWith(".tmp") }
            if (completed.size >= MAX_CACHED_FILES) {
                completed.drop(MAX_CACHED_FILES - 1).forEach { it.delete() }
            }
        } catch (_: Exception) {}
    }

    private fun hasZipMagic(file: File): Boolean {
        return try {
            if (!file.exists() || file.length() < 4) return false
            val magic = ByteArray(2)
            FileInputStream(file).use { it.read(magic) }
            magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte() // 'P', 'K'
        } catch (_: Exception) {
            false
        }
    }

    suspend fun downloadFile(
        context: Context,
        urlStr: String,
        suggestedName: String,
        referer: String? = null,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!StreamSniffer.isSafeHttpUrl(urlStr)) {
            return@withContext Result.failure(IllegalArgumentException("Unsupported download URL scheme"))
        }

        val dir = File(context.cacheDir, "browser_downloads").apply { mkdirs() }
        pruneOldDownloads(dir)

        val safeName = sanitizeFileName(suggestedName)
        val tmpFile = File(dir, "${safeName}.${UUID.randomUUID().toString().take(8)}.tmp")
        var conn: HttpURLConnection? = null

        try {
            val initialUri = URI(urlStr.trim())
            val initialOriginHost = initialUri.host?.lowercase(Locale.US)
            var currentUrl = urlStr.trim()
            var redirects = 0

            while (true) {
                coroutineContext.ensureActive()
                val uri = URI(currentUrl)
                if (StreamSniffer.isLoopbackOrMetadataHost(uri.host)) {
                    return@withContext Result.failure(SecurityException("Blocked local host"))
                }
                conn?.disconnect()
                conn = (URL(currentUrl).openConnection() as? HttpURLConnection)
                    ?: return@withContext Result.failure(IllegalArgumentException("Not an HTTP URL"))
                conn.apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) DizdarBrowser/2.5")
                    val currentHost = uri.host?.lowercase(Locale.US)
                    if (!referer.isNullOrBlank() && currentHost == initialOriginHost) {
                        setRequestProperty("Referer", referer)
                    }
                    // Send cookies ONLY for the exact same-origin URL
                    if (currentHost == initialOriginHost) {
                        val cookie = runCatching { CookieManager.getInstance().getCookie(currentUrl) }.getOrNull()
                        if (!cookie.isNullOrBlank()) {
                            setRequestProperty("Cookie", cookie)
                        }
                    }
                }

                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: return@withContext Result.failure(IllegalStateException("HTTP $code"))
                    if (redirects++ >= MAX_REDIRECTS) {
                        return@withContext Result.failure(IllegalStateException("Too many redirects"))
                    }
                    val nextUri = uri.resolve(location)
                    val curScheme = uri.scheme?.lowercase(Locale.US)
                    val nextScheme = nextUri.scheme?.lowercase(Locale.US)
                    // Reject cross-scheme redirects (both HTTP->HTTPS and HTTPS->HTTP unless identical scheme)
                    if (nextScheme != curScheme || (nextScheme != "http" && nextScheme != "https")) {
                        return@withContext Result.failure(SecurityException("Cross-scheme redirect blocked ($curScheme -> $nextScheme)"))
                    }
                    currentUrl = nextUri.toString()
                    continue
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("HTTP $code"))
                }
                break
            }

            val totalBytes = conn!!.contentLengthLong
            val maxAllowed = minOf(MAX_DOWNLOAD_BYTES, (dir.usableSpace - 64L * 1024L * 1024L).coerceAtLeast(32L * 1024L * 1024L))
            if (totalBytes > maxAllowed) {
                return@withContext Result.failure(IllegalStateException("File exceeds storage/size limit"))
            }

            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    var lastReported = -1
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        downloaded += read
                        if (downloaded > maxAllowed) {
                            throw IllegalStateException("Download exceeded size limit")
                        }
                        output.write(buffer, 0, read)
                        if (totalBytes > 0) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (safeName.endsWith(".apk", ignoreCase = true) && !hasZipMagic(tmpFile)) {
                tmpFile.delete()
                return@withContext Result.failure(IllegalStateException("Downloaded file is not a valid APK archive"))
            }

            val targetFile = resolveUniqueFile(dir, safeName)
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }

            withContext(Dispatchers.Main) { onProgress(100) }
            Result.success(targetFile)
        } catch (ce: CancellationException) {
            tmpFile.delete()
            throw ce
        } catch (e: Exception) {
            tmpFile.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun resolveUniqueFile(dir: File, name: String): File {
        val baseFile = File(dir, name)
        if (!baseFile.exists()) return baseFile
        val stem = baseFile.nameWithoutExtension
        val ext = baseFile.extension
        for (i in 1..99) {
            val cand = File(dir, if (ext.isNotBlank()) "${stem}_$i.$ext" else "${stem}_$i")
            if (!cand.exists()) return cand
        }
        return File(dir, "${System.currentTimeMillis()}_$name")
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                }
            }
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> {
        return try {
            if (!canInstallPackages(context)) {
                openInstallPermissionSettings(context)
                return Result.failure(InstallPermissionRequiredException("Unknown app install permission required"))
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
