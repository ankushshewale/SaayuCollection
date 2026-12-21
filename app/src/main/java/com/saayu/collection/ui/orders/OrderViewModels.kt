package com.saayu.collection.ui.orders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Customer
import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.delivery
import com.saayu.collection.domain.shippedTo
import com.saayu.collection.domain.OrderState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.saayu.collection.data.AppText
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.ui.sarees.CardSpec
import com.saayu.collection.ui.sarees.CardStyle
import com.saayu.collection.ui.sarees.buildLabelCards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class OrderFilter(val label: String, val states: Set<OrderState>?) {
    ALL("All", null),
    TO_SEND("To send", setOf(OrderState.TO_SEND)),
    WITH_WHOLESALER("With wholesaler", setOf(OrderState.SENT, OrderState.CONFIRMED, OrderState.READY_TO_SHIP)),
    READY_TO_SHIP("Ready to ship", setOf(OrderState.READY_TO_SHIP)),
    SHIPPED("Shipped", setOf(OrderState.SHIPPED)),
    DELAYED("Delayed", setOf(OrderState.DELAYED)),
    ISSUES("Issues", setOf(OrderState.ISSUE)),
}

data class OrderRow(
    val order: SareeOrder,
    val customer: Customer?,
    val saree: Saree?,
    val cover: String?,
    val received: Int,
    val state: OrderState,
    /** Sarees in the order beyond the first one. */
    val extraItems: Int = 0,
)

class OrdersViewModel(private val c: AppContainer) : ViewModel() {
    private val _filter = MutableStateFlow(OrderFilter.ALL)
    val filter: StateFlow<OrderFilter> = _filter.asStateFlow()
    fun setFilter(f: OrderFilter) {
        _filter.value = f
    }

    private val rows: StateFlow<List<OrderRow>> = combine(
        c.orders.observeAll(),
        c.customers.observeAll(),
        c.sarees.observe(0),
        c.sareePhotos.observeAll(),
        combine(c.payments.observeAll(), c.orderItems.observeAll()) { p, i -> p to i },
    ) { orders, customers, sarees, photos, paymentsAndItems ->
        val (payments, items) = paymentsAndItems
        val now = System.currentTimeMillis()
        val covers = photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath }
        val received = payments.filter { it.direction == PaymentDirection.IN }.groupBy { it.orderId }
            .mapValues { e -> e.value.sumOf { it.amount } }
        val paidOut = payments.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }
            .mapValues { e -> e.value.sumOf { it.amount } }
        val itemCounts = items.groupBy { it.orderId }.mapValues { it.value.size }
        orders.map { o ->
            val r = received[o.id] ?: 0
            OrderRow(
                o, customers.firstOrNull { it.id == o.customerId }, sarees.firstOrNull { it.id == o.sareeId }, covers[o.sareeId], r,
                OrderRules.state(o, r, now, paidOut[o.id] ?: 0), ((itemCounts[o.id] ?: 1) - 1).coerceAtLeast(0),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Rows for the chosen wholesaler (all wholesalers when none is chosen). */
    private val visible: StateFlow<List<OrderRow>> = combine(rows, c.settings.currentWholesalerId) { list, wid ->
        if (wid == 0L) list else list.filter { it.saree?.wholesalerId == wid }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val counts: StateFlow<Map<OrderFilter, Int>> = visible.combine(_filter) { list, _ ->
        OrderFilter.entries.associateWith { f -> if (f.states == null) list.size else list.count { it.state in f.states } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val orders: StateFlow<List<OrderRow>> = combine(visible, _filter) { list, f ->
        if (f.states == null) list else list.filter { it.state in f.states }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

/**
 * One label card per saree of the order: its photo in the chosen color, name, code, color, quantity and where
 * it is delivered. The wholesaler's cards also carry the customer's mobile number so the parcel can be sent to her.
 */
suspend fun buildOrderCards(c: AppContainer, context: android.content.Context, d: OrderDetail, style: CardStyle, fields: com.saayu.collection.domain.CardFields): List<java.io.File> {
    val delivery = d.order.delivery(d.customer)
    val specs = d.items.mapNotNull { r ->
        val saree = r.saree ?: return@mapNotNull null
        val colors = c.sareeColors.get(saree.id)
        val color = colors.firstOrNull { it.colorName == r.item.colorName }
        val path = color?.photoPath?.takeIf { it.isNotBlank() } ?: r.cover ?: return@mapNotNull null
        val file = c.photos.file(path).takeIf { it.exists() } ?: return@mapNotNull null
        CardSpec(file, saree.name, saree.code, r.item.colorName, color?.colorHex.orEmpty(), r.item.quantity, if (style == CardStyle.WHOLESALER) r.item.unitWholesalePrice else r.item.unitPrice, delivery.name, delivery.mobile, delivery.street, delivery.taluka, delivery.district, delivery.state, delivery.pincode)
    }
    return withContext(Dispatchers.IO) { buildLabelCards(context, specs, style, fields) }
}

data class OrderItemRow(val item: OrderItem, val saree: Saree?, val cover: String?)

data class OrderDetail(
    val order: SareeOrder,
    val customer: Customer?,
    val saree: Saree?,
    val wholesaler: Wholesaler?,
    val cover: String?,
    val payments: List<Payment>,
    val received: Int,
    val state: OrderState,
    val items: List<OrderItemRow> = emptyList(),
) {
    /** What has been paid to the wholesaler for this order. */
    val paidToWholesaler: Int get() = OrderRules.paidToWholesaler(order, payments)

    /** "Silk saree", or "2 sarees (Silk, Cotton)" for messages to the customer. */
    val itemsPhrase: String get() = OrderRules.itemsPhrase(items.mapNotNull { it.saree?.name }.ifEmpty { listOfNotNull(saree?.name) })

    /** Names with quantity for short labels, such as "Silk x2, Cotton". */
    val itemsShort: String get() = items.mapNotNull { r -> r.saree?.name?.let { if (r.item.quantity > 1) "$it x${r.item.quantity}" else it } }
        .ifEmpty { listOfNotNull(saree?.name) }.joinToString(", ")
}

@OptIn(ExperimentalCoroutinesApi::class)
class OrderDetailViewModel(private val c: AppContainer, private val orderId: Long) : ViewModel() {
    val detail: StateFlow<OrderDetail?> = c.orders.observe(orderId).flatMapLatest { order ->
        if (order == null) kotlinx.coroutines.flow.flowOf(null) else combine(
            c.customers.observe(order.customerId),
            c.sarees.observeOne(order.sareeId),
            c.sareePhotos.observe(order.sareeId),
            c.payments.observeForOrder(orderId),
            c.orderItems.observeForOrder(orderId),
        ) { customer, saree, photos, payments, items ->
            val received = OrderRules.received(order, payments)
            OrderDetail(
                order, customer, saree,
                saree?.let { c.wholesalers.get(it.wholesalerId) },
                photos.firstOrNull()?.filePath, payments, received,
                OrderRules.state(order, received, System.currentTimeMillis(), OrderRules.paidToWholesaler(order, payments)),
                items.map { i ->
                    val colorPhoto = c.sareeColors.get(i.sareeId).firstOrNull { it.colorName == i.colorName && it.photoPath.isNotBlank() }?.photoPath
                    OrderItemRow(i, c.sarees.get(i.sareeId), colorPhoto ?: c.sareePhotos.get(i.sareeId).firstOrNull()?.filePath)
                },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun update(f: (SareeOrder) -> SareeOrder) {
        viewModelScope.launch { c.orders.get(orderId)?.let { c.orders.update(f(it)) } }
    }

    /** The message of each saree in the order, followed by the terms once, for the customer who has decided to order. */
    suspend fun messageWithTerms(d: OrderDetail, fields: com.saayu.collection.domain.CardFields = com.saayu.collection.domain.CardFields()): String {
        val template = CustomerMessage.normalize(c.appTexts.get(AppText.TEMPLATE)?.value)
        val parts = d.items.mapNotNull { r ->
            val s = r.saree ?: return@mapNotNull null
            val colors = c.sareeColors.get(s.id).map { it.colorName }.distinct()
            CustomerMessage.render(template, s.name, s.code, r.item.unitPrice, colors, "", CustomerMessage.detailsOf(s.notes))
        }
        if (parts.isEmpty()) return ""
        // The ticked, non-empty delivery details go after the saree message and before the terms.
        val deliver = OrderRules.deliveryLines(d.order.delivery(d.customer), fields)
        val body = parts.joinToString("\n\n") + if (deliver.isEmpty()) "" else "\n\n*Deliver to*\n" + deliver.joinToString("\n")
        return CustomerMessage.withTerms(body, c.appTexts.get(AppText.TERMS)?.value.orEmpty())
    }

    /** A reminder to the wholesaler to ship this order, with the same details as the first message. */
    fun wholesalerReminder(d: OrderDetail, fields: com.saayu.collection.domain.CardFields): String {
        val lines = d.items.map { OrderRules.Line(it.saree?.name.orEmpty(), it.saree?.code.orEmpty(), it.item.colorName, it.item.quantity, it.item.unitWholesalePrice) }
        return OrderRules.wholesalerReminder(lines, d.order.delivery(d.customer), fields, c.settings.ownerMobile.value, d.order.sentToWholesalerAt?.let { formatDay(it) })
    }

    /** Label cards for the customer: photo, name, code, color and the delivery address. */
    suspend fun cards(context: android.content.Context, d: OrderDetail, fields: com.saayu.collection.domain.CardFields, style: CardStyle = CardStyle.CUSTOMER) =
        buildOrderCards(c, context, d, style, fields)

    /** The customer's addresses to choose from when the delivery address of this order is changed. */
    val addresses: StateFlow<List<com.saayu.collection.data.CustomerAddress>> = c.orders.observe(orderId).flatMapLatest { o ->
        if (o == null) kotlinx.coroutines.flow.flowOf(emptyList()) else c.addresses.observeFor(o.customerId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun changeAddress(a: com.saayu.collection.data.CustomerAddress) {
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            if (OrderRules.canChangeAddress(order)) c.orders.update(order.shippedTo(a, c.customers.get(order.customerId)))
        }
    }

    /** The wholesaler said it can ship at the current price. */
    fun confirm() = update { if (OrderRules.canConfirm(it)) it.copy(status = OrderStatus.CONFIRMED) else it }

    fun cancel() = update { it.copy(status = OrderStatus.CANCELLED) }

    fun markDelivered() = update { it.copy(status = OrderStatus.DELIVERED, deliveredAt = System.currentTimeMillis()) }

    fun reportIssue(note: String) {
        if (note.isNotBlank()) update { it.copy(issueNote = note.trim()) }
    }

    fun resolveIssue() = update { it.copy(issueNote = "") }
}

class RecordPaymentViewModel(private val c: AppContainer, private val orderId: Long) : ViewModel() {
    val detail: StateFlow<OrderDetail?> = OrderDetailViewModel(c, orderId).detail
    private val _amount = MutableStateFlow("")
    val amount: StateFlow<String> = _amount.asStateFlow()
    private val _method = MutableStateFlow(PayMethod.UPI)
    val method: StateFlow<PayMethod> = _method.asStateFlow()
    private val _ref = MutableStateFlow("")
    val ref: StateFlow<String> = _ref.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun setAmount(v: String) {
        _amount.value = v
        _error.value = null
    }

    fun setMethod(m: PayMethod) {
        _method.value = m
    }

    fun setRef(v: String) {
        _ref.value = v
    }

    fun save(onDone: () -> Unit) {
        val amount = _amount.value.toIntOrNull() ?: 0
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            val remaining = OrderRules.remaining(order.sellingPrice, c.payments.totalReceived(orderId))
            when {
                amount <= 0 -> _error.value = "Enter the amount received"
                amount > remaining -> _error.value = "That is more than the remaining ${com.saayu.collection.domain.Pricing.rupees(remaining)}"
                else -> {
                    c.payments.insert(Payment(orderId = orderId, direction = PaymentDirection.IN, amount = amount, method = _method.value, note = _ref.value.trim()))
                    onDone()
                }
            }
        }
    }
}

class SendWholesalerViewModel(private val c: AppContainer, private val orderId: Long) : ViewModel() {
    val detail: StateFlow<OrderDetail?> = OrderDetailViewModel(c, orderId).detail
    private val _attach = MutableStateFlow(true)
    val attach: StateFlow<Boolean> = _attach.asStateFlow()
    fun setAttach(v: Boolean) {
        _attach.value = v
    }

    /** Saayu's own number, shown in the message; empty until she saves it in Wholesalers & storage. */
    val ownerMobile: StateFlow<String> = c.settings.ownerMobile

    fun message(d: OrderDetail, fields: com.saayu.collection.domain.CardFields): String = OrderRules.wholesalerMessage(
        d.items.map { OrderRules.Line(it.saree?.name.orEmpty(), it.saree?.code.orEmpty(), it.item.colorName, it.item.quantity, it.item.unitWholesalePrice) },
        d.order.delivery(d.customer), fields, ownerMobile.value,
    )

    /** One card per saree in the order (photo, name, code, color, quantity, delivery address), for the wholesaler. */
    suspend fun cards(context: android.content.Context, d: OrderDetail, fields: com.saayu.collection.domain.CardFields): List<java.io.File> =
        buildOrderCards(c, context, d, CardStyle.WHOLESALER, fields)

    /** Marks the order as sent. Refused unless the customer has paid in full. */
    fun markSent(onDone: () -> Unit) {
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            if (!OrderRules.canSendToWholesaler(order, c.payments.totalReceived(orderId))) return@launch
            c.orders.update(order.copy(status = OrderStatus.SENT_TO_WHOLESALER, sentToWholesalerAt = System.currentTimeMillis(), expectedAt = null))
            onDone()
        }
    }
}

class ShippingViewModel(private val c: AppContainer, private val orderId: Long) : ViewModel() {
    val detail: StateFlow<OrderDetail?> = OrderDetailViewModel(c, orderId).detail
    private val _courier = MutableStateFlow("")
    val courier: StateFlow<String> = _courier.asStateFlow()
    private val _tracking = MutableStateFlow("")
    val tracking: StateFlow<String> = _tracking.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun setCourier(v: String) {
        _courier.value = v
        _error.value = null
    }

    fun setTracking(v: String) {
        _tracking.value = v
        _error.value = null
    }

    fun save(onDone: (courier: String, tracking: String) -> Unit) {
        val courier = _courier.value.trim()
        val tracking = _tracking.value.trim()
        OrderRules.shippingError(courier, tracking)?.let {
            _error.value = it
            return
        }
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            if (!OrderRules.canShip(order, c.payments.totalPaidOut(orderId))) return@launch
            val days = c.sarees.get(order.sareeId)?.let { c.wholesalers.get(it.wholesalerId) }?.deliveryDays ?: 6
            val now = System.currentTimeMillis()
            c.orders.update(order.copy(status = OrderStatus.SHIPPED, courier = courier, trackingNumber = tracking, shippedAt = now, expectedAt = OrderRules.expectedAt(now, days)))
            onDone(courier, tracking)
        }
    }
}

/** Edit the prices of an order: the wholesaler's price per saree, and optionally the customer's. */
class EditPricesViewModel(private val c: AppContainer, private val orderId: Long, val confirm: Boolean) : ViewModel() {
    val detail: StateFlow<OrderDetail?> = OrderDetailViewModel(c, orderId).detail

    data class Line(val itemId: Long, val name: String, val color: String, val quantity: Int, val wholesale: String, val customer: String)

    private val _lines = MutableStateFlow<List<Line>>(emptyList())
    val lines: StateFlow<List<Line>> = _lines.asStateFlow()
    private val _changeCustomer = MutableStateFlow(false)

    /** When on, the customer's price can be changed too. Off by default: the customer keeps her price. */
    val changeCustomer: StateFlow<Boolean> = _changeCustomer.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        viewModelScope.launch {
            _lines.value = c.orderItems.getForOrder(orderId).map { i ->
                Line(i.id, c.sarees.get(i.sareeId)?.name.orEmpty(), i.colorName, i.quantity, i.unitWholesalePrice.toString(), i.unitPrice.toString())
            }
        }
    }

    fun setChangeCustomer(v: Boolean) {
        _changeCustomer.value = v
    }

    fun setWholesale(itemId: Long, v: String) = edit(itemId) { it.copy(wholesale = v.filter { ch -> ch.isDigit() }) }

    fun setCustomer(itemId: Long, v: String) = edit(itemId) { it.copy(customer = v.filter { ch -> ch.isDigit() }) }

    private fun edit(itemId: Long, f: (Line) -> Line) {
        _lines.value = _lines.value.map { if (it.itemId == itemId) f(it) else it }
        _error.value = null
    }

    /** Saves the prices. With [confirm] the order also becomes Confirmed by the wholesaler. */
    fun save(onDone: () -> Unit) {
        val lines = _lines.value
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            val paidOut = c.payments.totalPaidOut(orderId)
            if (!OrderRules.canEditPrices(order)) {
                _error.value = "This order can no longer be edited"
                return@launch
            }
            val editWholesale = OrderRules.canEditWholesalerPrice(order, paidOut)
            val editCustomer = _changeCustomer.value
            if (lines.any { (editWholesale && (it.wholesale.toIntOrNull() ?: 0) <= 0) || (editCustomer && (it.customer.toIntOrNull() ?: 0) <= 0) }) {
                _error.value = "Enter a price for every saree"
                return@launch
            }
            val stored = c.orderItems.getForOrder(orderId)
            val updated = stored.map { i ->
                val line = lines.firstOrNull { it.itemId == i.id } ?: return@map i
                i.copy(
                    unitWholesalePrice = if (editWholesale) line.wholesale.toInt() else i.unitWholesalePrice,
                    unitPrice = if (editCustomer) line.customer.toInt() else i.unitPrice,
                )
            }
            updated.forEach { c.orderItems.update(it) }
            val changed = order.copy(
                sellingPrice = updated.sumOf { it.unitPrice * it.quantity },
                wholesalePrice = updated.sumOf { it.unitWholesalePrice * it.quantity },
                status = if (confirm && OrderRules.canConfirm(order)) OrderStatus.CONFIRMED else order.status,
            )
            c.orders.update(changed)
            onDone()
        }
    }
}

/** Pays the wholesaler the confirmed amount of one order. The amount is always the exact amount due. */
class PayWholesalerOrderViewModel(private val c: AppContainer, private val orderId: Long) : ViewModel() {
    val detail: StateFlow<OrderDetail?> = OrderDetailViewModel(c, orderId).detail
    private val _method = MutableStateFlow(PayMethod.UPI)
    val method: StateFlow<PayMethod> = _method.asStateFlow()
    private val _ref = MutableStateFlow("")
    val ref: StateFlow<String> = _ref.asStateFlow()

    fun setMethod(m: PayMethod) {
        _method.value = m
    }

    fun setRef(v: String) {
        _ref.value = v
    }

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            val due = OrderRules.wholesalerDue(order, c.payments.totalPaidOut(orderId))
            if (!OrderRules.canPayWholesaler(order, c.payments.totalPaidOut(orderId)) || due <= 0) return@launch
            c.payments.insert(Payment(orderId = orderId, direction = PaymentDirection.OUT, amount = due, method = _method.value, note = _ref.value.trim()))
            onDone()
        }
    }
}
