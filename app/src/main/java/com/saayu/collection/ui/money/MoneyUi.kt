package com.saayu.collection.ui.money

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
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
import com.saayu.collection.data.MoneySource
import com.saayu.collection.data.PayMethod
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.FormSheet
import com.saayu.collection.ui.OrderPicThumb
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.orders.formatDay
import com.saayu.collection.ui.orders.methodLabel
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum

@Composable
fun MoneyCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
}

@Composable
fun AmountRow(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp)
        Text(value, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal, color = if (strong) Plum else MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
    }
}

/**
 * Money held elsewhere that can pay part of this. Always off until the person picks a source and an amount.
 * [sources] already leave out what is chosen for other orders on the same screen; [limit] is what is due.
 */
@Composable
fun UseBalanceCard(
    title: String, sources: List<MoneySource>, chosen: Map<Long, Int>, limit: Int, onChange: (Map<Long, Int>) -> Unit,
) {
    val available = sources.sumOf { it.available }
    if (available <= 0 && chosen.isEmpty()) return
    var choosing by remember { mutableStateOf(false) }
    val used = chosen.values.sum()
    MoneyCard {
        if (chosen.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Use $title", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${Pricing.rupees(available)} available \u00B7 " + sources.filter { it.available > 0 }.joinToString(", ") { "order #${it.orderId}" },
                        color = Muted, fontSize = 13.sp,
                    )
                }
                Switch(checked = false, onCheckedChange = { if (limit > 0) choosing = true })
            }
        } else {
            Text("${title.replaceFirstChar { it.uppercase() }} ${Pricing.rupees(used)}", fontWeight = FontWeight.SemiBold)
            Text(
                "From " + chosen.keys.joinToString(", ") { "order #$it" } + " \u00B7 " +
                    (available - used).let { if (it > 0) "${Pricing.rupees(it)} left over" else "nothing left over" },
                color = Muted, fontSize = 13.sp,
            )
            Row {
                TextButton(onClick = { choosing = true }) { Text("Change") }
                TextButton(onClick = { onChange(emptyMap()) }) { Text("Remove") }
            }
        }
    }
    if (choosing) UseBalanceSheet(title, sources, chosen, limit, onDismiss = { choosing = false }) { onChange(it); choosing = false }
}

@Composable
private fun UseBalanceSheet(
    title: String, sources: List<MoneySource>, chosen: Map<Long, Int>, limit: Int, onDismiss: () -> Unit, onApply: (Map<Long, Int>) -> Unit,
) {
    var ticked by remember { mutableStateOf(chosen.keys.toSet()) }
    var typed by remember { mutableStateOf(chosen.mapValues { it.value.toString() }) }
    val amounts = ticked.associateWith { typed[it]?.toIntOrNull() ?: 0 }
    val over = sources.firstOrNull { (amounts[it.orderId] ?: 0) > it.available }
    val total = amounts.values.sum()
    val problem = when {
        over != null -> "Only ${Pricing.rupees(over.available)} is on order #${over.orderId}"
        total > limit -> "Only ${Pricing.rupees(limit)} is due"
        else -> null
    }
    val ready = ticked.isNotEmpty() && amounts.values.all { it > 0 } && problem == null
    FormSheet("Use $title", "Apply ${Pricing.rupees(total)}", onButton = { onApply(amounts) }, onDismiss = onDismiss, enabled = ready) {
        Text("Tick a source, then enter the amount. ${Pricing.rupees(limit)} is due.", color = Muted, fontSize = 13.sp)
        sources.filter { it.available > 0 }.forEach { s ->
            val on = s.orderId in ticked
            MoneyCard {
                Row(
                    Modifier.fillMaxWidth().clickable { ticked = if (on) ticked - s.orderId else ticked + s.orderId },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = { ticked = if (on) ticked - s.orderId else ticked + s.orderId })
                    BesideOrAbove({ OrderPicThumb(s.orderId) }, Modifier.weight(1f)) {
                        Text("Order #${s.orderId} \u00B7 ${Pricing.rupees(s.available)} available", fontWeight = FontWeight.SemiBold)
                        Text(
                            listOfNotNull(s.sareeName, s.customerName, s.cancelledAt?.let { "cancelled ${formatDay(it)}" }).filter { it.isNotBlank() }.joinToString(" \u00B7 "),
                            color = Muted, fontSize = 13.sp,
                        )
                    }
                }
                if (on) {
                    Field("Amount to use", typed[s.orderId].orEmpty(), { v -> typed = typed + (s.orderId to digitsOnly(v).take(7)) }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
                    TextButton(onClick = {
                        val others = amounts.filterKeys { it != s.orderId }.values.sum()
                        typed = typed + (s.orderId to minOf(s.available, (limit - others).coerceAtLeast(0)).toString())
                    }) { Text("Use all") }
                }
            }
        }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    }
}

/** Money really returned: amount, method, date and a reference. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RefundSheet(orderId: Long, title: String, note: String, most: Int, error: String?, onDismiss: () -> Unit, onSave: (amount: Int, method: PayMethod, at: Long, reference: String) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PayMethod.UPI) }
    var reference by remember { mutableStateOf("") }
    var at by remember { mutableStateOf(System.currentTimeMillis()) }
    var pickDate by remember { mutableStateOf(false) }
    val n = amount.toIntOrNull() ?: 0
    FormSheet(title, "Save refund", onButton = { onSave(n, method, at, reference) }, onDismiss = onDismiss, enabled = n in 1..most) {
        com.saayu.collection.ui.orderPics(orderId).forEach { p ->
            SareeLine(p.pic.path, p.pic.mainOnly, p.name, listOfNotNull(p.color.ifBlank { null }, "\u00D7 ${p.quantity}").joinToString(" "))
        }
        Text("$note Up to ${Pricing.rupees(most)}. Send the money yourself, then record it here.", color = Muted, fontSize = 13.sp)
        Field("Amount", amount, { amount = digitsOnly(it).take(7) }, keyboardType = KeyboardType.Number, prefix = "\u20B9")
        TextButton(onClick = { amount = most.toString() }) { Text("Full ${Pricing.rupees(most)}") }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PayMethod.entries.forEach { m -> FilterChip(method == m, { method = m }, { Text(methodLabel(m)) }) }
        }
        OutlinedButton(onClick = { pickDate = true }) { Text("Date: ${formatDay(at)}") }
        Field("Reference (optional)", reference, { reference = it })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
    }
    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = at)
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = { state.selectedDateMillis?.let { at = it }; pickDate = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@Composable
fun RadioRow(title: String, sub: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = on, onClick = onClick)
        Column {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 12.sp)
        }
    }
}
