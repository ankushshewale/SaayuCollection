package com.saayu.collection.web

import com.saayu.collection.domain.PastedCustomer
import com.saayu.collection.domain.PasteField
import com.saayu.collection.data.AddressDraft
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.data.CustomerDraft
import com.saayu.collection.data.CustomerFull
import com.saayu.collection.data.CustomerResult
import com.saayu.collection.data.CustomerService
import com.saayu.collection.domain.CustomerPaste
import org.json.JSONArray
import org.json.JSONObject

private val FIELDS = listOf(
    "name" to PasteField.NAME, "mobile" to PasteField.MOBILE, "address" to PasteField.ADDRESS, "city" to PasteField.CITY,
    "taluka" to PasteField.TALUKA, "district" to PasteField.DISTRICT, "state" to PasteField.STATE, "pincode" to PasteField.PINCODE,
)

/** The customer pages' API: list, detail, save, delete, delivery addresses and the "paste customer details" reader. */
class CustomersApi(private val service: CustomerService) : ApiHandler {

    override suspend fun handle(request: HttpRequest): HttpResponse? {
        val path = request.path
        val m = request.method
        return when {
            m == "GET" && path == "/api/customers" -> list()
            m == "POST" && path == "/api/customers" -> save(0, request)
            m == "POST" && path == "/api/customer-parse" -> parse(request)
            path.startsWith("/api/customers/") -> one(request)
            else -> null
        }
    }

    private suspend fun list(): HttpResponse {
        val arr = JSONArray()
        service.list().forEach {
            arr.put(JSONObject().put("id", it.customer.id).put("name", it.customer.name).put("mobile", it.customer.mobile)
                .put("orderCount", it.orderCount).put("lastOrderAt", it.lastOrderAt ?: JSONObject.NULL)
                .put("owes", it.owes).put("advance", it.advance).put("repeat", it.isRepeat).put("addressCount", it.addressCount))
        }
        return json(JSONObject().put("customers", arr))
    }

    private suspend fun one(request: HttpRequest): HttpResponse? {
        val parts = request.path.removePrefix("/api/customers/").split('/')
        val id = parts[0].toLongOrNull() ?: return null
        val m = request.method
        return when {
            parts.size == 1 && m == "GET" -> detail(id)
            parts.size == 1 && m == "PUT" -> save(id, request)
            parts.size == 1 && m == "DELETE" -> when {
                service.full(id) == null -> err(404, "Customer not found")
                service.delete(id) -> ok()
                else -> err(409, if (service.hasPayments(id)) service.keptReason(id)
                    else "This customer has orders, so they cannot be deleted. Cancel the orders first.")
            }
            parts.size == 2 && parts[1] == "addresses" && m == "POST" -> saveAddress(id, 0, request)
            parts.size == 3 && parts[1] == "addresses" -> {
                val aid = parts[2].toLongOrNull() ?: return null
                when (m) {
                    "PUT" -> saveAddress(id, aid, request)
                    "DELETE" -> if (ownsAddress(id, aid) && service.hideAddress(aid)) ok() else err(404, "Address not found")
                    else -> null
                }
            }
            parts.size == 4 && parts[1] == "addresses" && parts[3] == "default" && m == "POST" -> {
                val aid = parts[2].toLongOrNull() ?: return null
                if (ownsAddress(id, aid) && service.makeDefault(aid)) ok() else err(404, "Address not found")
            }
            else -> null
        }
    }

    private suspend fun ownsAddress(customerId: Long, addressId: Long) = service.full(customerId)?.addresses?.any { it.id == addressId } == true

    private suspend fun detail(id: Long): HttpResponse {
        val f = service.full(id) ?: return err(404, "Customer not found")
        val (advance, orders) = service.advance(id)
        return json(fullJson(f).put("advance", advance).put("advanceOrders", JSONArray(orders)).put("hasPayments", service.hasPayments(id)))
    }

    private fun addressJson(a: CustomerAddress) = JSONObject()
        .put("id", a.id).put("label", a.label).put("receiverName", a.receiverName).put("receiverMobile", a.receiverMobile)
        .put("address", a.address).put("city", a.city).put("taluka", a.taluka).put("district", a.district).put("state", a.state)
        .put("pincode", a.pincode).put("isDefault", a.isDefault).put("text", a.text)

    private fun fullJson(f: CustomerFull): JSONObject {
        val addresses = JSONArray()
        f.addresses.forEach { addresses.put(addressJson(it)) }
        val orders = JSONArray()
        f.orders.forEach {
            orders.put(JSONObject().put("id", it.order.id).put("sareeName", it.sareeName).put("cover", it.cover ?: JSONObject.NULL).put("mainOnly", it.mainOnly)
                .put("colorName", it.order.colorName).put("price", it.order.sellingPrice).put("received", it.received)
                .put("state", it.state.label).put("cancelled", it.order.status == com.saayu.collection.data.OrderStatus.CANCELLED)
                .put("orderedAt", it.order.orderedAt).put("advance", it.advance))
        }
        val c = f.customer
        return JSONObject().put("id", c.id).put("name", c.name).put("mobile", c.mobile).put("notes", c.notes)
            .put("orderCount", f.activeOrders.size).put("spent", f.spent)
            .put("addresses", addresses).put("orders", orders)
    }

    private suspend fun save(id: Long, request: HttpRequest): HttpResponse {
        val b = body(request)
        val first = if (id == 0L) b.optJSONObject("address")?.let(::addressDraft) else null
        return when (val r = service.save(CustomerDraft(id, b.optString("name", ""), b.optString("mobile", ""), b.optString("notes", ""), first))) {
            is CustomerResult.Saved -> json(JSONObject().put("id", r.id))
            is CustomerResult.Invalid -> err(400, r.message)
        }
    }

    private fun addressDraft(a: JSONObject) = AddressDraft(
        label = a.optString("label", ""), receiverName = a.optString("receiverName", ""), receiverMobile = a.optString("receiverMobile", ""),
        address = a.optString("address", ""), city = a.optString("city", ""), pincode = a.optString("pincode", ""),
        taluka = a.optString("taluka", ""), district = a.optString("district", ""), state = a.optString("state", ""),
        isDefault = a.optBoolean("isDefault", false),
    )

    private suspend fun saveAddress(customerId: Long, addressId: Long, request: HttpRequest): HttpResponse {
        if (service.full(customerId) == null) return err(404, "Customer not found")
        return when (val r = service.saveAddress(customerId, addressId, addressDraft(body(request)))) {
            is CustomerResult.Saved -> json(JSONObject().put("id", r.id))
            is CustomerResult.Invalid -> err(400, r.message)
        }
    }

    /**
     * Reads a message the customer sent. [current] is what the form holds: only its empty fields are filled, and
     * anything else comes back as a suggestion.
     */
    private fun parse(request: HttpRequest): HttpResponse {
        val b = body(request)
        val held = b.optJSONObject("current") ?: JSONObject()
        val current = FIELDS.fold(PastedCustomer()) { c, (key, field) -> c.with(field, held.optString(key, "")) }
        val read = CustomerPaste.parse(b.optString("text", ""))
        val review = CustomerPaste.review(current, read)
        val out = JSONObject().put("found", read.found)
        FIELDS.forEach { (key, field) -> out.put(key, review.values.get(field)) }
        out.put("notes", JSONArray(review.notes))
        out.put("chips", JSONArray().also { arr ->
            review.chips.forEach { arr.put(JSONObject().put("field", if (it.field == PasteField.ADD_TO_ADDRESS) "add" else key(it.field)).put("value", it.value).put("label", it.label)) }
        })
        return json(out)
    }

    private fun key(field: PasteField) = FIELDS.first { it.second == field }.first

    private fun body(request: HttpRequest): JSONObject = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })
    private fun json(o: JSONObject) = HttpResponse.json(200, o.toString())
    private fun ok() = HttpResponse.json(200, """{"ok":true}""")
    private fun err(status: Int, message: String) = HttpResponse.json(status, JSONObject().put("error", message).toString())
}
