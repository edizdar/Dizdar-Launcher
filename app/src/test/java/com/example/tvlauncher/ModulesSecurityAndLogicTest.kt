package com.example.tvlauncher

import com.example.tvlauncher.browser.BrowserDownloader
import com.example.tvlauncher.browser.StreamSniffer
import com.example.tvlauncher.files.FileOperationsHelper
import com.example.tvlauncher.files.LocalFtpServer
import com.example.tvlauncher.files.LocalWifiFileServer
import com.example.tvlauncher.files.PureQrEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModulesSecurityAndLogicTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    // --- FileOperationsHelper: Zip Slip, Zip Bomb, Trash Unique IDs & Restore Guard ---

    @Test
    fun unzipFile_blocksZipSlipTraversal_andCleansUpOutputDir() {
        val destDir = tempFolder.newFolder("unzip_dest")
        val maliciousZip = tempFolder.newFile("evil.zip")
        ZipOutputStream(FileOutputStream(maliciousZip)).use { zos ->
            zos.putNextEntry(ZipEntry("safe.txt"))
            zos.write("hello".toByteArray())
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("../../escaped.txt"))
            zos.write("pwned".toByteArray())
            zos.closeEntry()
        }

        val result = FileOperationsHelper.unzipFile(maliciousZip, destDir)
        assertTrue("Expected Zip Slip to fail", result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertFalse("Escaped file must not exist", File(tempFolder.root, "escaped.txt").exists())
        assertFalse("Partially extracted directory must be cleaned up", File(destDir, "evil").exists())
    }

    @Test
    fun unzipFile_blocksZipBombByMaxBytesAndEntryLimit() {
        val destDir = tempFolder.newFolder("bomb_dest")
        val bombZip = tempFolder.newFile("bomb.zip")
        ZipOutputStream(FileOutputStream(bombZip)).use { zos ->
            zos.putNextEntry(ZipEntry("large.bin"))
            val chunk = ByteArray(1024) { 'A'.code.toByte() }
            repeat(64) { zos.write(chunk) } // 64 KB uncompressed
            zos.closeEntry()
        }

        // Enforce 16 KB cap -> must fail and clean up
        val bytesResult = FileOperationsHelper.unzipFile(
            zipFile = bombZip,
            destDir = destDir,
            maxEntries = 100,
            maxUncompressedBytes = 16 * 1024L
        )
        assertTrue("Expected uncompressed byte limit failure", bytesResult.isFailure)
        assertTrue(bytesResult.exceptionOrNull() is SecurityException)
        assertFalse(File(destDir, "bomb").exists())

        // Entry count cap test
        val manyZip = tempFolder.newFile("many.zip")
        ZipOutputStream(FileOutputStream(manyZip)).use { zos ->
            for (i in 1..15) {
                zos.putNextEntry(ZipEntry("f$i.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }
        val entriesResult = FileOperationsHelper.unzipFile(
            zipFile = manyZip,
            destDir = destDir,
            maxEntries = 10,
            maxUncompressedBytes = 1024 * 1024L
        )
        assertTrue("Expected max entries failure", entriesResult.isFailure)
        assertTrue(entriesResult.exceptionOrNull() is SecurityException)
        assertFalse(File(destDir, "many").exists())
    }

    @Test
    fun trashUniqueNames_neverCollideWithinSameMillisecond() {
        val names = (1..200).map { FileOperationsHelper.generateTrashUniqueName("IMG_001.jpg") }.toSet()
        assertEquals("All generated trash names must be unique", 200, names.size)
    }

    @Test
    fun trashRestorePathGuard_rejectsPathsOutsideAllowedRootsOrInsideTrash() {
        val root = tempFolder.newFolder("storage_root")
        val trashDir = File(root, ".DizdarTrash").apply { mkdirs() }
        val outside = File(tempFolder.root, "outside_secret.txt")
        val insideTrash = File(trashDir, ".meta.json")
        val validTarget = File(root, "Download/photo.jpg")

        assertFalse(FileOperationsHelper.isPathInsideAllowedRoots(outside, listOf(root), trashDir))
        assertFalse(FileOperationsHelper.isPathInsideAllowedRoots(insideTrash, listOf(root), trashDir))
        assertTrue(FileOperationsHelper.isPathInsideAllowedRoots(validTarget, listOf(root), trashDir))
    }

    // --- LocalWifiFileServer: Path Traversal, Hidden Dot-Files, Filename Sanitization, Auth & HTML Escaping ---

    @Test
    fun wifiServer_pathSafetyBlocksTraversalAndHiddenDotSegments() {
        val root = tempFolder.newFolder("wifi_root")
        val sub = File(root, "Movies").apply { mkdirs() }
        val goodFile = File(sub, "clip.mp4")
        val hiddenDir = File(root, ".DizdarTrash")
        val hiddenFile = File(hiddenDir, ".meta.json")
        val escaped = File(root, "../outside.txt")

        assertTrue(LocalWifiFileServer.isPathSafeForRoots(root, listOf(root)))
        assertTrue(LocalWifiFileServer.isPathSafeForRoots(goodFile, listOf(root)))
        assertFalse(LocalWifiFileServer.isPathSafeForRoots(hiddenDir, listOf(root)))
        assertFalse(LocalWifiFileServer.isPathSafeForRoots(hiddenFile, listOf(root)))
        assertFalse(LocalWifiFileServer.isPathSafeForRoots(escaped, listOf(root)))
    }

    @Test
    fun wifiServer_uploadFileNameSanitizer_andAuthHelpers() {
        assertNull(LocalWifiFileServer.sanitizeUploadFileName(".."))
        assertNull(LocalWifiFileServer.sanitizeUploadFileName("."))
        assertNull(LocalWifiFileServer.sanitizeUploadFileName(".meta.json"))
        assertNull(LocalWifiFileServer.sanitizeUploadFileName("   "))
        assertEquals("app.apk", LocalWifiFileServer.sanitizeUploadFileName("../../evil/app.apk"))

        val pin1 = LocalWifiFileServer.generateSixDigitPin()
        assertEquals(6, pin1.length)
        assertTrue(pin1.all { it.isDigit() })
        assertTrue(LocalWifiFileServer.constantTimeEquals(pin1, pin1))
        assertFalse(LocalWifiFileServer.constantTimeEquals(pin1, "000000_wrong"))
        assertFalse(LocalWifiFileServer.constantTimeEquals("", ""))

        val escaped = LocalWifiFileServer.escapeHtml("""<script>"alert('x')&"</script>""")
        assertFalse(escaped.contains("<"))
        assertFalse(escaped.contains(">"))
        assertFalse(escaped.contains("\""))
        assertFalse(escaped.contains("'"))
    }

    // --- LocalFtpServer: Safe Path Resolution & LIST Flag Stripping ---

    @Test
    fun ftpServer_resolveSafePath_rejectsTraversalAndHiddenDotPaths() {
        val root = tempFolder.newFolder("ftp_root")
        val sub = File(root, "Downloads").apply { mkdirs() }

        assertNull("Traversal above root must return null, never rootDir", LocalFtpServer.resolveSafePath(root, sub, "../../etc/passwd"))
        assertNull("Hidden dot-dir must be rejected", LocalFtpServer.resolveSafePath(root, root, ".DizdarTrash/.meta.json"))
        assertNull("Null byte must be rejected", LocalFtpServer.resolveSafePath(root, root, "file.txt\u0000.jpg"))

        val valid = LocalFtpServer.resolveSafePath(root, root, "/Downloads/test.apk")
        assertNotNull(valid)
        assertEquals(File(sub, "test.apk").canonicalFile, valid)

        assertEquals("/Downloads", LocalFtpServer.stripListFlags("-la /Downloads"))
        assertEquals("", LocalFtpServer.stripListFlags("-al"))
    }

    // --- StreamSniffer & BrowserDownloader: URL Classification, Ad Host Matching, Normalization ---

    @Test
    fun streamSniffer_blocksOnlyAdHosts_notSearchQueries() {
        assertTrue(StreamSniffer.isBlockedAdUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(StreamSniffer.isBlockedAdUrl("https://doubleclick.net/track"))
        assertFalse(
            "Google search mentioning ad network must NOT be blocked",
            StreamSniffer.isBlockedAdUrl("https://www.google.com/search?q=taboola.com+news")
        )
        assertFalse(
            "Article mentioning ad keyword in path must NOT be blocked",
            StreamSniffer.isBlockedAdUrl("https://example.com/blog/about-exoclick")
        )
    }

    @Test
    fun streamSniffer_classifiesOnlyRealMediaPaths_andRejectsDangerousSchemes() {
        assertEquals("HLS (M3U8)", StreamSniffer.classifyStreamUrl("https://cdn.example.com/live/master.m3u8?token=abc"))
        assertEquals("MP4 Video", StreamSniffer.classifyStreamUrl("https://cdn.example.com/video/movie.mp4"))
        assertEquals("DASH (MPD)", StreamSniffer.classifyStreamUrl("https://cdn.example.com/stream/manifest.mpd"))
        assertNull("Analytics beacon mentioning master.m3u8 in query must NOT match", StreamSniffer.classifyStreamUrl("https://analytics.example.com/ping?ref=master.m3u8"))
        assertNull("TypeScript .ts file must NOT match", StreamSniffer.classifyStreamUrl("https://stream-site.com/app/main.ts"))
        assertNull("javascript: scheme must NOT match", StreamSniffer.classifyStreamUrl("javascript:alert('master.m3u8')"))

        assertFalse(StreamSniffer.isSafeHttpUrl("file:///etc/passwd"))
        assertFalse(StreamSniffer.isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(StreamSniffer.isSafeHttpUrl("content://com.example.tvlauncher.fileprovider/root/x"))
        assertTrue(StreamSniffer.isSafeHttpUrl("https://example.com/path"))

        val normalizedJs = StreamSniffer.normalizeInputToUrl("javascript:alert(1)")
        assertTrue("Dangerous scheme should fall back to Google search", normalizedJs.startsWith("https://www.google.com/search?q="))

        assertEquals("download.apk", BrowserDownloader.sanitizeFileName(".."))
        assertEquals("download.apk", BrowserDownloader.sanitizeFileName("."))
        assertEquals("app_v2.apk", BrowserDownloader.sanitizeFileName("/evil/path/app_v2.apk"))
    }

    @Test
    fun streamSniffer_parseM3uContent_supportsCaseInsensitiveSchemesAndGroups() {
        val m3u = """
            #EXTM3U
            #EXTINF:-1 group-title="Sports",Channel One
            HTTP://stream.example.com/ch1.m3u8
            #EXTINF:-1 group-title="News",Channel Two
            HTTPS://stream.example.com/ch2.m3u8
        """.trimIndent()
        val channels = StreamSniffer.parseM3uContent(m3u)
        assertEquals(2, channels.size)
        assertEquals("Channel One", channels[0].name)
        assertEquals("Sports", channels[0].group)
        assertEquals("HTTP://stream.example.com/ch1.m3u8", channels[0].url)
        assertEquals("Channel Two", channels[1].name)
        assertEquals("News", channels[1].group)
    }

    @Test
    fun pureQrEncoder_generatesValidSquareMatrix() {
        val matrix = PureQrEncoder.encode("http://192.168.1.100:8080/?pin=482913")
        assertEquals(29, matrix.size)
        assertEquals(29, matrix[0].size)
        // Top-left finder outer corner (0,0) must be dark, separator (0,7) must be light
        assertTrue(matrix[0][0])
        assertFalse(matrix[0][7])
        // Dark module at (size - 8, 8) must always be dark per ISO 18004
        assertTrue(matrix[matrix.size - 8][8])
        assertNotEquals(matrix[0][0], matrix[0][7])
    }
}
