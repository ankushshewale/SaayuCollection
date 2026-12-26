package com.saayu.collection.ui.money

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.data.SareeOrder
import com.saayu.collection.data.SplitPlan
import com.saayu.collection.domain.Money
import com.saayu.collection.domain.MoveRange
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.FormSheet
import com.saayu.collection.ui.MainPhotoNote
import com.saayu.collection.ui.OrderPicThumb
import com.saayu.collection.ui.SareeThumb
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.orders.OrderItemRow
import com.saayu.collection.ui.orders.formatDay
import com.saayu.collection.ui.orders.methodLabel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.PlumDark

/** One full-width line per reason, so no label is squeezed at any width or text size. */
@Composable
private fun ReasonChoices(reason: String, onReason: (String) -> Unit, note: String, onNote: (String) -> Unit) {
    Text("Why?", fontWeight = FontWeight.Bold, fontSize = 13.sp)
    Column(
        Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp)).selectableGroup(),
    ) {
        listOf(Money.OUT_OF_STOCK, Money.CUSTOMER_CANCELLED, Money.OTHER).forEach { r ->
            val on = reason == r
            Row(
                Modifier.fillMaxWidth()
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .selectable(selected = on, role = Role.RadioButton) { onReason(r) }
                    .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = on, onClick = null)
                Text(r, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
            }
        }
    }
    if (reason == Money.OTHER) Field("What happened", note, onNote)
}

/** At a narrow width with large text the name goes under the photo, so it is not squeezed into a thin column. */
@Composable
internal fun narrowForPhotos(): Boolean = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 260f

/** A saree line with its photo. [lead] is a checkbox, or nothing. */
@Composable
fun SareeLine(path: String?, mainOnly: Boolean, name: String, sub: String, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null) {
    val words: @Composable () -> Unit = {
        Text(name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 13.sp)
        MainPhotoNote(mainOnly)
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        lead?.invoke()
        BesideOrAbove({ SareeThumb(path) }, Modifier.weight(1f), words)
    }
}

/** The photo beside the words, or above them when the screen is narrow for the text size. */
@Composable
fun BesideOrAbove(pic: @Composable () -> Unit, modifier: Modifier = Modifier, words: @Composable () -> Unit) {
    if (narrowForPhotos()) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) { pic(); words() }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pic()
            Column(Modifier.weight(1f)) { words() }
        }
    }
}

private fun colorTimes(color: String, quantity: Int) = listOfNotNull(color.ifBlank { null }, "\u00D7 $quantity").joinToString(" ")

private fun fullReason(reason: String, note: String) =
    if (reason == Money.OTHER && note.isNotBlank()) "${Money.OTHER}: ${note.trim()}" else reason

/** Cancel the whole order: what stays on record, and why. */
@Composable
fun CancelSheet(items: List<OrderItemRow>, paid: Int, paidOut: Int, onDismiss: () -> Unit, onCancel: (reason: String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    FormSheet("Cancel this order?", "Cancel order", onButton = { onCancel(fullReason(reason, note)) }, onDismiss = onDismiss, enabled = reason.isNotEmpty()) {
        items.forEach { r -> SareeLine(r.cover, r.mainOnly, r.saree?.name ?: "Saree removed", colorTimes(r.item.colorName, r.item.quantity)) }
        ReasonChoices(reason, { reason = it }, note, { note = it })
        if (paid > 0) Text("${Pricing.rupees(paid)} from the customer stays as their advance.", fontSize = 14.sp)
        if (paidOut > 0) Text("${Pricing.rupees(paidOut)} you paid stays as credit with the supplier.", fontSize = 14.sp)
        Text("No money is received or paid.", color = Muted, fontSize = 13.sp)
    }
}

/**
 * Pick the unavailable sarees, then check the money before anything is saved. [plan] works out what the choice
 * would do; [onSave] writes it.
 */
@Composable
fun OutOfStockSheet(
    items: List<OrderItemRow>, plan: suspend (Map<Long, Int>) -> SplitPlan?, error: String?, onDismiss: () -> Unit,
    onSave: (units: Map<Long, Int>, reason: String, plan: SplitPlan, customerMoney: Int?, wholesalerMoney: Int?) -> Unit,
) {
    var units by remember { mutableStateOf(emptyMap<Long, Int>()) }
    var reason by remember { mutableStateOf(Money.OUT_OF_STOCK) }
    var note by remember { mutableStateOf("") }
    var review by remember { mutableStateOf(false) }
    var customer by remember { mutableStateOf("") }
    var wholesaler by remember { mutableStateOf("") }
    val p by produceState<SplitPlan?>(null, units, items) { value = plan(units) }
    val now = p
    if (!review) {
        FormSheet("Which are out of stock?", "Review", onButton = { review = true }, onDismiss = onDismiss, enabled = now != null) {
            Text("The rest of the order stays as it is.", color = Muted, fontSize = 13.sp)
            items.forEach { r ->
                val id = r.item.id
                val n = units[id] ?: 0
                fun set(v: Int) { units = if (v <= 0) units - id else units + (id to v.coerceAtMost(r.item.quantity)) }
                MoneyCard {
                    SareeLine(
                        r.cover, r.mainOnly, r.saree?.name ?: "Saree removed",
                        listOfNotNull(r.item.colorName.ifBlank { null }, "${r.item.quantity} \u00D7 ${Pricing.rupees(r.item.unitPrice)}").joinToString(" \u00B7 "),
                        Modifier.toggleable(value = n > 0, role = Role.Checkbox) { set(if (it) 1 else 0) },
                    ) { Checkbox(checked = n > 0, onCheckedChange = null) }
                    if (n > 0 && r.item.quantity > 1) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { set(n - 1) }) { Icon(Icons.Filled.Remove, contentDescription = "Fewer") }
                            Text("$n", fontWeight = FontWeight.Bold)
                            IconButton(onClick = { set(n + 1) }, enabled = n < r.item.quantity) { Icon(Icons.Filled.Add, contentDescription = "More") }
                            Text("of ${r.item.quantity} unavailable", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            ReasonChoices(reason, { reason = it }, note, { note = it })
        }
    } else if (now != null) {
        fun value(range: MoveRange, typed: String): Int? = if (range.fixed) range.min else typed.toIntOrNull()?.takeIf { it in range.min..range.max }
        val c = if (now.whole) 0 else value(now.customer, customer)
        val w = if (now.whole) 0 else value(now.wholesaler, wholesaler)
        val count = units.values.sum()
        FormSheet(
            "Check before saving", if (now.whole) "Cancel the order" else "Cancel $count ${if (count == 1) "saree" else "sarees"}",
            onButton = { onSave(units, fullReason(reason, note), now, if (now.customer.fixed) null else c, if (now.wholesaler.fixed) null else w) },
            onDismiss = onDismiss, enabled = c != null && w != null,
        ) {
            Text("Being cancelled", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            items.filter { (units[it.item.id] ?: 0) > 0 }.forEach { r ->
                SareeLine(r.cover, r.mainOnly, r.saree?.name ?: "Saree removed", colorTimes(r.item.colorName, units.getValue(r.item.id)))
            }
            if (now.whole) {
                Text("Every saree is chosen, so the whole order is cancelled.")
                if (now.paid > 0) AmountRow("Customer advance", Pricing.rupees(now.paid))
                if (now.paidOut > 0) AmountRow("Supplier credit", Pricing.rupees(now.paidOut))
            } else {
                if (!now.customer.fixed) {
                    Text("Only part is paid. How much of the customer's money goes with these sarees? ${Pricing.rupees(now.customer.min)} to ${Pricing.rupees(now.customer.max)}.", fontSize = 14.sp)
                    Field("Customer money", customer, { customer = digitsOnly(it).take(7) }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
                }
                if (!now.wholesaler.fixed) {
                    Text("How much of your payment goes with them? ${Pricing.rupees(now.wholesaler.min)} to ${Pricing.rupees(now.wholesaler.max)}.", fontSize = 14.sp)
                    Field("Supplier money", wholesaler, { wholesaler = digitsOnly(it).take(7) }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
                }
                MoneyCard {
                    Text("Stays on this order", fontWeight = FontWeight.Bold)
                    AmountRow("Sells for", Pricing.rupees(now.newSelling))
                    AmountRow("Costs", Pricing.rupees(now.newCost))
                    if (c != null) AmountRow("Customer paid", Pricing.rupees(now.paid - c))
                    if (w != null) AmountRow("You paid", Pricing.rupees(now.paidOut - w))
                }
                MoneyCard {
                    Text("Cancelled", fontWeight = FontWeight.Bold)
                    AmountRow("Sells for", Pricing.rupees(now.removedSelling))
                    AmountRow("Costs", Pricing.rupees(now.removedCost))
                    if (c != null) AmountRow("Customer advance", Pricing.rupees(c))
                    if (w != null) AmountRow("Supplier credit", Pricing.rupees(w))
                }
            }
            Text("No money is received or paid.", color = Muted, fontSize = 13.sp)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            OutlinedButton(onClick = { review = false }, modifier = Modifier.fillMaxWidth()) { Text("Back") }
        }
    }
}

@Composable
private fun LinkRow(orderId: Long, title: String, sub: String, onClick: () -> Unit) {
    MoneyCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OrderPicThumb(orderId)
            Column(Modifier.weight(1f)) {
                Text("$title  \u203A", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(sub, color = Muted, fontSize = 13.sp)
                com.saayu.collection.ui.MainPhotoNote(com.saayu.collection.ui.orderPics(orderId).firstOrNull()?.pic?.mainOnly == true)
            }
        }
    }
}

/** Links, balances and actions for an order that was cancelled or had sarees taken out. */
@Composable
fun OrderMoneySection(
    order: SareeOrder, m: com.saayu.collection.data.OrderMoney, customerName: String, wholesalerName: String,
    onOpenOrder: (Long) -> Unit, onReview: () -> Unit, onRefundCustomer: () -> Unit, onRefundWholesaler: () -> Unit,
    onConfirmHeld: () -> Unit,
    onTellCustomer: () -> Unit, onTellWholesaler: () -> Unit, onUndo: () -> Unit,
) {
    m.parts.forEach { part ->
        LinkRow(
            part.id,
            if (part.undoneAt != null) "Cancellation undone: order #${part.id}" else "Cancelled part: order #${part.id}",
            listOfNotNull(Pricing.rupees(part.sellingPrice), part.cancelReason.ifBlank { null }, part.cancelledAt?.let { formatDay(it) }).joinToString(" \u00B7 "),
        ) { onOpenOrder(part.id) }
    }
    fun moved(r: com.saayu.collection.domain.Money.Reuse) = listOfNotNull(
        "${Pricing.rupees(r.advance)} advance".takeIf { r.advance > 0 }, "${Pricing.rupees(r.credit)} credit".takeIf { r.credit > 0 },
    ).joinToString(" and ")
    m.replaces.forEach { r -> LinkRow(r.orderId, "Replacement for order #${r.orderId}", "Uses ${moved(r)} from it") { onOpenOrder(r.orderId) } }
    m.replacedBy.forEach { r -> LinkRow(r.orderId, "Replaced by order #${r.orderId}", "Used ${moved(r)}") { onOpenOrder(r.orderId) } }
    m.original?.let { LinkRow(it.id, "Taken out of order #${it.id}", if (order.undoneAt != null) "Put back. Nothing is owed either way." else "The rest of that order is still going ahead") { onOpenOrder(it.id) } }
    if (m.needsReview) {
        MoneyCard {
            Text("Payments not reviewed yet", fontWeight = FontWeight.Bold)
            Text("Say what happened to this money before it can be used.", color = Muted, fontSize = 13.sp)
            Button(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text("Review old orders") }
        }
    }
    if (m.advance > 0) {
        MoneyCard {
            AmountRow("Customer advance", Pricing.rupees(m.advance), strong = true)
            Text("You are holding this for $customerName. It can be used on their next order.", color = Muted, fontSize = 13.sp)
            OutlinedButton(onClick = onRefundCustomer) { Text("Refund customer") }
            if (order.status != com.saayu.collection.data.OrderStatus.CANCELLED) {
                androidx.compose.material3.TextButton(onClick = onConfirmHeld) { Text("Send advance confirmation") }
                m.holds.forEach { h ->
                    Text(
                        listOfNotNull(
                            when (h.kind) {
                                com.saayu.collection.data.HoldKind.KEPT -> "Kept as advance, agreed"
                                com.saayu.collection.data.HoldKind.REAPPLIED -> "Reapplied to this order, agreed"
                                com.saayu.collection.data.HoldKind.USED -> "Used on another order"
                                com.saayu.collection.data.HoldKind.REFUNDED -> "Refunded from the advance"
                            },
                            formatDay(h.at), Pricing.rupees(h.amount),
                            if (h.kind == com.saayu.collection.data.HoldKind.REAPPLIED) "total ${Pricing.rupees(h.oldTotal)} \u2192 ${Pricing.rupees(h.newTotal)}" else null,
                        ).joinToString(" \u00B7 "),
                        color = Muted, fontSize = 12.sp,
                    )
                }
            }
        }
    }
    if (m.credit > 0) {
        MoneyCard {
            AmountRow("Supplier credit", Pricing.rupees(m.credit), strong = true)
            Text("$wholesalerName is holding this for you.", color = Muted, fontSize = 13.sp)
            OutlinedButton(onClick = onRefundWholesaler) { Text("Supplier refunded me") }
        }
    }
    if (order.status == com.saayu.collection.data.OrderStatus.CANCELLED && order.undoneAt == null && order.cancelReason.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onTellCustomer, modifier = Modifier.weight(1f)) { Text("Tell customer") }
            OutlinedButton(onClick = onTellWholesaler, modifier = Modifier.weight(1f)) { Text("Tell supplier") }
        }
    }
    if (order.splitFromOrderId != 0L && order.undoneAt == null) {
        OutlinedButton(onClick = onUndo, enabled = m.undoBlocker == null, modifier = Modifier.fillMaxWidth()) { Text("Undo this cancellation") }
        m.undoBlocker?.let { Text(it, color = Muted, fontSize = 12.sp) }
    }
    if (m.history.any { it.kind != com.saayu.collection.data.PaymentKind.CASH } || (order.status == com.saayu.collection.data.OrderStatus.CANCELLED && m.history.isNotEmpty())) {
        MoneyCard {
            Text("MONEY HISTORY", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            m.history.forEach { p ->
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(Money.label(p), fontSize = 13.sp)
                        Text(
                            listOfNotNull(formatDay(p.paidAt), if (p.kind == com.saayu.collection.data.PaymentKind.TRANSFER) null else methodLabel(p.method), p.note.ifBlank { null }).joinToString(" \u00B7 "),
                            color = Muted, fontSize = 12.sp,
                        )
                    }
                    Text(Pricing.rupees(p.amount), fontWeight = FontWeight.Bold, color = PlumDark, fontSize = 13.sp)
                }
            }
        }
    }
}
