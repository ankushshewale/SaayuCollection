package com.saayu.collection.ui.sarees

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Share
import com.saayu.collection.ui.PhotoImage
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.OutlinedTextField
import com.saayu.collection.data.SareeColor
import com.saayu.collection.domain.SareeColors
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.lazy.items as lazyItems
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
import com.saayu.collection.domain.CustomerMessage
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
    val covers by vm.covers.collectAsStateWithLifecycle()

    // The tab bar scaffold already pads for the system bars.
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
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
                    lazyItems(SareeFilter.entries.toList()) { f ->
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
            items(sarees, key = { it.id }) { saree -> SareeCard(saree, covers[saree.id]) { onOpenSaree(saree.id) } }
        }
    }
}

@Composable
private fun SareeCard(saree: Saree, cover: String?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(16.dp),
    ) {
        if (cover != null) {
            PhotoImage(cover, Modifier.fillMaxWidth().aspectRatio(1.2f))
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.2f)
                    .background(Blush),
                contentAlignment = Alignment.Center,
            ) {
                Text(saree.name.take(1).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Plum)
            }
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
    val photos by vm.photos.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        vm.addPhotos(uris)
    }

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
            PhotoPicker(
                photos = photos,
                importing = importing,
                onAdd = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemove = vm::removePhoto,
                onMakeCover = vm::makeCover,
            )
            ColorSection(
                photos = photos,
                chosen = colors,
                suggestions = suggestions,
                onAdd = vm::addColor,
                onAddByName = { n, p -> vm.addColorByName(n, p) },
                onRemove = vm::removeColor,
            )
            if (wholesalers.size > 1) {
                Text("Wholesaler", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    lazyItems(wholesalers) { w ->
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
                lazyItems(SareeStatus.entries.toList()) { s ->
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
            NotesEditor(form.notes) { v -> vm.change { it.copy(notes = v) } }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun SareeDetailScreen(sareeId: Long, onBack: () -> Unit, onEdit: (Long) -> Unit, onEditTemplate: (Long) -> Unit, onNewOrder: (Long) -> Unit) {
    val vm = appViewModel(key = "saree-detail-$sareeId") { SareeDetailViewModel(it, sareeId) }
    val saree by vm.saree.collectAsStateWithLifecycle()
    val wholesalerName by vm.wholesalerName.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val sareeColors by vm.colors.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val terms by vm.terms.collectAsStateWithLifecycle()
    val context = LocalContext.current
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
            val photoPaths = photos.map { it.filePath }
            val pager = rememberPagerState { photoPaths.size }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            if (photos.isNotEmpty()) PhotoPager(photoPaths, pager)
            if (sareeColors.isNotEmpty()) {
                // Tapping a color shows the photo of that color.
                ColorChips(
                    colors = sareeColors.distinctBy { it.colorName to it.photoPath },
                    shownPhoto = photoPaths.getOrNull(pager.currentPage),
                    onPick = { c ->
                        val index = photoPaths.indexOf(c.photoPath)
                        if (index >= 0) scope.launch { pager.animateScrollToPage(index) }
                    },
                )
            }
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
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Message for customer", color = Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            "Edit template",
                            color = Plum,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { onEditTemplate(s.id) },
                        )
                    }
                    MarkupText(message, maxLines = 3)
                }
            }
            Button(
                onClick = {
                    val caption = CustomerMessage.statusCaption(s.name, s.code, sareeColors.map { it.colorName }.distinct(), s.notes)
                    shareToWhatsAppStatus(context, vm.photoFiles(), caption)
                },
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  Share to Status", fontWeight = FontWeight.SemiBold)
            }
            TextButton(
                onClick = {
                    if (terms.isBlank()) android.widget.Toast.makeText(context, "No terms saved yet. Add them in Settings.", android.widget.Toast.LENGTH_LONG).show()
                    else copyMessage(context, CustomerMessage.withTerms(message, terms))
                },
                modifier = Modifier.fillMaxWidth().height(36.dp),
            ) { Text("Customer confirmed? Copy message + terms", fontSize = 13.sp, color = Plum) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onNewOrder(s.id) }, modifier = Modifier.weight(1f).height(40.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("New order", fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(onClick = { copyMessage(context, message) }, modifier = Modifier.weight(1f).height(40.dp), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Text("Copy message", fontSize = 13.sp, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        if (terms.isBlank()) android.widget.Toast.makeText(context, "No terms saved yet. Add them in Edit template.", android.widget.Toast.LENGTH_LONG).show()
                        else copyMessage(context, terms.trim())
                    },
                    modifier = Modifier.weight(1f).height(40.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) { Text("Copy terms", fontSize = 13.sp, maxLines = 1) }
            }
            Text("Change status", fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                lazyItems(SareeStatus.entries.toList()) { status ->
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
                MarkupText(s.notes)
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

/** Photo grid on the add / edit form. The first photo is the cover; tap a photo to make it the cover. */
@Composable
private fun PhotoPicker(
    photos: List<AddSareeViewModel.PhotoItem>,
    importing: Boolean,
    onAdd: () -> Unit,
    onRemove: (AddSareeViewModel.PhotoItem) -> Unit,
    onMakeCover: (AddSareeViewModel.PhotoItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Photos", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (photos.isNotEmpty()) Text("${photos.size} added", color = Muted, fontSize = 13.sp)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            lazyItems(photos, key = { it.path }) { p ->
                val isCover = p == photos.first()
                Box(
                    Modifier
                        .size(104.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(if (isCover) 3.dp else 0.dp, if (isCover) Plum else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { onMakeCover(p) },
                ) {
                    PhotoImage(p.path, Modifier.fillMaxSize(), maxSide = 300)
                    if (isCover) {
                        Text(
                            "Cover",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .background(Plum, RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    IconButton(
                        onClick = { onRemove(p) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(26.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
            item {
                Surface(
                    onClick = onAdd,
                    enabled = !importing,
                    shape = RoundedCornerShape(14.dp),
                    color = Blush,
                    modifier = Modifier.size(104.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (importing) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = Plum, strokeWidth = 3.dp)
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = Plum)
                                Text("Add photos", color = PlumDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        if (photos.size > 1) Text("The cover is shown on the list. Tap a photo to make it the cover.", color = Muted, fontSize = 12.sp)
    }
}

/** Swipeable photos with a "1 / 3" badge and dots, as in the saree detail design. */
@Composable
private fun PhotoPager(paths: List<String>, state: androidx.compose.foundation.pager.PagerState) {
    Box(Modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(16.dp))) {
        HorizontalPager(state, Modifier.fillMaxSize()) { page ->
            PhotoImage(paths[page], Modifier.fillMaxSize(), maxSide = 1280)
        }
        if (paths.size > 1) {
            Text(
                "${state.currentPage + 1} / ${paths.size}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Row(
                Modifier.align(Alignment.BottomCenter).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(paths.size) { i ->
                    Box(
                        Modifier
                            .size(if (i == state.currentPage) 9.dp else 7.dp)
                            .background(if (i == state.currentPage) Color.White else Color.White.copy(alpha = 0.5f), CircleShape),
                    )
                }
            }
        }
    }
}

private fun swatchColor(hex: String): Color? =
    SareeColors.parseHex(hex)?.let { Color(0xFF000000.toInt() or it) }

@Composable
private fun Swatch(hex: String, size: Int = 18) {
    val c = swatchColor(hex)
    Box(
        Modifier
            .size(size.dp)
            .background(c ?: Color.White, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
    )
}

/**
 * Colors on the form, photo by photo: each photo shows its own chosen colors, suggestions
 * detected from that photo, and an "Other" button. Colors not tied to a photo are listed last.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSection(
    photos: List<AddSareeViewModel.PhotoItem>,
    chosen: List<AddSareeViewModel.ColorItem>,
    suggestions: List<AddSareeViewModel.ColorItem>,
    onAdd: (AddSareeViewModel.ColorItem) -> Unit,
    onAddByName: (String, String) -> Unit,
    onRemove: (AddSareeViewModel.ColorItem) -> Unit,
) {
    var otherFor by remember { mutableStateOf<String?>(null) }
    val photoPaths = photos.map { it.path }.toSet()
    val loose = chosen.filter { it.photoPath !in photoPaths }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Colors", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (chosen.any { it.source == com.saayu.collection.data.ColorSource.SUGGESTED }) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Plum, modifier = Modifier.size(14.dp))
                Text(" Detected from photos", color = Plum, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        if (photos.isEmpty() && loose.isEmpty()) Text("Add photos to detect colors, or add them yourself.", color = Muted, fontSize = 13.sp)
        photos.forEach { photo ->
            PhotoColorRow(
                path = photo.path,
                chosen = chosen.filter { it.photoPath == photo.path },
                onRemove = onRemove,
                onAdd = { otherFor = photo.path },
            )
        }
        if (loose.isNotEmpty() || photos.isEmpty()) {
            PhotoColorRow(path = null, chosen = loose, onRemove = onRemove, onAdd = { otherFor = "" })
        }
    }
    otherFor?.let { target ->
        var typed by remember { mutableStateOf("") }
        val already = chosen.filter { it.photoPath == target }
        val detected = suggestions.filter { it.photoPath == target }
        AlertDialog(
            onDismissRequest = { otherFor = null },
            title = { Text("Add a color") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (detected.isNotEmpty()) {
                        Text("Found in this photo", color = Muted, fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            detected.forEach { d ->
                                androidx.compose.material3.AssistChip(
                                    onClick = { onAdd(d); otherFor = null },
                                    label = { Text(d.name, fontSize = 12.sp) },
                                    leadingIcon = { Swatch(d.hex, 14) },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = typed,
                        onValueChange = { typed = it },
                        label = { Text("Color name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(if (typed.isBlank()) "Common colors" else "Matching colors", color = Muted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SareeColors.all
                            .filter { n -> already.none { it.name.equals(n.name, true) } && n.name.contains(typed.trim(), ignoreCase = true) }
                            .take(8)
                            .forEach { n ->
                            androidx.compose.material3.AssistChip(
                                onClick = {
                                    onAddByName(n.name, target)
                                    otherFor = null
                                },
                                label = { Text(n.name, fontSize = 12.sp) },
                                leadingIcon = { Swatch(SareeColors.hexString(n.hex), 14) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = typed.isNotBlank(),
                    onClick = {
                        onAddByName(typed, target)
                        otherFor = null
                    },
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { otherFor = null }) { Text("Cancel") } },
        )
    }
}

/** One photo (or "whole saree" when [path] is null): thumbnail, its chosen colors in one scrolling line, and a + button. */
@Composable
private fun PhotoColorRow(
    path: String?,
    chosen: List<AddSareeViewModel.ColorItem>,
    onRemove: (AddSareeViewModel.ColorItem) -> Unit,
    onAdd: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (path != null) PhotoImage(path, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)), maxSide = 200)
            else Text("Whole saree", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                chosen.forEach { c ->
                    Surface(
                        onClick = { onRemove(c) },
                        shape = RoundedCornerShape(999.dp),
                        color = Blush,
                    ) {
                        Row(Modifier.padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Swatch(c.hex, 14)
                            Text(" ${c.name} ", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PlumDark, maxLines = 1)
                            Icon(Icons.Filled.Close, contentDescription = "Remove ${c.name}", tint = PlumDark, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                if (chosen.isEmpty()) Text("No color yet", color = Muted, fontSize = 13.sp)
            }
            androidx.compose.material3.FilledTonalIconButton(onClick = onAdd, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Filled.Add, contentDescription = "Add a color", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChips(colors: List<SareeColor>, shownPhoto: String?, onPick: (SareeColor) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEach { c ->
            val shown = c.photoPath.isNotEmpty() && c.photoPath == shownPhoto
            Surface(
                onClick = { onPick(c) },
                shape = RoundedCornerShape(999.dp),
                color = if (shown) Blush else MaterialTheme.colorScheme.surface,
                border = BorderStroke(if (shown) 1.5.dp else 1.dp, if (shown) Plum else MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Swatch(c.colorHex, 16)
                    Text(" ${c.colorName}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
