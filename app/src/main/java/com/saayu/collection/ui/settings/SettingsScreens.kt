package com.saayu.collection.ui.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Button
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
    var showHistory by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { BackTopBar("Pay ${wholesaler?.name.orEmpty()}", onBack) },
        bottomBar = {
            Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    enabled = selectedTotal > 0,
                    onClick = { vm.markPaid {} },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Mark ${Pricing.rupees(selectedTotal)} as paid", fontWeight = FontWeight.SemiBold) }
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
            Column(Modifier.fillMaxWidth().background(Plum, RoundedCornerShape(20.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Total to pay", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                Text(Pricing.rupees(total), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${owing.size} ${if (owing.size == 1) "order" else "orders"} waiting \u00B7 paid this month ${Pricing.rupees(month)}",
                    color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                )
            }
            if (owing.isEmpty()) Text("Nothing to pay. Orders appear here once you send them to the wholesaler.", color = Muted)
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
                        Column(Modifier.weight(1f)) {
                            Text(r.customer?.name.orEmpty(), fontWeight = FontWeight.Bold)
                            Text("Order #${r.order.id} \u00B7 ${r.saree?.name.orEmpty()} ${r.saree?.code.orEmpty()}", color = Muted, fontSize = 13.sp)
                        }
                        Text(Pricing.rupees(r.owed), fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (owing.isNotEmpty()) {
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
                        Column(Modifier.weight(1f)) {
                            Text("${h.customer?.name.orEmpty()} \u00B7 ${h.saree?.name.orEmpty()}", fontWeight = FontWeight.SemiBold)
                            Text("${formatDay(h.payment.paidAt)} \u00B7 ${methodLabel(h.payment.method)} \u00B7 Order #${h.payment.orderId}", color = Muted, fontSize = 13.sp)
                        }
                        Text(Pricing.rupees(h.payment.amount), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** The "Wholesalers & storage" screen: what is owed, phone storage, clean-up, backup and restore. */
@Composable
fun StorageScreen(
    onBack: () -> Unit,
    onPay: (Long) -> Unit,
    onTerms: (Long) -> Unit,
    onTemplate: () -> Unit,
    onAddWholesaler: () -> Unit,
    onManage: () -> Unit,
) {
    val vm = appViewModel { StorageViewModel(it) }
    val wholesalers by vm.wholesalers.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()
    val storage by vm.storage.collectAsStateWithLifecycle()
    val autoClean by vm.autoClean.collectAsStateWithLifecycle()
    val lastBackup by vm.lastBackup.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmClean by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.backup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        restoreUri = uri
    }
    LaunchedEffect(message) {
        message?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show()
            vm.messageShown()
        }
    }

    Scaffold(topBar = { BackTopBar("Wholesalers & storage", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Wholesalers", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Manage all (${wholesalers.size})", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onManage))
            }
            wholesalers.forEach { w ->
                Card(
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
                            Text("Pay wholesaler", color = Plum, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onPay(w.wholesaler.id) })
                        }
                    }
                }
            }
            OutlinedButton(onClick = onAddWholesaler, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Text("  Add another wholesaler")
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Remove sold-out photos after 30 days", fontWeight = FontWeight.SemiBold)
                            Text("Details and accounts are kept", color = Muted, fontSize = 13.sp)
                        }
                        Switch(checked = autoClean, onCheckedChange = vm::setAutoClean)
                    }
                    OutlinedButton(
                        enabled = storage.cleanableSarees > 0,
                        onClick = { confirmClean = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Clean old photos (${storage.cleanableSarees} sarees)", fontWeight = FontWeight.SemiBold) }
                }
            }

            Text("Messages for all wholesalers", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onTerms(0L) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Terms & Conditions", maxLines = 1, fontSize = 13.sp) }
                OutlinedButton(onClick = onTemplate, modifier = Modifier.weight(1f).height(48.dp)) { Text("Customer message", maxLines = 1, fontSize = 13.sp) }
            }
            Text("Backup", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (lastBackup == 0L) "Never backed up" else "Last backup ${SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH).format(Date(lastBackup))}",
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("One file with all your sarees, photos, customers and orders. Save it to Google Drive or phone storage.", color = Muted, fontSize = 13.sp)
                    Button(
                        enabled = !busy,
                        onClick = { backupLauncher.launch("saayu-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) + ".zip") },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(if (busy) "Please wait..." else "Back up now", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Restore from backup", fontWeight = FontWeight.SemiBold) }
                }
            }
            Box(Modifier.height(16.dp))
        }
    }

    if (confirmClean) {
        AlertDialog(
            onDismissRequest = { confirmClean = false },
            title = { Text("Clean old photos?") },
            text = { Text("Photos of ${storage.cleanableSarees} sold-out sarees added over 30 days ago will be deleted from this phone. The sarees, prices and accounts stay. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { confirmClean = false; vm.cleanNow() }) { Text("Delete photos") } },
            dismissButton = { TextButton(onClick = { confirmClean = false }) { Text("Cancel") } },
        )
    }
    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore this backup?") },
            text = { Text("Everything now on this phone (sarees, photos, customers, orders) will be replaced by what is in the backup. The app will restart.") },
            confirmButton = {
                TextButton(onClick = {
                    restoreUri = null
                    vm.restore(uri) { restartApp(context) }
                }) { Text("Replace everything") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

/** Starts the app again from scratch so it opens the restored database. */
private fun restartApp(context: Context) {
    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    context.startActivity(intent)
    android.os.Process.killProcess(android.os.Process.myPid())
}
