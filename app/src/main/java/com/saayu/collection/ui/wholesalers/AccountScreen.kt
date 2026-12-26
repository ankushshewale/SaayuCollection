package com.saayu.collection.ui.wholesalers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import com.saayu.collection.data.DeleteCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import com.saayu.collection.AppContainer
import com.saayu.collection.data.CreditRow
import com.saayu.collection.data.OrderPic
import com.saayu.collection.data.PayMethod
import com.saayu.collection.data.WholesalerAccount
import com.saayu.collection.domain.CreditEvent
import com.saayu.collection.domain.CreditEventKind
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.MainPhotoNote
import com.saayu.collection.ui.SareeThumb
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn

/** Reloads when a wholesaler, order or payment changes. */
private fun AppContainer.moneyChanges() = combine(wholesalers.observeAll(), orders.observeAll(), payments.observeAll()) { _, _, _ -> }

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModel(private val c: AppContainer, private val id: Long) : ViewModel() {
    /** The answer being shown; [changed] means it was asked again at the last moment and said no. */
    data class Asked(val check: DeleteCheck, val changed: Boolean = false)

    val asked = MutableStateFlow<Asked?>(null)
    val busy = MutableStateFlow(false)

    fun askDelete() = work { asked.value = Asked(c.wholesalerService.deleteCheck(id)) }

    fun delete(onGone: (String) -> Unit) = work {
        val result = c.wholesalerService.deletePermanently(id)
        if (result is DeleteCheck.Eligible || result == DeleteCheck.Gone) {
            asked.value = null
            forget()
            onGone(if (result == DeleteCheck.Gone) "This supplier was already deleted" else "Supplier deleted")
        } else asked.value = Asked(result, changed = true)
    }

    fun archiveInstead() = work {
        c.wholesalerService.archive(id)
        forget()
        asked.value = null
    }

    private fun forget() {
        if (c.settings.currentWholesalerId.value == id) c.settings.setCurrentWholesaler(0L)
    }

    private fun work(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { block() } finally { busy.value = false }
        }
    }

    val account = c.moneyChanges().mapLatest { c.wholesalerService.account(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

/** Permanent delete, only for a supplier nothing refers to; otherwise the reason and, when active, Archive instead. */
@Composable
private fun DeleteDialog(vm: AccountViewModel, onGone: (String) -> Unit) {
    val asked by vm.asked.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val state = asked ?: return
    val close = { vm.asked.value = null }
    val check = state.check
    if (check is DeleteCheck.Eligible) {
        AlertDialog(
            onDismissRequest = close,
            title = { Text("Delete \u201C${check.name}\u201D?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("It has no sarees, drafts, orders, payments or credit. Its name, WhatsApp number, delivery days and margin are removed.")
                    if (check.hasOldWords) Text("Old, unused terms and message words stored for this supplier by an early version are removed too. Your shared terms and templates stay.")
                    Text("This cannot be undone; a backup made earlier still has it.", fontWeight = FontWeight.SemiBold)
                }
            },
            confirmButton = { TextButton(onClick = { vm.delete(onGone) }, enabled = !busy) { Text("Delete \u201C${check.name}\u201D", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
        )
        return
    }
    val name = when (check) {
        is DeleteCheck.Linked -> check.name
        is DeleteCheck.OnlySupplier -> check.name
        is DeleteCheck.BeforeLock -> check.name
        else -> ""
    }
    val archived = (check as? DeleteCheck.Linked)?.archived ?: (check as? DeleteCheck.BeforeLock)?.archived
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (check == DeleteCheck.Gone) "This supplier was already deleted" else "\u201C$name\u201D cannot be deleted") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (check) {
                    is DeleteCheck.Linked -> {
                        Text(if (state.changed) "Not deleted. It was used a moment ago." else "It is part of your records:")
                        check.links.lines().forEach { (label, value) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(label, Modifier.weight(1f))
                                Text(value, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    is DeleteCheck.OnlySupplier -> Text("It is your only supplier. Add another supplier first.")
                    is DeleteCheck.BeforeLock -> Text("It was added before supplier changes were locked, and there are orders. The app cannot tell whether a saree with orders was once moved away from it. Nothing is changed or guessed.")
                    else -> {}
                }
                if (archived == true) Text("It stays archived. Nothing changed.", color = Muted)
                if (archived == false) Text("Archive hides its sarees from the Catalogue and new orders. Orders, money and photos stay.", color = Muted)
            }
        },
        confirmButton = {
            if (archived == false) TextButton(onClick = vm::archiveInstead, enabled = !busy) { Text("Archive instead") }
            else TextButton(onClick = { if (check == DeleteCheck.Gone) onGone("This supplier was already deleted") else close() }) { Text("Close") }
        },
        dismissButton = { if (archived == false) TextButton(onClick = close) { Text("Close") } },
    )
}

private fun day(time: Long?) = time?.let { com.saayu.collection.domain.DisplayDate.day(it) }

private fun methodName(m: PayMethod?) = when (m) {
    PayMethod.UPI -> "UPI"
    PayMethod.CASH -> "Cash"
    PayMethod.BANK_TRANSFER -> "Bank transfer"
    null -> ""
}

/** What one wholesaler holds of yours and, separately, what you owe them. View only. */
@Composable
fun WholesalerAccountScreen(
    id: Long,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenOrder: (Long) -> Unit,
    onPay: () -> Unit,
    onReview: () -> Unit,
) {
    val vm = appViewModel(key = "wholesaler-account-$id") { AccountViewModel(it, id) }
    val account by vm.account.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val a = account
    val removed = a?.wholesaler?.isArchived == true

    val context = androidx.compose.ui.platform.LocalContext.current
    DeleteDialog(vm) { message ->
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        onBack()
    }
    var reactivate by rememberSaveable { mutableStateOf(false) }
    if (reactivate && a != null && removed) ReactivateSheet(a.wholesaler.id, a.wholesaler.name, onDismiss = { reactivate = false })

    Scaffold(
        topBar = {
            BackTopBar(a?.wholesaler?.name ?: "", onBack) {
                if (a != null && !removed) TextButton(onClick = onEdit) { Text("Edit", color = Plum, fontWeight = FontWeight.Bold) }
            }
        },
        bottomBar = {
            if (removed) {
                Button(onClick = { reactivate = true }, modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Reactivate", fontWeight = FontWeight.SemiBold)
                }
            }
            if (a != null && !removed && a.owed > 0) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.saayu.collection.ui.settings.PayBreakdown(a.totals)
                    Button(onClick = onPay, enabled = a.totals.payable > 0, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (a.totals.payable > 0) "Pay ${Pricing.rupees(a.totals.payable)}" else "Pay supplier", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
    ) { padding ->
        if (a == null) return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Totals(a) }
            item {
                Text(
                    if (removed) "Archived. Its sarees are hidden from the Catalogue and new orders. Orders, payments and credit are unchanged."
                    else "Shown separately. Credit is taken off a payment only when you choose it.",
                    color = Muted, fontSize = 12.sp,
                )
            }
            item {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Outstanding (${a.outstanding.size})", "Settled (${a.settled.size})", "History").forEachIndexed { i, label ->
                        FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label) })
                    }
                }
            }
            when (tab) {
                0 -> {
                    if (a.outstanding.isEmpty()) item { Empty("No credit is held.") }
                    items(a.outstanding, key = { "o${it.source.order.id}" }) { SourceCard(it, onOpenOrder) }
                }
                1 -> {
                    if (a.settled.isEmpty()) item { Empty("Nothing has been settled yet.") }
                    items(a.settled, key = { "s${it.source.order.id}" }) { SourceCard(it, onOpenOrder) }
                }
                else -> {
                    if (a.history.isEmpty()) item { Empty("No credit history.") }
                    else item { Text("Newest first. Right: the change, then the credit held after it.", color = Muted, fontSize = 12.sp) }
                    // Every history line comes out of one of the source orders, so its sarees are already loaded.
                    val sarees = (a.outstanding + a.settled).associate { it.source.order.id to it.lines }
                    items(a.history) { HistoryRow(it, sarees[it.source.id].orEmpty(), onOpenOrder) }
                }
            }
            item {
                val busy by vm.busy.collectAsStateWithLifecycle()
                TextButton(onClick = vm::askDelete, enabled = !busy) { Text("Delete supplier", color = MaterialTheme.colorScheme.error) }
            }
            if (a.toReview.isNotEmpty() && tab == 0) item {
                val n = a.toReview.size
                Card(onClick = onReview, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("$n old cancelled order${if (n == 1) " is" else "s are"} not reviewed yet and not counted.", fontSize = 13.sp)
                        Text("Review \u203A", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Box1(label: String, amount: Int, sub: String, strong: Boolean, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = if (strong) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(label, fontSize = 12.sp, color = Muted)
            Text(Pricing.rupees(amount), fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = Muted)
        }
    }
}

/** Held and owed side by side; one above the other when the text is too large for that. */
@Composable
private fun Totals(a: WholesalerAccount) {
    val held = a.outstanding.size
    val credit: @Composable (Modifier) -> Unit = { m ->
        Box1("Credit held for you", a.credit, if (held == 0) "" else "$held cancelled order${if (held == 1) "" else "s"}", true, m)
    }
    val owed: @Composable (Modifier) -> Unit = { m ->
        Box1("You owe", a.owed, if (a.owingCount == 0) "" else "${a.owingCount} sent order${if (a.owingCount == 1) "" else "s"}", false, m)
    }
    if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 280) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { credit(Modifier.fillMaxWidth()); owed(Modifier.fillMaxWidth()) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { credit(Modifier.weight(1f)); owed(Modifier.weight(1f)) }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, color = Muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceCard(row: CreditRow, onOpenOrder: (Long) -> Unit) {
    val s = row.source
    val o = s.order
    Card(
        onClick = { onOpenOrder(o.id) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Order #${o.id} \u203A", color = Plum, fontWeight = FontWeight.Bold)
                Text(day(o.cancelledAt) ?: "Date not recorded", color = Muted, fontSize = 12.sp)
            }
            Text(
                listOfNotNull(
                    row.customerName.ifBlank { null },
                    o.cancelReason.ifBlank { "Reason not recorded" },
                    o.splitFromOrderId.takeIf { it != 0L }?.let { "part of order #$it" },
                ).joinToString(" \u00B7 "),
                fontSize = 13.sp,
            )
            row.lines.forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SareeThumb(line.pic.path, line.quantity, width = 44)
                    Column(Modifier.weight(1f)) {
                        Text(line.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(listOf(line.code, line.color, "Qty ${line.quantity}").filter { it.isNotBlank() }.joinToString(" \u00B7 "), color = Muted, fontSize = 12.sp)
                        MainPhotoNote(line.pic.mainOnly)
                    }
                }
            }
            HorizontalDivider()
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Amount("Credit", s.credit)
                Amount("Used", s.used)
                Amount("Refunded", s.refunded)
                Amount("Remaining", s.remaining, strong = true)
            }
            if (s.settled) Text("Settled", color = Muted, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            else if (row.lines.size > 1) Text("Credit is recorded for the order as a whole, not per saree.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun Amount(label: String, value: Int, strong: Boolean = false) {
    Column(Modifier.padding(end = 6.dp)) {
        Text(label, fontSize = 11.sp, color = Muted)
        Text(Pricing.rupees(value), fontWeight = FontWeight.Bold, fontSize = if (strong) 17.sp else 14.sp, color = if (strong) Plum else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun HistoryRow(e: CreditEvent, lines: List<OrderPic>, onOpenOrder: (Long) -> Unit) {
    val from = e.source.id
    val (title, sub) = when (e.kind) {
        CreditEventKind.ARRIVED -> "Credit from cancelled order #$from" to e.source.cancelReason.ifBlank { "Reason not recorded" }
        CreditEventKind.USED -> "Used on order #${e.usedOn}" to "From order #$from"
        CreditEventKind.REFUNDED -> "Refunded to you \u00B7 ${methodName(e.method)}" to
            listOf("From order #$from", e.note).filter { it.isNotBlank() }.joinToString(" \u00B7 ")
    }
    Column(Modifier.fillMaxWidth().clickable { onOpenOrder(if (e.kind == CreditEventKind.USED) e.usedOn else from) }) {
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                SareeThumb(lines.firstOrNull()?.pic?.path, lines.sumOf { it.quantity }, width = 40)
                if (lines.firstOrNull()?.pic?.mainOnly == true) Text("Main photo", color = Muted, fontSize = 9.sp)
            }
            Column(Modifier.weight(1f)) {
                Text("$title \u203A", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(sub, color = Muted, fontSize = 12.sp)
                Text(day(e.date) ?: "Date not recorded", color = Muted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text((if (e.change > 0) "+" else "") + Pricing.rupees(e.change), fontWeight = FontWeight.Bold)
                Text(Pricing.rupees(e.held), color = Muted, fontSize = 12.sp)
            }
        }
        HorizontalDivider()
    }
}
