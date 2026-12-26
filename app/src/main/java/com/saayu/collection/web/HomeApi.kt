package com.saayu.collection.web

import com.saayu.collection.data.HomeService
import com.saayu.collection.domain.HomePeriod
import org.json.JSONObject

/** `GET /api/home?wholesaler=<id, 0 for all>&period=MONTH|TODAY`: the numbers on the Home page. */
class HomeApi(private val service: HomeService) : ApiHandler {
    override suspend fun handle(request: HttpRequest): HttpResponse? {
        if (request.method != "GET" || request.path != "/api/home") return null
        val wholesaler = request.query["wholesaler"]?.toLongOrNull() ?: 0L
        val period = runCatching { HomePeriod.valueOf(request.query["period"] ?: "MONTH") }.getOrElse { return HttpResponse.json(400, """{"error":"Unknown period"}""") }
        val n = service.numbers(wholesaler, period)
        val o = JSONObject().put("delayed", n.delayed).put("toSend", n.toSend).put("awaitingShipment", n.awaitingShipment)
            .put("deliveredProfit", n.deliveredProfit).put("ordersPlaced", n.ordersPlaced).put("received", n.received)
            .put("paidOut", n.paidOut).put("owed", n.owed)
            .put("unrealisedProfit", n.unrealisedProfit).put("undeliveredOrders", n.undeliveredOrders).put("allCaughtUp", n.allCaughtUp).put("cartCount", service.cartCount())
            .put("refundedToCustomers", n.refundedToCustomers).put("refundedByWholesalers", n.refundedByWholesalers)
            .put("unpaidProfit", n.unpaidProfit).put("unpaidOrders", n.unpaidOrders).put("toReceive", n.toReceive).put("toReceiveOrders", n.toReceiveOrders)
        return HttpResponse.json(200, o.toString())
    }
}
