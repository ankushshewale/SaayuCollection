package com.saayu.collection.ui.inbox

import com.saayu.collection.data.InboxDraft
import com.saayu.collection.data.InboxItem
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.SareePhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftCardTest {
    private fun photo(path: String) = InboxItem(draftId = 1, type = InboxItemType.PHOTO, filePath = path)
    private fun sareePhoto(path: String) = SareePhoto(sareeId = 5, filePath = path)

    @Test fun collectingAndReadyShowTheirOwnPhotos() {
        for (state in listOf(InboxState.COLLECTING, InboxState.READY)) {
            val card = DraftCard(InboxDraft(id = 1, state = state), listOf(photo("a"), photo("b")))
            assertNull(card.added)
            assertEquals("a", card.cover)
            assertEquals(2, card.photoCount)
        }
    }

    @Test fun addedShowsTheSareesPhotos() {
        val card = DraftCard(InboxDraft(id = 1, state = InboxState.ADDED, sareeId = 5), listOf(photo(""), photo("")), listOf(sareePhoto("x")))
        assertEquals("x", card.cover)
        assertEquals(1, card.photoCount)
    }

    @Test fun addedWithoutPhotosOrSareeHasNoCover() {
        val empty = DraftCard(InboxDraft(id = 1, state = InboxState.ADDED, sareeId = 5), listOf(photo("")))
        assertNull(empty.cover)
        assertEquals(false, empty.added?.sareeDeleted)
        val deleted = DraftCard(InboxDraft(id = 1, state = InboxState.ADDED), listOf(photo("")))
        assertNull(deleted.cover)
        assertTrue(deleted.added!!.sareeDeleted)
    }
}
