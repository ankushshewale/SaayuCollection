package com.saayu.collection.ui.orders

import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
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
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.GreenSoft
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark

internal fun methodLabel(m: PayMethod) = when (m) {
    PayMethod.UPI -> "UPI"
    PayMethod.CASH -> "Cash"
    PayMethod.BANK_TRANSFER -> "Bank transfer"
}

@Composable
internal fun BottomActions(content: @Composable () -> Unit) {
    Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
internal fun PickerCard(title: String, subtitle: String, empty: String, onChange: () -> Unit) {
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
fun SendWholesalerScreen(orderId: Long, onBack: () -> Unit, onTracking: () -> Unit, onEditPrices: () -> Unit = {}) {
    val vm = appViewModel(key = "send-$orderId") { SendWholesalerViewModel(it, orderId) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val attach by vm.attach.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val detail = d
    val canSend = detail != null && OrderRules.canSendToWholesaler(detail.order, detail.received)
    val (cardFields, setCardFields) = rememberCardFields("order_wholesaler", com.saayu.collection.domain.CardFields.ORDER_WHOLESALER)
    val myMobile by vm.ownerMobile.collectAsStateWithLifecycle()
    // The message follows the details ticked below, so an address part that is not ticked is not sent.
    val generated = detail?.let { vm.message(it, cardFields) }.orEmpty()
    var edited by remember(generated, myMobile) { mutableStateOf(generated) }
    val message = edited
    val grouped by vm.grouped.collectAsStateWithLifecycle()
    // Null while the cards are being drawn, so a card from before a change is never shared.
    val built by androidx.compose.runtime.produceState<List<java.io.File>?>(null, detail, cardFields, grouped) {
        value = null
        value = detail?.let { vm.cards(context, it, cardFields) }.orEmpty()
    }
    val photos = built.orEmpty()

    Scaffold(
        topBar = { BackTopBar("Send to wholesaler", onBack) },
        bottomBar = {
            BottomActions {
                Button(
                    enabled = canSend && (!attach || built != null),
                    onClick = {
                        val number = detail?.wholesaler?.whatsappNumber.orEmpty()
                        // Cards go together as one group. WhatsApp turns text sent with several images into one message
                        // per image, so the message is copied instead: paste it as the caption.
                        if (attach && photos.isNotEmpty()) {
                            com.saayu.collection.ui.sarees.shareCardsToWhatsApp(context, photos, message, number, "Message copied. Paste it as the caption")
                        } else {
                            openWhatsApp(context, number, message)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Share on WhatsApp", fontWeight = FontWeight.SemiBold) }
                OutlinedButton(enabled = canSend, onClick = { vm.markSent(onTracking) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("I sent it", fontWeight = FontWeight.SemiBold)
                }
                Text("Send the message in WhatsApp, then come back and tap \"I sent it\". When the wholesaler replies, record it on the order.", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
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
            if (OrderRules.canEditPrices(detail.order)) {
                OutlinedButton(onClick = onEditPrices, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Edit prices", fontWeight = FontWeight.SemiBold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Message (you can edit it)", color = Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (edited != generated) Text("Reset", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { edited = generated })
            }
            if (myMobile.isBlank()) Text("Your mobile number is not in the message. Add it under Wholesalers & storage (gear on Home).", color = Muted, fontSize = 12.sp)
            com.saayu.collection.ui.sarees.NotesEditor(edited, label = "", minLines = 6) { edited = it }
            com.saayu.collection.ui.sarees.CardFieldsPicker(cardFields, showCustomer = true, onChange = setCardFields)
            if (detail.items.size >= 2 && attach) CardLayoutChoice(detail.items.size, grouped, vm::setGrouped)
            if (built == null || photos.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (built == null) "Preparing the cards\u2026" else if (photos.size > 1) "Attach ${photos.size} order cards" else "Attach order card", fontWeight = FontWeight.Bold)
                        Text("Photo with the details ticked above", color = Muted, fontSize = 13.sp)
                    }
                    Switch(checked = attach, onCheckedChange = vm::setAttach)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShippingScreen(orderId: Long, onBack: () -> Unit, onDone: () -> Unit, onOpenSaree: (Long) -> Unit = {}) {
    val vm = appViewModel(key = "ship-$orderId") { ShippingViewModel(it, orderId) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val courier by vm.courier.collectAsStateWithLifecycle()
    val tracking by vm.tracking.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tell by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var otherCourier by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val photo by vm.photo.collectAsStateWithLifecycle()
    val sameNumber by vm.sameNumber.collectAsStateWithLifecycle()
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.photo.value = com.saayu.collection.ui.shipping.readPickedPhoto(context, uri)
    }
    val detail = d
    val couriers = listOf("India Post", "Shree Anjani Courier")
    val expected = (detail?.order?.expectedAt ?: detail?.let { OrderRules.expectedAt(System.currentTimeMillis(), it.wholesaler?.deliveryDays ?: 6) })?.let { formatDay(it) } ?: "-"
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
            ParcelCard(detail, orderId, onOpenSaree)
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Courier", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        couriers.forEach { name ->
                            CourierChoice(name, courier == name && !otherCourier) { otherCourier = false; vm.setCourier(name) }
                        }
                        CourierChoice("Other", otherCourier) { otherCourier = true; vm.setCourier("") }
                    }
                    if (otherCourier) Field("Courier name", courier, vm::setCourier)
                    Field("Tracking number", tracking, vm::setTracking)
                    sameNumber?.let { com.saayu.collection.ui.shipping.Message("warn", "This number is already on order #$it.") }
                    Text("Expected by $expected (${detail.wholesaler?.deliveryDays ?: 6} days from shipping). You get an alert if it passes.", color = Muted, fontSize = 13.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Parcel photo (optional)", fontWeight = FontWeight.Bold)
                    Text(if (photo == null) "It can only be added now, not after shipping." else "Added. It is saved with the order.", color = Muted, fontSize = 13.sp)
                }
                TextButton(
                    onClick = {
                        if (photo != null) vm.photo.value = null
                        else picker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                ) { Text(if (photo == null) "Add photo" else "Remove") }
            }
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

/** Who the parcel goes to and what is in it, one row per saree and color. */
@Composable
private fun ParcelCard(detail: OrderDetail, orderId: Long, onOpenSaree: (Long) -> Unit) {
    // An order saved without lines still shows its saree.
    val rows = detail.items.map { Triple(it.saree, it.item.colorName, it.cover to it.item.quantity) }
        .ifEmpty { listOf(Triple(detail.saree, "", detail.cover to 1)) }
    val total = rows.sumOf { it.third.second }
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ship to", color = Muted, fontSize = 12.sp)
                        Text(detail.customer?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Text(
                        "Order #$orderId", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(999.dp)).padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                detail.order.sentToWholesalerAt?.let { Text("Sent to wholesaler on ${formatDay(it)}", color = Muted, fontSize = 12.sp) }
            }
            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("$total ${if (total == 1) "saree" else "sarees"} in this parcel", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            rows.forEach { (saree, color, photoAndCount) ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = saree != null, onClickLabel = "Open saree") { saree?.let { onOpenSaree(it.id) } },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OrderThumb(photoAndCount.first, saree?.name ?: "?", 52)
                    Column(Modifier.weight(1f)) {
                        Text(saree?.name ?: "Saree", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        val sub = listOfNotNull(color.ifBlank { null }, saree?.code?.takeIf { it.isNotBlank() }?.let { "Code $it" }).joinToString(" \u00B7 ")
                        if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 12.sp)
                    }
                    Text("\u00D7${photoAndCount.second}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    if (saree != null) androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted,
                        modifier = Modifier.width(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CourierChoice(name: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) Plum else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) Plum else MaterialTheme.colorScheme.outline),
    ) {
        Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp))
    }
}
