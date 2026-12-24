package com.saayu.collection.ui.sarees

import com.saayu.collection.ui.stayAboveKeyboard
import com.saayu.collection.ui.theme.Burgundy
import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.data.Wholesaler
import com.saayu.collection.domain.CatalogueFilter
import com.saayu.collection.domain.CatalogueFilter.Added
import com.saayu.collection.domain.CatalogueFilter.Filters
import com.saayu.collection.domain.CatalogueFilter.Item
import com.saayu.collection.domain.CatalogueFilter.Part
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun title(part: Part) = when (part) {
    Part.WHOLESALER -> "Wholesaler"
    Part.TYPE -> "Type"
    Part.COLOR -> "Color"
    Part.PRICE -> "Price"
    Part.ADDED -> "Added"
}

private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

/** What a chip says: the filter's name, or what is chosen in it. */
private fun summary(part: Part, f: Filters, wholesalers: List<Wholesaler>): String {
    if (!f.isOn(part)) return title(part)
    return when (part) {
        Part.WHOLESALER -> wholesalers.firstOrNull { it.id == f.wholesalerId }?.name ?: title(part)
        // With several chosen the chip shows the filter's name and a count badge instead.
        Part.TYPE -> f.types.singleOrNull() ?: title(part)
        Part.COLOR -> f.colors.singleOrNull() ?: title(part)
        Part.PRICE -> {
            val min = f.minPrice.toIntOrNull()
            val max = f.maxPrice.toIntOrNull()
            when {
                min != null && max != null -> "${Pricing.rupees(min)} to ${Pricing.rupees(max)}"
                min != null -> "From ${Pricing.rupees(min)}"
                else -> "Up to ${Pricing.rupees(max ?: 0)}"
            }
        }
        Part.ADDED -> if (f.added != Added.CUSTOM) f.added.label
        else "${f.from?.format(shortDate) ?: "\u2026"} to ${f.to?.format(shortDate) ?: "\u2026"}"
    }
}

/** How many values are chosen, for the filters that take several. */
private fun chosenCount(part: Part, f: Filters) = when (part) {
    Part.TYPE -> f.types.size
    Part.COLOR -> f.colors.size
    else -> 1
}

/** One chip per filter, in a row that scrolls sideways. Chosen filters come first, each with a ✕ to remove it. */
@Composable
fun CatalogueChips(filters: Filters, wholesalers: List<Wholesaler>, onOpen: (Part) -> Unit, onClear: (Part) -> Unit) {
    val scroll = rememberScrollState()
    val chosen = Part.entries.filter { filters.isOn(it) }
    // A newly chosen filter moves to the front, so bring the front into view.
    LaunchedEffect(chosen) { scroll.animateScrollTo(0) }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (chosen + (Part.entries - chosen.toSet())).forEach { part ->
            key(part) {
                if (part !in chosen) Choice("${summary(part, filters, wholesalers)} \u25BE", false) { onOpen(part) }
                else ChosenChip(summary(part, filters, wholesalers), chosenCount(part, filters), onOpen = { onOpen(part) }) { onClear(part) }
            }
        }
    }
}

@Composable
private fun ChosenChip(label: String, count: Int, onOpen: () -> Unit, onClear: () -> Unit) {
    FilterChip(
        selected = true,
        onClick = onOpen,
        label = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (count > 1) Box(
                    Modifier.padding(start = 6.dp).defaultMinSize(minWidth = 18.dp).height(18.dp).background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("$count", color = Burgundy, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        },
        trailingIcon = {
            Box(Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onClear), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = "Remove $label filter", tint = Color.White, modifier = Modifier.size(16.dp))
            }
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PlumFill, selectedLabelColor = Color.White),
    )
}

@Composable
private fun Choice(label: String, on: Boolean, leading: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    FilterChip(
        selected = on,
        onClick = onClick,
        label = { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1) },
        leadingIcon = leading,
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PlumFill, selectedLabelColor = Color.White),
    )
}

/** The sheet for one filter. Choices apply at once; the button shows how many sarees are listed. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CatalogueFilterSheet(
    part: Part, filters: Filters, items: List<Item>, wholesalers: List<Wholesaler>, shown: Int,
    onChange: (Filters) -> Unit, onDismiss: () -> Unit,
) {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    // Counts follow every other filter, so each says what choosing it would give.
    val others = items.filter { CatalogueFilter.matches(it, filters, today, zone, skip = part) }
    fun toggle(set: Set<String>, value: String) = if (value in set) set - value else set + value

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title(part), fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { onChange(filters.cleared(part)) }) { Text("Clear") }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                when (part) {
                    Part.WHOLESALER -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("All wholesalers", filters.wholesalerId == 0L) { onChange(filters.copy(wholesalerId = 0)) }
                        wholesalers.forEach { w ->
                            Choice("${w.name} ${others.count { it.saree.wholesalerId == w.id }}", filters.wholesalerId == w.id) {
                                onChange(filters.copy(wholesalerId = w.id))
                            }
                        }
                    }
                    Part.TYPE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogueFilter.allTypes.filter { t -> t in filters.types || items.any { t in it.types } }.forEach { t ->
                            Choice("$t ${others.count { t in it.types }}", t in filters.types) {
                                onChange(filters.copy(types = toggle(filters.types, t)))
                            }
                        }
                    }
                    Part.COLOR -> {
                        val present = items.flatMap { it.colorKeys }.toSet() + filters.colors
                        val main = CatalogueFilter.basicColors.filter { it in present } +
                            listOfNotNull(CatalogueFilter.NO_COLOR.takeIf { it in present })
                        val more = (present - main.toSet()).sorted()
                        var open by remember { mutableStateOf(filters.colors.any { it in more }) }
                        @Composable
                        fun color(key: String) = Choice("$key ${others.count { key in it.colorKeys }}", key in filters.colors) {
                            onChange(filters.copy(colors = toggle(filters.colors, key)))
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { main.forEach { color(it) } }
                        if (more.isNotEmpty()) {
                            TextButton(onClick = { open = !open }) { Text(if (open) "Fewer colors" else "More colors") }
                            if (open) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { more.forEach { color(it) } }
                        }
                    }
                    Part.PRICE -> {
                        Text("Selling price in rupees. Leave a box empty for no limit.", color = Muted, fontSize = 13.sp)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PriceBox("Min", filters.minPrice, Modifier.weight(1f)) { onChange(filters.copy(minPrice = it)) }
                            PriceBox("Max", filters.maxPrice, Modifier.weight(1f)) { onChange(filters.copy(maxPrice = it)) }
                        }
                        if (filters.priceWrong) Wrong("Minimum is above maximum, so price is not applied.")
                    }
                    Part.ADDED -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Added.entries.forEach { a ->
                                Choice(a.label, filters.added == a) {
                                    onChange(if (a == Added.CUSTOM) filters.copy(added = a) else filters.copy(added = a, from = null, to = null))
                                }
                            }
                        }
                        if (filters.added == Added.CUSTOM) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DateBox("From", filters.from, Modifier.weight(1f)) { onChange(filters.copy(from = it)) }
                                DateBox("To", filters.to, Modifier.weight(1f)) { onChange(filters.copy(to = it)) }
                            }
                            if (filters.datesWrong) Wrong("The From date is after the To date, so dates are not applied.")
                        }
                    }
                }
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp)) {
                Text("Show $shown ${if (shown == 1) "saree" else "sarees"}", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Wrong(text: String) = Text(text, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun PriceBox(label: String, value: String, modifier: Modifier, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValue(digitsOnly(it).take(7)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier.stayAboveKeyboard(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateBox(label: String, value: LocalDate?, modifier: Modifier, onPick: (LocalDate) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { picking = true }, modifier = modifier) {
        Text("$label: ${value?.format(shortDate) ?: "any"}", maxLines = 1)
    }
    if (picking) {
        // The picker works in UTC midnights, which are turned back into plain dates.
        val state = rememberDatePickerState(initialSelectedDateMillis = value?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}
