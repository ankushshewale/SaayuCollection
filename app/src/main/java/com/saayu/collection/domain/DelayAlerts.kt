package com.saayu.collection.domain

import com.saayu.collection.data.Payment
import com.saayu.collection.data.SareeOrder

/** Works out which delayed orders Saayu has not been alerted about yet. */
object DelayAlerts {
    class Result(val toAlert: List<SareeOrder>, val keepAlerted: Set<Long>)

    /**
     * [alerted] holds the ids already notified. An order is alerted once, when it first turns
     * Delayed. [Result.keepAlerted] is every order that is delayed now, so ids of orders that are no longer delayed drop out.
     */
    fun check(orders: List<SareeOrder>, payments: List<Payment>, now: Long, alerted: Set<Long>): Result {
        val delayed = orders.filter { OrderRules.state(it, OrderRules.received(it, payments, emptyList()), now) == OrderState.DELAYED }
        val delayedIds = delayed.map { it.id }.toSet()
        return Result(
            toAlert = delayed.filter { it.id !in alerted }.sortedBy { it.expectedAt },
            keepAlerted = delayedIds,
        )
    }
}
