package com.saayu.collection.ui.orders

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.PlumDark

/**
 * The wholesaler's price per saree (and optionally the customer's) for one order. The customer keeps her
 * price unless the switch is on, so a price rise from the wholesaler comes out of the margin.
 */
@Composable
fun EditPricesScreen(orderId: Long, confirm: Boolean, onBack: () -> Unit) {
    val vm = appViewModel(key = "prices-$orderId-$confirm") { EditPricesViewModel(it, orderId, confirm) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val lines by vm.lines.collectAsStateWithLifecycle()
    val changeCustomer by vm.changeCustomer.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val discount by vm.discount.collectAsStateWithLifecycle()
    var askReapply by remember { mutableStateOf(false) }
    var agreed by remember { mutableStateOf(false) }
    val detail = d
    val editWholesale = detail != null && OrderRules.canEditWholesalerPrice(detail.order, detail.paidToWholesaler)

    val wholesaleTotal = lines.sumOf { (it.wholesale.toIntOrNull() ?: 0) * it.quantity }
    val original = lines.sumOf { (it.customer.toIntOrNull() ?: 0) * it.quantity }
    val off = discount.input().rupees(original).coerceIn(0, original)
    val customerTotal = original - off
    val profit = customerTotal - wholesaleTotal
    val received = detail?.received ?: 0
    val held = detail?.held ?: 0
    // Money kept from this order can go back against a higher total, only with the customer's agreement.
    val reapply = minOf(held, (customerTotal - received).coerceAtLeast(0))

    Scaffold(
        topBar = { BackTopBar(if (confirm) "Confirmed with new price" else "Edit prices", onBack) },
        bottomBar = {
            BottomActions {
                Button(onClick = { if (reapply > 0) { agreed = false; askReapply = true } else vm.save(onBack, expectedHeld = held) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (confirm) "Save and mark confirmed" else "Save prices", fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) { padding ->
        if (detail == null) return@Scaffold
        Column(Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Order #$orderId \u00B7 ${detail.customer?.name.orEmpty()}", color = Muted)
            if (!editWholesale) {
                Text(
                    "The supplier has been paid, so its prices are fixed.",
                    color = Muted, fontSize = 13.sp,
                )
            }
            lines.forEach { l ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(listOfNotNull(l.name, l.color.ifBlank { null }, if (l.quantity > 1) "\u00D7${l.quantity}" else null).joinToString(" \u00B7 "), fontWeight = FontWeight.SemiBold)
                        if (editWholesale) Field("Supplier cost", l.wholesale, { vm.setWholesale(l.itemId, it) }, Modifier.fillMaxWidth(), KeyboardType.Number, prefix = "\u20B9")
                        else Text("Supplier cost ${Pricing.rupees(l.wholesale.toIntOrNull() ?: 0)}", color = Muted)
                        if (changeCustomer) Field("Customer price", l.customer, { vm.setCustomer(l.itemId, it) }, Modifier.fillMaxWidth(), KeyboardType.Number, prefix = "\u20B9")
                        else Text("Customer price ${Pricing.rupees(l.customer.toIntOrNull() ?: 0)}", color = Muted)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Change the customer's price too", fontWeight = FontWeight.Bold)
                    Text("Off: she keeps her price and your profit changes", color = Muted, fontSize = 13.sp)
                }
                Switch(checked = changeCustomer, onCheckedChange = vm::setChangeCustomer)
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row { Text("Customer pays", Modifier.weight(1f)); Text(Pricing.rupees(customerTotal), fontWeight = FontWeight.SemiBold) }
                    Row { Text("You pay the supplier", Modifier.weight(1f)); Text(Pricing.rupees(wholesaleTotal), fontWeight = FontWeight.SemiBold) }
                    Row {
                        Text("Your profit", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text(Pricing.rupees(profit), fontWeight = FontWeight.Bold, color = if (profit < 0) MaterialTheme.colorScheme.error else Green)
                    }
                    if (profit < 0) Text("This order would lose money.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    if (changeCustomer && customerTotal > received) Text("The customer will owe ${Pricing.rupees(customerTotal - received)} more.", color = PlumDark, fontSize = 13.sp)
                    if (changeCustomer && customerTotal < received) Text("You will owe the customer ${Pricing.rupees(received - customerTotal)}.", color = PlumDark, fontSize = 13.sp)
                }
            }
            com.saayu.collection.ui.money.DiscountFields(original, wholesaleTotal, discount, vm::setDiscount)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        }
    }
    if (askReapply && detail != null) {
        val name = detail.customer?.name.orEmpty()
        com.saayu.collection.ui.FormSheet(
            "Price goes up ${Pricing.rupees(customerTotal - detail.order.sellingPrice)}", "Save and reapply ${Pricing.rupees(reapply)}", enabled = agreed,
            onButton = { askReapply = false; vm.save(onBack, reapply, held) }, onDismiss = { askReapply = false },
            secondary = "Save without using it" to { askReapply = false; vm.save(onBack, 0, held) },
        ) {
            com.saayu.collection.ui.OrderPicThumb(orderId)
            Text("Order #$orderId \u00B7 $name", color = Muted)
            Text("Order total ${Pricing.rupees(detail.order.sellingPrice)} \u2192 ${Pricing.rupees(customerTotal)}")
            Text("Held for $name ${Pricing.rupees(held)} \u2192 ${Pricing.rupees(held - reapply)}")
            Text("Balance due after saving ${Pricing.rupees((customerTotal - received - reapply).coerceAtLeast(0))}", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth().clickable { agreed = !agreed }, verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Checkbox(agreed, { agreed = it })
                Text("$name agreed to use ${Pricing.rupees(reapply)} of the held amount for this order")
            }
            Text("No new payment is recorded and no cash moves.", color = Muted, fontSize = 13.sp)
        }
    }
}

/** Pay the wholesaler the confirmed amount of one order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PayWholesalerOrderScreen(orderId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "paywh-$orderId") { PayWholesalerOrderViewModel(it, orderId) }
    val d by vm.detail.collectAsStateWithLifecycle()
    val method by vm.method.collectAsStateWithLifecycle()
    val ref by vm.ref.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val credit by vm.credit.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val detail = d
    val due = detail?.supplier?.payable ?: 0
    val cash = (due - credit.values.sum()).coerceAtLeast(0)

    Scaffold(
        topBar = { BackTopBar("Pay supplier", onBack) },
        bottomBar = {
            BottomActions {
                Button(onClick = { vm.save(onBack) }, enabled = due > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(if (cash == 0 && due > 0) "Use credit of ${Pricing.rupees(due)}" else "Save payment of ${Pricing.rupees(cash)}", fontWeight = FontWeight.SemiBold)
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(detail.wholesaler?.name.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    com.saayu.collection.ui.money.BesideOrAbove({ com.saayu.collection.ui.OrderPicThumb(orderId) }) {
                        Text("${detail.itemsShort} \u00B7 Order #$orderId", color = Muted, fontSize = 13.sp)
                    }
                    Text("Amount to pay", color = Muted, fontSize = 12.sp)
                    Text(Pricing.rupees(due), fontWeight = FontWeight.Bold, fontSize = 26.sp, color = PlumDark)
                }
            }
            detail.supplier.block?.let { Text(it.reason, fontWeight = FontWeight.Bold) }
            Text("The amount is the price the supplier confirmed. Use Edit prices on the order if it has changed.", color = Muted, fontSize = 13.sp)
            com.saayu.collection.ui.money.UseBalanceCard("credit", sources, credit, due, vm::setCredit)
            if (credit.isNotEmpty()) Text("Cash to pay: ${Pricing.rupees(cash)}", fontWeight = FontWeight.Bold)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            Text("Payment method", color = Muted, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PayMethod.entries.forEach { m -> FilterChip(method == m, { vm.setMethod(m) }, { Text(methodLabel(m)) }) }
            }
            Field("Reference (optional)", ref, vm::setRef)
        }
    }
}
