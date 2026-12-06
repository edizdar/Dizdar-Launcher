package com.example.tvlauncher.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val htmlUrl: String,
    val isUpdateAvailable: Boolean
)

data class GitHubApkApp(
    val repoName: String,
    val displayName: String,
    val description: String,
    val versionTag: String,
    val apkName: String,
    val apkUrl: String,
    val sizeBytes: Long
)

object UpdateChecker {

    const val GITHUB_REPO = "edizdar/Dizdar-Launcher"
    const val MEDIA_VIEWER_REPO = "edizdar/MediaViewer"
    const val MEDIA_VIEWER_PACKAGE = "com.eroldizdar.mediaviewer"
    const val DIZDAR_STORE_VIRTUAL_PACKAGE = "com.example.tvlauncher.internal.store"

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun fetchLatestReleaseApk(githubRepo: String, isEnglish: Boolean): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val apiUrl = "https://api.github.com/repos/$githubRepo/releases/latest"
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DizdarLauncher")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                val msg = if (isEnglish) "Server error (HTTP ${conn.responseCode})" else "Sunucu hatası (HTTP ${conn.responseCode})"
                return@withContext Result.failure(IllegalStateException(msg))
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "latest")
            val assets = json.optJSONArray("assets")
            var fallbackApk: String? = null
            var preferredApk: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        if (fallbackApk == null) fallbackApk = url
                        if (!name.contains("debug", ignoreCase = true)) {
                            preferredApk = url
                        }
                    }
                }
            }
            val finalUrl = preferredApk ?: fallbackApk
            if (finalUrl.isNullOrBlank()) {
                val msg = if (isEnglish) "No APK asset found in latest release." else "Son sürümde indirilebilir APK bulunamadı."
                return@withContext Result.failure(IllegalStateException(msg))
            }
            Result.success(tag to finalUrl)
        } catch (e: Exception) {
            val msg = if (isEnglish) "Offline or GitHub unreachable." else "İnternet yok veya GitHub'a erişilemiyor."
            Result.failure(IllegalStateException(msg, e))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchDeveloperApkApps(
        username: String = "edizdar",
        isEnglish: Boolean = false
    ): Result<List<GitHubApkApp>> = withContext(Dispatchers.IO) {
        var listConn: HttpURLConnection? = null
        try {
            val reposUrl = "https://api.github.com/users/$username/repos?per_page=100&sort=updated"
            listConn = (URL(reposUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DizdarLauncher")
            }
            if (listConn.responseCode != HttpURLConnection.HTTP_OK) {
                val msg = if (isEnglish) "GitHub error (HTTP ${listConn.responseCode})" else "GitHub hatası (HTTP ${listConn.responseCode})"
                return@withContext Result.failure(IllegalStateException(msg))
            }
            val body = listConn.inputStream.bufferedReader().use { it.readText() }
            val reposArray = JSONArray(body)
            val candidates = mutableListOf<Triple<String, String, String>>()
            for (i in 0 until reposArray.length()) {
                val obj = reposArray.getJSONObject(i)
                if (obj.optBoolean("fork", false) || obj.optBoolean("archived", false)) continue
                val repoName = obj.optString("name", "")
                if (repoName.isBlank()) continue
                val desc = obj.optString("description", "").let { if (it == "null") "" else it }
                val pretty = repoName.replace("-", " ").replace("_", " ")
                candidates.add(Triple(repoName, pretty, desc))
            }

            val found = coroutineScope {
                candidates.map { (repoName, pretty, desc) ->
                    async(Dispatchers.IO) {
                        var relConn: HttpURLConnection? = null
                        try {
                            val relUrl = "https://api.github.com/repos/$username/$repoName/releases/latest"
                            relConn = (URL(relUrl).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 6000
                                readTimeout = 6000
                                requestMethod = "GET"
                                setRequestProperty("Accept", "application/vnd.github+json")
                                setRequestProperty("User-Agent", "DizdarLauncher")
                            }
                            if (relConn.responseCode != HttpURLConnection.HTTP_OK) return@async null
                            val relBody = relConn.inputStream.bufferedReader().use { it.readText() }
                            val relJson = JSONObject(relBody)
                            val tag = relJson.optString("tag_name", "latest")
                            val assets = relJson.optJSONArray("assets") ?: return@async null

                            var fallback: Triple<String, String, Long>? = null
                            var preferred: Triple<String, String, Long>? = null
                            for (j in 0 until assets.length()) {
                                val asset = assets.getJSONObject(j)
                                val name = asset.optString("name", "")
                                val url = asset.optString("browser_download_url", "")
                                val size = asset.optLong("size", 0L)
                                if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                                    if (fallback == null) fallback = Triple(name, url, size)
                                    if (!name.contains("debug", ignoreCase = true)) {
                                        preferred = Triple(name, url, size)
                                    }
                                }
                            }
                            val chosen = preferred ?: fallback ?: return@async null
                            GitHubApkApp(
                                repoName = repoName,
                                displayName = pretty,
                                description = desc,
                                versionTag = tag,
                                apkName = chosen.first,
                                apkUrl = chosen.second,
                                sizeBytes = chosen.third
                            )
                        } catch (_: Exception) {
                            null
                        } finally {
                            relConn?.disconnect()
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            Result.success(found)
        } catch (e: Exception) {
            val msg = if (isEnglish) "Offline or GitHub unreachable." else "İnternet yok veya GitHub'a erişilemiyor."
            Result.failure(IllegalStateException(msg, e))
        } finally {
            listConn?.disconnect()
        }
    }

    fun getCurrentVersionName(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "2.4.1"
        } catch (e: Exception) {
            "2.4.1"
        }
    }

    suspend fun checkLatestRelease(context: Context, isEnglish: Boolean): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val apiUrl = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DizdarLauncher")
            }

            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                val msg = if (isEnglish) "Unable to reach update server (HTTP $code)." else "Güncelleme sunucusuna ulaşılamadı (HTTP $code)."
                return@withContext Result.failure(IllegalStateException(msg))
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val rawTag = json.optString("tag_name", "")
            val rawName = json.optString("name", "")
            val extractedVersion = extractSemver(rawTag).ifBlank { extractSemver(rawName) }
            val notes = json.optString("body", "").take(300)
            val htmlUrl = json.optString("html_url", "https://github.com/$GITHUB_REPO/releases")

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }

            val currentVersion = getCurrentVersionName(context)
            val remoteVersion = extractedVersion.ifBlank { currentVersion }
            val isNewer = compareVersions(remoteVersion, currentVersion) > 0

            Result.success(
                ReleaseInfo(
                    versionName = remoteVersion,
                    releaseNotes = notes,
                    apkDownloadUrl = apkUrl?.ifBlank { null },
                    htmlUrl = htmlUrl,
                    isUpdateAvailable = isNewer
                )
            )
        } catch (e: Exception) {
            val msg = if (isEnglish) "Offline or update server unreachable." else "İnternet yok veya güncelleme sunucusuna erişilemiyor."
            Result.failure(IllegalStateException(msg, e))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        fileName: String = "DizdarLauncher-update.apk"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val safeFile = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "DizdarApp-update.apk" }
            val outFile = File(context.cacheDir, safeFile)
            conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DizdarLauncher")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
            }
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(installIntent)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    internal fun extractSemver(raw: String): String {
        val match = Regex("""(\d+\.\d+(?:\.\d+)?)""").find(raw)
        return match?.groupValues?.getOrNull(1) ?: ""
    }

    internal fun compareVersions(remote: String, local: String): Int {
        val rParts = remote.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}
