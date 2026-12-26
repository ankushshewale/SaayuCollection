package com.saayu.collection.web

import com.saayu.collection.data.CreditRow
import com.saayu.collection.data.DeleteCheck
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.WholesalerDraft
import com.saayu.collection.data.WholesalerLedger
import com.saayu.collection.data.WholesalerResult
import com.saayu.collection.data.WholesalerService
import org.json.JSONArray
import org.json.JSONObject

/** The wholesaler pages' API: list with what is owed, details, save, remove, and paying what is owed. */
class WholesalersApi(
    private val service: WholesalerService,
    /** Lets the phone drop an archived wholesaler it had chosen, as archiving on the phone does. */
    private val onArchived: (Long) -> Unit = {},
) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val p = request.path
        val m = request.method
        return when {
            m == "GET" && p == "/api/wholesaler-overview" -> overview()
            m == "POST" && p == "/api/wholesalers" -> save(0, request)
            p.startsWith("/api/wholesalers/") -> one(request)
            else -> null
        }
    }

    private suspend fun overview(): HttpResponse {
        val arr = JSONArray()
        service.manageList().forEach {
            arr.put(JSONObject().put("id", it.wholesaler.id).put("name", it.wholesaler.name).put("whatsapp", it.wholesaler.whatsappNumber)
                .put("deliveryDays", it.wholesaler.deliveryDays).put("margin", it.wholesaler.defaultMargin).put("freeShipping", it.wholesaler.freeShipping)
                .put("sareeCount", it.sareeCount).put("owed", it.owed).put("totals", totalsJson(it.totals)).put("reason", it.totals.reason.orEmpty()).put("needsReview", it.needsReview)
                .put("credit", it.credit).put("toReview", it.toReview).put("removed", it.wholesaler.isArchived))
        }
        return json(JSONObject().put("wholesalers", arr))
    }

    private suspend fun one(request: HttpRequest): HttpResponse? {
        val parts = request.path.removePrefix("/api/wholesalers/").split('/')
        val id = parts[0].toLongOrNull() ?: return null
        val m = request.method
        return when {
            parts.size == 1 && m == "GET" -> service.ledger(id)?.takeIf { !it.wholesaler.isArchived }?.let { l ->
                val sources = JSONArray()
                service.creditSources(id).forEach {
                    sources.put(JSONObject().put("orderId", it.orderId).put("sareeName", it.sareeName).put("customerName", it.customerName)
                        .put("cancelledAt", it.cancelledAt ?: JSONObject.NULL).put("available", it.available))
                }
                json(ledgerJson(l).put("credit", l.credit).put("creditSources", sources))
            } ?: err(404, "Supplier not found")
            parts.size == 2 && parts[1] == "account" && m == "GET" -> account(id)
            parts.size == 2 && parts[1] == "delete-check" && m == "GET" -> json(deleteJson(service.deleteCheck(id), deleted = false))
            // Its own route: DELETE on the supplier has always meant Archive, and an old open page must never delete.
            parts.size == 2 && parts[1] == "delete-permanently" && m == "POST" -> {
                val result = service.deletePermanently(id)
                val deleted = result is DeleteCheck.Eligible
                if (deleted) onArchived(id)
                json(deleteJson(result, deleted))
            }
            parts.size == 1 && m == "PUT" -> save(id, request)
            parts.size == 1 && m == "DELETE" -> if (service.ledger(id)?.wholesaler?.isArchived == false && service.archive(id)) { onArchived(id); ok() } else err(404, "Supplier not found")
            parts.size == 2 && parts[1] == "pay" && m == "POST" -> pay(id, request)
            parts.size == 2 && parts[1] == "reactivate" && m == "POST" -> reactivate(id, request)
            else -> null
        }
    }

    private fun deleteJson(c: DeleteCheck, deleted: Boolean): JSONObject {
        val o = JSONObject().put("deleted", deleted)
        return when (c) {
            is DeleteCheck.Eligible -> o.put("result", "eligible").put("name", c.name).put("oldWords", c.hasOldWords)
            is DeleteCheck.Linked -> o.put("result", "linked").put("name", c.name).put("archived", c.archived)
                .put("lines", JSONArray().also { a -> c.links.lines().forEach { a.put(JSONArray().put(it.first).put(it.second)) } })
            is DeleteCheck.OnlySupplier -> o.put("result", "only").put("name", c.name)
            is DeleteCheck.BeforeLock -> o.put("result", "beforeLock").put("name", c.name).put("archived", c.archived)
            DeleteCheck.Gone -> o.put("result", "gone")
        }
    }

    /** Archived wholesalers too: their account stays readable. */
    private suspend fun account(id: Long): HttpResponse {
        val a = service.account(id) ?: return err(404, "Supplier not found")
        fun rows(list: List<CreditRow>) = JSONArray().also { out ->
            list.forEach { r ->
                val s = r.source
                val lines = JSONArray()
                r.lines.forEach { lines.put(JSONObject().put("name", it.name).put("code", it.code).put("color", it.color).put("quantity", it.quantity).put("photo", it.pic.path ?: JSONObject.NULL).put("mainOnly", it.pic.mainOnly)) }
                out.put(JSONObject().put("orderId", s.order.id).put("customerName", r.customerName).put("reason", s.order.cancelReason)
                    .put("cancelledAt", s.order.cancelledAt ?: JSONObject.NULL).put("splitFrom", s.order.splitFromOrderId)
                    .put("credit", s.credit).put("used", s.used).put("refunded", s.refunded).put("remaining", s.remaining).put("lines", lines))
            }
        }
        val history = JSONArray()
        a.history.forEach {
            history.put(JSONObject().put("kind", it.kind.name).put("orderId", it.source.id).put("reason", it.source.cancelReason).put("usedOn", it.usedOn)
                .put("date", it.date ?: JSONObject.NULL).put("change", it.change).put("held", it.held).put("method", it.method?.name ?: "").put("note", it.note))
        }
        val w = a.wholesaler
        return json(JSONObject().put("id", w.id).put("name", w.name).put("removed", w.isArchived).put("owed", a.owed).put("totals", totalsJson(a.totals)).put("owingCount", a.owingCount)
            .put("credit", a.credit).put("outstanding", rows(a.outstanding)).put("settled", rows(a.settled)).put("history", history)
            .put("toReview", JSONArray(a.toReview)))
    }

    private fun ledgerJson(l: WholesalerLedger): JSONObject {
        val w = l.wholesaler
        val owing = JSONArray()
        l.owing.forEach { owing.put(JSONObject().put("orderId", it.order.id).put("customerName", it.customerName).put("payable", it.payable).put("block", it.state.block?.reason.orEmpty()).put("sareeName", it.sareeName).put("owed", it.owed).put("sentAt", it.order.sentToWholesalerAt ?: JSONObject.NULL)) }
        val history = JSONArray()
        l.history.forEach { history.put(JSONObject().put("id", it.payment.id).put("orderId", it.payment.orderId).put("amount", it.payment.amount).put("method", it.payment.method.name).put("kind", it.payment.kind.name).put("linkedOrderId", it.payment.linkedOrderId).put("paidAt", it.payment.paidAt).put("sareeName", it.sareeName).put("customerName", it.customerName)) }
        return JSONObject().put("id", w.id).put("name", w.name).put("whatsapp", w.whatsappNumber).put("deliveryDays", w.deliveryDays).put("margin", w.defaultMargin)
            .put("freeShipping", w.freeShipping).put("sareeCount", l.sareeCount).put("totals", totalsJson(l.totals)).put("totalOwed", l.totalOwed).put("paidThisMonth", l.paidThisMonth)
            .put("owing", owing).put("history", history)
    }

    private suspend fun save(id: Long, request: HttpRequest): HttpResponse {
        val b = body(request)
        val draft = WholesalerDraft(id, b.optString("name", ""), b.optString("whatsapp", ""), b.optInt("deliveryDays", 6), b.optInt("margin", 200), b.optBoolean("freeShipping", true))
        return when (val r = service.save(draft)) {
            is WholesalerResult.Saved -> json(JSONObject().put("id", r.id))
            is WholesalerResult.Invalid -> err(if (r.message.endsWith("archived") || r.message.endsWith("deleted")) 404 else 400, r.message)
            is WholesalerResult.NameArchived -> conflict(JSONObject().put("error", "${r.name} is archived").put("archivedId", r.id).put("name", r.name).put("sareeCount", r.sareeCount))
            is WholesalerResult.NameTaken -> conflict(JSONObject().put("error", "A supplier called ${r.name} already exists").put("nameTaken", true))
        }
    }

    private suspend fun reactivate(id: Long, request: HttpRequest): HttpResponse {
        val name = body(request).optString("name", "").ifBlank { null }
        return when (val r = service.reactivate(id, name)) {
            is WholesalerResult.Saved -> json(JSONObject().put("id", r.id))
            is WholesalerResult.Invalid -> err(400, r.message)
            is WholesalerResult.NameTaken -> conflict(JSONObject().put("error", "A supplier called ${r.name} already exists").put("nameTaken", true))
            is WholesalerResult.NameArchived -> err(400, "${r.name} is archived")
        }
    }

    private suspend fun pay(id: Long, request: HttpRequest): HttpResponse {
        val b = body(request)
        val ids = b.optJSONArray("orderIds")?.let { a -> (0 until a.length()).map { a.getLong(it) } }.orEmpty()
        val method = runCatching { PayMethod.valueOf(b.optString("method", "UPI")) }.getOrDefault(PayMethod.UPI)
        val c = b.optJSONObject("credit")
        val pool = c?.keys()?.asSequence()?.mapNotNull { k -> k.toLongOrNull()?.let { it to c.getInt(k) } }?.filter { it.second > 0 }?.toMap().orEmpty()
        service.payRefusal(id, ids)?.let { return err(409, it) }
        val owed = service.ledger(id)?.owing.orEmpty().filter { it.order.id in ids }.map { it.order.id to it.payable }
        val use = service.spread(owed, pool)
        if (use.values.sumOf { it.values.sum() } != pool.values.sum()) return err(400, "The credit is more than what is due")
        val paid = service.markPaid(id, ids, method, use)
            ?: return err(409, (if (pool.isEmpty()) null else service.checkCredit(id, ids, use)) ?: "Nothing is due on those orders any more. Reload the page.")
        return json(JSONObject().put("paid", paid))
    }

    private fun totalsJson(t: com.saayu.collection.domain.PayTotals) = JSONObject().put("owed", t.owed)
        .put("confirmation", t.confirmation).put("customer", t.customer).put("review", t.review).put("payable", t.payable)

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun conflict(o: JSONObject) = HttpResponse.json(409, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")
    private fun err(status: Int, message: String) = HttpResponse.json(status, JSONObject().put("error", message).toString())
}
