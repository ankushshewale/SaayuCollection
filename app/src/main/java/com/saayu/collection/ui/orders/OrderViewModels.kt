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

enum class OrderFilter(val label: String, val states: Set<OrderState>?) {
    ALL("All", null),
    UNPAID("Unpaid", setOf(OrderState.UNPAID, OrderState.PART_PAID)),
    TO_SEND("To send", setOf(OrderState.TO_SEND)),
    SHIPPED("Shipped", setOf(OrderState.SENT, OrderState.SHIPPED)),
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
        val itemCounts = items.groupBy { it.orderId }.mapValues { it.value.size }
        orders.map { o ->
            val r = received[o.id] ?: 0
            OrderRow(
                o, customers.firstOrNull { it.id == o.customerId }, sarees.firstOrNull { it.id == o.sareeId }, covers[o.sareeId], r,
                OrderRules.state(o, r, now), ((itemCounts[o.id] ?: 1) - 1).coerceAtLeast(0),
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

class NewOrderViewModel(private val c: AppContainer, presetSareeId: Long, presetCustomerId: Long = 0) : ViewModel() {
    /** One saree line. Price is the unit price the customer pays. */
    data class Line(
        val saree: Saree,
        val colorNames: List<String> = emptyList(),
        val color: String = "",
        val quantity: Int = 1,
        val price: String = "",
    )

    data class Form(
        val customer: Customer? = null,
        val lines: List<Line> = emptyList(),
        val received: String = "",
        val method: PayMethod = PayMethod.UPI,
    ) {
        val total: Int get() = lines.sumOf { (it.price.toIntOrNull() ?: 0) * it.quantity }
    }

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val customers: StateFlow<List<Customer>> = c.customers.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sarees: StateFlow<List<Saree>> = c.sarees.observe(0)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (presetSareeId != 0L) viewModelScope.launch { c.sarees.get(presetSareeId)?.let { addSaree(it) } }
        if (presetCustomerId != 0L) viewModelScope.launch { c.customers.get(presetCustomerId)?.let { pickCustomer(it) } }
    }

    fun pickCustomer(customer: Customer) {
        _form.value = _form.value.copy(customer = customer)
        _error.value = null
    }

    /** Saves a new customer and selects it. */
    fun createCustomer(name: String, mobile: String, address: String, city: String, pincode: String, taluka: String = "", district: String = "", state: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            // The same number is the same person: pick the saved customer instead of making a second one.
            c.customers.findByMobile(mobile.trim(), 0)?.let { pickCustomer(it); return@launch }
            val customer = Customer(name = name.trim(), mobile = mobile.trim(), address = address.trim(), city = city.trim(), pincode = pincode.trim(),
                taluka = taluka.trim(), district = district.trim(), state = state.trim())
            pickCustomer(customer.copy(id = c.customers.insert(customer)))
        }
    }

    /** Adds a line. All lines of an order come from one wholesaler, so a saree from another one is refused. */
    fun addSaree(saree: Saree) {
        viewModelScope.launch {
            val first = _form.value.lines.firstOrNull()
            if (first != null && first.saree.wholesalerId != saree.wholesalerId) {
                _error.value = "All sarees in one order must be from the same wholesaler. Make a separate order for this one."
                return@launch
            }
            val colors = c.sareeColors.get(saree.id).map { it.colorName }.distinct()
            val line = Line(saree, colors, colors.firstOrNull().orEmpty(), 1, saree.sellingPrice.toString())
            _form.value = _form.value.copy(lines = _form.value.lines + line, received = "")
            _error.value = null
        }
    }

    fun removeLine(index: Int) {
        _form.value = _form.value.copy(lines = _form.value.lines.filterIndexed { i, _ -> i != index }, received = "")
        _error.value = null
    }

    fun changeLine(index: Int, f: (Line) -> Line) {
        _form.value = _form.value.copy(lines = _form.value.lines.mapIndexed { i, l -> if (i == index) f(l) else l })
        _error.value = null
    }

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    fun save(onDone: (orderId: Long, paidInFull: Boolean) -> Unit) {
        val f = _form.value
        val total = f.total
        val received = f.received.toIntOrNull() ?: 0
        val customer = f.customer
        when {
            customer == null -> _error.value = "Choose the customer"
            f.lines.isEmpty() -> _error.value = "Choose the saree"
            f.lines.any { (it.price.toIntOrNull() ?: 0) <= 0 } -> _error.value = "Enter the selling price of every saree"
            received > total -> _error.value = "Received is more than the order total"
            else -> viewModelScope.launch {
                val first = f.lines.first()
                val id = c.orders.insert(
                    SareeOrder(
                        customerId = customer.id, sareeId = first.saree.id, colorName = first.color, sellingPrice = total,
                        wholesalePrice = f.lines.sumOf { it.saree.wholesalePrice * it.quantity },
                    ),
                )
                f.lines.forEach { l ->
                    c.orderItems.insert(
                        OrderItem(orderId = id, sareeId = l.saree.id, colorName = l.color, quantity = l.quantity,
                            unitPrice = l.price.toIntOrNull() ?: 0, unitWholesalePrice = l.saree.wholesalePrice),
                    )
                }
                if (received > 0) c.payments.insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = received, method = f.method))
                onDone(id, received >= total)
            }
        }
    }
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
                OrderRules.state(order, received, System.currentTimeMillis()),
                items.map { OrderItemRow(it, c.sarees.get(it.sareeId), c.sareePhotos.get(it.sareeId).firstOrNull()?.filePath) },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun update(f: (SareeOrder) -> SareeOrder) {
        viewModelScope.launch { c.orders.get(orderId)?.let { c.orders.update(f(it)) } }
    }

    /** The message of each saree in the order, followed by the terms once, for the customer who has decided to order. */
    suspend fun messageWithTerms(d: OrderDetail): String {
        val template = CustomerMessage.normalize(c.appTexts.get(AppText.TEMPLATE)?.value)
        val parts = d.items.mapNotNull { r ->
            val s = r.saree ?: return@mapNotNull null
            val colors = c.sareeColors.get(s.id).map { it.colorName }.distinct()
            CustomerMessage.render(template, s.name, s.code, r.item.unitPrice, colors, "", CustomerMessage.detailsOf(s.notes))
        }
        if (parts.isEmpty()) return ""
        return CustomerMessage.withTerms(parts.joinToString("\n\n"), c.appTexts.get(AppText.TERMS)?.value.orEmpty())
    }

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

    fun message(d: OrderDetail): String = OrderRules.wholesalerMessage(
        d.items.map { OrderRules.Line(it.saree?.name.orEmpty(), it.saree?.code.orEmpty(), it.item.colorName, it.item.quantity, it.item.unitWholesalePrice) },
        d.customer?.name.orEmpty(), d.customer?.mobile.orEmpty(),
        OrderRules.address(d.customer?.address.orEmpty(), d.customer?.city.orEmpty(), d.customer?.pincode.orEmpty(),
            d.customer?.taluka.orEmpty(), d.customer?.district.orEmpty(), d.customer?.state.orEmpty()),
    )

    /** One photo per saree in the order: the photo of the chosen color when it has one, else the cover. */
    suspend fun photoFiles(d: OrderDetail): List<java.io.File> = d.items.distinctBy { it.item.sareeId to it.item.colorName }.mapNotNull { r ->
        val colorPhoto = c.sareeColors.get(r.item.sareeId).firstOrNull { it.colorName == r.item.colorName && it.photoPath.isNotBlank() }?.photoPath
        (colorPhoto ?: r.cover)?.let { c.photos.file(it) }?.takeIf { it.exists() }
    }.distinct()

    /** Marks the order as sent. Refused unless the customer has paid in full. */
    fun markSent(onDone: () -> Unit) {
        viewModelScope.launch {
            val order = c.orders.get(orderId) ?: return@launch
            if (!OrderRules.canSendToWholesaler(order, c.payments.totalReceived(orderId))) return@launch
            val days = c.sarees.get(order.sareeId)?.let { c.wholesalers.get(it.wholesalerId) }?.deliveryDays ?: 8
            val now = System.currentTimeMillis()
            c.orders.update(order.copy(status = OrderStatus.SENT_TO_WHOLESALER, sentToWholesalerAt = now, expectedAt = OrderRules.expectedAt(now, days)))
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
            if (order.status != OrderStatus.SENT_TO_WHOLESALER) return@launch
            c.orders.update(order.copy(status = OrderStatus.SHIPPED, courier = courier, trackingNumber = tracking, shippedAt = System.currentTimeMillis()))
            onDone(courier, tracking)
        }
    }
}
