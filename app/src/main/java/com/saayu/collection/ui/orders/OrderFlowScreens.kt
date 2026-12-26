package com.saayu.collection.ui.orders

import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.layout.heightIn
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
import com.saayu.collection.ui.theme.Button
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BottomActions(content: @Composable () -> Unit) {
    // On a short screen or with large text the pinned buttons would leave no room for the field being typed in,
    // so they step aside while the keyboard is up.
    if (WindowInsets.isImeVisible &&
        androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp / androidx.compose.ui.platform.LocalDensity.current.fontScale < 600f
    ) return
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
    val sources by vm.sources.collectAsStateWithLifecycle()
    val advance by vm.advance.collectAsStateWithLifecycle()
    val detail = d
    val owed = detail?.let { OrderRules.remaining(it.order.sellingPrice, it.received) } ?: 0
    val remaining = (owed - advance.values.sum()).coerceAtLeast(0)
    val entered = amount.toIntOrNull() ?: 0
    val used = advance.values.sum()
    var confirmAdvance by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    if (confirmAdvance && used > 0) {
        val use = com.saayu.collection.domain.Money.advanceUse(owed, sources.associate { it.orderId to it.available }, listOf(advance))
        com.saayu.collection.ui.ConfirmSheet(
            "Save this payment?", "", onDismiss = { confirmAdvance = false }, confirm = "Save payment",
            onConfirm = { confirmAdvance = false; vm.save(owed, onBack) }, dismiss = "Back",
        ) {
            com.saayu.collection.ui.orderPics(orderId).forEach { p ->
                com.saayu.collection.ui.money.SareeLine(
                    p.pic.path, p.pic.mainOnly, p.name,
                    listOfNotNull(p.color.ifBlank { null }, "\u00D7 ${p.quantity}").joinToString(" \u00B7 "),
                )
            }
            com.saayu.collection.ui.money.AmountRow("Due on order #$orderId", Pricing.rupees(owed))
            use.perSource.forEach { (order, a) -> com.saayu.collection.ui.money.AmountRow("From advance (#$order)", Pricing.rupees(a)) }
            com.saayu.collection.ui.money.AmountRow("Cash received now", Pricing.rupees(entered))
            com.saayu.collection.ui.money.AmountRow("Total applied", Pricing.rupees(use.used + entered), strong = true)
            com.saayu.collection.ui.money.AmountRow("Still to receive", Pricing.rupees((owed - use.used - entered).coerceAtLeast(0)))
            com.saayu.collection.ui.money.AmountRow("Advance left", Pricing.rupees(use.left))
        }
    }

    Scaffold(
        topBar = { BackTopBar("Record payment", onBack) },
        bottomBar = { BottomActions { Button(onClick = {
            // Using an advance moves money, so it is shown once more first. Anything wrong is reported as before.
            if (used > 0 && used + entered <= owed) { focus.clearFocus(); confirmAdvance = true } else vm.save(owed, onBack)
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Save payment", fontWeight = FontWeight.SemiBold) } } },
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
                    com.saayu.collection.ui.money.BesideOrAbove({ com.saayu.collection.ui.OrderPicThumb(orderId) }) {
                        Text("${detail.itemsShort} \u00B7 Order #$orderId", color = Muted, fontSize = 13.sp)
                    }
                    // Wraps at large text instead of splitting words.
                    androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Column { Text("Order total", color = Muted, fontSize = 12.sp); Text(Pricing.rupees(detail.order.sellingPrice), fontWeight = FontWeight.Bold) }
                        Column { Text("Received", color = Muted, fontSize = 12.sp); Text(Pricing.rupees(detail.received), fontWeight = FontWeight.Bold) }
                        Column { Text("Remaining", color = Muted, fontSize = 12.sp); Text(Pricing.rupees(owed), fontWeight = FontWeight.Bold, color = PlumDark) }
                    }
                }
            }
            com.saayu.collection.ui.money.UseBalanceCard("advance", sources, advance, owed, vm::setAdvance)
            if (advance.isNotEmpty()) Text("Collect now: ${Pricing.rupees(remaining)}", fontWeight = FontWeight.Bold)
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
                    if (detail.order.status == com.saayu.collection.data.OrderStatus.PLACED) "After saving, the order is fully paid and can be sent to the supplier." else "After saving, the order is fully paid.",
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
    val grouped by vm.grouped.collectAsStateWithLifecycle()
    val kind = com.saayu.collection.domain.share.ComposeKind.WHOLESALER_ORDER
    val data = com.saayu.collection.ui.share.rememberOrderData(orderId, detail)
    val state = com.saayu.collection.ui.share.rememberComposerState(com.saayu.collection.domain.share.Audience.WHOLESALER)
    val leave = com.saayu.collection.ui.share.leaveAfterAsking(state, onBack)
    val number = detail?.wholesaler?.whatsappNumber.orEmpty()
    val spec = com.saayu.collection.ui.share.ComposerSpec(
        kind = kind,
        title = "Send to supplier",
        to = "",
        data = data,
        images = if (attach && detail != null && data != null) com.saayu.collection.ui.share.orderCardImages(context, detail, data, com.saayu.collection.ui.sarees.CardStyle.WHOLESALER, grouped) else null,
        primary = "Share on WhatsApp",
        onPrimary = { text, files ->
            // Cards go together as one group. WhatsApp turns text sent with several images into one message
            // per image, so the message is copied instead: paste it as the caption.
            if (files.isNotEmpty()) com.saayu.collection.ui.sarees.shareCardsToWhatsApp(context, files, text, number, "Message copied. Paste it as the caption")
            else openWhatsApp(context, number, text)
        },
        blocker = if (canSend) null else "Sharing is off until the order can be sent.",
    )
    val result = com.saayu.collection.ui.share.composerResult(state, spec)

    Scaffold(
        topBar = { BackTopBar("Send to supplier", leave) },
        bottomBar = {
            BottomActions {
                com.saayu.collection.ui.share.ComposerFooter(state, spec, result, onShared = {})
                OutlinedButton(enabled = canSend, onClick = { vm.markSent(onTracking) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("I sent it", fontWeight = FontWeight.SemiBold)
                }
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
            if (canSend && detail.wholesaler?.isArchived == true) {
                Text("${detail.wholesaler?.name} is archived. Check that they still supply before you send this.", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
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
                OutlinedButton(onClick = onEditPrices, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Edit prices", fontWeight = FontWeight.SemiBold)
                }
            }
            if (data != null && data.input.ownerMobile.isBlank()) Text("Your mobile number is not in the message. Add it under Suppliers & storage (gear on Home).", color = Muted, fontSize = 12.sp)
            com.saayu.collection.ui.share.ComposerBody(state, spec, result) {
                if (detail.items.size >= 2 && attach) CardLayoutChoice(detail.items.size, grouped, vm::setGrouped)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (detail.items.size > 1) "Attach order cards" else "Attach order card", fontWeight = FontWeight.Bold)
                        Text("Photo with the details ticked below", color = Muted, fontSize = 13.sp)
                    }
                    Switch(checked = attach, onCheckedChange = vm::setAttach)
                }
            }
            Text("Send the message in WhatsApp, then come back and tap \"I sent it\". When the supplier replies, record it on the order.", color = Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth())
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
    val loaded = com.saayu.collection.ui.share.rememberOrderData(orderId, detail)
    val data = loaded?.let { it.copy(input = it.input.copy(shipment = com.saayu.collection.domain.share.ShareShipment(courier, tracking, expected))) }
    val state = com.saayu.collection.ui.share.rememberComposerState(com.saayu.collection.domain.share.Audience.CUSTOMER)
    val leave = com.saayu.collection.ui.share.leaveAfterAsking(state, onBack)
    val spec = com.saayu.collection.ui.share.ComposerSpec(
        kind = com.saayu.collection.domain.share.ComposeKind.SHIPPED, title = "Tell the customer", to = "", data = data, primary = null,
    )
    val result = com.saayu.collection.ui.share.composerResult(state, spec)
    val held = tell && result.blocked

    val shipped: (String, String) -> Unit = { _, _ ->
        val message = result.text
        if (tell && message.isNotBlank()) openWhatsApp(context, detail?.customer?.mobile.orEmpty(), message)
        onDone()
    }
    val balance by vm.balance.collectAsStateWithLifecycle()
    balance?.let { (due, total, received) ->
        // The safe choice is the big button.
        com.saayu.collection.ui.ConfirmSheet(
            title = "${Pricing.rupees(due)} still due from the customer",
            text = "Order total ${Pricing.rupees(total)} \u00B7 received ${Pricing.rupees(received)}",
            onDismiss = { vm.balance.value = null },
            confirm = "Don't ship", onConfirm = { vm.balance.value = null }, dismiss = "",
            extra = { androidx.compose.material3.OutlinedButton(onClick = { vm.save(shipped, due) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Ship anyway") } },
        )
    }

    Scaffold(
        topBar = { BackTopBar("Shipping details", leave) },
        bottomBar = {
            BottomActions {
                if (held) Text("Remove the blocked line in the message, or turn off telling the customer.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                Button(
                    enabled = !held,
                    onClick = {
                        vm.save(shipped)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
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
                com.saayu.collection.ui.share.ComposerBody(state, spec, result)
                com.saayu.collection.ui.share.ComposerFooter(state, spec, result, onShared = {})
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
                detail.order.sentToWholesalerAt?.let { Text("Sent to supplier on ${formatDay(it)}", color = Muted, fontSize = 12.sp) }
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
        color = if (selected) PlumFill else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) Plum else MaterialTheme.colorScheme.outline),
    ) {
        Text(name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp))
    }
}
