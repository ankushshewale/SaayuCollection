package com.saayu.collection.ui.shipping

import com.saayu.collection.domain.LabelRegion
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.PendingParcel
import com.saayu.collection.data.Pick
import com.saayu.collection.data.ShippingBoard
import com.saayu.collection.data.ShippingResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Parcels waiting plus photos of shares not sorted yet: the number shown on Home and Orders. */
fun pendingParcels(c: AppContainer): Flow<Int> = combine(
    c.database.shippingDao().observePendingCount(), c.database.inboxDao().observeDrafts(), c.database.inboxDao().observeItems(),
) { parcels, drafts, items ->
    val unsorted = drafts.filter { it.state == InboxState.UNSORTED }.map { it.id }.toSet()
    parcels + items.count { it.draftId in unsorted && it.type == InboxItemType.PHOTO }
}

/** What the confirm sheet showed: confirm refuses if any of it changed since. */
data class Reviewing(val parcelId: Long, val rev: Int, val picks: List<Pick>)

data class Shipped(val orderIds: List<Long>, val name: String, val courier: String, val docket: String)

@OptIn(ExperimentalCoroutinesApi::class)
class ParcelsViewModel(private val c: AppContainer) : ViewModel() {
    private val dao = c.database.shippingDao()

    val board: StateFlow<ShippingBoard?> = combine(dao.observeParcels(), dao.observePhotos(), c.orders.observeAll(), c.payments.observeAll()) { _, _, _, _ -> }
        .mapLatest { c.shipping.board() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val progress = c.shipping.progress

    /** Photos of shares that were put off and are not sorted yet. */
    val unsorted: StateFlow<List<Pair<Long, Int>>> = combine(c.database.inboxDao().observeDrafts(), c.database.inboxDao().observeItems()) { drafts, items ->
        drafts.filter { it.state == InboxState.UNSORTED }.map { d -> d.id to items.count { it.draftId == d.id && it.type == InboxItemType.PHOTO } }
            .filter { it.second > 0 }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The parcel being reviewed, or 0 for the list. */
    var openId by mutableStateOf(0L)
        private set
    var step by mutableStateOf(0)
    var reviewing by mutableStateOf<Reviewing?>(null)
        private set
    var shipped by mutableStateOf<Shipped?>(null)
        private set
    var countdown by mutableStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)
    /** True while the part in view is being read. */
    var rereading by mutableStateOf(false)
        private set
    /** The part last read, per parcel, shown beside the docket. */
    var readParts by mutableStateOf(mapOf<Long, Pair<String, LabelRegion>>())
        private set
    private var chosen by mutableStateOf(mapOf<Long, List<Long>>())
    private var later = mutableSetOf<Long>()
    private var timer: Job? = null
    private var openFirst = false

    fun picks(p: PendingParcel): List<Long> = chosen[p.parcel.id] ?: listOfNotNull(p.preselected)

    fun pick(parcelId: Long, orderIds: List<Long>) {
        chosen = chosen + (parcelId to orderIds)
    }

    fun putOffReason(id: Long) = id in later

    fun open(id: Long) {
        stopCountdown()
        openId = id
        step = 0
        shipped = null
        reviewing = null
        message = null
        later.remove(id)
    }

    fun toList() {
        stopCountdown()
        openId = 0
        shipped = null
        reviewing = null
    }

    fun decideLater() {
        later.add(openId)
        toList()
    }

    /** After a share or a pick of photos: show the first one as soon as it has been read. */
    fun openFirstWhenRead() {
        openFirst = true
        viewModelScope.launch {
            c.shipping.readPending()
            val first = c.shipping.board().pending.firstOrNull()
            if (openFirst && openId == 0L && first != null) open(first.parcel.id)
            openFirst = false
        }
    }

    /** The next parcel worth reviewing now: not put off, and with an order to give it. */
    fun next(board: ShippingBoard): PendingParcel? {
        val list = board.pending.filter { it.parcel.id !in later && (it.candidates.isNotEmpty() || picks(it).isNotEmpty() || it.parcel.docket.isEmpty()) }
        return list.firstOrNull { it.parcel.id > openId } ?: list.firstOrNull()
    }

    private fun act(action: suspend () -> ShippingResult) {
        viewModelScope.launch {
            val r = action()
            message = (r as? ShippingResult.Refused)?.message
        }
    }

    fun setCourier(id: Long, courier: String) = act { c.shipping.setCourier(id, courier) }
    fun setDocket(id: Long, docket: String) = act { c.shipping.setDocket(id, docket) }
    fun keepSeparate(id: Long) = act { c.shipping.keepSeparate(id) }

    fun group(id: Long, into: Long) {
        act { c.shipping.group(id, into) }
        open(into)
    }

    fun discard(id: Long) {
        toList()
        act { c.shipping.discard(id) }
    }

    fun addPhotos(uris: List<Uri>, read: (Uri) -> ByteArray?) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var failed = 0
            uris.forEach { uri -> if (runCatching { read(uri)?.let { c.shipping.addPhoto(it) } }.getOrNull() == null) failed++ }
            message = "$failed could not be added".takeIf { failed > 0 }
            openFirstWhenRead()
        }
    }

    fun reread(p: PendingParcel, path: String, region: LabelRegion) {
        val photo = p.photos.firstOrNull { it.filePath == path } ?: return
        if (rereading) return
        rereading = true
        viewModelScope.launch {
            try {
                val result = c.shipping.reread(p.parcel.id, photo.id, region)
                message = (result as? ShippingResult.Refused)?.message
                if (result is ShippingResult.Ok) readParts = readParts + (p.parcel.id to (path to region))
            } finally {
                rereading = false
            }
        }
    }

    fun addClearerPhoto(id: Long, bytes: ByteArray?) {
        if (bytes == null) return
        viewModelScope.launch {
            message = (c.shipping.addPhotoTo(id, bytes) as? ShippingResult.Refused)?.message
            c.shipping.readInBackground()
        }
    }

    fun askToConfirm(p: PendingParcel, board: ShippingBoard) {
        val picks = picks(p).mapNotNull { id -> board.order(id)?.let { Pick(it.id, it.key, (it.price - it.received).coerceAtLeast(0)) } }
        reviewing = Reviewing(p.parcel.id, p.parcel.rev, picks)
    }

    fun cancelConfirm() {
        reviewing = null
    }

    fun confirm() {
        val r = reviewing ?: return
        reviewing = null
        viewModelScope.launch {
            val p = c.shipping.board().parcel(r.parcelId)
            when (val result = c.shipping.confirm(r.parcelId, r.rev, r.picks, "Phone")) {
                is ShippingResult.Refused -> {
                    chosen = chosen - r.parcelId
                    message = "Not saved. ${result.message} The photo is still in the Shipping Inbox and nothing was changed."
                }
                is ShippingResult.Ok -> {
                    val order = c.orders.get(result.orderIds.first())
                    shipped = Shipped(result.orderIds, order?.shipName.orEmpty(), p?.parcel?.courier.orEmpty(), p?.parcel?.docket.orEmpty())
                    message = null
                    startCountdown()
                }
            }
        }
    }

    /** Moves on to the next parcel after a few seconds; it never confirms anything. */
    private fun startCountdown() {
        stopCountdown()
        timer = viewModelScope.launch {
            val board = c.shipping.board()
            val next = next(board) ?: return@launch
            for (n in 4 downTo 1) {
                countdown = n
                delay(1000)
            }
            countdown = 0
            open(next.parcel.id)
        }
    }

    fun stopCountdown() {
        timer?.cancel()
        timer = null
        countdown = 0
    }
}
