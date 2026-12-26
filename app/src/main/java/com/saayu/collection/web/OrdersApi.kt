package com.saayu.collection.web

import com.saayu.collection.data.AddResult
import com.saayu.collection.data.OrderFull
import com.saayu.collection.data.OrderResult
import com.saayu.collection.data.OrderService
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.PhotoStore
import com.saayu.collection.data.PlaceRequest
import com.saayu.collection.data.PriceEdit
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.delivery
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.saayu.collection.domain.DiscountInput
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The cart, checkout and order pages' API. Every step calls [OrderService], the same code the phone uses. */
class OrdersApi(
    private val service: OrderService,
    private val photos: PhotoStore,
    private val shipping: com.saayu.collection.data.ShippingService? = null,
    private val logo: com.saayu.collection.data.LogoStamp? = null,
) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val p = request.path
        val m = request.method
        return when {
            m == "GET" && p == "/api/cart" -> cart()
            m == "POST" && p == "/api/cart/add" -> addToCart(request)
            m == "POST" && p == "/api/cart/clear" -> { service.clearCart(); ok() }
            p.startsWith("/api/cart/lines/") -> cartLine(request)
            m == "POST" && p == "/api/checkout" -> checkout(request)
            m == "GET" && p == "/api/advance" -> sources(service.money.advanceSources(request.query["customer"]?.toLongOrNull() ?: 0L))
            m == "GET" && p == "/api/money" -> money(request.query["wholesaler"]?.toLongOrNull() ?: 0L)
            m == "GET" && p == "/api/pics" -> pics(request.query["orders"].orEmpty())
            m == "GET" && p == "/api/orders" -> list()
            p.startsWith("/api/orders/") -> one(request)
            else -> null
        }
    }

    // ----- cart -----
    private suspend fun cart(): HttpResponse {
        val c = service.cartData()
        val arr = JSONArray()
        c.lines.forEach {
            arr.put(JSONObject().put("id", it.item.id).put("sareeId", it.item.sareeId).put("name", it.saree?.name ?: "Saree removed").put("code", it.saree?.code.orEmpty())
                .put("color", it.item.colorName).put("quantity", it.item.quantity).put("unitPrice", it.item.unitPrice)
                .put("wholesalePrice", it.saree?.wholesalePrice ?: 0).put("photo", it.photo ?: JSONObject.NULL).put("mainOnly", it.mainOnly).put("total", it.total))
        }
        return json(JSONObject().put("lines", arr).put("total", c.total).put("count", c.count).put("wholesalerName", c.wholesalerName).put("archived", c.archived))
    }

    private suspend fun addToCart(request: HttpRequest): HttpResponse {
        val b = body(request)
        val r = service.addToCart(b.optLong("sareeId"), b.optString("color", ""), b.optInt("quantity", 1), b.optBoolean("startNew", false))
            ?: return err(404, "Saree not found")
        return when (r) {
            AddResult.ADDED -> ok()
            AddResult.OTHER_WHOLESALER -> HttpResponse.json(409, JSONObject().put("error", "Your cart has another supplier's sarees.").put("otherWholesaler", true).toString())
            AddResult.ARCHIVED -> err(400, "This supplier is archived")
        }
    }

    private suspend fun cartLine(request: HttpRequest): HttpResponse? {
        val id = request.path.removePrefix("/api/cart/lines/").toLongOrNull() ?: return null
        return when (request.method) {
            "PUT" -> {
                val b = body(request)
                if (b.has("quantity")) service.setCartQuantity(id, b.getInt("quantity"))
                if (b.has("price")) { val price = b.getInt("price"); if (price <= 0) return err(400, "Enter a price above zero"); service.setCartPrice(id, price) }
                ok()
            }
            "DELETE" -> { service.removeCartLine(id); ok() }
            else -> null
        }
    }

    private suspend fun checkout(request: HttpRequest): HttpResponse {
        val b = body(request)
        val lineAddress = HashMap<Long, Long>()
        b.optJSONObject("lineAddress")?.let { o -> o.keys().forEach { k -> k.toLongOrNull()?.let { lineAddress[it] = o.getLong(k) } } }
        val method = runCatching { PayMethod.valueOf(b.optString("method", "UPI")) }.getOrDefault(PayMethod.UPI)
        return result(service.place(PlaceRequest(b.optLong("customerId"), b.optLong("addressId"), lineAddress, b.optBoolean("paidConfirmed", false), method,
            b.optJSONObject("advance")?.let { o -> o.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to amounts(o.optJSONObject(k)) } }.toMap() }.orEmpty(),
            b.optJSONObject("discount")?.let { o -> o.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { id -> discount(o.optJSONObject(k))?.let { id to it } } }.toMap() }.orEmpty(),
            b.optJSONObject("partCash")?.let { o -> o.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to o.optInt(k, 0) } }.toMap() }))) { r ->
            JSONObject().put("ids", JSONArray(r.ids))
        }
    }

    private fun discount(o: JSONObject?): DiscountInput? =
        o?.let { DiscountInput(it.optInt("amount", 0), it.optInt("percent", 0), it.optBoolean("belowCostOk", false)) }

    // ----- money -----
    private fun amounts(o: JSONObject?): Map<Long, Int> =
        o?.keys()?.asSequence()?.mapNotNull { k -> k.toLongOrNull()?.let { it to o.getInt(k) } }?.filter { it.second > 0 }?.toMap().orEmpty()

    private fun sourcesJson(list: List<com.saayu.collection.data.MoneySource>) = JSONArray().also { arr ->
        list.forEach {
            arr.put(JSONObject().put("orderId", it.orderId).put("sareeName", it.sareeName).put("customerName", it.customerName)
                .put("cancelledAt", it.cancelledAt ?: JSONObject.NULL).put("available", it.available))
        }
    }

    private fun sources(list: List<com.saayu.collection.data.MoneySource>) = json(JSONObject().put("sources", sourcesJson(list)))

    /** Customer advances, wholesaler credits and the old cancelled orders still to be reviewed. */
    private suspend fun money(wholesalerId: Long): HttpResponse {
        val l = service.moneyLists(wholesalerId)
        fun rows(list: List<com.saayu.collection.data.MoneyListRow>) = JSONArray().also { arr ->
            list.forEach {
                arr.put(JSONObject().put("orderId", it.order.id).put("customerName", it.customerName).put("sareeName", it.sareeName)
                    .put("wholesalerName", it.wholesalerName).put("paidIn", it.paidIn).put("paidOut", it.paidOut).put("archived", it.order.archivedAt != null).put("cancelled", it.order.status == OrderStatus.CANCELLED))
            }
        }
        return json(JSONObject().put("advances", rows(l.advances)).put("credits", rows(l.credits)).put("review", rows(l.toReview)))
    }

    private suspend fun splitPlan(id: Long, b: JSONObject): HttpResponse {
        val p = service.money.plan(id, amounts(b.optJSONObject("units"))) ?: return json(JSONObject().put("plan", JSONObject.NULL))
        fun range(r: com.saayu.collection.domain.MoveRange) = JSONObject().put("min", r.min).put("max", r.max).put("fixed", r.fixed)
        return json(JSONObject().put("plan", JSONObject().put("removedSelling", p.removedSelling).put("removedCost", p.removedCost)
            .put("newSelling", p.newSelling).put("newCost", p.newCost).put("paid", p.paid).put("paidOut", p.paidOut)
            .put("customer", range(p.customer)).put("wholesaler", range(p.wholesaler)).put("whole", p.whole).put("snapshot", p.snapshot)))
    }

    private suspend fun refund(id: Long, b: JSONObject, method: PayMethod): HttpResponse {
        val amount = b.optInt("amount", 0)
        val expected = b.optInt("expected", 0)
        val note = b.optString("note", "")
        val at = b.optLong("paidAt", System.currentTimeMillis())
        return result(when {
            b.optString("side") == "wholesaler" -> service.money.refundCredit(id, amount, expected, method, note, at)
            b.optString("from") == "held" || service.full(id)?.order?.status == OrderStatus.CANCELLED -> service.money.refundAdvance(id, amount, expected, method, note, at)
            else -> service.money.refundOverpaid(id, amount, expected, method, note, at)
        })
    }

    private fun answer(o: JSONObject?): com.saayu.collection.data.ReviewAnswer? = when (o?.optString("answer")) {
        "held" -> com.saayu.collection.data.ReviewAnswer.Held
        "later" -> com.saayu.collection.data.ReviewAnswer.Later
        "refunded" -> com.saayu.collection.data.ReviewAnswer.Refunded(
            o.optInt("amount", 0), runCatching { PayMethod.valueOf(o.optString("method", "UPI")) }.getOrDefault(PayMethod.UPI),
        )
        else -> null
    }

    /** Balances, linked orders and the two notes that can be sent about a cancellation. */
    private suspend fun moneyJson(d: OrderFull): JSONObject {
        val o = d.order
        val m = service.orderMoney(o.id)
        val parts = JSONArray()
        m.parts.forEach {
            parts.put(JSONObject().put("id", it.id).put("price", it.sellingPrice).put("reason", it.cancelReason)
                .put("cancelledAt", it.cancelledAt ?: JSONObject.NULL).put("undone", it.undoneAt != null))
        }
        val customerNote = com.saayu.collection.domain.Money.customerNote(
            d.customer?.name.orEmpty(), d.items.mapNotNull { it.saree?.name }.distinct(), o.cancelReason, m.advance,
        )
        val wholesalerNote = com.saayu.collection.domain.Money.wholesalerNote(
            o.splitFromOrderId.takeIf { it != 0L } ?: o.id,
            d.items.map { r -> listOf(r.saree?.name.orEmpty(), r.saree?.code.orEmpty(), r.item.colorName).filter { it.isNotBlank() }.joinToString(" ") + " \u00D7 " + r.item.quantity },
            o.cancelReason, m.credit,
        )
        return JSONObject().put("advance", m.advance).put("credit", m.credit).put("needsReview", m.needsReview).put("overpaid", m.overpaid)
            .put("replaces", reuseJson(m.replaces)).put("replacedBy", reuseJson(m.replacedBy))
            .put("parts", parts).put("holds", JSONArray().also { arr ->
                m.holds.forEach { arr.put(JSONObject().put("kind", it.kind.name).put("amount", it.amount).put("at", it.at).put("oldTotal", it.oldTotal).put("newTotal", it.newTotal)) }
            }).put("originalId", m.original?.id ?: 0).put("undoBlocker", m.undoBlocker ?: JSONObject.NULL)
            .put("archiveBlocker", m.archiveBlocker ?: JSONObject.NULL).put("customerNote", customerNote).put("wholesalerNote", wholesalerNote)
            .put("advanceSources", sourcesJson(if (o.status == OrderStatus.CANCELLED) emptyList() else service.money.advanceSources(o.customerId)))
            .put("creditSources", sourcesJson(if (o.status == OrderStatus.CANCELLED) emptyList() else service.money.creditSources(service.money.wholesalerOf(o))))
    }

    private fun reuseJson(list: List<com.saayu.collection.domain.Money.Reuse>) = JSONArray().also { arr ->
        list.forEach { arr.put(JSONObject().put("orderId", it.orderId).put("advance", it.advance).put("credit", it.credit)) }
    }

    /** The sarees of the asked orders as pictures, for rows and dialogs that only know the order number. */
    private suspend fun pics(asked: String): HttpResponse {
        val out = JSONObject()
        asked.split(',').mapNotNull { it.toLongOrNull() }.distinct().take(200).forEach { id ->
            val arr = JSONArray()
            service.orderPics(id).forEach {
                arr.put(JSONObject().put("name", it.name).put("color", it.color).put("quantity", it.quantity)
                    .put("photo", it.pic.path ?: JSONObject.NULL).put("mainOnly", it.pic.mainOnly))
            }
            out.put(id.toString(), arr)
        }
        return json(JSONObject().put("orders", out))
    }

    // ----- orders -----
    private suspend fun list(): HttpResponse {
        val arr = JSONArray()
        service.list().forEach {
            val o = it.order
            arr.put(JSONObject().put("id", o.id).put("customerId", o.customerId).put("customerName", it.customerName).put("sareeName", it.sareeName).put("extraItems", it.extraItems)
                .put("cover", it.cover ?: JSONObject.NULL).put("mainOnly", it.mainOnly).put("price", o.sellingPrice).put("wholesalePrice", o.wholesalePrice).put("received", it.received)
                .put("state", it.state.name).put("stateLabel", it.state.label).put("cancelled", o.status == OrderStatus.CANCELLED).put("archived", o.archivedAt != null)
                .put("orderedAt", o.orderedAt).put("wholesalerId", it.wholesalerId).put("advance", it.advance).put("credit", it.credit))
        }
        return json(JSONObject().put("orders", arr))
    }

    private suspend fun one(request: HttpRequest): HttpResponse? {
        val parts = request.path.removePrefix("/api/orders/").split('/')
        val id = parts[0].toLongOrNull() ?: return null
        val m = request.method
        if (parts.size == 1) return if (m == "GET") detail(id) else null
        val action = parts[1]
        if (m == "GET") return when (action) {
            "photos-zip" -> photosZip(id, request.query["logo"])
            "shipped-message" -> shippedMessage(id, request)
            else -> null
        }
        if (m != "POST") return null
        val b = body(request)
        fun method() = runCatching { PayMethod.valueOf(b.optString("method", "UPI")) }.getOrDefault(PayMethod.UPI)
        return when (action) {
            "payment" -> result(service.recordPayment(id, b.optInt("amount", 0), method(), b.optString("note", ""), amounts(b.optJSONObject("advance")),
                if (b.has("expected")) b.optInt("expected") else null))
            "split-plan" -> splitPlan(id, b)
            "cancel-units" -> result(service.money.cancelUnits(com.saayu.collection.data.CancelUnits(
                id, amounts(b.optJSONObject("units")), b.optString("reason", ""), b.optString("snapshot", ""),
                if (b.isNull("customerMoney")) null else b.getInt("customerMoney"),
                if (b.isNull("wholesalerMoney")) null else b.getInt("wholesalerMoney"),
            )))
            "undo" -> result(service.money.undo(id))
            "refund" -> refund(id, b, method())
            "keep" -> result(service.money.keep(id, b.optInt("amount", 0), b.optInt("expected", 0)))
            "review" -> result(service.money.review(id, answer(b.optJSONObject("customer")), answer(b.optJSONObject("wholesaler"))))
            "sent" -> result(service.markSent(id))
            "confirm" -> result(service.confirm(id))
            "cancel" -> result(service.cancel(id, b.optString("reason", "").ifBlank { com.saayu.collection.domain.Money.CUSTOMER_CANCELLED }))
            "delivered" -> result(service.markDelivered(id))
            "archive" -> result(service.setArchived(id, true))
            "unarchive" -> result(service.setArchived(id, false))
            "issue" -> result(service.reportIssue(id, b.optString("note", "")))
            "resolve" -> result(service.resolveIssue(id))
            "ship" -> ship(id, b.optString("courier", ""), b.optString("tracking", ""))
            "pay-wholesaler" -> result(service.payWholesaler(id, method(), b.optString("note", ""), amounts(b.optJSONObject("credit"))))
            "address" -> result(service.changeAddress(id, b.optLong("addressId")))
            "prices" -> {
                val edits = b.optJSONArray("lines")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { l ->
                    PriceEdit(l.getLong("itemId"), if (l.isNull("wholesale")) null else l.getInt("wholesale"), if (l.isNull("customer")) null else l.getInt("customer")) } } }.orEmpty()
                result(service.editPrices(id, edits, b.optBoolean("changeCustomer", false), b.optBoolean("confirm", false),
                    discount(b.optJSONObject("discount")), b.optInt("reapply", 0), if (b.has("expectedHeld")) b.optInt("expectedHeld") else null))
            }
            else -> null
        }
    }

    /** Shipping by hand also goes into the shipment history. */
    private suspend fun ship(id: Long, courier: String, tracking: String): HttpResponse {
        val s = shipping ?: return result(service.ship(id, courier, tracking))
        return when (val r = s.shipManually(id, courier, tracking, null, "Laptop")) {
            is com.saayu.collection.data.ShippingResult.Ok -> ok()
            is com.saayu.collection.data.ShippingResult.Refused -> err(if (r.message.startsWith("Order #")) 409 else 400, r.message)
        }
    }

    private fun day(ms: Long) = com.saayu.collection.domain.DisplayDate.day(ms)

    private suspend fun detail(id: Long): HttpResponse {
        val d = service.full(id) ?: return err(404, "Order not found")
        val o = d.order
        val items = JSONArray()
        d.items.forEach {
            items.put(JSONObject().put("id", it.item.id).put("sareeId", it.item.sareeId).put("name", it.saree?.name ?: "Saree removed").put("code", it.saree?.code.orEmpty())
                .put("color", it.item.colorName).put("quantity", it.item.quantity).put("unitPrice", it.item.unitPrice).put("unitWholesalePrice", it.item.unitWholesalePrice)
                .put("discount", it.item.discount)
                .put("photo", it.photo ?: JSONObject.NULL).put("mainOnly", it.mainOnly))
        }
        val pays = JSONArray()
        d.payments.forEach {
            pays.put(JSONObject().put("id", it.id).put("direction", it.direction.name).put("amount", it.amount).put("method", it.method.name).put("note", it.note).put("paidAt", it.paidAt)
                .put("kind", it.kind.name).put("linkedOrderId", it.linkedOrderId).put("label", com.saayu.collection.domain.Money.label(it)))
        }
        val cu = d.customer
        val delivery = o.delivery(cu)
        val wholesalerPhone = d.wholesaler?.whatsappNumber.orEmpty()
        val customerPhone = cu?.mobile.orEmpty()
        val customerMessage = service.customerMessage(d)
        val wholesalerMessage = service.wholesalerMessage(d)
        val out = JSONObject().put("id", o.id).put("status", o.status.name).put("state", d.state.name).put("stateLabel", d.state.label)
            .put("customerId", o.customerId).put("customerName", cu?.name.orEmpty()).put("customerMobile", customerPhone)
            .put("wholesalerId", d.wholesaler?.id ?: 0).put("wholesalerName", d.wholesaler?.name.orEmpty()).put("wholesalerPhone", wholesalerPhone)
            .put("wholesalerArchived", d.wholesaler?.isArchived == true)
            .put("price", o.sellingPrice).put("wholesalePrice", o.wholesalePrice).put("received", d.received).put("paidOut", d.paidOut)
            .put("remaining", OrderRules.remaining(o.sellingPrice, d.received)).put("wholesalerDue", OrderRules.wholesalerDue(o, d.paidOut))
            .put("orderedAt", o.orderedAt).put("sentAt", o.sentToWholesalerAt ?: JSONObject.NULL).put("shippedAt", o.shippedAt ?: JSONObject.NULL)
            .put("deliveredAt", o.deliveredAt ?: JSONObject.NULL).put("expectedAt", o.expectedAt ?: JSONObject.NULL)
            .put("courier", o.courier).put("tracking", o.trackingNumber).put("issueNote", o.issueNote).put("archived", o.archivedAt != null)
            .put("deliveryDays", d.wholesaler?.deliveryDays ?: 6)
            .put("cancelReason", o.cancelReason).put("cancelledAt", o.cancelledAt ?: JSONObject.NULL).put("splitFrom", o.splitFromOrderId)
            .put("undone", o.undoneAt != null).put("money", moneyJson(d))
            .put("discount", d.items.sumOf { it.item.discount }).put("discountPercent", o.discountPercent).put("held", d.held)
            .put("items", items).put("payments", pays)
            .put("delivery", JSONObject().put("label", delivery.label).put("name", delivery.name).put("mobile", delivery.mobile).put("address", delivery.address))
            .put("canEditPrices", OrderRules.canEditPrices(o)).put("canEditWholesalerPrice", OrderRules.canEditWholesalerPrice(o, d.paidOut))
            .put("canChangeAddress", OrderRules.canChangeAddress(o)).put("canConfirm", OrderRules.canConfirm(o))
            .put("canShip", OrderRules.canShip(o, d.paidOut)).put("canPayWholesaler", OrderRules.canPayWholesaler(o, d.paidOut, d.received))
            .put("partPayment", o.paymentMode == com.saayu.collection.data.PaymentMode.PART).put("waitsForBalance", OrderRules.waitsForBalance(o, d.received)).put("requiredNow", OrderRules.requiredNow(o))
            .put("canSend", OrderRules.canSendToWholesaler(o, d.received))
            .put("customerMessage", customerMessage).put("wholesalerMessage", wholesalerMessage)
            .put("wholesalerReminder", service.wholesalerReminder(d, sentOn = o.sentToWholesalerAt?.let { day(it) }))
            .put("paymentReminder", service.paymentReminder(d)).put("claimMessage", service.claimMessage(d))
            .put("wholesalerWa", OrderRules.whatsappNumber(wholesalerPhone)).put("customerWa", OrderRules.whatsappNumber(customerPhone))
            .put("wholesalerLink", if (wholesalerPhone.isBlank()) JSONObject.NULL else OrderRules.waLink(wholesalerPhone, wholesalerMessage))
            .put("reminderLink", if (customerPhone.isBlank()) JSONObject.NULL else OrderRules.waLink(customerPhone, service.paymentReminder(d)))
            .put("claimLink", if (wholesalerPhone.isBlank()) JSONObject.NULL else OrderRules.waLink(wholesalerPhone, service.claimMessage(d)))
            .put("customerLink", if (customerPhone.isBlank()) JSONObject.NULL else OrderRules.waLink(customerPhone, customerMessage))
        return json(out)
    }

    private suspend fun shippedMessage(id: Long, request: HttpRequest): HttpResponse {
        val d = service.full(id) ?: return err(404, "Order not found")
        val days = d.wholesaler?.deliveryDays ?: 6
        val expected = day(d.order.expectedAt ?: OrderRules.expectedAt(System.currentTimeMillis(), days))
        val text = service.shippedMessage(d, request.query["courier"].orEmpty(), request.query["tracking"].orEmpty(), expected)
        val phone = d.customer?.mobile.orEmpty()
        return json(JSONObject().put("text", text).put("expected", expected).put("link", if (phone.isBlank()) JSONObject.NULL else OrderRules.waLink(phone, text)))
    }

    /** One photo per saree line, the color's own photo, named in order so the wholesaler's chat shows what to send. */
    private suspend fun photosZip(id: Long, logoJson: String?): HttpResponse {
        val mark = com.saayu.collection.domain.LogoChoice.fromJson(logoJson)
        val d = service.full(id) ?: return err(404, "Order not found")
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            d.items.forEachIndexed { i, r ->
                val path = r.photo ?: return@forEachIndexed
                if (!photos.isStored(path)) return@forEachIndexed
                val f = photos.file(path).takeIf { it.exists() } ?: return@forEachIndexed
                val name = "${i + 1}-${(r.saree?.code?.ifBlank { null } ?: r.saree?.name ?: "saree")}-${r.item.colorName.ifBlank { "photo" }}.jpg".replace(Regex("[^A-Za-z0-9._-]"), "_")
                zip.putNextEntry(ZipEntry(name)); zip.write((if (mark.on) logo?.bytes(f, mark, path) else null) ?: f.readBytes()); zip.closeEntry()
            }
        }
        return HttpResponse(200, "application/zip", out.toByteArray(), mapOf("Content-Disposition" to "attachment; filename=\"order-$id-photos.zip\""))
    }

    private fun result(r: OrderResult, extra: (OrderResult.Ok) -> JSONObject = { JSONObject().put("ok", true) }): HttpResponse = when (r) {
        is OrderResult.Ok -> json(extra(r))
        is OrderResult.Invalid -> err(if (r.message == "Order not found") 404 else if (r.message.startsWith("This order has changed")) 409 else 400, r.message)
    }

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")
    private fun err(status: Int, message: String) = HttpResponse.json(status, JSONObject().put("error", message).toString())
}
