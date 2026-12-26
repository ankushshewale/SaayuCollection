package com.saayu.collection.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.InputStream

/** The files backups are kept in: only what the person picked, and only reading, checking and one-file deletion. */
interface BackupFiles {
    data class Stat(val size: Long, val modified: Long)

    /** Null when the file cannot be found or reached. */
    fun stat(id: String): Stat?
    fun open(id: String): InputStream
    fun delete(id: String): Boolean
    /** True only for a file inside the chosen folder. */
    fun inFolder(id: String, folder: String): Boolean
    fun folderReachable(folder: String): Boolean
    fun folderName(folder: String): String
    /** A new, empty file in the folder, or null. */
    fun create(folder: String, name: String, mime: String): String?
}

/** Android's folder picker and documents. No storage permission is used. */
class DocumentBackupFiles(private val context: Context) : BackupFiles {
    private val resolver get() = context.contentResolver

    /**
     * A file on the phone is asked itself: the system's listing can be behind a change made by another app.
     * Anywhere else (a cloud app), opening it could download a copy with its own time, so the listing is used.
     */
    override fun stat(id: String): BackupFiles.Stat? = runCatching {
        val uri = Uri.parse(id)
        if (uri.authority in SafetyTarget.LOCAL_PROVIDERS) {
            resolver.openFileDescriptor(uri, "r")?.use {
                val real = android.system.Os.fstat(it.fileDescriptor)
                BackupFiles.Stat(real.st_size, real.st_mtim.tv_sec * 1000 + real.st_mtim.tv_nsec / 1_000_000)
            }
        } else {
            val columns = arrayOf(DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            resolver.query(uri, columns, null, null, null)?.use {
                if (!it.moveToFirst()) return@use null
                fun long(name: String) = it.getColumnIndex(name).let { i -> if (i < 0 || it.isNull(i)) 0L else it.getLong(i) }
                BackupFiles.Stat(long(columns[0]), long(columns[1]))
            }
        }
    }.getOrNull()

    override fun open(id: String): InputStream = resolver.openInputStream(Uri.parse(id)) ?: error("The file could not be opened")

    override fun delete(id: String): Boolean = runCatching { DocumentsContract.deleteDocument(resolver, Uri.parse(id)) }.getOrDefault(false)

    override fun inFolder(id: String, folder: String): Boolean = runCatching {
        val file = Uri.parse(id)
        val tree = Uri.parse(folder)
        file.authority == tree.authority && "tree" in file.pathSegments &&
            DocumentsContract.getTreeDocumentId(file) == DocumentsContract.getTreeDocumentId(tree)
    }.getOrDefault(false)

    private fun root(folder: String): Uri = Uri.parse(folder).let { DocumentsContract.buildDocumentUriUsingTree(it, DocumentsContract.getTreeDocumentId(it)) }

    override fun folderReachable(folder: String): Boolean = runCatching {
        resolver.persistedUriPermissions.any { it.uri.toString() == folder && it.isWritePermission } &&
            resolver.query(root(folder), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } == true
    }.getOrDefault(false)

    override fun folderName(folder: String): String = runCatching {
        DocumentsContract.getTreeDocumentId(Uri.parse(folder)).substringAfter(':').replace("/", " / ").ifBlank { "Chosen folder" }
    }.getOrDefault("Chosen folder")

    override fun create(folder: String, name: String, mime: String): String? =
        runCatching { DocumentsContract.createDocument(resolver, root(folder), mime, name)?.toString() }.getOrNull()

    /** Keeps access to the folder across restarts. Returns null, or why it cannot be used. */
    fun keepFolder(uri: Uri): String? {
        if (uri.authority !in SafetyTarget.LOCAL_PROVIDERS) return "Choose a folder on this phone or an attached drive."
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return "That folder cannot be used."
        if (id.substringAfter(':').trim('/').let { it.isEmpty() || it.equals("Download", true) } || id == "downloads") {
            return "Choose or make a folder inside Downloads, not Downloads itself."
        }
        return runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.exceptionOrNull()?.let { "That folder cannot be used." }
    }
}
