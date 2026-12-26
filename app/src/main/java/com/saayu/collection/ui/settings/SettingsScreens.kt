package com.saayu.collection.ui.settings

import androidx.compose.foundation.layout.wrapContentHeight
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
                Text("Total owed", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(Pricing.rupees(total), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${owing.size} ${if (owing.size == 1) "order" else "orders"} waiting \u00B7 paid this month ${Pricing.rupees(month)}",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                )
            }
            if (owing.isNotEmpty()) PayBreakdown(com.saayu.collection.domain.PayTotals.of(owing.map { it.state }))
            sources.sumOf { it.available }.let { if (it > 0 && owing.isEmpty()) Text("${wholesaler?.name.orEmpty()} holds ${Pricing.rupees(it)} of your money as credit.", fontWeight = FontWeight.SemiBold) }
            if (owing.isEmpty()) Text("Nothing to pay. Orders appear here once you send them to the supplier.", color = Muted)
            else if (owing.any { it.state.payable > 0 }) Text("Select orders you are paying now", color = Muted, fontWeight = FontWeight.SemiBold)
            owing.forEach { r ->
                Card(
                    onClick = { if (r.state.payable > 0) vm.toggle(r.order.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = r.order.id in selected, enabled = r.state.payable > 0, onCheckedChange = { vm.toggle(r.order.id) })
                        com.saayu.collection.ui.money.BesideOrAbove({ com.saayu.collection.ui.OrderPicThumb(r.order.id, 44) }, Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(r.customer?.name.orEmpty(), fontWeight = FontWeight.Bold)
                            Text("Order #${r.order.id} \u00B7 ${r.saree?.name.orEmpty()} ${r.saree?.code.orEmpty()}", color = Muted, fontSize = 13.sp)
                            r.state.block?.let { Text(it.reason, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                            if (r.state.payable in 1 until r.owed) Text("Payable now ${Pricing.rupees(r.state.payable)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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

/** Where the money owed stands; lines with nothing in them are left out. */
@Composable
internal fun PayBreakdown(t: com.saayu.collection.domain.PayTotals) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(
            "Waiting for supplier confirmation" to t.confirmation,
            "Waiting for customer payment" to t.customer,
            "Needs review" to t.review,
            "Payable now" to t.payable,
        ).filter { it.second > 0 || it.first == "Payable now" }.forEach { (label, amount) ->
            val weight = if (label == "Payable now") FontWeight.Bold else FontWeight.Normal
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, fontWeight = weight, modifier = Modifier.weight(1f))
                Text(Pricing.rupees(amount), fontWeight = weight)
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

    val myMobile by vm.ownerMobile.collectAsStateWithLifecycle()
    var editingMobile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val active = wholesalers.filter { !it.wholesaler.isArchived }
    val archived = wholesalers.filter { it.wholesaler.isArchived && it.hasMoney }
    val all = active + archived
    val totals = all.fold(com.saayu.collection.domain.PayTotals()) { sum, w -> sum + w.totals }
    val credit = all.sumOf { it.credit }

    editingMobile?.let { typed ->
        com.saayu.collection.ui.FormSheet(
            title = "Your mobile number", button = "Save",
            onButton = { vm.setOwnerMobile(typed); editingMobile = null }, onDismiss = { editingMobile = null },
            secondary = "Cancel" to { editingMobile = null },
        ) {
            Field("Your mobile number", typed, { editingMobile = it }, keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone)
            Text("Added to messages for suppliers so they can call you.", color = Muted, fontSize = 13.sp)
        }
    }

    Scaffold(topBar = { BackTopBar("Suppliers & storage", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Suppliers", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Manage all (${active.size})", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onManage).heightIn(min = 48.dp).wrapContentHeight())
            }
            if (all.isNotEmpty()) SettingsCard {
                MoneyLines(totals)
                if (credit > 0) {
                    MoneyLine("Credit held (separate)", credit)
                    Text("Credit is never netted against what you owe.", color = Muted, fontSize = 13.sp)
                }
            }
            active.forEach { SupplierCard(it, it.wholesaler.id == currentId, onOpenWholesaler, onPay) }
            OutlinedButton(onClick = onAddWholesaler, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("  Add another supplier")
            }
            if (archived.isNotEmpty()) {
                Text("Archived, with money", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                archived.forEach { SupplierCard(it, false, onOpenWholesaler, onPay) }
            }

            Text("Phone", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            SettingsCard {
                Text("Storage: ${formatSize(storage.bytes)}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(
                        "${storage.photos} photos",
                        if (storage.videos > 0) "${storage.videos} videos (${formatSize(storage.videoBytes)})" else null,
                        if (storage.labelBytes > 0) "${formatSize(storage.labelBytes)} labels" else null,
                        if (storage.trashBytes > 0) "${formatSize(storage.trashBytes)} in Trash" else null,
                    ).joinToString(" \u00B7 "),
                    color = Muted, fontSize = 13.sp,
                )
                OutlinedButton(onClick = onUnusedPhotos, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Unused photos and Trash", fontWeight = FontWeight.SemiBold) }
            }
            LinkCard(
                "Backup & restore",
                if (lastBackup == 0L) "No verified backup yet" else "Last verified ${SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(lastBackup))}",
                "Open", onBackup,
            )

            Text("Your details", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            LinkCard("Your mobile number", myMobile.ifBlank { "Not added" }, "Edit") { editingMobile = myMobile }

            Text("Messages", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            LinkCard("Message Templates", "Customer and supplier messages", "Open", onOrderMessages)
            if (!com.saayu.collection.data.Appearance.LIGHT_ONLY) {
                Text("Appearance", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                AppearanceChoice()
            }
            Text("Laptop", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            LaptopViewCard()
            Box(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(onClick: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val inner: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
    if (onClick == null) Card(Modifier.fillMaxWidth(), colors = colors, border = border, shape = RoundedCornerShape(16.dp), content = inner)
    else Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), colors = colors, border = border, shape = RoundedCornerShape(16.dp), content = inner)
}

@Composable
private fun LinkCard(title: String, detail: String, action: String, onClick: () -> Unit) = SettingsCard(onClick) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Muted, fontSize = 13.sp)
        }
        Text(action, color = Plum, fontWeight = FontWeight.Bold)
    }
}

/** A label and its amount; a large amount moves under the label rather than break. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoneyLine(label: String, amount: Int, strong: Boolean = false) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val weight = if (strong) FontWeight.Bold else FontWeight.Normal
        Text(label, fontWeight = weight, modifier = Modifier.padding(end = 12.dp))
        Text(Pricing.rupees(amount), fontWeight = weight, softWrap = false)
    }
}

/** Owed, what is waiting and why, and what may be paid now. */
@Composable
private fun MoneyLines(t: com.saayu.collection.domain.PayTotals) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MoneyLine("Owed", t.owed, strong = true)
        if (t.confirmation > 0) MoneyLine("Waiting for supplier confirmation", t.confirmation)
        if (t.customer > 0) MoneyLine("Waiting for customer payment", t.customer)
        if (t.review > 0) MoneyLine("Needs review", t.review)
        MoneyLine("Payable now", t.payable, strong = true)
    }
}

@Composable
private fun SupplierCard(w: com.saayu.collection.data.WholesalerOverview, current: Boolean, onOpen: (Long) -> Unit, onPay: (Long) -> Unit) {
    val id = w.wholesaler.id
    SettingsCard({ onOpen(id) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(Blush, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Storefront, contentDescription = null, tint = Plum)
            }
            Column(Modifier.weight(1f)) {
                Text("${w.wholesaler.name}  \u203A", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    if (w.wholesaler.isArchived) "Archived \u00B7 its sarees are hidden" else "${w.sareeCount} saree${if (w.sareeCount == 1) "" else "s"}",
                    color = Muted, fontSize = 13.sp,
                )
                if (current) StatusPill("Current", Blush, PlumDark)
            }
        }
        MoneyLines(w.totals)
        if (w.credit > 0) MoneyLine("Credit held (separate)", w.credit)
        Button(onClick = { onPay(id) }, enabled = w.totals.payable > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(if (w.totals.payable > 0) "Pay supplier \u00B7 ${Pricing.rupees(w.totals.payable)}" else "Pay supplier", fontWeight = FontWeight.SemiBold)
        }
        w.totals.reason?.let { Text(it, color = Muted, fontSize = 13.sp) }
        if (w.needsReview > 0) Text(
            "${w.needsReview} order${if (w.needsReview == 1) " needs" else "s need"} review: shipped with money owing and not on the older-debt list.",
            color = Muted, fontSize = 13.sp,
        )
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
