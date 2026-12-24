package com.saayu.collection.ui.customers

import androidx.compose.foundation.clickable
import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.remember
import com.saayu.collection.ui.SectionTitle
import com.saayu.collection.ui.FillFromRow
import com.saayu.collection.ui.ConfirmSheet
import com.saayu.collection.ui.FormSheet
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.StatusPill
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.orders.OrderStatePill
import com.saayu.collection.ui.orders.OrderThumb
import com.saayu.collection.ui.orders.formatDay
import com.saayu.collection.ui.orders.openWhatsApp
import com.saayu.collection.ui.theme.AmberSoft
import com.saayu.collection.ui.theme.Amber
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun Avatar(name: String, size: Int) {
    Box(Modifier.size(size.dp).background(Blush, CircleShape), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = PlumDark, fontWeight = FontWeight.Bold, fontSize = (size * 0.4).sp)
    }
}

/** The Customers tab. */
@Composable
fun CustomersScreen(onAdd: () -> Unit, onOpen: (Long) -> Unit, onOpenCart: () -> Unit = {}) {
    val vm = appViewModel { CustomersViewModel(it) }
    val customers by vm.customers.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val counts by vm.counts.collectAsStateWithLifecycle()

    // Search works like the Catalogue's: hidden behind its icon, and closing it clears the text.
    var searchOpened by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val searchOpen = searchOpened || query.isNotEmpty()
    var focusSearch by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    fun closeSearch() {
        searchOpened = false
        focusManager.clearFocus()
        vm.setQuery("")
    }
    androidx.activity.compose.BackHandler(enabled = searchOpen) { closeSearch() }

    // The tab bar scaffold already pads for the system bars.
    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0)) { padding ->
        Column(Modifier.padding(padding)) {
        // Title, search and filters stay put while the customers scroll under them.
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            run {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Customers", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    com.saayu.collection.ui.SearchIcon(searchOpen) {
                        if (searchOpen) closeSearch() else { searchOpened = true; focusSearch = true }
                    }
                    com.saayu.collection.ui.cart.CartIconButton(onOpenCart)
                    FilledIconButton(onClick = onAdd, colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = PlumFill, contentColor = androidx.compose.ui.graphics.Color.White)) { Icon(Icons.Filled.Add, contentDescription = "Add customer") }
                }
            }
            com.saayu.collection.ui.SearchBox(
                visible = searchOpen, value = query, placeholder = "Search name or phone",
                onChange = vm::setQuery, onClose = ::closeSearch, focus = focusSearch, onFocused = { focusSearch = false },
            )
            run {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CustomerFilter.entries.toList()) { f ->
                        FilterChip(selected = filter == f, onClick = { vm.setFilter(f) }, label = { Text("${f.label} ${counts[f] ?: 0}") })
                    }
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (customers.isEmpty()) {
                item {
                    Text(
                        if ((counts[CustomerFilter.ALL] ?: 0) == 0) "No customers yet. Tap + to add one." else "No customers match.",
                        color = Muted, modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(customers, key = { it.customer.id }) { r ->
                Card(
                    onClick = { onOpen(r.customer.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Avatar(r.customer.name, 48)
                        Column(Modifier.weight(1f)) {
                            Text(r.customer.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                listOfNotNull(
                                    r.customer.mobile.ifBlank { null },
                                    if (r.addressCount == 1) "1 address" else "${r.addressCount} addresses",
                                    r.lastOrderAt?.let { "last ${formatDay(it)}" },
                                ).joinToString(" \u00B7 "),
                                color = Muted, fontSize = 13.sp,
                            )
                            if (r.advance > 0) StatusPill("Advance ${Pricing.rupees(r.advance)}", AmberSoft, Amber, Modifier.padding(top = 4.dp))
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (r.orderCount == 1) "1 order" else "${r.orderCount} orders", fontWeight = FontWeight.Bold)
                            if (r.owes) StatusPill("Owes payment", Blush, PlumDark)
                            else if (r.isRepeat) StatusPill("Repeat", AmberSoft, Amber)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
fun CustomerDetailScreen(
    customerId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onEditAddress: (Long, Long) -> Unit = { _, _ -> },
    onOpenOrder: (Long) -> Unit,
    onNewOrder: (Long) -> Unit,
) {
    val vm = appViewModel(key = "customer-$customerId") { CustomerDetailViewModel(it, customerId) }
    val detail by vm.detail.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val d = detail
    var confirmDelete by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var cannotDelete by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var refunding by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
    var deleteAddress by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.saayu.collection.data.CustomerAddress?>(null) }

    Scaffold(
        topBar = { BackTopBar("Customer", onBack) },
        bottomBar = {
            if (d != null) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Button(onClick = { onNewOrder(customerId) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text("New order for ${d.customer.name.substringBefore(' ')}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) { padding ->
        if (d == null) {
            Text("Customer not found", color = Muted, modifier = Modifier.padding(padding).padding(24.dp))
            return@Scaffold
        }
        val c = d.customer
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // With large text on a narrow phone, Edit goes below so the name, number and amount are not split.
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val narrow = config.screenWidthDp / config.fontScale < 240f
            val edit: @androidx.compose.runtime.Composable () -> Unit = {
                OutlinedButton(onClick = { onEdit(c.id) }) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Edit")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Avatar(c.name, if (narrow) 48 else 72)
                Column(Modifier.weight(1f)) {
                    Text(c.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    if (c.mobile.isNotBlank()) Text(c.mobile, color = Muted)
                    Text("${d.orderCount} ${if (d.orderCount == 1) "order" else "orders"} \u00B7 ${Pricing.rupees(d.spent)} spent", fontWeight = FontWeight.SemiBold)
                }
                if (!narrow) edit()
            }
            if (narrow) edit()
            if (d.orderCount >= 2) StatusPill("Repeat customer", AmberSoft, Amber)
            // One card for each cancelled order that holds money, so every action names its source order.
            val held = d.orders.filter { it.advance > 0 }.sortedBy { it.order.id }
            if (held.size > 1) Text("Advance you are holding: ${Pricing.rupees(d.advance)}", fontWeight = FontWeight.Bold)
            held.forEach { r ->
                com.saayu.collection.ui.money.MoneyCard {
                    com.saayu.collection.ui.money.AmountRow("Customer advance", Pricing.rupees(r.advance), strong = true)
                    // Every saree of the source order, each with its ordered color and the order it came from.
                    val pics = com.saayu.collection.ui.orderPics(r.order.id)
                    Column(
                        Modifier.fillMaxWidth().clickable(onClickLabel = "Open order") { onOpenOrder(r.order.id) }.heightIn(min = 48.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val from: @androidx.compose.runtime.Composable () -> Unit = {
                            Text("From cancelled order #${r.order.id}  \u203A", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (pics.isEmpty()) from()
                        pics.forEach { p ->
                            com.saayu.collection.ui.money.BesideOrAbove({ com.saayu.collection.ui.SareeThumb(p.pic.path) }) {
                                Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(listOfNotNull(p.color.ifBlank { null }, "\u00D7 ${p.quantity}").joinToString(" \u00B7 "), color = Muted, fontSize = 13.sp)
                                com.saayu.collection.ui.MainPhotoNote(p.pic.mainOnly)
                                from()
                            }
                        }
                    }
                    val use = {
                        android.widget.Toast.makeText(context, "Add sarees, then choose Use advance at checkout.", android.widget.Toast.LENGTH_LONG).show()
                        onNewOrder(customerId)
                    }
                    val refund = { vm.refundError = null; refunding = r.order.id }
                    val words: @androidx.compose.runtime.Composable (String) -> Unit = { Text(it, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
                    if (narrow) {
                        // Too little width for two buttons of words at this text size.
                        Button(onClick = use, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { words("Use in new order") }
                        OutlinedButton(onClick = refund, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { words("Refund customer") }
                    } else {
                        // Equal halves, and equally tall when one label needs two lines.
                        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val half = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                            val padding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            Button(onClick = use, modifier = half, contentPadding = padding) { words("Use in new order") }
                            OutlinedButton(onClick = refund, modifier = half, contentPadding = padding) { words("Refund customer") }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    enabled = c.mobile.isNotBlank(),
                    onClick = { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${c.mobile}"))) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("Call") }
                OutlinedButton(
                    enabled = c.mobile.isNotBlank(),
                    onClick = { openWhatsApp(context, c.mobile, "") },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text("WhatsApp") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Delivery addresses", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onEditAddress(c.id, 0L) }) { Text("+ Add address", color = Plum, fontWeight = FontWeight.Bold) }
            }
            if (d.addresses.isEmpty()) Text("No address saved yet. Add one to place orders.", color = Muted)
            d.addresses.forEach { a ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(a.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (a.isDefault) StatusPill("Default", Blush, PlumDark)
                        }
                        val who = listOf(a.receiverName, a.receiverMobile).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
                        if (who.isNotBlank()) Text(who, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(a.text)
                        val orders = d.orders.count { it.order.addressId == a.id && it.order.status != com.saayu.collection.data.OrderStatus.CANCELLED }
                        Text(if (orders == 1) "1 order" else "$orders orders", color = Muted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onEditAddress(c.id, a.id) }) { Text("Edit") }
                            if (!a.isDefault) TextButton(onClick = { vm.makeDefault(a) }) { Text("Make default") }
                            TextButton(onClick = { deleteAddress = a }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            if (c.notes.isNotBlank()) {
                Text("Notes", color = Muted, fontWeight = FontWeight.SemiBold)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(c.notes, Modifier.padding(16.dp)) }
            }
            Text("Order history", color = Muted, fontWeight = FontWeight.SemiBold)
            if (d.orders.isEmpty()) Text("No orders yet.", color = Muted)
            d.orders.forEach { r ->
                Card(
                    onClick = { onOpenOrder(r.order.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OrderThumb(r.cover, r.saree?.name ?: "?", 48)
                        Column(Modifier.weight(1f)) {
                            Text(r.saree?.name.orEmpty(), fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(Pricing.rupees(r.order.sellingPrice), formatDay(r.order.orderedAt), r.order.shipLabel.ifBlank { null }).joinToString(" \u00B7 "), color = Muted, fontSize = 13.sp)
                            if (r.advance > 0) Text("Advance ${Pricing.rupees(r.advance)}", color = Amber, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            com.saayu.collection.ui.MainPhotoNote(r.mainOnly)
                            if (narrow) OrderStatePill(r.state)
                        }
                        if (!narrow) OrderStatePill(r.state)
                    }
                }
            }
            Text(
                "Customer since " + SimpleDateFormat("MMM yyyy", Locale.ENGLISH).format(Date(d.orders.minOfOrNull { it.order.orderedAt } ?: System.currentTimeMillis())),
                color = Muted, fontSize = 12.sp,
            )
            TextButton(onClick = { if (!d.hasPayments && d.orders.all { it.order.status == com.saayu.collection.data.OrderStatus.CANCELLED }) confirmDelete = true else cannotDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete customer", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    refunding?.let { orderId ->
        val most = d?.orders?.firstOrNull { it.order.id == orderId }?.advance ?: 0
        com.saayu.collection.ui.money.RefundSheet(
            orderId, "Refund customer", "Money you return to ${d?.customer?.name.orEmpty()} from order #$orderId.",
            most, vm.refundError, onDismiss = { refunding = null },
        ) { amount, method, at, reference -> vm.refund(orderId, amount, most, method, at, reference) { refunding = null } }
    }
    deleteAddress?.let { a ->
        ConfirmSheet(
            "Delete ${a.label}?", "It will no longer be offered for new orders. Orders already placed keep their delivery address.",
            onDismiss = { deleteAddress = null }, confirm = "Delete", onConfirm = { vm.deleteAddress(a); deleteAddress = null },
        )
    }
    if (confirmDelete) {
        ConfirmSheet(
            "Delete this customer?",
            if (d?.orders?.isNotEmpty() == true) "Their cancelled orders will be deleted too. This cannot be undone." else "This cannot be undone.",
            onDismiss = { confirmDelete = false }, confirm = "Delete", onConfirm = { confirmDelete = false; vm.delete(onBack) { cannotDelete = true } },
        )
    }
    if (cannotDelete) {
        ConfirmSheet(
            "Cannot delete",
            if (d?.hasPayments == true) com.saayu.collection.data.keptMessage(d?.customer?.name.orEmpty(), d?.advance ?: 0, d?.advanceOrders.orEmpty())
            else "This customer has an order that is not cancelled. Cancel it first, then you can delete the customer.",
            onDismiss = { cannotDelete = false })
    }
}

@Composable
fun CustomerEditScreen(customerId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val vm = appViewModel(key = "customer-edit-$customerId") { CustomerEditViewModel(it, customerId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val imported by vm.imported.collectAsStateWithLifecycle()
    var review by remember { androidx.compose.runtime.mutableStateOf<com.saayu.collection.domain.PasteReview?>(null) }

    FormSheet(
        title = if (customerId == 0L) "New customer" else "Edit customer",
        button = "Save customer",
        onButton = { vm.save(onSaved) },
        onDismiss = onBack,
    ) {
        FillFromRow(
            onContact = { info, mobile -> vm.importContact(info, mobile) },
            onPaste = if (customerId == 0L) ({ p ->
                val read = com.saayu.collection.domain.CustomerPaste.review(vm.pasteValues(), p)
                vm.applyPaste(read.values)
                review = read
            }) else null,
        )
        PasteReviewPanel(review, vm.pasteValues(), vm::applyPaste) { review = it }
        if (imported) {
            Text(
                "Filled from your contacts. Please check the details.",
                color = PlumDark,
                fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().background(Blush, RoundedCornerShape(12.dp)).padding(12.dp),
            )
        }
        if (customerId == 0L) SectionTitle("Person")
        Field("Name", form.name, { v -> vm.change { it.copy(name = v) } })
        Field("Mobile", form.mobile, { v -> vm.change { it.copy(mobile = digitsOnly(v)) } }, keyboardType = KeyboardType.Phone)
        // The reason a save is refused is about the name or the number, so it shows under them.
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        if (customerId == 0L) {
            SectionTitle("Address")
            Field("Name of this address", form.label, { v -> vm.change { it.copy(label = v) } }, supportingText = "For example Home or Office. Empty means Home.")
            Field("Address", form.address, { v -> vm.change { it.copy(address = v) } }, singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("City / Village", form.city, { v -> vm.change { it.copy(city = v) } }, Modifier.weight(1f))
                Field("Taluka", form.taluka, { v -> vm.change { it.copy(taluka = v) } }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("District", form.district, { v -> vm.change { it.copy(district = v) } }, Modifier.weight(1f))
                Field("State", form.state, { v -> vm.change { it.copy(state = v) } }, Modifier.weight(1f))
            }
            Field("Pincode", form.pincode, { v -> vm.change { it.copy(pincode = digitsOnly(v)) } }, Modifier.fillMaxWidth(), KeyboardType.Number)
        }
        Field("Notes", form.notes, { v -> vm.change { it.copy(notes = v) } }, singleLine = false, minLines = 2)
        if (customerId != 0L) Text("Delivery addresses are on the customer page.", color = Muted, fontSize = 13.sp)
    }
}
