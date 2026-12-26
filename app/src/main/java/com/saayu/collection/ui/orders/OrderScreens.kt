package com.saayu.collection.ui.orders

import com.saayu.collection.ui.theme.PlumFill
import com.saayu.collection.ui.theme.Ink
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.saayu.collection.domain.OrderDays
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
import com.saayu.collection.ui.theme.Button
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
import androidx.compose.ui.unit.em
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
import com.saayu.collection.ui.sarees.CardStyle
import com.saayu.collection.ui.theme.Amber
import com.saayu.collection.ui.theme.AmberSoft
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.GreenSoft
import com.saayu.collection.ui.theme.Grey
import com.saayu.collection.ui.theme.GreySoft
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.Red
import com.saayu.collection.ui.theme.RedSoft
import com.saayu.collection.ui.theme.PlumDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/** "Advance ₹1,200 · Credit ₹1,000 pending" under a cancelled order that still holds money. */
fun pendingMoney(advance: Int, credit: Int): String? = listOfNotNull(
    "Advance ${Pricing.rupees(advance)}".takeIf { advance > 0 }, "Credit ${Pricing.rupees(credit)}".takeIf { credit > 0 },
).takeIf { it.isNotEmpty() }?.joinToString(" \u00B7 ", postfix = " pending")

fun formatDay(millis: Long): String = com.saayu.collection.domain.DisplayDate.day(millis)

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

private val AmberDot = Color(0xFFE0A21A)

/** Material's default body text is wide and tall; this keeps the order screens as tight as the design. */
private val TightText = androidx.compose.ui.text.TextStyle(letterSpacing = 0.sp, lineHeight = 1.25.em)

/** Text colour and dot colour for an order's state, matching the pill colours used elsewhere. */
@Composable
private fun statePalette(state: OrderState): Pair<Color, Color> = when (state) {
    OrderState.BALANCE_DUE, OrderState.TO_SEND, OrderState.READY_TO_SHIP -> Amber to AmberDot
    OrderState.SENT, OrderState.CONFIRMED, OrderState.SHIPPED, OrderState.DELIVERED -> Green to Green
    OrderState.DELAYED, OrderState.ISSUE -> Red to Red
    OrderState.CANCELLED -> Grey to Grey
}

private fun formatTime(millis: Long): String = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(millis)).lowercase()

fun formatDayTime(millis: Long): String = "${formatDay(millis)} \u00B7 ${formatTime(millis)}"

/** The Orders tab: filters and the orders, grouped by the day they were placed, with profit. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OrdersScreen(onNewOrder: () -> Unit, onOpen: (Long) -> Unit, onOpenCart: () -> Unit = {}, onOpenParcels: () -> Unit = {}) {
    val vm = appViewModel { OrdersViewModel(it) }
    val orders by vm.orders.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()
    val container = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.saayu.collection.SaayuApp).container
    androidx.compose.runtime.LaunchedEffect(Unit) {
        container.pendingOrderFilter?.let { vm.setFilter(it); container.pendingOrderFilter = null }
    }
    val now = System.currentTimeMillis()
    val days = remember(orders) {
        orders.sortedByDescending { it.order.orderedAt }.groupBy { OrderDays.startOfDay(it.order.orderedAt) }.toList()
    }

    // The tab bar scaffold already pads for the system bars.
    androidx.compose.material3.ProvideTextStyle(TightText) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0)) { padding ->
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        val header = com.saayu.collection.ui.sarees.rememberHidingHeader(list, hold = false)
        androidx.compose.runtime.LaunchedEffect(filter) { header.show() }
        Column(Modifier.padding(padding).nestedScroll(header.connection)) {
        // Title and filters stay put while the orders scroll under them.
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            run {
                Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Orders", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    com.saayu.collection.ui.cart.CartIconButton(onOpenCart)
                    FilledIconButton(onClick = onNewOrder, colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = PlumFill, contentColor = androidx.compose.ui.graphics.Color.White)) {
                        Icon(Icons.Filled.Add, contentDescription = "New order")
                    }
                }
            }
            Column(header.collapse) { com.saayu.collection.ui.shipping.ShippingEntry(onOpenParcels) }
            run {
                Column {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        items(OrderFilter.entries.filter { (it != OrderFilter.ARCHIVED && it != OrderFilter.MONEY_PENDING) || filter == it || (counts[it] ?: 0) > 0 }) { f ->
                            OrderTab(f.label, counts[f] ?: 0, filter == f) { vm.setFilter(f) }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f), state = list,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 24.dp),
        ) {
            if (orders.isEmpty()) {
                item {
                    Text(
                        if ((counts[OrderFilter.ALL] ?: 0) == 0 && (counts[OrderFilter.ARCHIVED] ?: 0) == 0) "No orders yet. Tap + when a customer orders a saree."
                        else "No orders here.",
                        color = Muted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            val toReceive = orders.filter { it.due > 0 }
            if (filter == OrderFilter.MONEY_PENDING && toReceive.isNotEmpty()) {
                item(key = "to-receive") {
                    Text("To receive \u00B7 ${Pricing.rupees(toReceive.sumOf { it.due })}", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                }
            }
            days.forEach { (day, rows) ->
                stickyHeader(key = "day-$day") { DayHeader(rows, now) }
                itemsIndexed(rows, key = { _, r -> r.order.id }) { i, row ->
                    val r = 16.dp
                    val shape = RoundedCornerShape(
                        topStart = if (i == 0) r else 0.dp, topEnd = if (i == 0) r else 0.dp,
                        bottomStart = if (i == rows.lastIndex) r else 0.dp, bottomEnd = if (i == rows.lastIndex) r else 0.dp,
                    )
                    OrderRowItem(row, shape, showDivider = i < rows.lastIndex, markArchived = filter == OrderFilter.MONEY_PENDING) { onOpen(row.order.id) }
                }
            }
        }
        }
    }
    }
}

@Composable
private fun OrderTab(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.height(45.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) MaterialTheme.colorScheme.onSurface else Muted)
            Text(
                "$count", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Plum else Muted,
                modifier = Modifier.background(if (selected) Blush else GreySoft, RoundedCornerShape(10.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        Box(Modifier.fillMaxWidth().height(3.dp).background(if (selected) Plum else Color.Transparent))
    }
}

/** "Today  Mon, 21 Dec" on the left; the day's order count, sales and profit on the right. Cancelled orders are not counted. */
@Composable
private fun DayHeader(rows: List<OrderRow>, now: Long) {
    val first = rows.first().order.orderedAt
    val live = rows.filter { it.state != OrderState.CANCELLED }
    val sales = live.sumOf { it.order.sellingPrice }
    val profit = live.sumOf { OrderDays.profit(it.order.sellingPrice, it.order.wholesalePrice) }
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(OrderDays.label(first, now), fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        OrderDays.sub(first, now).takeIf { it.isNotEmpty() }?.let { Text(it, color = Muted, fontSize = 12.sp, maxLines = 1) }
        Text(
            buildAnnotatedString {
                if (live.isEmpty()) { append("${rows.size} cancelled"); return@buildAnnotatedString }
                append("${OrderDays.orders(live.size)} \u00B7 ${Pricing.rupees(sales)} \u00B7 ")
                withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold)) { append("Profit ${Pricing.rupees(profit)}") }
            },
            color = Muted, fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderRowItem(row: OrderRow, shape: androidx.compose.ui.graphics.Shape, showDivider: Boolean, markArchived: Boolean, onClick: () -> Unit) {
    val o = row.order
    val cancelled = row.state == OrderState.CANCELLED
    val paidFull = OrderRules.isPaidInFull(o.sellingPrice, row.received)
    val (textColor, dotColor) = statePalette(row.state)
    // With large text on a narrow phone, the amounts go under the text so the names get the width.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val narrow = config.screenWidthDp / config.fontScale < 240f
    val amounts: @Composable (Alignment.Horizontal) -> Unit = { side ->
            Column(horizontalAlignment = side, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (paidFull && !cancelled) Icon(Icons.Filled.Check, contentDescription = "Paid in full", tint = Green, modifier = Modifier.size(14.dp))
                    Text(Pricing.rupees(o.sellingPrice), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                if (!paidFull && !cancelled) Text("paid ${Pricing.rupees(row.received)}", color = Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (!cancelled) Text("Profit ${Pricing.rupees(OrderDays.profit(o.sellingPrice, o.wholesalePrice))}", color = Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
    }
    Column(Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surface)) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OrderThumb(row.cover, row.saree?.name ?: "?", 52)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(row.customer?.name ?: "Customer", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = if (narrow) 3 else 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(row.saree?.name, if (row.extraItems > 0) "+${row.extraItems} more" else row.saree?.code?.ifBlank { null }).joinToString(" \u00B7 "),
                color = Muted, fontSize = 13.sp, maxLines = if (narrow) 2 else 1, overflow = TextOverflow.Ellipsis,
            )
            FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(8.dp).background(dotColor, CircleShape))
                    Text(row.state.label, color = textColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text("#${o.id} \u00B7 ${formatTime(o.orderedAt)}", color = Muted, fontSize = 12.sp)
                if (markArchived && o.archivedAt != null) {
                    Text(
                        "Archived", color = Grey, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(GreySoft, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            pendingMoney(row.advance, row.credit)?.let { Text(it, color = Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            com.saayu.collection.ui.MainPhotoNote(row.mainOnly)
            if (narrow) amounts(Alignment.Start)
        }
        if (!narrow) amounts(Alignment.End)
    }
    if (showDivider) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun Banner(text: String, background: Color, content: Color) {
    Row(
        Modifier.fillMaxWidth().background(background, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (background == GreenSoft) {
            Box(Modifier.size(32.dp).background(if (com.saayu.collection.ui.theme.isDarkNow()) Color(0xFF2F6B4F) else Green, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        Text(text, color = content, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
    }
}

/** One icon per kind of step, so the steps are easy to tell apart; a step still waiting shows a clock. */
private fun stepIcon(title: String): androidx.compose.ui.graphics.vector.ImageVector = when {
    title.startsWith("Order placed") -> Icons.Filled.CalendarMonth
    title.startsWith("Payment") -> Icons.Filled.Payments
    title.startsWith("Sent to") -> Icons.AutoMirrored.Filled.Send
    title.startsWith("Supplier confirmed") -> Icons.Filled.Verified
    title.startsWith("Paid to supplier") -> Icons.Filled.AccountBalanceWallet
    title.startsWith("Shipped") -> Icons.Filled.LocalShipping
    title.startsWith("Delivered") -> Icons.Filled.Inventory2
    else -> Icons.Filled.Check
}

private data class Step(val title: String, val note: String, val done: Boolean, val active: Boolean = false)


private fun timeline(d: OrderDetail): List<Step> {
    val o = d.order
    val paidFull = OrderRules.isPaidInFull(o.sellingPrice, d.received)
    val sent = o.sentToWholesalerAt != null
    val shipped = o.shippedAt != null
    val delivered = o.deliveredAt != null
    // The last money that paid towards this order: cash from the customer, or an advance moved onto it.
    val lastPay = d.payments.filter { it.direction == com.saayu.collection.data.PaymentDirection.IN && it.amount > 0 }.maxByOrNull { it.paidAt }
    return buildList {
        add(Step("Order placed", formatDayTime(o.orderedAt), true))
        val part = o.paymentMode == com.saayu.collection.data.PaymentMode.PART
        val cleared = d.received >= OrderRules.requiredNow(o)
        add(
            Step(
                if (paidFull) "Payment received" else if (part && cleared) "Advance received" else "Payment",
                if (paidFull && lastPay != null) "${Pricing.rupees(d.received)} \u00B7 ${formatDayTime(lastPay.paidAt)}"
                else if (part && cleared) "${Pricing.rupees(d.received)} received \u00B7 balance ${Pricing.rupees(OrderRules.due(o, d.received))}"
                else "Waiting for ${Pricing.rupees(OrderRules.requiredNow(o) - d.received)}",
                paidFull || cleared,
                active = !cleared,
            ),
        )
        add(Step("Sent to supplier", if (sent) formatDayTime(o.sentToWholesalerAt!!) else if (cleared) "Ready to send" else if (part) "Locked until the advance is received" else "Locked until fully paid", sent, active = cleared && !sent))
        val confirmed = o.status in setOf(OrderStatus.CONFIRMED, OrderStatus.SHIPPED, OrderStatus.DELIVERED)
        add(Step("Supplier confirmed", if (confirmed) "Confirmed" else "Waiting for the supplier", confirmed, active = sent && !confirmed))
        val paidWholesaler = confirmed && d.paidToWholesaler >= o.wholesalePrice
        add(Step("Paid to supplier", if (paidWholesaler) Pricing.rupees(d.paidToWholesaler) else if (confirmed) "Pay ${Pricing.rupees(OrderRules.wholesalerDue(o, d.paidToWholesaler))}" else "After the supplier confirms", paidWholesaler, active = confirmed && !paidWholesaler && !shipped))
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

private val SectionShape = RoundedCornerShape(18.dp)

@Composable
private fun SectionCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = SectionShape,
    ) { Column(content = content) }
}


/** A five part progress bar with the stage names, then the latest dated steps and what comes after. */
@Composable
private fun ProgressCard(d: OrderDetail) {
    val cancelled = d.order.status == OrderStatus.CANCELLED
    val steps = timeline(d)
    // The bar has one part for each step of the order, the same steps that are listed below it.
    val current = steps.indexOfFirst { it.active }.takeIf { it >= 0 } ?: steps.indexOfFirst { !it.done }
    // A cancelled order only shows what did happen: nothing on it is waiting any more.
    val shown = steps.filter { it.done || (it.active && !cancelled) }
    val rest = steps.filter { !it.done && !it.active }.map { it.title }
    fun short(t: String) = when {
        t.startsWith("Order placed") -> "Ordered"
        t.startsWith("Payment") -> "Paid"
        t.startsWith("Sent to") -> "Sent"
        t.startsWith("Supplier confirmed") -> "Confirmed"
        t.startsWith("Paid to supplier") -> "Paid supplier"
        else -> t
    }
    SectionCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
                steps.forEachIndexed { i, st ->
                    Box(
                        Modifier.weight(1f).height(6.dp).background(
                            when { cancelled -> MaterialTheme.colorScheme.outlineVariant; st.done -> Plum; i == current -> AmberDot; else -> MaterialTheme.colorScheme.outlineVariant },
                            RoundedCornerShape(3.dp),
                        ),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current >= 0 && !cancelled) {
                    val lastDone = steps.take(current).lastOrNull { it.done }
                    if (lastDone != null) Text(short(lastDone.title), color = Muted, fontSize = 12.sp, maxLines = 1)
                    Text(short(steps[current].title), color = Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        steps.drop(current + 1).take(2).joinToString(" \u2192 ") { short(it.title) }, color = Muted, fontSize = 12.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(if (cancelled) "Order cancelled" else "All steps done", color = Muted, fontSize = 12.sp)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            shown.forEachIndexed { i, s ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(32.dp).background(Blush, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        Icon(if (s.done) stepIcon(s.title) else Icons.Filled.Schedule, contentDescription = null, tint = Plum, modifier = Modifier.size(16.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = Muted, fontSize = 12.sp)
                        Text(s.note, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
            if (rest.isNotEmpty() && !cancelled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Then: ${rest.joinToString(" \u00B7 ")}", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun MoneyRow(label: String, value: String, sub: String = "", valueColor: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Muted, fontSize = 13.sp)
            if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 12.sp)
        }
        Text(value, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = valueColor)
    }
}

/** How much of what was paid came from an advance or credit, less any that moved on again, and where it came from. */
private fun advanceNote(history: List<com.saayu.collection.data.Payment>, direction: com.saayu.collection.data.PaymentDirection = com.saayu.collection.data.PaymentDirection.IN): String {
    val moves = history.filter { it.kind == com.saayu.collection.data.PaymentKind.TRANSFER && it.direction == direction }
    val net = moves.sumOf { it.amount }
    if (net <= 0) return ""
    val from = moves.groupBy { it.linkedOrderId }.filterValues { rows -> rows.sumOf { it.amount } > 0 }.keys.joinToString(", ") { "#$it" }
    return " \u00B7 ${Pricing.rupees(net)} ${if (direction == com.saayu.collection.data.PaymentDirection.IN) "" else "credit "}from order $from"
}

/** What is in the order, then the money: total, what the customer and the wholesaler have paid, and the profit. */
/** The optional messages about money really received or returned, and the thank-you once delivered. */
@Composable
private fun PaymentMessagesCard(
    history: List<com.saayu.collection.data.Payment>, delivered: Boolean, onThanks: () -> Unit, onPick: (com.saayu.collection.data.Payment) -> Unit,
) {
    val rows = history.filter { it.direction == com.saayu.collection.data.PaymentDirection.IN && it.kind != com.saayu.collection.data.PaymentKind.TRANSFER }
    if (rows.isEmpty() && !delivered) return
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        TextButton(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) { Text(if (open) "Hide optional messages" else "Optional messages to the customer") }
        if (open) {
            rows.forEach { p ->
                val refund = p.kind == com.saayu.collection.data.PaymentKind.REFUND
                OutlinedButton(onClick = { onPick(p) }, modifier = Modifier.fillMaxWidth()) {
                    Text((if (refund) "Refund confirmation \u00B7 " else "Receipt \u00B7 ") + "${Pricing.rupees(kotlin.math.abs(p.amount))} \u00B7 ${formatDay(p.paidAt)}")
                }
            }
            if (delivered) OutlinedButton(onClick = onThanks, modifier = Modifier.fillMaxWidth()) { Text("Thank-you message") }
        }
    }
}

/** Keeping what was paid over the total for a later order: only as agreed, and no money moves. */
@Composable
private fun KeepSheet(d: OrderDetail, most: Int, error: String?, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var amount by remember { mutableStateOf(most.toString()) }
    var agreed by remember { mutableStateOf(false) }
    val n = amount.toIntOrNull() ?: 0
    val name = d.customer?.name.orEmpty()
    com.saayu.collection.ui.FormSheet("Keep for the next order", "Save", onButton = { onSave(n) }, onDismiss = onDismiss, enabled = agreed && n in 1..most) {
        com.saayu.collection.ui.OrderPicThumb(d.order.id)
        Text("Order #${d.order.id} \u00B7 $name", color = Muted)
        com.saayu.collection.ui.Field("Amount to keep", amount, { amount = it.filter { c -> c.isDigit() }.take(7); agreed = false }, keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, prefix = "\u20B9")
        Row(Modifier.fillMaxWidth().clickable { agreed = !agreed }, verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Checkbox(agreed, { agreed = it })
            Text("$name agreed to keep ${Pricing.rupees(n)} for the next order")
        }
        Text("No money moves. You can still refund it later.", color = Muted, fontSize = 13.sp)
        error?.let { Text(it, color = Red, fontSize = 13.sp) }
    }
}

@Composable
private fun SummaryCard(d: OrderDetail, onOpenSaree: (Long) -> Unit, history: List<com.saayu.collection.data.Payment>, onChoosePhoto: (Long) -> Unit) {
    val o = d.order
    val paidFull = OrderRules.isPaidInFull(o.sellingPrice, d.received)
    val wsDue = OrderRules.wholesalerDue(o, d.paidToWholesaler)
    val profit = OrderDays.profit(o.sellingPrice, o.wholesalePrice)
    SectionCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("ORDER ITEMS", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                d.items.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = r.saree != null, onClickLabel = "Open saree") { r.saree?.let { onOpenSaree(it.id) } },
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OrderThumb(r.cover, r.saree?.name ?: "?", 48)
                        Column(Modifier.weight(1f)) {
                            Text(r.saree?.name ?: "Saree", fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(r.saree?.code?.ifBlank { null }, r.item.colorName.ifBlank { null }?.let { "Color $it" }, "Qty ${r.item.quantity}").joinToString(" \u00B7 "),
                                color = Muted, fontSize = 13.sp,
                            )
                            com.saayu.collection.ui.MainPhotoNote(r.mainOnly)
                            if (r.saree != null && (r.item.colorName.isNotBlank() || r.item.photoPath.isNotBlank())) Text(
                                if (r.mainOnly) "Choose photo" else "Change photo", color = Plum, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                modifier = Modifier.clickable { onChoosePhoto(r.item.id) }.padding(vertical = 6.dp),
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Pricing.rupees(r.item.unitPrice * r.item.quantity), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            if (r.item.quantity > 1) Text("${r.item.quantity} \u00D7 ${Pricing.rupees(r.item.unitPrice)}", color = Muted, fontSize = 12.sp)
                        }
                        if (r.saree != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted, modifier = Modifier.width(18.dp))
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)
            val discount = d.items.sumOf { it.item.discount }
            if (discount > 0) {
                MoneyRow("Original price", Pricing.rupees(o.sellingPrice + discount))
                MoneyRow(if (o.discountPercent > 0) "Discount ${o.discountPercent}%" else "Discount", "\u2212" + Pricing.rupees(discount))
            }
            MoneyRow("Order total", Pricing.rupees(o.sellingPrice))
            MoneyRow(
                "Customer paid", Pricing.rupees(d.received + d.held),
                (if (paidFull) "Paid in full" else if (o.status == OrderStatus.CANCELLED) "" else "${Pricing.rupees(OrderRules.remaining(o.sellingPrice, d.received))} remaining") +
                    advanceNote(history),
                if (paidFull) Green else Amber,
            )
            if (d.held > 0) MoneyRow("Of that, held for later", Pricing.rupees(d.held))
            MoneyRow("Supplier cost", Pricing.rupees(o.wholesalePrice))
            MoneyRow(
                "Supplier paid", Pricing.rupees(d.paidToWholesaler),
                // Nothing is owed on a cancelled order.
                (when { o.sentToWholesalerAt == null -> "Not sent yet"; wsDue == 0 -> "Paid in full"; o.status == OrderStatus.CANCELLED -> ""; else -> "${Pricing.rupees(wsDue)} due" }) +
                    advanceNote(history, com.saayu.collection.data.PaymentDirection.OUT),
            )
            // A cancelled order earns nothing.
            if (o.status != OrderStatus.CANCELLED) Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).background(GreenSoft, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Profit", fontWeight = FontWeight.Bold, color = Green)
                    Text("${Pricing.rupees(o.sellingPrice)} selling \u2212 ${Pricing.rupees(o.wholesalePrice)} supplier cost", color = Green, fontSize = 12.sp)
                }
                Text(Pricing.rupees(profit), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Green)
            }
        }
    }
}

/** The customer, and where the parcel goes, in one card. */
@Composable
private fun CustomerCard(d: OrderDetail, onChange: () -> Unit) {
    val delivery = d.order.delivery(d.customer)
    SectionCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(d.customer?.name ?: "Customer", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(listOfNotNull(d.customer?.mobile?.ifBlank { null }, d.wholesaler?.name).joinToString(" \u00B7 "), color = Muted, fontSize = 14.sp)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (delivery.label.isBlank()) "Deliver to" else "Deliver to \u00B7 ${delivery.label}", color = Muted, fontSize = 12.sp)
                Text(listOf(delivery.name, delivery.mobile).filter { it.isNotBlank() }.joinToString(" \u00B7 "), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(delivery.address.ifBlank { "No address on this order" }, color = Muted, fontSize = 14.sp)
                if (!OrderRules.canChangeAddress(d.order) && d.order.status != OrderStatus.CANCELLED) Text("Locked: the order has shipped", color = Muted, fontSize = 12.sp)
            }
            if (OrderRules.canChangeAddress(d.order)) {
                TextButton(onClick = onChange) { Text("Change", color = Plum, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun ShareRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp).heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Plum, modifier = Modifier.size(22.dp))
        Text(label, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.weight(1f))
        FilledTonalButton(
            onClick = onClick, modifier = Modifier.height(40.dp),
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Blush, contentColor = Plum),
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) { Text(action, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
    }
}

@Composable
private fun ShareCard(onCards: () -> Unit, onTerms: () -> Unit, onInvoice: () -> Unit) {
    Text("SHARE WITH CUSTOMER", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, modifier = Modifier.padding(start = 4.dp))
    SectionCard {
        ShareRow(Icons.Filled.Style, "Send order cards to customer", "Send", onCards)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ShareRow(Icons.AutoMirrored.Filled.Notes, "Send details + terms to customer", "Send", onTerms)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ShareRow(Icons.Filled.Receipt, "Invoice", "Open", onInvoice)
    }
}

/** Reminder to the wholesaler for an order it has not shipped yet: the order cards and the order details again. */
@Composable
private fun ShareWholesalerCard(onCards: () -> Unit, onDetails: () -> Unit) {
    Text("SHARE WITH SUPPLIER", color = Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, modifier = Modifier.padding(start = 4.dp))
    SectionCard {
        ShareRow(Icons.Filled.Style, "Remind supplier with order cards", "Send", onCards)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ShareRow(Icons.AutoMirrored.Filled.Notes, "Remind supplier with details", "Send", onDetails)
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
    onOpenSaree: (Long) -> Unit = {},
    onOpenOrder: (Long) -> Unit = {},
    onReview: () -> Unit = {},
) {
    val vm = appViewModel(key = "order-$orderId") { OrderDetailViewModel(it, orderId) }
    val detail by vm.detail.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var confirmCancel by remember { mutableStateOf(false) }
    var outOfStock by remember { mutableStateOf(false) }
    var refunding by remember { mutableStateOf<Boolean?>(null) }
    var fromHeld by remember { mutableStateOf(false) }
    var keeping by remember { mutableStateOf(false) }
    var confirmUndo by remember { mutableStateOf(false) }
    var choosing by remember { mutableStateOf(0L) }
    val money by vm.money.collectAsStateWithLifecycle()
    var reportIssue by remember { mutableStateOf(false) }
    var composing by remember { mutableStateOf<Pair<com.saayu.collection.domain.share.ComposeKind, Boolean>?>(null) }
    fun compose(kind: com.saayu.collection.domain.share.ComposeKind, cards: Boolean = false) { composing = kind to cards }
    var pickAddress by remember { mutableStateOf(false) }
    val d = detail
    var aboutPayment by remember { mutableStateOf(0L) }
    composing?.let { (kind, cards) ->
        com.saayu.collection.ui.share.OrderComposer(orderId, kind, onDismiss = { composing = null }, detail = d, cards = cards, paymentId = aboutPayment)
    }

    androidx.compose.material3.ProvideTextStyle(TightText) {
    Scaffold(
        topBar = { BackTopBar("Order #$orderId", onBack) },
        bottomBar = {
            if (d != null) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    HorizontalDivider(Modifier.padding(horizontal = 0.dp), color = Color.Transparent)
                    OrderActions(
                        d,
                        archiveBlocker = money.archiveBlocker,
                        onOutOfStock = { vm.moneyError = null; outOfStock = true },
                        onRecordPayment = { onRecordPayment(orderId) },
                        onSend = { onSend(orderId) },
                        onShip = { onShip(orderId) },
                        onConfirm = vm::confirm,
                        onConfirmNewPrice = { onEditPrices(orderId, true) },
                        onPayWholesaler = { onPayWholesaler(orderId) },
                        onEditPrices = { onEditPrices(orderId, false) },
                        onReminder = { compose(com.saayu.collection.domain.share.ComposeKind.PAYMENT_REMINDER) },
                        onCancel = { confirmCancel = true },
                        onDelivered = {
                            vm.markDelivered()
                            // Offered, never sent: closing it skips the thank-you.
                            compose(com.saayu.collection.domain.share.ComposeKind.DELIVERED_THANKS)
                        },
                        onArchive = vm::setArchived,
                        onReportIssue = { reportIssue = true },
                        onClaim = { compose(com.saayu.collection.domain.share.ComposeKind.CLAIM) },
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
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            stateBanner(d)?.let { (text, bg, fg) -> Banner(text, bg, fg) }
            // The parcel and the money are told apart.
            if (d.order.status != OrderStatus.CANCELLED) {
                val due = OrderRules.due(d.order, d.received)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OrderStatePill(d.state)
                    if (due == 0) StatusPill("Paid", GreenSoft, Green) else StatusPill("${Pricing.rupees(due)} due", AmberSoft, Amber)
                }
                // A balance can be taken and asked for at any stage. These sit in the page, not in the fixed bottom bar.
                if (due > 0 && d.state != OrderState.BALANCE_DUE) {
                    val barTakesPayment = d.order.status == OrderStatus.CONFIRMED && OrderRules.waitsForBalance(d.order, d.received) &&
                        !OrderRules.canShip(d.order, d.paidToWholesaler)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!barTakesPayment) OutlinedButton(onClick = { onRecordPayment(orderId) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text("Record payment", fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        OutlinedButton(onClick = { compose(com.saayu.collection.domain.share.ComposeKind.PAYMENT_REMINDER) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text("Send reminder", fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
            if (d.order.status != OrderStatus.CANCELLED && d.state != OrderState.BALANCE_DUE && d.order.paymentMode == com.saayu.collection.data.PaymentMode.FULL) {
                val diff = d.received - d.order.sellingPrice
                if (diff < 0) Banner("The customer owes ${Pricing.rupees(-diff)} more after the price change.", AmberSoft, Amber)
                if (diff > 0) Banner("Refund due: ${Pricing.rupees(diff)} to the customer after the price change.", AmberSoft, Amber)
            }
            ProgressCard(d)
            if (d.order.status == OrderStatus.SHIPPED || d.order.status == OrderStatus.DELIVERED) {
                com.saayu.collection.ui.shipping.ShipmentCard(orderId, d.order, d.customer?.mobile.orEmpty())
            }
            SummaryCard(d, onOpenSaree, money.history) { choosing = it }
            if (money.overpaid > 0 && d.order.status != OrderStatus.CANCELLED) {
                OutlinedButton(onClick = { vm.moneyError = null; fromHeld = false; refunding = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Record refund of up to ${Pricing.rupees(money.overpaid)}")
                }
                OutlinedButton(onClick = { vm.moneyError = null; keeping = true }, modifier = Modifier.fillMaxWidth()) { Text("Keep as customer advance") }
            }
            com.saayu.collection.ui.money.OrderMoneySection(
                d.order, money, d.customer?.name.orEmpty(), d.wholesaler?.name.orEmpty(),
                onOpenOrder = onOpenOrder, onReview = onReview,
                onRefundCustomer = { vm.moneyError = null; fromHeld = d.order.status != OrderStatus.CANCELLED; refunding = true },
                onConfirmHeld = { compose(com.saayu.collection.domain.share.ComposeKind.ADVANCE_HELD) },
                onRefundWholesaler = { vm.moneyError = null; refunding = false },
                onTellCustomer = { compose(com.saayu.collection.domain.share.ComposeKind.CANCEL_CUSTOMER) },
                onTellWholesaler = { compose(com.saayu.collection.domain.share.ComposeKind.CANCEL_WHOLESALER) },
                onUndo = { vm.moneyError = null; confirmUndo = true },
            )
            PaymentMessagesCard(money.history, delivered = d.order.status == OrderStatus.DELIVERED, onThanks = { compose(com.saayu.collection.domain.share.ComposeKind.DELIVERED_THANKS) }) { p ->
                aboutPayment = p.id
                compose(
                    if (p.kind == com.saayu.collection.data.PaymentKind.REFUND) com.saayu.collection.domain.share.ComposeKind.REFUND_CONFIRMATION
                    else com.saayu.collection.domain.share.ComposeKind.PAYMENT_RECEIPT,
                )
            }
            vm.moneyError?.let { if (!outOfStock && refunding == null) Text(it, color = Red, fontSize = 13.sp) }
            CustomerCard(d, onChange = { pickAddress = true })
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
                            if (d.order.status != OrderStatus.PLACED) Text("If you already sent this order to the supplier, tell them about the new address.", color = Muted, fontSize = 12.sp)
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = { pickAddress = false }) { Text("Close") } },
                )
            }
            if (d.order.status != OrderStatus.CANCELLED) {
                ShareCard(
                    onCards = { compose(com.saayu.collection.domain.share.ComposeKind.ORDER_CARDS, cards = true) },
                    onTerms = { compose(com.saayu.collection.domain.share.ComposeKind.ORDER_DETAILS) },
                    onInvoice = { onInvoice(orderId) },
                )
            }
            if (d.order.status == OrderStatus.SENT_TO_WHOLESALER || d.order.status == OrderStatus.CONFIRMED) {
                ShareWholesalerCard(
                    onCards = { compose(com.saayu.collection.domain.share.ComposeKind.WHOLESALER_REMINDER, cards = true) },
                    onDetails = { compose(com.saayu.collection.domain.share.ComposeKind.WHOLESALER_REMINDER) },
                )
            }
            if (d.order.issueNote.isNotBlank()) Text("Issue: ${d.order.issueNote}", color = Red, fontWeight = FontWeight.SemiBold)
        }
    }
    }

    if (confirmCancel && d != null) {
        com.saayu.collection.ui.money.CancelSheet(d.items, d.received, d.paidToWholesaler, onDismiss = { confirmCancel = false }) { confirmCancel = false; vm.cancel(it) }
    }
    if (outOfStock && d != null) {
        com.saayu.collection.ui.money.OutOfStockSheet(d.items, vm::splitPlan, vm.moneyError, onDismiss = { outOfStock = false }) { units, reason, plan, c, w ->
            vm.cancelUnits(units, reason, plan, c, w) { outOfStock = false }
        }
    }
    refunding?.let { customerSide ->
        val most = if (!customerSide) money.credit else if (fromHeld || d?.order?.status == OrderStatus.CANCELLED) money.advance else money.overpaid
        com.saayu.collection.ui.money.RefundSheet(
            d?.order?.id ?: 0L,
            if (customerSide) "Refund customer" else "Supplier refunded me",
            if (customerSide) "Money you return to ${d?.customer?.name.orEmpty()}." else "Money ${d?.wholesaler?.name.orEmpty()} returns to you.",
            most, vm.moneyError, onDismiss = { refunding = null },
        ) { amount, method, at, reference ->
            if (customerSide) vm.refundCustomer(amount, most, method, at, reference, fromHeld) { refunding = null }
            else vm.refundWholesaler(amount, most, method, at, reference) { refunding = null }
        }
    }
    if (keeping && d != null) {
        KeepSheet(d, money.overpaid, vm.moneyError, onDismiss = { keeping = false }) { amount -> vm.keep(amount, money.overpaid) { keeping = false } }
    }
    d?.items?.firstOrNull { it.item.id == choosing }?.let { r ->
        LinePhotoSheet(
            r.item.sareeId, r.item.colorName, r.item.photoPath,
            onSave = { path -> choosing = 0L; vm.setLinePhoto(r.item.id, path) }, onDismiss = { choosing = 0L },
        )
    }
    if (confirmUndo) {
        com.saayu.collection.ui.ConfirmSheet(
            "Undo this cancellation?", "The sarees go back onto order #${d?.order?.splitFromOrderId}. Both entries stay in the history.",
            onDismiss = { confirmUndo = false }, confirm = "Undo", onConfirm = { confirmUndo = false; vm.undo { money.original?.let { onOpenOrder(it.id) } } },
        ) {
            d?.items?.forEach { r ->
                com.saayu.collection.ui.money.SareeLine(r.cover, r.mainOnly, r.saree?.name ?: "Saree removed", listOfNotNull(r.item.colorName.ifBlank { null }, "\u00D7 ${r.item.quantity}").joinToString(" "))
            }
        }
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

@Composable
private fun stateBanner(d: OrderDetail): Triple<String, Color, Color>? {
    val o = d.order
    val soft = MaterialTheme.colorScheme.surfaceVariant
    return when (d.state) {
        OrderState.BALANCE_DUE -> Triple(
            if (o.paymentMode == com.saayu.collection.data.PaymentMode.PART) "The agreed advance of ${Pricing.rupees(OrderRules.requiredNow(o))} has not been received. Do not send to the supplier until it is."
            else "The full payment has not been received. Do not send to the supplier until it is paid in full.",
            AmberSoft, Amber,
        )
        OrderState.TO_SEND -> Triple(if (OrderRules.due(o, d.received) == 0) "Paid in full. Send the order to the supplier." else "Advance received. Send the order to the supplier.", GreenSoft, Green)
        OrderState.SENT -> Triple("Sent to the supplier. Tap \"Supplier confirmed\" when it says it can ship.", soft, Ink)
        OrderState.CONFIRMED -> if (OrderRules.waitsForBalance(o, d.received)) Triple("Get the ${Pricing.rupees(OrderRules.due(o, d.received))} balance before you pay the supplier.", AmberSoft, Amber)
            else Triple("The supplier confirmed. Pay ${Pricing.rupees(OrderRules.wholesalerDue(o, d.paidToWholesaler))} to the supplier so it can ship.", AmberSoft, Amber)
        OrderState.READY_TO_SHIP -> Triple("Paid to the supplier. Add the courier and tracking number when it ships.", soft, Ink)
        OrderState.SHIPPED -> Triple("In transit${o.expectedAt?.let { ". Expected by ${formatDay(it)}" } ?: ""}. Mark delivered when the customer confirms.", soft, Ink)
        OrderState.DELAYED -> Triple("Late. It was expected by ${o.expectedAt?.let { formatDay(it) }}. Ask the supplier or courier for an update.", RedSoft, Red)
        OrderState.ISSUE -> Triple(o.issueNote, RedSoft, Red)
        OrderState.CANCELLED -> Triple(
            (if (o.undoneAt != null) "This cancellation was undone." else "Cancelled" + o.cancelledAt?.let { " on ${formatDay(it)}" }.orEmpty() + o.cancelReason.takeIf { it.isNotBlank() }?.let { " \u00B7 $it" }.orEmpty() + ".") +
                if (o.archivedAt == null) "" else " It is archived.",
            GreySoft, Grey,
        )
        OrderState.DELIVERED -> Triple("Delivered${o.deliveredAt?.let { " on ${formatDay(it)}" } ?: ""}.", GreenSoft, Green)
    }
}


@Composable
private fun OrderActions(
    d: OrderDetail,
    archiveBlocker: String?,
    onOutOfStock: () -> Unit,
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
    onArchive: (Boolean) -> Unit,
    onReportIssue: () -> Unit,
    onClaim: () -> Unit,
    onResolve: () -> Unit,
    onCopyTracking: () -> Unit,
) {
    var primaryAction: Pair<String, () -> Unit>? = null
    var secondaryAction: Pair<String, () -> Unit>? = null
    var quietAction: Pair<String, () -> Unit>? = null
    fun primary(text: String, onClick: () -> Unit) { primaryAction = text to onClick }
    fun secondary(text: String, onClick: () -> Unit) { secondaryAction = text to onClick }
    fun quiet(text: String, onClick: () -> Unit) { quietAction = text to onClick }

    val waits = OrderRules.waitsForBalance(d.order, d.received)
    when (d.state) {
        OrderState.BALANCE_DUE -> {
            primary("Record payment", onRecordPayment)
            secondary("Send payment reminder", onReminder)
            quiet("Cancel order", onCancel)
        }
        OrderState.TO_SEND -> {
            primary("Send to supplier", onSend)
            secondary("Edit prices", onEditPrices)
            quiet("Cancel order", onCancel)
        }
        OrderState.SENT -> {
            primary("Supplier confirmed", onConfirm)
            secondary("Confirmed with new price", onConfirmNewPrice)
            quiet("Cancel order", onCancel)
        }
        OrderState.CONFIRMED -> {
            if (waits) primary("Record payment", onRecordPayment)
            else primary("Pay supplier ${Pricing.rupees(OrderRules.wholesalerDue(d.order, d.paidToWholesaler))}", onPayWholesaler)
            secondary("Edit prices", onEditPrices)
            quiet("Cancel order", onCancel)
        }
        OrderState.READY_TO_SHIP -> {
            primary("Add shipping details", onShip)
            secondary("Edit prices", onEditPrices)
            quiet("Cancel order", onCancel)
        }
        OrderState.SHIPPED, OrderState.DELAYED -> if (d.order.status == OrderStatus.SENT_TO_WHOLESALER) {
            primary("Supplier confirmed", onConfirm)
            secondary("Confirmed with new price", onConfirmNewPrice)
        } else if (d.order.status == OrderStatus.CONFIRMED) {
            if (OrderRules.canShip(d.order, d.paidToWholesaler)) primary("Add shipping details", onShip)
            else if (waits) primary("Record payment", onRecordPayment)
            else primary("Pay supplier ${Pricing.rupees(OrderRules.wholesalerDue(d.order, d.paidToWholesaler))}", onPayWholesaler)
        } else {
            primary("Mark as delivered", onDelivered)
            secondary("Copy tracking number", onCopyTracking)
            if (d.supplier.payable > 0) quiet("Pay supplier ${Pricing.rupees(d.supplier.payable)}", onPayWholesaler)
        }
        OrderState.DELIVERED -> {
            if (d.supplier.payable > 0) secondary("Pay supplier ${Pricing.rupees(d.supplier.payable)}", onPayWholesaler)
            quiet("Report a problem", onReportIssue)
        }
        OrderState.ISSUE -> {
            primary("Send claim to supplier", onClaim)
            secondary("Mark issue resolved", onResolve)
        }
        OrderState.CANCELLED ->
            if (d.order.archivedAt == null) { if (archiveBlocker == null) primary("Archive order") { onArchive(true) } }
            else primary("Unarchive order") { onArchive(false) }
    }

    // The main action sits on the right, the lesser one beside it, and "Cancel order" (or a quiet link) below.
    val main = primaryAction
    val other = secondaryAction
    val link = quietAction
    if (main != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (other != null) {
                OutlinedButton(
                    onClick = other.second, modifier = Modifier.weight(0.42f).heightIn(min = 52.dp),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text(other.first, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            Button(onClick = main.second, modifier = Modifier.weight(0.58f).heightIn(min = 52.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(main.first, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
    if (link != null) {
        // Only before the parcel is on its way can a saree still turn out to be unavailable.
        if (d.order.shippedAt == null && link.first == "Cancel order") {
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = onOutOfStock, modifier = Modifier.weight(1f)) { Text("Item out of stock", fontWeight = FontWeight.Medium) }
                TextButton(onClick = link.second, modifier = Modifier.weight(1f)) { Text(link.first, color = Red, fontWeight = FontWeight.Medium) }
            }
        } else TextButton(onClick = link.second, modifier = Modifier.fillMaxWidth()) { Text(link.first, color = Red, fontWeight = FontWeight.Medium) }
    }
    if (d.order.status == OrderStatus.CANCELLED && d.order.archivedAt == null && archiveBlocker != null) {
        Text("Archive: $archiveBlocker", color = Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}
