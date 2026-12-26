package com.saayu.collection.ui.customers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Customer
import com.saayu.collection.data.CustomerAddress
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.OrderState
import com.saayu.collection.ui.orders.OrderRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CustomerFilter(val label: String) { ALL("All"), REPEAT("Repeat"), OWES("Owes payment") }

data class CustomerRow(val customer: Customer, val orderCount: Int, val lastOrderAt: Long?, val owes: Boolean, val addressCount: Int = 0, val advance: Int = 0) {
    val isRepeat: Boolean get() = orderCount >= 2
}

class CustomersViewModel(c: AppContainer) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _filter = MutableStateFlow(CustomerFilter.ALL)
    val filter: StateFlow<CustomerFilter> = _filter.asStateFlow()
    fun setQuery(v: String) { _query.value = v }
    fun setFilter(f: CustomerFilter) { _filter.value = f }

    private val rows: StateFlow<List<CustomerRow>> = combine(
        c.customers.observeAll(), c.orders.observeAll(), combine(c.payments.observeAll(), c.holds.observeAll()) { p, h -> p to h }, c.addresses.observeAll(),
    ) { customers, orders, (payments, holds), addresses ->
        val addressCounts = addresses.filter { !it.hidden }.groupingBy { it.customerId }.eachCount()
        val now = System.currentTimeMillis()
        val received = orders.associate { it.id to OrderRules.received(it, payments, holds) }
        customers.map { cu ->
            val mine = orders.filter { it.customerId == cu.id && it.status != OrderStatus.CANCELLED }
            val owes = mine.any {
                OrderRules.due(it, received[it.id] ?: 0) > 0
            }
            CustomerRow(cu, mine.size, mine.maxOfOrNull { it.orderedAt }, owes, addressCounts[cu.id] ?: 0,
                orders.filter { it.customerId == cu.id }.sumOf { o -> com.saayu.collection.domain.Money.held(o, payments.filter { it.orderId == o.id }, PaymentDirection.IN, holds) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val counts: StateFlow<Map<CustomerFilter, Int>> = rows.map { list ->
        mapOf(CustomerFilter.ALL to list.size, CustomerFilter.REPEAT to list.count { it.isRepeat }, CustomerFilter.OWES to list.count { it.owes })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val customers: StateFlow<List<CustomerRow>> = combine(rows, _query, _filter) { list, q, f ->
        list.filter { r ->
            val text = q.trim()
            (text.isEmpty() || r.customer.name.contains(text, true) || r.customer.mobile.contains(text)) &&
                when (f) {
                    CustomerFilter.ALL -> true
                    CustomerFilter.REPEAT -> r.isRepeat
                    CustomerFilter.OWES -> r.owes
                }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

data class CustomerDetail(
    val customer: Customer, val orders: List<OrderRow>, val spent: Int, val addresses: List<com.saayu.collection.data.CustomerAddress> = emptyList(),
    /** Money held for them from cancelled orders, and the orders it is on. */
    val advance: Int = 0, val advanceOrders: List<Long> = emptyList(), val hasPayments: Boolean = false,
) {
    val orderCount: Int get() = orders.count { it.order.status != OrderStatus.CANCELLED }
}

class CustomerDetailViewModel(c: AppContainer, id: Long) : ViewModel() {
    var refundError by androidx.compose.runtime.mutableStateOf<String?>(null)
    private val money = c.orderService.money

    /** Records money returned from one cancelled order, with the same checks as on the order page. */
    fun refund(orderId: Long, amount: Int, expected: Int, method: com.saayu.collection.data.PayMethod, at: Long, reference: String, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val r = money.refundAdvance(orderId, amount, expected, method, reference, at)) {
                is com.saayu.collection.data.OrderResult.Invalid -> refundError = r.message
                is com.saayu.collection.data.OrderResult.Ok -> { refundError = null; onDone() }
            }
        }
    }

    private val base: kotlinx.coroutines.flow.Flow<CustomerDetail?> = combine(
        c.customers.observe(id), c.orders.observeAll(), c.sarees.observe(0), c.sareePhotos.observeAll(),
        combine(combine(c.payments.observeAll(), c.holds.observeAll()) { p, h -> p to h }, c.orderItems.observeAll(), c.sareeColors.observeAll()) { p, i, colors -> Triple(p, i, colors) },
    ) { customer, orders, sarees, photos, (money, items, colors) ->
        val (payments, holds) = money
        if (customer == null) return@combine null
        val now = System.currentTimeMillis()
        val covers = photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath }
        val rows = orders.filter { it.customerId == id }.map { o ->
            val r = OrderRules.received(o, payments, holds)
            val pic = com.saayu.collection.domain.ItemPic.forOrder(o, items, colors, covers[o.sareeId])
            OrderRow(o, customer, sarees.firstOrNull { it.id == o.sareeId }, pic.path, r, OrderRules.state(o, r, now), mainOnly = pic.mainOnly,
                advance = com.saayu.collection.domain.Money.held(o, payments.filter { it.orderId == o.id }, com.saayu.collection.data.PaymentDirection.IN, holds))
        }
        val held = rows.map { it.order to com.saayu.collection.domain.Money.held(it.order, payments.filter { p -> p.orderId == it.order.id }, com.saayu.collection.data.PaymentDirection.IN, holds) }.filter { it.second > 0 }
        CustomerDetail(
            customer, rows, rows.filter { it.order.status != OrderStatus.CANCELLED }.sumOf { it.order.sellingPrice },
            advance = held.sumOf { it.second }, advanceOrders = held.map { it.first.id },
            hasPayments = payments.any { p -> rows.any { it.order.id == p.orderId } },
        )
    }

    val detail: StateFlow<CustomerDetail?> = combine(base, c.addresses.observeFor(id)) { d, addresses -> d?.copy(addresses = addresses) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val service = c.customerService
    private val customerId = id

    /** Hides the address from the lists. Old orders keep their own copy. If it was the default, another one becomes the default. */
    fun deleteAddress(a: com.saayu.collection.data.CustomerAddress) {
        viewModelScope.launch { service.hideAddress(a.id) }
    }

    fun makeDefault(a: com.saayu.collection.data.CustomerAddress) {
        viewModelScope.launch { service.makeDefault(a.id) }
    }

    /** Deletes the customer and their cancelled orders. Customers with any other order are kept. */
    fun delete(onDone: () -> Unit, onRefused: () -> Unit) {
        viewModelScope.launch { if (service.delete(customerId)) onDone() else onRefused() }
    }
}

class CustomerEditViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    data class Form(val name: String = "", val mobile: String = "", val address: String = "", val city: String = "", val pincode: String = "", val notes: String = "",
        val taluka: String = "", val district: String = "", val state: String = "", val label: String = "")

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        if (id != 0L) viewModelScope.launch {
            c.customers.get(id)?.let { _form.value = Form(name = it.name, mobile = it.mobile, notes = it.notes) }
        }
    }

    private val _imported = MutableStateFlow(false)
    /** True after details were filled from a phone contact, so the screen can ask to check them. */
    val imported: StateFlow<Boolean> = _imported.asStateFlow()

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    /** Fills the form from a phone contact. Only empty or contact-supplied fields are replaced. */
    fun importContact(info: com.saayu.collection.domain.ContactInfo, mobile: String) {
        val f = _form.value
        _form.value = f.copy(
            name = info.name.ifBlank { f.name },
            mobile = mobile.ifBlank { f.mobile },
            address = info.address.ifBlank { f.address },
            city = info.city.ifBlank { f.city },
            pincode = info.pincode.ifBlank { f.pincode },
        )
        _imported.value = true
        _error.value = null
    }

    /** Fills the form from copied text in the customer's reply format. Only the details that were found are replaced. */
    /** The form as the paste reader sees it, and back again. */
    fun pasteValues() = _form.value.let {
        com.saayu.collection.domain.PastedCustomer(
            name = it.name, mobile = it.mobile, address = it.address, city = it.city,
            taluka = it.taluka, district = it.district, state = it.state, pincode = it.pincode,
        )
    }

    fun applyPaste(p: com.saayu.collection.domain.PastedCustomer) {
        _form.value = _form.value.copy(
            name = p.name, mobile = p.mobile, address = p.address, city = p.city,
            taluka = p.taluka, district = p.district, state = p.state, pincode = p.pincode,
        )
        _error.value = null
    }

    fun save(onDone: (Long) -> Unit) {
        val f = _form.value
        viewModelScope.launch {
            val first = if (id == 0L) com.saayu.collection.data.AddressDraft(
                label = f.label, address = f.address, city = f.city, pincode = f.pincode, taluka = f.taluka, district = f.district, state = f.state,
            ) else null
            when (val r = c.customerService.save(com.saayu.collection.data.CustomerDraft(id, f.name, f.mobile, f.notes, first))) {
                is com.saayu.collection.data.CustomerResult.Saved -> onDone(r.id)
                is com.saayu.collection.data.CustomerResult.Invalid -> _error.value = r.message
            }
        }
    }
}
