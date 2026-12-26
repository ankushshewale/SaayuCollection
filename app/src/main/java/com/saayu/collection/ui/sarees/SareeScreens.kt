package com.saayu.collection.ui.sarees

import com.saayu.collection.ui.stayAboveKeyboard
import com.saayu.collection.ui.theme.BurgundyDark
import com.saayu.collection.ui.theme.Burgundy
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.viewinterop.AndroidView
import com.saayu.collection.data.SareeVideo
import com.saayu.collection.data.VideoStore
import com.saayu.collection.ui.colorTiles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import com.saayu.collection.ui.PhotoImage
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.OutlinedTextField
import com.saayu.collection.data.SareeColor
import com.saayu.collection.domain.AddedDate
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
import androidx.compose.foundation.lazy.itemsIndexed as lazyItemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import com.saayu.collection.ui.theme.Button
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
import com.saayu.collection.ui.theme.Amber
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeStatus
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark

@Composable
fun WholesalerChip(name: String, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Boolean = false) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Storefront, contentDescription = null, tint = Plum, modifier = Modifier.height(16.dp))
            Text(
                " $name", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                // Full width: the arrow goes to the far end.
                modifier = if (fill) Modifier.weight(1f) else Modifier,
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = Muted)
        }
    }
}

/**
 * The Catalogue tab: search, a chip for each filter, a list or grid of photos with the price on them, and bulk
 * selection. Search and chips slide away while scrolling down and come back on scrolling up.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SareesScreen(
    onAddSaree: () -> Unit,
    onOpenSaree: (Long) -> Unit,
    onOpenCart: () -> Unit = {},
    onOpenInbox: () -> Unit = {},
) {
    val vm = appViewModel { SareesViewModel(it) }
    // Before the list is read, so it never shows another wholesaler's sarees first.
    remember(vm) { vm.followHome() }
    val sarees by vm.sarees.collectAsStateWithLifecycle()
    val filters by vm.filters.collectAsStateWithLifecycle()
    val items by vm.items.collectAsStateWithLifecycle()
    val wholesalers by vm.wholesalers.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val total = items.size
    val covers by vm.covers.collectAsStateWithLifecycle()
    val wholesalerNames = remember(wholesalers) { wholesalers.associate { it.id to it.name.trim() } }
    val context = LocalContext.current

    var gridView by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<Long>()) }
    var sortMenu by remember { mutableStateOf(false) }
    /** The saree whose Share sheet (Status, Customer, Wholesaler) is open, from the Share button on its row. */
    var shareFor by remember { mutableStateOf<com.saayu.collection.data.Saree?>(null) }
    shareFor?.let { sh ->
        val detailVm = appViewModel(key = "saree-detail-${sh.id}") { SareeDetailViewModel(it, sh.id) }
        com.saayu.collection.ui.share.SareeShareComposer(detailVm, sh, onDismiss = { shareFor = null })
    }
    val chosen = selected.filter { id -> sarees.any { it.id == id } }.toSet()
    val selecting = chosen.isNotEmpty()
    // Selected earlier but no longer listed: never included in Share or Mark sold.
    val hiddenSelected = selected.count { id -> id !in chosen && items.any { it.saree.id == id } }

    var sheet by remember { mutableStateOf<com.saayu.collection.domain.CatalogueFilter.Part?>(null) }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    var searching by remember { mutableStateOf(false) }
    var searchOpened by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // Text left in the box keeps it open, so nothing filters the list out of sight.
    val searchOpen = searchOpened || filters.query.isNotEmpty()
    var focusSearch by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboardUp = WindowInsets.isImeVisible
    val header = rememberHidingHeader(grid, hold = sheet != null || (searching && keyboardUp) || selecting)
    val activeCount = com.saayu.collection.domain.CatalogueFilter.Part.entries.count { filters.isOn(it) } +
        if (filters.query.isBlank()) 0 else 1

    // A wholesaler removed elsewhere must not leave the list empty with no way to see why.
    androidx.compose.runtime.LaunchedEffect(wholesalers) {
        if (wholesalers.isNotEmpty() && filters.wholesalerId != 0L && wholesalers.none { it.id == filters.wholesalerId }) {
            vm.setFilters(filters.copy(wholesalerId = 0))
        }
    }

    sheet?.let { part ->
        CatalogueFilterSheet(part, filters, items, wholesalers, shown = sarees.size, onChange = vm::setFilters, onDismiss = { sheet = null })
    }

    fun closeSearch() {
        searchOpened = false
        searching = false
        focusManager.clearFocus()
        if (filters.query.isNotEmpty()) vm.setFilters(filters.copy(query = ""))
    }

    androidx.activity.compose.BackHandler(enabled = searchOpen && !selecting) { closeSearch() }
    androidx.activity.compose.BackHandler(enabled = selecting) { selected = emptySet() }

    var statusShare by remember { mutableStateOf<List<Pair<Saree, List<java.io.File>>>?>(null) }
    fun shareToStatus(ids: Set<Long>) {
        vm.statusShare(ids) { withPhotos ->
            val left = ids.size - withPhotos.size
            if (withPhotos.isEmpty()) {
                android.widget.Toast.makeText(context, "No photos to share. Share a video from its saree.", android.widget.Toast.LENGTH_LONG).show()
                return@statusShare
            }
            if (left > 0) android.widget.Toast.makeText(context, "$left without photos left out", android.widget.Toast.LENGTH_SHORT).show()
            statusShare = withPhotos
        }
    }
    statusShare?.let { list ->
        com.saayu.collection.ui.share.StatusShareComposer(list, onDismiss = { statusShare = null }, onShared = { selected = emptySet() })
    }

    // The tab bar scaffold already pads for the system bars.
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (selecting) {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { shareToStatus(chosen) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Share ${chosen.size} to Status", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                vm.markSold(chosen)
                                selected = emptySet()
                            },
                            modifier = Modifier.height(48.dp),
                        ) { Text("Mark sold", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    }
                }
            }
        },
    ) { padding ->
        val columns = if (gridView) 2 else 1
        Column(Modifier.padding(padding)) {
        if (selecting) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp).clip(RoundedCornerShape(16.dp)).background(Blush),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { selected = emptySet() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel selection")
                }
                Column(Modifier.weight(1f)) {
                    Text("${chosen.size} selected", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (hiddenSelected > 0) Text("$hiddenSelected hidden by filters, not included", color = Muted, fontSize = 12.sp)
                }
                TextButton(onClick = { selected = sarees.map { it.id }.toSet() }) { Text("Select all") }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Catalogue", fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
                // In this order the screen is not rebuilt each time the header hides, unless there is a count to show.
                if (activeCount > 0 && header.away) {
                    TextButton(onClick = header::show) { Text("$activeCount ${if (activeCount == 1) "filter" else "filters"} on") }
                }
                com.saayu.collection.ui.SearchIcon(searchOpen) {
                    // With the box scrolled out of sight, the icon brings it back instead of closing it.
                    if (searchOpen && !header.away) closeSearch()
                    else {
                        searchOpened = true
                        focusSearch = true
                        header.show()
                    }
                }
                com.saayu.collection.ui.cart.CartIconButton(onOpenCart)
                androidx.compose.material3.FilledIconButton(onClick = { vm.prepareAdd(); onAddSaree() }, colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(containerColor = PlumFill, contentColor = androidx.compose.ui.graphics.Color.White)) {
                    Icon(Icons.Filled.Add, contentDescription = "Add saree")
                }
            }
        }
        // The search and chips lie over the list and slide up, so hiding them never moves the list.
        Box(Modifier.weight(1f).clipToBounds().nestedScroll(header.connection)) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, bottom = 16.dp,
                top = if (selecting) 0.dp else header.height,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (sarees.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (total == 0) "No sarees yet. Tap + and paste the supplier's WhatsApp message."
                            else "No sarees match these filters.",
                            color = Muted,
                        )
                        if (total > 0) TextButton(onClick = vm::clearFilters) { Text("Clear all") }
                    }
                }
            }
            items(sarees, key = { it.id }) { saree ->
                val isSelected = saree.id in chosen
                val onTap = {
                    if (selecting) selected = if (isSelected) chosen - saree.id else chosen + saree.id
                    else onOpenSaree(saree.id)
                }
                val onHold = { selected = chosen + saree.id }
                val onShare = { shareFor = saree }
                // Named only while several wholesalers are mixed together. Null keeps the card as it was.
                val wholesaler = if (filters.wholesalerId == 0L && wholesalers.size >= 2) wholesalerNames[saree.wholesalerId].orEmpty() else null
                if (gridView) SareeGridCard(saree, covers[saree.id], wholesaler, selecting, isSelected, onTap, onHold, onShare)
                else SareeRow(saree, covers[saree.id], wholesaler, selecting, isSelected, onTap, onHold, onShare)
            }
        }
        if (!selecting) {
            Column(Modifier.fillMaxWidth().then(header.slide).background(MaterialTheme.colorScheme.background)) {
                Column(header.fold.padding(horizontal = 16.dp)) {
                    com.saayu.collection.ui.inbox.InboxEntry(onOpenInbox)
                    com.saayu.collection.ui.SearchBox(
                        visible = searchOpen, value = filters.query, placeholder = "Search name, code or color",
                        onChange = { vm.setFilters(filters.copy(query = it)) }, onClose = ::closeSearch,
                        focus = focusSearch, onFocused = { focusSearch = false }, onFocusChange = { searching = it },
                    )
                    CatalogueChips(filters, wholesalers, onOpen = { sheet = it }, onClear = { vm.setFilters(filters.cleared(it)) })
                }
                // The space under the view buttons keeps the list from looking tucked under them.
                Row(header.bar.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Showing ${sarees.size} of $total ${if (total == 1) "saree" else "sarees"}", color = Muted, fontSize = 13.sp)
                        Box {
                            Text(
                                "${sort.label} \u25BE", color = Plum, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { sortMenu = true }.padding(vertical = 4.dp),
                            )
                            androidx.compose.material3.DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                SareeSort.entries.forEach { option ->
                                    androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(option.label, fontWeight = if (option == sort) FontWeight.Bold else FontWeight.Normal) },
                                        onClick = {
                                            vm.setSort(option)
                                            sortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    ViewToggle(Icons.AutoMirrored.Filled.ViewList, "List view", !gridView) { gridView = false }
                    ViewToggle(Icons.Filled.GridView, "Grid view", gridView) { gridView = true }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun ViewToggle(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (on) Blush else Color.Transparent,
        modifier = Modifier.padding(start = 4.dp).size(width = 44.dp, height = 40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = if (on) Plum else Muted)
        }
    }
}

/** The saree photo (or its first letter), with the selling price on it and a check when selecting. */
@Composable
private fun SareePhoto(saree: Saree, cover: String?, selecting: Boolean, selected: Boolean, modifier: Modifier, fill: DpSize? = null) {
    Box(modifier) {
        if (cover != null) {
            PhotoImage(cover, Modifier.fillMaxSize(), fill = fill)
        } else {
            Box(Modifier.fillMaxSize().background(Blush), contentAlignment = Alignment.Center) {
                Text(saree.name.take(1).uppercase(), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Plum)
            }
        }
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        ) {
            Text(
                Pricing.rupees(saree.sellingPrice),
                color = BurgundyDark,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (selecting) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (selected) PlumFill else Color.Black.copy(alpha = 0.25f))
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SareeRow(
    saree: Saree, cover: String?, wholesaler: String?, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onShare: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(2.dp, Plum) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val picture = DpSize(88.dp, 110.dp)
            SareePhoto(saree, cover, selecting, selected, Modifier.size(picture).clip(RoundedCornerShape(12.dp)), fill = picture)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    saree.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                if (!wholesaler.isNullOrEmpty()) {
                    // The code keeps its full width; the name takes what is left.
                    Row {
                        if (saree.code.isNotBlank()) Text("${saree.code} \u00B7 ", color = Muted, fontSize = 12.sp, maxLines = 1)
                        Text(wholesaler, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                } else if (saree.code.isNotBlank()) Text("Code ${saree.code}", color = Muted, fontSize = 12.sp)
                Text(AddedDate.label(saree.createdAt), color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Text("Cost ${Pricing.rupees(saree.wholesalePrice)}", color = Muted, fontSize = 13.sp)
                Text("Profit ${Pricing.rupees(saree.margin)}", color = ProfitGreen, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            if (!selecting) {
                Surface(
                    onClick = onShare,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Share, contentDescription = "Share", tint = Plum, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SareeGridCard(
    saree: Saree, cover: String?, wholesaler: String?, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onShare: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        border = if (selected) BorderStroke(2.dp, Plum) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Column {
            Box {
                SareePhoto(saree, cover, selecting, selected, Modifier.fillMaxWidth().aspectRatio(0.8f))
                if (!selecting) {
                    Surface(
                        onClick = onShare,
                        shape = CircleShape,
                        color = Color.White,
                        shadowElevation = 3.dp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Share, contentDescription = "Share", tint = Burgundy, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text(
                    saree.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, minLines = 2, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    val code = saree.code.ifBlank { "No code" }
                    if (wholesaler == null) Text(code, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    else OneLineCode(code, Modifier.weight(1f))
                    Text("+${Pricing.rupees(saree.margin)}", color = ProfitGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                // Its own line on every card, so neighbouring cards stay the same height.
                if (wholesaler != null) {
                    Text(wholesaler, color = Muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                Text(AddedDate.label(saree.createdAt), color = Muted, fontSize = 11.sp)
            }
        }
    }
}

/** A code kept on one line: a long one gets a little smaller before it is cut. */
@Composable
private fun OneLineCode(code: String, modifier: Modifier) {
    var size by remember(code) { mutableStateOf(12f) }
    Text(
        code, color = Muted, fontSize = size.sp, maxLines = 1, softWrap = false,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = modifier,
        onTextLayout = { if (it.hasVisualOverflow && size > 9.5f) size -= 0.5f },
    )
}

private val ProfitGreen: Color @Composable get() = Green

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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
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
                Text("Paste the supplier's WhatsApp message", fontWeight = FontWeight.SemiBold)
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
fun AddSareeScreen(sareeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit, onCopy: (() -> Unit)? = null) {
    // Kept with the form: whether this saree may change supplier.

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

    val replacement by vm.replacement.collectAsStateWithLifecycle()
    var replacing by rememberSaveable { mutableStateOf<String?>(null) }
    val replacePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val old = photos.firstOrNull { it.path == replacing }
        if (uri != null && old != null) vm.pickReplacement(old, uri)
        replacing = null
    }
    replacement?.let { r -> ReplacePhotoDialog(r, onReplace = vm::confirmReplacement, onCancel = vm::cancelReplacement) }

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
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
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
                onReplace = { p ->
                    replacing = p.path
                    replacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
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
            val lockedTo by vm.lockedTo.collectAsStateWithLifecycle()
            if (lockedTo != null) {
                Text("Supplier", fontWeight = FontWeight.SemiBold)
                Text("$lockedTo \u00B7 Locked", fontWeight = FontWeight.SemiBold)
                Text("This saree has orders, so its supplier cannot be changed.", color = Muted, fontSize = 13.sp)
                if (onCopy != null) androidx.compose.material3.TextButton(onClick = onCopy) { Text("Copy to another supplier") }
            } else if (wholesalers.size > 1) {
                Text("Supplier", fontWeight = FontWeight.SemiBold)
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
                    "Supplier cost",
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
            FormattedField(form.notes, { v -> vm.change { it.copy(notes = v) } })
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun SareeDetailScreen(sareeId: Long, onBack: () -> Unit, onEdit: (Long) -> Unit, onCopy: (Long) -> Unit = {}, onEditTemplate: (Long) -> Unit, onNewOrder: (Long) -> Unit, onOpenCart: () -> Unit = {}, onAddColor: (Long, String) -> Unit = { id, _ -> onNewOrder(id) }) {
    val vm = appViewModel(key = "saree-detail-$sareeId") { SareeDetailViewModel(it, sareeId) }
    val saree by vm.saree.collectAsStateWithLifecycle()
    val wholesalerName by vm.wholesalerName.collectAsStateWithLifecycle()
    val archived by vm.archived.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val videos by vm.videos.collectAsStateWithLifecycle()
    val sareeColors by vm.colors.collectAsStateWithLifecycle()
    val posts by vm.posts.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val terms by vm.terms.collectAsStateWithLifecycle()
    val cartCount = appViewModel(key = "cart-bar") { com.saayu.collection.ui.cart.CartBarViewModel(it) }
        .summary.collectAsStateWithLifecycle().value.first
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var priceReply by remember { mutableStateOf<com.saayu.collection.domain.share.PriceVariant?>(null) }
    var showShare by remember { mutableStateOf(false) }
    var viewerAt by remember { mutableStateOf<Int?>(null) }
    var fullscreenVideo by remember { mutableStateOf<java.io.File?>(null) }
    val s = saree
    if (showShare && s != null) com.saayu.collection.ui.share.SareeShareComposer(vm, s, onDismiss = { showShare = false })
    priceReply?.let { variant -> com.saayu.collection.ui.share.PriceReplyComposer(s?.id ?: 0L, variant, onDismiss = { priceReply = null }) }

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
                actions = {
                    IconButton(onClick = onOpenCart) {
                        androidx.compose.material3.BadgedBox(badge = {
                            if (cartCount > 0) androidx.compose.material3.Badge { Text("$cartCount") }
                        }) {
                            Icon(Icons.Filled.ShoppingCart, contentDescription = "Open cart")
                        }
                    }
                },
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (s != null && archived == false) {
                Surface(color = MaterialTheme.colorScheme.background, shadowElevation = 8.dp) {
                    Row(
                        Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showShare = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.5.dp, Plum),
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Share", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        Button(
                            onClick = { onNewOrder(s.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Icon(Icons.Filled.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Add to cart", fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (archived == true) {
                Text(
                    "${wholesalerName.ifBlank { "This supplier" }} is archived, so this saree cannot be shared or sold. Reactivate the supplier to offer it again.",
                    color = MaterialTheme.colorScheme.error, fontSize = 13.sp,
                )
            }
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
            // A single video with nothing else to swipe to needs no circle.
            val videoCircles = if (photoPaths.size + videos.size > 1) videos else emptyList()
            if (sareeColors.isNotEmpty() || videoCircles.isNotEmpty()) {
                // Tapping a color or video only shows it above. What to share is chosen in the Share sheet.
                ColorSwatches(
                    colors = sareeColors.distinctBy { it.colorName },
                    cover = photoPaths.firstOrNull(),
                    shownNames = photoPaths.getOrNull(pager.currentPage)
                        ?.let { p -> sareeColors.filter { it.photoPath == p }.map { it.colorName }.toSet() }.orEmpty(),
                    videos = videoCircles,
                    shownVideo = pager.currentPage - photoPaths.size,
                    onVideo = { i -> scope.launch { pager.animateScrollToPage(photoPaths.size + i) } },
                    onTap = { c ->
                        val index = photoPaths.indexOf(c.photoPath)
                        if (index >= 0) scope.launch { pager.animateScrollToPage(index) }
                    },
                )
                val tiles = colorTiles(sareeColors, photoPaths.firstOrNull())
                if (tiles.size > 1) {
                    var showAll by remember { mutableStateOf(false) }
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { showAll = true }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Apps, contentDescription = null, tint = Plum, modifier = Modifier.size(18.dp))
                        Text("  See all ${tiles.size} colors", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    if (showAll) {
                        val shownPhoto = photoPaths.getOrNull(pager.currentPage)
                        AllColorsSheet(
                            tiles = tiles,
                            current = sareeColors.firstOrNull { it.photoPath.isNotEmpty() && it.photoPath == shownPhoto }?.colorName.orEmpty(),
                            onShow = { tile ->
                                showAll = false
                                val index = photoPaths.indexOf(tile.photo)
                                if (index >= 0) scope.launch { pager.animateScrollToPage(index) }
                            },
                            onAdd = if (archived == false) { tile -> showAll = false; onAddColor(sareeId, tile.name) } else null,
                            onDismiss = { showAll = false },
                        )
                    }
                }
            }
            PriceCard(s)
            if (s.notes.isNotBlank()) DetailsCard(s.id, s.notes, canCopy = archived == false)
            if (archived == false) Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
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
                    // Copy stays on the left, Copy + terms in the middle and Terms only on the right. Each opens the composer.
                    Box(Modifier.fillMaxWidth()) {
                        TextAction("Copy", Modifier.align(Alignment.CenterStart)) { priceReply = com.saayu.collection.domain.share.PriceVariant.MESSAGE }
                        TextAction("Copy + terms", Modifier.align(Alignment.Center)) { priceReply = com.saayu.collection.domain.share.PriceVariant.WITH_TERMS }
                        TextAction("Terms only", Modifier.align(Alignment.CenterEnd)) { priceReply = com.saayu.collection.domain.share.PriceVariant.TERMS_ONLY }
                    }
                }
            }
            PostedLog(posts, onMarkPosted = if (archived == false) { { vm.markPosted() } } else null, onRemove = { vm.removePost(it) })
            SareeActionsCard(onEdit = { onEdit(s.id) }, onCopy = { onCopy(s.id) }, onDelete = { confirmDelete = true })
            Box(Modifier.height(0.dp))
        }
    }

    viewerAt?.let { start ->
        val app = context.applicationContext as com.saayu.collection.SaayuApp
        var sharingPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
        val colorNames = photos.map { p -> sareeColors.filter { it.photoPath == p.filePath }.map { it.colorName }.distinct().joinToString(", ") }
        PhotoViewer(
            photos.map { it.filePath }, colorNames, start, onClose = { viewerAt = null },
            onSave = { path, color ->
                val ok = savePhotoToGallery(context, app.container.photos.file(path), listOf(s?.name.orEmpty(), color).filter { it.isNotBlank() }.joinToString(" "))
                android.widget.Toast.makeText(context, if (ok) "Saved to Pictures/Saayu's Collection" else "Could not save the photo", android.widget.Toast.LENGTH_SHORT).show()
            },
            onShare = if (archived == false) { path, color -> sharingPhoto = path to color } else null,
        )
        val shared = sharingPhoto
        if (shared != null && s != null) {
            com.saayu.collection.ui.share.PhotoShareComposer(s, app.container.photos.file(shared.first), shared.second, onDismiss = { sharingPhoto = null })
        }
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
    onReplace: (AddSareeViewModel.PhotoItem) -> Unit,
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
                                .background(PlumFill, RoundedCornerShape(999.dp))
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
                    IconButton(
                        onClick = { onReplace(p) },
                        enabled = !importing,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(4.dp)
                            .size(26.dp)
                            .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = "Replace photo", tint = Color.White, modifier = Modifier.size(16.dp))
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

/** Old and new side by side, whole pictures, before anything changes. */
@Composable
private fun ReplacePhotoDialog(r: AddSareeViewModel.Replacement, onReplace: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Replace photo?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Before" to r.old.path, "After" to r.path).forEach { (label, path) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            PhotoImage(
                                path,
                                Modifier.fillMaxWidth().aspectRatio(0.75f).clip(RoundedCornerShape(12.dp)).background(Blush),
                                maxSide = 600, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            )
                            Text(label, color = Muted, fontSize = 12.sp)
                        }
                    }
                }
                Text("Colors, cover and position stay the same. The old photo is removed when you save.", fontSize = 13.sp)
                if (r.inOrders) Text("Past and current orders of this saree in this color will show the new photo.", color = Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = { TextButton(onClick = onReplace) { Text("Replace") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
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
            lazyItemsIndexed(videos, key = { _, v -> v.path }) { i, v ->
                Box(Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                    if (v.thumbPath.isNotEmpty()) PhotoImage(v.thumbPath, Modifier.fillMaxSize(), maxSide = 300)
                    Box(
                        Modifier.align(Alignment.Center).size(36.dp).background(Color.Black.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                    Text(
                        if (videos.size == 1) VideoStore.formatDuration(v.durationMs) else "${videoName(i, videos.size)} \u00B7 ${VideoStore.formatDuration(v.durationMs)}",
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
                VideoPage(v, videoName(page - paths.size, videos.size), fileOf(v), active = state.currentPage == page, onFullscreen = onFullscreen)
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
private fun VideoPage(video: SareeVideo, name: String, file: java.io.File, active: Boolean, onFullscreen: (java.io.File) -> Unit) {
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
                "$name \u00B7 " + VideoStore.formatDuration(video.durationMs),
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
internal fun VideoViewer(file: java.io.File, onClose: () -> Unit) {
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

/** Full-screen photos: swipe between them, pinch or double tap to zoom. Shows the color name, with save and share. */
@Composable
private fun PhotoViewer(
    paths: List<String>,
    colorNames: List<String>,
    start: Int,
    onClose: () -> Unit,
    onSave: (path: String, color: String) -> Unit,
    /** Null hides Share. */
    onShare: ((path: String, color: String) -> Unit)?,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val state = rememberPagerState(initialPage = start.coerceIn(0, (paths.size - 1).coerceAtLeast(0))) { paths.size }
        val page = state.currentPage.coerceIn(0, (paths.size - 1).coerceAtLeast(0))
        val color = colorNames.getOrNull(page).orEmpty()
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state, Modifier.fillMaxSize()) { p ->
                ZoomableImage(paths[p])
            }
            IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
            if (paths.size > 1) {
                Text(
                    "${page + 1} / ${paths.size}",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp),
                )
            }
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(color.ifBlank { "Photo ${page + 1}" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f), maxLines = 1)
                IconButton(onClick = { onSave(paths[page], color) }) {
                    Icon(Icons.Filled.Download, contentDescription = "Save to gallery", tint = Color.White)
                }
                if (onShare != null) IconButton(onClick = { onShare(paths[page], color) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun ZoomableImage(path: String) {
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
internal fun Swatch(hex: String, size: Int = 18) {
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
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                        modifier = Modifier.fillMaxWidth().stayAboveKeyboard(),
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

@Composable
private fun ColorSwatches(
    colors: List<SareeColor>,
    cover: String?,
    /** Colors of the photo on screen, also when it is a color's second or third photo. */
    shownNames: Set<String>,
    videos: List<SareeVideo>,
    /** Index of the video on screen; anything else means a photo is showing. */
    shownVideo: Int,
    onVideo: (Int) -> Unit,
    onTap: (SareeColor) -> Unit,
) {
    // The row follows the photo: the circle on screen moves to the middle. Dragging the row by hand still works.
    val scroll = rememberScrollState()
    val active = if (shownVideo in videos.indices) colors.size + shownVideo else colors.indexOfFirst { it.colorName in shownNames }
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.LaunchedEffect(active) {
        if (active < 0) return@LaunchedEffect
        val view = androidx.compose.runtime.snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val middle = with(density) { ((CIRCLE_WIDTH + CIRCLE_GAP) * active + CIRCLE_WIDTH / 2).roundToPx() }
        scroll.animateScrollTo((middle - view / 2).coerceIn(0, scroll.maxValue))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(CIRCLE_GAP), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(scroll)) {
        colors.forEach { c ->
            DetailCircle(c.colorName, shown = c.colorName in shownNames, onTap = { onTap(c) }) {
                // A typed name the app has no color value for shows its photo instead of a white circle.
                val photo = c.photoPath.ifBlank { cover.takeIf { colors.size == 1 }.orEmpty() }
                if (swatchColor(c.colorHex) == null && photo.isNotEmpty()) PhotoImage(photo, Modifier.size(32.dp).clip(CircleShape), maxSide = 200)
                else Swatch(c.colorHex, 32)
            }
        }
        videos.forEachIndexed { i, v ->
            DetailCircle(videoName(i, videos.size), shown = i == shownVideo, onTap = { onVideo(i) }) {
                if (v.thumbPath.isNotEmpty()) PhotoImage(v.thumbPath, Modifier.size(32.dp).clip(CircleShape), maxSide = 200)
                Box(Modifier.size(32.dp).background(if (v.thumbPath.isEmpty()) PlumFill else Color.Black.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private val CIRCLE_WIDTH = 60.dp
private val CIRCLE_GAP = 10.dp

/** "Video", or "Video 1", "Video 2" when a saree has several. */
internal fun videoName(index: Int, count: Int) = if (count == 1) "Video" else "Video ${index + 1}"

/** One circle with its name under the saree photo; the one on screen has a plum ring. */
@Composable
private fun DetailCircle(label: String, shown: Boolean, onTap: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.width(CIRCLE_WIDTH).clickable(onClick = onTap), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(
            Modifier
                .size(40.dp)
                .border(if (shown) 2.dp else 0.dp, if (shown) Plum else Color.Transparent, CircleShape)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) { content() }
        Text(
            label, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            color = if (shown) Plum else Muted, fontWeight = if (shown) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
