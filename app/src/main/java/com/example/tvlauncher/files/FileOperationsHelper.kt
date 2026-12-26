package com.example.tvlauncher.files

import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipInputStream

data class TrashEntry(
    val trashFile: File,
    val originalPath: String,
    val originalName: String
)

data class StorageCategoryStat(
    val id: String,
    val label: String,
    val icon: String,
    val fileCount: Int,
    val totalBytes: Long
)

data class StorageAnalysisReport(
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
    val scannedFilesCount: Int,
    val scannedTotalBytes: Long,
    val categories: List<StorageCategoryStat>,
    val largestFiles: List<File>
)

object FileOperationsHelper {

    const val MAX_ZIP_ENTRIES = 5_000
    const val MAX_ZIP_UNCOMPRESSED_BYTES = 2L * 1024L * 1024L * 1024L // 2 GB

    private val trashSeq = AtomicLong(0L)

    private fun getTrashDir(rootOverride: File? = null): File {
        val root = rootOverride ?: Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0")
        return File(root, ".DizdarTrash").apply { if (!exists()) mkdirs() }
    }

    private fun getTrashMetaFile(rootOverride: File? = null): File = File(getTrashDir(rootOverride), ".meta.json")

    @Synchronized
    private fun loadTrashMeta(rootOverride: File? = null): JSONObject {
        val meta = getTrashMetaFile(rootOverride)
        return try {
            if (meta.exists()) JSONObject(meta.readText()) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }

    @Synchronized
    private fun saveTrashMeta(json: JSONObject, rootOverride: File? = null) {
        try {
            getTrashMetaFile(rootOverride).writeText(json.toString())
        } catch (_: Exception) {}
    }

    fun isSymlink(file: File): Boolean {
        return try {
            val parentCanon = file.parentFile?.canonicalFile ?: return false
            val fileInCanonDir = File(parentCanon, file.name)
            fileInCanonDir.canonicalFile != fileInCanonDir.absoluteFile
        } catch (_: Exception) {
            false
        }
    }

    fun generateTrashUniqueName(originalName: String): String {
        val clean = originalName.replace('/', '_').replace('\\', '_').ifBlank { "item" }
        val id = "${System.currentTimeMillis()}_${trashSeq.incrementAndGet()}_${UUID.randomUUID().toString().take(8)}"
        return "${id}_$clean"
    }

    @Synchronized
    fun moveToTrash(file: File, trashRootOverride: File? = null): Boolean {
        return try {
            if (!file.exists() || isSymlink(file)) return false
            val trashDir = getTrashDir(trashRootOverride)
            val fileCanon = file.canonicalPath
            val trashCanon = trashDir.canonicalPath
            if (fileCanon == trashCanon || fileCanon.startsWith(trashCanon + File.separator)) {
                return false
            }
            val uniqueName = generateTrashUniqueName(file.name)
            val dest = File(trashDir, uniqueName)
            val moved = if (file.renameTo(dest)) {
                true
            } else {
                val copied = copySkippingSymlinks(file, dest)
                if (copied) {
                    val deleted = file.deleteRecursively()
                    if (!deleted) {
                        dest.deleteRecursively()
                        false
                    } else {
                        true
                    }
                } else {
                    dest.deleteRecursively()
                    false
                }
            }
            if (moved) {
                val meta = loadTrashMeta(trashRootOverride)
                meta.put(uniqueName, file.absolutePath)
                saveTrashMeta(meta, trashRootOverride)
            }
            moved
        } catch (_: Exception) {
            false
        }
    }

    fun copySkippingSymlinks(src: File, dest: File): Boolean {
        return try {
            if (!src.exists() || isSymlink(src)) return false
            if (src.isDirectory) {
                if (!dest.exists() && !dest.mkdirs()) return false
                val children = src.listFiles() ?: return true
                for (child in children) {
                    if (isSymlink(child)) continue
                    if (!copySkippingSymlinks(child, File(dest, child.name))) return false
                }
                true
            } else {
                dest.parentFile?.mkdirs()
                FileInputStream(src).use { inp ->
                    FileOutputStream(dest).use { out ->
                        val buf = ByteArray(32 * 1024)
                        var r: Int
                        while (inp.read(buf).also { r = it } != -1) {
                            out.write(buf, 0, r)
                        }
                        out.flush()
                    }
                }
                dest.exists() && dest.length() == src.length()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun listTrash(trashRootOverride: File? = null): List<TrashEntry> {
        val trashDir = getTrashDir(trashRootOverride)
        val meta = loadTrashMeta(trashRootOverride)
        return (trashDir.listFiles() ?: emptyArray())
            .filter { it.name != ".meta.json" }
            .sortedByDescending { it.lastModified() }
            .map { f ->
                val origPath = meta.optString(f.name, "")
                val origName = if (origPath.isNotBlank()) {
                    File(origPath).name
                } else {
                    // Format: <ts>_<seq>_<uuid8>_<originalName>
                    f.name.split('_', limit = 4).lastOrNull()?.ifBlank { f.name } ?: f.name
                }
                TrashEntry(trashFile = f, originalPath = origPath, originalName = origName)
            }
    }

    fun resolveNonCollidingTarget(desired: File): File {
        if (!desired.exists()) return desired
        val parent = desired.parentFile ?: return desired
        val base = desired.nameWithoutExtension
        val ext = desired.extension
        for (i in 1..999) {
            val candidateName = if (ext.isNotBlank()) "$base ($i).$ext" else "$base ($i)"
            val candidate = File(parent, candidateName)
            if (!candidate.exists()) return candidate
        }
        return File(parent, "${System.currentTimeMillis()}_${desired.name}")
    }

    fun isPathInsideAllowedRoots(candidate: File, allowedRoots: List<File>, trashDir: File): Boolean {
        val canon = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
        val trashCanon = runCatching { trashDir.canonicalPath }.getOrNull()
        if (trashCanon != null && (canon == trashCanon || canon.startsWith(trashCanon + File.separator))) {
            return false
        }
        return allowedRoots.any { root ->
            val rootCanon = runCatching { root.canonicalPath }.getOrNull() ?: return@any false
            canon == rootCanon || canon.startsWith(rootCanon + File.separator)
        }
    }

    @Synchronized
    fun restoreFromTrash(
        entry: TrashEntry,
        allowedRoots: List<File>? = null,
        trashRootOverride: File? = null
    ): Boolean {
        return try {
            if (!entry.trashFile.exists()) return false
            val trashDir = getTrashDir(trashRootOverride)
            val defaultRoot = trashRootOverride ?: Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0")
            val roots = if (!allowedRoots.isNullOrEmpty()) allowedRoots else listOf(defaultRoot)
            val fallbackDir = if (trashRootOverride != null) {
                File(trashRootOverride, "Downloads")
            } else {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: defaultRoot
            }

            val candidate = if (entry.originalPath.isNotBlank()) File(entry.originalPath) else null
            val safeDesired = if (candidate != null && isPathInsideAllowedRoots(candidate, roots, trashDir)) {
                candidate
            } else {
                val safeLeaf = entry.originalName.substringAfterLast('/').substringAfterLast('\\')
                    .takeIf { it.isNotBlank() && it != "." && it != ".." } ?: "restored_item"
                File(fallbackDir, safeLeaf)
            }

            safeDesired.parentFile?.mkdirs()
            val target = resolveNonCollidingTarget(safeDesired)
            val ok = if (entry.trashFile.renameTo(target)) {
                true
            } else {
                val copied = copySkippingSymlinks(entry.trashFile, target)
                if (copied) {
                    val deleted = entry.trashFile.deleteRecursively()
                    if (!deleted) {
                        target.deleteRecursively()
                        false
                    } else {
                        true
                    }
                } else {
                    target.deleteRecursively()
                    false
                }
            }
            if (ok) {
                val meta = loadTrashMeta(trashRootOverride)
                meta.remove(entry.trashFile.name)
                saveTrashMeta(meta, trashRootOverride)
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun deleteFromTrashPermanently(entry: TrashEntry, trashRootOverride: File? = null): Boolean {
        val ok = runCatching { !entry.trashFile.exists() || entry.trashFile.deleteRecursively() }.getOrDefault(false)
        if (ok) {
            val meta = loadTrashMeta(trashRootOverride)
            meta.remove(entry.trashFile.name)
            saveTrashMeta(meta, trashRootOverride)
        }
        return ok
    }

    @Synchronized
    fun emptyTrash(trashRootOverride: File? = null): Int {
        val items = listTrash(trashRootOverride)
        var count = 0
        for (item in items) {
            if (deleteFromTrashPermanently(item, trashRootOverride)) count++
        }
        return count
    }

    fun unzipFile(
        zipFile: File,
        destDir: File,
        maxEntries: Int = MAX_ZIP_ENTRIES,
        maxUncompressedBytes: Long = MAX_ZIP_UNCOMPRESSED_BYTES,
        isActive: () -> Boolean = { true }
    ): Result<File> {
        val cleanBase = zipFile.nameWithoutExtension
            .trim()
            .trimStart('.')
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .takeIf { it.isNotBlank() && it != "." && it != ".." }
            ?: "extracted_archive"
        val outFolder = resolveNonCollidingTarget(File(destDir, cleanBase))
        if (!outFolder.mkdirs() && !outFolder.exists()) {
            return Result.failure(IllegalStateException("Could not create destination folder"))
        }

        return try {
            val canonicalDest = outFolder.canonicalPath + File.separator
            var entryCount = 0
            var totalBytes = 0L

            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                val buf = ByteArray(16 * 1024)
                while (entry != null) {
                    if (!isActive()) {
                        throw InterruptedException("Extraction cancelled")
                    }
                    entryCount++
                    if (entryCount > maxEntries) {
                        throw SecurityException("ZIP archive exceeds maximum entry limit ($maxEntries)")
                    }
                    val entryName = entry.name
                    if (entryName.isBlank() || entryName.contains('\u0000')) {
                        throw SecurityException("Invalid empty ZIP entry name")
                    }
                    val outFile = File(outFolder, entryName)
                    val outCanon = outFile.canonicalPath
                    if (outCanon != outFolder.canonicalPath && !outCanon.startsWith(canonicalDest)) {
                        throw SecurityException("Zip Slip blocked: $entryName")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var len: Int
                            while (zis.read(buf).also { len = it } > 0) {
                                if (!isActive()) {
                                    throw InterruptedException("Extraction cancelled")
                                }
                                totalBytes += len
                                if (totalBytes > maxUncompressedBytes) {
                                    throw SecurityException("ZIP archive exceeds maximum uncompressed size limit")
                                }
                                fos.write(buf, 0, len)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            Result.success(outFolder)
        } catch (e: Exception) {
            // Clean up partially extracted folder on any error or security violation
            runCatching { outFolder.deleteRecursively() }
            Result.failure(e)
        }
    }

    fun getStorageSummary(path: String): String {
        return try {
            val stat = StatFs(path)
            val total = stat.blockCountLong * stat.blockSizeLong
            val avail = stat.availableBlocksLong * stat.blockSizeLong
            val used = (total - avail).coerceAtLeast(0L)
            val gb = 1024.0 * 1024.0 * 1024.0
            String.format(Locale.getDefault(), "%.2f GB / %.2f GB", used / gb, total / gb)
        } catch (_: Exception) {
            ""
        }
    }

    fun scanStorageByExtensions(
        roots: List<File>,
        extensions: Set<String>,
        maxDepth: Int = 6,
        isActive: () -> Boolean = { true }
    ): List<File> {
        val results = mutableListOf<File>()
        val visited = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (!isActive() || results.size >= 500) return
            if (depth > maxDepth || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (!isActive() || results.size >= 500) return
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile && extensions.contains(child.extension.lowercase())) {
                    results.add(child)
                    if (results.size >= 500) return
                }
            }
        }
        for (root in roots) {
            if (!isActive() || results.size >= 500) break
            walk(root, 0)
        }
        return results.sortedByDescending { it.lastModified() }
    }

    fun findLargestFiles(
        roots: List<File>,
        limit: Int = 80,
        isActive: () -> Boolean = { true }
    ): List<File> {
        val all = mutableListOf<File>()
        val visited = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (!isActive()) return
            if (depth > 6 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (!isActive()) return
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile && child.length() > 1024L * 100L) {
                    all.add(child)
                    if (all.size >= 2000) {
                        all.sortByDescending { it.length() }
                        if (all.size > limit) all.subList(limit, all.size).clear()
                    }
                }
            }
        }
        roots.forEach {
            if (isActive()) walk(it, 0)
        }
        return all.sortedByDescending { it.length() }.take(limit)
    }

    fun analyzeStorage(
        roots: List<File>,
        topLimit: Int = 25,
        isEnglish: Boolean = false,
        isActive: () -> Boolean = { true }
    ): StorageAnalysisReport {
        val imgExts = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
        val vidExts = setOf("mp4", "mkv", "avi", "webm", "mov", "m3u8", "m3u", "ts", "flv")
        val musExts = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a")
        val docExts = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "json", "xml")
        val zipExts = setOf("zip", "rar", "7z", "tar", "gz")
        val apkExts = setOf("apk")

        var imgC = 0; var imgB = 0L
        var vidC = 0; var vidB = 0L
        var musC = 0; var musB = 0L
        var docC = 0; var docB = 0L
        var zipC = 0; var zipB = 0L
        var apkC = 0; var apkB = 0L
        var othC = 0; var othB = 0L
        var totalCount = 0
        var totalScanned = 0L

        val largest = mutableListOf<File>()
        val visited = HashSet<String>()

        fun walk(dir: File, depth: Int) {
            if (!isActive()) return
            if (depth > 6 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (!isActive()) return
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile) {
                    val len = child.length().coerceAtLeast(0L)
                    totalCount++
                    totalScanned += len
                    when (child.extension.lowercase()) {
                        in imgExts -> { imgC++; imgB += len }
                        in vidExts -> { vidC++; vidB += len }
                        in musExts -> { musC++; musB += len }
                        in docExts -> { docC++; docB += len }
                        in zipExts -> { zipC++; zipB += len }
                        in apkExts -> { apkC++; apkB += len }
                        else -> { othC++; othB += len }
                    }
                    if (len > 1024L * 100L) {
                        largest.add(child)
                        if (largest.size >= 1000) {
                            largest.sortByDescending { it.length() }
                            if (largest.size > topLimit) largest.subList(topLimit, largest.size).clear()
                        }
                    }
                }
            }
        }

        roots.forEach {
            if (isActive()) walk(it, 0)
        }

        var diskTotal = 0L
        var diskFree = 0L
        val statVisited = HashSet<String>()
        for (r in roots) {
            val canon = runCatching { r.canonicalPath }.getOrNull() ?: continue
            if (!statVisited.add(canon)) continue
            try {
                val st = StatFs(canon)
                diskTotal += st.blockCountLong * st.blockSizeLong
                diskFree += st.availableBlocksLong * st.blockSizeLong
            } catch (_: Exception) {}
        }
        val diskUsed = (diskTotal - diskFree).coerceAtLeast(0L)

        val categories = listOf(
            StorageCategoryStat("images", if (isEnglish) "Images" else "Resimler", "IMG", imgC, imgB),
            StorageCategoryStat("videos", if (isEnglish) "Videos" else "Videolar", "VID", vidC, vidB),
            StorageCategoryStat("music", if (isEnglish) "Music" else "Müzik", "AUD", musC, musB),
            StorageCategoryStat("docs", if (isEnglish) "Documents" else "Belgeler", "DOC", docC, docB),
            StorageCategoryStat("zip", if (isEnglish) "Archives" else "Sıkıştırılmış", "ZIP", zipC, zipB),
            StorageCategoryStat("apks", if (isEnglish) "APKs" else "APK'lar", "APK", apkC, apkB),
            StorageCategoryStat("other", if (isEnglish) "Other Files" else "Diğer Dosyalar", "ETC", othC, othB)
        )

        return StorageAnalysisReport(
            totalBytes = diskTotal,
            usedBytes = diskUsed,
            freeBytes = diskFree,
            scannedFilesCount = totalCount,
            scannedTotalBytes = totalScanned,
            categories = categories,
            largestFiles = largest.sortedByDescending { it.length() }.take(topLimit)
        )
    }
}
