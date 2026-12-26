package com.saayu.collection.web

import com.saayu.collection.data.ComposeData
import com.saayu.collection.data.ComposeService
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.share.Audience
import com.saayu.collection.domain.share.ComposeKind
import com.saayu.collection.domain.share.ComposeText
import com.saayu.collection.domain.share.PriceVariant
import com.saayu.collection.domain.share.ShareCheck
import com.saayu.collection.domain.share.ShareShipment
import com.saayu.collection.domain.share.TickMemory
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The laptop composer's words and privacy checks: the same rules the phone uses, so nothing is rewritten in the page.
 * The page keeps its own ticks and typed edits; nothing here saves or sends anything.
 */
class ComposeApi(private val compose: ComposeService) : ApiHandler {
    override suspend fun handle(request: HttpRequest): HttpResponse? = when {
        request.method == "POST" && request.path == "/api/compose" -> build(body(request))
        request.method == "POST" && request.path == "/api/compose/check" -> check(body(request))
        else -> null
    }

    private fun body(request: HttpRequest) = JSONObject(String(request.body, Charsets.UTF_8).ifBlank { "{}" })

    private class Asked(val kind: ComposeKind, val audience: Audience, val data: ComposeData)

    private suspend fun asked(b: JSONObject): Asked {
        val kind = ComposeKind.of(b.optString("kind")) ?: throw ApiError(400, "Bad request")
        val audience = kind.audiences.firstOrNull { it.key == b.optString("audience") } ?: kind.audiences.first()
        val ids = b.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getLong(it) } }.orEmpty().take(20)
        var data = if (b.has("order")) {
            compose.order(b.getLong("order"), b.optLong("payment", 0)) ?: throw ApiError(404, "Order not found")
        } else {
            compose.sarees(ids, colorsOf(b.optJSONArray("colors"))).also { if (it.input.sarees.isEmpty()) throw ApiError(404, "Saree not found") }
        }
        if (kind == ComposeKind.SHIPPED) data = data.copy(input = data.input.copy(shipment = shipment(b)))
        return Asked(kind, audience, data)
    }

    /** The ticked colors, when the page picked some; null means all. */
    private fun colorsOf(a: JSONArray?): Set<String>? = a?.let { (0 until it.length()).map { i -> it.getString(i) }.toSet() }

    private suspend fun shipment(b: JSONObject): ShareShipment {
        val o = compose.shipped(b.getLong("order")) ?: throw ApiError(404, "Order not found")
        val expected = o.expectedAt?.let { com.saayu.collection.domain.DisplayDate.day(it) }.orEmpty()
        return ShareShipment(o.courier, o.trackingNumber, expected)
    }

    private fun findings(text: String, a: Asked) = JSONArray().also { out ->
        ShareCheck.check(listOf(text), a.audience, a.data.sensitive)
            .forEach { out.put(JSONObject().put("line", it.line).put("why", it.why).put("block", it.block)) }
    }

    private suspend fun build(b: JSONObject): HttpResponse {
        val a = asked(b)
        val variant = PriceVariant.of(b.optString("variant"))
        val ticks = ComposeText.ticks(a.kind, a.audience, a.data.input, variant)
        val saved = b.optJSONObject("ticks")?.let { t -> t.keys().asSequence().associateWith { t.getBoolean(it) } }.orEmpty()
        val on = TickMemory.on(ticks, saved)
        val text = ComposeText.text(a.kind, a.audience, a.data.input, on, variant)
        val name = if (a.audience == Audience.WHOLESALER) a.data.wholesalerName else a.data.customerName
        val number = if (a.audience == Audience.WHOLESALER) a.data.wholesalerNumber else a.data.customerMobile
        val to = when {
            a.audience == Audience.STATUS -> "My status"
            name.isBlank() -> "You paste it in the chat"
            else -> "To " + listOf(name, number).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
        }
        val rows = JSONArray()
        ticks.forEach { rows.put(JSONObject().put("key", it.key).put("label", it.label).put("on", it.key in on).put("disabled", it.disabled ?: JSONObject.NULL)) }
        val wa = if (a.audience == Audience.STATUS || number.isBlank()) "" else OrderRules.whatsappNumber(number)
        return HttpResponse.json(200, JSONObject().put("to", to).put("wa", wa).put("ticks", rows).put("text", text).put("findings", findings(text, a)).toString())
    }

    private suspend fun check(b: JSONObject): HttpResponse {
        val text = b.optString("text")
        if (text.length > 20_000) throw ApiError(400, "This text is too long")
        return HttpResponse.json(200, JSONObject().put("findings", findings(text, asked(b))).toString())
    }

    companion object {
        /** One saree's caption for the Status download, or a line saying why it was left out. */
        suspend fun caption(compose: ComposeService, sareeId: Long, saved: Map<String, Boolean>, colors: Set<String>? = null): String {
            val data = compose.sarees(listOf(sareeId), colors)
            val saree = data.input.sarees.firstOrNull() ?: return ""
            val ticks = ComposeText.ticks(ComposeKind.STATUS_MANY, Audience.STATUS, data.input)
            val text = ComposeText.text(ComposeKind.STATUS_MANY, Audience.STATUS, data.input, TickMemory.on(ticks, saved))
            val blocked = ShareCheck.check(listOf(text), Audience.STATUS, data.sensitive).firstOrNull { it.block } ?: return text
            return "Caption for ${saree.name} ${saree.code}".trim() + " left out: ${blocked.why} Fix its details, then download again."
        }
    }
}
