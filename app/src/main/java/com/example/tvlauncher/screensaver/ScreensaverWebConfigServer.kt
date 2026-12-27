package com.example.tvlauncher.screensaver

import android.util.Log
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean

class ScreensaverWebConfigServer(
    private val isEnglish: Boolean,
    private val onAlbumUrlReceived: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null

    var serverUrl: String? = null
        private set

    fun start(): String? {
        if (running.get()) return serverUrl
        val ip = findLanIpv4Address() ?: return null
        val socket = try {
            ServerSocket(8092)
        } catch (_: Exception) {
            try {
                ServerSocket(0)
            } catch (e: Exception) {
                Log.e(TAG, "Unable to open web config server socket", e)
                return null
            }
        }
        serverSocket = socket
        running.set(true)
        serverUrl = "http://$ip:${socket.localPort}"

        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = socket.accept()
                    Thread({ handleClient(client) }, "ScreensaverWebClient").apply {
                        isDaemon = true
                        start()
                    }
                } catch (_: Exception) {
                    if (running.get()) {
                        running.set(false)
                    }
                }
            }
        }, "ScreensaverWebAccept").apply {
            isDaemon = true
            start()
        }
        return serverUrl
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
        serverUrl = null
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            try {
                sock.soTimeout = 10_000
                val input = BufferedInputStream(sock.getInputStream())
                val headerBytes = ArrayList<Byte>(1024)
                var prev3 = -1
                var prev2 = -1
                var prev1 = -1
                while (headerBytes.size < 16 * 1024) {
                    val b = input.read()
                    if (b == -1) break
                    headerBytes.add(b.toByte())
                    if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                        break
                    }
                    prev3 = prev2
                    prev2 = prev1
                    prev1 = b
                }
                val headerText = headerBytes.toByteArray().toString(Charsets.UTF_8)
                val lines = headerText.split("\r\n")
                val requestLine = lines.firstOrNull().orEmpty()
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0).orEmpty()
                val path = parts.getOrNull(1).orEmpty().substringBefore('?')

                var contentLength = 0
                for (line in lines.drop(1)) {
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                }

                val out = sock.getOutputStream()
                if (method == "POST" && path == "/save") {
                    val safeLen = contentLength.coerceIn(0, 8192)
                    val bodyBuf = ByteArray(safeLen)
                    var readTotal = 0
                    while (readTotal < safeLen) {
                        val r = input.read(bodyBuf, readTotal, safeLen - readTotal)
                        if (r <= 0) break
                        readTotal += r
                    }
                    val body = String(bodyBuf, 0, readTotal, Charsets.UTF_8)
                    val rawUrl = body.split("&")
                        .firstOrNull { it.startsWith("url=") }
                        ?.substringAfter("url=")
                        ?.let { URLDecoder.decode(it, "UTF-8") }
                        ?.trim()
                        .orEmpty()

                    if (GooglePhotosAlbumSync.isValidGooglePhotosUrl(rawUrl)) {
                        onAlbumUrlReceived(rawUrl)
                        val title = if (isEnglish) "Album Link Sent" else "Albüm Linki Gönderildi"
                        val msg = if (isEnglish) {
                            "Your TV received the Google Photos album link and is syncing it now."
                        } else {
                            "Google Fotoğraflar albüm linki TV'ye gönderildi ve şimdi eşitleniyor."
                        }
                        sendHtml(out, "200 OK", buildHtmlPage(title, msg, isSuccess = true))
                    } else {
                        val title = if (isEnglish) "Invalid Link" else "Geçersiz Link"
                        val msg = if (isEnglish) {
                            "Please enter a valid Google Photos shared album link (https://photos.app.goo.gl/... or https://photos.google.com/share/...)."
                        } else {
                            "Lütfen geçerli bir Google Fotoğraflar paylaşılan albüm linki girin (https://photos.app.goo.gl/... veya https://photos.google.com/share/...)."
                        }
                        sendHtml(out, "400 Bad Request", buildHtmlPage(title, msg, isError = true))
                    }
                } else {
                    sendHtml(out, "200 OK", buildFormPage())
                }
            } catch (e: Exception) {
                Log.w(TAG, "Web config client error: ${e.message}")
            }
        }
    }

    private fun sendHtml(out: OutputStream, status: String, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $status\r\n" +
            "Content-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun buildFormPage(): String {
        val title = if (isEnglish) "Dizdar Screensaver" else "Dizdar Ekran Koruyucu"
        val desc = if (isEnglish) {
            "Paste your Google Photos shared album link below to send it to your TV."
        } else {
            "Google Fotoğraflar paylaşılan albüm linkini aşağıya yapıştırıp TV'ye gönderin."
        }
        val btn = if (isEnglish) "Send to TV" else "TV'ye Gönder"
        return """
            <!DOCTYPE html>
            <html lang="${if (isEnglish) "en" else "tr"}">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>$title</title>
              <style>
                body{margin:0;background:#070B14;color:#F8FAFC;font-family:-apple-system,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;min-height:100vh;padding:20px;box-sizing:border-box}
                .card{background:#111827;border:1px solid #1E293B;border-radius:16px;padding:24px;max-width:460px;width:100%}
                h1{font-size:20px;margin:0 0 8px;color:#00E5FF}
                p{font-size:14px;color:#94A3B8;line-height:1.5;margin:0 0 18px}
                input[type=url]{width:100%;padding:12px 14px;border-radius:10px;border:1px solid #334155;background:#0B1120;color:#fff;font-size:15px;box-sizing:border-box;margin-bottom:14px}
                button{width:100%;padding:13px;border:none;border-radius:10px;background:#00E5FF;color:#05070A;font-size:16px;font-weight:700;cursor:pointer}
              </style>
            </head>
            <body>
              <div class="card">
                <h1>$title</h1>
                <p>$desc</p>
                <form method="POST" action="/save">
                  <input type="url" name="url" placeholder="https://photos.app.goo.gl/..." required autofocus/>
                  <button type="submit">$btn</button>
                </form>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun buildHtmlPage(
        title: String,
        message: String,
        isSuccess: Boolean = false,
        isError: Boolean = false
    ): String {
        val color = when {
            isSuccess -> "#22C55E"
            isError -> "#EF4444"
            else -> "#00E5FF"
        }
        val backText = if (isEnglish) "Back" else "Geri Dön"
        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>$title</title>
              <style>
                body{margin:0;background:#070B14;color:#F8FAFC;font-family:-apple-system,Segoe UI,Roboto,sans-serif;display:flex;align-items:center;justify-content:center;min-height:100vh;padding:20px;box-sizing:border-box}
                .card{background:#111827;border:1px solid $color;border-radius:16px;padding:24px;max-width:460px;width:100%;text-align:center}
                h1{font-size:20px;margin:0 0 10px;color:$color}
                p{font-size:14px;color:#CBD5E1;line-height:1.5;margin:0 0 18px}
                a{display:inline-block;padding:10px 20px;border-radius:8px;background:#1E293B;color:#fff;text-decoration:none;font-weight:600}
              </style>
            </head>
            <body>
              <div class="card">
                <h1>$title</h1>
                <p>$message</p>
                <a href="/">$backText</a>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun findLanIpv4Address(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { addr ->
                    addr is Inet4Address && !addr.isLoopbackAddress && isPrivateLanIp(addr.hostAddress.orEmpty())
                }
                ?.hostAddress
        } catch (_: Exception) {
            null
        }
    }

    private fun isPrivateLanIp(ip: String): Boolean {
        if (ip.startsWith("192.168.") || ip.startsWith("10.")) return true
        if (ip.startsWith("172.")) {
            val second = ip.split(".").getOrNull(1)?.toIntOrNull() ?: return false
            return second in 16..31
        }
        return false
    }

    companion object {
        private const val TAG = "DizdarScreensaver"
    }
}
