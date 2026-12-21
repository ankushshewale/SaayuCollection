package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.Ledger

data class WholesalerDraft(
    val id: Long = 0, val name: String, val whatsapp: String = "", val deliveryDays: Int = 6, val margin: Int = 200, val freeShipping: Boolean = true,
)

data class WholesalerOverview(val wholesaler: Wholesaler, val sareeCount: Int, val owed: Int)

data class OwedOrder(val order: SareeOrder, val customerName: String, val sareeName: String, val owed: Int)
data class PaidRow(val payment: Payment, val sareeName: String, val customerName: String)

data class WholesalerLedger(val wholesaler: Wholesaler, val sareeCount: Int, val owing: List<OwedOrder>, val history: List<PaidRow>, val paidThisMonth: Int) {
    val totalOwed: Int get() = owing.sumOf { it.owed }
}

sealed interface WholesalerResult {
    data class Saved(val id: Long) : WholesalerResult
    data class Invalid(val message: String) : WholesalerResult
}

/** Wholesaler details and what is owed to each, shared by the phone and the laptop view. */
class WholesalerService(private val db: AppDatabase) {
    private val wholesalers = db.wholesalerDao()
    private val payments = db.paymentDao()

    private fun paidOutByOrder(all: List<Payment>) = all.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }

    suspend fun overview(): List<WholesalerOverview> {
        val sarees = db.sareeDao().getAll(0)
        val paid = paidOutByOrder(payments.getAll())
        val orders = db.orderDao().getAll()
        return wholesalers.getActive().map { w ->
            val ids = sarees.filter { it.wholesalerId == w.id }.map { it.id }.toSet()
            WholesalerOverview(w, ids.size, orders.filter { it.sareeId in ids }.sumOf { Ledger.owed(it, paid[it.id] ?: 0) })
        }
    }

    suspend fun ledger(id: Long): WholesalerLedger? {
        val w = wholesalers.get(id) ?: return null
        val sarees = db.sareeDao().getAll(id).associateBy { it.id }
        val customers = db.customerDao().getAll().associateBy { it.id }
        val allPayments = payments.getAll()
        val paid = paidOutByOrder(allPayments)
        val mine = db.orderDao().getAll().filter { it.sareeId in sarees }
        val owing = mine.mapNotNull { o ->
            val owed = Ledger.owed(o, paid[o.id] ?: 0)
            if (owed > 0) OwedOrder(o, customers[o.customerId]?.name.orEmpty(), sarees.getValue(o.sareeId).name, owed) else null
        }.sortedBy { it.order.sentToWholesalerAt }
        val byId = mine.associateBy { it.id }
        val history = allPayments.filter { it.direction == PaymentDirection.OUT && it.orderId in byId }.sortedByDescending { it.paidAt }.map { p ->
            val o = byId.getValue(p.orderId)
            PaidRow(p, sarees[o.sareeId]?.name.orEmpty(), customers[o.customerId]?.name.orEmpty())
        }
        val start = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        return WholesalerLedger(w, sarees.size, owing, history, history.filter { it.payment.paidAt >= start }.sumOf { it.payment.amount })
    }

    suspend fun save(d: WholesalerDraft): WholesalerResult {
        val name = d.name.trim()
        if (name.isEmpty()) return WholesalerResult.Invalid("Enter the wholesaler name")
        if (d.deliveryDays !in 1..90) return WholesalerResult.Invalid("Delivery days must be between 1 and 90")
        if (d.margin < 0) return WholesalerResult.Invalid("The margin cannot be negative")
        val whatsapp = d.whatsapp.trim()
        if (d.id == 0L) {
            return WholesalerResult.Saved(wholesalers.insert(Wholesaler(name = name, whatsappNumber = whatsapp, deliveryDays = d.deliveryDays, defaultMargin = d.margin, freeShipping = d.freeShipping)))
        }
        val existing = wholesalers.get(d.id)?.takeIf { !it.isArchived } ?: return WholesalerResult.Invalid("This wholesaler was removed")
        wholesalers.update(existing.copy(name = name, whatsappNumber = whatsapp, deliveryDays = d.deliveryDays, defaultMargin = d.margin, freeShipping = d.freeShipping))
        return WholesalerResult.Saved(d.id)
    }

    suspend fun archive(id: Long): Boolean {
        val w = wholesalers.get(id) ?: return false
        wholesalers.update(w.copy(isArchived = true))
        return true
    }

    /** Records one payment for each chosen order, for what is still owed on it. Returns the rupees paid, or null if nothing was due. */
    suspend fun markPaid(wholesalerId: Long, orderIds: Collection<Long>, method: PayMethod): Int? = db.withTransaction {
        val l = ledger(wholesalerId) ?: return@withTransaction null
        val rows = l.owing.filter { it.order.id in orderIds }
        if (rows.isEmpty()) return@withTransaction null
        val now = System.currentTimeMillis()
        rows.forEach { payments.insert(Payment(orderId = it.order.id, direction = PaymentDirection.OUT, amount = it.owed, method = method, paidAt = now)) }
        rows.sumOf { it.owed }
    }
}
