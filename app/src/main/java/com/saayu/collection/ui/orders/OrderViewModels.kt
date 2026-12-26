package com.saayu.collection.ui.orders

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.flow.mapLatest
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
    WITH_WHOLESALER("With supplier", setOf(OrderState.SENT, OrderState.CONFIRMED, OrderState.READY_TO_SHIP)),
    READY_TO_SHIP("Ready to ship", setOf(OrderState.READY_TO_SHIP)),
    SHIPPED("Shipped", setOf(OrderState.SHIPPED)),
    DELAYED("Delayed", setOf(OrderState.DELAYED)),
    ISSUES("Issues", setOf(OrderState.ISSUE)),
    /** Cancelled orders that still hold a customer advance or wholesaler credit. */
    MONEY_PENDING("Money pending", null),
    ARCHIVED("Archived", null),
    ;

    /**
     * Archived orders are listed only under Archived, except that money still held is never hidden: an archived
     * order with an advance or credit ([pending]) is also under Money pending, as in Home's Money to settle.
     */
    fun shows(order: SareeOrder, state: OrderState, pending: Boolean = false): Boolean = when {
        this == ARCHIVED -> order.archivedAt != null
        this == MONEY_PENDING -> pending
        order.archivedAt != null -> false
        else -> states == null || state in states
    }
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
    /** Still held on a cancelled order: the customer's advance and the wholesaler's credit. */
    val advance: Int = 0,
    val credit: Int = 0,
    /** [cover] is the main photo standing in for an ordered color that has none. */
    val mainOnly: Boolean = false,
) {
    val due: Int get() = OrderRules.due(order, received)
    /** Money still to receive, or held for someone. */
    val moneyPending: Boolean get() = advance > 0 || credit > 0 || due > 0
}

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
        combine(combine(c.payments.observeAll(), c.holds.observeAll()) { p, h -> p to h }, c.orderItems.observeAll()) { p, i -> p to i },
    ) { orders, customers, sarees, photos, paymentsAndItems ->
        val (money, items) = paymentsAndItems
        val (payments, holds) = money
        val now = System.currentTimeMillis()
        val covers = photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath }
        val received = payments.filter { it.direction == PaymentDirection.IN }.groupBy { it.orderId }
            .mapValues { e -> e.value.sumOf { it.amount } }
        val paidOut = payments.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }
            .mapValues { e -> e.value.sumOf { it.amount } }
        val lines = items.groupBy { it.orderId }
        orders.map { o ->
            val r = (received[o.id] ?: 0) - if (o.status == OrderStatus.CANCELLED) 0 else com.saayu.collection.domain.Money.heldAside(o.id, holds)
            val pic = com.saayu.collection.domain.ItemPic.forOrder(o, items, covers[o.sareeId])
            OrderRow(
                o, customers.firstOrNull { it.id == o.customerId }, sarees.firstOrNull { it.id == o.sareeId }, pic.path, r,
                OrderRules.state(o, r, now, paidOut[o.id] ?: 0), ((lines[o.id]?.size ?: 1) - 1).coerceAtLeast(0),
                com.saayu.collection.domain.Money.held(o, payments.filter { it.orderId == o.id }, PaymentDirection.IN, holds),
                com.saayu.collection.domain.Money.held(o, payments.filter { it.orderId == o.id }, PaymentDirection.OUT, holds),
                pic.mainOnly,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Rows for the chosen wholesaler (all wholesalers when none is chosen). */
    private val visible: StateFlow<List<OrderRow>> = combine(rows, c.settings.currentWholesalerId) { list, wid ->
        if (wid == 0L) list else list.filter { it.saree?.wholesalerId == wid }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val counts: StateFlow<Map<OrderFilter, Int>> = visible.combine(_filter) { list, _ ->
        OrderFilter.entries.associateWith { f -> list.count { f.shows(it.order, it.state, it.moneyPending) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val orders: StateFlow<List<OrderRow>> = combine(visible, _filter) { list, f ->
        list.filter { f.shows(it.order, it.state, it.moneyPending) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

/**
 * One label card per saree of the order: its photo in the chosen color, name, code, color, quantity and where
 * it is delivered. The wholesaler's cards also carry the customer's mobile number so the parcel can be sent to her.
 */
suspend fun buildOrderCards(
    c: AppContainer, context: android.content.Context, d: OrderDetail, style: CardStyle, fields: com.saayu.collection.domain.CardFields,
    grouped: Boolean = false,
    /** A preview is drawn into its own folder, so it never removes files that are being shared. */
    folder: String = "label_cards",
    logo: com.saayu.collection.domain.LogoChoice = com.saayu.collection.domain.LogoChoice(),
): List<java.io.File> {
    val delivery = d.order.delivery(d.customer)
    // Grouping is for the wholesaler and only when there is more than one line; every line is listed, in message order.
    if (grouped && style == CardStyle.WHOLESALER && d.items.size >= 2) {
        val photos = orderLinePhotos(c, d)
        val lines = d.items.mapIndexed { i, r ->
            val color = lineColor(c, r)
            com.saayu.collection.ui.sarees.GroupLine(
                photos[i], r.saree?.name.orEmpty(), r.saree?.code.orEmpty(),
                r.item.colorName, color?.colorHex.orEmpty(), r.item.quantity, r.item.unitWholesalePrice,
            )
        }
        val deliver = com.saayu.collection.ui.sarees.deliveryText(fields, delivery.name, delivery.mobile, delivery.street, delivery.taluka, delivery.district, delivery.state, delivery.pincode)
        return withContext(Dispatchers.IO) { com.saayu.collection.ui.sarees.buildGroupCards(context, lines, deliver, fields, folder, logo) }
    }
    val photos = orderLinePhotos(c, d)
    val specs = d.items.mapIndexedNotNull { i, r ->
        val saree = r.saree ?: return@mapIndexedNotNull null
        val color = lineColor(c, r)
        CardSpec(photos[i], saree.name, saree.code, r.item.colorName, color?.colorHex.orEmpty(), r.item.quantity, if (style == CardStyle.WHOLESALER) r.item.unitWholesalePrice else r.item.unitPrice, delivery.name, delivery.mobile, delivery.street, delivery.taluka, delivery.district, delivery.state, delivery.pincode)
    }
    return withContext(Dispatchers.IO) { buildLabelCards(context, specs, style, fields, folder, logo) }
}

/**
 * The photo of each order line: the one kept for it, or the saree's main photo when no color was ordered. Null
 * when the ordered color's photo is not available; another color's picture is never used instead.
 */
suspend fun orderLinePhotos(c: AppContainer, d: OrderDetail): List<java.io.File?> = d.items.map { r ->
    val path = r.item.photoPath.ifBlank { r.cover.takeIf { r.item.colorName.isBlank() }.orEmpty() }
    path.takeIf { it.isNotBlank() }?.let { c.photos.file(it) }?.takeIf { it.exists() }
}

/** The color now on the line's own photo, for the color dot. */
private suspend fun lineColor(c: AppContainer, r: OrderItemRow) =
    r.item.photoPath.takeIf { it.isNotBlank() }?.let { path ->
        val here = c.sareeColors.get(r.item.sareeId).filter { it.photoPath == path }
        here.firstOrNull { it.colorName == r.item.colorName } ?: here.firstOrNull()
    }

data class OrderItemRow(val item: OrderItem, val saree: Saree?, val cover: String?, val mainOnly: Boolean = false)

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
    /** Paid on this order but kept for a later one; not part of [received]. */
    val held: Int = 0,
    /** What the supplier is owed and how much of it may be paid now. */
    val supplier: com.saayu.collection.domain.PayState = com.saayu.collection.domain.PayState(0, 0),
) {
    /** What has been paid to the wholesaler for this order. */
    val paidToWholesaler: Int get() = OrderRules.paidToWholesaler(order, payments)

    /** "Silk saree", or "2 sarees (Silk, Cotton)" for messages to the customer. */
    val itemsPhrase: String get() = OrderRules.itemsPhrase(items.mapNotNull { it.saree?.name }.ifEmpty { listOfNotNull(saree?.name) })

    /** Name and quantity of each line, for the shipment message. */
    val messageItems: List<Pair<String, Int>> get() = items.map { it.saree?.name.orEmpty() to it.item.quantity }
        .ifEmpty { listOfNotNull(saree?.name).map { it to 1 } }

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
            combine(c.payments.observeForOrder(orderId), c.holds.observeAll()) { p, h -> p to h },
            c.orderItems.observeForOrder(orderId),
        ) { customer, saree, photos, (payments, holds), items ->
            val received = OrderRules.received(order, payments, holds)
            OrderDetail(
                order, customer, saree,
                saree?.let { c.wholesalers.get(it.wholesalerId) },
                photos.firstOrNull()?.filePath, payments, received,
                OrderRules.state(order, received, System.currentTimeMillis(), OrderRules.paidToWholesaler(order, payments)),
                items.map { i ->
                    val pic = com.saayu.collection.domain.ItemPic.of(i.colorName, i.photoPath, c.sareePhotos.get(i.sareeId).firstOrNull()?.filePath)
                    OrderItemRow(i, c.sarees.get(i.sareeId), pic.path, pic.mainOnly)
                },
                held = if (order.status == OrderStatus.CANCELLED) 0 else com.saayu.collection.domain.Money.heldAside(order.id, holds),
                supplier = c.orderService.supplierState(order, OrderRules.paidToWholesaler(order, payments)),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val service = c.orderService

    /** Balances, linked orders and history: what cancellations left on this order. */
    val money: StateFlow<com.saayu.collection.data.OrderMoney> = combine(c.orders.observeAll(), c.payments.observeAll(), c.holds.observeAll()) { orders, payments, holds ->
        com.saayu.collection.data.OrderMoney.of(orderId, orders, payments, holds)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.saayu.collection.data.OrderMoney())

    var moneyError by mutableStateOf<String?>(null)

    private fun money(action: suspend () -> com.saayu.collection.data.OrderResult, onDone: (List<Long>) -> Unit) {
        viewModelScope.launch {
            when (val r = action()) {
                is com.saayu.collection.data.OrderResult.Invalid -> moneyError = r.message
                is com.saayu.collection.data.OrderResult.Ok -> { moneyError = null; onDone(r.ids) }
            }
        }
    }

    suspend fun splitPlan(units: Map<Long, Int>) = service.money.plan(orderId, units)

    fun cancelUnits(
        units: Map<Long, Int>, reason: String, plan: com.saayu.collection.data.SplitPlan, customerMoney: Int?, wholesalerMoney: Int?, onDone: () -> Unit,
    ) = money({ service.money.cancelUnits(com.saayu.collection.data.CancelUnits(orderId, units, reason, plan.snapshot, customerMoney, wholesalerMoney)) }) { onDone() }

    fun undo(onDone: () -> Unit) = money({ service.money.undo(orderId) }) { onDone() }

    fun keep(amount: Int, expected: Int, onDone: () -> Unit) = money({ service.money.keep(orderId, amount, expected) }) { onDone() }

    /** [fromHeld] is money already kept as advance; otherwise, on a live order, it is what was paid over the total. */
    fun refundCustomer(amount: Int, expected: Int, method: PayMethod, at: Long, reference: String, fromHeld: Boolean, onDone: () -> Unit) =
        money({
            val o = c.orders.get(orderId)
            if (fromHeld || o?.status == com.saayu.collection.data.OrderStatus.CANCELLED) service.money.refundAdvance(orderId, amount, expected, method, reference, at)
            else service.money.refundOverpaid(orderId, amount, expected, method, reference, at)
        }) { onDone() }

    fun refundWholesaler(amount: Int, expected: Int, method: PayMethod, at: Long, reference: String, onDone: () -> Unit) =
        money({ service.money.refundCredit(orderId, amount, expected, method, reference, at) }) { onDone() }

    /** The customer's addresses to choose from when the delivery address of this order is changed. */
    val addresses: StateFlow<List<com.saayu.collection.data.CustomerAddress>> = c.orders.observe(orderId).flatMapLatest { o ->
        if (o == null) kotlinx.coroutines.flow.flowOf(emptyList()) else c.addresses.observeFor(o.customerId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun changeAddress(a: com.saayu.collection.data.CustomerAddress) {
        viewModelScope.launch { service.changeAddress(orderId, a.id) }
    }

    /** The wholesaler said it can ship at the current price. */
    fun confirm() { viewModelScope.launch { service.confirm(orderId) } }

    fun cancel(reason: String) { viewModelScope.launch { service.cancel(orderId, reason) } }

    fun setLinePhoto(itemId: Long, path: String) { viewModelScope.launch { service.setItemPhoto(orderId, itemId, path) } }

    fun markDelivered() { viewModelScope.launch { service.markDelivered(orderId) } }

    fun setArchived(archived: Boolean) { viewModelScope.launch { service.setArchived(orderId, archived) } }

    fun reportIssue(note: String) { viewModelScope.launch { service.reportIssue(orderId, note) } }

    fun resolveIssue() { viewModelScope.launch { service.resolveIssue(orderId) } }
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

    /** Advance the customer has, offered but not used until chosen. */
    val sources: StateFlow<List<com.saayu.collection.data.MoneySource>> = combine(c.orders.observeAll(), c.payments.observeAll()) { orders, _ ->
        orders.firstOrNull { it.id == orderId }?.let { c.orderService.money.advanceSources(it.customerId) }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _advance = MutableStateFlow(emptyMap<Long, Int>())
    val advance: StateFlow<Map<Long, Int>> = _advance.asStateFlow()
    fun setAdvance(v: Map<Long, Int>) {
        _advance.value = v
        _amount.value = ""
        _error.value = null
    }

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

    /** [shown] is the balance on screen when Save was tapped. */
    fun save(shown: Int?, onDone: () -> Unit) {
        val amount = _amount.value.toIntOrNull() ?: 0
        viewModelScope.launch {
            when (val r = c.orderService.recordPayment(orderId, amount, _method.value, _ref.value, _advance.value, shown)) {
                is com.saayu.collection.data.OrderResult.Invalid -> _error.value = r.message
                else -> onDone()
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

    private val _grouped = MutableStateFlow(c.settings.groupWholesalerCards)
    val grouped: StateFlow<Boolean> = _grouped.asStateFlow()
    fun setGrouped(v: Boolean) {
        c.settings.groupWholesalerCards = v
        _grouped.value = v
    }

    /** Marks the order as sent. Refused unless the customer has paid in full. */
    fun markSent(onDone: () -> Unit) {
        viewModelScope.launch { if (c.orderService.markSent(orderId) is com.saayu.collection.data.OrderResult.Ok) onDone() }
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

    /** An optional photo of the parcel, kept with the order when it is saved. */
    val photo = MutableStateFlow<ByteArray?>(null)

    /** Another order that already has the typed number; only a warning here. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val sameNumber = _tracking.mapLatest { c.shipping.docketOnOrder(it, orderId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** The customer balance being asked about before shipping: due, order total, received. */
    val balance = MutableStateFlow<Triple<Int, Int, Int>?>(null)

    fun save(onDone: (courier: String, tracking: String) -> Unit, dueSeen: Int = 0) {
        balance.value = null
        val courier = _courier.value.trim()
        val tracking = _tracking.value.trim()
        viewModelScope.launch {
            val full = c.orderService.full(orderId)
            val owing = full?.let { OrderRules.due(it.order, it.received) } ?: 0
            if (full != null && owing > 0 && owing != dueSeen && OrderRules.shippingError(courier, tracking) == null) {
                balance.value = Triple(owing, full.order.sellingPrice, full.received)
                return@launch
            }
            when (val r = c.shipping.shipManually(orderId, courier, tracking, photo.value, "Phone", dueSeen)) {
                is com.saayu.collection.data.ShippingResult.Refused -> _error.value = r.message
                is com.saayu.collection.data.ShippingResult.Ok -> onDone(courier, tracking)
            }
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
            val stored = c.orderItems.getForOrder(orderId)
            discountStart = com.saayu.collection.ui.money.DiscountText.of(stored.sumOf { it.discount }, c.orders.get(orderId)?.discountPercent ?: 0)
            _discount.value = discountStart
            _lines.value = stored.map { i ->
                Line(i.id, c.sarees.get(i.sareeId)?.name.orEmpty(), i.colorName, i.quantity, i.unitWholesalePrice.toString(), i.unitPrice.toString())
            }
        }
    }

    private var discountStart = com.saayu.collection.ui.money.DiscountText()
    private val _discount = MutableStateFlow(com.saayu.collection.ui.money.DiscountText())
    val discount = _discount.asStateFlow()

    fun setDiscount(v: com.saayu.collection.ui.money.DiscountText) {
        _discount.value = v
        _error.value = null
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
    fun save(onDone: () -> Unit, reapply: Int = 0, expectedHeld: Int? = null) {
        val lines = _lines.value
        // An untouched discount keeps its rupees.
        val discount = _discount.value.takeIf { it != discountStart }?.input()
        viewModelScope.launch {
            val edits = lines.map { com.saayu.collection.data.PriceEdit(it.itemId, it.wholesale.toIntOrNull() ?: 0, it.customer.toIntOrNull() ?: 0) }
            when (val r = c.orderService.editPrices(orderId, edits, _changeCustomer.value, confirm, discount, reapply, expectedHeld)) {
                is com.saayu.collection.data.OrderResult.Invalid -> _error.value = r.message
                else -> onDone()
            }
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

    /** Credit this order's wholesaler holds, offered but not used until chosen. */
    val sources: StateFlow<List<com.saayu.collection.data.MoneySource>> = combine(c.orders.observeAll(), c.payments.observeAll()) { orders, _ ->
        orders.firstOrNull { it.id == orderId }?.let { c.orderService.money.creditSources(c.orderService.money.wholesalerOf(it)) }.orEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _credit = MutableStateFlow(emptyMap<Long, Int>())
    val credit: StateFlow<Map<Long, Int>> = _credit.asStateFlow()
    fun setCredit(v: Map<Long, Int>) {
        _credit.value = v
        _error.value = null
    }

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            when (val r = c.orderService.payWholesaler(orderId, _method.value, _ref.value, _credit.value)) {
                is com.saayu.collection.data.OrderResult.Ok -> onDone()
                is com.saayu.collection.data.OrderResult.Invalid -> _error.value = r.message
            }
        }
    }
}
