package com.saayu.collection.ui.cart

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.theme.Blush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.PayMethod
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.orders.BottomActions
import com.saayu.collection.ui.orders.CustomerDialog
import com.saayu.collection.ui.orders.OrderThumb
import com.saayu.collection.ui.orders.PickerCard
import com.saayu.collection.ui.orders.methodLabel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

/** Cart icon with an item-count badge, for the top right of a screen header. */
@Composable
fun CartIconButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val vm = appViewModel(key = "cart-bar") { CartBarViewModel(it) }
    val count = vm.summary.collectAsStateWithLifecycle().value.first
    androidx.compose.material3.IconButton(onClick = onClick, modifier = modifier) {
        androidx.compose.material3.BadgedBox(badge = {
            if (count > 0) androidx.compose.material3.Badge { Text("$count") }
        }) {
            Icon(Icons.Filled.ShoppingCart, contentDescription = "Open cart")
        }
    }
}

/** Shown above the tabs while the cart holds something, like a shopping app. */
@Composable
fun CartBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val vm = appViewModel(key = "cart-bar") { CartBarViewModel(it) }
    val (count, total) = vm.summary.collectAsStateWithLifecycle().value
    if (count == 0) return
    Surface(
        onClick = onClick,
        color = Plum,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = Color.White)
            Text(
                "  $count ${if (count == 1) "item" else "items"} \u00B7 ${Pricing.rupees(total)}",
                color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
            )
            Text("View cart", color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddToCartDialogContent(sareeId: Long, onDismiss: () -> Unit, onViewCart: () -> Unit) {
    val vm = appViewModel(key = "add-to-cart-$sareeId") { AddToCartViewModel(it, sareeId) }
    val saree by vm.saree.collectAsStateWithLifecycle()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val color by vm.color.collectAsStateWithLifecycle()
    val quantity by vm.quantity.collectAsStateWithLifecycle()
    val conflict by vm.conflict.collectAsStateWithLifecycle()
    val cartCount by vm.cartCount.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val added = {
        Toast.makeText(context, "Added to cart", Toast.LENGTH_SHORT).show()
        onDismiss()
    }
    Surface(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (conflict) {
                Text("Start a new cart?", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Your cart has sarees from another wholesaler. One order can only hold one wholesaler's sarees.", color = Muted)
                Button(onClick = { vm.startNewCart(added) }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Start a new cart with this saree") }
                TextButton(onClick = vm::keepCart, modifier = Modifier.fillMaxWidth()) { Text("Keep my cart") }
            } else {
                Text("Add to cart", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Column {
                    Text(saree?.name.orEmpty(), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        listOfNotNull(saree?.code?.ifBlank { null }, saree?.let { Pricing.rupees(it.sellingPrice) }).joinToString(" \u00B7 "),
                        color = Muted, fontSize = 13.sp,
                    )
                }
                val chosen = colors.firstOrNull { it.name == color }
                if (chosen?.photo != null) {
                    Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(16.dp)).background(Blush), contentAlignment = Alignment.Center) {
                        PhotoImage(chosen.photo, Modifier.fillMaxWidth().height(240.dp), maxSide = 900, contentScale = ContentScale.Fit)
                    }
                }
                if (colors.isNotEmpty()) {
                    Text(if (color.isBlank()) "Color" else "Color: $color", color = Muted, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        colors.forEach { option ->
                            val selected = option.name == color
                            Column(
                                Modifier.width(72.dp).clickable { vm.setColor(option.name) },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Box(
                                    Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(Blush)
                                        .border(if (selected) 3.dp else 1.dp, if (selected) Plum else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                                ) {
                                    if (option.photo != null) PhotoImage(option.photo, Modifier.size(64.dp), maxSide = 200)
                                }
                                Text(option.name, fontSize = 12.sp, maxLines = 1, color = if (selected) Plum else Muted, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quantity", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Stepper(quantity, vm::setQuantity)
                }
                Button(onClick = { vm.add(added) }, enabled = saree != null, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Add to cart", fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    if (cartCount > 0) TextButton(onClick = onViewCart) { Text("View cart ($cartCount)") }
                }
            }
        }
    }
}

@Composable
private fun Stepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onChange(value - 1) }, enabled = value > 1) { Text("\u2212") }
        Text("$value", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 12.dp))
        OutlinedButton(onClick = { onChange(value + 1) }) { Text("+") }
    }
}

@Composable
fun CartScreen(onBack: () -> Unit, onBrowse: () -> Unit, onCheckout: () -> Unit) {
    val vm = appViewModel(key = "cart") { CartViewModel(it) }
    val lines by vm.lines.collectAsStateWithLifecycle()
    val wholesaler by vm.wholesalerName.collectAsStateWithLifecycle()
    val total = lines.sumOf { it.total }

    Scaffold(
        topBar = { BackTopBar("Cart", onBack) },
        bottomBar = {
            if (lines.isNotEmpty()) {
                BottomActions {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(Pricing.rupees(total), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Plum)
                    }
                    Button(onClick = onCheckout, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Continue", fontWeight = FontWeight.SemiBold) }
                }
            }
        },
    ) { padding ->
        if (lines.isEmpty()) {
            Column(Modifier.padding(padding).fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your cart is empty", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Open a saree and tap Add to cart to start an order.", color = Muted)
                Button(onClick = onBrowse) { Text("Browse sarees") }
            }
            return@Scaffold
        }
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (wholesaler.isNotBlank()) Text("Wholesaler: $wholesaler", color = Muted, fontSize = 13.sp)
            lines.forEach { line ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            OrderThumb(line.cover, line.saree?.name ?: "?", 56)
                            Column(Modifier.weight(1f)) {
                                Text(line.saree?.name ?: "Saree", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(listOfNotNull(line.saree?.code?.ifBlank { null }, line.item.colorName.ifBlank { null }).joinToString(" \u00B7 "), color = Muted, fontSize = 13.sp)
                            }
                            Text("Remove", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.remove(line.item.id) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            var priceText by remember(line.item.id) { mutableStateOf(line.item.unitPrice.toString()) }
                            Field("Price each", priceText, { v ->
                                priceText = digitsOnly(v)
                                priceText.toIntOrNull()?.takeIf { it > 0 }?.let { vm.setPrice(line.item.id, it) }
                            }, Modifier.weight(1f), KeyboardType.Number, prefix = "\u20B9")
                            Stepper(line.item.quantity) { vm.setQuantity(line.item.id, it) }
                        }
                        if (line.item.quantity > 1) {
                            Text("${line.item.quantity} \u00D7 ${Pricing.rupees(line.item.unitPrice)} = ${Pricing.rupees(line.total)}", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            TextButton(onClick = vm::clear, modifier = Modifier.fillMaxWidth()) { Text("Clear cart", color = Muted) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckoutScreen(onBack: () -> Unit, onPlaced: (orderId: Long, paidInFull: Boolean) -> Unit, onAddAddress: (customerId: Long) -> Unit = {}) {
    val vm = appViewModel(key = "checkout") { CheckoutViewModel(it) }
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val addresses by vm.addresses.collectAsStateWithLifecycle()
    var pickCustomer by remember { mutableStateOf(false) }
    /** The cart line whose address is being chosen, or -1 for the whole cart. */
    var pickAddressFor by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = { BackTopBar("Customer and payment", onBack) },
        bottomBar = {
            BottomActions {
                Button(onClick = { vm.place(onPlaced) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Place order", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val c = form.customer
            PickerCard(c?.name.orEmpty(), c?.mobile.orEmpty(), "Choose the customer") { pickCustomer = true }
            if (c != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    val chosen = addresses.firstOrNull { it.id == form.addressId }
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (chosen == null) "Deliver to" else "Deliver to \u00B7 ${chosen.label}", color = Muted, fontSize = 13.sp)
                            if (chosen == null) Text("No address saved for this customer", color = MaterialTheme.colorScheme.error)
                            else {
                                val who = listOf(chosen.receiverName, chosen.receiverMobile).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
                                if (who.isNotBlank()) Text(who, fontWeight = FontWeight.SemiBold)
                                Text(chosen.text)
                            }
                        }
                        Text(if (chosen == null) "Add" else "Change", color = Plum, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { if (chosen == null) onAddAddress(c.id) else pickAddressFor = -1L })
                    }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    lines.forEach { l ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(
                                listOfNotNull(l.saree?.name, l.item.colorName.ifBlank { null }, if (l.item.quantity > 1) "\u00D7${l.item.quantity}" else null).joinToString(" \u00B7 "),
                                modifier = Modifier.weight(1f), fontSize = 14.sp,
                            )
                            Text(Pricing.rupees(l.total), fontSize = 14.sp)
                        }
                        if (addresses.size > 1) {
                            val to = addresses.firstOrNull { it.id == (form.lineAddress[l.item.id] ?: form.addressId) }
                            Text("To ${to?.label ?: "?"}  \u00B7  change", color = Plum, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { pickAddressFor = l.item.id })
                        }
                    }
                    val orderCount = lines.map { form.lineAddress[it.item.id] ?: form.addressId }.distinct().size
                    if (orderCount > 1) Text("These go to $orderCount addresses, so $orderCount orders will be placed.", color = Muted, fontSize = 13.sp)
                    Row(Modifier.fillMaxWidth()) {
                        Text("Order total", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(Pricing.rupees(total), fontWeight = FontWeight.Bold, color = Plum)
                    }
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Full payment in advance", fontWeight = FontWeight.SemiBold)
                    Text("Collect ${Pricing.rupees(total)} before placing the order.", color = Muted, fontSize = 13.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PayMethod.entries.forEach { m -> FilterChip(form.method == m, { vm.change { it.copy(method = m) } }, { Text(methodLabel(m)) }) }
                    }
                    Row(Modifier.fillMaxWidth().clickable { vm.change { it.copy(paidConfirmed = !it.paidConfirmed) } }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = form.paidConfirmed, onCheckedChange = { v -> vm.change { it.copy(paidConfirmed = v) } })
                        Text("I received the full ${Pricing.rupees(total)}")
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }

    pickAddressFor?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pickAddressFor = null },
            title = { Text(if (target == -1L) "Deliver to" else "Deliver this saree to") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    addresses.forEach { a ->
                        Column(Modifier.fillMaxWidth().clickable { if (target == -1L) vm.setAddress(a) else vm.setLineAddress(target, a); pickAddressFor = null }.padding(vertical = 4.dp)) {
                            Text(a.label, fontWeight = FontWeight.SemiBold)
                            Text(a.text, color = Muted, fontSize = 13.sp)
                        }
                    }
                    form.customer?.let { cu -> TextButton(onClick = { pickAddressFor = null; onAddAddress(cu.id) }) { Text("+ Add address", color = Plum, fontWeight = FontWeight.Bold) } }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickAddressFor = null }) { Text("Close") } },
        )
    }
    if (pickCustomer) CustomerDialog(customers, onDismiss = { pickCustomer = false }, onPick = { vm.pickCustomer(it); pickCustomer = false },
        onCreate = { n, m, a, ci, p, t, d, st, l -> vm.createCustomer(n, m, a, ci, p, t, d, st, l); pickCustomer = false })
}
