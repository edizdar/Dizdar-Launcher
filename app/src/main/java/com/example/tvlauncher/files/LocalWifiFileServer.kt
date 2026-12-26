package com.example.tvlauncher.files

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Lightweight zero-dependency HTTP file server for PC / Phone <-> TV file transfer over Wi-Fi/LAN.
 * Hardened with:
 * - LAN IPv4 binding (never 0.0.0.0)
 * - Per-session 6-digit PIN + HttpOnly SameSite=Strict session cookie + CSRF token + Origin validation
 * - Bounded thread pool, bounded header/line reader (anti-OOM), active socket tracking on stop()
 * - Streaming multipart upload to .tmp with O(1) memory boundary matching, atomic non-colliding rename,
 *   and hidden dot-file/traversal blocking.
 */
class LocalWifiFileServer(
    private val getCurrentDir: () -> File,
    private val onFilesChanged: () -> Unit,
    private val getAllowedRoots: () -> List<File> = { listOf(getCurrentDir()) },
    private val isEnglishProvider: () -> Boolean = { false }
) {
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    private val activeSockets: MutableSet<Socket> = Collections.newSetFromMap(ConcurrentHashMap())

    @Volatile
    private var running = false

    @Volatile
    private var boundIp: String = "127.0.0.1"

    var port: Int = 8080
        private set

    var sessionPin: String = ""
        private set

    private var sessionCookieToken: String = ""
    private var sessionCsrfToken: String = ""

    fun start(): String? {
        if (running) return "http://$boundIp:$port"
        val ip = getLocalIp()
        val bindAddr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        val pin = generateSixDigitPin()
        val cookieTok = generateHexToken(24)
        val csrfTok = generateHexToken(16)

        val portsToTry = listOf(8080, 8081, 8088, 9090)
        for (p in portsToTry) {
            try {
                val ss = ServerSocket(p, 32, bindAddr)
                serverSocket = ss
                boundIp = ip
                port = p
                sessionPin = pin
                sessionCookieToken = cookieTok
                sessionCsrfToken = csrfTok
                running = true
                val pool = Executors.newFixedThreadPool(MAX_WORKERS)
                executor = pool
                pool.execute { acceptLoop() }
                return "http://$boundIp:$port"
            } catch (_: Exception) {
                // Try next port
            }
        }
        return null
    }

    fun getQuickConnectUrl(): String? {
        if (!running || sessionPin.isBlank()) return null
        return "http://$boundIp:$port/?pin=$sessionPin"
    }

    fun stop() {
        running = false
        try { serverSocket?.close() } catch (_: Exception) {}
        serverSocket = null
        for (sock in activeSockets.toList()) {
            try { sock.close() } catch (_: Exception) {}
        }
        activeSockets.clear()
        try { executor?.shutdownNow() } catch (_: Exception) {}
        executor = null
        sessionPin = ""
        sessionCookieToken = ""
        sessionCsrfToken = ""
    }

    private fun isAllowedPath(candidate: File): Boolean {
        return isPathSafeForRoots(candidate, getAllowedRoots())
    }

    private fun acceptLoop() {
        while (running) {
            try {
                val client = serverSocket?.accept() ?: break
                activeSockets.add(client)
                try {
                    executor?.execute { handleClient(client) }
                } catch (_: Exception) {
                    activeSockets.remove(client)
                    try { client.close() } catch (_: Exception) {}
                }
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { sock ->
                sock.soTimeout = 30_000
                val input = BufferedInputStream(sock.getInputStream(), 16 * 1024)
                val output = sock.getOutputStream()

                val requestLine = readLineBounded(input, MAX_LINE_BYTES) ?: return
                if (requestLine == LINE_TOO_LONG_SENTINEL) {
                    sendHtml(output, "414 URI Too Long", "<h3>Request line too long</h3>")
                    return
                }
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase(Locale.US)
                val rawTarget = parts[1]
                val requestPath = rawTarget.substringBefore('?')

                val headers = mutableMapOf<String, String>()
                var headerCount = 0
                while (true) {
                    val line = readLineBounded(input, MAX_LINE_BYTES) ?: break
                    if (line == LINE_TOO_LONG_SENTINEL) {
                        sendHtml(output, "431 Request Header Fields Too Large", "<h3>Header too large</h3>")
                        return
                    }
                    if (line.isEmpty()) break
                    headerCount++
                    if (headerCount > MAX_HEADERS) {
                        sendHtml(output, "431 Request Header Fields Too Large", "<h3>Too many headers</h3>")
                        return
                    }
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase(Locale.US)] = line.substring(idx + 1).trim()
                    }
                }

                val isEn = isEnglishProvider()

                // Login POST endpoint (validates 6-digit PIN and sets HttpOnly SameSite=Strict cookie)
                if (method == "POST" && requestPath == "/login") {
                    if (!isSameOriginRequest(headers)) {
                        sendHtml(output, "403 Forbidden", "<h3>Forbidden origin</h3>")
                        return
                    }
                    val len = (headers["content-length"]?.toLongOrNull() ?: 0L).coerceIn(0L, 4096L).toInt()
                    val bodyBytes = readExactBytes(input, len)
                    val bodyStr = String(bodyBytes, Charsets.UTF_8)
                    val submittedPin = extractFormParam(bodyStr, "pin")?.trim() ?: ""
                    if (constantTimeEquals(submittedPin, sessionPin)) {
                        sendRedirectWithSessionCookie(output, "/")
                    } else {
                        Thread.sleep(350)
                        sendHtml(output, "401 Unauthorized", buildLoginPage(isEn, error = true))
                    }
                    return
                }

                // Quick QR / URL PIN login: GET /?pin=XXXXXX -> validate, set cookie, strip PIN via redirect
                if (method == "GET" && requestPath == "/") {
                    val queryPin = extractQueryParam(rawTarget, "pin")?.trim()
                    if (!queryPin.isNullOrBlank()) {
                        if (constantTimeEquals(queryPin, sessionPin)) {
                            sendRedirectWithSessionCookie(output, "/")
                        } else {
                            Thread.sleep(350)
                            sendHtml(output, "401 Unauthorized", buildLoginPage(isEn, error = true))
                        }
                        return
                    }
                }

                // Authenticate via HttpOnly session cookie or X-Dizdar-Pin header
                val authed = isRequestAuthenticated(headers)
                if (!authed) {
                    if (method == "GET") {
                        sendHtml(output, "401 Unauthorized", buildLoginPage(isEn, error = false))
                    } else {
                        sendHtml(output, "401 Unauthorized", "<h3>Unauthorized</h3>")
                    }
                    return
                }

                when {
                    method == "POST" && requestPath == "/upload" -> {
                        // Strict CSRF protection: require same-origin Origin/Referer AND valid CSRF token
                        val csrf = extractQueryParam(rawTarget, "csrf") ?: ""
                        if (!isSameOriginRequest(headers) || !constantTimeEquals(csrf, sessionCsrfToken)) {
                            sendHtml(output, "403 Forbidden", "<h3>CSRF validation failed</h3>")
                            return
                        }

                        if (headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
                            output.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.US_ASCII))
                            output.flush()
                        }

                        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                        val contentType = headers["content-type"] ?: ""
                        val boundary = extractMultipartBoundary(contentType)
                        val dirParam = extractQueryParam(rawTarget, "dir")
                        val candidateDir = if (!dirParam.isNullOrBlank()) File(dirParam) else getCurrentDir()
                        val targetDir = if (candidateDir.exists() && candidateDir.isDirectory && isAllowedPath(candidateDir)) {
                            candidateDir
                        } else {
                            getCurrentDir()
                        }

                        val ok = if (boundary.isNotBlank() && contentLength > 0L && isAllowedPath(targetDir)) {
                            handleStreamingMultipartUpload(input, boundary, contentLength, targetDir)
                        } else {
                            false
                        }
                        if (ok) onFilesChanged()
                        val encDir = URLEncoder.encode(targetDir.absolutePath, "UTF-8")
                        val statusParam = if (ok) "ok" else "err"
                        sendRedirect(output, "/?dir=$encDir&upload=$statusParam")
                    }
                    method == "GET" && requestPath == "/download" -> {
                        val filePath = extractQueryParam(rawTarget, "path")
                        val file = filePath?.let { File(it) }
                        if (file != null && file.exists() && file.isFile && isAllowedPath(file)) {
                            sendFileDownload(output, file)
                        } else {
                            sendHtml(output, "404 Not Found", "<h3>${if (isEn) "File not found" else "Dosya bulunamadı"}</h3>")
                        }
                    }
                    method == "GET" && (requestPath == "/" || requestPath.isEmpty()) -> {
                        val dirParam = extractQueryParam(rawTarget, "dir")
                        val candidate = if (!dirParam.isNullOrBlank()) File(dirParam) else getCurrentDir()
                        val safeDir = if (candidate.exists() && candidate.isDirectory && isAllowedPath(candidate)) {
                            candidate
                        } else {
                            getCurrentDir()
                        }
                        val uploadState = extractQueryParam(rawTarget, "upload")
                        sendHtml(output, "200 OK", buildHtmlPage(safeDir, isEn, uploadState))
                    }
                    else -> sendHtml(output, "405 Method Not Allowed", "<h3>Method Not Allowed</h3>")
                }
            }
        } catch (_: Exception) {
            // Ignore transient client disconnect
        } finally {
            activeSockets.remove(socket)
        }
    }

    private fun isRequestAuthenticated(headers: Map<String, String>): Boolean {
        val pinHeader = headers["x-dizdar-pin"]?.trim()
        if (!pinHeader.isNullOrBlank() && constantTimeEquals(pinHeader, sessionPin)) {
            return true
        }
        val cookieHeader = headers["cookie"] ?: return false
        for (pair in cookieHeader.split(';')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq).trim() == SESSION_COOKIE_NAME) {
                val value = pair.substring(eq + 1).trim()
                if (constantTimeEquals(value, sessionCookieToken)) return true
            }
        }
        return false
    }

    private fun isSameOriginRequest(headers: Map<String, String>): Boolean {
        val expectedOrigin = "http://$boundIp:$port"
        val origin = headers["origin"]?.trim()
        if (!origin.isNullOrBlank()) {
            return origin.equals(expectedOrigin, ignoreCase = true)
        }
        val referer = headers["referer"]?.trim()
        if (!referer.isNullOrBlank()) {
            return referer.startsWith("$expectedOrigin/", ignoreCase = true) ||
                referer.equals(expectedOrigin, ignoreCase = true)
        }
        val host = headers["host"]?.trim() ?: return false
        return host.equals("$boundIp:$port", ignoreCase = true)
    }

    /**
     * Streams multipart upload directly to a .tmp file with O(1) memory sliding-window boundary detection.
     * - No O(n^2) header byte-array copying
     * - Handles extra form fields before/after file part
     * - Deletes .tmp on disconnect/error and verifies closing boundary before atomic non-colliding rename
     */
    private fun handleStreamingMultipartUpload(
        input: BufferedInputStream,
        boundary: String,
        contentLength: Long,
        targetDir: File
    ): Boolean {
        val maxBytes = 4L * 1024L * 1024L * 1024L // 4 GB streaming cap
        if (contentLength <= 0L || contentLength > maxBytes) return false

        val limitedInput = LimitedInputStream(input, contentLength)
        val firstDelimiter = "--$boundary".toByteArray(Charsets.ISO_8859_1)
        val partDelimiter = "\r\n--$boundary".toByteArray(Charsets.ISO_8859_1)
        var tmpFile: File? = null

        try {
            // Advance to the initial "--<boundary>"
            if (!skipUntilMarker(limitedInput, firstDelimiter, maxSkipBytes = 64 * 1024)) {
                return false
            }

            while (true) {
                val b1 = limitedInput.read()
                val b2 = limitedInput.read()
                if (b1 == -1 || b2 == -1) return false
                // Closing "--" means end of multipart stream
                if (b1 == '-'.code && b2 == '-'.code) return false
                // Expect CRLF after boundary
                if (b1 != '\r'.code || b2 != '\n'.code) return false

                // Read part headers (bounded to 16 KB, O(n) scan)
                val partHeader = readPartHeaders(limitedInput, MAX_PART_HEADER_BYTES) ?: return false
                val fileNameMatch = FILENAME_REGEX.find(partHeader)
                if (fileNameMatch == null) {
                    // Skip non-file form field body until next "\r\n--<boundary>"
                    if (!skipUntilMarker(limitedInput, partDelimiter, maxSkipBytes = 64 * 1024)) {
                        return false
                    }
                    continue
                }

                val rawName = fileNameMatch.groupValues.getOrNull(1) ?: ""
                val safeName = sanitizeUploadFileName(rawName) ?: return false
                if (!targetDir.exists()) targetDir.mkdirs()

                val tmp = File(targetDir, ".upload_${UUID.randomUUID().toString().take(8)}.tmp")
                tmpFile = tmp

                val completed = FileOutputStream(tmp).use { fos ->
                    streamUntilMarkerAndVerifySuffix(limitedInput, fos, partDelimiter)
                }
                if (!completed) {
                    tmp.delete()
                    return false
                }

                val finalTarget = FileOperationsHelper.resolveNonCollidingTarget(File(targetDir, safeName))
                if (!isAllowedPath(finalTarget)) {
                    tmp.delete()
                    return false
                }
                if (!tmp.renameTo(finalTarget)) {
                    tmp.copyTo(finalTarget, overwrite = false)
                    tmp.delete()
                }
                tmpFile = null
                return true
            }
        } catch (_: Exception) {
            tmpFile?.delete()
            return false
        }
    }

    private fun readPartHeaders(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream(512)
        var state = 0 // 0=none, 1=\r, 2=\r\n, 3=\r\n\r
        while (out.size() < maxBytes) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toString(Charsets.UTF_8.name())
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return null
    }

    private fun skipUntilMarker(input: InputStream, marker: ByteArray, maxSkipBytes: Int): Boolean {
        val mLen = marker.size
        if (mLen == 0) return true
        val ring = ByteArray(mLen)
        var filled = 0
        var total = 0
        while (total < maxSkipBytes) {
            val b = input.read()
            if (b == -1) return false
            total++
            if (filled < mLen) {
                ring[filled++] = b.toByte()
            } else {
                System.arraycopy(ring, 1, ring, 0, mLen - 1)
                ring[mLen - 1] = b.toByte()
            }
            if (filled == mLen && ring.contentEquals(marker)) return true
        }
        return false
    }

    /**
     * Streams from [input] into [out] until exact [marker] sequence is matched, then validates
     * the 2-byte boundary suffix (`--` or `\r\n`) directly from the remaining buffer / stream.
     * Holds back at most (marker.size - 1) bytes across chunks so the marker is never written to disk.
     */
    private fun streamUntilMarkerAndVerifySuffix(input: InputStream, out: OutputStream, marker: ByteArray): Boolean {
        val mLen = marker.size
        val chunkSize = 16 * 1024
        val work = ByteArray(chunkSize + mLen)
        var buffered = 0

        while (true) {
            val read = input.read(work, buffered, work.size - buffered)
            if (read == -1) {
                return false // EOF before boundary -> incomplete/aborted upload
            }
            buffered += read
            val matchPos = indexOfBytes(work, buffered, marker)
            if (matchPos >= 0) {
                if (matchPos > 0) out.write(work, 0, matchPos)
                out.flush()
                val afterIdx = matchPos + mLen
                val rem = buffered - afterIdx
                val end1 = if (rem >= 1) (work[afterIdx].toInt() and 0xFF) else input.read()
                val end2 = if (rem >= 2) (work[afterIdx + 1].toInt() and 0xFF) else input.read()
                return (end1 == '-'.code && end2 == '-'.code) || (end1 == '\r'.code && end2 == '\n'.code)
            }
            val safeToFlush = buffered - (mLen - 1)
            if (safeToFlush > 0) {
                out.write(work, 0, safeToFlush)
                System.arraycopy(work, safeToFlush, work, 0, buffered - safeToFlush)
                buffered -= safeToFlush
            }
        }
    }

    private fun indexOfBytes(haystack: ByteArray, haystackLen: Int, needle: ByteArray): Int {
        val limit = haystackLen - needle.size
        if (limit < 0) return -1
        outer@ for (i in 0..limit) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun buildLoginPage(isEn: Boolean, error: Boolean): String {
        val title = if (isEn) "Dizdar Files — PIN Verification" else "Dizdar Dosya — PIN Doğrulama"
        val prompt = if (isEn) "Enter the 6-digit PIN displayed on your TV screen:" else "TV ekranında görünen 6 haneli PIN kodunu girin:"
        val btn = if (isEn) "Unlock Transfer" else "Bağlan"
        val errHtml = if (error) {
            "<div class='err'>${if (isEn) "Invalid PIN. Check the code shown on your TV." else "Geçersiz PIN. TV ekranındaki kodu kontrol edin."}</div>"
        } else ""
        return """
            <!DOCTYPE html>
            <html lang="${if (isEn) "en" else "tr"}">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>$title</title>
              <style>
                body{font-family:system-ui,sans-serif;background:#070B14;color:#F8FAFC;margin:0;padding:24px;display:flex;justify-content:center;align-items:center;min-height:90vh;}
                .card{background:#0F172A;border:1px solid #1E293B;border-radius:14px;padding:28px;max-width:380px;width:100%;text-align:center;}
                h1{color:#00E5FF;font-size:20px;margin:0 0 10px;}
                p{color:#94A3B8;font-size:14px;margin:0 0 18px;}
                input{width:100%;box-sizing:border-box;padding:12px;font-size:22px;letter-spacing:6px;text-align:center;border-radius:10px;border:1px solid #334155;background:#020617;color:#F8FAFC;margin-bottom:14px;}
                button{width:100%;background:#00E5FF;color:#05070A;border:none;border-radius:10px;padding:12px;font-weight:800;font-size:15px;cursor:pointer;}
                .err{background:#450A0A;color:#FCA5A5;border:1px solid #991B1B;border-radius:8px;padding:8px;margin-bottom:12px;font-size:13px;}
              </style>
            </head>
            <body>
              <div class="card">
                <h1>$title</h1>
                <p>$prompt</p>
                $errHtml
                <form method="POST" action="/login">
                  <input type="text" name="pin" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" placeholder="000000" required autofocus />
                  <button type="submit">$btn</button>
                </form>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun buildHtmlPage(dir: File, isEn: Boolean, uploadState: String?): String {
        val entries = (dir.listFiles() ?: emptyArray())
            .filter { !it.name.startsWith(".") }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })

        val rows = StringBuilder()
        val parent = dir.parentFile
        if (parent != null && parent.canRead() && isAllowedPath(parent)) {
            val encParent = URLEncoder.encode(parent.absolutePath, "UTF-8")
            val upLabel = if (isEn) ".. (Parent Folder)" else ".. (Üst Klasör)"
            rows.append("<tr><td><a href='/?dir=$encParent'>$upLabel</a></td><td>-</td><td></td></tr>")
        }
        val folderWord = if (isEn) "Folder" else "Klasör"
        val dlWord = if (isEn) "Download" else "İndir"
        for (f in entries) {
            val encPath = URLEncoder.encode(f.absolutePath, "UTF-8")
            val escapedName = escapeHtml(f.name)
            if (f.isDirectory) {
                rows.append("<tr><td><a href='/?dir=$encPath'>[DIR] $escapedName</a></td><td>$folderWord</td><td></td></tr>")
            } else {
                val sizeStr = formatBytes(f.length())
                rows.append("<tr><td>$escapedName</td><td>$sizeStr</td><td><a class='btn' href='/download?path=$encPath'>$dlWord</a></td></tr>")
            }
        }

        val currentPathEsc = escapeHtml(dir.absolutePath)
        val encCurrentDir = URLEncoder.encode(dir.absolutePath, "UTF-8")
        val title = if (isEn) "Dizdar Files — Wi-Fi Transfer" else "Dizdar Dosya — Wi-Fi Transfer"
        val locLabel = if (isEn) "Location:" else "Konum:"
        val uploadBtn = if (isEn) "Upload to TV" else "TV'ye Gönder (Yükle)"
        val colName = if (isEn) "Name" else "Ad"
        val colSize = if (isEn) "Size" else "Boyut"
        val colAct = if (isEn) "Action" else "İşlem"
        val bannerHtml = when (uploadState) {
            "ok" -> "<div class='ok'>${if (isEn) "File uploaded successfully." else "Dosya başarıyla yüklendi."}</div>"
            "err" -> "<div class='err'>${if (isEn) "Upload failed or incomplete." else "Yükleme başarısız oldu veya tamamlanamadı."}</div>"
            else -> ""
        }

        return """
            <!DOCTYPE html>
            <html lang="${if (isEn) "en" else "tr"}">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>$title</title>
              <style>
                body{font-family:system-ui,sans-serif;background:#070B14;color:#F8FAFC;margin:0;padding:24px;}
                .wrap{max-width:900px;margin:0 auto;}
                h1{color:#00E5FF;margin:0 0 6px;}
                .path{color:#94A3B8;font-size:13px;margin-bottom:18px;word-break:break-all;}
                .card{background:#0F172A;border:1px solid #1E293B;border-radius:12px;padding:16px;margin-bottom:18px;}
                input[type=file]{color:#E2E8F0;margin-right:10px;}
                button,.btn{background:#00E5FF;color:#05070A;border:none;border-radius:8px;padding:8px 14px;font-weight:700;cursor:pointer;text-decoration:none;display:inline-block;}
                table{width:100%;border-collapse:collapse;}
                td,th{text-align:left;padding:10px;border-bottom:1px solid #1E293B;}
                a{color:#E2E8F0;text-decoration:none;}
                a:hover{color:#00E5FF;}
                .ok{background:#064E3B;color:#A7F3D0;border:1px solid #059669;border-radius:8px;padding:10px;margin-bottom:14px;}
                .err{background:#450A0A;color:#FCA5A5;border:1px solid #991B1B;border-radius:8px;padding:10px;margin-bottom:14px;}
              </style>
            </head>
            <body>
              <div class="wrap">
                <h1>$title</h1>
                <div class="path">$locLabel $currentPathEsc</div>
                $bannerHtml
                <div class="card">
                  <form method="POST" action="/upload?dir=$encCurrentDir&csrf=$sessionCsrfToken" enctype="multipart/form-data">
                    <input type="file" name="file" required />
                    <button type="submit">$uploadBtn</button>
                  </form>
                </div>
                <div class="card">
                  <table>
                    <tr><th>$colName</th><th>$colSize</th><th>$colAct</th></tr>
                    $rows
                  </table>
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun sendHtml(output: OutputStream, status: String, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "X-Frame-Options: DENY\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun sendRedirect(output: OutputStream, location: String) {
        val safeLoc = location.replace("\r", "").replace("\n", "")
        val header = "HTTP/1.1 303 See Other\r\nLocation: $safeLoc\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun sendRedirectWithSessionCookie(output: OutputStream, location: String) {
        val safeLoc = location.replace("\r", "").replace("\n", "")
        val header = "HTTP/1.1 303 See Other\r\n" +
            "Location: $safeLoc\r\n" +
            "Set-Cookie: $SESSION_COOKIE_NAME=$sessionCookieToken; Path=/; HttpOnly; SameSite=Strict\r\n" +
            "Content-Length: 0\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun sendFileDownload(output: OutputStream, file: File) {
        val disposition = buildContentDisposition(file.name)
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "X-Content-Type-Options: nosniff\r\n" +
            "Content-Disposition: $disposition\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(header.toByteArray(Charsets.US_ASCII))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(16 * 1024)
            var r: Int
            while (fis.read(buf).also { r = it } != -1) {
                output.write(buf, 0, r)
            }
        }
        output.flush()
    }

    private fun readLineBounded(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream(256)
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.UTF_8)
            }
            if (out.size() >= maxBytes) return LINE_TOO_LONG_SENTINEL
            out.write(b)
            prev = b
        }
    }

    private fun readExactBytes(input: InputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val r = input.read(buf, offset, len - offset)
            if (r <= 0) break
            offset += r
        }
        return if (offset == len) buf else buf.copyOf(offset)
    }

    private fun extractQueryParam(rawTarget: String, key: String): String? {
        val query = rawTarget.substringAfter('?', "")
        if (query.isBlank()) return null
        return extractFormParam(query, key)
    }

    private fun extractFormParam(queryOrBody: String, key: String): String? {
        for (pair in queryOrBody.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0 && pair.substring(0, eq) == key) {
                return runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrNull()
            }
        }
        return null
    }

    private fun extractMultipartBoundary(contentType: String): String {
        val raw = contentType.substringAfter("boundary=", "")
            .substringBefore(';')
            .trim()
            .removeSurrounding("\"")
        return if (raw.length in 1..128 && !raw.contains('\r') && !raw.contains('\n')) raw else ""
    }

    /**
     * InputStream wrapper capped to [remaining] bytes.
     */
    private class LimitedInputStream(
        private val delegate: InputStream,
        private var remaining: Long
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = delegate.read()
            if (b != -1) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            val r = delegate.read(b, off, toRead)
            if (r > 0) remaining -= r
            return r
        }
    }

    companion object {
        private const val MAX_WORKERS = 8
        private const val MAX_LINE_BYTES = 8 * 1024
        private const val MAX_HEADERS = 64
        private const val MAX_PART_HEADER_BYTES = 16 * 1024
        private const val SESSION_COOKIE_NAME = "dizdar_sid"
        private const val LINE_TOO_LONG_SENTINEL = "\u0000__LINE_TOO_LONG__\u0000"
        private val FILENAME_REGEX = Regex("""filename="([^"]*)"""")
        private val VPN_PREFIXES = listOf("tun", "tap", "ppp", "wg", "utun", "rmnet", "v4-", "dummy", "docker", "virbr")

        fun generateSixDigitPin(): String {
            val value = 100_000 + SecureRandom().nextInt(900_000)
            return value.toString()
        }

        fun generateHexToken(byteLen: Int): String {
            val bytes = ByteArray(byteLen)
            SecureRandom().nextBytes(bytes)
            val sb = StringBuilder(byteLen * 2)
            for (b in bytes) sb.append(String.format(Locale.US, "%02x", b))
            return sb.toString()
        }

        fun constantTimeEquals(a: String, b: String): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
        }

        fun escapeHtml(raw: String): String {
            return buildString(raw.length) {
                for (ch in raw) {
                    when (ch) {
                        '&' -> append("&amp;")
                        '<' -> append("&lt;")
                        '>' -> append("&gt;")
                        '"' -> append("&quot;")
                        '\'' -> append("&#39;")
                        else -> append(ch)
                    }
                }
            }
        }

        fun buildContentDisposition(fileName: String): String {
            val asciiFallback = fileName
                .replace(Regex("[\\r\\n\"\\\\]"), "_")
                .replace(Regex("[^\\x20-\\x7E]"), "_")
                .ifBlank { "download.bin" }
            val rfc5987 = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
            return "attachment; filename=\"$asciiFallback\"; filename*=UTF-8''$rfc5987"
        }

        fun sanitizeUploadFileName(rawName: String): String? {
            if (rawName.contains('\u0000')) return null
            val leaf = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
            if (leaf.isBlank() || leaf == "." || leaf == ".." || leaf.startsWith(".")) return null
            val cleaned = leaf.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").trim()
            if (cleaned.isBlank() || cleaned == "." || cleaned == ".." || cleaned.startsWith(".")) return null
            return cleaned
        }

        /**
         * Verifies [candidate] resolves inside one of [allowedRoots] and contains NO hidden dot-segment
         * relative to the matching root (blocking `.DizdarTrash`, `.meta.json`, etc.).
         */
        fun isPathSafeForRoots(candidate: File, allowedRoots: List<File>): Boolean {
            val canon = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
            for (root in allowedRoots) {
                val rootCanon = runCatching { root.canonicalPath }.getOrNull() ?: continue
                if (canon == rootCanon) return true
                if (canon.startsWith(rootCanon + File.separator)) {
                    val rel = canon.removePrefix(rootCanon + File.separator)
                    val hasHiddenSegment = rel.split(File.separatorChar).any { seg -> seg.startsWith(".") }
                    return !hasHiddenSegment
                }
            }
            return false
        }

        private fun isPrivateLanIpv4(host: String): Boolean {
            if (host.startsWith("192.168.") || host.startsWith("10.")) return true
            if (host.startsWith("172.")) {
                val second = host.split('.').getOrNull(1)?.toIntOrNull() ?: return false
                return second in 16..31
            }
            return false
        }

        fun getLocalIp(): String {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return "127.0.0.1"
                val candidates = mutableListOf<Pair<Int, String>>()
                for (ni in interfaces) {
                    if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                    val name = (ni.name ?: "").lowercase(Locale.US)
                    if (VPN_PREFIXES.any { name.startsWith(it) }) continue
                    for (addr in ni.inetAddresses) {
                        if (!addr.isLoopbackAddress && !addr.isLinkLocalAddress && addr is Inet4Address) {
                            val host = addr.hostAddress ?: continue
                            val priority = when {
                                (name.startsWith("wlan") || name.startsWith("eth")) && isPrivateLanIpv4(host) -> 0
                                isPrivateLanIpv4(host) -> 1
                                name.startsWith("wlan") || name.startsWith("eth") -> 2
                                else -> 3
                            }
                            candidates.add(priority to host)
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second ?: "127.0.0.1"
            } catch (_: Exception) {
                "127.0.0.1"
            }
        }

        fun formatBytes(bytes: Long): String {
            return when {
                bytes >= 1024L * 1024L * 1024L -> String.format(Locale.getDefault(), "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
                bytes >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
                bytes >= 1024L -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1024.0)
                else -> "$bytes B"
            }
        }
    }
}
