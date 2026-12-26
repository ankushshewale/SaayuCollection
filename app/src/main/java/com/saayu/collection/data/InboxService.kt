package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.SareeColors
import java.security.MessageDigest

/** The fields a person fills in on a draft. [labels] maps a photo item's id to its label. */
data class InboxFields(
    val wholesalerId: Long,
    val name: String,
    val code: String,
    val notes: String,
    val wholesalePrice: Int?,
    val margin: Int?,
    val labels: Map<Long, String> = emptyMap(),
)

enum class AddOutcome { ADDED, REPEAT, UNREADABLE, REFUSED }

sealed interface InboxResult {
    data class Ok(val id: Long) : InboxResult
    /** Something to fix; [message] is shown to the person as it is. */
    data class Invalid(val message: String) : InboxResult
    /** The draft changed since it was read. */
    data object Conflict : InboxResult
    data object Gone : InboxResult
}

/** Copies of a saved share for the add-saree screen. The share itself stays until the saree is saved. */
data class StagedForSaree(val draftId: Long, val text: String, val photoPaths: List<String>, val videos: List<VideoDraft>)

/** What the person should look at before adding a draft to the catalogue. Nothing is removed automatically. */
data class InboxWarnings(val samePhotoElsewhere: Map<Long, List<Long>>, val sameName: Boolean, val sameCode: Boolean)

/**
 * The one place that writes inbox drafts. Every change raises the draft's revision. Files are deleted only
 * after the database change that stopped using them has been saved.
 */
class InboxService(
    private val db: AppDatabase,
    private val photos: PhotoStore,
    private val videos: VideoStore,
    private val sareeService: SareeService,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val inbox = db.inboxDao()

    class Refused(val result: InboxResult) : Exception()

    // ----- taking in a share -----

    /** Starts a saved, not yet sorted entry. [files] is how many shared files are about to be added to it. */
    suspend fun startShare(files: Int): Long =
        inbox.insert(InboxDraft(missingCount = files, createdAt = now(), updatedAt = now()))

    /** Adds a message. A Ready draft that gets something new goes back to Collecting. */
    suspend fun addText(draftId: Long, text: String): AddOutcome {
        val clean = text.trim()
        if (clean.isEmpty()) return AddOutcome.UNREADABLE
        val hash = sha256(clean.toByteArray())
        return db.withTransaction {
            val d = inbox.draft(draftId)
            if (d == null || d.state == InboxState.ADDED) return@withTransaction AddOutcome.REFUSED
            val items = inbox.items(draftId)
            if (items.any { it.hash == hash }) return@withTransaction AddOutcome.REPEAT
            inbox.insert(InboxItem(draftId = draftId, type = InboxItemType.TEXT, text = clean, hash = hash, sortOrder = items.nextOrder()))
            touch(d.withNewContent())
            AddOutcome.ADDED
        }
    }

    /**
     * Saves one photo. A photo already on the draft is left out. [fromShare] is true for the files of a
     * share that is being saved, which are counted until they arrive.
     */
    suspend fun addPhoto(draftId: Long, bytes: ByteArray, fromShare: Boolean = true): AddOutcome {
        val hash = sha256(bytes)
        fun InboxDraft.counted() = if (fromShare) copy(missingCount = (missingCount - 1).coerceAtLeast(0)) else this
        if (inbox.items(draftId).any { it.hash == hash }) {
            if (fromShare) db.withTransaction { inbox.draft(draftId)?.let { touch(it.counted()) } }
            return AddOutcome.REPEAT
        }
        val path = photos.importBytes(bytes) ?: return AddOutcome.UNREADABLE
        val outcome = db.withTransaction {
            val d = inbox.draft(draftId)
            if (d == null || d.state == InboxState.ADDED) return@withTransaction AddOutcome.REFUSED
            val items = inbox.items(draftId)
            if (items.any { it.hash == hash }) return@withTransaction AddOutcome.REPEAT
            inbox.insert(InboxItem(draftId = draftId, type = InboxItemType.PHOTO, filePath = path, hash = hash, sortOrder = items.nextOrder()))
            touch(d.counted().withNewContent())
            AddOutcome.ADDED
        }
        if (outcome != AddOutcome.ADDED) photos.delete(path)
        return outcome
    }

    private fun List<InboxItem>.nextOrder() = (maxOfOrNull { it.sortOrder } ?: -1) + 1

    private fun InboxDraft.withNewContent() = if (state == InboxState.READY) copy(state = InboxState.COLLECTING) else this

    /**
     * Takes ownership of a video already copied into the app; one that is not kept is deleted. [fromShare]
     * is as for [addPhoto].
     */
    suspend fun addVideo(draftId: Long, v: VideoStore.Saved, fromShare: Boolean = true): AddOutcome {
        val outcome = db.withTransaction {
            val d = inbox.draft(draftId)
            if (d == null || d.state == InboxState.ADDED) return@withTransaction AddOutcome.REFUSED
            val counted = if (fromShare) d.copy(missingCount = (d.missingCount - 1).coerceAtLeast(0)) else d
            val items = inbox.items(draftId)
            if (v.hash.isNotEmpty() && items.any { it.hash == v.hash }) {
                if (fromShare) touch(counted)
                return@withTransaction AddOutcome.REPEAT
            }
            inbox.insert(
                InboxItem(
                    draftId = draftId, type = InboxItemType.VIDEO, filePath = v.path, thumbPath = v.thumbPath,
                    durationMs = v.durationMs, sizeBytes = v.sizeBytes, hash = v.hash, sortOrder = items.nextOrder(),
                ),
            )
            touch(counted.withNewContent())
            AddOutcome.ADDED
        }
        if (outcome != AddOutcome.ADDED) videos.delete(v.path, v.thumbPath)
        return outcome
    }

    /** The videos of the saree an added draft became. */
    suspend fun sareeVideos(sareeId: Long): List<SareeVideo> = db.sareeVideoDao().get(sareeId)

    // ----- choosing where a share goes -----

    /** Makes the saved share a draft of its own. */
    suspend fun keepAsNewDraft(stagedId: Long): InboxResult = db.withTransaction {
        val d = inbox.draft(stagedId) ?: return@withTransaction InboxResult.Gone
        if (d.state != InboxState.UNSORTED) return@withTransaction InboxResult.Ok(d.id)
        if (inbox.items(d.id).isEmpty()) return@withTransaction InboxResult.Invalid("There is nothing to keep in the inbox.")
        touch(d.copy(state = InboxState.COLLECTING))
        InboxResult.Ok(d.id)
    }

    /** Moves the saved share's messages, photos and videos into a draft, leaving out ones the draft already has. */
    suspend fun addToDraft(stagedId: Long, targetId: Long): InboxResult {
        val dropped = mutableListOf<InboxItem>()
        val result = db.withTransaction {
            val staged = inbox.draft(stagedId) ?: return@withTransaction InboxResult.Gone
            val target = inbox.draft(targetId) ?: return@withTransaction InboxResult.Invalid("That draft was deleted")
            if (staged.state != InboxState.UNSORTED) return@withTransaction InboxResult.Invalid("This share was already added")
            if (target.state == InboxState.ADDED || target.state == InboxState.UNSORTED) {
                return@withTransaction InboxResult.Invalid("That draft can no longer be added to")
            }
            val existing = inbox.items(targetId)
            val hashes = existing.map { it.hash }.filter { it.isNotEmpty() }.toMutableSet()
            var order = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            var added = 0
            inbox.items(stagedId).forEach { item ->
                if (item.hash.isNotEmpty() && !hashes.add(item.hash)) dropped += item
                else {
                    inbox.update(item.copy(draftId = targetId, sortOrder = order++))
                    added++
                }
            }
            inbox.delete(staged)
            if (added > 0 || staged.missingCount > 0) {
                touch(target.copy(state = InboxState.COLLECTING, missingCount = target.missingCount + staged.missingCount))
            }
            InboxResult.Ok(targetId)
        }
        if (result is InboxResult.Ok) dropped.forEach { deleteFile(it) }
        return result
    }

    /** Copies the share's files for the add-saree screen. Null when the share is gone. */
    suspend fun copiesForNewSaree(stagedId: Long): StagedForSaree? {
        inbox.draft(stagedId) ?: return null
        val items = inbox.items(stagedId)
        return StagedForSaree(
            stagedId,
            items.filter { it.type == InboxItemType.TEXT }.joinToString("\n") { it.text },
            items.filter { it.type == InboxItemType.PHOTO }.mapNotNull { photos.duplicate(it.filePath) },
            items.filter { it.type == InboxItemType.VIDEO }.mapNotNull { v ->
                videos.duplicate(v.filePath, v.thumbPath)?.let { VideoDraft(it.first, it.second, v.durationMs, v.sizeBytes) }
            },
        )
    }

    // ----- working on a draft -----

    /**
     * Saves the fields and photo labels. A change made on the phone sends a Ready draft back to Collecting;
     * a review on the laptop ([review] true) keeps it Ready. Saving without a change does nothing.
     */
    suspend fun saveFields(id: Long, f: InboxFields, expectedRev: Int?, review: Boolean): InboxResult = guarded {
        db.withTransaction {
            val d = editable(id, expectedRev)
            if (f.wholesalerId != 0L && f.wholesalerId != d.wholesalerId && db.wholesalerDao().get(f.wholesalerId) == null) refuse("Choose a supplier")
            if (f.wholesalePrice != null && f.wholesalePrice < 0) refuse("The price cannot be negative")
            if (f.margin != null && f.margin < 0) refuse("The selling price cannot be below the supplier cost")
            val items = inbox.items(id)
            val labelled = items.map { if (it.type == InboxItemType.PHOTO && it.id in f.labels) it.copy(label = f.labels.getValue(it.id).trim()) else it }
            val used = labelled.map { it.label.lowercase() }.filter { it.isNotEmpty() }
            if (used.size != used.distinct().size) refuse("Two photos have the same label. Give each photo its own.")
            val next = d.copy(
                wholesalerId = f.wholesalerId, name = f.name.trim(), code = f.code.trim(), notes = f.notes.trim(),
                wholesalePrice = f.wholesalePrice, margin = f.margin,
            )
            val changedLabels = labelled.filterIndexed { i, it -> it != items[i] }
            if (next == d && changedLabels.isEmpty()) return@withTransaction InboxResult.Ok(id)
            changedLabels.forEach { inbox.update(it) }
            touch(if (review) next else next.copy(state = InboxState.COLLECTING))
            InboxResult.Ok(id)
        }
    }

    /** Takes one message or photo off a draft and deletes its file. */
    suspend fun removeItem(draftId: Long, itemId: Long, expectedRev: Int?, review: Boolean): InboxResult {
        var removed: InboxItem? = null
        val result = guarded {
            db.withTransaction {
                val d = editable(draftId, expectedRev)
                val item = inbox.items(draftId).firstOrNull { it.id == itemId } ?: return@withTransaction InboxResult.Ok(draftId)
                inbox.deleteItem(itemId)
                removed = item
                val photosLeft = inbox.items(draftId).any { it.type == InboxItemType.PHOTO }
                touch(if (review && photosLeft) d else d.copy(state = InboxState.COLLECTING))
                InboxResult.Ok(draftId)
            }
        }
        removed?.let { deleteFile(it) }
        return result
    }

    /** "I have seen that some shared files are missing." */
    suspend fun dismissMissing(id: Long) = db.withTransaction {
        val d = inbox.draft(id) ?: return@withTransaction
        if (d.missingCount > 0) touch(d.copy(missingCount = 0))
    }

    /** The collection is complete. Prices and names can come later; photos cannot. */
    suspend fun markReady(id: Long, expectedRev: Int?): InboxResult = guarded {
        db.withTransaction {
            val d = editable(id, expectedRev)
            if (inbox.items(id).none { it.type == InboxItemType.PHOTO }) refuse("Add at least one photo first")
            if (d.state != InboxState.READY) touch(d.copy(state = InboxState.READY))
            InboxResult.Ok(id)
        }
    }

    /** Deletes a draft or an unsorted share and the files it still owns. An added saree is not touched. */
    suspend fun delete(id: Long): Boolean {
        var owned: List<InboxItem> = emptyList()
        val done = db.withTransaction {
            val d = inbox.draft(id) ?: return@withTransaction false
            owned = inbox.items(id)
            inbox.delete(d)
            true
        }
        if (done) owned.forEach { deleteFile(it) }
        return done
    }

    suspend fun warnings(id: Long): InboxWarnings {
        val d = inbox.draft(id) ?: return InboxWarnings(emptyMap(), false, false)
        val all = inbox.allItems()
        val open = inbox.drafts().filter { it.state != InboxState.UNSORTED }.associateBy { it.id }
        val same = all.filter { it.draftId == id && it.type == InboxItemType.PHOTO }.mapNotNull { mine ->
            val others = all.filter { it.draftId != id && it.draftId in open && it.hash == mine.hash }.map { it.draftId }.distinct()
            if (others.isEmpty()) null else mine.id to others
        }.toMap()
        val added = d.state == InboxState.ADDED
        val sameName = !added && d.name.isNotBlank() &&
            (db.sareeDao().countSameName(d.name) > 0 || open.values.any { it.id != id && it.state != InboxState.ADDED && it.name.equals(d.name, true) })
        val sameCode = !added && d.code.isNotBlank() && d.wholesalerId != 0L &&
            (db.sareeDao().countSameCode(d.wholesalerId, d.code, 0) > 0 ||
                open.values.any { it.id != id && it.state != InboxState.ADDED && it.wholesalerId == d.wholesalerId && it.code.equals(d.code, true) })
        return InboxWarnings(same, sameName, sameCode)
    }

    // ----- adding to the catalogue -----

    /**
     * Turns a Ready draft into one saree, all or nothing: the saree takes the photo and video files and the draft is
     * marked Added. Asking again for an added draft returns the same saree.
     */
    suspend fun convert(id: Long, expectedRev: Int): InboxResult {
        // Reading colors from the photos is slow, so it is done before the database is locked.
        val detected = inbox.items(id).filter { it.type == InboxItemType.PHOTO && it.label.isEmpty() }
            .associate { it.id to photos.colorShares(it.filePath).firstOrNull()?.color }
        return guarded {
            db.withTransaction {
                val d = inbox.draft(id) ?: return@withTransaction InboxResult.Gone
                if (d.state == InboxState.ADDED) {
                    return@withTransaction d.sareeId?.let { InboxResult.Ok(it) } ?: InboxResult.Invalid("This draft was added, and that saree was deleted since")
                }
                if (d.rev != expectedRev) return@withTransaction InboxResult.Conflict
                if (d.state != InboxState.READY) refuse("Mark the draft Ready first")
                val wholesaler = db.wholesalerDao().get(d.wholesalerId)
                if (wholesaler == null || wholesaler.isArchived) refuse("Choose a supplier")
                if (d.name.isBlank()) refuse("Enter the saree name")
                val price = d.wholesalePrice?.takeIf { it > 0 } ?: refuse("Enter the supplier cost")
                val margin = d.margin ?: refuse("Enter the selling price")
                if (db.sareeDao().countSameName(d.name) > 0) refuse("A saree named ${d.name} already exists. Use a different name.")
                val pictures = inbox.items(id).filter { it.type == InboxItemType.PHOTO }
                if (pictures.isEmpty()) refuse("Add at least one photo first")
                val colors = colorsFor(pictures, detected)
                val clips = inbox.items(id).filter { it.type == InboxItemType.VIDEO && it.filePath.isNotEmpty() }
                // Release first, then save: if the save is refused, the whole transaction is undone.
                pictures.forEach { inbox.update(it.copy(filePath = "")) }
                clips.forEach { inbox.update(it.copy(filePath = "", thumbPath = "")) }
                val saved = sareeService.save(
                    SareeDraft(
                        wholesalerId = d.wholesalerId, name = d.name, code = d.code, price = price, margin = margin,
                        status = SareeStatus.NOT_POSTED, notes = d.notes, photoPaths = pictures.map { it.filePath }, colors = colors,
                        videos = clips.map { VideoDraft(it.filePath, it.thumbPath, it.durationMs, it.sizeBytes) },
                    ),
                )
                val sareeId = when (saved) {
                    is SaveResult.Saved -> saved.id
                    is SaveResult.Invalid -> refuse(saved.message)
                    SaveResult.Conflict -> refuse("The saree could not be saved. Try again.")
                }
                touch(d.copy(state = InboxState.ADDED, sareeId = sareeId, missingCount = 0))
                InboxResult.Ok(sareeId)
            }
        }
    }

    /**
     * The phone's Add to Catalogue: saves what is on the screen as a review, so the draft stays Ready if the
     * saree is refused, then adds it with [convert]. A draft already added gives back its saree.
     */
    suspend fun addFromPhone(id: Long, f: InboxFields, expectedRev: Int): InboxResult {
        var rev = expectedRev
        val saved = guarded {
            db.withTransaction {
                val d = inbox.draft(id) ?: return@withTransaction InboxResult.Gone
                if (d.state == InboxState.ADDED) return@withTransaction InboxResult.Ok(id)
                if (d.state != InboxState.READY) refuse("Mark the draft Ready first")
                saveFields(id, f, expectedRev, review = true).also { rev = inbox.draft(id)?.rev ?: expectedRev }
            }
        }
        return if (saved is InboxResult.Ok) convert(id, rev) else saved
    }

    /** One color per photo, no name used twice: the label if there is one, else what the photo looks like. */
    private fun colorsFor(pictures: List<InboxItem>, detected: Map<Long, com.saayu.collection.domain.NamedColor?>): List<ColorDraft> {
        val used = pictures.map { it.label.lowercase() }.filter { it.isNotEmpty() }.toMutableSet()
        return pictures.mapNotNull { p ->
            if (p.label.isNotEmpty()) {
                val known = SareeColors.byName(p.label)
                ColorDraft(p.label, known?.let { SareeColors.hexString(it.hex) }.orEmpty(), ColorSource.TYPED, p.filePath)
            } else {
                val found = detected[p.id] ?: return@mapNotNull null
                var name = found.name
                var n = 2
                while (!used.add(name.lowercase())) name = "${found.name} ${n++}"
                ColorDraft(name, SareeColors.hexString(found.hex), ColorSource.SUGGESTED, p.filePath)
            }
        }
    }

    // ----- helpers -----

    private suspend fun editable(id: Long, expectedRev: Int?): InboxDraft {
        val d = inbox.draft(id) ?: throw Refused(InboxResult.Gone)
        if (d.state == InboxState.ADDED) refuse("This draft was already added to the catalogue")
        if (expectedRev != null && expectedRev != d.rev) throw Refused(InboxResult.Conflict)
        return d
    }

    private fun refuse(message: String): Nothing = throw Refused(InboxResult.Invalid(message))

    /** Runs a change; a refusal thrown inside the transaction has already undone it. */
    private suspend fun guarded(block: suspend () -> InboxResult): InboxResult =
        try { block() } catch (e: Refused) { e.result }

    private suspend fun touch(d: InboxDraft) = inbox.update(d.copy(rev = d.rev + 1, updatedAt = now()))

    private fun deleteFile(item: InboxItem) {
        if (item.filePath.isEmpty()) return
        if (item.type == InboxItemType.VIDEO) videos.delete(item.filePath, item.thumbPath) else photos.delete(item.filePath)
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
