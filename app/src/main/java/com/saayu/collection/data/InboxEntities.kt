package com.saayu.collection.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** UNSORTED is a share that was saved but not yet put anywhere. ADDED drafts have become a saree. */
enum class InboxState { UNSORTED, COLLECTING, READY, ADDED }
enum class InboxItemType { TEXT, PHOTO, VIDEO }

/**
 * A supplier collection being put together before it becomes one saree. Money stays empty until a person
 * enters it; [wholesalerId] 0 means not chosen yet. [rev] goes up on every change.
 */
@Entity(
    tableName = "inbox_draft",
    foreignKeys = [ForeignKey(Saree::class, ["id"], ["sareeId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("sareeId")],
)
data class InboxDraft(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val state: InboxState = InboxState.UNSORTED,
    val wholesalerId: Long = 0,
    val name: String = "",
    val code: String = "",
    val notes: String = "",
    val wholesalePrice: Int? = null,
    val margin: Int? = null,
    val rev: Int = 1,
    /** Shared files not (or not yet) saved. More than zero after sharing finished means something was lost. */
    val missingCount: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val sareeId: Long? = null,
)

/**
 * One shared message, photo or video. The draft owns [filePath] until it becomes a saree; then the path is
 * cleared (the saree owns the file) but the row stays, so the message and the photo's [hash] are not lost.
 */
@Entity(
    tableName = "inbox_item",
    foreignKeys = [ForeignKey(InboxDraft::class, ["id"], ["draftId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("draftId"), Index("hash")],
)
data class InboxItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val draftId: Long,
    val type: InboxItemType,
    val text: String = "",
    val filePath: String = "",
    val thumbPath: String = "",
    val durationMs: Long = 0,
    val sizeBytes: Long = 0,
    /** SHA-256 of what was shared (the original bytes, before the photo is made smaller). */
    val hash: String = "",
    /** The color or label of a photo; no two photos of a draft may share one. */
    val label: String = "",
    val sortOrder: Int = 0,
)

/**
 * The photos an ADDED draft shows. It owns none any more, so they are read from the saree it became: [cover]
 * and [count] are what that saree has now. Nothing is copied and nothing is written.
 */
data class AddedPhotos(val cover: String?, val count: Int, val sareeDeleted: Boolean) {
    companion object {
        /** [photos] are the linked saree's, cover first. A null [sareeId] means that saree was deleted. */
        fun of(sareeId: Long?, photos: List<SareePhoto>) =
            if (sareeId == null) AddedPhotos(null, 0, true) else AddedPhotos(photos.firstOrNull()?.filePath, photos.size, false)
    }
}

@Dao
interface InboxDao {
    @Query("SELECT * FROM inbox_draft ORDER BY updatedAt DESC, id DESC")
    fun observeDrafts(): Flow<List<InboxDraft>>

    @Query("SELECT * FROM inbox_draft ORDER BY updatedAt DESC, id DESC")
    suspend fun drafts(): List<InboxDraft>

    @Query("SELECT * FROM inbox_draft WHERE id = :id")
    suspend fun draft(id: Long): InboxDraft?

    @Query("SELECT * FROM inbox_draft WHERE id = :id")
    fun observeDraft(id: Long): Flow<InboxDraft?>

    @Insert
    suspend fun insert(draft: InboxDraft): Long

    @Update
    suspend fun update(draft: InboxDraft)

    @Delete
    suspend fun delete(draft: InboxDraft)

    @Query("SELECT * FROM inbox_item ORDER BY draftId, sortOrder, id")
    fun observeItems(): Flow<List<InboxItem>>

    @Query("SELECT * FROM inbox_item ORDER BY draftId, sortOrder, id")
    suspend fun allItems(): List<InboxItem>

    @Query("SELECT * FROM inbox_item WHERE draftId = :draftId ORDER BY sortOrder, id")
    suspend fun items(draftId: Long): List<InboxItem>

    @Query("SELECT * FROM inbox_item WHERE draftId = :draftId ORDER BY sortOrder, id")
    fun observeItemsOf(draftId: Long): Flow<List<InboxItem>>

    @Insert
    suspend fun insert(item: InboxItem): Long

    @Update
    suspend fun update(item: InboxItem)

    @Query("DELETE FROM inbox_item WHERE id = :id")
    suspend fun deleteItem(id: Long)

    @Query("SELECT COUNT(*) FROM inbox_item WHERE filePath = :path")
    suspend fun countPath(path: String): Int
}
