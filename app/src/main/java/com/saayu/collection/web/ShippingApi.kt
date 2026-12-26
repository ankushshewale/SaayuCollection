package com.saayu.collection.web

import com.saayu.collection.data.InboxDao
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.InboxState
import com.saayu.collection.data.Pick
import com.saayu.collection.data.ReadyOrder
import com.saayu.collection.data.ShippingBoard
import com.saayu.collection.data.ShippingDao
import com.saayu.collection.data.ShippingResult
import com.saayu.collection.data.ShippingService
import com.saayu.collection.domain.LabelRegion
import com.saayu.collection.domain.ParcelLabel
import org.json.JSONArray
import org.json.JSONObject

/**
 * The laptop's side of the Shipping Inbox. Everything goes through [ShippingService], the same code the phone
 * uses, so the checks at confirm time are the same. All routes are under /api/, behind the session.
 */
class ShippingApi(
    private val service: ShippingService,
    private val dao: ShippingDao,
    private val inbox: InboxDao,
    private val logo: com.saayu.collection.data.LogoStamp? = null,
) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val p = request.path
        val get = request.method == "GET"
        val post = request.method == "POST"
        return when {
            get && p == "/api/shipping" -> board(request)
            get && p == "/api/shipping/count" -> json(JSONObject().put("count", waiting()))
            get && p == "/api/shipping/docket" -> json(JSONObject().put("orderId", service.docketOnOrder(request.query["number"].orEmpty(), id(request.query["except"]) ?: 0) ?: JSONObject.NULL))
            post && p == "/api/upload/parcel" -> upload(request)
            post && p == "/api/upload/parcel-photo" -> clearer(request)
            post && p == "/api/upload/ship" -> shipWithPhoto(request)
            post && p == "/api/upload/label-check" -> labelCheck(request)
            post && p == "/api/upload/label-attach" -> labelAttach(request)
            post && p == "/api/shipping/sort" -> sort(body(request))
            get && p.startsWith("/api/shipping/photo/") -> photo(request)
            p.startsWith("/api/shipping/order/") -> order(request)
            post && p.startsWith("/api/shipping/parcel/") -> parcel(request)
            else -> null
        }
    }

    private suspend fun unsorted() = inbox.drafts().filter { it.state == InboxState.UNSORTED }
        .map { d -> d.id to inbox.items(d.id).count { it.type == InboxItemType.PHOTO && it.filePath.isNotEmpty() } }
        .filter { it.second > 0 }

    private suspend fun waiting(): Int = dao.parcels().count { it.state == com.saayu.collection.data.ParcelState.PENDING } + unsorted().sumOf { it.second }

    /** The queue and the ready orders. With ?parcel= and ?picks= it also says what stops a confirm, so the page repeats no rule. */
    private suspend fun board(request: HttpRequest): HttpResponse {
        val b = service.board()
        val pending = JSONArray()
        b.pending.forEach { p ->
            val candidates = JSONArray()
            p.candidates.forEach { candidates.put(JSONObject().put("orderId", it.orderId).put("why", it.why)) }
            val photos = JSONArray()
            p.photos.forEach { photos.put(it.id) }
            val c = p.confidence
            pending.put(
                JSONObject().put("id", p.parcel.id).put("rev", p.parcel.rev).put("courier", p.parcel.courier).put("docket", p.parcel.docket)
                    .put("barcode", p.parcel.barcodeValue).put("text", p.parcel.textValue).put("isRead", p.parcel.isRead)
                    .put("level", c.level).put("confidence", c.label).put("conflict", p.conflict).put("photos", photos)
                    .put("choices", JSONArray().also { a -> p.choices.forEach { a.put(JSONObject().put("value", it.first).put("source", it.second)) } })
                    .put("candidates", candidates).put("preselected", p.preselected ?: JSONObject.NULL)
                    .put("duplicate", p.duplicateOrderId ?: JSONObject.NULL).put("sameAs", p.sameAs ?: JSONObject.NULL),
            )
        }
        val ready = JSONArray()
        b.ready.forEach { ready.put(order(it)) }
        val shipped = JSONArray()
        b.shipped.forEach {
            shipped.put(
                JSONObject().put("id", it.orderId).put("name", it.name).put("courier", it.courier).put("docket", it.docket)
                    .put("units", it.units).put("photo", it.photo ?: JSONObject.NULL).put("mainOnly", it.mainOnly)
                    .put("delivered", it.delivered).put("shippedAt", it.shippedAt),
            )
        }
        val out = JSONObject().put("pending", pending).put("ready", ready).put("shipped", shipped)
            .put("done", b.done).put("total", b.total)
            .put("couriers", JSONArray(ParcelLabel.couriers))
            .put("unsorted", JSONArray().also { a -> unsorted().forEach { a.put(JSONObject().put("id", it.first).put("count", it.second)) } })
        service.progress.value?.let { out.put("reading", JSONObject().put("done", it.first).put("total", it.second)) }
        check(b, request)?.let { out.put("check", it) }
        return json(out)
    }

    private fun check(b: ShippingBoard, request: HttpRequest): JSONObject? {
        val p = id(request.query["parcel"])?.let { b.parcel(it) } ?: return null
        val picks = request.query["picks"].orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        val warnings = JSONArray()
        b.warnings(p, picks).forEach { warnings.put(JSONObject().put("level", it.first).put("text", it.second)) }
        return JSONObject().put("blocker", b.blocker(p, picks) ?: JSONObject.NULL).put("warnings", warnings)
    }

    private fun order(o: ReadyOrder) = JSONObject().put("id", o.id).put("name", o.name).put("mobile", o.mobile).put("address", o.address).put("pincode", o.pincode)
        .put("items", o.items).put("cover", o.photo ?: JSONObject.NULL).put("wholesaler", o.wholesalerName)
        .put("received", o.received).put("price", o.price).put("paidOut", o.paidOut).put("wholesalePrice", o.wholesalePrice).put("key", o.key)

    private suspend fun parcel(request: HttpRequest): HttpResponse? {
        val parts = request.path.removePrefix("/api/shipping/parcel/").split('/')
        val id = id(parts.getOrNull(0)) ?: return null
        val b = body(request)
        return when (parts.getOrNull(1)) {
            "courier" -> answer(service.setCourier(id, b.getString("courier")))
            "docket" -> answer(service.setDocket(id, b.getString("docket")))
            "reread" -> {
                fun edge(name: String) = b.getDouble(name).toFloat().coerceIn(0f, 1f)
                val region = LabelRegion(edge("left"), edge("top"), edge("right"), edge("bottom"))
                if (region.right <= region.left || region.bottom <= region.top) throw ApiError(400, "Nothing to read in that part")
                answer(service.reread(id, b.getLong("photo"), region))
            }
            "keep-separate" -> answer(service.keepSeparate(id))
            "group" -> answer(service.group(id, b.getLong("into")))
            "discard" -> answer(service.discard(id))
            "confirm" -> {
                val list = b.getJSONArray("picks")
                val picks = (0 until list.length()).map { i -> list.getJSONObject(i).let { Pick(it.getLong("id"), it.getString("key"), it.optInt("due", 0)) } }
                answer(service.confirm(id, b.getInt("rev"), picks, ACTOR))
            }
            else -> null
        }
    }

    private suspend fun upload(request: HttpRequest): HttpResponse {
        val id = service.addPhoto(request.body) ?: throw ApiError(400, "That file is not a picture")
        service.readInBackground()
        return json(JSONObject().put("id", id))
    }

    private suspend fun clearer(request: HttpRequest): HttpResponse {
        val id = id(request.query["parcel"]) ?: throw ApiError(400, "Which parcel?")
        val result = service.addPhotoTo(id, request.body)
        if (result is ShippingResult.Ok) service.readInBackground()
        return answer(result)
    }

    /** Shared photos that have not been sorted, taken as parcel labels. Sarees are sorted on the phone. */
    private suspend fun sort(b: JSONObject): HttpResponse {
        if (service.takeShare(b.getLong("share")) == 0) throw ApiError(409, "Those photos were already sorted on the phone.")
        service.readInBackground()
        return ok()
    }

    private suspend fun shipWithPhoto(request: HttpRequest): HttpResponse {
        val order = id(request.query["order"]) ?: throw ApiError(400, "Which order?")
        return answer(service.shipManually(order, request.query["courier"].orEmpty(), request.query["tracking"].orEmpty(), request.body.takeIf { it.isNotEmpty() }, ACTOR, request.query["due"]?.toIntOrNull() ?: 0))
    }

    private suspend fun labelCheck(request: HttpRequest): HttpResponse {
        val order = id(request.query["order"]) ?: throw ApiError(400, "Which order?")
        val c = service.checkLabel(order, request.body, areas(request))
        return json(
            JSONObject().put("courier", c.courier).put("docket", c.docket).put("readCourier", c.readCourier)
                .put("suggestion", c.suggestion).put("viewEmpty", c.viewEmpty)
                .put("choices", JSONArray().also { a -> c.choices.forEach { a.put(JSONObject().put("value", it.first).put("source", it.second)) } })
                .put("blocker", c.blocker ?: JSONObject.NULL).put("mustType", c.mustType)
                .put("orderIds", JSONArray(c.orderIds)).put("missingCourier", c.missingCourier).put("missingDocket", c.missingDocket)
                .put("stamp", c.stamp).put("couriers", JSONArray(ParcelLabel.couriers)),
        )
    }

    private suspend fun labelAttach(request: HttpRequest): HttpResponse {
        val order = id(request.query["order"]) ?: throw ApiError(400, "Which order?")
        fun q(name: String) = request.query[name].orEmpty()
        return answer(service.attachPhoto(order, request.body, q("stamp"), q("typed"), q("courier"), q("docket"), ACTOR, areas(request)))
    }

    /** The parts read from the view: "left,top,right,bottom" as fractions, several joined with ";". */
    private fun areas(request: HttpRequest): List<LabelRegion> =
        request.query["areas"].orEmpty().split(';').filter { it.isNotBlank() }.map { area ->
            val e = area.split(',').mapNotNull { it.toFloatOrNull()?.takeIf { n -> n in 0f..1f } }
            if (e.size != 4 || e[2] <= e[0] || e[3] <= e[1]) throw ApiError(400, "Nothing to read in that part")
            LabelRegion(e[0], e[1], e[2], e[3])
        }.also { if (it.size > 8) throw ApiError(400, "Too many parts read. Close this and pick the photo again.") }

    private suspend fun photo(request: HttpRequest): HttpResponse {
        val id = id(request.path.removePrefix("/api/shipping/photo/")) ?: throw ApiError(404, "Photo not found")
        val photo = dao.photo(id) ?: throw ApiError(404, "Photo not found")
        // A smaller copy for looking at; the original, byte for byte, when it is downloaded.
        val max = request.query["max"]?.toIntOrNull()?.coerceIn(100, 3000)
        // A download may carry the logo, in a strip under the label unless asked onto it.
        val mark = com.saayu.collection.domain.LogoChoice.fromJson(request.query["logo"])
        if (max == null && request.query["download"] == "1" && mark.has("parcel-$id")) {
            val source = service.store.file(photo.filePath).takeIf { it.isFile } ?: throw ApiError(404, "Photo not found")
            val stamped = logo?.bytes(source, mark, "parcel-$id", parcel = true) ?: throw ApiError(500, "The logo could not be added")
            return HttpResponse(200, "image/jpeg", stamped, mapOf("Content-Disposition" to "attachment; filename=\"parcel-$id.jpg\""))
        }
        val bytes = if (max != null) service.store.jpeg(photo.filePath, max) else service.store.file(photo.filePath).takeIf { it.isFile }?.readBytes()
        bytes ?: throw ApiError(404, "Photo not found")
        val extension = if (max != null) "jpg" else photo.filePath.substringAfterLast('.')
        val type = when (extension) { "png" -> "image/png"; "webp" -> "image/webp"; "heic" -> "image/heic"; else -> "image/jpeg" }
        val headers = mutableMapOf("Cache-Control" to "private, max-age=86400")
        if (request.query["download"] == "1") headers["Content-Disposition"] = "attachment; filename=\"parcel-$id.$extension\""
        return HttpResponse(200, type, bytes, headers)
    }

    private suspend fun order(request: HttpRequest): HttpResponse? {
        val parts = request.path.removePrefix("/api/shipping/order/").split('/')
        val orderId = id(parts.getOrNull(0)) ?: return null
        if (request.method == "GET" && parts.size == 1) {
            val s = service.shipment(orderId) ?: return json(JSONObject().put("shipment", JSONObject.NULL))
            val photos = JSONArray()
            s.photos.forEach { photos.put(it.id) }
            return json(
                JSONObject().put(
                    "shipment",
                    JSONObject().put("courier", s.courier).put("docket", s.docket).put("trackingUrl", s.trackingUrl ?: JSONObject.NULL)
                        .put("photos", photos).put("sameParcel", JSONArray(s.sameParcel)).put("history", JSONArray(s.history))
                        .put("canFix", s.canFix).put("message", s.message).put("removable", JSONArray(s.removable)),
                ),
            )
        }
        if (request.method != "POST") return null
        val b = body(request)
        return when (parts.getOrNull(1)) {
            "docket" -> answer(service.correctDocket(orderId, b.getString("docket"), b.optString("reason"), ACTOR))
            "remove-photo" -> answer(service.removeAddedPhoto(orderId, b.getLong("photo"), b.optString("reason"), ACTOR))
            "undo" -> answer(service.undo(orderId, b.optString("reason"), ACTOR))
            else -> null
        }
    }

    private fun answer(r: ShippingResult): HttpResponse = when (r) {
        is ShippingResult.Ok -> json(JSONObject().put("ok", true).put("orderIds", JSONArray(r.orderIds)))
        is ShippingResult.Refused -> throw ApiError(409, r.message)
    }

    private fun id(text: String?) = text?.toLongOrNull()
    private fun body(request: HttpRequest) = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")

    private companion object { const val ACTOR = "Laptop" }
}
