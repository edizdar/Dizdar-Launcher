package com.example.tvlauncher.browser

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

data class DetectedStream(
    val url: String,
    val type: String,
    val referer: String? = null,
    val title: String = ""
)

data class IptvChannel(
    val name: String,
    val group: String,
    val url: String
)

object StreamSniffer {

    const val MAX_M3U_BYTES = 512 * 1024 // 512 KB cap to prevent OOM
    const val MAX_DETECTED_STREAMS = 30
    private const val MAX_REDIRECTS = 5

    private val GROUP_TITLE_REGEX = Regex("""group-title="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val NON_MEDIA_EXTENSIONS = setOf(
        ".js", ".css", ".png", ".jpg", ".jpeg", ".webp", ".svg", ".woff", ".woff2", ".ico", ".gif", ".map", ".json"
    )

    private val adHosts = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "adservice.google.com", "popads.net", "popcash.net", "propellerads.com",
        "exoclick.com", "adsterra.com", "taboola.com", "outbrain.com", "mgid.com",
        "juicyads.com", "trafficjunky.net", "adnxs.com"
    )

    fun isSafeHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it == '\n' || it == '\r' || it == '\u0000' }) return false
        val lower = trimmed.lowercase(Locale.US)
        val afterScheme = when {
            lower.startsWith("https://") -> trimmed.substring(8)
            lower.startsWith("http://") -> trimmed.substring(7)
            else -> return false
        }
        val hostPart = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return hostPart.isNotBlank()
    }

    fun isSafeStreamScheme(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        return scheme in setOf("http", "https", "rtsp", "rtmp") && !uri.host.isNullOrBlank()
    }

    fun isLoopbackOrMetadataHost(host: String?): Boolean {
        val h = host?.lowercase(Locale.US)?.trim()?.removeSurrounding("[", "]") ?: return true
        return h == "localhost" ||
            h == "127.0.0.1" ||
            h == "::1" ||
            h == "0.0.0.0" ||
            h.startsWith("127.") ||
            h == "169.254.169.254"
    }

    /**
     * Matches ad domains strictly against the URL host (exact match or subdomain),
     * preventing false positives on Google search queries or articles mentioning ad networks.
     */
    fun isBlockedAdUrl(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host?.lowercase(Locale.US) }.getOrNull() ?: return false
        if (host.isBlank()) return false
        return adHosts.any { ad -> host == ad || host.endsWith(".$ad") }
    }

    /**
     * Classifies playable stream URLs strictly by URL path (ignoring query-string beacons
     * and raw .ts segment chunks / TypeScript source files).
     */
    fun classifyStreamUrl(url: String): String? {
        if (!isSafeHttpUrl(url)) return null
        val lower = url.trim().lowercase(Locale.US)
        val cleanPath = lower.substringBefore('?').substringBefore('#')
        if (cleanPath.isBlank()) return null

        if (NON_MEDIA_EXTENSIONS.any { cleanPath.endsWith(it) }) return null

        val query = if ('?' in lower) lower.substringAfter('?').substringBefore('#') else ""
        return when {
            cleanPath.endsWith(".m3u8") ||
                cleanPath.contains("/master.m3u8") ||
                cleanPath.contains("/playlist.m3u8") -> "HLS (M3U8)"
            cleanPath.endsWith(".m3u") ||
                (query.contains("type=m3u") && !cleanPath.endsWith(".html")) -> "IPTV (M3U)"
            cleanPath.endsWith(".mpd") -> "DASH (MPD)"
            cleanPath.endsWith(".mp4") -> "MP4 Video"
            cleanPath.endsWith(".mkv") || cleanPath.endsWith(".webm") -> "Video"
            else -> null
        }
    }

    fun normalizeInputToUrl(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return "https://www.google.com"
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        // Reject dangerous schemes; fall back to search query instead of opening scheme
        val lower = trimmed.lowercase(Locale.US)
        val hasDangerousScheme = lower.startsWith("javascript:") ||
            lower.startsWith("file:") ||
            lower.startsWith("content:") ||
            lower.startsWith("data:") ||
            lower.startsWith("intent:") ||
            lower.startsWith("blob:")
        if (hasDangerousScheme) {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            return "https://www.google.com/search?q=$encoded"
        }
        val looksLikeDomain = !trimmed.contains(" ") && trimmed.contains(".") && !trimmed.contains(":") && trimmed.length >= 4
        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            "https://www.google.com/search?q=$encoded"
        }
    }

    suspend fun fetchAndParseM3u(
        urlStr: String,
        maxBytes: Int = MAX_M3U_BYTES
    ): Result<List<IptvChannel>> = withContext(Dispatchers.IO) {
        var currentUrl = normalizeInputToUrl(urlStr)
        if (!isSafeHttpUrl(currentUrl)) {
            return@withContext Result.failure(IllegalArgumentException("Unsupported URL scheme"))
        }

        var conn: HttpURLConnection? = null
        try {
            var redirects = 0
            while (true) {
                val uri = URI(currentUrl)
                if (isLoopbackOrMetadataHost(uri.host)) {
                    return@withContext Result.failure(SecurityException("Blocked local host"))
                }
                conn?.disconnect()
                conn = (URL(currentUrl).openConnection() as? HttpURLConnection)
                    ?: return@withContext Result.failure(IllegalArgumentException("Not an HTTP URL"))
                conn.apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android TV) DizdarBrowser/2.5")
                }

                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")
                        ?: return@withContext Result.failure(IllegalStateException("HTTP $code"))
                    if (redirects++ >= MAX_REDIRECTS) {
                        return@withContext Result.failure(IllegalStateException("Too many redirects"))
                    }
                    val nextUri = uri.resolve(location)
                    val nextScheme = nextUri.scheme?.lowercase(Locale.US)
                    val curScheme = uri.scheme?.lowercase(Locale.US)
                    if (nextScheme != "http" && nextScheme != "https") {
                        return@withContext Result.failure(SecurityException("Unsafe redirect scheme"))
                    }
                    if (curScheme == "https" && nextScheme == "http") {
                        return@withContext Result.failure(SecurityException("Blocked HTTPS to HTTP downgrade"))
                    }
                    currentUrl = nextUri.toString()
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    return@withContext Result.failure(IllegalStateException("HTTP $code"))
                }
                break
            }

            val contentLen = conn!!.contentLengthLong
            if (contentLen > maxBytes) {
                return@withContext Result.failure(IllegalStateException("Playlist too large (${contentLen / 1024} KB > ${maxBytes / 1024} KB)"))
            }

            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            conn.inputStream.use { inp ->
                while (true) {
                    val r = inp.read(buf)
                    if (r == -1) break
                    total += r
                    if (total > maxBytes) {
                        return@withContext Result.failure(IllegalStateException("Playlist exceeded ${maxBytes / 1024} KB limit"))
                    }
                    out.write(buf, 0, r)
                }
            }

            val text = out.toString(Charsets.UTF_8.name())
            val channels = parseM3uContent(text)
            if (channels.isEmpty()) {
                if (text.contains("#EXT-X-STREAM-INF", ignoreCase = true) || text.contains("#EXTINF", ignoreCase = true)) {
                    Result.success(listOf(IptvChannel("Live Stream", "HLS", currentUrl)))
                } else {
                    Result.failure(IllegalStateException("No channels found in M3U playlist."))
                }
            } else {
                Result.success(channels)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    fun parseM3uContent(content: String): List<IptvChannel> {
        val channels = mutableListOf<IptvChannel>()
        var currentName = ""
        var currentGroup = "General"

        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isBlank()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                val groupMatch = GROUP_TITLE_REGEX.find(line)
                currentGroup = groupMatch?.groupValues?.getOrNull(1)?.ifBlank { "General" } ?: "General"
                currentName = line.substringAfterLast(',', "").trim().ifBlank { "Channel ${channels.size + 1}" }
            } else if (
                !line.startsWith("#") &&
                (line.startsWith("http://", ignoreCase = true) ||
                    line.startsWith("https://", ignoreCase = true) ||
                    line.startsWith("rtmp://", ignoreCase = true) ||
                    line.startsWith("rtsp://", ignoreCase = true))
            ) {
                if (currentName.isNotBlank() || !line.endsWith(".ts", ignoreCase = true)) {
                    channels.add(
                        IptvChannel(
                            name = currentName.ifBlank { "Stream ${channels.size + 1}" },
                            group = currentGroup,
                            url = line
                        )
                    )
                }
                currentName = ""
                currentGroup = "General"
            }
        }
        return channels
    }
}
