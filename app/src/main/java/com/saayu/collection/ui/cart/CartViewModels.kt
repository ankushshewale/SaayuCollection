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
import com.saayu.collection.domain.shippedTo
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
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
    data class Form(
        val customer: Customer? = null, val paidConfirmed: Boolean = false, val method: PayMethod = PayMethod.UPI,
        /** The address for the whole cart, and the lines that go to a different one (cart line id to address id). */
        val addressId: Long = 0, val lineAddress: Map<Long, Long> = emptyMap(),
    )

    private val _form = MutableStateFlow(Form())
    val form: StateFlow<Form> = _form.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    val lines: StateFlow<List<CartLine>> = cartLines(c).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val total: StateFlow<Int> = lines.map { l -> l.sumOf { it.total } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val customers: StateFlow<List<Customer>> = c.customers.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The picked customer's addresses. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val addresses: StateFlow<List<com.saayu.collection.data.CustomerAddress>> = _form.map { it.customer?.id ?: 0L }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == 0L) kotlinx.coroutines.flow.flowOf(emptyList()) else c.addresses.observeFor(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        if (c.cartCustomerId != 0L) viewModelScope.launch { c.customers.get(c.cartCustomerId)?.let { pickCustomer(it) } }
    }

    fun pickCustomer(customer: Customer) {
        _form.value = _form.value.copy(customer = customer, addressId = 0, lineAddress = emptyMap())
        _error.value = null
        // Start with the customer's default address.
        viewModelScope.launch {
            c.addresses.listFor(customer.id).firstOrNull()?.let { a -> _form.value = _form.value.copy(addressId = a.id) }
        }
    }

    fun setAddress(a: com.saayu.collection.data.CustomerAddress) {
        _form.value = _form.value.copy(addressId = a.id, lineAddress = emptyMap())
        _error.value = null
    }

    /** Sends one cart line to another address; it then becomes a separate order. */
    fun setLineAddress(lineId: Long, a: com.saayu.collection.data.CustomerAddress) {
        val f = _form.value
        _form.value = f.copy(lineAddress = if (a.id == f.addressId) f.lineAddress - lineId else f.lineAddress + (lineId to a.id))
        _error.value = null
    }

    fun createCustomer(name: String, mobile: String, address: String, city: String, pincode: String, taluka: String = "", district: String = "", state: String = "", label: String = "") {
        if (name.isBlank()) return
        viewModelScope.launch {
            val customer = Customer(name = name.trim(), mobile = mobile.trim())
            val saved = customer.copy(id = c.customers.insert(customer))
            val first = com.saayu.collection.data.CustomerAddress(
                customerId = saved.id, label = label.trim().ifBlank { "Home" }, receiverName = saved.name, receiverMobile = saved.mobile, address = address.trim(), city = city.trim(),
                pincode = pincode.trim(), taluka = taluka.trim(), district = district.trim(), state = state.trim(), isDefault = true,
            )
            if (first.text.isNotBlank()) c.addresses.insert(first)
            pickCustomer(saved)
        }
    }

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    /** Places one order for each delivery address in the cart. [onDone] gets the order id, or 0 when there are several orders. */
    fun place(onDone: (orderId: Long, paidInFull: Boolean) -> Unit) {
        val f = _form.value
        val customer = f.customer
        viewModelScope.launch {
            val items = c.cart.items()
            val sarees = items.associate { it.sareeId to c.sarees.get(it.sareeId) }
            val total = items.sumOf { it.unitPrice * it.quantity }
            val addresses = c.addresses.listFor(customer?.id ?: 0L).associateBy { it.id }
            val addressOf = items.associate { it.id to (f.lineAddress[it.id] ?: f.addressId) }
            when {
                items.isEmpty() -> _error.value = "Your cart is empty"
                customer == null -> _error.value = "Choose the customer"
                addresses.isEmpty() -> _error.value = "This customer has no delivery address. Add one first."
                addressOf.values.any { it !in addresses } -> _error.value = "Choose the delivery address"
                items.any { it.unitPrice <= 0 } -> _error.value = "Enter the selling price of every saree"
                sarees.values.any { it == null } -> _error.value = "A saree in your cart was deleted. Remove it and try again."
                !f.paidConfirmed -> _error.value = "Confirm that you received the full payment"
                else -> {
                    val ids = mutableListOf<Long>()
                    items.groupBy { addressOf.getValue(it.id) }.forEach { (addressId, group) ->
                        val first = group.first()
                        val groupTotal = group.sumOf { it.unitPrice * it.quantity }
                        val order = SareeOrder(
                            customerId = customer.id, sareeId = first.sareeId, colorName = first.colorName, sellingPrice = groupTotal,
                            wholesalePrice = group.sumOf { (sarees[it.sareeId]?.wholesalePrice ?: 0) * it.quantity },
                        ).shippedTo(addresses.getValue(addressId), customer)
                        val id = c.orders.insert(order)
                        group.forEach { i ->
                            c.orderItems.insert(
                                OrderItem(orderId = id, sareeId = i.sareeId, colorName = i.colorName, quantity = i.quantity,
                                    unitPrice = i.unitPrice, unitWholesalePrice = sarees[i.sareeId]?.wholesalePrice ?: 0),
                            )
                        }
                        c.payments.insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = groupTotal, method = f.method))
                        ids += id
                    }
                    c.cart.clear()
                    c.cartCustomerId = 0L
                    onDone(if (ids.size == 1) ids.first() else 0L, true)
                }
            }
        }
    }
}
