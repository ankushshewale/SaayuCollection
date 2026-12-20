package com.saayu.collection.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.Customer
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.Saree
import com.saayu.collection.domain.OrderRules
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.ContactImportButton
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.GreenSoft
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark

private fun methodLabel(m: PayMethod) = when (m) {
    PayMethod.UPI -> "UPI"
    PayMethod.CASH -> "Cash"
    PayMethod.BANK_TRANSFER -> "Bank transfer"
}

@Composable
private fun BottomActions(content: @Composable () -> Unit) {
    Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun PickerCard(title: String, subtitle: String, empty: String, onChange: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (title.isBlank()) Text(empty, color = Muted) else {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    if (subtitle.isNotBlank()) Text(subtitle, color = Muted, fontSize = 13.sp)
                }
            }
            Text(if (title.isBlank()) "Choose" else "Change", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onChange))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewOrderScreen(presetSareeId: Long, presetCustomerId: Long, onBack: () -> Unit, onSaved: (orderId: Long, paidInFull: Boolean) -> Unit) {
    val vm = appViewModel(key = "new-order-$presetSareeId-$presetCustomerId") { NewOrderViewModel(it, presetSareeId, presetCustomerId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val customers by vm.customers.collectAsStateWithLifecycle()
    val sarees by vm.sarees.collectAsStateWithLifecycle()
    var pickCustomer by remember { mutableStateOf(false) }
    var pickSaree by remember { mutableStateOf(false) }
    val price = form.total
    val received = form.received.toIntOrNull() ?: 0
    val paidInFull = price > 0 && received >= price
    val wholesalerId = form.lines.firstOrNull()?.saree?.wholesalerId

    Scaffold(
        topBar = { BackTopBar("New order", onBack) },
        bottomBar = {
            BottomActions {
                Button(onClick = { vm.save(onSaved) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (paidInFull) "Save and send to wholesaler" else "Save order", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val c = form.customer
            PickerCard(c?.name.orEmpty(), listOfNotNull(c?.mobile?.ifBlank { null }, c?.city?.ifBlank { null }).joinToString(" \u00B7 "), "Choose the customer") { pickCustomer = true }
            if (form.lines.isEmpty()) {
                PickerCard("", "", "Choose the saree") { pickSaree = true }
            } else {
                form.lines.forEachIndexed { i, line ->
                    OrderLineCard(
                        line,
                        onColor = { name -> vm.changeLine(i) { it.copy(color = name) } },
                        onQuantity = { q -> vm.changeLine(i) { it.copy(quantity = q.coerceIn(1, 99)) } },
                        onPrice = { v -> vm.changeLine(i) { it.copy(price = digitsOnly(v)) } },
                        onRemove = { vm.removeLine(i) },
                    )
                }
                OutlinedButton(onClick = { pickSaree = true }, modifier = Modifier.fillMaxWidth()) { Text("Add another saree") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Order total", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(Pricing.rupees(price), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Plum)
                }
            }
            Field("Received now", form.received, { v -> vm.change { it.copy(received = digitsOnly(v)) } }, Modifier.fillMaxWidth(), KeyboardType.Number, prefix = "\u20B9")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(paidInFull, { vm.change { it.copy(received = it.total.toString()) } }, { Text("Full payment") })
                FilterChip(received in 1 until price, { vm.change { it.copy(received = (it.total / 2).toString()) } }, { Text("Advance") })
                FilterChip(received == 0, { vm.change { it.copy(received = "") } }, { Text("Not paid yet") })
            }
            if (received > 0) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayMethod.entries.forEach { m ->
                        FilterChip(form.method == m, { vm.change { it.copy(method = m) } }, { Text(methodLabel(m)) })
                    }
                }
            }
            if (c != null) {
                val addr = OrderRules.address(c.address, c.city, c.pincode, c.taluka, c.district, c.state)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Deliver to", color = Muted, fontSize = 13.sp)
                        Text(addr.ifBlank { "No address saved for this customer" })
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }

    if (pickCustomer) CustomerDialog(customers, onDismiss = { pickCustomer = false }, onPick = { vm.pickCustomer(it); pickCustomer = false },
        onCreate = { n, m, a, ci, p, t, d, st -> vm.createCustomer(n, m, a, ci, p, t, d, st); pickCustomer = false })
    if (pickSaree) SareeDialog(
        sarees.filter { s -> wholesalerId == null || s.wholesalerId == wholesalerId },
        onDismiss = { pickSaree = false },
        onPick = { vm.addSaree(it); pickSaree = false },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderLineCard(
    line: NewOrderViewModel.Line,
    onColor: (String) -> Unit,
    onQuantity: (Int) -> Unit,
    onPrice: (String) -> Unit,
    onRemove: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(line.saree.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        listOfNotNull(line.saree.code.ifBlank { null }, "cost ${Pricing.rupees(line.saree.wholesalePrice)}").joinToString(" \u00B7 "),
                        color = Muted, fontSize = 13.sp,
                    )
                }
                Text("Remove", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(onClick = onRemove))
            }
            if (line.colorNames.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.colorNames.forEach { name ->
                        FilterChip(selected = line.color == name, onClick = { onColor(name) }, label = { Text(name) })
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Field("Price each", line.price, onPrice, Modifier.weight(1f), KeyboardType.Number, prefix = "\u20B9")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { onQuantity(line.quantity - 1) }, enabled = line.quantity > 1) { Text("\u2212") }
                    Text("${line.quantity}", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(horizontal = 12.dp))
                    OutlinedButton(onClick = { onQuantity(line.quantity + 1) }) { Text("+") }
                }
            }
            if (line.quantity > 1) {
                Text("${line.quantity} \u00D7 ${Pricing.rupees(line.price.toIntOrNull() ?: 0)} = ${Pricing.rupees((line.price.toIntOrNull() ?: 0) * line.quantity)}", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun CustomerDialog(
    customers: List<Customer>,
    onDismiss: () -> Unit,
    onPick: (Customer) -> Unit,
    onCreate: (String, String, String, String, String, String, String, String) -> Unit,
) {
    var adding by remember { mutableStateOf(customers.isEmpty()) }
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var pincode by remember { mutableStateOf("") }
    var taluka by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (adding) "New customer" else "Choose customer") },
        text = {
            if (adding) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContactImportButton { info, number ->
                        name = info.name
                        mobile = number
                        if (info.address.isNotBlank()) address = info.address
                        if (info.city.isNotBlank()) city = info.city
                        if (info.pincode.isNotBlank()) pincode = info.pincode
                    }
                    Field("Name", name, { name = it })
                    Field("Mobile", mobile, { mobile = digitsOnly(it) }, keyboardType = KeyboardType.Phone)
                    Field("Address", address, { address = it }, singleLine = false, minLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("City / Village", city, { city = it }, Modifier.weight(1f))
                        Field("Taluka", taluka, { taluka = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("District", district, { district = it }, Modifier.weight(1f))
                        Field("State", state, { state = it }, Modifier.weight(1f))
                    }
                    Field("Pincode", pincode, { pincode = digitsOnly(it) }, Modifier.fillMaxWidth(), KeyboardType.Number)
                }
            } else {
                Column {
                    Field("Search", query, { query = it })
                    LazyColumn(Modifier.height(280.dp)) {
                        items(customers.filter { it.name.contains(query, true) || it.mobile.contains(query) }, key = { it.id }) { cu ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(cu) }.padding(vertical = 10.dp)) {
                                Text(cu.name, fontWeight = FontWeight.SemiBold)
                                Text(listOf(cu.mobile, cu.city).filter { it.isNotBlank() }.joinToString(" \u00B7 "), color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (adding) TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name, mobile, address, city, pincode, taluka, district, state) }) { Text("Save customer") }
            else TextButton(onClick = { adding = true }) { Text("New customer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SareeDialog(sarees: List<Saree>, onDismiss: () -> Unit, onPick: (Saree) -> Unit) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose saree") },
        text = {
            Column {
                Field("Search name or code", query, { query = it })
                LazyColumn(Modifier.height(320.dp)) {
                    items(sarees.filter { it.name.contains(query, true) || it.code.contains(query, true) }, key = { it.id }) { s ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 10.dp)) {
                            Text(s.name, fontWeight = FontWeight.SemiBold)
                            Text("${s.code} \u00B7 ${Pricing.rupees(s.sellingPrice)}", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordPaymentScreen(orderId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "pay-$orderId") { RecordPaymentViewModel(it, orderId) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val amount by vm.amount.collectAsStateWithLifecycle()
    val method by vm.method.collectAsStateWithLifecycle()
    val ref by vm.ref.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val detail = d
    val remaining = detail?.let { OrderRules.remaining(it.order.sellingPrice, it.received) } ?: 0
    val entered = amount.toIntOrNull() ?: 0

    Scaffold(
        topBar = { BackTopBar("Record payment", onBack) },
        bottomBar = { BottomActions { Button(onClick = { vm.save(onBack) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Save payment", fontWeight = FontWeight.SemiBold) } } },
    ) { padding ->
        if (detail == null) return@Scaffold
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(detail.customer?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("${detail.itemsShort} \u00B7 Order #$orderId", color = Muted, fontSize = 13.sp)
                    Row {
                        Column(Modifier.weight(1f)) { Text("Order total", color = Muted, fontSize = 12.sp); Text(Pricing.rupees(detail.order.sellingPrice), fontWeight = FontWeight.Bold) }
                        Column(Modifier.weight(1f)) { Text("Received", color = Muted, fontSize = 12.sp); Text(Pricing.rupees(detail.received), fontWeight = FontWeight.Bold) }
                        Column(Modifier.weight(1f)) { Text("Remaining", color = Muted, fontSize = 12.sp); Text(Pricing.rupees(remaining), fontWeight = FontWeight.Bold, color = PlumDark) }
                    }
                }
            }
            Field("Amount received", amount, { vm.setAmount(digitsOnly(it)) }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(entered == remaining && remaining > 0, { vm.setAmount(remaining.toString()) }, { Text("Full balance ${Pricing.rupees(remaining)}") })
                if (remaining > 1) FilterChip(entered == remaining / 2, { vm.setAmount((remaining / 2).toString()) }, { Text("Half ${Pricing.rupees(remaining / 2)}") })
            }
            Text("Payment method", color = Muted, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PayMethod.entries.forEach { m -> FilterChip(method == m, { vm.setMethod(m) }, { Text(methodLabel(m)) }) }
            }
            Field("Reference (optional)", ref, vm::setRef)
            if (entered > 0 && entered >= remaining) {
                Text(
                    "After saving, the order is fully paid and can be sent to the wholesaler.",
                    color = Green,
                )
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }
}

@Composable
fun SendWholesalerScreen(orderId: Long, onBack: () -> Unit, onTracking: () -> Unit) {
    val vm = appViewModel(key = "send-$orderId") { SendWholesalerViewModel(it, orderId) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val attach by vm.attach.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val detail = d
    val canSend = detail != null && OrderRules.canSendToWholesaler(detail.order, detail.received)
    val generated = detail?.let { vm.message(it) }.orEmpty()
    var edited by remember(generated) { mutableStateOf(generated) }
    val message = edited
    val photos by androidx.compose.runtime.produceState(emptyList<java.io.File>(), detail) { value = detail?.let { vm.photoFiles(it) }.orEmpty() }

    Scaffold(
        topBar = { BackTopBar("Send to wholesaler", onBack) },
        bottomBar = {
            BottomActions {
                Button(
                    enabled = canSend,
                    onClick = { openWhatsAppWithPhotos(context, detail?.wholesaler?.whatsappNumber.orEmpty(), message, if (attach) photos else emptyList()) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Share on WhatsApp", fontWeight = FontWeight.SemiBold) }
                OutlinedButton(enabled = canSend, onClick = { vm.markSent(onTracking) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("I sent it: start tracking", fontWeight = FontWeight.SemiBold)
                }
                Text("Send the message in WhatsApp, then come back and tap \"I sent it\".", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
            }
        },
    ) { padding ->
        if (detail == null) return@Scaffold
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(detail.wholesaler?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        detail.wholesaler?.whatsappNumber?.ifBlank { null }?.let { "WhatsApp $it" } ?: "No WhatsApp number saved. You will choose the chat yourself.",
                        color = Muted, fontSize = 13.sp,
                    )
                }
            }
            if (canSend) {
                Text("Customer has paid ${Pricing.rupees(detail.received)}. Ready to send.", color = Green)
            } else {
                Text(
                    if (detail.order.status == com.saayu.collection.data.OrderStatus.PLACED) "Blocked: the customer has paid ${Pricing.rupees(detail.received)} of ${Pricing.rupees(detail.order.sellingPrice)}. Collect the rest first."
                    else "This order has already been sent.",
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Message (you can edit it)", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (edited != generated) Text("Reset", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { edited = generated })
            }
            OutlinedTextField(
                value = edited,
                onValueChange = { edited = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 6,
                shape = RoundedCornerShape(16.dp),
            )
            if (photos.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (photos.size > 1) "Attach ${photos.size} saree photos" else "Attach saree photo", fontWeight = FontWeight.Bold)
                        Text(if (photos.size > 1) "One photo of each saree, in its chosen color" else "The photo goes with the message", color = Muted, fontSize = 13.sp)
                    }
                    Switch(checked = attach, onCheckedChange = vm::setAttach)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShippingScreen(orderId: Long, onBack: () -> Unit, onDone: () -> Unit) {
    val vm = appViewModel(key = "ship-$orderId") { ShippingViewModel(it, orderId) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val courier by vm.courier.collectAsStateWithLifecycle()
    val tracking by vm.tracking.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tell by remember { mutableStateOf(true) }
    var otherCourier by remember { mutableStateOf(false) }
    val detail = d
    val couriers = listOf("DTDC", "India Post", "Delhivery")
    val expected = detail?.order?.expectedAt?.let { formatDay(it) } ?: "-"
    val customerMessage = detail?.let {
        OrderRules.shippedMessage(it.customer?.name.orEmpty(), it.itemsPhrase, courier.ifBlank { "the courier" }, tracking.ifBlank { "..." }, expected)
    }.orEmpty()

    Scaffold(
        topBar = { BackTopBar("Shipping details", onBack) },
        bottomBar = {
            BottomActions {
                Button(
                    onClick = {
                        vm.save { _, _ ->
                            if (tell) openWhatsApp(context, detail?.customer?.mobile.orEmpty(), customerMessage)
                            onDone()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Save and mark as shipped", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        if (detail == null) return@Scaffold
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(detail.customer?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("${detail.itemsShort} \u00B7 Order #$orderId" + (detail.order.sentToWholesalerAt?.let { " \u00B7 Sent ${formatDay(it)}" } ?: ""), color = Muted, fontSize = 13.sp)
                }
            }
            Text("Courier", color = Muted, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                couriers.forEach { name ->
                    FilterChip(courier == name && !otherCourier, { otherCourier = false; vm.setCourier(name) }, { Text(name) })
                }
                FilterChip(otherCourier, { otherCourier = true; vm.setCourier("") }, { Text("Other") })
            }
            if (otherCourier) Field("Courier name", courier, vm::setCourier)
            Field("Tracking number", tracking, vm::setTracking)
            Text("Expected by $expected, as promised in the wholesaler's terms. You get an alert if it passes.", color = Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Tell the customer on WhatsApp", fontWeight = FontWeight.Bold)
                    Text("Courier and tracking number", color = Muted, fontSize = 13.sp)
                }
                Switch(checked = tell, onCheckedChange = { tell = it })
            }
            if (tell) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                    Text(customerMessage, modifier = Modifier.padding(16.dp))
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }
}
