package com.saayu.collection.data

import androidx.room.withTransaction
import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.OrderState
import com.saayu.collection.domain.delivery
import com.saayu.collection.domain.shippedTo

/** A cart line with the photo of its chosen color (else the saree's cover photo). */
data class CartLineData(val item: CartItem, val saree: Saree?, val photo: String?, val mainOnly: Boolean = false) {
    val total: Int get() = item.unitPrice * item.quantity
}

data class CartData(val lines: List<CartLineData>, val wholesalerId: Long?, val wholesalerName: String, val archived: Boolean = false) {
    val total: Int get() = lines.sumOf { it.total }
    val count: Int get() = lines.sumOf { it.item.quantity }
}

/** What the checkout form sends. [lineAddress] maps a cart line id to a different address for just that line. */
data class PlaceRequest(
    val customerId: Long, val addressId: Long, val lineAddress: Map<Long, Long> = emptyMap(),
    val paidConfirmed: Boolean, val method: PayMethod = PayMethod.UPI,
    /** Advance to use, per delivery address: source order id to rupees. Empty unless the person chose it. */
    val advance: Map<Long, Map<Long, Int>> = emptyMap(),
)

sealed interface OrderResult {
    data class Ok(val ids: List<Long> = emptyList()) : OrderResult
    data class Invalid(val message: String) : OrderResult
}

data class OrderListRow(
    val order: SareeOrder, val customerName: String, val sareeName: String, val extraItems: Int, val cover: String?,
    val received: Int, val state: OrderState, val wholesalerId: Long,
    val advance: Int = 0, val credit: Int = 0,
    /** [cover] is the main photo standing in for an ordered color that has none. */
    val mainOnly: Boolean = false,
)

data class OrderItemFull(val item: OrderItem, val saree: Saree?, val photo: String?, val mainOnly: Boolean = false)

/** One saree line of an order as a picture: what rows and dialogs about that order show. */
data class OrderPic(val name: String, val color: String, val quantity: Int, val pic: com.saayu.collection.domain.ItemPic, val code: String = "")

data class OrderFull(
    val order: SareeOrder, val customer: Customer?, val wholesaler: Wholesaler?, val payments: List<Payment>,
    val items: List<OrderItemFull>, val received: Int, val paidOut: Int, val state: OrderState,
) {
    val itemsPhrase: String get() = OrderRules.itemsPhrase(items.mapNotNull { it.saree?.name })
    val messageItems: List<Pair<String, Int>> get() = items.map { it.saree?.name.orEmpty() to it.item.quantity }
    val itemsShort: String get() = items.mapNotNull { r -> r.saree?.name?.let { if (r.item.quantity > 1) "$it x${r.item.quantity}" else it } }.joinToString(", ")
}

/** One edited price line: null leaves that price as it is. */
data class PriceEdit(val itemId: Long, val wholesale: Int?, val customer: Int?)

/** One cancelled order in a money list. [paidIn] and [paidOut] are what is on it now. */
data class MoneyListRow(val order: SareeOrder, val customerName: String, val sareeName: String, val wholesalerName: String, val paidIn: Int, val paidOut: Int)
data class MoneyListData(val advances: List<MoneyListRow>, val credits: List<MoneyListRow>, val toReview: List<MoneyListRow>)

/** The lines of one order as pictures: the ordered colour's photo, else the saree's main photo, marked as such. */
suspend fun AppDatabase.orderPics(orderId: Long): List<OrderPic> = orderItemDao().getForOrder(orderId).map { i ->
    val colorPhoto = sareeColorDao().get(i.sareeId).firstOrNull { it.colorName == i.colorName && it.photoPath.isNotBlank() }?.photoPath
    val saree = sareeDao().get(i.sareeId)
    OrderPic(
        saree?.name ?: "Saree removed", i.colorName, i.quantity,
        com.saayu.collection.domain.ItemPic.of(i.colorName, colorPhoto, sareePhotoDao().get(i.sareeId).firstOrNull()?.filePath),
        saree?.code.orEmpty(),
    )
}

/** Cart, checkout and every step of an order. The phone screens and the laptop view both call this. */
class OrderService(
    private val db: AppDatabase,
    private val cart: CartStore,
    private val ownerMobile: () -> String = { "" },
) {
    private val orders = db.orderDao()
    private val items = db.orderItemDao()
    private val payments = db.paymentDao()
    private val sarees = db.sareeDao()
    val money = MoneyService(db)

    suspend fun orderMoney(orderId: Long): OrderMoney = OrderMoney.of(orderId, db.orderDao().getAll(), db.paymentDao().getAll())

    /** The same three lists the phone shows, for the laptop. */
    suspend fun moneyLists(wholesalerId: Long): MoneyListData {
        val payments = db.paymentDao().getAll()
        val sarees = db.sareeDao().getAll(0).associateBy { it.id }
        val customers = db.customerDao().getAll().associateBy { it.id }
        val wholesalers = db.wholesalerDao().getAll().associateBy { it.id }
        val wholesalerOf = sarees.mapValues { it.value.wholesalerId }
        val m = com.saayu.collection.domain.Money.toSettle(db.orderDao().getAll(), payments, wholesalerOf, wholesalerId)
        fun row(o: SareeOrder) = MoneyListRow(
            o, customers[o.customerId]?.name.orEmpty(), sarees[o.sareeId]?.name.orEmpty(), wholesalers[wholesalerOf[o.sareeId]]?.name.orEmpty(),
            com.saayu.collection.domain.Money.sum(payments, o.id, PaymentDirection.IN),
            com.saayu.collection.domain.Money.sum(payments, o.id, PaymentDirection.OUT),
        )
        return MoneyListData(m.advances.map { row(it.order) }, m.credits.map { row(it.order) }, m.toReview.map { row(it) })
    }

    /** The sarees of one order with the photo that stands for each. */
    suspend fun orderPics(orderId: Long): List<OrderPic> = db.orderPics(orderId)

    // ------------------------------------------------------------------ cart

    suspend fun cartData(): CartData {
        val lines = cart.items()
        val colors = db.sareeColorDao().getAll()
        val covers = db.sareePhotoDao().getAll().groupBy { it.sareeId }.mapValues { e -> e.value.minWith(compareBy({ it.sortOrder }, { it.id })).filePath }
        val byId = sarees.getAll(0).associateBy { it.id }
        val data = lines.map { item ->
            val colorPhoto = colors.firstOrNull { it.sareeId == item.sareeId && it.colorName == item.colorName && it.photoPath.isNotBlank() }?.photoPath
            CartLineData(item, byId[item.sareeId], colorPhoto ?: covers[item.sareeId], com.saayu.collection.domain.ItemPic.of(item.colorName, colorPhoto, covers[item.sareeId]).mainOnly)
        }
        val wid = data.firstOrNull()?.saree?.wholesalerId
        val wholesaler = wid?.let { db.wholesalerDao().get(it) }
        return CartData(data, wid, wholesaler?.name.orEmpty(), wholesaler?.isArchived == true)
    }

    /** The colors of a saree with the photo that shows each (its own photo, else the cover). */
    suspend fun colorOptions(sareeId: Long): List<Pair<String, String?>> {
        val cover = db.sareePhotoDao().get(sareeId).firstOrNull()?.filePath
        return db.sareeColorDao().get(sareeId).groupBy { it.colorName }.map { (name, rows) -> name to (rows.firstOrNull { it.photoPath.isNotBlank() }?.photoPath ?: cover) }
    }

    suspend fun addToCart(sareeId: Long, color: String, quantity: Int, startNew: Boolean = false): AddResult? {
        val s = sarees.get(sareeId) ?: return null
        if (startNew) return cart.startNew(s, color, quantity)
        return cart.add(s, color, quantity)
    }

    suspend fun setCartQuantity(lineId: Long, quantity: Int) = cart.setQuantity(lineId, quantity)
    suspend fun setCartPrice(lineId: Long, price: Int) = cart.setPrice(lineId, price)
    suspend fun removeCartLine(lineId: Long) = cart.remove(lineId)
    suspend fun clearCart() = cart.clear()

    /** Places one order for each delivery address in the cart, with the full payment, and empties the cart. */
    suspend fun place(r: PlaceRequest): OrderResult = db.withTransaction {
        val cartItems = cart.items()
        val customer = db.customerDao().get(r.customerId)
        val addresses = db.addressDao().listFor(r.customerId).associateBy { it.id }
        val sareeMap = cartItems.associate { it.sareeId to sarees.get(it.sareeId) }
        val addressOf = cartItems.associate { it.id to (r.lineAddress[it.id] ?: r.addressId) }
        val dueNow = cartItems.groupBy { addressOf.getValue(it.id) }.mapValues { (address, group) ->
            group.sumOf { it.unitPrice * it.quantity } - r.advance[address].orEmpty().values.sum()
        }
        val perSource = r.advance.filterKeys { it in dueNow }.values.flatMap { it.entries }
            .groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        val error = when {
            cartItems.isEmpty() -> "Your cart is empty"
            customer == null -> "Choose the customer"
            addresses.isEmpty() -> "This customer has no delivery address. Add one first."
            addressOf.values.any { it !in addresses } -> "Choose the delivery address"
            cartItems.any { it.unitPrice <= 0 } -> "Enter the selling price of every saree"
            sareeMap.values.any { it == null } -> "A saree in your cart was deleted. Remove it and try again."
            cartItems.any { !sarees.isListed(it.sareeId) } -> "A saree in your cart is from an archived wholesaler. Remove it, or reactivate the wholesaler."
            r.advance.keys.any { it !in dueNow } || dueNow.values.any { it < 0 } -> "The advance is more than the order total. Choose it again."
            r.advance.values.any { use -> use.values.any { it <= 0 } } -> "Enter the advance to use"
            !r.paidConfirmed && dueNow.values.any { it > 0 } -> "Confirm that you received the full payment"
            else -> money.checkAdvance(customer.id, perSource)
        }
        if (error != null) return@withTransaction OrderResult.Invalid(error)
        val ids = mutableListOf<Long>()
        cartItems.groupBy { addressOf.getValue(it.id) }.forEach { (addressId, group) ->
            val first = group.first()
            val groupTotal = group.sumOf { it.unitPrice * it.quantity }
            val order = SareeOrder(
                customerId = customer!!.id, sareeId = first.sareeId, colorName = first.colorName, sellingPrice = groupTotal,
                wholesalePrice = group.sumOf { (sareeMap[it.sareeId]?.wholesalePrice ?: 0) * it.quantity },
            ).shippedTo(addresses.getValue(addressId), customer)
            val id = orders.insert(order)
            group.forEach { i ->
                items.insert(OrderItem(orderId = id, sareeId = i.sareeId, colorName = i.colorName, quantity = i.quantity, unitPrice = i.unitPrice, unitWholesalePrice = sareeMap[i.sareeId]?.wholesalePrice ?: 0))
            }
            r.advance[addressId].orEmpty().forEach { (source, amount) -> money.transfer(source, id, PaymentDirection.IN, amount) }
            val cash = dueNow.getValue(addressId)
            if (cash > 0) payments.insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = cash, method = r.method))
            ids += id
        }
        cart.clear()
        OrderResult.Ok(ids)
    }

    // ------------------------------------------------------------------ reading

    suspend fun list(): List<OrderListRow> {
        val now = System.currentTimeMillis()
        val pays = payments.getAll()
        val received = pays.filter { it.direction == PaymentDirection.IN }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        val paidOut = pays.filter { it.direction == PaymentDirection.OUT }.groupBy { it.orderId }.mapValues { e -> e.value.sumOf { it.amount } }
        val customers = db.customerDao().getAll().associateBy { it.id }
        val sareeMap = sarees.getAll(0).associateBy { it.id }
        val covers = db.sareePhotoDao().getAll().groupBy { it.sareeId }.mapValues { e -> e.value.minWith(compareBy({ it.sortOrder }, { it.id })).filePath }
        val lines = db.orderItemDao().getAll().groupBy { it.orderId }
        val colors = db.sareeColorDao().getAll()
        return orders.getAll().sortedWith(compareByDescending<SareeOrder> { it.orderedAt }.thenByDescending { it.id }).map { o ->
            val r = received[o.id] ?: 0
            val s = sareeMap[o.sareeId]
            val pic = com.saayu.collection.domain.ItemPic.forOrder(o, lines[o.id].orEmpty(), colors, covers[o.sareeId])
            OrderListRow(o, customers[o.customerId]?.name.orEmpty(), s?.name ?: "Saree removed", ((lines[o.id]?.size ?: 1) - 1).coerceAtLeast(0), pic.path, r, OrderRules.state(o, r, now, paidOut[o.id] ?: 0), s?.wholesalerId ?: 0,
                com.saayu.collection.domain.Money.held(o, pays.filter { it.orderId == o.id }, PaymentDirection.IN),
                com.saayu.collection.domain.Money.held(o, pays.filter { it.orderId == o.id }, PaymentDirection.OUT),
                pic.mainOnly)
        }
    }

    suspend fun full(id: Long): OrderFull? {
        val o = orders.get(id) ?: return null
        val pays = payments.forOrder(id)
        val received = OrderRules.received(o, pays)
        val paidOut = OrderRules.paidToWholesaler(o, pays)
        val firstSaree = sarees.get(o.sareeId)
        val itemRows = items.getForOrder(id).map { i ->
            val colorPhoto = db.sareeColorDao().get(i.sareeId).firstOrNull { it.colorName == i.colorName && it.photoPath.isNotBlank() }?.photoPath
            val pic = com.saayu.collection.domain.ItemPic.of(i.colorName, colorPhoto, db.sareePhotoDao().get(i.sareeId).firstOrNull()?.filePath)
            OrderItemFull(i, sarees.get(i.sareeId), pic.path, pic.mainOnly)
        }
        return OrderFull(o, db.customerDao().get(o.customerId), firstSaree?.let { db.wholesalerDao().get(it.wholesalerId) }, pays, itemRows, received, paidOut, OrderRules.state(o, received, System.currentTimeMillis(), paidOut))
    }

    // ------------------------------------------------------------------ messages

    /** The message of each saree in the order, then the delivery details, then the terms once, for a customer who decided to order. */
    suspend fun customerMessage(d: OrderFull, fields: CardFields = CardFields.ORDER_CUSTOMER): String {
        val template = CustomerMessage.normalize(db.appTextDao().get(AppText.TEMPLATE)?.value)
        val parts = d.items.mapNotNull { r ->
            val s = r.saree ?: return@mapNotNull null
            val colors = db.sareeColorDao().get(s.id).map { it.colorName }.distinct()
            CustomerMessage.render(template, s.name, s.code, r.item.unitPrice, colors, "", CustomerMessage.detailsOf(s.notes))
        }
        if (parts.isEmpty()) return ""
        val deliver = OrderRules.deliveryLines(d.order.delivery(d.customer), fields)
        val body = parts.joinToString("\n\n") + if (deliver.isEmpty()) "" else "\n\n*Deliver to*\n" + deliver.joinToString("\n")
        return CustomerMessage.withTerms(body, db.appTextDao().get(AppText.TERMS)?.value.orEmpty())
    }

    private fun lines(d: OrderFull) = d.items.map { OrderRules.Line(it.saree?.name.orEmpty(), it.saree?.code.orEmpty(), it.item.colorName, it.item.quantity, it.item.unitWholesalePrice) }

    fun wholesalerMessage(d: OrderFull, fields: CardFields = CardFields.ORDER_WHOLESALER): String =
        OrderRules.wholesalerMessage(lines(d), d.order.delivery(d.customer), fields, ownerMobile())

    fun wholesalerReminder(d: OrderFull, fields: CardFields = CardFields.ORDER_WHOLESALER, sentOn: String? = null): String =
        OrderRules.wholesalerReminder(lines(d), d.order.delivery(d.customer), fields, ownerMobile(), sentOn)

    fun paymentReminder(d: OrderFull): String = OrderRules.reminderMessage(d.customer?.name.orEmpty(), d.itemsPhrase, OrderRules.remaining(d.order.sellingPrice, d.received))

    fun shippedMessage(d: OrderFull, courier: String, tracking: String, expected: String): String =
        OrderRules.shippedMessage(d.customer?.name.orEmpty(), d.messageItems, courier, tracking, expected)

    fun claimMessage(d: OrderFull): String =
        "Hi, there is a problem with an order.\nOrder #${d.order.id}: ${d.itemsShort}\nCustomer: ${d.customer?.name.orEmpty()}\nIssue: ${d.order.issueNote}\nI will share the unboxing video."

    // ------------------------------------------------------------------ steps

    private suspend fun step(id: Long, block: suspend (SareeOrder) -> OrderResult): OrderResult = db.withTransaction {
        val o = orders.get(id) ?: return@withTransaction OrderResult.Invalid("Order not found")
        block(o)
    }

    private val changed = OrderResult.Invalid("This order has changed. Reload the page and try again.")

    /** Cash received, and any advance the person chose to use (source order id to rupees). */
    suspend fun recordPayment(id: Long, amount: Int, method: PayMethod, note: String, advance: Map<Long, Int> = emptyMap()): OrderResult = step(id) { o ->
        val remaining = OrderRules.remaining(o.sellingPrice, payments.totalReceived(id))
        val used = advance.values.sum()
        val refused = if (advance.isEmpty()) null else money.checkAdvance(o.customerId, advance)
        when {
            o.status == OrderStatus.CANCELLED -> OrderResult.Invalid("This order was cancelled")
            amount < 0 || (amount == 0 && used == 0) -> OrderResult.Invalid("Enter the amount received")
            amount + used > remaining -> OrderResult.Invalid("That is more than the remaining ${com.saayu.collection.domain.Pricing.rupees(remaining)}")
            refused != null -> OrderResult.Invalid(refused)
            else -> {
                advance.forEach { (source, a) -> money.transfer(source, id, PaymentDirection.IN, a) }
                if (amount > 0) payments.insert(Payment(orderId = id, direction = PaymentDirection.IN, amount = amount, method = method, note = note.trim()))
                OrderResult.Ok()
            }
        }
    }

    /** Marks the order as sent. Refused unless the customer has paid in full. */
    suspend fun markSent(id: Long): OrderResult = step(id) { o ->
        if (!OrderRules.canSendToWholesaler(o, payments.totalReceived(id))) return@step changed
        orders.update(o.copy(status = OrderStatus.SENT_TO_WHOLESALER, sentToWholesalerAt = System.currentTimeMillis(), expectedAt = null))
        OrderResult.Ok()
    }

    suspend fun confirm(id: Long): OrderResult = step(id) { o ->
        if (!OrderRules.canConfirm(o)) return@step changed
        orders.update(o.copy(status = OrderStatus.CONFIRMED)); OrderResult.Ok()
    }

    suspend fun cancel(id: Long, reason: String = com.saayu.collection.domain.Money.CUSTOMER_CANCELLED): OrderResult = money.cancel(id, reason)

    /** Puts a cancelled order away from the order list, or brings it back. Only cancelled orders without money can be archived. */
    suspend fun setArchived(id: Long, archived: Boolean): OrderResult = step(id) { o ->
        if (o.status != OrderStatus.CANCELLED || (o.archivedAt != null) == archived) return@step changed
        if (archived) money.archiveBlocker(o)?.let { return@step OrderResult.Invalid(it) }
        orders.update(o.copy(archivedAt = if (archived) System.currentTimeMillis() else null)); OrderResult.Ok()
    }

    suspend fun markDelivered(id: Long): OrderResult = step(id) { o ->
        if (o.status != OrderStatus.SHIPPED) return@step changed
        orders.update(o.copy(status = OrderStatus.DELIVERED, deliveredAt = System.currentTimeMillis())); OrderResult.Ok()
    }

    suspend fun reportIssue(id: Long, note: String): OrderResult = step(id) { o ->
        if (note.isBlank()) return@step OrderResult.Invalid("Describe the problem")
        if (o.status == OrderStatus.CANCELLED) return@step changed
        orders.update(o.copy(issueNote = note.trim())); OrderResult.Ok()
    }

    suspend fun resolveIssue(id: Long): OrderResult = step(id) { o -> orders.update(o.copy(issueNote = "")); OrderResult.Ok() }

    suspend fun ship(id: Long, courier: String, tracking: String): OrderResult = step(id) { o ->
        val c = courier.trim()
        val t = tracking.trim()
        OrderRules.shippingError(c, t)?.let { return@step OrderResult.Invalid(it) }
        if (!OrderRules.canShip(o, payments.totalPaidOut(id))) return@step changed
        val days = sarees.get(o.sareeId)?.let { db.wholesalerDao().get(it.wholesalerId) }?.deliveryDays ?: 6
        val now = System.currentTimeMillis()
        orders.update(o.copy(status = OrderStatus.SHIPPED, courier = c, trackingNumber = t, shippedAt = now, expectedAt = OrderRules.expectedAt(now, days)))
        OrderResult.Ok()
    }

    /** Pays the wholesaler what is due on one order: any credit the person chose, and cash for the rest. */
    suspend fun payWholesaler(id: Long, method: PayMethod, note: String, credit: Map<Long, Int> = emptyMap()): OrderResult = step(id) { o ->
        val paidOut = payments.totalPaidOut(id)
        val due = OrderRules.wholesalerDue(o, paidOut)
        if (!OrderRules.canPayWholesaler(o, paidOut) || due <= 0) return@step changed
        val used = credit.values.sum()
        if (used > due) return@step OrderResult.Invalid("The credit is more than what is due")
        if (credit.isNotEmpty()) money.checkCredit(money.wholesalerOf(o), credit)?.let { return@step OrderResult.Invalid(it) }
        credit.forEach { (source, a) -> money.transfer(source, id, PaymentDirection.OUT, a) }
        if (due > used) payments.insert(Payment(orderId = id, direction = PaymentDirection.OUT, amount = due - used, method = method, note = note.trim()))
        OrderResult.Ok()
    }

    /** Saves new prices. With [confirm] the order also becomes Confirmed by the wholesaler. */
    suspend fun editPrices(id: Long, edits: List<PriceEdit>, changeCustomer: Boolean, confirm: Boolean): OrderResult = step(id) { o ->
        val paidOut = payments.totalPaidOut(id)
        if (!OrderRules.canEditPrices(o)) return@step OrderResult.Invalid("This order can no longer be edited")
        val editWholesale = OrderRules.canEditWholesalerPrice(o, paidOut)
        val stored = items.getForOrder(id)
        val byId = edits.associateBy { it.itemId }
        if (stored.any { i -> byId[i.id]?.let { (editWholesale && it.wholesale != null && it.wholesale <= 0) || (changeCustomer && it.customer != null && it.customer <= 0) } ?: false }) {
            return@step OrderResult.Invalid("Enter a price for every saree")
        }
        val updated = stored.map { i ->
            val e = byId[i.id] ?: return@map i
            i.copy(
                unitWholesalePrice = if (editWholesale) e.wholesale ?: i.unitWholesalePrice else i.unitWholesalePrice,
                unitPrice = if (changeCustomer) e.customer ?: i.unitPrice else i.unitPrice,
            )
        }
        updated.forEach { items.update(it) }
        orders.update(o.copy(
            sellingPrice = updated.sumOf { it.unitPrice * it.quantity }, wholesalePrice = updated.sumOf { it.unitWholesalePrice * it.quantity },
            status = if (confirm && OrderRules.canConfirm(o)) OrderStatus.CONFIRMED else o.status,
        ))
        OrderResult.Ok()
    }

    suspend fun changeAddress(id: Long, addressId: Long): OrderResult = step(id) { o ->
        val a = db.addressDao().get(addressId)?.takeIf { it.customerId == o.customerId && !it.hidden } ?: return@step OrderResult.Invalid("Address not found")
        if (!OrderRules.canChangeAddress(o)) return@step changed
        orders.update(o.shippedTo(a, db.customerDao().get(o.customerId))); OrderResult.Ok()
    }
}
