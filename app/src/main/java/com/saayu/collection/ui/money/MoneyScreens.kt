package com.saayu.collection.ui.money

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.data.OrderResult
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.ReviewAnswer
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.domain.Money
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.FormSheet
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.PlumDark
import com.saayu.collection.ui.MainPhotoNote
import com.saayu.collection.ui.SareeThumb
import com.saayu.collection.ui.orderPics
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One cancelled order in a money list. [paidIn] and [paidOut] are what is on it now. */
data class MoneyRowData(val order: SareeOrder, val customer: String, val saree: String, val wholesaler: String, val paidIn: Int, val paidOut: Int)

data class MoneyLists(
    val advances: List<MoneyRowData> = emptyList(), val credits: List<MoneyRowData> = emptyList(), val toReview: List<MoneyRowData> = emptyList(),
    val filter: String? = null,
)

class MoneyViewModel(private val c: AppContainer) : ViewModel() {
    val lists = combine(
        c.orders.observeAll(), combine(c.payments.observeAll(), c.holds.observeAll()) { p, h -> p to h }, c.sarees.observe(0), c.customers.observeAll(),
        combine(c.wholesalers.observeAll(), c.settings.currentWholesalerId) { w, id -> w to id },
    ) { orders, (payments, holds), sarees, customers, (wholesalers, current) ->
        val byId = sarees.associateBy { it.id }
        val wholesalerOf = sarees.associate { it.id to it.wholesalerId }
        val money = Money.toSettle(orders, payments, wholesalerOf, current, holds)
        val advanceOf = money.advances.associate { it.order.id to it.amount }
        fun row(o: SareeOrder) = MoneyRowData(
            o, customers.firstOrNull { it.id == o.customerId }?.name.orEmpty(), byId[o.sareeId]?.name.orEmpty(),
            wholesalers.firstOrNull { it.id == wholesalerOf[o.sareeId] }?.name.orEmpty(),
            advanceOf[o.id] ?: Money.sum(payments, o.id, com.saayu.collection.data.PaymentDirection.IN),
            Money.sum(payments, o.id, com.saayu.collection.data.PaymentDirection.OUT),
        )
        MoneyLists(
            money.advances.map { row(it.order) }, money.credits.map { row(it.order) }, money.toReview.map { row(it) },
            wholesalers.firstOrNull { it.id == current }?.name,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MoneyLists())

    var error by mutableStateOf<String?>(null)

    fun review(orderId: Long, customer: ReviewAnswer?, wholesaler: ReviewAnswer?, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val r = c.orderService.money.review(orderId, customer, wholesaler)) {
                is OrderResult.Invalid -> error = r.message
                is OrderResult.Ok -> onDone()
            }
        }
    }
}

/** Customer advances or wholesaler credits, each with the order it sits on; the actions are on that order. */
@Composable
fun MoneyListScreen(credits: Boolean, onBack: () -> Unit, onOpenOrder: (Long) -> Unit) {
    val vm = appViewModel(key = "money") { MoneyViewModel(it) }
    val lists by vm.lists.collectAsStateWithLifecycle()
    val rows = if (credits) lists.credits else lists.advances
    Scaffold(topBar = { BackTopBar(if (credits) "Supplier credits" else "Customer advances", onBack) }) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lists.filter?.let { Text("$it only", color = Muted, fontSize = 13.sp) }
            if (rows.isEmpty()) Text("Nothing held.", color = Muted)
            val (cancelled, live) = rows.partition { it.order.status == com.saayu.collection.data.OrderStatus.CANCELLED }
            if (!credits && live.isNotEmpty()) {
                Text(
                    "${rows.size} order${if (rows.size == 1) "" else "s"}: ${Pricing.rupees(cancelled.sumOf { it.paidIn })} cancelled + ${Pricing.rupees(live.sumOf { it.paidIn })} active = ${Pricing.rupees(rows.sumOf { it.paidIn })}",
                    fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                )
            }
            rows.forEach { r ->
                MoneyCard(onClick = { onOpenOrder(r.order.id) }) {
                    OrderRow(r.order.id, if (credits) r.wholesaler else r.customer, Pricing.rupees(if (credits) r.paidOut else r.paidIn)) {
                        Text(r.saree, fontSize = 13.sp)
                        val kind = if (credits) "" else if (r.order.status == com.saayu.collection.data.OrderStatus.CANCELLED) " \u00B7 cancelled" else " \u00B7 active order"
                        Text("Order #${r.order.id} \u00B7 ${if (credits) r.customer else r.wholesaler}$kind", color = Muted, fontSize = 12.sp)
                    }
                }
            }
            Text(
                if (credits) "A credit can be used when paying the same supplier." else "An advance can be used on the same customer's next order.",
                color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 16.dp),
            )
        }
    }
}

/** One order in a money list: its saree on the left, who and how much beside it. */
@Composable
private fun OrderRow(orderId: Long, title: String, amount: String?, details: @Composable () -> Unit) {
    val pics = orderPics(orderId)
    // With little width for the text, the amount goes under the name.
    val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / androidx.compose.ui.platform.LocalDensity.current.fontScale < 300f
    val money: @Composable () -> Unit = { if (amount != null) Text(amount, fontWeight = FontWeight.Bold, color = PlumDark, maxLines = 1) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SareeThumb(pics.firstOrNull()?.pic?.path, pics.sumOf { it.quantity }, width = 48)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                if (!narrow) money()
            }
            if (narrow) money()
            details()
            MainPhotoNote(pics.firstOrNull()?.pic?.mainOnly == true)
        }
    }
}

/** Orders cancelled before money was tracked. Their money counts only after both sides are answered. */
@Composable
fun ReviewScreen(onBack: () -> Unit, onOpenOrder: (Long) -> Unit) {
    val vm = appViewModel(key = "money") { MoneyViewModel(it) }
    val lists by vm.lists.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<MoneyRowData?>(null) }
    Scaffold(topBar = { BackTopBar("Review old orders", onBack) }) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Nothing is assumed or refunded for you.", color = Muted, fontSize = 13.sp)
            lists.filter?.let { Text("$it only", color = Muted, fontSize = 13.sp) }
            if (lists.toReview.isEmpty()) Text("Nothing left to review.", color = Muted)
            lists.toReview.forEach { r ->
                MoneyCard(onClick = { vm.error = null; open = r }) {
                    OrderRow(r.order.id, r.customer, amount = null) {
                        Text(r.saree, fontSize = 13.sp)
                        Text("Order #${r.order.id} \u00B7 cancelled${if (r.order.archivedAt != null) ", archived" else ""}", color = Muted, fontSize = 12.sp)
                        Text("Customer paid ${Pricing.rupees(r.paidIn)} \u00B7 You paid ${Pricing.rupees(r.paidOut)}", color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    open?.let { r -> ReviewSheet(r, vm.error, onDismiss = { open = null }, onOpenOrder = { open = null; onOpenOrder(r.order.id) }) { c, w -> vm.review(r.order.id, c, w) { open = null } } }
}

/** What was picked for one side; [refund] is only read when [choice] is Refunded. */
private data class Side(val choice: Int = -1, val amount: String = "", val method: PayMethod = PayMethod.UPI) {
    fun answer(): ReviewAnswer? = when (choice) {
        0 -> ReviewAnswer.Held
        1 -> ReviewAnswer.Refunded(amount.toIntOrNull() ?: 0, method)
        2 -> ReviewAnswer.Later
        else -> null
    }
}

@Composable
private fun ReviewSheet(r: MoneyRowData, error: String?, onDismiss: () -> Unit, onOpenOrder: () -> Unit, onSave: (ReviewAnswer?, ReviewAnswer?) -> Unit) {
    var customer by remember { mutableStateOf(Side()) }
    var wholesaler by remember { mutableStateOf(Side()) }
    fun ok(side: Side, paid: Int) = paid <= 0 || side.choice == 0 || side.choice == 2 || (side.choice == 1 && (side.amount.toIntOrNull() ?: 0) in 1..paid)
    FormSheet(
        "Order #${r.order.id}: what happened?", "Save", onButton = { onSave(customer.answer(), wholesaler.answer()) }, onDismiss = onDismiss,
        enabled = ok(customer, r.paidIn) && ok(wholesaler, r.paidOut),
    ) {
        orderPics(r.order.id).forEach { p -> SareeLine(p.pic.path, p.pic.mainOnly, p.name, listOfNotNull(p.color.ifBlank { null }, "\u00D7 ${p.quantity}").joinToString(" ")) }
        androidx.compose.material3.TextButton(onClick = onOpenOrder) { Text("Open the order") }
        if (r.paidIn > 0) SideChoice("Customer paid ${Pricing.rupees(r.paidIn)}", customer) { customer = it }
        if (r.paidOut > 0) SideChoice("You paid the supplier ${Pricing.rupees(r.paidOut)}", wholesaler) { wholesaler = it }
        Text("Money already adjusted against something else? Choose Review later.", color = Muted, fontSize = 12.sp)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SideChoice(title: String, side: Side, onChange: (Side) -> Unit) {
    Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    RadioRow("Still held", "Counts as a balance", side.choice == 0) { onChange(side.copy(choice = 0)) }
    RadioRow("Already refunded", "Enter the amount and method", side.choice == 1) { onChange(side.copy(choice = 1)) }
    if (side.choice == 1) {
        Field("Amount refunded", side.amount, { onChange(side.copy(amount = digitsOnly(it).take(7))) }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PayMethod.entries.forEach { m ->
                androidx.compose.material3.FilterChip(side.method == m, { onChange(side.copy(method = m)) }, { Text(com.saayu.collection.ui.orders.methodLabel(m)) })
            }
        }
    }
    RadioRow("Review later", "Nothing changes", side.choice == 2) { onChange(side.copy(choice = 2)) }
}
