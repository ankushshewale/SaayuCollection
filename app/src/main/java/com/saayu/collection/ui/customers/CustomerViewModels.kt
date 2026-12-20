package com.saayu.collection.ui.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.Customer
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

data class CustomerRow(val customer: Customer, val orderCount: Int, val lastOrderAt: Long?, val owes: Boolean) {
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
        c.customers.observeAll(), c.orders.observeAll(), c.payments.observeAll(),
    ) { customers, orders, payments ->
        val now = System.currentTimeMillis()
        val received = payments.filter { it.direction == PaymentDirection.IN }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        customers.map { cu ->
            val mine = orders.filter { it.customerId == cu.id && it.status != OrderStatus.CANCELLED }
            val owes = mine.any {
                OrderRules.state(it, received[it.id] ?: 0, now) in setOf(OrderState.UNPAID, OrderState.PART_PAID)
            }
            CustomerRow(cu, mine.size, mine.maxOfOrNull { it.orderedAt }, owes)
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

data class CustomerDetail(val customer: Customer, val orders: List<OrderRow>, val spent: Int) {
    val orderCount: Int get() = orders.count { it.order.status != OrderStatus.CANCELLED }
}

class CustomerDetailViewModel(c: AppContainer, id: Long) : ViewModel() {
    val detail: StateFlow<CustomerDetail?> = combine(
        c.customers.observe(id), c.orders.observeAll(), c.sarees.observe(0), c.sareePhotos.observeAll(), c.payments.observeAll(),
    ) { customer, orders, sarees, photos, payments ->
        if (customer == null) return@combine null
        val now = System.currentTimeMillis()
        val covers = photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath }
        val rows = orders.filter { it.customerId == id }.map { o ->
            val r = OrderRules.received(o, payments)
            OrderRow(o, customer, sarees.firstOrNull { it.id == o.sareeId }, covers[o.sareeId], r, OrderRules.state(o, r, now))
        }
        CustomerDetail(customer, rows, rows.filter { it.order.status != OrderStatus.CANCELLED }.sumOf { it.order.sellingPrice })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val customers = c.customers
    private val orderDao = c.orders
    private val customerId = id

    /** Deletes the customer and their cancelled orders. Customers with any other order are kept. */
    fun delete(onDone: () -> Unit, onRefused: () -> Unit) {
        viewModelScope.launch {
            if (detail.value?.orders?.any { it.order.status != OrderStatus.CANCELLED } == true) onRefused()
            else {
                // Cancelled orders (and their payment records) go with the customer.
                orderDao.deleteCancelledFor(customerId)
                customers.delete(customerId)
                onDone()
            }
        }
    }
}

class CustomerEditViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    data class Form(val name: String = "", val mobile: String = "", val address: String = "", val city: String = "", val pincode: String = "", val notes: String = "",
        val taluka: String = "", val district: String = "", val state: String = "")

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        if (id != 0L) viewModelScope.launch {
            c.customers.get(id)?.let { _form.value = Form(it.name, it.mobile, it.address, it.city, it.pincode, it.notes, it.taluka, it.district, it.state) }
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

    fun save(onDone: (Long) -> Unit) {
        val f = _form.value
        if (f.name.isBlank()) {
            _error.value = "Enter the customer's name"
            return
        }
        viewModelScope.launch {
            val mobile = f.mobile.trim()
            val same = if (mobile.isEmpty()) null else c.customers.findByMobile(mobile, id)
            if (same != null) {
                _error.value = "${same.name} is already saved with this number"
                return@launch
            }
            val customer = Customer(id = id, name = f.name.trim(), mobile = f.mobile.trim(), address = f.address.trim(), city = f.city.trim(), pincode = f.pincode.trim(), notes = f.notes.trim(),
                taluka = f.taluka.trim(), district = f.district.trim(), state = f.state.trim())
            onDone(if (id == 0L) c.customers.insert(customer) else { c.customers.update(customer); id })
        }
    }
}
