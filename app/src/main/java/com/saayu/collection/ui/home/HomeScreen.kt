package com.saayu.collection.ui.home

import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Add
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.saayu.collection.AppContainer
import com.saayu.collection.ui.appViewModel
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.domain.HomeNumbers
import com.saayu.collection.domain.HomePeriod
import com.saayu.collection.domain.HomeStats
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.orders.OrderFilter
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.data.Saree
import com.saayu.collection.ui.brand.BrandEmblem
import com.saayu.collection.ui.sarees.WholesalerChip
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HomeState(
    val wholesalerName: String = "All suppliers",
    val period: HomePeriod = HomePeriod.MONTH,
    val numbers: HomeNumbers = HomeNumbers(),
    val cartCount: Int = 0,
    val loaded: Boolean = false,
    val money: com.saayu.collection.domain.MoneyToSettle = com.saayu.collection.domain.MoneyToSettle(emptyList(), emptyList(), emptyList()),
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(c: AppContainer) : ViewModel() {
    private val _period = MutableStateFlow(HomePeriod.MONTH)
    fun setPeriod(p: HomePeriod) { _period.value = p }

    /** Ticks every minute so "Today" and Delayed stay right while the app stays open. */
    private val clock = flow { while (true) { emit(System.currentTimeMillis()); kotlinx.coroutines.delay(60_000) } }

    private val data = combine(
        c.orders.observeAll(), c.orderItems.observeAll(), combine(c.payments.observeAll(), c.holds.observeAll()) { p, h -> p to h }, c.sarees.observe(0),
    ) { orders, items, (payments, holds), sarees -> Data(orders, items, payments, sarees.associate { it.id to it.wholesalerId }, holds) }

    val state: StateFlow<HomeState> = combine(
        c.settings.currentWholesalerId, c.wholesalers.observeActive(), _period, data,
        combine(clock, c.cart.observe()) { now, cart -> now to cart.sumOf { it.quantity } },
    ) { id, wholesalers, period, d, nowAndCart ->
        HomeState(
            wholesalerName = wholesalers.firstOrNull { it.id == id }?.name ?: "All suppliers",
            period = period,
            numbers = HomeStats.compute(d.orders, d.items, d.payments, d.wholesalerOfSaree, id, period, nowAndCart.first, holds = d.holds),
            cartCount = nowAndCart.second,
            loaded = true,
            money = com.saayu.collection.domain.Money.toSettle(d.orders, d.payments, d.wholesalerOfSaree, id, d.holds),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeState())

    private class Data(
        val orders: List<com.saayu.collection.data.SareeOrder>,
        val items: List<com.saayu.collection.data.OrderItem>,
        val payments: List<com.saayu.collection.data.Payment>,
        val wholesalerOfSaree: Map<Long, Long>,
        val holds: List<com.saayu.collection.data.AdvanceHold>,
    )
}

@Composable
fun HomeScreen(
    onSwitchWholesaler: () -> Unit,
    onAddSaree: () -> Unit,
    onNewOrder: () -> Unit,
    onOpenCart: () -> Unit,
    onOpenOrders: (OrderFilter) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBackup: () -> Unit = {},
    onOpenParcels: () -> Unit = {},
    onOpenAdvances: () -> Unit = {},
    onOpenCredits: () -> Unit = {},
    onReviewOld: () -> Unit = {},
) {
    val vm = appViewModel { HomeViewModel(it) }
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.saayu.collection.SaayuApp
    val parcels by remember { com.saayu.collection.ui.shipping.pendingParcels(app.container) }.collectAsStateWithLifecycle(0)
    val state by vm.state.collectAsStateWithLifecycle()
    val n = state.numbers
    val today = SimpleDateFormat("EEE d MMM yyyy", Locale.ENGLISH).format(Date())

    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
    // The header stays put while the page scrolls under it.
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.zIndex(1f)) {
        // Peacock and greeting, then the wholesaler choice across the full width. Settings is at the end of the page.
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandEmblem(width = 53.dp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(today, color = Muted, fontSize = 13.sp, maxLines = 1)
                    Text("Hello, Saayu!", fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            WholesalerChip(state.wholesalerName, onSwitchWholesaler, Modifier.fillMaxWidth(), fill = true)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackupReminderCard(app.container, onOpenBackup)

        Section("Needs attention") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                AttentionRow("Delayed orders", n.delayed, urgent = true) { onOpenOrders(OrderFilter.DELAYED) }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AttentionRow("Orders to send", n.toSend) { onOpenOrders(OrderFilter.TO_SEND) }
                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                AttentionRow("Awaiting shipment", n.awaitingShipment) { onOpenOrders(OrderFilter.READY_TO_SHIP) }
                if (parcels > 0) {
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    AttentionRow("Parcel labels to review", parcels, onClick = onOpenParcels)
                }
            }
            if (state.loaded && n.allCaughtUp && parcels == 0) Text("All caught up!", color = Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        val advances = state.money.advanceTotal
        val credits = state.money.creditTotal
        val old = state.money.toReview.size
        if (advances > 0 || credits > 0 || old > 0 || n.toReceive > 0) {
            Section("Money to settle") {
                if (n.toReceive > 0) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        MoneyHomeRow("To receive from customers", "${n.toReceiveOrders} ${if (n.toReceiveOrders == 1) "order" else "orders"}", n.toReceive) { onOpenOrders(OrderFilter.MONEY_PENDING) }
                    }
                }
                if (advances > 0 || credits > 0) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        // With money held on active orders too, say how much is which.
                                    val held = state.money.advances
                                    val (cancelled, live) = held.partition { it.order.status == com.saayu.collection.data.OrderStatus.CANCELLED }
                                    val split = "${held.size} order${if (held.size == 1) "" else "s"}: ${Pricing.rupees(cancelled.sumOf { it.amount })} cancelled + ${Pricing.rupees(live.sumOf { it.amount })} active"
                                    MoneyHomeRow("Customer advances", if (live.isEmpty()) "You are holding customers' money" else split, advances, onOpenAdvances)
                        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MoneyHomeRow("Supplier credits", "Suppliers are holding your money", credits, onOpenCredits)
                    }
                }
                if (old > 0) {
                    Card(
                        onClick = onReviewOld,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, Plum),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("$old old cancelled ${if (old == 1) "order" else "orders"} to review", fontWeight = FontWeight.Bold)
                            Text("Say what happened to the money on them. Tap to start.", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        Section("Quick actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction("New order", Icons.Filled.Add, primary = true, modifier = Modifier.weight(1f), onClick = onNewOrder)
                QuickAction("Add saree", Icons.Filled.Checkroom, modifier = Modifier.weight(1f), onClick = onAddSaree)
                QuickAction(
                    if (state.cartCount > 0) "Open cart (${state.cartCount})" else "Open cart",
                    Icons.Filled.ShoppingCart, modifier = Modifier.weight(1f), onClick = onOpenCart,
                )
            }
        }

        Section("Business overview", trailing = { PeriodSelector(state.period, vm::setPeriod) }) {
            Column(
                Modifier.fillMaxWidth().background(PlumFill, RoundedCornerShape(20.dp)).padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Delivered gross profit", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(Pricing.rupees(n.deliveredProfit), color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                if (n.unpaidOrders > 0) {
                    Text("+ ${Pricing.rupees(n.unpaidProfit)} on ${n.unpaidOrders} delivered ${if (n.unpaidOrders == 1) "order" else "orders"} not yet paid for", color = Color.White, fontSize = 13.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Orders placed", "${n.ordersPlaced}", Modifier.weight(1f))
                StatCard(
                    "Received", Pricing.rupees(n.received), Modifier.weight(1f),
                    note = if (n.refundedToCustomers > 0) "after ${Pricing.rupees(n.refundedToCustomers)} refunded" else null,
                )
            }
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(
                    "Paid out", Pricing.rupees(n.paidOut), Modifier.weight(1f).fillMaxHeight(),
                    note = if (n.refundedByWholesalers > 0) "after ${Pricing.rupees(n.refundedByWholesalers)} refunded" else null,
                )
                StatCard(
                    "Unrealised profit", Pricing.rupees(n.unrealisedProfit), Modifier.weight(1f).fillMaxHeight(), highlight = true,
                    note = "${n.undeliveredOrders} ${if (n.undeliveredOrders == 1) "order" else "orders"} not delivered",
                )
            }
            Text("Unrealised profit counts all dates. Delivered profit counts orders delivered in the period.", color = Muted, fontSize = 11.sp)
        }
        OutlinedButton(
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Plum),
        ) {
            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
            Text("Settings", modifier = Modifier.padding(start = 8.dp), fontWeight = FontWeight.Bold)
        }
    }
    }
}

@Composable
private fun Section(title: String, trailing: @Composable (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(), color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
    }
}

/** Shown when the last backup is too old. "Tomorrow" puts it away for a day; nothing happens by itself. */
@Composable
private fun BackupReminderCard(c: AppContainer, onBackUp: () -> Unit) {
    val last by c.settings.lastBackupAt.collectAsStateWithLifecycle()
    val days by c.settings.backupReminderDays.collectAsStateWithLifecycle()
    val snoozed by c.settings.reminderSnoozedUntil.collectAsStateWithLifecycle()
    val sarees by remember { c.sarees.observe(0) }.collectAsStateWithLifecycle(emptyList())
    val now = System.currentTimeMillis()
    if (!com.saayu.collection.domain.BackupReminder.due(now, last, days, sarees.isNotEmpty(), snoozed)) return
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Plum),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Back up your data", fontWeight = FontWeight.Bold)
            Text(
                (if (last == 0L) "No verified backup yet." else "Last backup ${com.saayu.collection.domain.BackupReminder.daysSince(now, last)} days ago.") +
                    " A file kept only on this phone is lost with the phone.",
                color = Muted, fontSize = 13.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                com.saayu.collection.ui.theme.Button(onClick = onBackUp, modifier = Modifier.weight(1f)) { Text("Back up now") }
                androidx.compose.material3.OutlinedButton(
                    onClick = { c.settings.snoozeBackupReminder(com.saayu.collection.domain.BackupReminder.snooze(System.currentTimeMillis())) },
                    modifier = Modifier.weight(1f),
                ) { Text("Tomorrow") }
            }
        }
    }
}

@Composable
private fun MoneyHomeRow(label: String, sub: String, amount: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp)
            Text(sub, color = Muted, fontSize = 12.sp)
        }
        Text(Pricing.rupees(amount), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted)
    }
}

@Composable
private fun AttentionRow(label: String, count: Int, urgent: Boolean = false, onClick: () -> Unit) {
    val red = MaterialTheme.colorScheme.error
    val color = if (urgent && count > 0) red else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(if (urgent && count > 0) red else Plum.copy(alpha = if (count > 0) 1f else 0.35f), CircleShape))
        Text(label, modifier = Modifier.weight(1f).padding(start = 12.dp), fontSize = 15.sp)
        Text("$count", color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted)
    }
}

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier, primary: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (primary) PlumFill else MaterialTheme.colorScheme.surface,
        contentColor = if (primary) Color.White else MaterialTheme.colorScheme.onSurface,
        border = if (primary) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(vertical = 12.dp, horizontal = 4.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = if (primary) Color.White else Plum)
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
private fun PeriodSelector(selected: HomePeriod, onSelect: (HomePeriod) -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(Modifier.background(MaterialTheme.colorScheme.primaryContainer, shape).padding(3.dp)) {
        HomePeriod.entries.forEach { p ->
            val on = p == selected
            Text(
                p.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                color = if (on) Color.White else Plum,
                modifier = Modifier
                    .clip(shape)
                    .background(if (on) PlumFill else Color.Transparent)
                    .clickable { onSelect(p) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier, highlight: Boolean = false, note: String? = null) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, if (highlight) Plum else MaterialTheme.colorScheme.outlineVariant)
    val shape = RoundedCornerShape(16.dp)
    Card(modifier = modifier, colors = colors, border = border, shape = shape) {
        Column(Modifier.padding(16.dp)) {
            Text(label, color = Muted, fontSize = 13.sp)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (note != null) Text(note, color = Muted, fontSize = 11.sp)
        }
    }
}
