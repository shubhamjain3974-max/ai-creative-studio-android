package com.aicreativestudio.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Saves generated images/videos somewhere the user can actually find them.
 *
 * On Android 10+ (API 29+) this writes straight into the public Pictures/
 * Movies gallery collections via MediaStore, which needs no extra runtime
 * permission. On older versions it falls back to this app's own private
 * external-files folder (still needs no permission) and exposes it through
 * a FileProvider so it can still be viewed/shared with other apps.
 */
object MediaStoreSaver {

    private const val ALBUM = "AI Creative Studio"

    data class SavedMedia(val uri: Uri, val inPublicGallery: Boolean)

    fun saveImage(context: Context, bytes: ByteArray, displayName: String): SavedMedia {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(
                context, bytes, displayName, "image/jpeg",
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_PICTURES
            )
        } else {
            saveToPrivateFiles(context, bytes, displayName, Environment.DIRECTORY_PICTURES)
        }
    }

    fun saveVideo(context: Context, bytes: ByteArray, displayName: String): SavedMedia {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStore(
                context, bytes, displayName, "video/mp4",
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                Environment.DIRECTORY_MOVIES
            )
        } else {
            saveToPrivateFiles(context, bytes, displayName, Environment.DIRECTORY_MOVIES)
        }
    }

    private fun saveViaMediaStore(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        mimeType: String,
        collection: Uri,
        relativeBase: String
    ): SavedMedia {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$relativeBase/$ALBUM")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create a new gallery entry.")
        resolver.openOutputStream(itemUri)?.use { it.write(bytes) }
            ?: throw IllegalStateException("Could not open the new gallery entry for writing.")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(itemUri, values, null, null)
        return SavedMedia(itemUri, inPublicGallery = true)
    }

    private fun saveToPrivateFiles(
        context: Context,
        bytes: ByteArray,
        displayName: String,
        directoryType: String
    ): SavedMedia {
        val dir = File(context.getExternalFilesDir(directoryType), ALBUM).apply { mkdirs() }
        val file = File(dir, displayName)
        FileOutputStream(file).use { it.write(bytes) }
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        return SavedMedia(uri, inPublicGallery = false)
    }
}
