package com.saayu.collection.ui.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.border
import com.saayu.collection.ui.theme.PlumFill
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.PayMethod
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.StatusPill
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.orders.formatDay
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun methodLabel(m: PayMethod) = when (m) {
    PayMethod.UPI -> "UPI"
    PayMethod.CASH -> "Cash"
    PayMethod.BANK_TRANSFER -> "Bank transfer"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PayWholesalerScreen(wholesalerId: Long, onBack: () -> Unit) {
    val vm = appViewModel(key = "ledger-$wholesalerId") { LedgerViewModel(it, wholesalerId) }
    val wholesaler by vm.wholesaler.collectAsStateWithLifecycle()
    val owing by vm.owing.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val method by vm.method.collectAsStateWithLifecycle()
    val total by vm.totalOwed.collectAsStateWithLifecycle()
    val selectedTotal by vm.selectedTotal.collectAsStateWithLifecycle()
    val month by vm.paidThisMonth.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    val credit by vm.credit.collectAsStateWithLifecycle()
    val cash = (selectedTotal - credit.values.sum()).coerceAtLeast(0)
    var showHistory by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { BackTopBar("Pay ${wholesaler?.name.orEmpty()}", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    enabled = selectedTotal > 0,
                    onClick = { vm.markPaid {} },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(if (cash == 0 && selectedTotal > 0) "Use credit of ${Pricing.rupees(selectedTotal)}" else "Mark ${Pricing.rupees(cash)} as paid", fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = { showHistory = !showHistory }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showHistory) "Hide payment history" else "View payment history", color = Muted)
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.fillMaxWidth().background(PlumFill, RoundedCornerShape(20.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Total to pay", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(Pricing.rupees(total), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${owing.size} ${if (owing.size == 1) "order" else "orders"} waiting \u00B7 paid this month ${Pricing.rupees(month)}",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                )
            }
            sources.sumOf { it.available }.let { if (it > 0 && owing.isEmpty()) Text("${wholesaler?.name.orEmpty()} holds ${Pricing.rupees(it)} of your money as credit.", fontWeight = FontWeight.SemiBold) }
            if (owing.isEmpty()) Text("Nothing to pay. Orders appear here once you send them to the supplier.", color = Muted)
            else Text("Select orders you are paying now", color = Muted, fontWeight = FontWeight.SemiBold)
            owing.forEach { r ->
                Card(
                    onClick = { vm.toggle(r.order.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = r.order.id in selected, onCheckedChange = { vm.toggle(r.order.id) })
                        com.saayu.collection.ui.money.BesideOrAbove({ com.saayu.collection.ui.OrderPicThumb(r.order.id, 44) }, Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(r.customer?.name.orEmpty(), fontWeight = FontWeight.Bold)
                            Text("Order #${r.order.id} \u00B7 ${r.saree?.name.orEmpty()} ${r.saree?.code.orEmpty()}", color = Muted, fontSize = 13.sp)
                        }
                        Text(Pricing.rupees(r.owed), fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (owing.isNotEmpty()) {
                com.saayu.collection.ui.money.UseBalanceCard("credit", sources, credit, selectedTotal, vm::setCredit)
                Text("Paid by", color = Muted, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PayMethod.entries.forEach { m -> FilterChip(method == m, { vm.setMethod(m) }, { Text(methodLabel(m)) }) }
                }
            }
            if (showHistory) {
                Text("Payment history", color = Muted, fontWeight = FontWeight.SemiBold)
                if (history.isEmpty()) Text("No payments yet.", color = Muted)
                history.forEach { h ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        com.saayu.collection.ui.money.BesideOrAbove({ com.saayu.collection.ui.OrderPicThumb(h.payment.orderId, 44) }, Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("${h.customerName} \u00B7 ${h.sareeName}", fontWeight = FontWeight.SemiBold)
                            val how = when (h.payment.kind) {
                                com.saayu.collection.data.PaymentKind.CASH -> methodLabel(h.payment.method)
                                com.saayu.collection.data.PaymentKind.REFUND -> "Refunded to you"
                                com.saayu.collection.data.PaymentKind.TRANSFER -> "Credit from order #${h.payment.linkedOrderId}"
                            }
                            Text("${formatDay(h.payment.paidAt)} \u00B7 $how \u00B7 Order #${h.payment.orderId}", color = Muted, fontSize = 13.sp)
                        }
                        Text(Pricing.rupees(h.payment.amount), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Light, Dark or System default, for this phone. */
@Composable
private fun AppearanceChoice() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings = (context.applicationContext as com.saayu.collection.SaayuApp).container.settings
    val choice by settings.appearance.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)).selectableGroup(),
    ) {
        com.saayu.collection.data.Appearance.entries.forEach { a ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = choice == a, role = Role.RadioButton) {
                    settings.setAppearance(a)
                    a.apply(context)
                }.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                androidx.compose.material3.RadioButton(selected = choice == a, onClick = null)
                Text(a.label, fontSize = 15.sp, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** The "Wholesalers & storage" screen: what is owed, phone storage, clean-up, backup and restore. */
@Composable
fun StorageScreen(
    onBack: () -> Unit,
    onPay: (Long) -> Unit,
    onOpenWholesaler: (Long) -> Unit,
    onTerms: (Long) -> Unit,
    onTemplate: () -> Unit,
    onOrderMessages: () -> Unit,
    onBackup: () -> Unit,
    onUnusedPhotos: () -> Unit,
    onAddWholesaler: () -> Unit,
    onManage: () -> Unit,
) {
    val vm = appViewModel { StorageViewModel(it) }
    val wholesalers by vm.wholesalers.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The Trash may have changed while the unused photos page was open.
    LaunchedEffect(Unit) { vm.refresh() }
    LaunchedEffect(message) {
        message?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            vm.messageShown()
        }
    }

    Scaffold(topBar = { BackTopBar("Suppliers & storage", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Suppliers", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Manage all (${wholesalers.size})", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onManage))
            }
            wholesalers.forEach { w ->
                Card(
                    onClick = { onOpenWholesaler(w.wholesaler.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(44.dp).background(Blush, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Storefront, contentDescription = null, tint = Plum)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(w.wholesaler.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("${w.sareeCount} sarees \u00B7 ${Pricing.rupees(w.owed)} to pay", color = Muted, fontSize = 13.sp)
                            }
                            if (w.wholesaler.id == currentId) StatusPill("Current", Blush, PlumDark)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Text("Pay supplier", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onPay(w.wholesaler.id) })
                        }
                    }
                }
            }
            OutlinedButton(onClick = onAddWholesaler, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("  Add another supplier")
            }

            Text("Phone storage", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(formatSize(storage.bytes), fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${storage.photos} photos", color = Muted)
                    }
                    Text("Photos are shrunk to about 1280 px when you add them, so each takes a few hundred KB.", color = Muted, fontSize = 13.sp)
                    if (storage.trashBytes > 0) Text("Includes ${formatSize(storage.trashBytes)} in Trash", color = Muted, fontSize = 13.sp)
                    OutlinedButton(onClick = onUnusedPhotos, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Unused photos and Trash", fontWeight = FontWeight.SemiBold) }
                }
            }

            Text("Your details", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            val myMobile by vm.ownerMobile.collectAsStateWithLifecycle()
            Field("Your mobile number", myMobile, vm::setOwnerMobile, keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone)
            Text("Added to messages for suppliers so they can call you.", color = Muted, fontSize = 13.sp)

            Text("Messages for all suppliers", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            OutlinedButton(onClick = { onTerms(0L) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Terms & Conditions") }
            OutlinedButton(onClick = onTemplate, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Customer message") }
            OutlinedButton(onClick = onOrderMessages, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Order messages") }
            if (!com.saayu.collection.data.Appearance.LIGHT_ONLY) {
                Text("Appearance", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                AppearanceChoice()
            }
            Text("Laptop", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            LaptopViewCard()
            Text("Backup", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Card(
                onClick = onBackup,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Backup & restore", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (lastBackup == 0L) "Never backed up" else "Last backup ${SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(lastBackup))}",
                            color = Muted, fontSize = 13.sp,
                        )
                    }
                    Text("Open", color = Plum, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.height(16.dp))
        }
    }
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

/** Starts the app again from scratch so it opens the restored database. */
internal fun restartApp(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
    android.os.Process.killProcess(android.os.Process.myPid())
}
