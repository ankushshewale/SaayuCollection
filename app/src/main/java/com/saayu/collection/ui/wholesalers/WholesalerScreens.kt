package com.saayu.collection.ui.wholesalers

import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.StatusPill
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark

/** Add or edit a wholesaler. id = 0 means a new one. */
@Composable
fun EditWholesalerScreen(
    id: Long,
    onboarding: Boolean,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
    onArchived: () -> Unit,
    onEditTerms: (Long) -> Unit,
) {
    val vm = appViewModel(key = "wholesaler-edit-$id") { EditWholesalerViewModel(it, id) }
    val form by vm.form.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var confirmArchive by remember { mutableStateOf(false) }
    val nameArchived by vm.nameArchived.collectAsStateWithLifecycle()
    nameArchived?.let { other ->
        com.saayu.collection.ui.ConfirmSheet(
            "${other.name} is archived",
            "It has ${other.sareeCount} sarees. Reactivate it to get them back, or use another name.",
            onDismiss = vm::useAnotherName,
            confirm = "Reactivate it",
            onConfirm = { vm.reactivateNamed(onSaved) },
            dismiss = "Use another name",
        )
    }

    Scaffold(
        topBar = {
            BackTopBar(
                title = when {
                    onboarding -> "Add your supplier"
                    id == 0L -> "Add supplier"
                    else -> form.name.ifBlank { "Supplier" }
                },
                onBack = if (onboarding) null else onBack,
            )
        },
        bottomBar = {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { vm.save(onSaved) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) { Text(if (onboarding) "Save and continue" else "Save", fontWeight = FontWeight.SemiBold) }
                if (!onboarding && id != 0L) {
                    TextButton(onClick = { confirmArchive = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Archive supplier", color = Muted)
                    }
                }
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
            if (onboarding) {
                Text(
                    "Start with the supplier you buy sarees from. You can add more later.",
                    color = Muted,
                )
            }
            Field("Supplier name", form.name, { v -> vm.change { it.copy(name = v) } }, supportingText = error)
            Field(
                "WhatsApp number",
                form.whatsapp,
                { v -> vm.change { it.copy(whatsapp = v.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }) } },
                keyboardType = KeyboardType.Phone,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(
                    "Delivery days after shipping",
                    form.deliveryDays,
                    { v -> vm.change { it.copy(deliveryDays = digitsOnly(v)) } },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                )
                Field(
                    "Default margin",
                    form.margin,
                    { v -> vm.change { it.copy(margin = digitsOnly(v)) } },
                    modifier = Modifier.weight(1f),
                    keyboardType = KeyboardType.Number,
                    prefix = "\u20B9",
                )
            }
            Text("Shipping", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = form.freeShipping,
                    onClick = { vm.change { it.copy(freeShipping = true) } },
                    label = { Text("Free shipping") },
                )
                FilterChip(
                    selected = !form.freeShipping,
                    onClick = { vm.change { it.copy(freeShipping = false) } },
                    label = { Text("Customer pays") },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (confirmArchive) {
        AlertDialog(
            onDismissRequest = { confirmArchive = false },
            title = { Text("Archive this supplier?") },
            text = {
                val credit by androidx.compose.runtime.produceState(0) { value = vm.creditHeld() }
                Text(
                    "Its sarees are hidden from the Catalogue and new orders. Orders and money stay as they are. You can reactivate it under Archived." +
                        if (credit > 0) " It still holds ${com.saayu.collection.domain.Pricing.rupees(credit)} of your money." else "",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmArchive = false; vm.archive(onArchived) }) { Text("Archive") }
            },
            dismissButton = { TextButton(onClick = { confirmArchive = false }) { Text("Cancel") } },
        )
    }
}

/** Paste or edit the wholesaler's terms and conditions. */
@Composable
fun TermsScreen(id: Long, onboarding: Boolean, onBack: () -> Unit, onDone: () -> Unit) {
    val vm = appViewModel(key = "terms-$id") { TermsViewModel(it, id) }
    val text by vm.text.collectAsStateWithLifecycle()
    // Saved terms open as a preview; Edit switches to the editor.
    var editing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(onboarding) }
    var writing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    var leaving by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val unsaved by vm.unsaved.collectAsStateWithLifecycle()
    fun back() { if (unsaved) leaving = true else onBack() }
    androidx.activity.compose.BackHandler(enabled = unsaved && !onboarding) { leaving = true }
    if (leaving) com.saayu.collection.ui.settings.LeaveDialog(onKeep = { leaving = false }) { leaving = false; onBack() }

    Scaffold(
        topBar = { BackTopBar("Terms and conditions", if (onboarding) null else ::back) },
        bottomBar = {
            Column(
                Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { if (editing) vm.save { if (onboarding) onDone() else editing = false } else { editing = true; writing = true } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) { Text(if (editing) "Save" else "Edit", fontWeight = FontWeight.SemiBold) }
                if (onboarding) {
                    TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                        Text("Skip for now", color = Muted)
                    }
                }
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
            Text(
                "Your terms and conditions, the same for every supplier. Customers get them when they are ready to order.",
                color = Muted,
            )
            if (editing) {
                com.saayu.collection.ui.sarees.FormattedField(
                    text, { vm.change(it) }, title = "Terms and conditions", open = writing, onOpenChange = { writing = it },
                )
            } else if (text.isBlank()) {
                Text("No terms saved yet. Tap Edit and paste them.", color = Muted)
            } else {
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) { com.saayu.collection.ui.sarees.MarkupText(text, Modifier.padding(16.dp)) }
            }
        }
    }
}

@Composable
fun OnboardDoneScreen(onStart: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("You are all set", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(
                "Add your first saree by pasting the supplier's WhatsApp message.",
                color = Muted,
            )
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text("Open the app", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Full list of wholesalers, reached from Settings or the switcher. */
@Composable
fun WholesalersScreen(onBack: () -> Unit, onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = appViewModel { WholesalerManageViewModel(it) }
    val items by vm.items.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()

    var reactivating by remember { mutableStateOf<com.saayu.collection.data.Wholesaler?>(null) }

    Scaffold(
        topBar = { BackTopBar("Suppliers", onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd, containerColor = PlumFill, contentColor = androidx.compose.ui.graphics.Color.White) {
                Icon(Icons.Filled.Add, contentDescription = "Add supplier")
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val (archived, active) = items.partition { it.wholesaler.isArchived }
            if (archived.isNotEmpty() && active.isNotEmpty()) item(key = "active") { Text("Active", color = Muted, fontWeight = FontWeight.Bold) }
            items(active, key = { it.wholesaler.id }) { WholesalerCard(it, currentId, onOpen) }
            if (archived.isNotEmpty()) {
                item(key = "archived") { Text("Archived (${archived.size})", color = Muted, fontWeight = FontWeight.Bold) }
                items(archived, key = { it.wholesaler.id }) { item -> WholesalerCard(item, currentId, onOpen) { reactivating = item.wholesaler } }
            }
        }
    }
    reactivating?.let { ReactivateSheet(it.id, it.name, onDismiss = { reactivating = null }) }
}

@Composable
private fun WholesalerCard(item: com.saayu.collection.data.WholesalerOverview, currentId: Long, onOpen: (Long) -> Unit, onReactivate: (() -> Unit)? = null) {
    val w = item.wholesaler
    Card(
        onClick = { onOpen(w.id) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .androidxBackground(Blush),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Storefront, contentDescription = null, tint = Plum) }
            Column(Modifier.weight(1f)) {
                Text(w.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    if (w.isArchived) "Archived \u00B7 ${item.sareeCount} sarees hidden" else "${item.sareeCount} sarees \u00B7 Delivery ${w.deliveryDays} days \u00B7 " +
                        (if (w.freeShipping) "Free shipping" else "Customer pays shipping"),
                    color = Muted,
                    fontSize = 12.sp,
                )
                MoneyChips(item)
                if (onReactivate != null) OutlinedButton(onClick = onReactivate, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Reactivate", fontWeight = FontWeight.SemiBold) }
            }
            if (w.id == currentId) StatusPill("Current", Blush, PlumDark)
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = Muted)
        }
    }
}

/** Held and owed, never netted. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MoneyChips(item: com.saayu.collection.data.WholesalerOverview) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val rupees = com.saayu.collection.domain.Pricing::rupees
        if (item.credit > 0) StatusPill("Credit ${rupees(item.credit)}", scheme.primaryContainer, scheme.onPrimaryContainer)
        if (item.owed > 0) StatusPill("To pay ${rupees(item.owed)}", scheme.surfaceVariant, scheme.onSurface)
        if (item.toReview > 0) StatusPill("${item.toReview} to review", scheme.surfaceVariant, scheme.onSurface)
        if (item.credit == 0 && item.owed == 0 && item.toReview == 0) StatusPill("Nothing held or owed", scheme.surfaceVariant, scheme.onSurfaceVariant)
    }
}

private fun Modifier.androidxBackground(color: androidx.compose.ui.graphics.Color): Modifier =
    this.then(Modifier.background(color, RoundedCornerShape(12.dp)))

/** Bottom sheet with the wholesaler switcher. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WholesalerSwitcherSheet(onDismiss: () -> Unit, onAdd: () -> Unit, onManage: () -> Unit) {
    val vm = appViewModel { WholesalerListViewModel(it) }
    val items by vm.items.collectAsStateWithLifecycle()
    val currentId by vm.currentId.collectAsStateWithLifecycle()
    val total by vm.totalSarees.collectAsStateWithLifecycle()

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text("Choose supplier", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Home, Orders and Catalogue follow your choice.", color = Muted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            SwitcherRow("All suppliers", "$total sarees", currentId == 0L) {
                vm.select(0L)
                onDismiss()
            }
            items.forEach { item ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitcherRow(item.wholesaler.name, "${item.sareeCount} sarees", currentId == item.wholesaler.id) {
                    vm.select(item.wholesaler.id)
                    onDismiss()
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Add supplier")
            }
            TextButton(onClick = onManage, modifier = Modifier.fillMaxWidth()) { Text("Manage suppliers") }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SwitcherRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(Modifier.padding(start = 6.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Muted, fontSize = 12.sp)
        }
    }
}
