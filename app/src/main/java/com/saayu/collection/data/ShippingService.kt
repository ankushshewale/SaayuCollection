package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.Candidate
import com.saayu.collection.domain.LabelFacts
import com.saayu.collection.domain.LabelRead
import com.saayu.collection.domain.LabelRegion
import com.saayu.collection.domain.MatchOrder
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.ParcelLabel
import com.saayu.collection.domain.ParcelMatch
import com.saayu.collection.domain.delivery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Reads the barcode and printed text of a label photo, on the phone; all of it, or only [region]. */
fun interface LabelReader {
    suspend fun read(file: File, region: LabelRegion?): LabelRead
}

/** An order that can be shipped now, as the review shows it. [key] must be the same at confirm time. */
data class ReadyOrder(
    val id: Long, val customerId: Long, val name: String, val mobile: String, val address: String, val pincode: String,
    val items: String, val photo: String?, val wholesalerId: Long, val wholesalerName: String,
    val received: Int, val price: Int, val paidOut: Int, val wholesalePrice: Int, val key: String,
)

/** How sure the docket is; [level] is "ok", "warn" or "bad". */
data class Confidence(val level: String, val label: String)

/** A parcel waiting in the inbox with everything worked out from the current orders. */
data class PendingParcel(
    val parcel: Parcel,
    val photos: List<ParcelPhoto>,
    val candidates: List<Candidate>,
    val preselected: Long?,
    val duplicateOrderId: Long?,
    /** An earlier pending parcel with the same docket, when the person has not said yet whether it is the same one. */
    val sameAs: Long?,
) {
    private val fromBarcode get() = ParcelLabel.values(parcel.barcodeValue)
    private val fromText get() = ParcelLabel.values(parcel.textValue)

    /** Both sources read something, and nothing in common. */
    private val sourcesDiffer get() = fromBarcode.isNotEmpty() && fromText.isNotEmpty() && fromBarcode.none { it in fromText }

    /** Numbers that were read and are not the docket in the box, each with where it was read. One tap uses it. */
    val choices: List<Pair<String, String>>
        get() = (fromBarcode + fromText).distinct().filter { it != parcel.docket }.map { value ->
            value to when {
                value in fromBarcode && value in fromText -> "Barcode and text"
                value in fromBarcode -> "Barcode"
                else -> "Text"
            }
        }

    val confidence: Confidence get() = parcel.run {
        when {
            !isRead -> Confidence("warn", "Not read yet")
            docket.isEmpty() && !typed && sourcesDiffer -> Confidence("bad", "Barcode and text disagree")
            docket.isEmpty() && !typed && choices.isNotEmpty() -> Confidence("warn", "Tap a number to use it")
            docket.isEmpty() -> Confidence("bad", "Could not read")
            typed -> Confidence("warn", "Entered or chosen by you")
            docket in fromBarcode && docket in fromText -> Confidence("ok", "High: barcode and text agree")
            docket in fromBarcode -> Confidence("warn", "Check: barcode only")
            else -> Confidence("warn", "Check the number")
        }
    }
    val conflict: Boolean get() = confidence.label == "Barcode and text disagree"
    val disagreed: Boolean get() = sourcesDiffer
}

/** What one confirm sends: the chosen orders with the [ReadyOrder.key] each had when it was shown. */
/** [due] is the unpaid balance shown when the person confirmed. */
data class Pick(val orderId: Long, val key: String, val due: Int = 0)

/** An order shipped from the inbox, as the list under the pending parcels shows it. */
data class ShippedRow(
    val orderId: Long, val name: String, val courier: String, val docket: String,
    /** Sarees in the order, counting quantities. */
    val units: Int,
    val photo: String?, val mainOnly: Boolean, val delivered: Boolean, val shippedAt: Long,
)

data class ShippingBoard(
    val pending: List<PendingParcel>, val ready: List<ReadyOrder>,
    /** Orders already shipped from the inbox, latest shipment first. */
    val shipped: List<ShippedRow>,
    /** Parcels of the current batch: shipped from it, and all of it. */
    val done: Int, val total: Int,
) {
    fun parcel(id: Long) = pending.firstOrNull { it.parcel.id == id }
    fun order(id: Long) = ready.firstOrNull { it.id == id }

    /** Why this parcel cannot be confirmed with these orders yet, or null. */
    fun blocker(p: PendingParcel, picks: List<Long>): String? = ShippingRules.blocker(p, picks, ready)

    fun warnings(p: PendingParcel, picks: List<Long>): List<Pair<String, String>> = buildList {
        val ids = p.candidates.map { it.orderId }
        if (picks.any { it !in ids }) add("bad" to "This order does not match the name, phone or PIN on the label.")
        if (picks.size > 1) add("warn" to "Combined parcel: orders ${picks.joinToString(" and ") { "#$it" }}, one docket, one photo.")
        else if (p.candidates.size > 1) add("warn" to "${p.candidates.size} ready orders match this label. Check the saree and colour.")
        if (p.disagreed && p.parcel.docket.isNotEmpty()) {
            add("warn" to "Barcode and text disagreed; you chose the docket.")
        } else if (p.parcel.typed) add("warn" to "You entered the docket. Compare it with the photo.")
        if (p.parcel.labelText.isBlank() && p.parcel.isRead) add("warn" to "The label text could not be read. Check the order against the photo.")
        ParcelLabel.formatNote(p.parcel.courier, p.parcel.docket)?.let { add("warn" to it) }
    }
}

object ShippingRules {
    fun blocker(p: PendingParcel, picks: List<Long>, ready: List<ReadyOrder>): String? {
        val chosen = picks.map { id -> ready.firstOrNull { it.id == id } }
        return when {
            p.parcel.courier.isBlank() -> "Choose the courier"
            p.parcel.docket.isBlank() -> "Enter the docket number"
            p.duplicateOrderId != null -> "This docket is already on order #${p.duplicateOrderId}"
            p.sameAs != null -> "Say whether this is the same parcel"
            picks.isEmpty() -> "Choose the order"
            chosen.any { it == null } -> "That order is no longer ready"
            chosen.map { it!!.key }.distinct().size > 1 -> "A combined parcel needs the same customer, name, mobile, address, PIN and supplier"
            else -> null
        }
    }
}

sealed interface ShippingResult {
    data class Ok(val orderIds: List<Long> = emptyList()) : ShippingResult
    /** Nothing was changed; [message] is shown as it is. */
    data class Refused(val message: String) : ShippingResult
}

/** What adding a label photo to a shipped order would do, shown before anything is saved. */
data class LabelCheck(
    val courier: String, val docket: String,
    /** The courier named on the photo. */
    val readCourier: String,
    /** The number its barcode and printed text agree on, or empty. */
    val suggestion: String,
    /** Other numbers read, each with where it was read; none is chosen for the person. */
    val choices: List<Pair<String, String>>,
    /** The last part of the photo that was read had no number. */
    val viewEmpty: Boolean,
    /** Why this photo cannot be attached, or null. */
    val blocker: String?,
    /** The read does not show the order's docket, so the person types what is printed. */
    val mustType: Boolean,
    /** Every order that gets the photo; more than one when they travel together. */
    val orderIds: List<Long>,
    val missingCourier: Boolean, val missingDocket: Boolean,
    /** What the check saw: attaching refuses if it changed. */
    val stamp: String,
)

/** The shipment of an order, for its order page. */
data class Shipment(
    val courier: String, val docket: String, val trackingUrl: String?,
    val photos: List<ParcelPhoto>, val sameParcel: List<Long>, val history: List<String>, val canFix: Boolean,
    val message: String,
    /** The expected delivery date as written in the message. */
    val expected: String = "",
    /** Photos added after shipping: only these can be removed. */
    val removable: List<Long> = emptyList(),
)

/**
 * The Shipping Inbox. The only place that writes parcels, their photos, their links to orders and the
 * shipment history. Orders themselves are changed through [OrderService] rules.
 */
class ShippingService(
    private val db: AppDatabase,
    private val orderService: OrderService,
    val store: ParcelStore,
    private val inbox: InboxService,
    private val reader: LabelReader,
    private val ownMobile: () -> String = { "" },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = db.shippingDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reading = Mutex()

    /** Parcels of the batch being worked through, for "2 of 7 shipped". Kept while the app runs. */
    private val batch = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    private val _progress = MutableStateFlow<Pair<Int, Int>?>(null)
    /** (photos read, photos to read) while labels are being read. */
    val progress: StateFlow<Pair<Int, Int>?> = _progress.asStateFlow()

    // ----- taking photos in -----

    /** A new parcel from one original photo. Null when the bytes are not a picture. */
    suspend fun addPhoto(bytes: ByteArray): Long? {
        val path = store.save(bytes) ?: return null
        return db.withTransaction {
            if (dao.parcels().none { it.state == ParcelState.PENDING }) batch.clear()
            val id = dao.insert(Parcel(createdAt = now(), updatedAt = now()))
            dao.insert(ParcelPhoto(parcelId = id, filePath = path, hash = store.hash(bytes)))
            batch += id
            id
        }
    }

    /** A clearer photo of the same parcel; both originals are kept and the parcel is read again. */
    suspend fun addPhotoTo(parcelId: Long, bytes: ByteArray): ShippingResult {
        val path = store.save(bytes) ?: return ShippingResult.Refused("That file is not a picture")
        val result = db.withTransaction {
            val p = pending(parcelId) ?: return@withTransaction gone
            val order = (dao.photosOf(parcelId).maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.insert(ParcelPhoto(parcelId = parcelId, filePath = path, hash = store.hash(bytes), sortOrder = order))
            touch(p.copy(isRead = false))
            ShippingResult.Ok()
        }
        if (result !is ShippingResult.Ok) store.delete(path)
        return result
    }

    /** Turns a saved share's photos into parcels, one each, with their original bytes, and removes the share. */
    suspend fun takeShare(shareId: Long): Int {
        val draft = db.inboxDao().draft(shareId)?.takeIf { it.state == InboxState.UNSORTED } ?: return 0
        val photos = db.inboxDao().items(draft.id).filter { it.type == InboxItemType.PHOTO }
        var added = 0
        for (item in photos) {
            // Without the kept original (restored from a backup, say) the smaller inbox copy is what there is.
            val bytes = store.shareOriginal(shareId, item.hash) ?: store.file(item.filePath).takeIf { it.isFile }?.readBytes() ?: continue
            if (addPhoto(bytes) != null) added++
        }
        if (added == photos.size && added > 0) inbox.delete(shareId)
        sweepShares()
        return added
    }

    suspend fun sweepShares() {
        store.dropShareOriginals(db.inboxDao().drafts().filter { it.state == InboxState.UNSORTED }.map { it.id }.toSet())
    }

    // ----- reading -----

    fun readInBackground() {
        scope.launch { readPending() }
    }

    suspend fun readPending() = reading.withLock {
        try {
            var done = 0
            while (true) {
                val unread = dao.parcels().filter { it.state == ParcelState.PENDING && !it.isRead }
                if (unread.isEmpty()) break
                _progress.value = done to done + unread.size
                read(unread.first().id)
                done++
            }
        } finally {
            _progress.value = null
        }
    }

    private suspend fun read(id: Long) {
        val photos = dao.photosOf(id)
        val phones = knownPhones()
        val reads = photos.map { readPhoto(it, null) }
        val all = LabelRead(reads.flatMap { it.barcodes }, reads.joinToString("\n") { it.text }.trim(), reads.flatMap { it.beside })
        val facts = ParcelLabel.facts(all, phones, dao.parcel(id)?.courier.orEmpty())
        db.withTransaction {
            val p = pending(id) ?: return@withTransaction
            touch(
                p.copy(
                    isRead = true, labelText = all.text, barcodeValue = facts.barcodeValue, textValue = facts.textValue,
                    courier = p.courier.ifBlank { facts.courier }, docket = if (p.typed) p.docket else facts.docket,
                ),
            )
        }
    }

    private suspend fun readPhoto(photo: ParcelPhoto, region: LabelRegion?): LabelRead =
        runCatching { reader.read(store.file(photo.filePath), region) }.getOrDefault(LabelRead(emptyList(), ""))

    /**
     * Reads only the part of a photo the person is looking at. A typed or chosen docket is never replaced,
     * nothing found leaves everything as it was, and a different number leaves both to choose from.
     */
    suspend fun reread(parcelId: Long, photoId: Long, region: LabelRegion): ShippingResult {
        val photo = dao.photosOf(parcelId).firstOrNull { it.id == photoId } ?: return gone
        val read = readPhoto(photo, region)
        val phones = knownPhones()
        return db.withTransaction {
            val p = pending(parcelId) ?: return@withTransaction gone
            val facts = ParcelLabel.facts(read, phones, p.courier)
            var barcodes = ParcelLabel.values(facts.barcodeValue)
            var texts = ParcelLabel.values(facts.textValue)
            if (barcodes.isEmpty() && texts.isEmpty()) {
                return@withTransaction ShippingResult.Refused("No number found in this view. Zoom closer or type it.")
            }
            val docket = when {
                p.typed -> p.docket
                facts.docket.isEmpty() -> p.docket
                p.docket.isEmpty() || p.docket == facts.docket -> facts.docket
                else -> "".also { if (p.docket !in barcodes) texts = texts + p.docket }
            }
            // What was read before still counts for the number that stays.
            if (docket.isNotEmpty() && docket == p.docket) {
                if (docket in ParcelLabel.values(p.barcodeValue)) barcodes = (barcodes + docket).distinct()
                if (docket in ParcelLabel.values(p.textValue)) texts = (texts + docket).distinct()
            }
            touch(
                p.copy(
                    isRead = true, courier = p.courier.ifBlank { facts.courier }, docket = docket,
                    barcodeValue = barcodes.joinToString(" "), textValue = texts.joinToString(" "),
                ),
            )
            ShippingResult.Ok()
        }
    }

    private suspend fun knownPhones(): Set<String> =
        (listOf(ownMobile()) + db.customerDao().getAll().map { it.mobile } + db.orderDao().getAll().map { it.shipMobile } + db.wholesalerDao().getActive().map { it.whatsappNumber })
            .map { it.filter(Char::isDigit).takeLast(10) }.filter { it.length == 10 }.toSet()

    // ----- what the screens show -----

    suspend fun readyOrders(): List<ReadyOrder> = db.orderDao().getAll().filter { it.status == OrderStatus.CONFIRMED }.mapNotNull { o ->
        val d = orderService.full(o.id) ?: return@mapNotNull null
        if (!OrderRules.canShip(d.order, d.paidOut)) return@mapNotNull null
        readyOrder(d)
    }.sortedBy { it.id }

    private fun readyOrder(d: OrderFull): ReadyOrder {
        val to = d.order.delivery(d.customer)
        val wholesaler = d.wholesaler?.id ?: 0
        return ReadyOrder(
            d.order.id, d.order.customerId, to.name, to.mobile, to.address, to.pincode,
            d.items.joinToString(", ") { r ->
                listOfNotNull(r.saree?.name ?: "Saree removed", r.item.colorName.ifBlank { null }).joinToString(" \u00B7 ") +
                    if (r.item.quantity > 1) " x${r.item.quantity}" else ""
            },
            d.items.firstOrNull()?.photo, wholesaler, d.wholesaler?.name.orEmpty(), d.received, d.order.sellingPrice, d.paidOut, d.order.wholesalePrice,
            ParcelMatch.deliveryKey(d.order.customerId, to.name, to.mobile, to.address, to.pincode, wholesaler),
        )
    }

    suspend fun board(): ShippingBoard {
        val parcels = dao.parcels()
        val photos = dao.photos().groupBy { it.parcelId }
        val ready = readyOrders()
        val match = ready.map { MatchOrder(it.id, it.name, it.mobile, it.pincode) }
        val shippedDockets = shippedDockets()
        val waiting = parcels.filter { it.state == ParcelState.PENDING }
        val pending = waiting.map { p ->
            val candidates = ParcelMatch.candidates(p.labelText, match)
            val duplicate = shippedDockets[p.docket]?.takeIf { p.docket.isNotEmpty() }
            val samePhoto = photos[p.id].orEmpty().map { it.hash }.toSet()
            val earlier = waiting.firstOrNull { other ->
                other.id < p.id && !p.keptSeparate &&
                    ((p.docket.isNotEmpty() && other.docket == p.docket) || photos[other.id].orEmpty().any { it.hash in samePhoto })
            }
            PendingParcel(
                p, photos[p.id].orEmpty(), candidates,
                ParcelMatch.preselect(candidates).takeIf { duplicate == null && p.docket.isNotEmpty() },
                duplicate, earlier?.id,
            )
        }
        val links = dao.links().groupBy { it.parcelId }
        val names = db.orderDao().getAll().associateBy { it.id }
        val shipped = shippedRows(parcels.filter { it.state == ParcelState.ATTACHED }.flatMap { links[it.id].orEmpty() }.map { it.orderId })
        val ids = parcels.map { it.id }.toSet()
        synchronized(batch) {
            batch.retainAll(ids)
            batch += waiting.map { it.id }
        }
        val done = parcels.count { it.state == ParcelState.ATTACHED && it.id in batch }
        return ShippingBoard(pending, ready, shipped, done, done + waiting.size)
    }

    /** By the order's own shipment date, so a label added later does not move an old order up. */
    private suspend fun shippedRows(orderIds: List<Long>): List<ShippedRow> {
        val ids = orderIds.toSet()
        return db.orderDao().getAll().filter { it.id in ids && it.shippedAt != null }
            .sortedByDescending { it.shippedAt }.take(10)
            .mapNotNull { o ->
                val d = orderService.full(o.id) ?: return@mapNotNull null
                val pics = orderService.orderPics(o.id)
                ShippedRow(
                    o.id, d.order.delivery(d.customer).name, o.courier, o.trackingNumber, pics.sumOf { it.quantity },
                    pics.firstOrNull()?.pic?.path, pics.firstOrNull()?.pic?.mainOnly == true, o.deliveredAt != null, o.shippedAt!!,
                )
            }
    }

    /** Docket to order id, for every order that already left, whether shipped from the inbox or by hand. */
    private suspend fun shippedDockets(): Map<String, Long> =
        db.orderDao().getAll().filter { it.status in LEFT && it.trackingNumber.isNotBlank() }
            .associate { ParcelLabel.clean(it.trackingNumber) to it.id }

    /** An order other than [except] that already has this docket, for the manual Shipping page's warning. */
    suspend fun docketOnOrder(docket: String, except: Long): Long? =
        ParcelLabel.clean(docket).takeIf { it.isNotEmpty() }?.let { shippedDockets()[it] }?.takeIf { it != except }

    // ----- working on a pending parcel -----

    suspend fun setCourier(id: Long, courier: String): ShippingResult = change(id) { it.copy(courier = courier.trim()) }

    suspend fun setDocket(id: Long, docket: String): ShippingResult = change(id) {
        val clean = ParcelLabel.clean(docket)
        if (clean == it.docket) it else it.copy(docket = clean, typed = true)
    }

    suspend fun keepSeparate(id: Long): ShippingResult = change(id) { it.copy(keptSeparate = true) }

    private suspend fun change(id: Long, f: (Parcel) -> Parcel): ShippingResult = db.withTransaction {
        val p = pending(id) ?: return@withTransaction gone
        val next = f(p)
        if (next != p) touch(next)
        ShippingResult.Ok()
    }

    /** "Another photo of the same parcel": the photos move to [into] and the second parcel goes. */
    suspend fun group(id: Long, into: Long): ShippingResult = db.withTransaction {
        val from = pending(id) ?: return@withTransaction gone
        val target = pending(into) ?: return@withTransaction gone
        if (from.id == target.id) return@withTransaction gone
        var order = (dao.photosOf(into).maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.photosOf(id).forEach { dao.update(it.copy(parcelId = into, sortOrder = order++)) }
        dao.delete(id)
        batch -= id
        touch(target.copy(courier = target.courier.ifBlank { from.courier }))
        ShippingResult.Ok()
    }

    /** Removes a parcel that was not attached to any order, with its photos. */
    suspend fun discard(id: Long): ShippingResult {
        var files: List<ParcelPhoto> = emptyList()
        val result = db.withTransaction {
            pending(id) ?: return@withTransaction gone
            files = dao.photosOf(id)
            dao.delete(id)
            batch -= id
            ShippingResult.Ok()
        }
        if (result is ShippingResult.Ok) files.forEach { store.delete(it.filePath) }
        return result
    }

    // ----- confirming -----

    /**
     * Marks the chosen orders Shipped with this parcel, all or none. Refuses when the parcel changed since
     * [rev], or any order is no longer ready, or its delivery details differ from what was reviewed.
     */
    suspend fun confirm(parcelId: Long, rev: Int, picks: List<Pick>, actor: String): ShippingResult = atomically {
        val board = board()
        val p = board.parcel(parcelId) ?: refuse("This parcel is no longer waiting.")
        if (p.parcel.rev != rev) refuse("This parcel changed since you looked at it. Check it again.")
        val ids = picks.map { it.orderId }.distinct()
        picks.forEach { pick ->
            val o = board.order(pick.orderId) ?: refuse(whyNotReady(pick.orderId))
            if (o.key != pick.key) refuse("The delivery details of order #${o.id} changed. Check the label again.")
        }
        board.blocker(p, ids)?.let { refuse("$it.") }
        ids.forEach { orderId ->
            ship(orderId, p.parcel.courier, p.parcel.docket, picks.first { it.orderId == orderId }.due)
            dao.insert(ParcelOrder(orderId, parcelId))
            record(orderId, actor, "Marked shipped from the Shipping Inbox", new = "${p.parcel.courier} ${p.parcel.docket}")
        }
        touch(p.parcel.copy(state = ParcelState.ATTACHED, labelText = "", barcodeValue = "", textValue = ""))
        ShippingResult.Ok(ids)
    }

    private suspend fun whyNotReady(orderId: Long): String = when (db.orderDao().get(orderId)?.status) {
        OrderStatus.CANCELLED -> "Order #$orderId was cancelled."
        OrderStatus.SHIPPED, OrderStatus.DELIVERED -> "Order #$orderId was already marked shipped."
        null -> "Order #$orderId no longer exists."
        else -> "Order #$orderId is no longer ready to ship."
    }

    /** The Shipping page, with the optional parcel photo: ships the order and keeps the photo with it, or neither. */
    suspend fun shipManually(orderId: Long, courier: String, tracking: String, photo: ByteArray?, actor: String, dueSeen: Int = 0): ShippingResult {
        var path: String? = null
        if (photo != null) path = store.save(photo) ?: return ShippingResult.Refused("That file is not a picture")
        val result = atomically {
            ship(orderId, courier, tracking, dueSeen)
            val stored = path
            if (stored != null) {
                val id = dao.insert(Parcel(state = ParcelState.ATTACHED, courier = courier.trim(), docket = tracking.trim(), typed = true, isRead = true, createdAt = now(), updatedAt = now()))
                dao.insert(ParcelPhoto(parcelId = id, filePath = stored, hash = store.hash(photo!!)))
                dao.insert(ParcelOrder(orderId, id))
            }
            record(orderId, actor, "Marked shipped by hand", new = "${courier.trim()} ${tracking.trim()}")
            ShippingResult.Ok(listOf(orderId))
        }
        if (result !is ShippingResult.Ok) path?.let { store.delete(it) }
        return result
    }

    private suspend fun ship(orderId: Long, courier: String, tracking: String, dueSeen: Int) {
        val r = orderService.ship(orderId, courier, tracking, dueSeen)
        if (r is OrderResult.Invalid) refuse(if (r.message.startsWith("This order has changed")) whyNotReady(orderId) else r.message)
    }

    // ----- after shipping -----

    suspend fun shipment(orderId: Long): Shipment? {
        val o = db.orderDao().get(orderId) ?: return null
        if (o.status !in LEFT) return null
        val link = dao.linkOf(orderId)
        val d = orderService.full(orderId) ?: return null
        val url = ParcelLabel.trackingUrl(o.courier, o.trackingNumber)
        val days = d.wholesaler?.deliveryDays ?: 6
        val expected = com.saayu.collection.domain.DisplayDate.day(o.expectedAt ?: OrderRules.expectedAt(o.shippedAt ?: now(), days))
        val message = orderService.shippedMessage(d, o.courier, o.trackingNumber, expected)
        return Shipment(
            o.courier, o.trackingNumber, url,
            link?.let { dao.photosOf(it.parcelId) }.orEmpty(),
            link?.let { l -> dao.ordersOf(l.parcelId).filter { it != orderId } }.orEmpty(),
            dao.events(orderId).map(::line), o.status == OrderStatus.SHIPPED, message, expected,
            addedLater(orderId).toList(),
        )
    }

    private fun line(e: ShipmentEvent): String {
        val at = com.saayu.collection.domain.DisplayDate.day(e.at) + SimpleDateFormat(", HH:mm", Locale.ENGLISH).format(Date(e.at))
        val what = when {
            // The photo's number means nothing to a reader.
            e.action == PHOTO_ADDED || e.action == PHOTO_REMOVED -> ""
            e.oldValue.isNotEmpty() && e.newValue.isNotEmpty() -> ": ${e.oldValue} \u2192 ${e.newValue}"
            e.oldValue.isNotEmpty() -> " (${e.oldValue})"
            e.newValue.isNotEmpty() -> ": ${e.newValue}"
            else -> ""
        }
        return "$at \u00B7 ${e.actor}: ${e.action}$what" + if (e.reason.isNotEmpty()) ". Reason: ${e.reason}" else ""
    }

    /** The orders a correction or undo acts on: the whole parcel. All must still be only Shipped. */
    private suspend fun fixable(orderId: Long): Pair<Long?, List<SareeOrder>> {
        val parcelId = dao.linkOf(orderId)?.parcelId
        val ids = parcelId?.let { dao.ordersOf(it) } ?: listOf(orderId)
        val list = ids.map { db.orderDao().get(it) ?: refuse("Order not found") }
        list.firstOrNull { it.status != OrderStatus.SHIPPED }?.let { refuse("Order #${it.id} is not in Shipped any more, so this cannot be changed.") }
        return parcelId to list
    }

    suspend fun correctDocket(orderId: Long, docket: String, reason: String, actor: String): ShippingResult = atomically {
        val clean = ParcelLabel.clean(docket)
        if (reason.isBlank()) refuse("Enter a reason")
        if (clean.isEmpty()) refuse("Enter the docket number")
        val (parcelId, list) = fixable(orderId)
        val ids = list.map { it.id }.toSet()
        db.orderDao().getAll().firstOrNull { it.id !in ids && it.status in LEFT && ParcelLabel.clean(it.trackingNumber) == clean }
            ?.let { refuse("That docket is already on order #${it.id}") }
        if (list.all { ParcelLabel.clean(it.trackingNumber) == clean }) refuse("That is already the number")
        list.forEach { o ->
            db.orderDao().update(o.copy(trackingNumber = clean))
            record(o.id, actor, "Docket corrected", old = o.trackingNumber, new = clean, reason = reason.trim())
        }
        parcelId?.let { dao.parcel(it) }?.let { touch(it.copy(docket = clean, typed = true)) }
        ShippingResult.Ok(list.map { it.id })
    }

    /** Back to ready to ship. The photo returns to the inbox; shipping again sets new shipped and expected dates. */
    suspend fun undo(orderId: Long, reason: String, actor: String): ShippingResult {
        val result = atomically {
            if (reason.isBlank()) refuse("Enter a reason")
            val (parcelId, list) = fixable(orderId)
            fun date(at: Long?) = at?.let { com.saayu.collection.domain.DisplayDate.day(it) } ?: "-"
            list.forEach { o ->
                db.orderDao().update(o.copy(status = OrderStatus.CONFIRMED, courier = "", trackingNumber = "", shippedAt = null, expectedAt = null))
                record(
                    o.id, actor, UNDID,
                    old = "${o.courier} ${o.trackingNumber}; shipped ${date(o.shippedAt)}, expected ${date(o.expectedAt)}", reason = reason.trim(),
                )
            }
            parcelId?.let { id ->
                dao.unlink(id)
                dao.parcel(id)?.let {
                    touch(it.copy(state = ParcelState.PENDING, isRead = false))
                    batch += id
                }
            }
            ShippingResult.Ok(list.map { it.id })
        }
        // The label text was dropped when it was attached; read the photo again.
        if (result is ShippingResult.Ok) readInBackground()
        return result
    }

    // ----- a label photo for an order that already left -----

    /** Reads a picked photo and says what attaching it would do. Nothing is saved. */
    suspend fun checkLabel(orderId: Long, bytes: ByteArray, areas: List<LabelRegion> = emptyList()): LabelCheck {
        val reads = readBytes(bytes, areas)
        return db.withTransaction { evaluate(orderId, bytes, reads) }
    }

    /**
     * Keeps the original photo with a shipped or delivered order. Nothing on the order changes, except that a
     * blank courier or docket is filled from [addCourier] and [addDocket] when those are given. [typed] is the
     * number the person read on the photo, needed when the reading does not show the order's docket. [areas]
     * are the parts read from the view: they are read again, so what they showed still counts.
     */
    suspend fun attachPhoto(
        orderId: Long, bytes: ByteArray, stamp: String, typed: String, addCourier: String, addDocket: String, actor: String,
        areas: List<LabelRegion> = emptyList(),
    ): ShippingResult {
        val reads = readBytes(bytes, areas)
        var path: String? = null
        val result = atomically {
            val check = evaluate(orderId, bytes, reads)
            check.blocker?.let { refuse(it) }
            if (check.stamp != stamp) refuse("The order changed since you looked at it. Check the photo again.")
            if (check.mustType && ParcelLabel.clean(typed) != ParcelLabel.clean(check.docket)) {
                refuse("That is not this order's docket. Only a photo of this order's own label can be attached.")
            }
            val o = db.orderDao().get(orderId) ?: refuse("Order not found")
            val courier = addCourier.trim()
            val docket = ParcelLabel.clean(addDocket)
            if (courier.isNotEmpty() && !check.missingCourier || docket.isNotEmpty() && !check.missingDocket) {
                refuse("This order already has that detail. It is never replaced.")
            }
            if (courier.isNotEmpty() && differentCourier(courier, check.readCourier)) refuse("This label is from ${check.readCourier}, not $courier.")
            if (docket.isNotEmpty()) {
                val agreed = agreedNumbers(o, reads)
                if (agreed.isNotEmpty() && docket !in agreed) refuse("This label shows ${agreed.first()}, not $docket.")
                shippedOrders().firstOrNull { it.id !in check.orderIds && ParcelLabel.clean(it.trackingNumber) == docket }
                    ?.let { refuse("That docket is already on order #${it.id}.") }
            }
            val filled = o.copy(courier = courier.ifEmpty { o.courier }, trackingNumber = docket.ifEmpty { o.trackingNumber })

            val stored = store.save(bytes) ?: refuse("That file is not a picture")
            path = stored
            val existing = check.orderIds.firstNotNullOfOrNull { dao.linkOf(it)?.parcelId }
            val parcelId = existing ?: dao.insert(
                Parcel(state = ParcelState.ATTACHED, courier = filled.courier, docket = ParcelLabel.clean(filled.trackingNumber), typed = true, isRead = true, createdAt = now(), updatedAt = now()),
            )
            val order = (dao.photosOf(parcelId).maxOfOrNull { it.sortOrder } ?: -1) + 1
            val photoId = dao.insert(ParcelPhoto(parcelId = parcelId, filePath = stored, hash = store.hash(bytes), sortOrder = order))
            check.orderIds.forEach { id ->
                if (dao.linkOf(id) == null) dao.insert(ParcelOrder(id, parcelId))
                record(id, actor, PHOTO_ADDED, new = "photo:$photoId")
            }
            if (filled != o) {
                db.orderDao().update(filled)
                record(o.id, actor, "Tracking added later", new = listOf(courier, docket).filter { it.isNotEmpty() }.joinToString(" "))
                dao.parcel(parcelId)?.let { touch(it.copy(courier = filled.courier, docket = ParcelLabel.clean(filled.trackingNumber))) }
            }
            ShippingResult.Ok(check.orderIds)
        }
        if (result !is ShippingResult.Ok) path?.let { store.delete(it) }
        return result
    }

    /** Takes off a photo that was added after shipping. The order, its tracking and other photos stay. */
    suspend fun removeAddedPhoto(orderId: Long, photoId: Long, reason: String, actor: String): ShippingResult {
        var file: String? = null
        val result = atomically {
            if (reason.isBlank()) refuse("Enter a reason")
            if (db.orderDao().get(orderId)?.status !in LEFT) refuse("This order is not shipped or delivered.")
            if (photoId !in addedLater(orderId)) refuse("Only a photo added after shipping can be removed.")
            val photo = dao.photo(photoId) ?: refuse("That photo is already gone.")
            val ids = dao.ordersOf(photo.parcelId)
            if (orderId !in ids) refuse("That photo is not on this order.")
            dao.deletePhoto(photoId)
            // A parcel made only to hold such a photo goes with its last one.
            if (dao.photosOf(photo.parcelId).isEmpty()) dao.delete(photo.parcelId)
            ids.forEach { record(it, actor, PHOTO_REMOVED, new = "photo:$photoId", reason = reason.trim()) }
            file = photo.filePath
            ShippingResult.Ok(ids)
        }
        if (result is ShippingResult.Ok) file?.let { store.delete(it) }
        return result
    }

    /** Photos attached to this order after it shipped, and not since removed or sent back to the inbox. */
    private suspend fun addedLater(orderId: Long): Set<Long> {
        val ids = mutableSetOf<Long>()
        dao.events(orderId).forEach { e ->
            val photo = e.newValue.removePrefix("photo:").toLongOrNull()
            when (e.action) {
                PHOTO_ADDED -> photo?.let { ids += it }
                PHOTO_REMOVED -> photo?.let { ids -= it }
                UNDID -> ids.clear()
            }
        }
        return ids
    }

    /** Reads the picked photo from a throw-away copy: all of it, then each of [areas]. */
    private suspend fun readBytes(bytes: ByteArray, areas: List<LabelRegion>): List<LabelRead> {
        val copy = File.createTempFile("label-check", ".img", store.cacheDir)
        return try {
            copy.writeBytes(bytes)
            (listOf<LabelRegion?>(null) + areas).map { area ->
                try {
                    reader.read(copy, area)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    LabelRead(emptyList(), "")
                }
            }
        } finally {
            copy.delete()
        }
    }

    /**
     * What each read says, as the label itself puts it, and again with the order's courier in mind, which
     * helps find the number in a part that does not show the courier's name.
     */
    private suspend fun factsOf(o: SareeOrder, reads: List<LabelRead>): List<LabelFacts> {
        val phones = knownPhones()
        val courier = knownCourier(o.courier).orEmpty()
        return reads.flatMap { listOfNotNull(ParcelLabel.facts(it, phones), if (courier.isEmpty()) null else ParcelLabel.facts(it, phones, courier)) }
    }

    /** Numbers a barcode and the printed text agree on. The last read comes first. */
    private suspend fun agreedNumbers(o: SareeOrder, reads: List<LabelRead>): List<String> =
        factsOf(o, reads).filter { it.docket.isNotEmpty() && it.textValue == it.docket }.map { it.docket }.reversed().distinct()

    private suspend fun shippedOrders() = db.orderDao().getAll().filter { it.status in LEFT }

    /** The two couriers the reader can tell apart, however they were written on the order. */
    private fun knownCourier(name: String): String? = name.uppercase().let {
        when {
            "ANJANI" in it -> ParcelLabel.ANJANI
            "POST" in it -> ParcelLabel.INDIA_POST
            else -> null
        }
    }

    private fun differentCourier(saved: String, read: String): Boolean {
        val a = knownCourier(saved) ?: return false
        val b = knownCourier(read) ?: return false
        return a != b
    }

    private suspend fun evaluate(orderId: Long, bytes: ByteArray, reads: List<LabelRead>): LabelCheck {
        val o = db.orderDao().get(orderId)
        val saved = ParcelLabel.clean(o?.trackingNumber.orEmpty())
        fun result(
            blocker: String?, readCourier: String = "", suggestion: String = "", choices: List<Pair<String, String>> = emptyList(),
            viewEmpty: Boolean = false, mustType: Boolean = false, ids: List<Long> = emptyList(), stamp: String = "",
        ) = LabelCheck(
            o?.courier.orEmpty(), o?.trackingNumber.orEmpty(), readCourier, suggestion, choices, viewEmpty, blocker, mustType, ids,
            o?.courier?.isBlank() == true, saved.isEmpty(), stamp,
        )
        if (o == null || o.status !in LEFT) return result("Only a shipped or delivered order can take a label photo this way.")
        val type = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, type)
        if (type.outMimeType == null) return result("That file is not a picture")

        val facts = factsOf(o, reads)
        fun numbersIn(f: LabelFacts) = ParcelLabel.values(f.barcodeValue) + ParcelLabel.values(f.textValue)
        val numbers = facts.flatMap(::numbersIn).distinct()
        val agreed = agreedNumbers(o, reads)
        val labelCouriers = reads.map { ParcelLabel.facts(it, emptySet()).courier }.filter { it.isNotEmpty() }
        val readCourier = labelCouriers.firstOrNull { differentCourier(o.courier, it) } ?: labelCouriers.firstOrNull().orEmpty()
        val suggestion = agreed.singleOrNull().orEmpty()
        // A part of a number is often read too: when some values look like the courier's, the rest are not offered.
        val courierOf = knownCourier(o.courier) ?: knownCourier(readCourier)
        val offered = numbers.filter { courierOf != null && ParcelLabel.formatNote(courierOf, it) == null }.ifEmpty { numbers }
        val choices = offered.filter { it != suggestion }.map { value ->
            val bar = facts.any { value in ParcelLabel.values(it.barcodeValue) }
            val print = facts.any { value in ParcelLabel.values(it.textValue) }
            value to if (bar && print) "Barcode and print" else if (bar) "Barcode" else "Printed"
        }
        val viewEmpty = reads.size > 1 && factsOf(o, listOf(reads.last())).all { numbersIn(it).isEmpty() }
        val shipped = shippedOrders()
        // Orders that travel together: the same parcel, or the same docket.
        val together = buildSet {
            add(orderId)
            dao.linkOf(orderId)?.let { addAll(dao.ordersOf(it.parcelId)) }
            if (saved.isNotEmpty()) shipped.filter { ParcelLabel.clean(it.trackingNumber) == saved }.forEach { add(it.id) }
        }.sorted()
        val members = together.mapNotNull { id -> orderService.full(id) }
        val parcels = together.mapNotNull { dao.linkOf(it)?.parcelId }.distinct()
        val other = shipped.firstOrNull { it.id !in together && ParcelLabel.clean(it.trackingNumber).let { d -> d.isNotEmpty() && d in numbers } }
        val hash = store.hash(bytes)
        val samePhoto = dao.photos().filter { it.hash == hash }.flatMap { dao.ordersOf(it.parcelId) }
        // Barcode and printed number agreeing on something else is another parcel's label, not a misread.
        val sure = agreed.firstOrNull { it != saved }
        val blocker = when {
            samePhoto.any { it in together } -> "This photo is already on this order."
            samePhoto.isNotEmpty() -> "This photo is already on order #${samePhoto.first()}."
            members.map { it.order.status in LEFT }.any { !it } -> "An order in this parcel is no longer shipped or delivered."
            members.map { readyOrder(it).key }.distinct().size > 1 || members.map { it.order.courier.trim().uppercase() }.distinct().size > 1 ->
                "Orders ${together.joinToString(" and ") { "#$it" }} share this docket but their delivery details differ."
            parcels.size > 1 -> "These orders already have separate parcels."
            other != null -> "This label shows ${ParcelLabel.clean(other.trackingNumber)}, the docket of order #${other.id}."
            saved.isNotEmpty() && sure != null -> "This label shows $sure, not this order's docket $saved."
            differentCourier(o.courier, readCourier) -> "This label is from $readCourier, not ${o.courier}."
            else -> null
        }
        val confirmed = saved in numbers
        val stamp = store.hash(
            (together.map { id -> db.orderDao().get(id).let { "$id|${it?.status}|${it?.courier}|${it?.trackingNumber}" } } + parcels.map { "p$it" })
                .joinToString(";").toByteArray(),
        )
        return result(blocker, readCourier, suggestion, choices, viewEmpty, saved.isNotEmpty() && !confirmed, together, stamp)
    }

    // ----- helpers -----

    private suspend fun record(orderId: Long, actor: String, action: String, old: String = "", new: String = "", reason: String = "") {
        dao.insert(ShipmentEvent(orderId = orderId, at = now(), actor = actor, action = action, oldValue = old, newValue = new, reason = reason))
    }

    private suspend fun pending(id: Long): Parcel? = dao.parcel(id)?.takeIf { it.state == ParcelState.PENDING }

    private suspend fun touch(p: Parcel) = dao.update(p.copy(rev = p.rev + 1, updatedAt = now()))

    private val gone = ShippingResult.Refused("This parcel is no longer waiting.")

    private class Refusal(message: String) : Exception(message)

    private fun refuse(message: String): Nothing = throw Refusal(message)

    /** One transaction; a refusal thrown inside undoes all of it. */
    private suspend fun atomically(block: suspend () -> ShippingResult): ShippingResult =
        try { db.withTransaction { block() } } catch (e: Refusal) { ShippingResult.Refused(e.message.orEmpty()) }

    private companion object {
        val LEFT = setOf(OrderStatus.SHIPPED, OrderStatus.DELIVERED)
        const val PHOTO_ADDED = "Label photo added later"
        const val PHOTO_REMOVED = "Removed a label photo added later"
        const val UNDID = "Undid shipped"
    }
}
