package com.example.tvlauncher.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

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
    const val DSTORE_CATALOG_URL = "https://raw.githubusercontent.com/edizdar/D-Store/main/catalog.json"
    const val APK_UPDATES_DIR = "apk_updates"

    private const val STORE_CACHE_TTL_MS = 10 * 60_000L
    private const val MAX_REPOS_TO_INSPECT = 25

    private val isDownloadingApk = AtomicBoolean(false)
    private val githubRequestSemaphore = Semaphore(3)

    internal data class CatalogEntry(
        val app: GitHubApkApp,
        val releaseNotes: String,
        val htmlUrl: String
    )

    @Volatile
    private var cachedCatalogEntries: List<CatalogEntry>? = null
    @Volatile
    private var cachedCatalogTimestamp = 0L

    @Volatile
    private var cachedDeveloperApps: List<GitHubApkApp>? = null
    @Volatile
    private var cachedDeveloperAppsTimestamp = 0L

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun selectPreferredApkAsset(assets: JSONArray?): Triple<String, String, Long>? {
        if (assets == null) return null
        var fallback: Triple<String, String, Long>? = null
        var preferred: Triple<String, String, Long>? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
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
        return preferred ?: fallback
    }

    internal fun parseCatalogJson(rawBody: String): List<CatalogEntry> {
        val cleanBody = rawBody.removePrefix("\uFEFF").trim()
        if (cleanBody.isEmpty()) return emptyList()
        val root = JSONObject(cleanBody)
        val appsArray = root.optJSONArray("apps") ?: return emptyList()
        val entries = mutableListOf<CatalogEntry>()
        for (i in 0 until appsArray.length()) {
            val obj = appsArray.optJSONObject(i) ?: continue
            val repoName = obj.optString("repoName", "").trim()
            if (repoName.isBlank()) continue
            val displayName = obj.optString("displayName", "").ifBlank {
                repoName.replace("-", " ").replace("_", " ")
            }
            val desc = obj.optString("description", "").let { if (it == "null") "" else it }
            val versionTag = obj.optString("versionTag", "latest").ifBlank { "latest" }
            val releaseNotes = obj.optString("releaseNotes", "").let { if (it == "null") "" else it }
            val htmlUrl = obj.optString("htmlUrl", "").ifBlank {
                "https://github.com/edizdar/$repoName/releases"
            }
            val primaryApk = obj.optJSONObject("primaryApk")
            val apkName = primaryApk?.optString("name", "")?.trim().orEmpty()
            val apkUrl = primaryApk?.optString("url", "")?.trim().orEmpty()
            val sizeBytes = primaryApk?.optLong("size", 0L) ?: 0L
            if (apkUrl.isBlank()) continue
            entries.add(
                CatalogEntry(
                    app = GitHubApkApp(
                        repoName = repoName,
                        displayName = displayName,
                        description = desc,
                        versionTag = versionTag,
                        apkName = apkName.ifBlank { "$repoName.apk" },
                        apkUrl = apkUrl,
                        sizeBytes = sizeBytes
                    ),
                    releaseNotes = releaseNotes,
                    htmlUrl = htmlUrl
                )
            )
        }
        return entries
    }

    private fun fetchCatalogEntries(forceRefresh: Boolean = false): List<CatalogEntry>? {
        val now = System.currentTimeMillis()
        val cached = cachedCatalogEntries
        if (!forceRefresh && cached != null && (now - cachedCatalogTimestamp) < STORE_CACHE_TTL_MS) {
            return cached
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(DSTORE_CATALOG_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "DizdarLauncher")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val parsed = parseCatalogJson(body)
            if (parsed.isNotEmpty()) {
                cachedCatalogEntries = parsed
                cachedCatalogTimestamp = System.currentTimeMillis()
                parsed
            } else {
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchLatestReleaseApk(githubRepo: String, isEnglish: Boolean): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        val owner = githubRepo.substringBefore('/', "")
        val repoName = githubRepo.substringAfter('/', "")
        if (owner.equals("edizdar", ignoreCase = true) && repoName.isNotBlank()) {
            val catalogEntry = fetchCatalogEntries(forceRefresh = false)
                ?.firstOrNull { it.app.repoName.equals(repoName, ignoreCase = true) }
            if (catalogEntry != null && catalogEntry.app.apkUrl.isNotBlank()) {
                return@withContext Result.success(catalogEntry.app.versionTag to catalogEntry.app.apkUrl)
            }
        }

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
            val chosen = selectPreferredApkAsset(json.optJSONArray("assets"))
            if (chosen == null) {
                val msg = if (isEnglish) "No APK asset found in latest release." else "Son sürümde indirilebilir APK bulunamadı."
                return@withContext Result.failure(IllegalStateException(msg))
            }
            Result.success(tag to chosen.second)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = if (isEnglish) "Offline or GitHub unreachable." else "İnternet yok veya GitHub'a erişilemiyor."
            Result.failure(IllegalStateException(msg, e))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchDeveloperApkApps(
        username: String = "edizdar",
        isEnglish: Boolean = false,
        forceRefresh: Boolean = false
    ): Result<List<GitHubApkApp>> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = cachedDeveloperApps
        if (!forceRefresh && cached != null && (now - cachedDeveloperAppsTimestamp) < STORE_CACHE_TTL_MS) {
            return@withContext Result.success(cached)
        }

        // Primary path: single CDN request to D-Store catalog.json (no 60 req/hr GitHub API limit)
        if (username.equals("edizdar", ignoreCase = true)) {
            val catalogEntries = fetchCatalogEntries(forceRefresh = forceRefresh)
            if (!catalogEntries.isNullOrEmpty()) {
                val catalogApps = catalogEntries.map { it.app }
                cachedDeveloperApps = catalogApps
                cachedDeveloperAppsTimestamp = System.currentTimeMillis()
                return@withContext Result.success(catalogApps)
            }
        }

        var listConn: HttpURLConnection? = null
        try {
            val reposUrl = "https://api.github.com/users/$username/repos?per_page=$MAX_REPOS_TO_INSPECT&sort=updated"
            listConn = (URL(reposUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DizdarLauncher")
            }
            val listCode = listConn.responseCode
            if (listCode == 403 || listCode == 429) {
                val msg = if (isEnglish) "GitHub API rate limit reached. Try again later." else "GitHub API saatlik istek sınırına ulaşıldı. Daha sonra tekrar deneyin."
                return@withContext Result.failure(IllegalStateException(msg))
            }
            if (listCode != HttpURLConnection.HTTP_OK) {
                val msg = if (isEnglish) "GitHub error (HTTP $listCode)" else "GitHub hatası (HTTP $listCode)"
                return@withContext Result.failure(IllegalStateException(msg))
            }
            val body = listConn.inputStream.bufferedReader().use { it.readText() }
            val reposArray = JSONArray(body)
            val candidates = mutableListOf<Triple<String, String, String>>()
            for (i in 0 until reposArray.length()) {
                if (candidates.size >= MAX_REPOS_TO_INSPECT) break
                val obj = reposArray.getJSONObject(i)
                if (obj.optBoolean("fork", false) || obj.optBoolean("archived", false)) continue
                val repoName = obj.optString("name", "")
                if (repoName.isBlank()) continue
                val desc = obj.optString("description", "").let { if (it == "null") "" else it }
                val pretty = repoName.replace("-", " ").replace("_", " ")
                candidates.add(Triple(repoName, pretty, desc))
            }

            val rateLimited = AtomicBoolean(false)
            val found = coroutineScope {
                candidates.map { (repoName, pretty, desc) ->
                    async(Dispatchers.IO) {
                        if (rateLimited.get()) return@async null
                        githubRequestSemaphore.withPermit {
                            if (rateLimited.get()) return@withPermit null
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
                                val code = relConn.responseCode
                                if (code == 403 || code == 429) {
                                    rateLimited.set(true)
                                    return@withPermit null
                                }
                                if (code != HttpURLConnection.HTTP_OK) return@withPermit null
                                val relBody = relConn.inputStream.bufferedReader().use { it.readText() }
                                val relJson = JSONObject(relBody)
                                val tag = relJson.optString("tag_name", "latest")
                                val chosen = selectPreferredApkAsset(relJson.optJSONArray("assets"))
                                    ?: return@withPermit null
                                GitHubApkApp(
                                    repoName = repoName,
                                    displayName = pretty,
                                    description = desc,
                                    versionTag = tag,
                                    apkName = chosen.first,
                                    apkUrl = chosen.second,
                                    sizeBytes = chosen.third
                                )
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                null
                            } finally {
                                relConn?.disconnect()
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            if (rateLimited.get()) {
                val msg = if (isEnglish) "GitHub API rate limit reached. Try again later." else "GitHub API saatlik istek sınırına ulaşıldı. Daha sonra tekrar deneyin."
                return@withContext Result.failure(IllegalStateException(msg))
            }
            cachedDeveloperApps = found
            cachedDeveloperAppsTimestamp = System.currentTimeMillis()
            Result.success(found)
        } catch (ce: CancellationException) {
            throw ce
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
            info.versionName?.takeIf { it.isNotBlank() } ?: "0.0.0"
        } catch (_: Exception) {
            "0.0.0"
        }
    }

    suspend fun checkLatestRelease(context: Context, isEnglish: Boolean): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        val repoName = GITHUB_REPO.substringAfter('/', "")
        val catalogEntry = fetchCatalogEntries(forceRefresh = false)
            ?.firstOrNull { it.app.repoName.equals(repoName, ignoreCase = true) }
        if (catalogEntry != null) {
            val currentVersion = getCurrentVersionName(context)
            val extractedVersion = extractSemver(catalogEntry.app.versionTag)
            val remoteVersion = extractedVersion.ifBlank { currentVersion }
            val isNewer = compareVersions(remoteVersion, currentVersion) > 0
            return@withContext Result.success(
                ReleaseInfo(
                    versionName = remoteVersion,
                    releaseNotes = catalogEntry.releaseNotes.take(300),
                    apkDownloadUrl = catalogEntry.app.apkUrl.ifBlank { null },
                    htmlUrl = catalogEntry.htmlUrl,
                    isUpdateAvailable = isNewer
                )
            )
        }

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
            val chosenApk = selectPreferredApkAsset(json.optJSONArray("assets"))

            val currentVersion = getCurrentVersionName(context)
            val remoteVersion = extractedVersion.ifBlank { currentVersion }
            val isNewer = compareVersions(remoteVersion, currentVersion) > 0

            Result.success(
                ReleaseInfo(
                    versionName = remoteVersion,
                    releaseNotes = notes,
                    apkDownloadUrl = chosenApk?.second?.ifBlank { null },
                    htmlUrl = htmlUrl,
                    isUpdateAvailable = isNewer
                )
            )
        } catch (ce: CancellationException) {
            throw ce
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
        if (!isDownloadingApk.compareAndSet(false, true)) {
            return@withContext Result.failure(IllegalStateException("Başka bir APK indirmesi devam ediyor."))
        }
        var conn: HttpURLConnection? = null
        var tmpFile: File? = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                withContext(Dispatchers.Main) {
                    try {
                        val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                            data = "package:${context.packageName}".toUri()
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(settingsIntent)
                    } catch (_: Exception) {
                        // Ignore if TV firmware lacks unknown sources screen
                    }
                }
                return@withContext Result.failure(
                    SecurityException("Bilinmeyen kaynaklardan uygulama yükleme izni gerekli. İzin verdikten sonra tekrar deneyin.")
                )
            }

            val safeFile = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "DizdarApp-update.apk" }
            val updatesDir = File(context.cacheDir, APK_UPDATES_DIR).apply { mkdirs() }
            val outFile = File(updatesDir, safeFile)
            val stagingFile = File(updatesDir, "$safeFile.tmp")
            tmpFile = stagingFile
            if (stagingFile.exists()) stagingFile.delete()

            conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DizdarLauncher")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(IllegalStateException("HTTP ${conn.responseCode}"))
            }

            val expectedLength = conn.contentLengthLong
            var copiedBytes = 0L
            conn.inputStream.use { input ->
                FileOutputStream(stagingFile).use { output ->
                    copiedBytes = input.copyTo(output)
                }
            }

            if (copiedBytes <= 0L || (expectedLength > 0L && copiedBytes != expectedLength)) {
                stagingFile.delete()
                return@withContext Result.failure(IllegalStateException("Eksik veya bozuk APK indirildi."))
            }

            if (outFile.exists()) outFile.delete()
            if (!stagingFile.renameTo(outFile)) {
                stagingFile.copyTo(outFile, overwrite = true)
                stagingFile.delete()
            }
            tmpFile = null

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
        } catch (ce: CancellationException) {
            tmpFile?.delete()
            throw ce
        } catch (e: Exception) {
            tmpFile?.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
            isDownloadingApk.set(false)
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
