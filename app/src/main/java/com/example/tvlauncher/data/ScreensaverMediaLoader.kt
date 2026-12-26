package com.example.tvlauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import java.io.File
import java.util.Locale

object ScreensaverMediaLoader {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp")

    fun hasMediaReadPermission(context: Context): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                Environment.isExternalStorageManager() ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                    PackageManager.PERMISSION_GRANTED
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                Environment.isExternalStorageManager() ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
            else -> {
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
    }

    fun listImageUris(context: Context, folderRef: String?): List<String> {
        if (folderRef.isNullOrBlank()) return emptyList()
        return try {
            if (folderRef.startsWith("content://")) {
                listFromTreeUri(context, folderRef.toUri())
            } else {
                val fileResults = listFromFilePath(folderRef)
                if (fileResults.isNotEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    fileResults
                } else {
                    // On Android 10–16+ when MANAGE_EXTERNAL_STORAGE is not granted but READ_MEDIA_IMAGES is,
                    // fall back to MediaStore query scoped to the folder's relative path.
                    listFromMediaStoreForPath(context, folderRef)
                }
            }
        } catch (se: SecurityException) {
            Log.w("TvLauncher", "Permission denied listing screensaver images from $folderRef", se)
            emptyList()
        } catch (e: Exception) {
            Log.e("TvLauncher", "Error listing screensaver images from $folderRef", e)
            emptyList()
        }
    }

    private fun listFromFilePath(path: String): List<String> {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && imageExtensions.contains(it.extension.lowercase(Locale.ROOT)) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map { it.absolutePath }
            ?: emptyList()
    }

    private fun listFromMediaStoreForPath(context: Context, folderPath: String): List<String> {
        if (!hasMediaReadPermission(context)) return emptyList()
        val results = mutableListOf<String>()
        val folderName = File(folderPath).name.ifBlank { return emptyList() }
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME
        )
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        } else {
            @Suppress("DEPRECATION")
            "${MediaStore.Images.Media.DATA} LIKE ?"
        }
        val selectionArgs = arrayOf("%$folderName%")
        val sortOrder = "${MediaStore.Images.Media.DISPLAY_NAME} ASC"
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndex(MediaStore.Images.Media._ID)
            if (idIdx < 0) return@use
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                results.add(uri.toString())
            }
        }
        return results
    }

    private fun listFromTreeUri(context: Context, treeUri: Uri): List<String> {
        val results = mutableListOf<Pair<String, String>>()
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            while (cursor.moveToNext()) {
                val id = if (idIdx >= 0) cursor.getString(idIdx) else continue
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "" else ""
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (mime.startsWith("image/") || imageExtensions.contains(ext)) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    results.add(name.lowercase(Locale.ROOT) to docUri.toString())
                }
            }
        }
        return results.sortedBy { it.first }.map { it.second }
    }

    fun decodeSampledBitmap(context: Context, imageRef: String, reqWidth: Int = 1280, reqHeight: Int = 720): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (imageRef.startsWith("content://")) {
                val uri = imageRef.toUri()
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
                opts.inSampleSize = calculateInSampleSize(opts, reqWidth, reqHeight)
                opts.inJustDecodeBounds = false
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(imageRef, opts)
                if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
                opts.inSampleSize = calculateInSampleSize(opts, reqWidth, reqHeight)
                opts.inJustDecodeBounds = false
                BitmapFactory.decodeFile(imageRef, opts)
            }
        } catch (oom: OutOfMemoryError) {
            Log.e("TvLauncher", "OOM decoding screensaver image: $imageRef", oom)
            null
        } catch (e: Exception) {
            Log.e("TvLauncher", "Error decoding screensaver image: $imageRef", e)
            null
        }
    }

    fun getQuickFolderPresets(): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        val pics = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        if (pics != null) list.add("Pictures (Resimler)" to pics.absolutePath)
        val dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
        if (dcim != null) list.add("DCIM (Kamera)" to dcim.absolutePath)
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (dl != null) list.add("Download (İndirilenler)" to dl.absolutePath)
        return list
    }

    fun getStorageRoots(): List<Pair<String, String>> {
        val roots = mutableListOf<Pair<String, String>>()
        val internal = Environment.getExternalStorageDirectory()
        if (internal != null && internal.exists()) {
            roots.add("Dahili Depolama" to internal.absolutePath)
        }
        try {
            val storageDir = File("/storage")
            storageDir.listFiles()?.forEach { child ->
                val name = child.name
                if (child.isDirectory && name != "emulated" && name != "self" && child.canRead()) {
                    roots.add("USB / Harici ($name)" to child.absolutePath)
                }
            }
        } catch (_: Exception) {
            // Ignore restricted /storage access on some OEMs
        }
        return roots
    }

    fun listSubDirectories(path: String): List<File> {
        return try {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return emptyList()
            dir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") && it.canRead() }
                ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun countImagesInDir(path: String): Int {
        return try {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return 0
            dir.listFiles()?.count { it.isFile && imageExtensions.contains(it.extension.lowercase(Locale.ROOT)) } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun formatFolderLabel(folderRef: String?): String {
        if (folderRef.isNullOrBlank()) return "Seçilmedi (Siyah OLED Saat)"
        return if (folderRef.startsWith("content://")) {
            Uri.decode(folderRef).substringAfterLast(':').ifBlank { "Özel Dizin" }
        } else {
            folderRef.substringAfterLast('/').ifBlank { folderRef }
        }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqWidth: Int, reqHeight: Int): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight || halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
