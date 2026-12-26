package com.saayu.collection.ui.money

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.saayu.collection.domain.DiscountInput
import com.saayu.collection.domain.Discounts
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.Muted

/** What is typed in the discount box. */
data class DiscountText(val text: String = "", val percent: Boolean = false, val belowOk: Boolean = false) {
    val number: Int get() = text.toIntOrNull() ?: 0
    fun input() = DiscountInput(if (percent) 0 else number, if (percent) number else 0, belowOk)

    /** What to send when placing an order: nothing when no discount was typed. */
    fun orNull(): DiscountInput? = input().takeIf { number > 0 }

    companion object {
        /** The box as an order's stored discount fills it. */
        fun of(rupees: Int, percent: Int) = when {
            percent > 0 -> DiscountText(percent.toString(), true)
            rupees > 0 -> DiscountText(rupees.toString())
            else -> DiscountText()
        }
    }
}

/** A discount on the whole order, closed until asked for, showing what it does to the total and the profit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscountFields(original: Int, cost: Int, value: DiscountText, onChange: (DiscountText) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    // A discount already on the order opens the box, and it stays open while the figure is retyped.
    if (value.number > 0) open = true
    if (!open) {
        TextButton(onClick = { open = true }) { Text("Add discount") }
        return
    }
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.Dp(8f))) {
            FilterChip(!value.percent, { onChange(DiscountText()) }, { Text("\u20B9 amount") })
            FilterChip(value.percent, { onChange(DiscountText(percent = true)) }, { Text("Percent %") })
        }
        Field(
            if (value.percent) "Discount %" else "Discount", value.text,
            { v -> onChange(value.copy(text = v.filter { it.isDigit() }.take(if (value.percent) 2 else 7), belowOk = false)) },
            Modifier.fillMaxWidth(), KeyboardType.Number, prefix = if (value.percent) null else "\u20B9",
        )
        val input = value.input()
        val off = input.rupees(original)
        @Composable
        fun line(label: String, amount: String, bold: Boolean = false) = Row(Modifier.fillMaxWidth()) {
            Text(label, Modifier.weight(1f), fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
            Text(amount, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        val tooMuch = off >= original && off > 0
        if (off > 0 && !tooMuch) {
            line("Original price", Pricing.rupees(original))
            line(if (value.percent) "Discount ${value.number}%" else "Discount", "\u2212" + Pricing.rupees(off))
            line("Customer pays", Pricing.rupees(original - off), bold = true)
            val profit = original - off - cost
            Text(
                if (profit < 0) "Loss \u2212${Pricing.rupees(-profit)}" else "Your profit ${Pricing.rupees(profit)}",
                color = if (profit < 0) MaterialTheme.colorScheme.error else Green, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        if (tooMuch) Text(Discounts.problem(input, original, cost).orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        if (off > 0 && !tooMuch && original - off < cost) {
            Row(Modifier.fillMaxWidth().clickable { onChange(value.copy(belowOk = !value.belowOk)) }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(value.belowOk, { onChange(value.copy(belowOk = it)) })
                Text("Sell below my cost of ${Pricing.rupees(cost)}", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }
        }
        TextButton(onClick = { open = false; onChange(DiscountText()) }) { Text("Remove discount", color = Muted) }
    }
}
