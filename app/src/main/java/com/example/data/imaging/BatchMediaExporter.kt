package com.example.data.imaging

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.ExportFormat
import java.io.File

object BatchMediaExporter {

    fun saveFilesToGallery(
        context: Context,
        files: List<Pair<File, String>>,
        format: ExportFormat
    ): Int {
        var savedCount = 0
        val resolver = context.contentResolver

        for ((sourceFile, outputName) in files) {
            if (!sourceFile.exists()) continue
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$outputName.${format.extension}")
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/BatchStudio"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }

            val uri = resolver.insert(collection, values) ?: continue
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
                savedCount++
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
            }
        }
        return savedCount
    }

    fun buildShareIntent(
        context: Context,
        files: List<Pair<File, String>>,
        format: ExportFormat
    ): Intent? {
        if (files.isEmpty()) return null
        val shareDir = File(context.cacheDir, "batch_exports").apply {
            mkdirs()
            listFiles()?.forEach { it.delete() }
        }

        val uris = ArrayList<Uri>()
        for ((sourceFile, outputName) in files) {
            if (!sourceFile.exists()) continue
            val stagedFile = File(shareDir, "$outputName.${format.extension}")
            sourceFile.copyTo(stagedFile, overwrite = true)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                stagedFile
            )
            uris.add(contentUri)
        }

        if (uris.isEmpty()) return null

        return if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = format.mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }
}
