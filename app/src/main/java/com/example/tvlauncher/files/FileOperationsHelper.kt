package com.example.tvlauncher.files

import android.os.Environment
import android.os.StatFs
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipInputStream

data class TrashEntry(
    val trashFile: File,
    val originalPath: String,
    val originalName: String
)

object FileOperationsHelper {

    private fun getTrashDir(): File {
        val root = Environment.getExternalStorageDirectory() ?: File("/storage/emulated/0")
        return File(root, ".DizdarTrash").apply { if (!exists()) mkdirs() }
    }

    private fun getTrashMetaFile(): File = File(getTrashDir(), ".meta.json")

    @Synchronized
    private fun loadTrashMeta(): JSONObject {
        val meta = getTrashMetaFile()
        return try {
            if (meta.exists()) JSONObject(meta.readText()) else JSONObject()
        } catch (_: Exception) {
            JSONObject()
        }
    }

    @Synchronized
    private fun saveTrashMeta(json: JSONObject) {
        try {
            getTrashMetaFile().writeText(json.toString())
        } catch (_: Exception) {}
    }

    @Synchronized
    fun moveToTrash(file: File): Boolean {
        return try {
            if (!file.exists()) return false
            val trashDir = getTrashDir()
            val fileCanon = file.canonicalPath
            val trashCanon = trashDir.canonicalPath
            if (fileCanon == trashCanon || fileCanon.startsWith(trashCanon + File.separator)) {
                return false
            }
            val uniqueName = "${System.currentTimeMillis()}_${file.name}"
            val dest = File(trashDir, uniqueName)
            val moved = if (file.renameTo(dest)) {
                true
            } else {
                val copied = if (file.isDirectory) {
                    file.copyRecursively(dest, overwrite = true)
                } else {
                    file.copyTo(dest, overwrite = true)
                    dest.exists() && dest.length() == file.length()
                }
                if (copied) {
                    file.deleteRecursively()
                } else {
                    dest.deleteRecursively()
                    false
                }
            }
            if (moved) {
                val meta = loadTrashMeta()
                meta.put(uniqueName, file.absolutePath)
                saveTrashMeta(meta)
            }
            moved
        } catch (_: Exception) {
            false
        }
    }

    fun listTrash(): List<TrashEntry> {
        val trashDir = getTrashDir()
        val meta = loadTrashMeta()
        return (trashDir.listFiles() ?: emptyArray())
            .filter { it.name != ".meta.json" }
            .sortedByDescending { it.lastModified() }
            .map { f ->
                val origPath = meta.optString(f.name, "")
                val origName = if (origPath.isNotBlank()) File(origPath).name else f.name.substringAfter('_', f.name)
                TrashEntry(trashFile = f, originalPath = origPath, originalName = origName)
            }
    }

    private fun resolveNonCollidingTarget(desired: File): File {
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

    @Synchronized
    fun restoreFromTrash(entry: TrashEntry): Boolean {
        return try {
            if (!entry.trashFile.exists()) return false
            val desired = if (entry.originalPath.isNotBlank()) {
                File(entry.originalPath)
            } else {
                File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), entry.originalName)
            }
            desired.parentFile?.mkdirs()
            val target = resolveNonCollidingTarget(desired)
            val ok = if (entry.trashFile.renameTo(target)) {
                true
            } else {
                val copied = if (entry.trashFile.isDirectory) {
                    entry.trashFile.copyRecursively(target, overwrite = false)
                } else {
                    entry.trashFile.copyTo(target, overwrite = false)
                    target.exists() && target.length() == entry.trashFile.length()
                }
                if (copied) {
                    entry.trashFile.deleteRecursively()
                } else {
                    target.deleteRecursively()
                    false
                }
            }
            if (ok) {
                val meta = loadTrashMeta()
                meta.remove(entry.trashFile.name)
                saveTrashMeta(meta)
            }
            ok
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun deleteFromTrashPermanently(entry: TrashEntry): Boolean {
        val ok = runCatching { !entry.trashFile.exists() || entry.trashFile.deleteRecursively() }.getOrDefault(false)
        if (ok) {
            val meta = loadTrashMeta()
            meta.remove(entry.trashFile.name)
            saveTrashMeta(meta)
        }
        return ok
    }

    @Synchronized
    fun emptyTrash(): Int {
        val items = listTrash()
        var count = 0
        for (item in items) {
            if (deleteFromTrashPermanently(item)) count++
        }
        return count
    }

    fun unzipFile(zipFile: File, destDir: File): Result<File> {
        return try {
            val outFolder = resolveNonCollidingTarget(File(destDir, zipFile.nameWithoutExtension)).apply { mkdirs() }
            val canonicalDest = outFolder.canonicalPath + File.separator
            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                val buf = ByteArray(16 * 1024)
                while (entry != null) {
                    val outFile = File(outFolder, entry.name)
                    if (!outFile.canonicalPath.startsWith(canonicalDest)) {
                        throw SecurityException("Geçersiz ZIP yolu: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var len: Int
                            while (zis.read(buf).also { len = it } > 0) {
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

    fun scanStorageByExtensions(roots: List<File>, extensions: Set<String>, maxDepth: Int = 6): List<File> {
        val results = mutableListOf<File>()
        val visited = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > maxDepth || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    walk(child, depth + 1)
                } else if (child.isFile && extensions.contains(child.extension.lowercase())) {
                    results.add(child)
                    if (results.size >= 500) return
                }
            }
        }
        for (root in roots) {
            walk(root, 0)
            if (results.size >= 500) break
        }
        return results.sortedByDescending { it.lastModified() }
    }

    fun findLargestFiles(roots: List<File>, limit: Int = 80): List<File> {
        val all = mutableListOf<File>()
        val visited = HashSet<String>()
        fun walk(dir: File, depth: Int) {
            if (depth > 6 || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canon = runCatching { dir.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canon)) return
            val name = dir.name
            if (depth > 0 && (name.startsWith(".") || name.equals("Android", ignoreCase = true))) return
            val children = dir.listFiles() ?: return
            for (child in children) {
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
        roots.forEach { walk(it, 0) }
        return all.sortedByDescending { it.length() }.take(limit)
    }
}
