package com.saayu.collection.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** Where a safety backup is written, and read back from. */
interface SafetyTarget {
    /** How to find it again after a restart. */
    val id: String
    val name: String
    /** True only for this phone's storage or a drive attached to it, never a cloud folder. */
    val isLocal: Boolean
    /** Bytes already in it: a new file has none. */
    fun size(): Long
    fun write(): OutputStream
    fun read(): InputStream

    companion object {
        /** The system's own providers for the phone's storage and attached drives. Everything else is refused. */
        val LOCAL_PROVIDERS = setOf("com.android.externalstorage.documents", "com.android.providers.downloads.documents")

        fun open(context: Context, id: String): SafetyTarget =
            if (id.startsWith("file:")) FileTarget(File(id.removePrefix("file:"))) else UriTarget(context, Uri.parse(id))
    }
}

/** A plain file: used by tests. */
class FileTarget(private val file: File, override val isLocal: Boolean = true) : SafetyTarget {
    override val id = "file:" + file.path
    override val name: String = file.name
    override fun size(): Long = if (file.exists()) file.length() else 0
    override fun write(): OutputStream = file.outputStream()
    override fun read(): InputStream = file.inputStream()
}

/** A document the person made with the system's file picker. */
class UriTarget(private val context: Context, private val uri: Uri) : SafetyTarget {
    override val id: String = uri.toString()
    override val isLocal: Boolean get() = uri.scheme == "content" && uri.authority in SafetyTarget.LOCAL_PROVIDERS

    override val name: String
        get() = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

    override fun size(): Long = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: error("The file could not be opened")

    override fun write(): OutputStream {
        // So it can be read again after the restart.
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        return context.contentResolver.openOutputStream(uri, "w") ?: error("Could not write the file")
    }

    override fun read(): InputStream = context.contentResolver.openInputStream(uri) ?: error("Could not read the file")
}
