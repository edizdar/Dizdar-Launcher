package com.example.tvlauncher.files

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Lightweight zero-dependency FTP server (Passive mode) for Windows Explorer, FileZilla, and mobile FTP clients.
 * Hardened with:
 * - LAN IPv4 binding (never 0.0.0.0)
 * - Mandatory per-session credentials (USER `dizdar` + random 6-digit PASS) enforced before all file commands
 * - Peer IP verification on PASV data sockets + data socket timeout
 * - Bounded thread pool, bounded command line reader, and full active socket cleanup on stop()
 * - Strict path traversal & hidden dot-file rejection (never silently falls back to root)
 * - Safe DELE (single file only) and RMD (empty directory only) — never deleteRecursively()
 * - Atomic STOR via temp file + non-colliding rename & non-overwriting RNTO
 */
class LocalFtpServer(
    private val rootDir: File,
    private val onFilesChanged: () -> Unit
) {
    private var controlServer: ServerSocket? = null
    private var executor: ExecutorService? = null
    private val activeControlSockets: MutableSet<Socket> = Collections.newSetFromMap(ConcurrentHashMap())
    private val activeDataSockets: MutableSet<Socket> = Collections.newSetFromMap(ConcurrentHashMap())
    private val activePasvServers: MutableSet<ServerSocket> = Collections.newSetFromMap(ConcurrentHashMap())

    @Volatile
    private var running = false

    @Volatile
    private var boundIp: String = "127.0.0.1"

    var port: Int = 2121
        private set

    var sessionPin: String = ""
        private set

    val username: String
        get() = FTP_USERNAME

    fun start(): String? {
        if (running) return "ftp://$boundIp:$port"
        val ip = LocalWifiFileServer.getLocalIp()
        val bindAddr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        val pin = LocalWifiFileServer.generateSixDigitPin()

        for (p in listOf(2121, 2122, 2221)) {
            try {
                val ss = ServerSocket(p, 16, bindAddr)
                controlServer = ss
                boundIp = ip
                port = p
                sessionPin = pin
                running = true
                val pool = Executors.newFixedThreadPool(MAX_WORKERS)
                executor = pool
                pool.execute { acceptLoop() }
                return "ftp://$boundIp:$port"
            } catch (_: Exception) {}
        }
        return null
    }

    fun stop() {
        running = false
        try { controlServer?.close() } catch (_: Exception) {}
        controlServer = null
        for (ps in activePasvServers.toList()) {
            try { ps.close() } catch (_: Exception) {}
        }
        activePasvServers.clear()
        for (ds in activeDataSockets.toList()) {
            try { ds.close() } catch (_: Exception) {}
        }
        activeDataSockets.clear()
        for (cs in activeControlSockets.toList()) {
            try { cs.close() } catch (_: Exception) {}
        }
        activeControlSockets.clear()
        try { executor?.shutdownNow() } catch (_: Exception) {}
        executor = null
        sessionPin = ""
    }

    private fun acceptLoop() {
        while (running) {
            try {
                val client = controlServer?.accept() ?: break
                activeControlSockets.add(client)
                try {
                    executor?.execute { handleSession(client) }
                } catch (_: Exception) {
                    activeControlSockets.remove(client)
                    try { client.close() } catch (_: Exception) {}
                }
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun closePasv(ps: ServerSocket?) {
        if (ps != null) {
            activePasvServers.remove(ps)
            try { ps.close() } catch (_: Exception) {}
        }
    }

    private fun acceptVerifiedDataSocket(ps: ServerSocket, controlPeer: InetAddress): Socket? {
        ps.soTimeout = 15_000
        val dataSock = ps.accept()
        if (dataSock.inetAddress != controlPeer) {
            try { dataSock.close() } catch (_: Exception) {}
            return null
        }
        dataSock.soTimeout = 30_000
        activeDataSockets.add(dataSock)
        return dataSock
    }

    private fun handleSession(socket: Socket) {
        var pasvServer: ServerSocket? = null
        var currentDir = rootDir
        var renameFrom: File? = null
        var pendingUser: String? = null
        var authenticated = false

        try {
            socket.use { sock ->
                sock.soTimeout = 60_000
                val inp = sock.getInputStream()
                val writer = PrintWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8), true)

                fun send(msg: String) {
                    writer.print("$msg\r\n")
                    writer.flush()
                }

                send("220 Dizdar Dosya FTP Server Ready (Auth Required)")

                while (running) {
                    val line = readLineBounded(inp, MAX_CMD_BYTES) ?: break
                    if (line == LINE_TOO_LONG_SENTINEL) {
                        send("500 Command line too long")
                        break
                    }
                    val spaceIdx = line.indexOf(' ')
                    val cmd = (if (spaceIdx > 0) line.substring(0, spaceIdx) else line).uppercase(Locale.US)
                    val arg = if (spaceIdx > 0) line.substring(spaceIdx + 1).trim() else ""

                    // Enforce authentication before any file/session command
                    if (!authenticated && cmd !in PRE_AUTH_COMMANDS) {
                        send("530 Please login with USER and PASS")
                        continue
                    }

                    when (cmd) {
                        "USER" -> {
                            authenticated = false
                            if (arg.equals(FTP_USERNAME, ignoreCase = true)) {
                                pendingUser = arg
                                send("331 Password required for $FTP_USERNAME")
                            } else {
                                pendingUser = null
                                Thread.sleep(250)
                                send("530 Invalid username")
                            }
                        }
                        "PASS" -> {
                            val ok = pendingUser != null && LocalWifiFileServer.constantTimeEquals(arg, sessionPin)
                            if (ok) {
                                authenticated = true
                                send("230 Login successful")
                            } else {
                                authenticated = false
                                Thread.sleep(400)
                                send("530 Login incorrect")
                            }
                        }
                        "SYST" -> send("215 UNIX Type: L8")
                        "FEAT" -> send("211-Features:\r\n UTF8\r\n SIZE\r\n PASV\r\n211 End")
                        "OPTS" -> send("200 OK")
                        "TYPE" -> send("200 Type set")
                        "NOOP" -> send("200 OK")
                        "PWD", "XPWD" -> {
                            val rel = toVirtualPath(currentDir)
                            send("257 \"$rel\" is current directory")
                        }
                        "CWD" -> {
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            if (target != null && target.exists() && target.isDirectory) {
                                currentDir = target
                                send("250 Directory changed")
                            } else {
                                send("550 Directory not found or access denied")
                            }
                        }
                        "CDUP" -> {
                            val parent = currentDir.parentFile
                            if (parent != null && isInsideRoot(rootDir, parent)) {
                                currentDir = parent
                            }
                            send("250 OK")
                        }
                        "PASV" -> {
                            closePasv(pasvServer)
                            pasvServer = null
                            val bindAddr = runCatching { InetAddress.getByName(boundIp) }.getOrNull()
                            val ipParts = boundIp.split(".")
                            if (bindAddr == null || ipParts.size != 4) {
                                send("425 Can't open passive connection")
                            } else {
                                val created = ServerSocket(0, 1, bindAddr)
                                pasvServer = created
                                activePasvServers.add(created)
                                val p = created.localPort
                                val p1 = p / 256
                                val p2 = p % 256
                                send("227 Entering Passive Mode (${ipParts[0]},${ipParts[1]},${ipParts[2]},${ipParts[3]},$p1,$p2)")
                            }
                        }
                        "LIST", "NLST" -> {
                            val ps = pasvServer
                            if (ps == null) {
                                send("425 Use PASV first")
                            } else {
                                val pathArg = stripListFlags(arg)
                                val targetDir = if (pathArg.isNotBlank()) {
                                    resolveSafePath(rootDir, currentDir, pathArg)
                                } else {
                                    currentDir
                                }
                                if (targetDir == null || !targetDir.exists()) {
                                    closePasv(ps)
                                    pasvServer = null
                                    send("550 Path not found or access denied")
                                } else {
                                    send("150 Opening data connection")
                                    var dataSock: Socket? = null
                                    try {
                                        dataSock = acceptVerifiedDataSocket(ps, sock.inetAddress)
                                        if (dataSock == null) {
                                            send("425 Data connection peer IP mismatch")
                                        } else {
                                            dataSock.use { ds ->
                                                val out = PrintWriter(OutputStreamWriter(ds.getOutputStream(), Charsets.UTF_8), true)
                                                val list = (targetDir.listFiles() ?: emptyArray())
                                                    .filter { !it.name.startsWith(".") }
                                                    .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() })
                                                val recentFmt = SimpleDateFormat("MMM dd HH:mm", Locale.US)
                                                val olderFmt = SimpleDateFormat("MMM dd  yyyy", Locale.US)
                                                val sixMonthsAgo = System.currentTimeMillis() - 180L * 24L * 60L * 60L * 1000L
                                                for (f in list) {
                                                    if (cmd == "NLST") {
                                                        out.print("${f.name}\r\n")
                                                    } else {
                                                        val perms = if (f.isDirectory) "drwxr-xr-x" else "-rw-r--r--"
                                                        val size = if (f.isDirectory) 0L else f.length()
                                                        val lm = f.lastModified()
                                                        val dt = if (lm < sixMonthsAgo) olderFmt.format(Date(lm)) else recentFmt.format(Date(lm))
                                                        out.print("$perms 1 owner group $size $dt ${f.name}\r\n")
                                                    }
                                                }
                                                out.flush()
                                            }
                                            send("226 Transfer complete")
                                        }
                                    } catch (_: Exception) {
                                        send("426 Connection closed")
                                    } finally {
                                        if (dataSock != null) activeDataSockets.remove(dataSock)
                                        closePasv(ps)
                                        pasvServer = null
                                    }
                                }
                            }
                        }
                        "SIZE" -> {
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            if (target != null && target.exists() && target.isFile) {
                                send("213 ${target.length()}")
                            } else {
                                send("550 Not found")
                            }
                        }
                        "RETR" -> {
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            val ps = pasvServer
                            if (ps == null) {
                                send("425 Use PASV first")
                            } else if (target == null || !target.exists() || !target.isFile) {
                                closePasv(ps)
                                pasvServer = null
                                send("550 File not found or access denied")
                            } else {
                                send("150 Sending ${target.name}")
                                var dataSock: Socket? = null
                                try {
                                    dataSock = acceptVerifiedDataSocket(ps, sock.inetAddress)
                                    if (dataSock == null) {
                                        send("425 Data connection peer IP mismatch")
                                    } else {
                                        dataSock.use { ds ->
                                            FileInputStream(target).use { fis ->
                                                val out = ds.getOutputStream()
                                                val buf = ByteArray(16 * 1024)
                                                var r: Int
                                                while (fis.read(buf).also { r = it } != -1) out.write(buf, 0, r)
                                                out.flush()
                                            }
                                        }
                                        send("226 Transfer complete")
                                    }
                                } catch (_: Exception) {
                                    send("426 Transfer aborted")
                                } finally {
                                    if (dataSock != null) activeDataSockets.remove(dataSock)
                                    closePasv(ps)
                                    pasvServer = null
                                }
                            }
                        }
                        "STOR" -> {
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            val ps = pasvServer
                            if (ps == null) {
                                send("425 Use PASV first")
                            } else if (target == null || isRoot(rootDir, target) || target.isDirectory) {
                                closePasv(ps)
                                pasvServer = null
                                send("550 Invalid target or access denied")
                            } else {
                                val nonCollidingTarget = FileOperationsHelper.resolveNonCollidingTarget(target)
                                send("150 Receiving ${nonCollidingTarget.name}")
                                var dataSock: Socket? = null
                                var tmpFile: File? = null
                                try {
                                    dataSock = acceptVerifiedDataSocket(ps, sock.inetAddress)
                                    if (dataSock == null) {
                                        send("425 Data connection peer IP mismatch")
                                    } else {
                                        nonCollidingTarget.parentFile?.mkdirs()
                                        val tmp = File(
                                            nonCollidingTarget.parentFile ?: rootDir,
                                            ".ftp_upload_${UUID.randomUUID().toString().take(8)}.tmp"
                                        )
                                        tmpFile = tmp
                                        dataSock.use { ds ->
                                            FileOutputStream(tmp).use { fos ->
                                                val dsIn = ds.getInputStream()
                                                val buf = ByteArray(16 * 1024)
                                                var r: Int
                                                while (dsIn.read(buf).also { r = it } != -1) fos.write(buf, 0, r)
                                                fos.flush()
                                            }
                                        }
                                        if (!tmp.renameTo(nonCollidingTarget)) {
                                            tmp.copyTo(nonCollidingTarget, overwrite = false)
                                            tmp.delete()
                                        }
                                        tmpFile = null
                                        onFilesChanged()
                                        send("226 Upload complete")
                                    }
                                } catch (_: Exception) {
                                    tmpFile?.delete()
                                    send("426 Upload failed")
                                } finally {
                                    tmpFile?.delete()
                                    if (dataSock != null) activeDataSockets.remove(dataSock)
                                    closePasv(ps)
                                    pasvServer = null
                                }
                            }
                        }
                        "MKD", "XMKD" -> {
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            if (target != null && !isRoot(rootDir, target) && !target.exists() && target.mkdirs()) {
                                onFilesChanged()
                                send("257 \"${toVirtualPath(target)}\" created")
                            } else {
                                send("550 Could not create directory")
                            }
                        }
                        "DELE" -> {
                            // Strictly delete single non-directory file only (never deleteRecursively)
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            if (target != null && !isRoot(rootDir, target) && target.exists() && target.isFile && target.delete()) {
                                onFilesChanged()
                                send("250 File deleted")
                            } else {
                                send("550 Delete failed (files only)")
                            }
                        }
                        "RMD", "XRMD" -> {
                            // Strictly delete empty directory only (never deleteRecursively)
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            val isEmptyDir = target != null && target.isDirectory && (target.list()?.isEmpty() == true)
                            if (target != null && !isRoot(rootDir, target) && isEmptyDir && target.delete()) {
                                onFilesChanged()
                                send("250 Directory removed")
                            } else {
                                send("550 Remove directory failed (must be empty)")
                            }
                        }
                        "RNFR" -> {
                            val target = resolveSafePath(rootDir, currentDir, arg)
                            if (target != null && !isRoot(rootDir, target) && target.exists()) {
                                renameFrom = target
                                send("350 Ready for RNTO")
                            } else {
                                send("550 Not found or access denied")
                            }
                        }
                        "RNTO" -> {
                            val src = renameFrom
                            renameFrom = null
                            val dest = resolveSafePath(rootDir, currentDir, arg)
                            val srcCanon = runCatching { src?.canonicalPath }.getOrNull()
                            val destCanon = runCatching { dest?.canonicalPath }.getOrNull()
                            val movesIntoSelf = srcCanon != null && destCanon != null &&
                                (destCanon == srcCanon || destCanon.startsWith(srcCanon + File.separator))
                            if (src == null || dest == null || isRoot(rootDir, dest) || movesIntoSelf) {
                                send("550 Invalid rename target")
                            } else if (dest.exists()) {
                                send("550 Target already exists")
                            } else if (src.renameTo(dest)) {
                                onFilesChanged()
                                send("250 Renamed")
                            } else {
                                send("550 Rename failed")
                            }
                        }
                        "QUIT" -> {
                            send("221 Goodbye")
                            break
                        }
                        else -> send("502 Command not implemented")
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            closePasv(pasvServer)
            activeControlSockets.remove(socket)
        }
    }

    private fun toVirtualPath(dir: File): String {
        val rootPath = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val curPath = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        return if (curPath == rootPath) {
            "/"
        } else if (curPath.startsWith(rootPath + File.separator)) {
            curPath.removePrefix(rootPath).ifBlank { "/" }
        } else "/"
    }

    private fun readLineBounded(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream(128)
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

    companion object {
        const val FTP_USERNAME = "dizdar"
        private const val MAX_WORKERS = 8
        private const val MAX_CMD_BYTES = 4 * 1024
        private const val LINE_TOO_LONG_SENTINEL = "\u0000__FTP_LINE_TOO_LONG__\u0000"
        private val PRE_AUTH_COMMANDS = setOf("USER", "PASS", "QUIT", "SYST", "FEAT", "OPTS", "NOOP")

        fun isRoot(rootDir: File, file: File): Boolean {
            val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
            val fileCanon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            return fileCanon == rootCanon
        }

        fun isInsideRoot(rootDir: File, file: File): Boolean {
            val rootCanon = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
            val fileCanon = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            return fileCanon == rootCanon || fileCanon.startsWith(rootCanon + File.separator)
        }

        /**
         * Resolves [arg] relative to [currentDir] (or [rootDir] if leading `/`).
         * Returns `null` on traversal outside [rootDir], null bytes, or any hidden dot-segment
         * relative to [rootDir] (e.g. `.DizdarTrash`). Never silently falls back to [rootDir].
         */
        fun resolveSafePath(rootDir: File, currentDir: File, arg: String): File? {
            if (arg.contains('\u0000')) return null
            val clean = arg.trim()
            if (clean.isEmpty()) return currentDir
            val rawFile = if (clean.startsWith("/")) {
                File(rootDir, clean.removePrefix("/"))
            } else {
                File(currentDir, clean)
            }
            val candidate = runCatching { rawFile.canonicalFile }.getOrNull() ?: return null
            val rootCanon = runCatching { rootDir.canonicalPath }.getOrNull() ?: return null
            val candCanon = candidate.path
            if (candCanon != rootCanon && !candCanon.startsWith(rootCanon + File.separator)) {
                return null
            }
            if (candCanon != rootCanon) {
                val rel = candCanon.removePrefix(rootCanon + File.separator)
                if (rel.split(File.separatorChar).any { it.startsWith(".") }) {
                    return null
                }
            }
            return candidate
        }

        fun stripListFlags(arg: String): String {
            val trimmed = arg.trim()
            if (trimmed.isEmpty()) return ""
            val tokens = trimmed.split(Regex("\\s+"))
            val remaining = tokens.dropWhile { it.startsWith("-") }
            return remaining.joinToString(" ")
        }
    }
}
