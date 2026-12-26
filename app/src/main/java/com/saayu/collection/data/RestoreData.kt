package com.saayu.collection.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

/** A file the data names that is not on the phone. [sareeThumb] is another photo of the same saree, to recognise it by. */
data class MissingFile(val path: String, val label: String, val sareeThumb: String? = null)

data class Counts(val sarees: Int, val photos: Int, val suppliers: Int, val customers: Int, val orders: Int, val payments: Int, val newestOrder: Long)

/** Reading what a database says, whether it is the live one or a prepared copy. */
object RestoreData {
    private fun <T> list(query: (String) -> Cursor, sql: String, row: (Cursor) -> T): List<T> =
        query(sql).use { c -> generateSequence { if (c.moveToNext()) row(c) else null }.toList() }

    /** Every media file the database names, with its size when the database records one (videos), else 0. */
    fun references(query: (String) -> Cursor, olderVersion: Boolean = false): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        listOf(
            "SELECT filePath, 0 FROM saree_photo", "SELECT photoPath, 0 FROM saree_color",
            "SELECT photoPath, 0 FROM order_item", "SELECT photoPath, 0 FROM cart_item",
            "SELECT filePath, sizeBytes FROM saree_video", "SELECT thumbPath, 0 FROM saree_video",
            "SELECT filePath, 0 FROM parcel_photo", "SELECT filePath, sizeBytes FROM inbox_item", "SELECT thumbPath, 0 FROM inbox_item",
        ).forEach { sql ->
            // A database from an older app has not got every table and column; a current one must.
            if (olderVersion && runCatching { query("$sql LIMIT 0").use { it.count } }.isFailure) return@forEach
            list(query, sql) { it.getString(0).orEmpty() to it.getLong(1) }.forEach { (path, size) ->
                if (path.substringBefore('/') in BackupZip.MEDIA_DIRS && BackupZip.isAllowed(path)) out[path] = maxOf(size, out[path] ?: 0)
            }
        }
        return out
    }

    /** The named files that are not there, described so they can be listed to the person. */
    fun missing(query: (String) -> Cursor, filesDir: File): List<MissingFile> {
        val gone = references(query).keys.filter { !File(filesDir, it).exists() }.toSet()
        if (gone.isEmpty()) return emptyList()
        val labels = LinkedHashMap<String, Pair<String, Long>>()
        fun name(sql: String, what: String) = list(query, sql) { Triple(it.getString(0).orEmpty(), it.getString(1).orEmpty(), it.getLong(2)) }
            .forEach { (path, saree, id) -> if (path in gone) labels.getOrPut(path) { "$saree, $what" to id } }
        name("SELECT p.filePath, s.name, s.id FROM saree_photo p JOIN saree s ON s.id = p.sareeId", "photo")
        name("SELECT i.photoPath, s.name, s.id FROM order_item i JOIN saree s ON s.id = i.sareeId", "photo on an order")
        name("SELECT i.photoPath, s.name, s.id FROM cart_item i JOIN saree s ON s.id = i.sareeId", "photo in the cart")
        name("SELECT v.filePath, s.name, s.id FROM saree_video v JOIN saree s ON s.id = v.sareeId", "video")
        name("SELECT v.thumbPath, s.name, s.id FROM saree_video v JOIN saree s ON s.id = v.sareeId", "video picture")
        val photos = list(query, "SELECT sareeId, filePath FROM saree_photo ORDER BY sortOrder") { it.getLong(0) to it.getString(1) }
            .filter { File(filesDir, it.second).isFile }.groupBy({ it.first }, { it.second })
        return gone.map { path ->
            val known = labels[path]
            val label = known?.first ?: when (path.substringBefore('/')) {
                BackupZip.PARCELS_DIR -> "Courier label photo"
                BackupZip.VIDEOS_DIR -> "Saree Inbox video"
                else -> "Saree Inbox photo"
            }
            MissingFile(path, label, known?.let { photos[it.second]?.firstOrNull() })
        }.sortedBy { it.label }
    }

    fun counts(query: (String) -> Cursor): Counts {
        fun one(sql: String) = list(query, sql) { it.getLong(0) }.first()
        return Counts(
            one("SELECT COUNT(*) FROM saree").toInt(), one("SELECT COUNT(*) FROM saree_photo").toInt(),
            one("SELECT COUNT(*) FROM wholesaler").toInt(), one("SELECT COUNT(*) FROM customer").toInt(),
            one("SELECT COUNT(*) FROM orders").toInt(), one("SELECT COUNT(*) FROM payment").toInt(),
            one("SELECT IFNULL(MAX(orderedAt), 0) FROM orders"),
        )
    }

    /**
     * The rows of [table] as identity to content. Identity is the row number plus when it was made, so a number
     * reused by a different record is not mistaken for the same one.
     */
    fun rows(query: (String) -> Cursor, table: String, made: String): Map<String, String> =
        list(query, "SELECT * FROM $table") { c ->
            val names = c.columnNames.sorted()
            fun text(name: String) = c.getString(c.getColumnIndexOrThrow(name)).orEmpty()
            "${text("id")}|${text(made)}" to names.joinToString("\u0001") { "$it=${text(it)}" }
        }.toMap()

    fun open(file: File): SQLiteDatabase = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)

    fun passes(query: (String) -> Cursor): Boolean = list(query, "PRAGMA integrity_check") { it.getString(0) } == listOf("ok")

    fun linksHold(query: (String) -> Cursor): Boolean = query("PRAGMA foreign_key_check").use { !it.moveToFirst() }

    /** The database file opens and is sound. */
    fun check(file: File): Boolean = runCatching { open(file).use { sql -> passes { sql.rawQuery(it, null) } } }.getOrDefault(false)
}
