package com.saayu.collection.ui.sarees

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Copies a saree photo into the phone's gallery (Pictures/Saayu's Collection). Needs no permission. */
fun savePhotoToGallery(context: Context, file: File, displayName: String): Boolean = try {
    val safeName = displayName.replace(Regex("[^A-Za-z0-9 _-]"), "").trim().ifBlank { "saree" }.take(60)
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$safeName.jpg")
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Saayu's Collection")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
    if (uri == null) {
        false
    } else {
        resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }
} catch (_: Exception) {
    false
}
