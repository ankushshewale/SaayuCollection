package com.saayu.collection.ui.cart

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.AddResult
import com.saayu.collection.data.CartItem
import com.saayu.collection.data.Customer
import com.saayu.collection.data.OrderItem
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.Payment
import com.saayu.collection.data.PaymentDirection
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.CartRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CartLine(val item: CartItem, val saree: Saree?, val cover: String?) {
    val total: Int get() = item.unitPrice * item.quantity
}

/** Each line shows the photo of its chosen color, or the saree's cover photo when that color has none. */
private fun cartLines(c: AppContainer): Flow<List<CartLine>> =
    combine(c.cart.observe(), c.sarees.observe(0), c.sareePhotos.observeAll(), c.sareeColors.observeAll()) { items, sarees, photos, colors ->
        val byId = sarees.associateBy { it.id }
        val covers = photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath }
        items.map { item ->
            val colorPhoto = colors.firstOrNull { it.sareeId == item.sareeId && it.colorName == item.colorName && it.photoPath.isNotBlank() }?.photoPath
            CartLine(item, byId[item.sareeId], colorPhoto ?: covers[item.sareeId])
        }
    }

/** The small "N items" bar shown above the tabs. */
class CartBarViewModel(c: AppContainer) : ViewModel() {
    val summary: StateFlow<Pair<Int, Int>> = c.cart.observe()
        .map { items -> items.sumOf { it.quantity } to items.sumOf { it.unitPrice * it.quantity } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0 to 0)
}

/** A color of a saree with the photo that shows it (its own photo, else the saree's cover photo). */
data class ColorOption(val name: String, val photo: String?)

class AddToCartViewModel(private val c: AppContainer, private val sareeId: Long) : ViewModel() {
    private val _saree = MutableStateFlow<Saree?>(null)
    val saree: StateFlow<Saree?> = _saree.asStateFlow()
    private val _colors = MutableStateFlow<List<ColorOption>>(emptyList())
    val colors: StateFlow<List<ColorOption>> = _colors.asStateFlow()
    private val _color = MutableStateFlow("")
    val color: StateFlow<String> = _color.asStateFlow()
    private val _quantity = MutableStateFlow(1)
    val quantity: StateFlow<Int> = _quantity.asStateFlow()
    private val _conflict = MutableStateFlow(false)
    /** True when the cart holds another wholesaler's sarees and the person must choose. */
    val conflict: StateFlow<Boolean> = _conflict.asStateFlow()
    val cartCount: StateFlow<Int> = c.cart.observe().map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        viewModelScope.launch {
            _saree.value = c.sarees.get(sareeId)
            val cover = c.sareePhotos.get(sareeId).firstOrNull()?.filePath
            val options = c.sareeColors.get(sareeId).groupBy { it.colorName }.map { (name, rows) ->
                ColorOption(name, rows.firstOrNull { it.photoPath.isNotBlank() }?.photoPath ?: cover)
            }
            _colors.value = options
            _color.value = options.firstOrNull()?.name.orEmpty()
        }
    }

    fun setColor(name: String) {
        _color.value = name
    }

    fun setQuantity(q: Int) {
        _quantity.value = CartRules.clampQuantity(q)
    }

    fun add(onAdded: () -> Unit) {
        val s = _saree.value ?: return
        viewModelScope.launch {
            if (c.cart.add(s, _color.value, _quantity.value) == AddResult.ADDED) onAdded() else _conflict.value = true
        }
    }

    fun startNewCart(onAdded: () -> Unit) {
        val s = _saree.value ?: return
        viewModelScope.launch {
            c.cartCustomerId = 0L
            c.cart.startNew(s, _color.value, _quantity.value)
            _conflict.value = false
            onAdded()
        }
    }

    fun keepCart() {
        _conflict.value = false
    }
}

class CartViewModel(private val c: AppContainer) : ViewModel() {
    val lines: StateFlow<List<CartLine>> = cartLines(c).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val wholesalerName: StateFlow<String> = lines.map { it.firstOrNull()?.saree?.wholesalerId }
        .map { id -> id?.let { c.wholesalers.get(it)?.name }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    fun setQuantity(id: Long, q: Int) {
        viewModelScope.launch { c.cart.setQuantity(id, q) }
    }

    fun setPrice(id: Long, price: Int) {
        viewModelScope.launch { c.cart.setPrice(id, price) }
    }

    fun remove(id: Long) {
        viewModelScope.launch { c.cart.remove(id) }
    }

    fun clear() {
        viewModelScope.launch {
            c.cart.clear()
            c.cartCustomerId = 0L
        }
    }
}

class CheckoutViewModel(private val c: AppContainer) : ViewModel() {
    data class Form(val customer: Customer? = null, val received: String = "", val method: PayMethod = PayMethod.UPI)

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    val lines: StateFlow<List<CartLine>> = cartLines(c).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val total: StateFlow<Int> = lines.map { l -> l.sumOf { it.total } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val customers: StateFlow<List<Customer>> = c.customers.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (c.cartCustomerId != 0L) viewModelScope.launch { c.customers.get(c.cartCustomerId)?.let { pickCustomer(it) } }
    }

    fun pickCustomer(customer: Customer) {
        _form.value = _form.value.copy(customer = customer)
        _error.value = null
    }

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

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    fun place(onDone: (orderId: Long, paidInFull: Boolean) -> Unit) {
        val f = _form.value
        val received = f.received.toIntOrNull() ?: 0
        val customer = f.customer
        viewModelScope.launch {
            val items = c.cart.items()
            val sarees = items.associate { it.sareeId to c.sarees.get(it.sareeId) }
            val total = items.sumOf { it.unitPrice * it.quantity }
            when {
                items.isEmpty() -> _error.value = "Your cart is empty"
                customer == null -> _error.value = "Choose the customer"
                items.any { it.unitPrice <= 0 } -> _error.value = "Enter the selling price of every saree"
                sarees.values.any { it == null } -> _error.value = "A saree in your cart was deleted. Remove it and try again."
                received > total -> _error.value = "Received is more than the order total"
                else -> {
                    val first = items.first()
                    val id = c.orders.insert(
                        SareeOrder(
                            customerId = customer.id, sareeId = first.sareeId, colorName = first.colorName, sellingPrice = total,
                            wholesalePrice = items.sumOf { (sarees[it.sareeId]?.wholesalePrice ?: 0) * it.quantity },
                        ),
                    )
                    items.forEach { i ->
                        c.orderItems.insert(
                            OrderItem(orderId = id, sareeId = i.sareeId, colorName = i.colorName, quantity = i.quantity,
                                unitPrice = i.unitPrice, unitWholesalePrice = sarees[i.sareeId]?.wholesalePrice ?: 0),
                        )
                    }
                    if (received > 0) c.payments.insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = received, method = f.method))
                    c.cart.clear()
                    c.cartCustomerId = 0L
                    onDone(id, received >= total)
                }
            }
        }
    }
}
