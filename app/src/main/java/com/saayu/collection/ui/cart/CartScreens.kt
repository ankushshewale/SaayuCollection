package com.saayu.collection.ui.cart

import com.saayu.collection.ui.stayAboveKeyboard
import com.saayu.collection.ui.theme.PlumFill
import com.saayu.collection.domain.CartRules
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.key
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShoppingCart
import com.saayu.collection.ui.theme.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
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
import com.saayu.collection.ui.ColorPhotoGrid
import com.saayu.collection.ui.ColorTile
import com.saayu.collection.ui.ColorViewer
import com.saayu.collection.ui.ColumnSwitch
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.orders.BottomActions
import com.saayu.collection.ui.orders.OrderThumb
import com.saayu.collection.ui.orders.PickerCard
import com.saayu.collection.ui.orders.methodLabel
import com.saayu.collection.ui.rememberStillSheetScroll
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.launch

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
        color = PlumFill,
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

/** Add to cart as a bottom sheet. It stays open after adding, so several colors can be added in a row. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AddToCartSheet(sareeId: Long, onDismiss: () -> Unit, onViewCart: () -> Unit, startColor: String = "") {
    val vm = appViewModel(key = "add-to-cart-$sareeId-$startColor") { AddToCartViewModel(it, sareeId, startColor) }
    val saree by vm.saree.collectAsStateWithLifecycle()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val color by vm.color.collectAsStateWithLifecycle()
    val quantity by vm.quantity.collectAsStateWithLifecycle()
    val conflict by vm.conflict.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val added = { Toast.makeText(context, "Added to cart", Toast.LENGTH_SHORT).show() }
    val refused = { Toast.makeText(context, "This supplier is archived", Toast.LENGTH_SHORT).show() }
    val settings = (context.applicationContext as com.saayu.collection.SaayuApp).container.settings
    var columns by remember { mutableStateOf(settings.colorColumns) }
    var viewing by remember { mutableStateOf<ColorTile?>(null) }
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }

    // The sheet brings its own shade, so the navigation dialog that hosts it must not add a second one.
    (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setDimAmount(0f)

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Add to cart", fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                CartIconButton(onViewCart)
            }
            if (conflict) {
                Text("Start a new cart?", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Your cart has sarees from another supplier. One order can only hold one supplier's sarees.", color = Muted)
                Button(onClick = { vm.startNewCart(added, refused) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Start a new cart with this saree") }
                TextButton(onClick = vm::keepCart, modifier = Modifier.fillMaxWidth()) { Text("Keep my cart") }
            } else {
                Column {
                    Text(saree?.name.orEmpty(), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(
                        listOfNotNull(saree?.code?.ifBlank { null }, saree?.let { Pricing.rupees(it.sellingPrice) }).joinToString(" \u00B7 "),
                        color = Muted, fontSize = 13.sp,
                    )
                }
                if (colors.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Color: $color", color = Muted, fontSize = 13.sp, maxLines = 2, modifier = Modifier.weight(1f))
                        ColumnSwitch(columns) { columns = it; settings.colorColumns = it }
                    }
                    ColorPhotoGrid(
                        colors, columns, picked = { it == color }, ticks = true, onTap = { vm.setColor(it.name) }, onExpand = { viewing = it },
                        modifier = Modifier.weight(1f, fill = false).nestedScroll(rememberStillSheetScroll()),
                        startAt = colors.indexOfFirst { it.name == startColor }.coerceAtLeast(0),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Quantity", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Stepper(quantity, vm::setQuantity)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.OutlinedButton(onClick = close, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Cancel") }
                    Button(onClick = { vm.add(added, refused) }, enabled = saree != null, modifier = Modifier.weight(1.6f).heightIn(min = 48.dp)) {
                        Text("Add to cart", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    viewing?.let { start ->
        ColorViewer(
            colors, start, buttonText = { if (it.name == color) "\u2713 Selected" else "Select" },
            picked = { it == color }, onPick = { vm.setColor(it.name) }, onClose = { viewing = null },
        )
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
fun CartScreen(onBack: () -> Unit, onBrowse: () -> Unit, onCheckout: () -> Unit, onOpenSaree: (Long) -> Unit = {}) {
    val vm = appViewModel(key = "cart") { CartViewModel(it) }
    val lines by vm.lines.collectAsStateWithLifecycle()
    val wholesaler by vm.wholesalerName.collectAsStateWithLifecycle()
    val archived by vm.archived.collectAsStateWithLifecycle()
    val total = lines.sumOf { it.total }

    Scaffold(
        topBar = {
            BackTopBar("Cart", onBack) {
                if (lines.isNotEmpty()) TextButton(onClick = vm::clear) { Text("Clear cart", color = Muted, fontWeight = FontWeight.SemiBold) }
            }
        },
        bottomBar = {
            if (lines.isNotEmpty()) {
                BottomActions {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Total", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(" \u00B7 ${sareeCount(lines.sumOf { it.item.quantity })}", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(Pricing.rupees(total), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Plum)
                    }
                    Button(onClick = onCheckout, enabled = !archived, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Continue", fontWeight = FontWeight.SemiBold) }
                }
            }
        },
    ) { padding ->
        if (lines.isEmpty()) {
            Column(Modifier.padding(padding).fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Your cart is empty", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Open a saree and tap Add to cart to start an order.", color = Muted)
                Button(onClick = onBrowse) { Text("Browse Catalogue") }
            }
            return@Scaffold
        }
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (wholesaler.isNotBlank()) Text("Supplier: $wholesaler", color = Muted, fontSize = 13.sp)
            if (archived) Text("This supplier is archived. Clear the cart, or reactivate the supplier to order.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            // The colors of one saree sit together, in the order the sarees were first added.
            lines.groupBy { it.item.sareeId }.forEach { (sareeId, group) ->
                key(sareeId) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (group.size == 1) SingleLine(group.first(), vm, onOpenSaree) else SareeGroup(group, vm, onOpenSaree)
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

private fun sareeCount(n: Int) = if (n == 1) "1 saree" else "$n sarees"

/** A saree with one line in the cart: photo, name and color, then price and quantity. */
@Composable
private fun SingleLine(line: CartLine, vm: CartViewModel, onOpenSaree: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).opensSaree(line, onOpenSaree),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            OrderThumb(line.cover, line.saree?.name ?: "?", 64)
            Column(Modifier.weight(1f)) {
                SareeName(line)
                val sub = listOfNotNull(line.saree?.code?.ifBlank { null }, line.item.colorName.ifBlank { null }).joinToString(" \u00B7 ")
                if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 12.sp)
            }
        }
        RemoveLine { vm.remove(line.item.id) }
    }
    PriceAndQuantity(line, vm)
}

/** Several colors of one saree: the name once, then a row for each color. */
@Composable
private fun SareeGroup(group: List<CartLine>, vm: CartViewModel, onOpenSaree: (Long) -> Unit) {
    val first = group.first()
    val pieces = group.sumOf { it.item.quantity }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).opensSaree(first, onOpenSaree)) {
        SareeName(first)
        Text(
            listOfNotNull(first.saree?.code?.ifBlank { null }, "${group.size} colors", if (pieces > group.size) sareeCount(pieces) else null).joinToString(" \u00B7 "),
            color = Muted, fontSize = 12.sp,
        )
    }
    group.forEach { line ->
        key(line.item.id) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OrderThumb(line.cover, line.saree?.name ?: "?", 64)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(line.item.colorName.ifBlank { "No color" }, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        RemoveLine { vm.remove(line.item.id) }
                    }
                    PriceAndQuantity(line, vm)
                }
            }
        }
    }
}

private fun Modifier.opensSaree(line: CartLine, open: (Long) -> Unit) =
    clickable(enabled = line.saree != null, onClickLabel = "Open saree") { line.saree?.let { open(it.id) } }

/** The name on one line, cut with "…" when it is longer. */
@Composable
private fun SareeName(line: CartLine) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(line.saree?.name ?: "Saree", fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (line.saree != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RemoveLine(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Muted, modifier = Modifier.size(18.dp))
    }
}

/** Price each and the quantity in one row, with the sum below when there is more than one. */
@Composable
private fun PriceAndQuantity(line: CartLine, vm: CartViewModel) {
    var priceText by remember(line.item.id) { mutableStateOf(line.item.unitPrice.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                value = priceText,
                onValueChange = { v ->
                    priceText = digitsOnly(v)
                    priceText.toIntOrNull()?.takeIf { it > 0 }?.let { vm.setPrice(line.item.id, it) }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(Plum),
                modifier = Modifier.width(92.dp).stayAboveKeyboard().semantics { contentDescription = "Price each" },
                decorationBox = { field ->
                    Row(
                        Modifier.height(40.dp).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text("\u20B9", fontSize = 14.sp, color = Muted)
                        field()
                    }
                },
            )
            Row(Modifier.height(40.dp).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape), verticalAlignment = Alignment.CenterVertically) {
                val q = line.item.quantity
                StepButton("\u2212", "Less", q > 1) { vm.setQuantity(line.item.id, q - 1) }
                Text("$q", fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 22.dp))
                StepButton("+", "More", q < CartRules.MAX_QUANTITY) { vm.setQuantity(line.item.id, q + 1) }
            }
        }
        if (line.item.quantity > 1) {
            Text("${line.item.quantity} \u00D7 ${Pricing.rupees(line.item.unitPrice)} = ${Pricing.rupees(line.total)}", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, fontSize = 18.sp, color = if (enabled) Plum else MaterialTheme.colorScheme.outlineVariant)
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
    val sources by vm.sources.collectAsStateWithLifecycle()
    // One order for each delivery address; what is left to collect after any advance chosen for it.
    val byAddress = lines.groupBy { form.lineAddress[it.item.id] ?: form.addressId }
    val originals = byAddress.mapValues { e -> e.value.sumOf { it.total } }
    val off = originals.mapValues { (address, sum) -> form.discount[address]?.input()?.rupees(sum)?.takeIf { it in 0 until sum } ?: 0 }
    val groups = originals.mapValues { (address, sum) -> sum - off.getValue(address) }
    val discounted = off.values.sum()
    val used = groups.keys.sumOf { form.advance[it].orEmpty().values.sum() }
    val part = form.part
    val taken = groups.keys.sumOf { form.cash[it]?.toIntOrNull() ?: 0 }
    val collect = if (part) taken else (total - discounted - used).coerceAtLeast(0)
    var pickCustomer by remember { mutableStateOf(false) }
    var confirmAdvance by remember { mutableStateOf(false) }
    /** The cart line whose address is being chosen, or -1 for the whole cart. */
    var pickAddressFor by remember { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = { BackTopBar("Customer and payment", onBack) },
        bottomBar = {
            BottomActions {
                Button(onClick = {
                    // Using an advance moves money, so it is shown once more first. Anything missing is reported as before.
                    val ready = form.customer != null && addresses.isNotEmpty() && (collect == 0 || form.paidConfirmed) &&
                        (!part || groups.all { (a, t) -> ((form.cash[a]?.toIntOrNull() ?: 0) + form.advance[a].orEmpty().values.sum()) in 1 until t })
                    if (used > 0 && ready) confirmAdvance = true else vm.place(onPlaced)
                }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Place order", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val c = form.customer
            if (c == null) PickerCard("", "", "Choose the customer") { pickCustomer = true }
            else Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Initials(c.name)
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        val sub = listOf(c.mobile, c.city).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
                        if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 13.sp)
                    }
                    Text("Change", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { pickCustomer = true })
                }
            }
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
                    if (discounted > 0) {
                        Row(Modifier.fillMaxWidth()) {
                            Text("Original price", modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Text(Pricing.rupees(total), fontSize = 14.sp)
                        }
                        Row(Modifier.fillMaxWidth()) {
                            Text("Discount", modifier = Modifier.weight(1f), fontSize = 14.sp)
                            Text("\u2212" + Pricing.rupees(discounted), fontSize = 14.sp)
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text(if (discounted > 0) "Customer pays" else "Order total", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(Pricing.rupees(total - discounted), fontWeight = FontWeight.Bold, color = Plum)
                    }
                    if (c != null) byAddress.forEach { (address, group) ->
                        key(address) {
                            if (byAddress.size > 1) Text("Order to ${addresses.firstOrNull { it.id == address }?.label ?: "?"}", color = Muted, fontSize = 13.sp)
                            com.saayu.collection.ui.money.DiscountFields(
                                originals.getValue(address), group.sumOf { (it.saree?.wholesalePrice ?: 0) * it.item.quantity },
                                form.discount[address] ?: com.saayu.collection.ui.money.DiscountText(),
                            ) { vm.setDiscount(address, it) }
                        }
                    }
                }
            }
            if (c != null) groups.forEach { (address, groupTotal) ->
                // What is chosen for the other order is not offered again here.
                val elsewhere = form.advance.filterKeys { it != address && it in groups }.values.flatMap { it.entries }.groupBy({ it.key }, { it.value })
                val free = sources.map { it.copy(available = it.available - (elsewhere[it.orderId]?.sum() ?: 0)) }
                if (groups.size > 1 && sources.isNotEmpty()) Text("Order to ${addresses.firstOrNull { it.id == address }?.label ?: "?"} \u00B7 ${Pricing.rupees(groupTotal)}", color = Muted, fontSize = 13.sp)
                com.saayu.collection.ui.money.UseBalanceCard("advance", free, form.advance[address].orEmpty(), groupTotal) { vm.setAdvance(address, it) }
            }
            if (c != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!part, { vm.change { it.copy(part = false, paidConfirmed = false) } }, { Text("Full advance") })
                FilterChip(part, { vm.change { it.copy(part = true, paidConfirmed = false) } }, { Text("Part payment") })
            }
            if (!part && collect == 0 && used > 0) Text("Paid from advance. Nothing to collect.", fontWeight = FontWeight.SemiBold)
            else Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (part) "Part payment" else "Full payment in advance", fontWeight = FontWeight.SemiBold)
                    if (!part) Text("Collect ${Pricing.rupees(collect)} before placing the order.", color = Muted, fontSize = 13.sp)
                    else groups.forEach { (address, groupTotal) ->
                        key(address) {
                            val now = (form.cash[address]?.toIntOrNull() ?: 0) + form.advance[address].orEmpty().values.sum()
                            val cost = byAddress[address].orEmpty().sumOf { (it.saree?.wholesalePrice ?: 0) * it.item.quantity }
                            if (groups.size > 1) Text("Order to ${addresses.firstOrNull { it.id == address }?.label ?: "?"} \u00B7 ${Pricing.rupees(groupTotal)}", color = Muted, fontSize = 13.sp)
                            com.saayu.collection.ui.Field(
                                "Advance you are taking", form.cash[address].orEmpty(),
                                { v -> vm.change { it.copy(cash = it.cash + (address to v.filter { d -> d.isDigit() }.take(7)), paidConfirmed = false) } },
                                Modifier.fillMaxWidth(), androidx.compose.ui.text.input.KeyboardType.Number, prefix = "\u20B9",
                            )
                            Text("Still to receive ${Pricing.rupees((groupTotal - now).coerceAtLeast(0))}", fontWeight = FontWeight.SemiBold)
                            if (now > 0 && now < cost) {
                                Text("The advance is below your cost of ${Pricing.rupees(cost)}. Pay the supplier only after the balance arrives.", color = com.saayu.collection.ui.theme.Amber, fontSize = 13.sp)
                            }
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PayMethod.entries.forEach { m -> FilterChip(form.method == m, { vm.change { it.copy(method = m) } }, { Text(methodLabel(m)) }) }
                    }
                    Row(Modifier.fillMaxWidth().clickable { vm.change { it.copy(paidConfirmed = !it.paidConfirmed) } }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = form.paidConfirmed, onCheckedChange = { v -> vm.change { it.copy(paidConfirmed = v) } })
                        Text("I received ${if (part) "" else if (used > 0) "the " else "the full "}${Pricing.rupees(collect)}")
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }

    if (confirmAdvance && used > 0) {
        val use = com.saayu.collection.domain.Money.advanceUse(total - discounted, sources.associate { it.orderId to it.available }, groups.keys.map { form.advance[it].orEmpty() })
        com.saayu.collection.ui.ConfirmSheet(
            "Place this order?", "", onDismiss = { confirmAdvance = false }, confirm = "Place order",
            onConfirm = { confirmAdvance = false; vm.place(onPlaced) }, dismiss = "Back",
        ) {
            lines.forEach { l ->
                com.saayu.collection.ui.money.SareeLine(
                    l.cover, l.mainOnly, l.saree?.name.orEmpty(),
                    listOfNotNull(l.item.colorName.ifBlank { null }, "\u00D7 ${l.item.quantity}", Pricing.rupees(l.total)).joinToString(" \u00B7 "),
                )
            }
            com.saayu.collection.ui.money.AmountRow("Order total", Pricing.rupees(total - discounted))
            use.perSource.forEach { (order, amount) -> com.saayu.collection.ui.money.AmountRow("From advance (#$order)", Pricing.rupees(amount)) }
            com.saayu.collection.ui.money.AmountRow("Cash received now", Pricing.rupees(if (part) taken else use.cash), strong = true)
            if (part) com.saayu.collection.ui.money.AmountRow("Still to receive", Pricing.rupees((total - discounted - used - taken).coerceAtLeast(0)))
            com.saayu.collection.ui.money.AmountRow("Advance left", Pricing.rupees(use.left))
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
    if (pickCustomer) CustomerSheet(customers, onDismiss = { pickCustomer = false }, onPick = { vm.pickCustomer(it); pickCustomer = false },
        onCreate = { vm.createCustomer(it); pickCustomer = false })
}
