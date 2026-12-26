package com.saayu.collection.data

import androidx.room.withTransaction
import java.security.MessageDigest

/** A color chip as saved with a saree. [photoPath] is empty for a color of the whole saree. */
data class ColorDraft(val name: String, val hex: String, val source: ColorSource, val photoPath: String = "")

/** A video already on the saree (only the phone adds videos). */
data class VideoDraft(val path: String, val thumbPath: String, val durationMs: Long, val sizeBytes: Long)

/**
 * Everything the Add/Edit saree form sends. [photoPaths] is the full photo list in order, cover first.
 * [videos] is null when the caller does not handle videos (the laptop view), so they are left alone.
 */
data class SareeDraft(
    val id: Long = 0,
    val wholesalerId: Long,
    val name: String,
    val code: String,
    val price: Int?,
    val margin: Int,
    val status: SareeStatus,
    val notes: String,
    val photoPaths: List<String>,
    val colors: List<ColorDraft>,
    val videos: List<VideoDraft>? = null,
    /** Photos swapped for new ones in this edit, old file to new, so order and cart lines follow. */
    val replaced: Map<String, String> = emptyMap(),
)

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    /** Something to fix; [message] is shown to the person as it is. */
    data class Invalid(val message: String) : SaveResult
    /** The saree was changed somewhere else since the form was opened. */
    data object Conflict : SaveResult
}

data class SareeCard(val saree: Saree, val coverPath: String?, val photoCount: Int, val colorNames: List<String>)

data class SareeFull(
    val saree: Saree,
    val wholesalerName: String,
    val photos: List<SareePhoto>,
    val videos: List<SareeVideo>,
    val colors: List<SareeColor>,
    val rev: String,
)

/**
 * The one place that writes sarees, their photos and colors. The phone's screens and the laptop view both
 * call this, so the rules (required fields, no duplicate code per wholesaler, who deletes the files) cannot differ.
 */
/** Said when the supplier of a saree with orders would change. */
const val SUPPLIER_LOCKED = "This saree has orders, so its supplier cannot be changed. Copy it to another supplier instead."

class SareeService(
    private val db: AppDatabase,
    private val photos: PhotoStore,
    private val videos: VideoStore,
    private val uploads: WebUploads? = null,
) {
    private val sarees = db.sareeDao()
    private val sareePhotos = db.sareePhotoDao()
    private val sareeVideos = db.sareeVideoDao()
    private val sareeColors = db.sareeColorDao()
    private val statusPosts = db.statusPostDao()

    /** A short fingerprint of a saree and what hangs on it. It changes whenever any of it changes. */
    fun revOf(s: Saree, photoRows: List<SareePhoto>, colorRows: List<SareeColor>): String {
        val text = buildString {
            append(s.wholesalerId).append('|').append(s.name).append('|').append(s.code).append('|').append(s.wholesalePrice).append('|')
                .append(s.margin).append('|').append(s.status).append('|').append(s.notes).append('|')
            photoRows.forEach { append(it.filePath).append(',').append(it.sortOrder).append(';') }
            append('|')
            colorRows.forEach { append(it.colorName).append(',').append(it.colorHex).append(',').append(it.photoPath).append(';') }
        }
        return MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).take(6).joinToString("") { "%02x".format(it) }
    }

    /** The sarees on offer from [wholesalerId] (0 = all), newest first, each with cover photo and color names. Three queries in all. */
    suspend fun cards(wholesalerId: Long): List<SareeCard> {
        val list = sarees.getListed(wholesalerId)
        val byPhoto = sareePhotos.getAll().groupBy { it.sareeId }
        val byColor = sareeColors.getAll().groupBy { it.sareeId }
        return list.map { s ->
            val ph = byPhoto[s.id].orEmpty().sortedWith(compareBy({ it.sortOrder }, { it.id }))
            SareeCard(s, ph.firstOrNull()?.filePath, ph.size, byColor[s.id].orEmpty().map { it.colorName }.distinct())
        }
    }

    suspend fun full(id: Long): SareeFull? {
        val s = sarees.get(id) ?: return null
        val ph = sareePhotos.get(id)
        val co = sareeColors.get(id)
        return SareeFull(s, db.wholesalerDao().get(s.wholesalerId)?.name.orEmpty(), ph, sareeVideos.get(id), co, revOf(s, ph, co))
    }

    /**
     * Saves a new or edited saree with its photos and colors in one step. With [expectedRev] set, a saree that
     * changed since that fingerprint is refused (the laptop form does this; the phone passes null).
     */
    suspend fun save(d: SareeDraft, expectedRev: String? = null): SaveResult {
        val name = d.name.trim()
        val code = d.code.trim()
        when {
            d.wholesalerId == 0L || db.wholesalerDao().get(d.wholesalerId) == null -> return SaveResult.Invalid("Choose a supplier")
            // An archived wholesaler takes no new sarees; one already theirs can still be corrected.
            db.wholesalerDao().get(d.wholesalerId)!!.isArchived && sarees.get(d.id)?.wholesalerId != d.wholesalerId -> return SaveResult.Invalid("This supplier is archived. Reactivate it first.")
            name.isEmpty() -> return SaveResult.Invalid("Enter the saree name")
            d.price == null -> return SaveResult.Invalid("Enter the supplier cost")
            d.price < 0 -> return SaveResult.Invalid("The price cannot be negative")
        }
        if (code.isNotEmpty() && sarees.countSameCode(d.wholesalerId, code, d.id) > 0) {
            return SaveResult.Invalid("A saree with code $code already exists for this supplier")
        }
        val existingRows = if (d.id == 0L) emptyList() else sareePhotos.get(d.id)
        val known = existingRows.map { it.filePath }.toSet()
        if (d.photoPaths.distinct().size != d.photoPaths.size) return SaveResult.Invalid("The same photo is listed twice")
        // One file, one owner: a new path must not belong to another saree or to an inbox draft.
        if (d.photoPaths.any { it !in known && (sareePhotos.countPath(it) > 0 || db.inboxDao().countPath(it) > 0) }) {
            return SaveResult.Invalid("A photo already belongs to something else. Add it again.")
        }
        if (d.photoPaths.any { it !in known && !photos.isStored(it) }) return SaveResult.Invalid("A photo is missing from the phone. Add it again.")
        if (d.videos != null) {
            val knownVideos = (if (d.id == 0L) emptyList() else sareeVideos.get(d.id)).map { it.filePath }.toSet()
            if (d.videos.map { it.path }.distinct().size != d.videos.size) return SaveResult.Invalid("The same video is listed twice")
            if (d.videos.any { it.path !in knownVideos && !videos.isStored(it.path) }) return SaveResult.Invalid("A video is missing from the phone. Add it again.")
            if (d.videos.any { it.path !in knownVideos && (sareeVideos.countPath(it.path) > 0 || db.inboxDao().countPath(it.path) > 0) }) {
                return SaveResult.Invalid("A video already belongs to something else. Add it again.")
            }
        }
        if (d.colors.any { it.photoPath.isNotEmpty() && it.photoPath !in d.photoPaths }) return SaveResult.Invalid("A color points to a photo that is not on this saree")

        var removedFiles: List<String> = emptyList()
        var removedVideos: List<SareeVideo> = emptyList()
        var conflict = false
        val id = db.withTransaction {
            // The supplier is checked again with the write, so it cannot be deleted or archived in between.
            val supplier = db.wholesalerDao().get(d.wholesalerId) ?: return@withTransaction -4L
            val before = if (d.id == 0L) null else sarees.get(d.id)
            if (supplier.isArchived && before?.wholesalerId != d.wholesalerId) return@withTransaction -5L
            // A saree with any order history stays with its supplier, also when the form was opened before the order.
            if (before != null && before.wholesalerId != d.wholesalerId && db.orderItemDao().usesSaree(d.id)) return@withTransaction -6L
            // Checked again here: clean-up moves files only while it holds the database.
            if (d.photoPaths.any { it !in known && !photos.file(it).isFile }) return@withTransaction -3L
            val current = if (d.id == 0L) null else sarees.get(d.id)
            if (d.id != 0L) {
                if (current == null) return@withTransaction -1L
                if (expectedRev != null && expectedRev != revOf(current, existingRows, sareeColors.get(d.id))) {
                    conflict = true
                    return@withTransaction -2L
                }
            }
            val saree = Saree(
                id = d.id, wholesalerId = d.wholesalerId, name = name, code = code, wholesalePrice = d.price!!, margin = d.margin,
                status = d.status, notes = d.notes.trim(), createdAt = current?.createdAt ?: System.currentTimeMillis(),
            )
            val sid = if (d.id == 0L) sarees.insert(saree) else { sarees.update(saree); d.id }
            existingRows.filter { it.filePath !in d.photoPaths }.forEach { sareePhotos.delete(it.id) }
            removedFiles = existingRows.map { it.filePath }.filter { it !in d.photoPaths }
            val byPath = existingRows.associateBy { it.filePath }
            d.photoPaths.forEachIndexed { index, path ->
                val row = byPath[path]
                if (row == null) sareePhotos.insert(SareePhoto(sareeId = sid, filePath = path, isCompressed = true, sortOrder = index))
                else sareePhotos.setOrder(row.id, index)
            }
            if (d.videos != null) {
                val rows = if (d.id == 0L) emptyList() else sareeVideos.get(sid)
                removedVideos = rows.filter { r -> d.videos.none { it.path == r.filePath } }
                removedVideos.forEach { sareeVideos.delete(it.id) }
                val byVideo = rows.associateBy { it.filePath }
                d.videos.forEachIndexed { index, v ->
                    val row = byVideo[v.path]
                    if (row == null) sareeVideos.insert(SareeVideo(sareeId = sid, filePath = v.path, thumbPath = v.thumbPath, durationMs = v.durationMs, sizeBytes = v.sizeBytes, sortOrder = index))
                    else sareeVideos.setOrder(row.id, index)
                }
            }
            d.replaced.filter { (old, new) -> old in removedFiles && new in d.photoPaths }.forEach { (old, new) ->
                sarees.moveOrderPhoto(sid, old, new)
                sarees.moveCartPhoto(sid, old, new)
            }
            // A photo an order or cart still shows leaves the saree, but its file stays.
            removedFiles = removedFiles.filterNot { sarees.linesShow(it) }
            sareeColors.deleteForSaree(sid)
            d.colors.forEach { sareeColors.insert(SareeColor(sareeId = sid, colorName = it.name, colorHex = it.hex, source = it.source, photoPath = it.photoPath)) }
            sid
        }
        if (conflict) return SaveResult.Conflict
        if (id == -3L) return SaveResult.Invalid("A photo is missing from the phone. Add it again.")
        if (id == -1L) return SaveResult.Invalid("This saree was deleted")
        if (id == -4L) return SaveResult.Invalid("Choose a supplier")
        if (id == -5L) return SaveResult.Invalid("This supplier is archived. Reactivate it first.")
        if (id == -6L) return SaveResult.Invalid(SUPPLIER_LOCKED)
        // Files go only after the rows are safely saved.
        removedFiles.forEach { photos.delete(it) }
        removedVideos.forEach { videos.delete(it.filePath, it.thumbPath) }
        d.photoPaths.forEach { uploads?.remove(it) }
        d.videos?.forEach { uploads?.remove(it.path) }
        return SaveResult.Saved(id)
    }

    /** Whether orders show this saree, for the warning before a photo is replaced. */
    suspend fun inOrders(sareeId: Long): Boolean = db.orderItemDao().usesSaree(sareeId)

    /** When the saree was posted to Status, newest first. */
    suspend fun posts(sareeId: Long): List<StatusPost> = statusPosts.get(sareeId)

    /**
     * Notes that these sarees were posted to WhatsApp Status now. A saree still marked "Not posted yet" becomes
     * Available, since posting is what that status waits for. Returns how many sarees were logged.
     */
    suspend fun logPosted(ids: Set<Long>, now: Long = System.currentTimeMillis()): Int {
        var n = 0
        db.withTransaction {
            ids.forEach { id ->
                val s = sarees.get(id)?.takeIf { sarees.isListed(id) } ?: return@forEach
                statusPosts.insert(StatusPost(sareeId = id, postedAt = now))
                if (s.status == SareeStatus.NOT_POSTED) sarees.update(s.copy(status = SareeStatus.AVAILABLE))
                n++
            }
        }
        return n
    }

    /** Removes one wrongly logged entry. */
    suspend fun removePost(sareeId: Long, postId: Long): Boolean = statusPosts.delete(postId, sareeId) > 0

    /** Removes a photo that was uploaded but never saved onto a saree. Does nothing for a photo a saree uses. */
    suspend fun discardUpload(path: String) {
        if (uploads?.isPending(path) != true || db.inboxDao().countPath(path) > 0) return
        if (path.startsWith(VideoStore.DIR + "/")) {
            if (sareeVideos.getAll().none { it.filePath == path } && videos.isStored(path)) videos.delete(path, path.replace(VideoStore.DIR + "/", VideoStore.THUMB_DIR + "/").substringBeforeLast('.') + ".jpg")
        } else if (sareePhotos.getAll().none { it.filePath == path }) photos.delete(path)
        uploads.remove(path)
    }

    /** Removes uploads that were never saved and are over a day old. Run when the laptop view starts. */
    suspend fun sweepUploads(now: Long = System.currentTimeMillis()) {
        val u = uploads ?: return
        val used = sareePhotos.getAll().map { it.filePath }.toSet()
        val usedVideos = sareeVideos.getAll().map { it.filePath }.toSet()
        u.expired(now).forEach { path ->
            if (path.startsWith(VideoStore.DIR + "/")) {
                if (path !in usedVideos) videos.delete(path, path.replace(VideoStore.DIR + "/", VideoStore.THUMB_DIR + "/").substringBeforeLast('.') + ".jpg")
            } else if (path !in used) photos.delete(path)
            u.remove(path)
        }
    }

    suspend fun setStatus(id: Long, status: SareeStatus) {
        val s = sarees.get(id) ?: return
        sarees.update(s.copy(status = status))
    }

    /** Marks the sarees sold out. Returns how many were changed. */
    suspend fun markSold(ids: Set<Long>): Int {
        var n = 0
        db.withTransaction {
            ids.forEach { id -> sarees.get(id)?.let { sarees.update(it.copy(status = SareeStatus.SOLD_OUT)); n++ } }
        }
        return n
    }

    /** Deletes a saree: its rows go with it (cascade), the photo and video files are removed here. */
    suspend fun delete(id: Long): Boolean {
        val s = sarees.get(id) ?: return false
        val photoRows = sareePhotos.get(id)
        val videoRows = sareeVideos.get(id)
        sarees.delete(s)
        photoRows.forEach { photos.delete(it.filePath) }
        videoRows.forEach { videos.delete(it.filePath, it.thumbPath) }
        return true
    }

    /** Copies a saree to another wholesaler (own price, code and margin; photos copied as files). Returns the new id, or an error text. */
    suspend fun copyTo(sareeId: Long, targetWholesalerId: Long, code: String, wholesalePrice: Int, margin: Int, name: String? = null): Pair<Long?, String?> =
        db.withTransaction { copyLocked(sareeId, targetWholesalerId, code, wholesalePrice, margin, name) }

    private suspend fun copyLocked(sareeId: Long, targetWholesalerId: Long, code: String, wholesalePrice: Int, margin: Int, name: String?): Pair<Long?, String?> {
        val s = sarees.get(sareeId) ?: return null to "Saree not found"
        val target = db.wholesalerDao().get(targetWholesalerId)?.takeIf { !it.isArchived } ?: return null to "Choose the supplier to copy to"
        if (wholesalePrice <= 0) return null to "Enter the supplier cost from ${target.name}"
        val c = code.trim()
        if (c.isNotEmpty() && sarees.countSameCode(target.id, c, 0) > 0) return null to "${target.name} already has a saree with the code $c"
        val newName = (name ?: s.name).trim()
        if (newName.isEmpty()) return null to "Enter the saree name"
        val newId = sarees.insert(s.copy(id = 0, name = newName, wholesalerId = target.id, code = c, wholesalePrice = wholesalePrice, margin = margin, status = SareeStatus.NOT_POSTED, createdAt = System.currentTimeMillis()))
        val newPath = mutableMapOf<String, String>()
        sareePhotos.get(sareeId).forEach { p ->
            val copy = photos.duplicate(p.filePath) ?: return@forEach
            newPath[p.filePath] = copy
            sareePhotos.insert(p.copy(id = 0, sareeId = newId, filePath = copy))
        }
        sareeColors.get(sareeId).forEach { col -> sareeColors.insert(col.copy(id = 0, sareeId = newId, photoPath = newPath[col.photoPath] ?: "")) }
        return newId to null
    }

    private val texts = db.appTextDao()

    /** The message Saayu sends a customer who asks about this saree (the global template filled in). */
    suspend fun customerMessage(f: SareeFull): String = com.saayu.collection.domain.CustomerMessage.render(
        com.saayu.collection.domain.CustomerMessage.normalize(texts.get(AppText.TEMPLATE)?.value),
        f.saree.name, f.saree.code, f.saree.sellingPrice, f.colors.map { it.colorName }.distinct(), terms(),
        com.saayu.collection.domain.CustomerMessage.detailsOf(f.saree.notes),
    )

    suspend fun terms(): String = texts.get(AppText.TERMS)?.value.orEmpty()

    /** What the copy icon on Details copies: everything but the price lines. */
    fun detailsText(f: SareeFull): String = com.saayu.collection.domain.CustomerMessage.detailsOf(f.saree.notes)

    /** The caption for a WhatsApp Status post. Same as the phone's: name, code and description, never the price. */
    fun statusCaption(f: SareeFull): String = com.saayu.collection.domain.CustomerMessage.statusCaption(f.saree.name, f.saree.code, emptyList(), f.saree.notes)
}
