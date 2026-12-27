package com.example.tvlauncher.screensaver

import android.content.Context
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class GoogleAlbumSyncResult(
    val success: Boolean,
    val downloadedCount: Int,
    val totalFound: Int,
    val errorMessage: String = ""
)

object GooglePhotosAlbumSync {
    private const val TAG = "DizdarScreensaver"
    private const val CACHE_DIR_NAME = "screensaver_gphotos"
    private const val MAX_PHOTOS = 100
    private const val MAX_CACHE_BYTES = 60L * 1024L * 1024L
    private const val SYNC_INTERVAL_MS = 6L * 3600L * 1000L
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val pwPhotoRegex = Regex("""https://lh3\.googleusercontent\.com/pw/[A-Za-z0-9_\-]+""")
    private val genericPhotoRegex = Regex("""https://lh3\.googleusercontent\.com/[A-Za-z0-9_\-]{30,}""")

    fun isValidGooglePhotosUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return false
        return try {
            val uri = URI(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            if (scheme != "https") return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            val path = uri.path ?: ""
            when (host) {
                "photos.app.goo.gl" -> path.length > 1
                "photos.google.com" -> path.startsWith("/share/") && path.length > "/share/".length
                else -> false
            }
        } catch (_: Exception) {
            false
        }
    }

    internal fun extractPhotoBaseUrlsFromHtml(html: String): List<String> {
        val normalized = html
            .replace("\\u003d", "=")
            .replace("\\u0026", "&")
            .replace("\\/", "/")

        val seen = LinkedHashSet<String>()
        pwPhotoRegex.findAll(normalized).forEach { match ->
            val base = match.value
            if (!isIgnoredAssetUrl(base)) {
                seen.add("$base=w1920-h1080-no")
            }
        }

        if (seen.isEmpty()) {
            genericPhotoRegex.findAll(normalized).forEach { match ->
                val base = match.value
                if (!isIgnoredAssetUrl(base)) {
                    seen.add("$base=w1920-h1080-no")
                }
            }
        }

        return seen.take(MAX_PHOTOS)
    }

    private fun isIgnoredAssetUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        return lower.contains("/a/") ||
            lower.contains("=s32") ||
            lower.contains("=s64") ||
            lower.contains("=s48") ||
            lower.contains("default-user")
    }

    fun cacheDir(context: Context): File {
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listCachedImages(context: Context): List<String> {
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && it.length() > 1024L && it.name.endsWith(".jpg", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map { it.absolutePath }
            ?: emptyList()
    }

    fun clearCache(context: Context) {
        val dir = File(context.cacheDir, CACHE_DIR_NAME)
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    fun isSyncDue(context: Context): Boolean {
        if (ScreensaverPrefs.getSource(context) != ScreensaverSource.GOOGLE_PHOTOS) return false
        if (ScreensaverPrefs.getGoogleAlbumUrl(context).isBlank()) return false
        val last = ScreensaverPrefs.getGoogleLastSyncMs(context)
        return last <= 0L || (System.currentTimeMillis() - last) > SYNC_INTERVAL_MS
    }

    fun syncAlbum(context: Context, rawUrl: String): GoogleAlbumSyncResult {
        val cleanUrl = rawUrl.trim()
        if (!isValidGooglePhotosUrl(cleanUrl)) {
            val err = "Geçersiz Google Fotoğraflar paylaşılan albüm linki"
            ScreensaverPrefs.saveGoogleSyncStatus(context, listCachedImages(context).size, err)
            return GoogleAlbumSyncResult(false, 0, 0, err)
        }

        return try {
            val html = fetchTextWithRedirects(cleanUrl)
            val urls = extractPhotoBaseUrlsFromHtml(html)
            if (urls.isEmpty()) {
                val err = "Albümde fotoğraf bulunamadı. Paylaşımın açık olduğundan emin olun."
                ScreensaverPrefs.saveGoogleSyncStatus(context, listCachedImages(context).size, err)
                return GoogleAlbumSyncResult(false, 0, 0, err)
            }

            val dir = cacheDir(context)
            val keepNames = HashSet<String>()
            var totalBytes = 0L
            var readyCount = 0

            urls.forEachIndexed { idx, imgUrl ->
                if (totalBytes >= MAX_CACHE_BYTES) return@forEachIndexed
                val hash8 = shortHash(imgUrl)
                val fileName = String.format(Locale.ROOT, "img_%03d_%s.jpg", idx, hash8)
                val target = File(dir, fileName)
                if (target.exists() && target.length() > 1024L) {
                    keepNames.add(fileName)
                    totalBytes += target.length()
                    readyCount++
                } else {
                    val bytes = downloadBytesWithRedirects(imgUrl)
                    if (bytes != null && bytes.size > 1024 && totalBytes + bytes.size <= MAX_CACHE_BYTES) {
                        val tmp = File(dir, "$fileName.tmp")
                        tmp.writeBytes(bytes)
                        if (tmp.renameTo(target)) {
                            keepNames.add(fileName)
                            totalBytes += target.length()
                            readyCount++
                        } else {
                            runCatching { tmp.delete() }
                        }
                    }
                }
            }

            // Delete stale files from previous album state
            dir.listFiles()?.forEach { file ->
                if (file.isFile && !keepNames.contains(file.name)) {
                    runCatching { file.delete() }
                }
            }

            if (readyCount == 0) {
                val err = "Albüm görselleri indirilemedi."
                ScreensaverPrefs.saveGoogleSyncStatus(context, 0, err)
                GoogleAlbumSyncResult(false, 0, urls.size, err)
            } else {
                ScreensaverPrefs.saveGoogleSyncStatus(context, readyCount, "")
                GoogleAlbumSyncResult(true, readyCount, urls.size, "")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Google Photos album sync failed", e)
            val err = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Bağlantı hatası"
            ScreensaverPrefs.saveGoogleSyncStatus(context, listCachedImages(context).size, err)
            GoogleAlbumSyncResult(false, 0, 0, err)
        }
    }

    private fun fetchTextWithRedirects(startUrl: String): String {
        val bytes = downloadBytesWithRedirects(startUrl)
            ?: throw IllegalStateException("Albüm sayfasına ulaşılamadı")
        return bytes.toString(Charsets.UTF_8)
    }

    private fun downloadBytesWithRedirects(startUrl: String): ByteArray? {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: return null
                    currentUrl = URL(URL(currentUrl), location).toString()
                } else if (code in 200..299) {
                    conn.inputStream.use { input ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            out.write(buf, 0, read)
                        }
                        return out.toByteArray()
                    }
                } else {
                    Log.w(TAG, "HTTP $code for $currentUrl")
                    return null
                }
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun shortHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(4).joinToString("") { String.format(Locale.ROOT, "%02x", it) }
    }
}
