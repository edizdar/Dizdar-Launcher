package com.example.tvlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

object ScreensaverMediaLoader {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp")

    fun listImageUris(context: Context, folderRef: String?): List<String> {
        if (folderRef.isNullOrBlank()) return emptyList()
        return try {
            if (folderRef.startsWith("content://")) {
                listFromTreeUri(context, Uri.parse(folderRef))
            } else {
                listFromFilePath(folderRef)
            }
        } catch (e: Exception) {
            android.util.Log.e("TvLauncher", "Error listing screensaver images from $folderRef", e)
            emptyList()
        }
    }

    private fun listFromFilePath(path: String): List<String> {
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        return dir.listFiles()
            ?.filter { it.isFile && imageExtensions.contains(it.extension.lowercase()) }
            ?.sortedBy { it.name.lowercase() }
            ?.map { it.absolutePath }
            ?: emptyList()
    }

    private fun listFromTreeUri(context: Context, treeUri: Uri): List<String> {
        val results = mutableListOf<String>()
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
                val ext = name.substringAfterLast('.', "").lowercase()
                if (mime.startsWith("image/") || imageExtensions.contains(ext)) {
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    results.add(docUri.toString())
                }
            }
        }
        return results
    }

    fun decodeSampledBitmap(context: Context, imageRef: String, reqWidth: Int = 1280, reqHeight: Int = 720): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (imageRef.startsWith("content://")) {
                val uri = Uri.parse(imageRef)
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                opts.inSampleSize = calculateInSampleSize(opts, reqWidth, reqHeight)
                opts.inJustDecodeBounds = false
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(imageRef, opts)
                opts.inSampleSize = calculateInSampleSize(opts, reqWidth, reqHeight)
                opts.inJustDecodeBounds = false
                BitmapFactory.decodeFile(imageRef, opts)
            }
        } catch (e: Exception) {
            android.util.Log.e("TvLauncher", "Error decoding screensaver image: $imageRef", e)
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
            if (!dir.exists() || !dir.isDirectory) return emptyList()
            dir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") && it.canRead() }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun countImagesInDir(path: String): Int {
        return try {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory) return 0
            dir.listFiles()?.count { it.isFile && imageExtensions.contains(it.extension.lowercase()) } ?: 0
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
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
