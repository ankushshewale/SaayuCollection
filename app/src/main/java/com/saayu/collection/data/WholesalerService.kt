package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.Ledger

data class WholesalerDraft(
    val id: Long = 0, val name: String, val whatsapp: String = "", val deliveryDays: Int = 6, val margin: Int = 200, val freeShipping: Boolean = true,
)

data class WholesalerOverview(
    val wholesaler: Wholesaler, val sareeCount: Int, val owed: Int,
    /** What they hold of yours, never taken off [owed]. */
    val credit: Int = 0,
    /** Old cancelled orders with money you paid that are not reviewed. */
    val toReview: Int = 0,
    val totals: com.saayu.collection.domain.PayTotals = com.saayu.collection.domain.PayTotals(),
    /** Orders that cannot be paid until someone looks at them. */
    val needsReview: Int = 0,
) {
    /** Worth listing even when the supplier is archived. */
    val hasMoney: Boolean get() = owed > 0 || credit > 0 || toReview > 0
}

/** One source of credit with what is needed to show it. */
data class CreditRow(val source: com.saayu.collection.domain.CreditSource, val customerName: String, val lines: List<OrderPic>)

/** A wholesaler's account: what they hold for you and, separately, what you owe. Read only. */
data class WholesalerAccount(
    val wholesaler: Wholesaler, val owed: Int, val owingCount: Int,
    val outstanding: List<CreditRow>, val settled: List<CreditRow>,
    val history: List<com.saayu.collection.domain.CreditEvent>, val toReview: List<Long>,
    val totals: com.saayu.collection.domain.PayTotals = com.saayu.collection.domain.PayTotals(),
) {
    val credit: Int get() = outstanding.sumOf { it.source.remaining }
}

data class OwedOrder(val order: SareeOrder, val customerName: String, val sareeName: String, val owed: Int, val state: com.saayu.collection.domain.PayState) {
    val payable: Int get() = state.payable
}
data class PaidRow(val payment: Payment, val sareeName: String, val customerName: String)

data class WholesalerLedger(
    val wholesaler: Wholesaler, val sareeCount: Int, val owing: List<OwedOrder>, val history: List<PaidRow>, val paidThisMonth: Int,
    /** Money this wholesaler holds from cancelled orders. */
    val credit: Int = 0,
) {
    val totalOwed: Int get() = owing.sumOf { it.owed }
    val totals: com.saayu.collection.domain.PayTotals get() = com.saayu.collection.domain.PayTotals.of(owing.map { it.state })
}

sealed interface WholesalerResult {
    data class Saved(val id: Long) : WholesalerResult
    data class Invalid(val message: String) : WholesalerResult
    /** An archived wholesaler already has this name: reactivate it, or use another name. */
    data class NameArchived(val id: Long, val name: String, val sareeCount: Int) : WholesalerResult
    /** An active wholesaler has the name of the one being reactivated. */
    data class NameTaken(val name: String) : WholesalerResult
}

/** What refers to a supplier. Any of it means the supplier can only be archived. */
data class SupplierLinks(
    val sarees: Int, val hiddenSarees: Int, val drafts: Int, val addedDrafts: Int, val orders: Int, val cancelled: Int, val delivered: Int,
    val payments: Int, val credit: Int, val owed: Int,
) {
    val none get() = sarees == 0 && drafts == 0 && orders == 0 && payments == 0 && credit == 0 && owed == 0

    /** The dialog's lines, in the same words on phone and laptop. */
    fun lines(): List<Pair<String, String>> = buildList {
        fun line(label: String, notes: List<String>, value: String) = add((label + notes.takeIf { it.isNotEmpty() }?.joinToString(", ", " (", ")").orEmpty()) to value)
        if (sarees > 0) line("Sarees", listOfNotNull("$hiddenSarees hidden or sold out".takeIf { hiddenSarees > 0 }), "$sarees")
        if (drafts > 0) line("Inbox drafts", listOfNotNull("$addedDrafts already added".takeIf { addedDrafts > 0 }), "$drafts")
        if (orders > 0) line("Orders", listOfNotNull("$cancelled cancelled".takeIf { cancelled > 0 }, "$delivered delivered".takeIf { delivered > 0 }), "$orders")
        if (payments > 0) line("Payments and refunds", emptyList(), "$payments")
        if (credit > 0 || orders > 0) line("Credit held for you", emptyList(), com.saayu.collection.domain.Pricing.rupees(credit))
        if (owed > 0 || orders > 0) line("You owe", emptyList(), com.saayu.collection.domain.Pricing.rupees(owed))
    }
}

sealed interface DeleteCheck {
    data class Eligible(val name: String, val hasOldWords: Boolean) : DeleteCheck
    data class Linked(val name: String, val archived: Boolean, val links: SupplierLinks) : DeleteCheck
    data class OnlySupplier(val name: String) : DeleteCheck
    data class BeforeLock(val name: String, val archived: Boolean) : DeleteCheck
    data object Gone : DeleteCheck
}

/** Wholesaler details and what is owed to each, shared by the phone and the laptop view. */
class WholesalerService(private val db: AppDatabase) {
    private val wholesalers = db.wholesalerDao()
    private val payments = db.paymentDao()

    private fun paidOutByOrder(all: List<Payment>) = all.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }

    private fun payState(o: SareeOrder, paidOut: Int, all: List<Payment>, holds: List<AdvanceHold>, legacy: Map<Long, Int>) =
        com.saayu.collection.domain.SupplierPay.of(
            o, paidOut, com.saayu.collection.domain.OrderRules.received(o, all.filter { it.orderId == o.id }, holds.filter { it.orderId == o.id }), legacy,
        )

    /** The wholesalers in use. */
    suspend fun overview(): List<WholesalerOverview> = manageList().filter { !it.wholesaler.isArchived }

    /** The wholesalers in use, then the archived ones. */
    suspend fun manageList(): List<WholesalerOverview> {
        val sarees = db.sareeDao().getAll(0)
        val all = payments.getAll()
        val paid = paidOutByOrder(all)
        val orders = db.orderDao().getAll()
        val bySaree = sarees.associate { it.id to it.wholesalerId }
        val legacy = com.saayu.collection.domain.SupplierPay.legacy(db.appTextDao().get(com.saayu.collection.domain.SupplierPay.LEGACY_KEY)?.value)
        val holds = db.holdDao().getAll()
        return wholesalers.getAll().map { w ->
            val ids = sarees.filter { it.wholesalerId == w.id }.map { it.id }.toSet()
            val account = com.saayu.collection.domain.CreditAccounts.of(orders, all, bySaree, w.id)
            val states = orders.filter { it.sareeId in ids }.map { payState(it, paid[it.id] ?: 0, all, holds, legacy) }.filter { it.due > 0 }
            val totals = com.saayu.collection.domain.PayTotals.of(states)
            WholesalerOverview(w, ids.size, totals.owed, account.total, account.toReview.size, totals, states.count { it.block == com.saayu.collection.domain.PayBlock.NEEDS_REVIEW })
        }
    }

    suspend fun account(id: Long): WholesalerAccount? = db.withTransaction {
        val l = ledger(id) ?: return@withTransaction null
        val a = com.saayu.collection.domain.CreditAccounts.of(
            db.orderDao().getAll(), payments.getAll(), db.sareeDao().getAll(0).associate { it.id to it.wholesalerId }, id,
        )
        suspend fun row(s: com.saayu.collection.domain.CreditSource) =
            CreditRow(s, db.customerDao().get(s.order.customerId)?.name.orEmpty(), db.orderPics(s.order.id))
        WholesalerAccount(l.wholesaler, l.totalOwed, l.owing.size, a.outstanding.map { row(it) }, a.settled.map { row(it) }, a.history, a.toReview.map { it.id }, l.totals)
    }

    suspend fun ledger(id: Long): WholesalerLedger? {
        val w = wholesalers.get(id) ?: return null
        val sarees = db.sareeDao().getAll(id).associateBy { it.id }
        val customers = db.customerDao().getAll().associateBy { it.id }
        val allPayments = payments.getAll()
        val paid = paidOutByOrder(allPayments)
        val mine = db.orderDao().getAll().filter { it.sareeId in sarees }
        val legacy = com.saayu.collection.domain.SupplierPay.legacy(db.appTextDao().get(com.saayu.collection.domain.SupplierPay.LEGACY_KEY)?.value)
        val holds = db.holdDao().getAll()
        val owing = mine.mapNotNull { o ->
            val owed = Ledger.owed(o, paid[o.id] ?: 0)
            if (owed > 0) {
                OwedOrder(o, customers[o.customerId]?.name.orEmpty(), sarees.getValue(o.sareeId).name, owed, payState(o, paid[o.id] ?: 0, allPayments, holds, legacy))
            } else null
        }.sortedBy { it.order.sentToWholesalerAt }
        val byId = mine.associateBy { it.id }
        // Money moving between orders is listed only when a credit was spent; splits and undos are not payments.
        val cancelled = mine.filter { it.status == OrderStatus.CANCELLED }.map { it.id }.toSet()
        fun shown(p: Payment) = p.kind != PaymentKind.TRANSFER || (p.amount > 0 && p.orderId !in cancelled && p.linkedOrderId in cancelled)
        val history = allPayments.filter { it.direction == PaymentDirection.OUT && it.orderId in byId && shown(it) }.sortedByDescending { it.paidAt }.map { p ->
            val o = byId.getValue(p.orderId)
            PaidRow(p, sarees[o.sareeId]?.name.orEmpty(), customers[o.customerId]?.name.orEmpty())
        }
        val start = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val cash = history.map { it.payment }.filter { it.paidAt >= start }
        val credit = mine.sumOf { com.saayu.collection.domain.Money.held(it, allPayments.filter { p -> p.orderId == it.id }, PaymentDirection.OUT, emptyList()) }
        return WholesalerLedger(w, sarees.size, owing, history, com.saayu.collection.domain.Money.cash(cash, PaymentDirection.OUT), credit)
    }

    /** Whether a supplier can be removed for good, and if not, why. */
    suspend fun deleteCheck(id: Long): DeleteCheck = db.withTransaction { checkDelete(id) }

    /**
     * Removes a supplier nothing refers to. Everything is checked again in the same transaction; nothing is cascaded,
     * moved or rewritten. Returns [DeleteCheck.Eligible] when it was deleted, otherwise why it was not.
     */
    suspend fun deletePermanently(id: Long): DeleteCheck = db.withTransaction {
        val check = checkDelete(id)
        if (check is DeleteCheck.Eligible) {
            wholesalers.deleteOldTemplates(id)
            check(wholesalers.deleteUnused(id) == 1) { "Supplier $id is linked after all" }
        }
        check
    }

    private suspend fun checkDelete(id: Long): DeleteCheck {
        val w = wholesalers.get(id) ?: return DeleteCheck.Gone
        val sarees = db.sareeDao().getAll(id)
        val ids = sarees.map { it.id }.toSet()
        val drafts = db.inboxDao().drafts().filter { it.wholesalerId == id }
        val items = db.orderItemDao().getAll().filter { it.sareeId in ids }.map { it.orderId }.toSet()
        val orders = db.orderDao().getAll().filter { it.sareeId in ids || it.id in items }
        val orderIds = orders.map { it.id }.toSet()
        val row = manageList().first { it.wholesaler.id == id }
        val links = SupplierLinks(
            sarees.size, if (w.isArchived) sarees.size else sarees.count { it.status == SareeStatus.SOLD_OUT },
            drafts.size, drafts.count { it.state == InboxState.ADDED },
            orders.size, orders.count { it.status == OrderStatus.CANCELLED }, orders.count { it.status == OrderStatus.DELIVERED },
            payments.getAll().count { it.orderId in orderIds }, row.credit, row.owed,
        )
        if (!links.none) return DeleteCheck.Linked(w.name, w.isArchived, links)
        if (wholesalers.getAll().size <= 1) return DeleteCheck.OnlySupplier(w.name)
        val cutoff = SupplierLock.check(db)
        if (id <= cutoff && db.orderDao().getAll().isNotEmpty()) return DeleteCheck.BeforeLock(w.name, w.isArchived)
        return DeleteCheck.Eligible(w.name, w.termsText.isNotBlank() || wholesalers.countOldTemplates(id) > 0)
    }

    suspend fun save(d: WholesalerDraft): WholesalerResult = db.withTransaction { saveLocked(d) }

    private suspend fun saveLocked(d: WholesalerDraft): WholesalerResult {
        // A form left open for a supplier that has since been deleted must not bring it back.
        if (d.id != 0L && wholesalers.get(d.id) == null) return WholesalerResult.Invalid("This supplier was already deleted")
        val name = d.name.trim()
        if (name.isEmpty()) return WholesalerResult.Invalid("Enter the supplier name")
        if (d.deliveryDays !in 1..90) return WholesalerResult.Invalid("Delivery days must be between 1 and 90")
        if (d.margin < 0) return WholesalerResult.Invalid("The margin cannot be negative")
        val whatsapp = d.whatsapp.trim()
        // Only a new or changed name is checked, so two that already share one can still be edited.
        if (d.id == 0L || nameKey(wholesalers.get(d.id)?.name.orEmpty()) != nameKey(name)) {
            val same = sameName(name, d.id)
            val active = same.firstOrNull { !it.isArchived }
            if (active != null) return WholesalerResult.Invalid("A supplier called ${active.name} already exists")
            same.firstOrNull()?.let { return WholesalerResult.NameArchived(it.id, it.name, db.sareeDao().getAll(it.id).size) }
        }
        // Before the first new supplier is written, so it does not count as one from before the lock.
        SupplierLock.check(db)
        if (d.id == 0L) {
            return WholesalerResult.Saved(wholesalers.insert(Wholesaler(name = name, whatsappNumber = whatsapp, deliveryDays = d.deliveryDays, defaultMargin = d.margin, freeShipping = d.freeShipping)))
        }
        val existing = wholesalers.get(d.id)?.takeIf { !it.isArchived } ?: return WholesalerResult.Invalid("This supplier was archived")
        wholesalers.update(existing.copy(name = name, whatsappNumber = whatsapp, deliveryDays = d.deliveryDays, defaultMargin = d.margin, freeShipping = d.freeShipping))
        return WholesalerResult.Saved(d.id)
    }

    /**
     * Brings an archived wholesaler back. Only the archive flag changes (and the name, if an active one has taken
     * it, to [newName]); two wholesalers are never merged.
     */
    suspend fun reactivate(id: Long, newName: String? = null): WholesalerResult = db.withTransaction {
        val w = wholesalers.get(id)?.takeIf { it.isArchived }
            ?: return@withTransaction WholesalerResult.Invalid("This supplier is not archived")
        val name = newName?.trim() ?: w.name
        if (name.isEmpty()) return@withTransaction WholesalerResult.Invalid("Enter the supplier name")
        sameName(name, id).firstOrNull { !it.isArchived }?.let { return@withTransaction WholesalerResult.NameTaken(it.name) }
        wholesalers.update(w.copy(name = name, isArchived = false))
        WholesalerResult.Saved(id)
    }

    private fun nameKey(name: String) = name.trim().split(Regex("\\s+")).joinToString(" ").lowercase()

    private suspend fun sameName(name: String, exceptId: Long) = wholesalers.getAll().filter { it.id != exceptId && nameKey(it.name) == nameKey(name) }

    suspend fun archive(id: Long): Boolean {
        val w = wholesalers.get(id) ?: return false
        wholesalers.update(w.copy(isArchived = true))
        return true
    }

    suspend fun creditSources(wholesalerId: Long): List<MoneySource> = money.creditSources(wholesalerId)

    /** Spreads one chosen amount of credit per source over the orders, in the order they are listed. */
    fun spread(owed: List<Pair<Long, Int>>, pool: Map<Long, Int>): Map<Long, Map<Long, Int>> {
        val left = pool.toMutableMap()
        return owed.associate { (orderId, amount) ->
            var due = amount
            val from = mutableMapOf<Long, Int>()
            left.keys.toList().forEach { source ->
                val n = minOf(due, left.getValue(source))
                if (n > 0) {
                    from[source] = n
                    left[source] = left.getValue(source) - n
                    due -= n
                }
            }
            orderId to from.toMap()
        }.filterValues { it.isNotEmpty() }
    }

    /**
     * Pays each chosen order what is still owed on it: any credit chosen for it, and cash for the rest.
     * [credit] is order id to (source order id to rupees). Returns the rupees of cash paid, or null if nothing
     * was due or a credit amount cannot be used.
     */
    suspend fun markPaid(wholesalerId: Long, orderIds: Collection<Long>, method: PayMethod, credit: Map<Long, Map<Long, Int>> = emptyMap()): Int? = db.withTransaction {
        val l = ledger(wholesalerId) ?: return@withTransaction null
        val rows = l.owing.filter { it.order.id in orderIds }
        // All or nothing: one order that may no longer be paid refuses the whole save.
        if (rows.size != orderIds.toSet().size || rows.isEmpty() || rows.any { it.payable <= 0 }) return@withTransaction null
        if (creditError(l, rows, credit) != null) return@withTransaction null
        val now = System.currentTimeMillis()
        rows.sumOf { row ->
            val use = credit[row.order.id].orEmpty()
            use.forEach { (source, amount) -> money.transfer(source, row.order.id, PaymentDirection.OUT, amount, now) }
            val cash = row.payable - use.values.sum()
            if (cash > 0) payments.insert(Payment(orderId = row.order.id, direction = PaymentDirection.OUT, amount = cash, method = method, paidAt = now))
            cash
        }
    }

    private val money = MoneyService(db)

    private suspend fun creditError(l: WholesalerLedger, rows: List<OwedOrder>, credit: Map<Long, Map<Long, Int>>): String? {
        if (credit.keys.any { id -> rows.none { it.order.id == id } }) return "That order is no longer owed"
        if (rows.any { credit[it.order.id].orEmpty().values.sum() > it.payable }) return "The credit is more than what is due"
        val perSource = credit.values.flatMap { it.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        return money.checkCredit(l.wholesaler.id, perSource)
    }

    /** Why these orders cannot all be paid now, or null. */
    suspend fun payRefusal(wholesalerId: Long, orderIds: Collection<Long>): String? {
        val rows = ledger(wholesalerId)?.owing.orEmpty()
        return orderIds.firstNotNullOfOrNull { id ->
            val row = rows.firstOrNull { it.order.id == id }
            if (row == null) "Order #$id is no longer owed. Reload the page."
            else if (row.payable <= 0) "Order #$id: ${row.state.block?.reason ?: "not payable"}. Nothing was saved." else null
        }
    }

    /** Why [credit] cannot be used on these orders, or null. */
    suspend fun checkCredit(wholesalerId: Long, orderIds: Collection<Long>, credit: Map<Long, Map<Long, Int>>): String? {
        val l = ledger(wholesalerId) ?: return "Supplier not found"
        return creditError(l, l.owing.filter { it.order.id in orderIds }, credit)
    }
}
