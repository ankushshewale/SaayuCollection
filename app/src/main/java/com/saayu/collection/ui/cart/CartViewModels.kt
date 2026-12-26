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
import com.saayu.collection.ui.ColorTile
import com.saayu.collection.ui.colorTiles
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CartLine(val item: CartItem, val saree: Saree?, val cover: String?, val mainOnly: Boolean = false) {
    val total: Int get() = item.unitPrice * item.quantity
}

/** Each line shows the photo of its chosen color, or the saree's cover photo when that color has none. */
private fun cartLines(c: AppContainer): Flow<List<CartLine>> =
    combine(c.cart.observe(), c.sarees.observe(0), c.sareePhotos.observeAll(), c.sareeColors.observeAll()) { items, sarees, photos, colors ->
        val byId = sarees.associateBy { it.id }
        val covers = photos.groupBy { it.sareeId }.mapValues { it.value.first().filePath }
        items.map { item ->
            val colorPhoto = colors.firstOrNull { it.sareeId == item.sareeId && it.colorName == item.colorName && it.photoPath.isNotBlank() }?.photoPath
            CartLine(item, byId[item.sareeId], colorPhoto ?: covers[item.sareeId], com.saayu.collection.domain.ItemPic.of(item.colorName, colorPhoto, covers[item.sareeId]).mainOnly)
        }
    }

/** The small "N items" bar shown above the tabs. */
class CartBarViewModel(c: AppContainer) : ViewModel() {
    val summary: StateFlow<Pair<Int, Int>> = c.cart.observe()
        .map { items -> items.sumOf { it.quantity } to items.sumOf { it.unitPrice * it.quantity } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0 to 0)
}


class AddToCartViewModel(private val c: AppContainer, private val sareeId: Long, startColor: String = "") : ViewModel() {
    private val _saree = MutableStateFlow<Saree?>(null)
    val saree: StateFlow<Saree?> = _saree.asStateFlow()
    private val _colors = MutableStateFlow<List<ColorTile>>(emptyList())
    val colors: StateFlow<List<ColorTile>> = _colors.asStateFlow()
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
            val options = colorTiles(c.sareeColors.get(sareeId), cover)
            _colors.value = options
            _color.value = (options.firstOrNull { it.name == startColor } ?: options.firstOrNull())?.name.orEmpty()
        }
    }

    fun setColor(name: String) {
        // A quantity chosen for one color must not carry over to another.
        if (name != _color.value) _quantity.value = 1
        _color.value = name
    }

    fun setQuantity(q: Int) {
        _quantity.value = CartRules.clampQuantity(q)
    }

    fun add(onAdded: () -> Unit, onArchived: () -> Unit) {
        val s = _saree.value ?: return
        viewModelScope.launch {
            when (c.cart.add(s, _color.value, _quantity.value)) {
                AddResult.ADDED -> onAdded()
                AddResult.OTHER_WHOLESALER -> _conflict.value = true
                AddResult.ARCHIVED -> onArchived()
            }
        }
    }

    fun startNewCart(onAdded: () -> Unit, onArchived: () -> Unit) {
        val s = _saree.value ?: return
        viewModelScope.launch {
            c.cartCustomerId = 0L
            val result = c.cart.startNew(s, _color.value, _quantity.value)
            _conflict.value = false
            if (result == AddResult.ADDED) onAdded() else onArchived()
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

    /** True when a saree in the cart belongs to an archived wholesaler: it cannot be ordered. */
    val archived: StateFlow<Boolean> = combine(lines, c.wholesalers.observeAll()) { l, all ->
        val gone = all.filter { it.isArchived }.map { it.id }.toSet()
        l.any { it.saree?.wholesalerId in gone }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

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
        /** Advance chosen for each delivery address. */
        val advance: Map<Long, Map<Long, Int>> = emptyMap(),
        /** The discount typed for each delivery address. */
        val discount: Map<Long, com.saayu.collection.ui.money.DiscountText> = emptyMap(),
        /** Part payment, and the advance typed for each delivery address. */
        val part: Boolean = false, val cash: Map<Long, String> = emptyMap(),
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

    /** The picked customer's advance, offered but not used until chosen. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val sources: StateFlow<List<com.saayu.collection.data.MoneySource>> = kotlinx.coroutines.flow.combine(
        _form.map { it.customer?.id ?: 0L }.distinctUntilChanged(), c.orders.observeAll(), c.payments.observeAll(),
    ) { id, _, _ -> if (id == 0L) emptyList() else c.orderService.money.advanceSources(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setAdvance(address: Long, use: Map<Long, Int>) {
        val f = _form.value
        _form.value = f.copy(advance = if (use.isEmpty()) f.advance - address else f.advance + (address to use))
        _error.value = null
    }

    /** A changed total means any advance has to be chosen again, and the money confirmed again. */
    fun setDiscount(address: Long, value: com.saayu.collection.ui.money.DiscountText) {
        val f = _form.value
        _form.value = f.copy(discount = f.discount + (address to value), advance = f.advance - address, paidConfirmed = false)
        _error.value = null
    }

    fun pickCustomer(customer: Customer) {
        _form.value = _form.value.copy(customer = customer, addressId = 0, lineAddress = emptyMap(), advance = emptyMap(), discount = emptyMap(), cash = emptyMap(), paidConfirmed = false)
        _error.value = null
        // Start with the customer's default address.
        viewModelScope.launch {
            c.addresses.listFor(customer.id).firstOrNull()?.let { a -> _form.value = _form.value.copy(addressId = a.id) }
        }
    }

    fun setAddress(a: com.saayu.collection.data.CustomerAddress) {
        _form.value = _form.value.copy(addressId = a.id, lineAddress = emptyMap(), advance = emptyMap(), discount = emptyMap(), cash = emptyMap(), paidConfirmed = false)
        _error.value = null
    }

    /** Sends one cart line to another address; it then becomes a separate order. */
    fun setLineAddress(lineId: Long, a: com.saayu.collection.data.CustomerAddress) {
        val f = _form.value
        _form.value = f.copy(lineAddress = if (a.id == f.addressId) f.lineAddress - lineId else f.lineAddress + (lineId to a.id), advance = emptyMap(), discount = emptyMap(), cash = emptyMap(), paidConfirmed = false)
        _error.value = null
    }

    /** The shared customer rules refuse a number another customer already has. */
    fun createCustomer(draft: com.saayu.collection.data.CustomerDraft) {
        viewModelScope.launch {
            when (val r = c.customerService.save(draft)) {
                is com.saayu.collection.data.CustomerResult.Invalid -> _error.value = r.message
                is com.saayu.collection.data.CustomerResult.Saved -> c.customers.get(r.id)?.let { pickCustomer(it) }
            }
        }
    }

    fun change(f: (Form) -> Form) {
        _form.value = f(_form.value)
        _error.value = null
    }

    /** Places one order for each delivery address in the cart. [onDone] gets the order id, or 0 when there are several orders. */
    fun place(onDone: (orderId: Long, paidInFull: Boolean) -> Unit) {
        val f = _form.value
        viewModelScope.launch {
            val r = c.orderService.place(com.saayu.collection.data.PlaceRequest(f.customer?.id ?: 0L, f.addressId, f.lineAddress, f.paidConfirmed, f.method, f.advance,
                f.discount.mapNotNull { (address, d) -> d.orNull()?.let { address to it } }.toMap(),
                if (f.part) f.cash.mapValues { it.value.toIntOrNull() ?: 0 } else null,
            ))
            when (r) {
                is com.saayu.collection.data.OrderResult.Invalid -> _error.value = r.message
                is com.saayu.collection.data.OrderResult.Ok -> {
                    c.cartCustomerId = 0L
                    onDone(if (r.ids.size == 1) r.ids.first() else 0L, true)
                }
            }
        }
    }
}
