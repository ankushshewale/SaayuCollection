package com.saayu.collection.ui.inbox

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.AddOutcome
import com.saayu.collection.data.AddedPhotos
import com.saayu.collection.data.InboxDraft
import com.saayu.collection.data.InboxFields
import com.saayu.collection.data.InboxItem
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.InboxResult
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.InboxWarnings
import com.saayu.collection.data.SareePhoto
import com.saayu.collection.data.SareeVideo
import com.saayu.collection.data.Wholesaler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A draft as the lists show it. */
data class DraftCard(
    val draft: InboxDraft, val items: List<InboxItem>, val sareePhotos: List<SareePhoto> = emptyList(),
    /** When the saree of an added draft joined the catalogue; null once that saree is gone. */
    val sareeAddedAt: Long? = null,
    val sareeVideos: List<SareeVideo> = emptyList(),
) {
    /** The date the list files it under: when it came in, or for an added draft when it became a saree. */
    val listedAt: Long? get() = if (draft.state == InboxState.ADDED) sareeAddedAt else draft.createdAt
    val photos get() = items.filter { it.type == InboxItemType.PHOTO }
    val videos get() = items.filter { it.type == InboxItemType.VIDEO }
    /** An added draft's videos belong to its saree, so they are counted there. */
    val videoCount: Int get() = if (added != null) sareeVideos.size else videos.size
    /** The first video's picture, for a draft that has no photo. */
    val videoThumb: String? get() = (if (added != null) sareeVideos.map { it.thumbPath } else videos.map { it.thumbPath }).firstOrNull { it.isNotEmpty() }
    /** Set for an added draft, whose photos now belong to its saree. */
    val added: AddedPhotos? get() = if (draft.state == InboxState.ADDED) AddedPhotos.of(draft.sareeId, sareePhotos) else null
    val photoCount: Int get() = added?.count ?: photos.size
    val cover: String? get() = added?.let { it.cover } ?: photos.firstOrNull { it.filePath.isNotEmpty() }?.filePath
    val title: String
        get() = draft.name.ifBlank {
            items.firstOrNull { it.type == InboxItemType.TEXT }?.text?.lineSequence()?.firstOrNull { it.isNotBlank() }?.take(50)
                ?: "Draft ${draft.id}"
        }
}

/** Everything in the inbox: the lists, the count on the Sarees screen and the share chooser. */
class InboxViewModel(private val c: AppContainer) : ViewModel() {
    private val dao = c.database.inboxDao()

    private val sareePhotos = c.database.sareePhotoDao().observeAll()

    private val sarees = c.database.sareeDao().observe(0)

    private val sareeVideos = c.database.sareeVideoDao().observeAll()

    val cards: StateFlow<List<DraftCard>?> = combine(dao.observeDrafts(), dao.observeItems(), sareePhotos, sarees, sareeVideos) { drafts, items, photos, all, clips ->
        val videosOf = clips.groupBy { it.sareeId }
        val addedAt = all.associate { it.id to it.createdAt }
        val byDraft = items.groupBy { it.draftId }
        val bySaree = photos.groupBy { it.sareeId }
        drafts.map { d -> DraftCard(d, byDraft[d.id].orEmpty(), d.sareeId?.let { bySaree[it] }.orEmpty(), d.sareeId?.let { addedAt[it] }, d.sareeId?.let { videosOf[it] }.orEmpty()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val busy = c.shareIntake.busy
    val later = c.shareIntake.later
    var error by mutableStateOf<String?>(null)
        private set

    fun putOff(id: Long) {
        error = null
        c.shareIntake.putOff(id)
    }

    fun askAgain(id: Long) = c.shareIntake.askAgain(id)

    private fun choose(action: suspend () -> InboxResult, onDone: (Long) -> Unit) {
        viewModelScope.launch {
            when (val r = action()) {
                is InboxResult.Ok -> { error = null; onDone(r.id) }
                is InboxResult.Invalid -> error = r.message
                else -> error = null
            }
        }
    }

    fun newDraft(share: Long, onDone: (Long) -> Unit) = choose({ c.inbox.keepAsNewDraft(share).also { c.shipping.sweepShares() } }, onDone)

    fun addTo(share: Long, target: Long, onDone: (Long) -> Unit) = choose({ c.inbox.addToDraft(share, target).also { c.shipping.sweepShares() } }, onDone)

    /** True while a share is being turned into parcels, so it is not chosen twice. */
    var sorting by mutableStateOf(false)
        private set

    fun toParcels(share: Long, onDone: () -> Unit) {
        if (sorting) return
        sorting = true
        viewModelScope.launch {
            val added = c.shipping.takeShare(share)
            sorting = false
            if (added > 0) {
                c.shipping.readInBackground()
                onDone()
            } else error = "The photos could not be added to the Shipping Inbox"
        }
    }

    fun addSareeNow(share: Long, onReady: () -> Unit) {
        viewModelScope.launch {
            val staged = c.inbox.copiesForNewSaree(share) ?: return@launch
            c.pendingStagedShare = staged
            putOff(share)
            onReady()
        }
    }

    fun discard(share: Long) {
        viewModelScope.launch {
            c.inbox.delete(share)
            c.shipping.sweepShares()
            error = null
        }
    }
}

/** What is typed on the draft screen. */
data class DraftForm(
    val wholesalerId: Long = 0,
    val name: String = "",
    val code: String = "",
    val notes: String = "",
    val price: String = "",
    val margin: String = "",
    val labels: Map<Long, String> = emptyMap(),
    /** No margin is saved or typed, so [margin] follows the chosen wholesaler's default. */
    val marginIsDefault: Boolean = false,
) {
    /** [margin] as the default of the chosen wholesaler, unless one was saved or typed. 0 is a margin; blank is none. */
    fun withDefaultMargin(wholesalers: List<Wholesaler>): DraftForm =
        if (!marginIsDefault) this
        else copy(margin = wholesalers.firstOrNull { it.id == wholesalerId }?.defaultMargin?.toString().orEmpty())

    fun fields() = InboxFields(wholesalerId, name, code, notes, price.toIntOrNull(), margin.toIntOrNull(), labels)

    companion object {
        fun of(d: InboxDraft, items: List<InboxItem>) = DraftForm(
            d.wholesalerId, d.name, d.code, d.notes, d.wholesalePrice?.toString().orEmpty(), d.margin?.toString().orEmpty(),
            items.filter { it.type == InboxItemType.PHOTO }.associate { it.id to it.label },
            marginIsDefault = d.margin == null && d.state != InboxState.ADDED,
        )
    }
}

class InboxDraftViewModel(private val c: AppContainer, private val draftId: Long) : ViewModel() {
    private val dao = c.database.inboxDao()

    val wholesalers = c.wholesalers.observeActive().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _card = MutableStateFlow<DraftCard?>(null)
    val card: StateFlow<DraftCard?> = _card.asStateFlow()

    var form by mutableStateOf(DraftForm())
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var warnings by mutableStateOf(InboxWarnings(emptyMap(), false, false))
        private set
    var adding by mutableStateOf(false)
        private set
    var gone by mutableStateOf(false)
        private set
    /** True while Add to Catalogue runs; nothing else saves the draft meanwhile. */
    var publishing by mutableStateOf(false)
        private set

    /** What [form] was filled from, and that version's revision: saving over a newer one is refused. */
    private var base = DraftForm()
    private var baseRev = 0

    private val dirty get() = form.copy(labels = form.labels.filterValues { it.isNotEmpty() }) != base.copy(labels = base.labels.filterValues { it.isNotEmpty() })

    init {
        viewModelScope.launch {
            combine(dao.observeDraft(draftId), dao.observeItemsOf(draftId), c.wholesalers.observeActive()) { d, items, whs ->
                d?.let { DraftCard(it, items) } to whs
            }.collect { (card, whs) ->
                if (card == null) {
                    gone = true
                    return@collect
                }
                _card.value = card
                // The default is part of what is shown, not a change: opening a draft writes nothing.
                val stored = DraftForm.of(card.draft, card.items).withDefaultMargin(whs)
                if (!dirty) {
                    form = stored
                    base = stored
                    baseRev = card.draft.rev
                } else if (stored.copy(labels = emptyMap()) == base.copy(labels = emptyMap()) && base.labels.all { (k, v) -> stored.labels[k] == null || stored.labels[k] == v }) {
                    // Only messages or photos changed elsewhere: keep what is typed.
                    baseRev = card.draft.rev
                }
                warnings = c.inbox.warnings(draftId)
            }
        }
    }

    fun change(f: (DraftForm) -> DraftForm) {
        form = f(form).withDefaultMargin(wholesalers.value)
        message = null
    }

    /** Saves what is typed, if anything changed. [then] runs only when there is nothing left to fix. */
    fun save(then: () -> Unit = {}) {
        viewModelScope.launch {
            if (saveNow()) then()
        }
    }

    private suspend fun saveNow(): Boolean {
        if (publishing) return false
        val current = _card.value ?: return true
        if (current.draft.state == InboxState.ADDED || !dirty) return true
        val sent = form
        return when (val r = c.inbox.saveFields(draftId, sent.fields(), baseRev, review = false)) {
            is InboxResult.Ok -> {
                base = sent
                baseRev = dao.draft(draftId)?.rev ?: baseRev
                true
            }
            is InboxResult.Invalid -> { message = r.message; false }
            InboxResult.Conflict -> {
                if (!showNewer()) return true
                message = "This draft was changed on the laptop. The latest is shown; make your change again."
                false
            }
            InboxResult.Gone -> true
        }
    }

    /** Shows the stored version instead of writing over it. False when the draft is gone. */
    private suspend fun showNewer(): Boolean {
        val d = dao.draft(draftId) ?: return false
        base = DraftForm.of(d, dao.items(draftId)).withDefaultMargin(wholesalers.value)
        form = base
        baseRev = d.rev
        return true
    }

    /** Adds a Ready draft to the catalogue with what is on the screen. [onAdded] runs once it is a saree. */
    fun addToCatalogue(onAdded: () -> Unit) {
        if (publishing || adding) return
        publishing = true
        message = null
        viewModelScope.launch {
            val sent = form
            try {
                when (val r = c.inbox.addFromPhone(draftId, sent.fields(), baseRev)) {
                    is InboxResult.Ok -> {
                        base = sent
                        onAdded()
                    }
                    is InboxResult.Invalid -> {
                        // What is on the screen stays there; what could be saved is the new starting point.
                        if (showNewer()) form = sent
                        message = r.message
                    }
                    InboxResult.Conflict -> {
                        showNewer()
                        message = "This draft was changed on the laptop. The latest is shown; check it and tap Add to Catalogue again."
                    }
                    InboxResult.Gone -> Unit
                }
            } finally {
                publishing = false
            }
        }
    }

    fun markReady() {
        viewModelScope.launch {
            if (!saveNow()) return@launch
            val r = c.inbox.markReady(draftId, null)
            if (r is InboxResult.Invalid) message = r.message
        }
    }

    fun removeItem(id: Long) {
        viewModelScope.launch {
            c.inbox.removeItem(draftId, id, null, review = false)
            form = form.copy(labels = form.labels - id)
            base = base.copy(labels = base.labels - id)
        }
    }

    fun addMessage(text: String) {
        viewModelScope.launch {
            if (c.inbox.addText(draftId, text) == AddOutcome.REPEAT) message = "That message is already on this draft"
        }
    }

    fun addPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            adding = true
            message = c.shareIntake.addPicked(draftId, uris)
            adding = false
        }
    }

    fun dismissMissing() {
        viewModelScope.launch { c.inbox.dismissMissing(draftId) }
    }

    fun delete() {
        viewModelScope.launch { c.inbox.delete(draftId) }
    }
}
