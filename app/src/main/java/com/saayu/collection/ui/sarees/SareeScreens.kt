package com.saayu.collection.ui.sarees

import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.ui.viewinterop.AndroidView
import com.saayu.collection.data.SareeVideo
import com.saayu.collection.data.VideoStore

import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.statusBarsPadding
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
    val videos by vm.videos.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        vm.addPhotos(uris)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        vm.addVideos(uris)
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
            VideoPicker(
                videos = videos,
                importing = importing,
                onAdd = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                onRemove = vm::removeVideo,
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
    val videos by vm.videos.collectAsStateWithLifecycle()
    val sareeColors by vm.colors.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val terms by vm.terms.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var unpicked by remember { mutableStateOf(setOf<String>()) }
    var viewerAt by remember { mutableStateOf<Int?>(null) }
    var fullscreenVideo by remember { mutableStateOf<java.io.File?>(null) }
    var includeVideos by remember { mutableStateOf(true) }
    val s = saree
    val allNames = sareeColors.map { it.colorName }.distinct()
    val pickedNames = allNames.filter { it !in unpicked }
    fun chosenFiles(): List<java.io.File> =
        if (pickedNames.size == allNames.size) vm.photoFiles()
        else vm.photoFilesFor(sareeColors.filter { it.colorName in pickedNames })
    /** Photos of the chosen colors, plus the videos when "Include videos" is on. */
    fun shareFiles(): List<java.io.File> = chosenFiles() + if (includeVideos) vm.videoFiles() else emptyList()

    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    Scaffold(
        topBar = {
            androidx.compose.material3.TopAppBar(
                title = {
                    Column {
                        Text(
                            s?.name ?: "Saree",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        val sub = listOfNotNull(
                            s?.code?.takeIf { it.isNotBlank() }?.let { "Code $it" },
                            wholesalerName.ifBlank { null },
                        ).joinToString(" \u00B7 ")
                        if (sub.isNotEmpty()) Text(sub, color = Muted, fontSize = 12.sp, maxLines = 1)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (s != null) {
                Surface(color = MaterialTheme.colorScheme.background, shadowElevation = 8.dp) {
                    Row(
                        Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                val caption = CustomerMessage.statusCaption(s.name, s.code, pickedNames, s.notes)
                                shareToWhatsAppStatus(context, shareFiles(), caption)
                            },
                            modifier = Modifier.weight(1.4f).height(48.dp),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Share to Status", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { shareToWhatsAppStatus(context, shareFiles(), message) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text("To customer", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    }
                }
            }
        },
    ) { padding ->
        if (s == null) {
            Box(Modifier.padding(padding).fillMaxWidth().padding(24.dp)) { Text("Saree not found", color = Muted) }
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val photoPaths = photos.map { it.filePath }
            val pager = rememberPagerState { photoPaths.size + videos.size }
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            if (photos.isNotEmpty() || videos.isNotEmpty()) {
                PhotoPager(
                    paths = photoPaths,
                    videos = videos,
                    state = pager,
                    fileOf = vm::videoFile,
                    onOpen = { viewerAt = pager.currentPage },
                    onFullscreen = { fullscreenVideo = it },
                )
            }
            if (videos.isNotEmpty()) {
                FilterChip(
                    selected = includeVideos,
                    onClick = { includeVideos = !includeVideos },
                    label = { Text(if (videos.size == 1) "Include video when sharing" else "Include ${videos.size} videos when sharing") },
                    leadingIcon = { Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp)) },
                )
            }
            if (allNames.isNotEmpty()) {
                // Tick the colors to share; tapping a swatch also shows that color's photo.
                ColorSwatches(
                    colors = sareeColors.distinctBy { it.colorName },
                    picked = pickedNames.toSet(),
                    shownPhoto = photoPaths.getOrNull(pager.currentPage),
                    onToggle = { c ->
                        val on = c.colorName in unpicked
                        if (on) unpicked = unpicked - c.colorName
                        else if (pickedNames.size > 1) unpicked = unpicked + c.colorName
                        val index = photoPaths.indexOf(c.photoPath)
                        if (on && index >= 0) scope.launch { pager.animateScrollToPage(index) }
                    },
                    onAll = { unpicked = emptySet() },
                )
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Selling price", color = Muted, fontSize = 12.sp)
                        Text(Pricing.rupees(s.sellingPrice), fontWeight = FontWeight.Bold, fontSize = 26.sp, color = PlumDark)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Wholesale ${Pricing.rupees(s.wholesalePrice)}", color = Muted, fontSize = 13.sp)
                        Text("Margin ${Pricing.rupees(s.margin)}", color = Muted, fontSize = 13.sp)
                    }
                    SareeStatusPill(s.status)
                }
            }
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Message for customer", color = Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            "Edit",
                            color = Plum,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable { onEditTemplate(s.id) },
                        )
                    }
                    MarkupText(message, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { copyMessage(context, message) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text("Copy", fontSize = 13.sp, color = Plum)
                        }
                        TextButton(
                            onClick = {
                                if (terms.isBlank()) android.widget.Toast.makeText(context, "No terms saved yet. Add them in Edit template.", android.widget.Toast.LENGTH_LONG).show()
                                else copyMessage(context, CustomerMessage.withTerms(message, terms))
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text("Copy + terms", fontSize = 13.sp, color = Plum) }
                        TextButton(
                            onClick = {
                                if (terms.isBlank()) android.widget.Toast.makeText(context, "No terms saved yet. Add them in Edit template.", android.widget.Toast.LENGTH_LONG).show()
                                else copyMessage(context, terms.trim())
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) { Text("Terms only", fontSize = 13.sp, color = Plum) }
                    }
                }
            }
            OutlinedButton(onClick = { onNewOrder(s.id) }, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                Text("Add to cart", fontWeight = FontWeight.SemiBold)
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

    viewerAt?.let { start ->
        PhotoViewer(photos.map { it.filePath }, start, onClose = { viewerAt = null })
    }

    fullscreenVideo?.let { f -> VideoViewer(f, onClose = { fullscreenVideo = null }) }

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

/** Videos on the add / edit form: thumbnail with a play badge and length. Originals are kept as they are. */
@Composable
private fun VideoPicker(
    videos: List<AddSareeViewModel.VideoItem>,
    importing: Boolean,
    onAdd: () -> Unit,
    onRemove: (AddSareeViewModel.VideoItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Videos", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (videos.isNotEmpty()) {
                val size = VideoStore.formatSize(videos.sumOf { it.sizeBytes })
                Text("${videos.size} added \u00B7 $size", color = Muted, fontSize = 13.sp)
            }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            lazyItems(videos, key = { it.path }) { v ->
                Box(Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                    if (v.thumbPath.isNotEmpty()) PhotoImage(v.thumbPath, Modifier.fillMaxSize(), maxSide = 300)
                    Box(
                        Modifier.align(Alignment.Center).size(36.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                    Text(
                        VideoStore.formatDuration(v.durationMs),
                        color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomStart).padding(6.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    IconButton(
                        onClick = { onRemove(v) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(26.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                    ) { Icon(Icons.Filled.Close, contentDescription = "Remove video", tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
            }
            item {
                Surface(
                    onClick = onAdd,
                    enabled = !importing,
                    shape = RoundedCornerShape(14.dp),
                    color = Blush,
                    border = BorderStroke(1.dp, Plum.copy(alpha = 0.35f)),
                    modifier = Modifier.size(104.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (importing) {
                            CircularProgressIndicator(Modifier.size(28.dp), color = Plum, strokeWidth = 3.dp)
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Videocam, contentDescription = null, tint = Plum)
                                Text("Add video", color = PlumDark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        if (videos.isEmpty()) Text("Optional. The video is kept in its original quality, so it can take space.", color = Muted, fontSize = 12.sp)
    }
}

/** Swipeable photos, then videos, with a "1 / 3" badge. Tap a photo to open it full screen; tap a video to play it. */
@Composable
private fun PhotoPager(
    paths: List<String>,
    videos: List<SareeVideo>,
    state: androidx.compose.foundation.pager.PagerState,
    fileOf: (SareeVideo) -> java.io.File,
    onOpen: () -> Unit,
    onFullscreen: (java.io.File) -> Unit,
) {
    val total = paths.size + videos.size
    Box(Modifier.fillMaxWidth().aspectRatio(1.2f).clip(RoundedCornerShape(16.dp))) {
        HorizontalPager(state, Modifier.fillMaxSize()) { page ->
            if (page < paths.size) {
                PhotoImage(paths[page], Modifier.fillMaxSize().clickable { onOpen() }, maxSide = 1280)
            } else {
                val v = videos[page - paths.size]
                VideoPage(v, fileOf(v), active = state.currentPage == page, onFullscreen = onFullscreen)
            }
        }
        if (total > 1) {
            Text(
                "${state.currentPage + 1} / $total",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** A video page: first-frame thumbnail with a play button and the length; tapping plays it right here. */
@Composable
private fun VideoPage(video: SareeVideo, file: java.io.File, active: Boolean, onFullscreen: (java.io.File) -> Unit) {
    var playing by remember { mutableStateOf(false) }
    // Swiping away stops the video.
    androidx.compose.runtime.LaunchedEffect(active) { if (!active) playing = false }
    val available = file.exists()
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (playing && available) {
            VideoPlayer(file, Modifier.fillMaxSize())
            IconButton(
                onClick = { playing = false; onFullscreen(file) },
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(36.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
            ) { Icon(Icons.Filled.Fullscreen, contentDescription = "Full screen", tint = Color.White) }
        } else {
            if (video.thumbPath.isNotEmpty()) PhotoImage(video.thumbPath, Modifier.fillMaxSize(), maxSide = 1280)
            Box(Modifier.fillMaxSize().clickable(enabled = available) { playing = true }, contentAlignment = Alignment.Center) {
                if (available) {
                    Box(Modifier.size(64.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                } else {
                    Text(
                        "This video is not on this phone.\nIt was left out of the backup.",
                        color = Color.White, fontSize = 13.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(12.dp),
                    )
                }
            }
            Text(
                "Video \u00B7 " + VideoStore.formatDuration(video.durationMs),
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomStart).padding(10.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** The system video player view with play / pause and a seek bar. Starts playing at once. */
@Composable
private fun VideoPlayer(file: java.io.File, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val view = android.widget.VideoView(ctx)
            val controls = android.widget.MediaController(ctx)
            controls.setAnchorView(view)
            view.setMediaController(controls)
            view.setVideoURI(android.net.Uri.fromFile(file))
            view.setOnPreparedListener { view.start() }
            view
        },
        onRelease = { it.stopPlayback() },
    )
}

/** Full-screen video with a close button. */
@Composable
private fun VideoViewer(file: java.io.File, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VideoPlayer(file, Modifier.fillMaxSize())
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
        }
    }
}

/** Full-screen photos: swipe between them, pinch or double tap to zoom. */
@Composable
private fun PhotoViewer(paths: List<String>, start: Int, onClose: () -> Unit) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val state = rememberPagerState(initialPage = start.coerceIn(0, (paths.size - 1).coerceAtLeast(0))) { paths.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state, Modifier.fillMaxSize()) { page ->
                ZoomableImage(paths[page])
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
            if (paths.size > 1) {
                Text(
                    "${state.currentPage + 1} / ${paths.size}",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp),
                )
            }
        }
    }
}

@Composable
private fun ZoomableImage(path: String) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var size by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    fun clamp(o: androidx.compose.ui.geometry.Offset, sc: Float): androidx.compose.ui.geometry.Offset {
        val mx = size.width * (sc - 1f) / 2f
        val my = size.height * (sc - 1f) / 2f
        return androidx.compose.ui.geometry.Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }
    Box(
        Modifier
            .fillMaxSize()
            .androidx_onSize { size = it }
            .androidx_pointer(
                onDoubleTap = { if (scale > 1f) { scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f },
                scale = { scale },
                onTransform = { zoom, pan ->
                    val ns = (scale * zoom).coerceIn(1f, 5f)
                    scale = ns
                    offset = if (ns <= 1f) androidx.compose.ui.geometry.Offset.Zero else clamp(offset + pan, ns)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        PhotoImage(
            path,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
            maxSide = 1280,
            contentScale = ContentScale.Fit,
        )
    }
}

private fun Modifier.androidx_onSize(onSize: (androidx.compose.ui.unit.IntSize) -> Unit): Modifier =
    this.onSizeChanged(onSize)

/** Pinch and pan only take over the touch when zoomed in or with two fingers, so the pager still swipes. */
private fun Modifier.androidx_pointer(
    onDoubleTap: () -> Unit,
    scale: () -> Float,
    onTransform: (Float, androidx.compose.ui.geometry.Offset) -> Unit,
): Modifier = this
    .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onDoubleTap() }) }
    .pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent()
                if (event.changes.size > 1 || scale() > 1f) {
                    onTransform(event.calculateZoom(), event.calculatePan())
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } while (event.changes.any { it.pressed })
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
private fun ColorSwatches(
    colors: List<SareeColor>,
    picked: Set<String>,
    shownPhoto: String?,
    onToggle: (SareeColor) -> Unit,
    onAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            colors.forEach { c ->
                val on = c.colorName in picked
                val shown = c.photoPath.isNotEmpty() && c.photoPath == shownPhoto
                Box(
                    Modifier
                        .size(40.dp)
                        .border(if (shown) 2.dp else 0.dp, if (shown) Plum else Color.Transparent, CircleShape)
                        .padding(4.dp)
                        .clickable { onToggle(c) },
                    contentAlignment = Alignment.Center,
                ) {
                    Swatch(c.colorHex, 32)
                    if (on) {
                        val dark = (swatchColor(c.colorHex)?.luminance() ?: 1f) < 0.6f
                        Icon(Icons.Filled.Check, contentDescription = "Selected", tint = if (dark) Color.White else Color.Black, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val text = if (picked.size == colors.size) "Sharing all ${colors.size} colors" else "Sharing ${picked.joinToString(", ")}"
            Text(text, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (picked.size != colors.size) {
                Text("All", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { onAll() }.padding(start = 12.dp))
            }
        }
    }
}
