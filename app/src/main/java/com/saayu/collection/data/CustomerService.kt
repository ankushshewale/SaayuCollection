package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.ContactParsing
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.OrderState

/** The fields of a customer's address, as typed on the phone or the laptop. */
data class AddressDraft(
    val label: String = "", val receiverName: String = "", val receiverMobile: String = "", val address: String = "",
    val city: String = "", val pincode: String = "", val taluka: String = "", val district: String = "", val state: String = "",
    val isDefault: Boolean = false,
)

/** A new customer (id 0, with an optional first address) or an edit of name, mobile and notes. */
data class CustomerDraft(val id: Long = 0, val name: String, val mobile: String = "", val notes: String = "", val firstAddress: AddressDraft? = null)

sealed interface CustomerResult {
    data class Saved(val id: Long) : CustomerResult
    data class Invalid(val message: String) : CustomerResult
}

data class CustomerRowData(val customer: Customer, val orderCount: Int, val lastOrderAt: Long?, val owes: Boolean, val addressCount: Int, val advance: Int = 0) {
    val isRepeat: Boolean get() = orderCount >= 2
}

data class CustomerOrderRow(val order: SareeOrder, val sareeName: String, val cover: String?, val received: Int, val state: OrderState, val advance: Int = 0,
    /** [cover] is the main photo standing in for an ordered color that has none. */
    val mainOnly: Boolean = false)

data class CustomerFull(val customer: Customer, val addresses: List<CustomerAddress>, val orders: List<CustomerOrderRow>) {
    val activeOrders: List<CustomerOrderRow> get() = orders.filter { it.order.status != OrderStatus.CANCELLED }
    val spent: Int get() = activeOrders.sumOf { it.order.sellingPrice }
}

/** Customer rules shared by the phone and the laptop view. */
class CustomerService(private val db: AppDatabase) {
    private val customers = db.customerDao()
    private val addresses = db.addressDao()
    private val orders = db.orderDao()
    private val payments = db.paymentDao()

    suspend fun list(): List<CustomerRowData> {
        val all = db.customerDao().getAll()
        val orderList = orders.getAll()
        val pays = payments.getAll()
        val holds = db.holdDao().getAll()
        val received = orderList.associate { it.id to OrderRules.received(it, pays, holds) }
        val addressCounts = addresses.getAll().filter { !it.hidden }.groupingBy { it.customerId }.eachCount()
        val now = System.currentTimeMillis()
        val byCustomer = orderList.filter { it.status != OrderStatus.CANCELLED }.groupBy { it.customerId }
        return all.map { cu ->
            val mine = byCustomer[cu.id].orEmpty()
            val owes = mine.any { OrderRules.due(it, received[it.id] ?: 0) > 0 }
            CustomerRowData(cu, mine.size, mine.maxOfOrNull { it.orderedAt }, owes, addressCounts[cu.id] ?: 0,
                orderList.filter { it.customerId == cu.id }.sumOf { o -> com.saayu.collection.domain.Money.held(o, pays.filter { it.orderId == o.id }, PaymentDirection.IN, holds) })
        }
    }

    suspend fun full(id: Long): CustomerFull? {
        val cu = customers.get(id) ?: return null
        val now = System.currentTimeMillis()
        val pays = payments.getAll()
        val holds = db.holdDao().getAll()
        val sareeMap = db.sareeDao().getAll(0).associateBy { it.id }
        val covers = db.sareePhotoDao().getAll().groupBy { it.sareeId }.mapValues { e -> e.value.minWith(compareBy({ it.sortOrder }, { it.id })).filePath }
        val lines = db.orderItemDao().getAll()
        val colors = db.sareeColorDao().getAll()
        val rows = orders.getAll().filter { it.customerId == id }.sortedWith(compareByDescending<SareeOrder> { it.orderedAt }.thenByDescending { it.id }).map { o ->
            val r = OrderRules.received(o, pays, holds)
            val pic = com.saayu.collection.domain.ItemPic.forOrder(o, lines, colors, covers[o.sareeId])
            CustomerOrderRow(o, sareeMap[o.sareeId]?.name ?: "Saree removed", pic.path, r, OrderRules.state(o, r, now),
                com.saayu.collection.domain.Money.held(o, pays.filter { it.orderId == o.id }, PaymentDirection.IN, holds), pic.mainOnly)
        }
        return CustomerFull(cu, addresses.listFor(id), rows)
    }

    /** The same number may belong to one customer only. A number a customer already has is never questioned, so old data can still be edited. */
    private suspend fun clean(d: CustomerDraft): Pair<CustomerDraft?, String?> {
        val name = d.name.trim()
        if (name.isEmpty()) return null to "Enter the customer's name"
        val mobile = ContactParsing.normalizeMobile(d.mobile)
        val unchanged = d.id != 0L && customers.get(d.id)?.mobile == mobile
        if (mobile.isNotEmpty() && !unchanged) customers.findByMobile(mobile, d.id)?.let { return null to "${it.name} already has the number $mobile" }
        return d.copy(name = name, mobile = mobile, notes = d.notes.trim()) to null
    }

    suspend fun save(draft: CustomerDraft): CustomerResult {
        val (d, error) = clean(draft)
        if (d == null) return CustomerResult.Invalid(error!!)
        if (d.id != 0L) {
            val cu = customers.get(d.id) ?: return CustomerResult.Invalid("This customer was deleted")
            customers.update(cu.copy(name = d.name, mobile = d.mobile, notes = d.notes))
            return CustomerResult.Saved(d.id)
        }
        val a = d.firstAddress?.let { cleanAddress(it) }
        return db.withTransaction {
            val id = customers.insert(Customer(name = d.name, mobile = d.mobile, notes = d.notes))
            if (a != null && addressText(a).isNotBlank()) {
                addresses.insert(a.toEntity(id, a.label.ifBlank { "Home" }, a.receiverName.ifBlank { d.name }, a.receiverMobile.ifBlank { d.mobile }, true))
            }
            CustomerResult.Saved(id)
        }
    }

    private fun cleanAddress(a: AddressDraft) = a.copy(
        label = a.label.trim(), receiverName = a.receiverName.trim(), receiverMobile = a.receiverMobile.trim(), address = a.address.trim(),
        city = a.city.trim(), pincode = a.pincode.trim(), taluka = a.taluka.trim(), district = a.district.trim(), state = a.state.trim(),
    )

    private fun addressText(a: AddressDraft) = OrderRules.address(a.address, a.city, a.pincode, a.taluka, a.district, a.state)

    private fun AddressDraft.toEntity(customerId: Long, label: String, receiver: String, mobile: String, default: Boolean, id: Long = 0, hidden: Boolean = false) =
        CustomerAddress(id = id, customerId = customerId, label = label, receiverName = receiver, receiverMobile = mobile, address = address, city = city,
            pincode = pincode, taluka = taluka, district = district, state = state, isDefault = default, hidden = hidden)

    /** addressId 0 adds a new address. The first address of a customer becomes the default. */
    suspend fun saveAddress(customerId: Long, addressId: Long, draft: AddressDraft): CustomerResult {
        val a = cleanAddress(draft)
        if (a.label.isEmpty()) return CustomerResult.Invalid("Type a name for this address, like Home or Office")
        if (addressText(a).isBlank()) return CustomerResult.Invalid("Enter the address")
        if (customers.get(customerId) == null) return CustomerResult.Invalid("This customer was deleted")
        return db.withTransaction {
            val existing = if (addressId != 0L) addresses.get(addressId)?.takeIf { it.customerId == customerId } else null
            if (addressId != 0L && existing == null) return@withTransaction CustomerResult.Invalid("This address was removed")
            val first = addresses.listFor(customerId).isEmpty()
            val default = a.isDefault || first
            if (default) addresses.clearDefault(customerId)
            if (existing == null) {
                CustomerResult.Saved(addresses.insert(a.toEntity(customerId, a.label, a.receiverName, a.receiverMobile, default)))
            } else {
                addresses.update(a.toEntity(customerId, a.label, a.receiverName, a.receiverMobile, default || existing.isDefault, existing.id, existing.hidden))
                CustomerResult.Saved(existing.id)
            }
        }
    }

    /** Hides the address from the lists. Old orders keep their own copy. If it was the default, another one becomes the default. */
    suspend fun hideAddress(id: Long): Boolean {
        val a = addresses.get(id) ?: return false
        db.withTransaction {
            addresses.update(a.copy(hidden = true, isDefault = false))
            if (a.isDefault) addresses.listFor(a.customerId).firstOrNull()?.let { addresses.update(it.copy(isDefault = true)) }
        }
        return true
    }

    suspend fun makeDefault(id: Long): Boolean {
        val a = addresses.get(id) ?: return false
        if (a.hidden) return false
        db.withTransaction {
            addresses.clearDefault(a.customerId)
            addresses.update(a.copy(isDefault = true))
        }
        return true
    }

    suspend fun hasPayments(customerId: Long): Boolean {
        val ids = db.orderDao().getAll().filter { it.customerId == customerId }.map { it.id }.toSet()
        return db.paymentDao().getAll().any { it.orderId in ids }
    }

    /** Why a customer with payments is not deleted: money still held is named first. */
    suspend fun keptReason(customerId: Long): String {
        val (held, on) = advance(customerId)
        return keptMessage(customers.get(customerId)?.name.orEmpty(), held, on)
    }

    /** Money held for them from cancelled orders, and the orders it is on. */
    suspend fun advance(customerId: Long): Pair<Int, List<Long>> {
        val held = MoneyService(db).advanceSources(customerId)
        return held.sumOf { it.available } to held.map { it.orderId }
    }

    /**
     * Deletes the customer and their cancelled orders. Customers with any other order, or with any payment ever
     * recorded, are kept. Returns false when refused.
     */
    suspend fun delete(id: Long): Boolean = db.withTransaction {
        if (orders.getAll().any { it.customerId == id && it.status != OrderStatus.CANCELLED }) return@withTransaction false
        val theirs = orders.getAll().filter { it.customerId == id }.map { it.id }.toSet()
        if (payments.getAll().any { it.orderId in theirs }) return@withTransaction false
        orders.deleteCancelledFor(id)
        customers.delete(id)
        true
    }
}

fun keptMessage(name: String, advance: Int, orders: List<Long>): String =
    if (advance <= 0) "This customer has payment history, so their records are kept."
    else "$name has ${com.saayu.collection.domain.Pricing.rupees(advance)} advance on ${if (orders.size == 1) "order" else "orders"} " +
        orders.joinToString(", ") { "#$it" } + ". Use it or refund it first."
