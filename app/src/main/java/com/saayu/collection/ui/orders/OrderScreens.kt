package com.saayu.collection.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import kotlinx.coroutines.launch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.OrderStatus
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.delivery
import com.saayu.collection.domain.OrderState
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.StatusPill
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Amber
import com.saayu.collection.ui.theme.AmberSoft
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.GreenSoft
import com.saayu.collection.ui.theme.Grey
import com.saayu.collection.ui.theme.GreySoft
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Red = Color(0xFF9B1C1C)
private val RedSoft = Color(0xFFFBE4E1)

fun formatDay(millis: Long): String = SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(millis))

@Composable
fun OrderStatePill(state: OrderState) {
    when (state) {
        OrderState.BALANCE_DUE, OrderState.TO_SEND, OrderState.READY_TO_SHIP -> StatusPill(state.label, AmberSoft, Amber)
        OrderState.SENT, OrderState.CONFIRMED, OrderState.SHIPPED, OrderState.DELIVERED -> StatusPill(state.label, GreenSoft, Green)
        OrderState.DELAYED, OrderState.ISSUE -> StatusPill(state.label, RedSoft, Red)
        OrderState.CANCELLED -> StatusPill(state.label, GreySoft, Grey)
    }
}

@Composable
fun OrderThumb(cover: String?, letter: String, size: Int) {
    val shape = RoundedCornerShape(12.dp)
    if (cover != null) {
        PhotoImage(cover, Modifier.size(size.dp).clip(shape), maxSide = 300)
    } else {
        Box(Modifier.size(size.dp).clip(shape).background(Blush), contentAlignment = Alignment.Center) {
            Text(letter.take(1).uppercase(), color = Plum, fontWeight = FontWeight.Bold, fontSize = (size / 3).sp)
        }
    }
}

/** The Orders tab: filters and a list of orders. */
@Composable
fun OrdersScreen(onNewOrder: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = appViewModel { OrdersViewModel(it) }
    val orders by vm.orders.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()

    // The tab bar scaffold already pads for the system bars.
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0)) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Orders", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    FilledIconButton(onClick = onNewOrder) { Icon(Icons.Filled.Add, contentDescription = "New order") }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OrderFilter.entries.toList()) { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { vm.setFilter(f) },
                            label = { Text("${f.label} ${counts[f] ?: 0}") },
                        )
                    }
                }
            }
            if (orders.isEmpty()) {
                item {
                    Text(
                        if ((counts[OrderFilter.ALL] ?: 0) == 0) "No orders yet. Tap + when a customer orders a saree."
                        else "No orders here.",
                        color = Muted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(orders, key = { it.order.id }) { row -> OrderCard(row) { onOpen(row.order.id) } }
        }
    }
}

@Composable
private fun OrderCard(row: OrderRow, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            OrderThumb(row.cover, row.saree?.name ?: "?", 64)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.customer?.name ?: "Customer", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                Text(listOfNotNull(row.saree?.name, if (row.extraItems > 0) "+${row.extraItems} more" else row.saree?.code?.ifBlank { null }).joinToString(" \u00B7 "), color = Muted, fontSize = 13.sp, maxLines = 1)
                Text("${Pricing.rupees(row.order.sellingPrice)} \u00B7 paid ${Pricing.rupees(row.received)}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            OrderStatePill(row.state)
        }
    }
}

@Composable
private fun Banner(text: String, background: Color, content: Color) {
    Text(
        text,
        color = content,
        modifier = Modifier.fillMaxWidth().background(background, RoundedCornerShape(16.dp)).padding(16.dp),
    )
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier, strong: Boolean = false) {
    Column(modifier) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = if (strong) PlumDark else MaterialTheme.colorScheme.onSurface)
    }
}

private data class Step(val title: String, val note: String, val done: Boolean, val active: Boolean = false)

@Composable
private fun Timeline(steps: List<Step>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            steps.forEach { s ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(if (s.done) Plum else Color.Transparent, CircleShape)
                            .border(2.dp, if (s.done || s.active) Plum else MaterialTheme.colorScheme.outlineVariant, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (s.done) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Column {
                        Text(s.title, fontWeight = FontWeight.Bold, color = if (s.done || s.active) MaterialTheme.colorScheme.onSurface else Muted)
                        Text(s.note, color = Muted, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun timeline(d: OrderDetail): List<Step> {
    val o = d.order
    val paidFull = OrderRules.isPaidInFull(o.sellingPrice, d.received)
    val sent = o.sentToWholesalerAt != null
    val shipped = o.shippedAt != null
    val delivered = o.deliveredAt != null
    val lastPay = d.payments.lastOrNull { it.direction == com.saayu.collection.data.PaymentDirection.IN }
    return buildList {
        add(Step("Order placed", formatDay(o.orderedAt), true))
        add(
            Step(
                if (paidFull) "Payment received" else "Payment",
                if (paidFull && lastPay != null) "${Pricing.rupees(d.received)} \u00B7 ${formatDay(lastPay.paidAt)}"
                else "Waiting for ${Pricing.rupees(OrderRules.remaining(o.sellingPrice, d.received))}",
                paidFull,
                active = !paidFull,
            ),
        )
        add(Step("Sent to wholesaler", if (sent) formatDay(o.sentToWholesalerAt!!) else if (paidFull) "Ready to send" else "Locked until fully paid", sent, active = paidFull && !sent))
        val confirmed = o.status in setOf(OrderStatus.CONFIRMED, OrderStatus.SHIPPED, OrderStatus.DELIVERED)
        add(Step("Wholesaler confirmed", if (confirmed) "Confirmed" else "Waiting for the wholesaler", confirmed, active = sent && !confirmed))
        val paidWholesaler = confirmed && d.paidToWholesaler >= o.wholesalePrice
        add(Step("Paid to wholesaler", if (paidWholesaler) Pricing.rupees(d.paidToWholesaler) else if (confirmed) "Pay ${Pricing.rupees(OrderRules.wholesalerDue(o, d.paidToWholesaler))}" else "After the wholesaler confirms", paidWholesaler, active = confirmed && !paidWholesaler && !shipped))
        add(
            Step(
                "Shipped",
                if (shipped) "${formatDay(o.shippedAt!!)} \u00B7 ${o.courier} \u00B7 ${o.trackingNumber}" else "Courier and tracking number",
                shipped,
                active = paidWholesaler && !shipped,
            ),
        )
        add(Step("Delivered", if (delivered) formatDay(o.deliveredAt!!) else o.expectedAt?.let { "Expected by ${formatDay(it)}" } ?: "Mark when it arrives", delivered, active = shipped && !delivered))
    }
}

@Composable
fun OrderDetailScreen(
    orderId: Long,
    onBack: () -> Unit,
    onRecordPayment: (Long) -> Unit,
    onSend: (Long) -> Unit,
    onShip: (Long) -> Unit,
    onInvoice: (Long) -> Unit = {},
    onEditPrices: (Long, Boolean) -> Unit = { _, _ -> },
    onPayWholesaler: (Long) -> Unit = {},
) {
    val vm = appViewModel(key = "order-$orderId") { OrderDetailViewModel(it, orderId) }
    val detail by vm.detail.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var confirmCancel by remember { mutableStateOf(false) }
    var reportIssue by remember { mutableStateOf(false) }
    var showCards by remember { mutableStateOf(false) }
    var pickAddress by remember { mutableStateOf(false) }
    val d = detail
    if (showCards && d != null) {
        OrderCardsSheet(
            title = "Order cards for the customer", key = "order_customer", default = com.saayu.collection.domain.CardFields.ORDER_CUSTOMER,
            buttonText = "Send to customer", onDismiss = { showCards = false },
            onSend = { fields ->
                showCards = false
                scope.launch {
                    val cards = vm.cards(context, d, fields)
                    val text = "Hi ${d.customer?.name.orEmpty()}, your order is confirmed. Please check the details on each card and tell me if anything is wrong."
                    com.saayu.collection.ui.sarees.shareCardsToWhatsApp(
                        context, cards, text, d.customer?.mobile.orEmpty(),
                        "Message copied. Paste it in the chat if it does not appear",
                    )
                }
            },
        )
    }

    Scaffold(
        topBar = { BackTopBar("Order #$orderId", onBack) },
        bottomBar = {
            if (d != null) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrderActions(
                        d,
                        onRecordPayment = { onRecordPayment(orderId) },
                        onSend = { onSend(orderId) },
                        onShip = { onShip(orderId) },
                        onConfirm = vm::confirm,
                        onConfirmNewPrice = { onEditPrices(orderId, true) },
                        onPayWholesaler = { onPayWholesaler(orderId) },
                        onEditPrices = { onEditPrices(orderId, false) },
                        onReminder = {
                            val text = OrderRules.reminderMessage(d.customer?.name.orEmpty(), d.itemsPhrase, OrderRules.remaining(d.order.sellingPrice, d.received))
                            openWhatsApp(context, d.customer?.mobile.orEmpty(), text)
                        },
                        onCancel = { confirmCancel = true },
                        onDelivered = vm::markDelivered,
                        onReportIssue = { reportIssue = true },
                        onClaim = {
                            val text = "Hi, there is a problem with an order.\nOrder #${d.order.id}: ${d.itemsShort}\nCustomer: ${d.customer?.name.orEmpty()}\nIssue: ${d.order.issueNote}\nI will share the unboxing video."
                            openWhatsApp(context, d.wholesaler?.whatsappNumber.orEmpty(), text)
                        },
                        onResolve = vm::resolveIssue,
                        onCopyTracking = {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Tracking number", d.order.trackingNumber))
                            android.widget.Toast.makeText(context, "Tracking number copied", android.widget.Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        },
    ) { padding ->
        if (d == null) {
            Box(Modifier.padding(padding).fillMaxWidth().padding(24.dp)) { Text("Order not found", color = Muted) }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f))
                OrderStatePill(d.state)
            }
            stateBanner(d)?.let { (text, bg, fg) -> Banner(text, bg, fg) }
            if (d.order.status != OrderStatus.CANCELLED && d.state != OrderState.BALANCE_DUE) {
                val diff = d.received - d.order.sellingPrice
                if (diff < 0) Banner("The customer owes ${Pricing.rupees(-diff)} more after the price change.", AmberSoft, Amber)
                if (diff > 0) Banner("Refund due: ${Pricing.rupees(diff)} to the customer after the price change.", AmberSoft, Amber)
            }
            if (d.order.status != com.saayu.collection.data.OrderStatus.CANCELLED) {
                OutlinedButton(
                    onClick = { showCards = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Send order cards to customer") }
                OutlinedButton(
                    onClick = { scope.launch { openWhatsApp(context, d.customer?.mobile.orEmpty(), vm.messageWithTerms(d)) } },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Send details + terms to customer") }
                OutlinedButton(onClick = { onInvoice(orderId) }, modifier = Modifier.fillMaxWidth()) { Text("Invoice") }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(d.customer?.name ?: "Customer", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        listOfNotNull(d.customer?.mobile?.ifBlank { null }, d.wholesaler?.name).joinToString(" \u00B7 "),
                        color = Muted, fontSize = 13.sp,
                    )
                }
            }
            val delivery = d.order.delivery(d.customer)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (delivery.label.isBlank()) "Deliver to" else "Deliver to \u00B7 ${delivery.label}", color = Muted, fontSize = 13.sp)
                        Text(listOf(delivery.name, delivery.mobile).filter { it.isNotBlank() }.joinToString(" \u00B7 "), fontWeight = FontWeight.SemiBold)
                        Text(delivery.address.ifBlank { "No address on this order" })
                        if (!OrderRules.canChangeAddress(d.order)) Text("Locked: the order has shipped", color = Muted, fontSize = 12.sp)
                    }
                    if (OrderRules.canChangeAddress(d.order)) {
                        Text("Change", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { pickAddress = true })
                    }
                }
            }
            if (pickAddress) {
                val options by vm.addresses.collectAsStateWithLifecycle()
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { pickAddress = false },
                    title = { Text("Deliver this order to") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (options.isEmpty()) Text("This customer has no saved address. Add one on the customer page.", color = Muted)
                            options.forEach { a ->
                                Column(Modifier.fillMaxWidth().clickable { vm.changeAddress(a); pickAddress = false }.padding(vertical = 4.dp)) {
                                    Text(a.label + if (a.id == d.order.addressId) "  (current)" else "", fontWeight = FontWeight.SemiBold)
                                    Text(a.text, color = Muted, fontSize = 13.sp)
                                }
                            }
                            if (d.order.status != OrderStatus.PLACED) Text("If you already sent this order to the wholesaler, tell them about the new address.", color = Muted, fontSize = 12.sp)
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { pickAddress = false }) { Text("Close") } },
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    d.items.forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            OrderThumb(r.cover, r.saree?.name ?: "?", 56)
                            Column(Modifier.weight(1f)) {
                                Text(r.saree?.name ?: "Saree", fontWeight = FontWeight.SemiBold)
                                Text(listOfNotNull(r.saree?.code?.ifBlank { null }, r.item.colorName.ifBlank { null }).joinToString(" \u00B7 "), color = Muted, fontSize = 13.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Pricing.rupees(r.item.unitPrice * r.item.quantity), fontWeight = FontWeight.SemiBold)
                                if (r.item.quantity > 1) Text("${r.item.quantity} \u00D7 ${Pricing.rupees(r.item.unitPrice)}", color = Muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(16.dp)) {
                    if (d.order.status == OrderStatus.PLACED && d.state != OrderState.TO_SEND) {
                        StatCell("Order total", Pricing.rupees(d.order.sellingPrice), Modifier.weight(1f))
                        StatCell("Received", Pricing.rupees(d.received), Modifier.weight(1f))
                        StatCell("Remaining", Pricing.rupees(OrderRules.remaining(d.order.sellingPrice, d.received)), Modifier.weight(1f), strong = true)
                    } else {
                        StatCell("Customer paid", Pricing.rupees(d.received), Modifier.weight(1f))
                        StatCell("Wholesaler paid", Pricing.rupees(d.payments.filter { it.direction == com.saayu.collection.data.PaymentDirection.OUT }.sumOf { it.amount }), Modifier.weight(1f))
                        StatCell("Profit", Pricing.rupees(d.order.sellingPrice - d.order.wholesalePrice), Modifier.weight(1f), strong = true)
                    }
                }
            }
            Timeline(timeline(d))
            if (d.order.issueNote.isNotBlank()) Text("Issue: ${d.order.issueNote}", color = Red, fontWeight = FontWeight.SemiBold)
        }
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Cancel this order?") },
            text = { Text("Payments already received stay on record. Refund the customer yourself if needed.") },
            confirmButton = { TextButton(onClick = { confirmCancel = false; vm.cancel() }) { Text("Cancel order") } },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep order") } },
        )
    }
    if (reportIssue) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportIssue = false },
            title = { Text("What is the problem?") },
            text = { Field("For example: torn border", note, { note = it }, singleLine = false, minLines = 3) },
            confirmButton = { TextButton(enabled = note.isNotBlank(), onClick = { reportIssue = false; vm.reportIssue(note) }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { reportIssue = false }) { Text("Cancel") } },
        )
    }
}

private fun stateBanner(d: OrderDetail): Triple<String, Color, Color>? {
    val o = d.order
    val soft = Color(0xFFF4EEF1)
    return when (d.state) {
        OrderState.BALANCE_DUE -> Triple(
            "The full payment has not been received. Do not send to the wholesaler until it is paid in full.",
            AmberSoft, Amber,
        )
        OrderState.TO_SEND -> Triple("Paid in full. Send the order to the wholesaler.", GreenSoft, Green)
        OrderState.SENT -> Triple("Sent to the wholesaler. Tap \"Wholesaler confirmed\" when it says it can ship.", soft, MaterialTheme_onSurface)
        OrderState.CONFIRMED -> Triple("The wholesaler confirmed. Pay ${Pricing.rupees(OrderRules.wholesalerDue(o, d.paidToWholesaler))} to the wholesaler so it can ship.", AmberSoft, Amber)
        OrderState.READY_TO_SHIP -> Triple("Paid to the wholesaler. Add the courier and tracking number when it ships.", soft, MaterialTheme_onSurface)
        OrderState.SHIPPED -> Triple("In transit${o.expectedAt?.let { ". Expected by ${formatDay(it)}" } ?: ""}. Mark delivered when the customer confirms.", soft, MaterialTheme_onSurface)
        OrderState.DELAYED -> Triple("Late. It was expected by ${o.expectedAt?.let { formatDay(it) }}. Ask the wholesaler or courier for an update.", RedSoft, Red)
        OrderState.ISSUE -> Triple(o.issueNote, RedSoft, Red)
        OrderState.CANCELLED -> Triple("This order was cancelled.", GreySoft, Grey)
        OrderState.DELIVERED -> Triple("Delivered${o.deliveredAt?.let { " on ${formatDay(it)}" } ?: ""}.", GreenSoft, Green)
    }
}

private val MaterialTheme_onSurface = Color(0xFF2A1B24)

@Composable
private fun OrderActions(
    d: OrderDetail,
    onRecordPayment: () -> Unit,
    onSend: () -> Unit,
    onShip: () -> Unit,
    onConfirm: () -> Unit,
    onConfirmNewPrice: () -> Unit,
    onPayWholesaler: () -> Unit,
    onEditPrices: () -> Unit,
    onReminder: () -> Unit,
    onCancel: () -> Unit,
    onDelivered: () -> Unit,
    onReportIssue: () -> Unit,
    onClaim: () -> Unit,
    onResolve: () -> Unit,
    onCopyTracking: () -> Unit,
) {
    @Composable fun primary(text: String, onClick: () -> Unit) =
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(text, fontWeight = FontWeight.SemiBold) }
    @Composable fun secondary(text: String, onClick: () -> Unit) =
        OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(text, fontWeight = FontWeight.SemiBold) }
    @Composable fun quiet(text: String, onClick: () -> Unit) =
        TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text, color = Muted) }

    when (d.state) {
        OrderState.BALANCE_DUE -> {
            primary("Record payment", onRecordPayment)
            secondary("Send payment reminder", onReminder)
            quiet("Cancel order", onCancel)
        }
        OrderState.TO_SEND -> {
            primary("Send to wholesaler", onSend)
            secondary("Edit prices", onEditPrices)
            quiet("Cancel order", onCancel)
        }
        OrderState.SENT -> {
            primary("Wholesaler confirmed", onConfirm)
            secondary("Confirmed with new price", onConfirmNewPrice)
            quiet("Cancel order", onCancel)
        }
        OrderState.CONFIRMED -> {
            primary("Pay wholesaler ${Pricing.rupees(OrderRules.wholesalerDue(d.order, d.paidToWholesaler))}", onPayWholesaler)
            secondary("Edit prices", onEditPrices)
            quiet("Cancel order", onCancel)
        }
        OrderState.READY_TO_SHIP -> {
            primary("Add shipping details", onShip)
            secondary("Edit prices", onEditPrices)
            quiet("Cancel order", onCancel)
        }
        OrderState.SHIPPED, OrderState.DELAYED -> if (d.order.status == OrderStatus.SENT_TO_WHOLESALER) {
            primary("Wholesaler confirmed", onConfirm)
            secondary("Confirmed with new price", onConfirmNewPrice)
        } else if (d.order.status == OrderStatus.CONFIRMED) {
            if (OrderRules.canShip(d.order, d.paidToWholesaler)) primary("Add shipping details", onShip)
            else primary("Pay wholesaler ${Pricing.rupees(OrderRules.wholesalerDue(d.order, d.paidToWholesaler))}", onPayWholesaler)
        } else {
            primary("Mark as delivered", onDelivered)
            secondary("Copy tracking number", onCopyTracking)
        }
        OrderState.DELIVERED -> quiet("Report a problem", onReportIssue)
        OrderState.ISSUE -> {
            primary("Send claim to wholesaler", onClaim)
            secondary("Mark issue resolved", onResolve)
        }
        OrderState.CANCELLED -> {}
    }
}
