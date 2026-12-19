package com.saayu.collection.ui.sarees

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.SareeStatusPill
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark

@Composable
fun WholesalerChip(name: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Storefront, contentDescription = null, tint = Plum, modifier = Modifier.height(16.dp))
            Text(" $name", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Muted)
        }
    }
}

/** The Sarees tab: search, filters and a two column grid. */
@Composable
fun SareesScreen(
    onSwitchWholesaler: () -> Unit,
    onAddSaree: () -> Unit,
    onOpenSaree: (Long) -> Unit,
) {
    val vm = appViewModel { SareesViewModel(it) }
    val sarees by vm.sarees.collectAsStateWithLifecycle()
    val name by vm.wholesalerName.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val total by vm.totalCount.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddSaree,
                containerColor = Plum,
                contentColor = Color.White,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add saree") },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(2) }) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Sarees", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    WholesalerChip(name, onSwitchWholesaler)
                }
            }
            item(span = { GridItemSpan(2) }) {
                Field("Search name or code", query, vm::setQuery)
            }
            item(span = { GridItemSpan(2) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.lazy.items(SareeFilter.entries.toList()) { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { vm.setFilter(f) },
                            label = { Text(if (f == SareeFilter.ALL) "All $total" else f.label) },
                        )
                    }
                }
            }
            if (sarees.isEmpty()) {
                item(span = { GridItemSpan(2) }) {
                    Text(
                        if (total == 0) "No sarees yet. Tap Add saree and paste the wholesaler's WhatsApp message."
                        else "No sarees match your search.",
                        color = Muted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
            items(sarees, key = { it.id }) { saree -> SareeCard(saree) { onOpenSaree(saree.id) } }
        }
    }
}

@Composable
private fun SareeCard(saree: Saree, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        // Photos arrive in the next step; until then a soft placeholder is shown.
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.2f)
                .background(Blush),
            contentAlignment = Alignment.Center,
        ) {
            Text(saree.name.take(1).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Plum)
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(saree.name, fontWeight = FontWeight.Bold, maxLines = 2, fontSize = 14.sp)
            if (saree.code.isNotBlank()) Text("Code ${saree.code}", color = Muted, fontSize = 12.sp)
            Text(
                Pricing.rupees(saree.sellingPrice),
                fontWeight = FontWeight.Bold,
                color = PlumDark,
                fontSize = 16.sp,
            )
            Text("Cost ${Pricing.rupees(saree.wholesalePrice)}", color = Muted, fontSize = 12.sp)
            SareeStatusPill(saree.status)
        }
    }
}

@Composable
fun PasteMessageScreen(onBack: () -> Unit, onContinue: () -> Unit) {
    val vm = appViewModel { PasteMessageViewModel(it) }
    val text by vm.text.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { BackTopBar("Add saree", onBack) },
        bottomBar = {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        vm.readMessage()
                        onContinue()
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Read message", fontWeight = FontWeight.SemiBold) }
                TextButton(
                    onClick = {
                        vm.skip()
                        onContinue()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Skip, enter details myself", color = Muted) }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.ContentPaste, contentDescription = null, tint = Plum)
                Text("Paste the wholesaler's WhatsApp message", fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Long press the message in WhatsApp, copy it, then paste it here. The app reads the code, name and price.",
                color = Muted,
                fontSize = 13.sp,
            )
            Field("WhatsApp message", text, vm::change, singleLine = false, minLines = 12)
        }
    }
}

@Composable
fun AddSareeScreen(sareeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val vm = appViewModel(key = "saree-form-$sareeId") { AddSareeViewModel(it, sareeId) }
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val wholesalers by vm.wholesalers.collectAsStateWithLifecycle()
    val fromMessage by vm.readFromMessage.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { BackTopBar(if (sareeId == 0L) "New saree" else "Edit saree", onBack) },
        bottomBar = {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
            ) {
                Button(
                    onClick = { vm.save(onSaved) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Save saree", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (fromMessage) {
                Text(
                    "Filled from the message. Please check the details.",
                    color = PlumDark,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Blush, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                )
            }
            if (wholesalers.size > 1) {
                Text("Wholesaler", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.foundation.lazy.items(wholesalers) { w ->
                        FilterChip(
                            selected = form.wholesalerId == w.id,
                            onClick = { vm.change { it.copy(wholesalerId = w.id, margin = w.defaultMargin.toString()) } },
                            label = { Text(w.name) },
                        )
                    }
                }
            }
            Field("Saree name", form.name, { v -> vm.change { it.copy(name = v) } })
            Field("Product code", form.code, { v -> vm.change { it.copy(code = v) } })
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(
                    "Wholesale price",
                    form.price,
                    { v -> vm.change { it.copy(price = digitsOnly(v)) } },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                    prefix = "\u20B9",
                )
                Field(
                    "Your margin",
                    form.margin,
                    { v -> vm.change { it.copy(margin = digitsOnly(v)) } },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                    prefix = "\u20B9",
                )
            }
            Surface(color = Blush, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Selling price", color = PlumDark)
                    Spacer(Modifier.weight(1f))
                    Text(
                        form.sellingPrice?.let { Pricing.rupees(it) } ?: "-",
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = PlumDark,
                    )
                }
            }
            Text("Status", fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.lazy.items(SareeStatus.entries.toList()) { s ->
                    FilterChip(
                        selected = form.status == s,
                        onClick = { vm.change { it.copy(status = s) } },
                        label = {
                            Text(
                                when (s) {
                                    SareeStatus.AVAILABLE -> "Available"
                                    SareeStatus.SOLD_OUT -> "Sold out"
                                    SareeStatus.NOT_POSTED -> "Not posted yet"
                                },
                            )
                        },
                    )
                }
            }
            Field("Notes", form.notes, { v -> vm.change { it.copy(notes = v) } }, singleLine = false, minLines = 4)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun SareeDetailScreen(sareeId: Long, onBack: () -> Unit, onEdit: (Long) -> Unit) {
    val vm = appViewModel(key = "saree-detail-$sareeId") { SareeDetailViewModel(it, sareeId) }
    val saree by vm.saree.collectAsStateWithLifecycle()
    val wholesalerName by vm.wholesalerName.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    val s = saree

    Scaffold(topBar = { BackTopBar(s?.name ?: "Saree", onBack) }) { padding ->
        if (s == null) {
            Box(Modifier.padding(padding).fillMaxWidth().padding(24.dp)) { Text("Saree not found", color = Muted) }
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SareeStatusPill(s.status)
                Text(
                    listOf(if (s.code.isNotBlank()) "Code ${s.code}" else null, wholesalerName.ifBlank { null })
                        .filterNotNull().joinToString(" \u00B7 "),
                    color = Muted,
                    fontSize = 13.sp,
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(16.dp)) {
                    PriceCell("Wholesale", Pricing.rupees(s.wholesalePrice), Modifier.weight(1f))
                    PriceCell("Your margin", Pricing.rupees(s.margin), Modifier.weight(1f))
                    PriceCell("Selling price", Pricing.rupees(s.sellingPrice), Modifier.weight(1f), highlight = true)
                }
            }
            Text("Change status", fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.foundation.lazy.items(SareeStatus.entries.toList()) { status ->
                    FilterChip(
                        selected = s.status == status,
                        onClick = { vm.setStatus(status) },
                        label = {
                            Text(
                                when (status) {
                                    SareeStatus.AVAILABLE -> "Available"
                                    SareeStatus.SOLD_OUT -> "Sold out"
                                    SareeStatus.NOT_POSTED -> "Not posted yet"
                                },
                            )
                        },
                    )
                }
            }
            if (s.notes.isNotBlank()) {
                Text("Details", fontWeight = FontWeight.SemiBold)
                Text(s.notes, color = MaterialTheme.colorScheme.onSurface)
            }
            OutlinedButton(onClick = { onEdit(s.id) }, modifier = Modifier.fillMaxWidth()) { Text("Edit saree") }
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete saree", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this saree?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(onBack)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PriceCell(label: String, value: String, modifier: Modifier, highlight: Boolean = false) {
    Column(modifier) {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(
            value,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = if (highlight) PlumDark else MaterialTheme.colorScheme.onSurface,
        )
    }
}
