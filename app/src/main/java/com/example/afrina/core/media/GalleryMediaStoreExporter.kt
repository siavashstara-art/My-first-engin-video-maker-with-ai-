package com.example.afrina.core.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream

/**
 * Zero-permission scoped-storage MediaStore exporter for saving generated images and MP4 videos
 * directly into the user's device Gallery (Pictures/Afrina or Movies/Afrina).
 */
object GalleryMediaStoreExporter {

    fun savePngToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = sourceFile.name,
    ): Result<Uri> = saveToMediaStore(
        context = context,
        sourceFile = sourceFile,
        displayName = displayName,
        mimeType = "image/png",
        collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        },
        relativeDir = "${Environment.DIRECTORY_PICTURES}/Afrina",
    )

    fun saveMp4ToGallery(
        context: Context,
        sourceFile: File,
        displayName: String = sourceFile.name,
    ): Result<Uri> = saveToMediaStore(
        context = context,
        sourceFile = sourceFile,
        displayName = displayName,
        mimeType = "video/mp4",
        collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        },
        relativeDir = "${Environment.DIRECTORY_MOVIES}/Afrina",
    )

    private fun saveToMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
        collection: Uri,
        relativeDir: String,
    ): Result<Uri> = runCatching {
        require(sourceFile.exists() && sourceFile.length() > 0L) {
            "Source media file is missing or empty."
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values)
            ?: error("Could not create MediaStore entry for $displayName")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
                out.flush()
            } ?: error("Could not open MediaStore output stream for $uri")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
            }
            uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }
}
