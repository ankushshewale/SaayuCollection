package com.saayu.collection.ui.shipping

import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.Icons
import androidx.compose.material3.HorizontalDivider
import com.saayu.collection.ui.money.BesideOrAbove
import com.saayu.collection.ui.MainPhotoNote
import com.saayu.collection.ui.SareeThumb
import com.saayu.collection.data.ShippedRow
import java.util.Locale
import java.time.format.DateTimeFormatter
import com.saayu.collection.domain.DateGroups
import android.graphics.Bitmap
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.saayu.collection.domain.LabelRegion
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.PendingParcel
import com.saayu.collection.data.ReadyOrder
import com.saayu.collection.data.ShippingBoard
import com.saayu.collection.domain.ParcelLabel
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.ConfirmSheet
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.StatusPill
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.theme.Amber
import com.saayu.collection.ui.theme.AmberSoft
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Green
import com.saayu.collection.ui.theme.GreenSoft
import com.saayu.collection.ui.theme.Grey
import com.saayu.collection.ui.theme.GreySoft
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumDark
import com.saayu.collection.ui.theme.Red
import com.saayu.collection.ui.theme.RedSoft

/** The bytes of a picked or shared picture, unchanged. */
fun readPickedPhoto(context: android.content.Context, uri: Uri): ByteArray? =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val bytes = input.readBytes()
        bytes.takeIf { it.size <= 40 * 1024 * 1024 }
    }

/** A short notice in the app's soft colors: "ok", "warn", "bad" or anything else for plain. */
@Composable
fun Message(level: String, text: String, modifier: Modifier = Modifier) {
    val (bg, fg) = when (level) {
        "ok" -> GreenSoft to Green
        "warn" -> AmberSoft to Amber
        "bad" -> RedSoft to Red
        else -> Blush to PlumDark
    }
    Text(text, color = fg, fontSize = 13.sp, modifier = modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).padding(12.dp))
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Thumb(path: String?, size: Int = 56) {
    val image = path?.let { rememberParcelImage(it, 200) }
    val shape = Modifier.size(size.dp).clip(RoundedCornerShape(8.dp)).background(Color3B)
    if (image != null) Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = shape) else Box(shape)
}

private val Color3B = androidx.compose.ui.graphics.Color(0xFF3B3136)

@Composable
private fun ParcelPill(vm: ParcelsViewModel, p: PendingParcel) {
    when {
        !p.parcel.isRead -> StatusPill("Reading", GreySoft, Grey)
        p.duplicateOrderId != null -> StatusPill("Duplicate docket", RedSoft, Red)
        p.conflict -> StatusPill("Conflict", RedSoft, Red)
        p.parcel.docket.isEmpty() && p.choices.isNotEmpty() -> StatusPill("Choose number", AmberSoft, Amber)
        p.parcel.docket.isEmpty() -> StatusPill("Unreadable", RedSoft, Red)
        p.sameAs != null -> StatusPill("Same parcel?", AmberSoft, Amber)
        vm.picks(p).isNotEmpty() -> StatusPill("Ready to review", GreenSoft, Green)
        p.candidates.size > 1 -> StatusPill("${p.candidates.size} possible orders", AmberSoft, Amber)
        p.candidates.isEmpty() -> StatusPill("No match: pending", GreySoft, Grey)
        else -> StatusPill("Choose order", AmberSoft, Amber)
    }
}

@Composable
private fun Batch(board: ShippingBoard) {
    if (board.total == 0) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("${board.done} of ${board.total} shipped", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${board.total - board.done} pending", color = Muted, fontSize = 13.sp)
        }
        LinearProgressIndicator(progress = { board.done.toFloat() / board.total }, modifier = Modifier.fillMaxWidth())
    }
}

/** The Shipping Inbox: the waiting parcels, the four steps of one review, and the result. */
@Composable
fun ShippingInboxScreen(openFirst: Boolean, onBack: () -> Unit, onOpenOrder: (Long) -> Unit, onSort: (Long) -> Unit) {
    val vm = appViewModel { ParcelsViewModel(it) }
    val board by vm.board.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var startFirst by rememberSaveable { mutableStateOf(openFirst) }
    LaunchedEffect(Unit) {
        if (startFirst) {
            startFirst = false
            vm.openFirstWhenRead()
        } else {
            (context.applicationContext as com.saayu.collection.SaayuApp).container.shipping.readInBackground()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        vm.addPhotos(uris) { readPickedPhoto(context, it) }
    }
    val addPhotos = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    val b = board
    val open = b?.parcel(vm.openId)
    val done = vm.shipped
    BackHandler(enabled = open != null || done != null) { if (open != null && vm.step > 0 && done == null) vm.step-- else vm.toList() }

    when {
        done != null && b != null -> SuccessPage(vm, b, done, onOpenOrder)
        open != null && b != null -> ReviewPage(vm, b, open, onOpenOrder)
        else -> ListPage(vm, b, onBack, addPhotos, onOpenOrder, onSort)
    }

    vm.message?.let { text -> ConfirmSheet("Shipping Inbox", text, onDismiss = { vm.message = null }) }
}

@Composable
private fun ListPage(vm: ParcelsViewModel, board: ShippingBoard?, onBack: () -> Unit, addPhotos: () -> Unit, onOpenOrder: (Long) -> Unit, onSort: (Long) -> Unit) {
    val progress by vm.progress.collectAsStateWithLifecycle()
    val unsorted by vm.unsorted.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { BackTopBar("Shipping Inbox", onBack) },
        bottomBar = {
            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Button(onClick = addPhotos, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Add label photos", fontWeight = FontWeight.SemiBold) }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            unsorted.forEach { (share, count) ->
                Card {
                    Text("Shared, not sorted yet: $count ${if (count == 1) "image" else "images"}", fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = { onSort(share) }) { Text("Choose: parcel labels or sarees") }
                }
            }
            progress?.let { (read, all) ->
                Card {
                    Text("Reading labels on this phone", fontWeight = FontWeight.Bold)
                    LinearProgressIndicator(progress = { if (all == 0) 0f else read.toFloat() / all }, modifier = Modifier.fillMaxWidth())
                    Text("$read of $all. Saved first, nothing is uploaded.", color = Muted, fontSize = 13.sp)
                }
            }
            if (board == null) return@Column
            Batch(board)
            board.pending.forEach { p ->
                Surface(
                    onClick = { vm.open(p.parcel.id) }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Thumb(p.photos.firstOrNull()?.filePath)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Parcel ${p.parcel.id}", fontWeight = FontWeight.Bold)
                            Text(p.parcel.docket.ifEmpty { "No docket yet" }, fontSize = 13.sp)
                            ParcelPill(vm, p)
                        }
                    }
                }
            }
            if (board.pending.isEmpty() && unsorted.isEmpty()) Message("ok", "No parcels pending. Share label photos from WhatsApp, or add them here.")
            if (board.shipped.isNotEmpty()) Text("Recently shipped from here", color = Muted, fontSize = 13.sp)
            DateGroups.byDay(board.shipped, { it.shippedAt }).forEach { (day, rows) ->
                Text(day?.let(com.saayu.collection.domain.DisplayDate::day) ?: "Date not available", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Surface(
                    shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        rows.forEachIndexed { i, row ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ShippedLine(row) { onOpenOrder(row.orderId) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShippedLine(row: ShippedRow, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open order", onClick = onOpen).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BesideOrAbove({ SareeThumb(row.photo, row.units, 48) }, Modifier.weight(1f)) {
            Text(row.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(listOf(row.courier, row.docket).filter { it.isNotBlank() }.joinToString(" \u00B7 "), fontSize = 13.sp)
            Text("#${row.orderId} \u00B7 ${row.units} ${if (row.units == 1) "saree" else "sarees"}", color = Muted, fontSize = 12.sp)
            MainPhotoNote(row.mainOnly)
            if (row.delivered) StatusPill("Delivered", GreenSoft, Green)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted)
    }
}

private val steps = listOf("Photo", "Docket", "Order", "Confirm")

@Composable
private fun ReviewPage(vm: ParcelsViewModel, board: ShippingBoard, p: PendingParcel, onOpenOrder: (Long) -> Unit) {
    val picks = vm.picks(p)
    val blocker = board.blocker(p, picks)
    val scroll = remember(p.parcel.id, vm.step) { androidx.compose.foundation.ScrollState(0) }
    Scaffold(
        topBar = { BackTopBar("Parcel ${p.parcel.id}", { vm.toList() }) { TextButton(onClick = vm::decideLater) { Text("Decide later") } } },
        bottomBar = {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { if (vm.step > 0) vm.step-- else vm.toList() }, modifier = Modifier.weight(0.4f).heightIn(min = 52.dp)) { Text("Back", fontWeight = FontWeight.Bold) }
                if (vm.step < 3) {
                    Button(onClick = { vm.step++ }, modifier = Modifier.weight(0.6f).heightIn(min = 52.dp)) { Text("Next", fontWeight = FontWeight.Bold) }
                } else {
                    Button(onClick = { vm.askToConfirm(p, board) }, enabled = blocker == null, modifier = Modifier.weight(0.6f).heightIn(min = 52.dp)) {
                        Text("Review and mark shipped", fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                steps.forEachIndexed { i, name ->
                    Column(Modifier.weight(1f).clickable { vm.step = i }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${i + 1}. $name", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (i == vm.step) Plum else Muted)
                        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp).background(if (i == vm.step) Plum else MaterialTheme.colorScheme.outlineVariant))
                    }
                }
            }
            val photo = p.photos.firstOrNull()?.filePath
            when (vm.step) {
                0 -> {
                    PhotoBlock(p, 400)
                    MergeBlock(vm, p)
                }
                1 -> {
                    p.photos.forEach { shot -> LabelViewer(shot.filePath, 230.dp, vm.rereading) { vm.reread(p, shot.filePath, it) } }
                    DocketBlock(vm, p, onOpenOrder)
                }
                2 -> OrderBlock(vm, board, p)
                else -> {
                    // Why the button below is off comes first, where it can be seen.
                    if (blocker != null) Message("bad", blocker)
                    Warnings(board, p, picks)
                    Facts(board, p, picks)
                    if (photo != null) LabelViewer(photo, 230.dp)
                }
            }
        }
    }

    val reviewing = vm.reviewing
    if (reviewing != null && reviewing.parcelId == p.parcel.id) {
        val ids = reviewing.picks.map { it.orderId }
        val warnings = board.warnings(p, ids).joinToString("\n") { "\u26A0 ${it.second}" }
        val unpaid = reviewing.picks.filter { it.due > 0 }.mapNotNull { pick -> board.order(pick.orderId)?.let { o ->
            "#${o.id} ${o.name}: ${com.saayu.collection.domain.Pricing.rupees(pick.due)} still due from the customer (total ${com.saayu.collection.domain.Pricing.rupees(o.price)}, received ${com.saayu.collection.domain.Pricing.rupees(o.received)})"
        } }.joinToString("\n")
        ConfirmSheet(
            title = "Mark ${ids.joinToString(" and ") { "order #$it" }} as shipped?",
            text = listOfNotNull(
                unpaid.ifEmpty { null },
                "${p.parcel.courier} \u00B7 ${p.parcel.docket}",
                ids.mapNotNull { board.order(it) }.joinToString("\n") { "#${it.id} ${it.name}: ${it.items}" },
                warnings.ifEmpty { "No warnings." },
                "The original photo is saved with the order. No message is sent to the customer.",
            ).joinToString("\n\n"),
            // With money still due the safe choice is the big button.
            confirm = if (unpaid.isEmpty()) "Confirm and mark shipped" else "Don't ship",
            onConfirm = if (unpaid.isEmpty()) vm::confirm else vm::cancelConfirm,
            onDismiss = vm::cancelConfirm,
            dismiss = if (unpaid.isEmpty()) "Cancel" else "",
            extra = { if (unpaid.isNotEmpty()) androidx.compose.material3.OutlinedButton(onClick = vm::confirm, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Ship anyway") } },
        )
    }
}

/** The parcel's photos: usually one; a second one of the same parcel is shown below it. */
@Composable
private fun PhotoBlock(p: PendingParcel, height: Int) {
    p.photos.forEach { LabelViewer(it.filePath, height.dp) }
}

@Composable
private fun MergeBlock(vm: ParcelsViewModel, p: PendingParcel) {
    val other = p.sameAs ?: return
    Card {
        Message("warn", "Same docket or photo as parcel $other. Is this another photo of the same parcel?")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.group(p.parcel.id, other) }) { Text("Yes, group them") }
            TextButton(onClick = { vm.keepSeparate(p.parcel.id) }) { Text("No, keep separate") }
        }
    }
}

/** The part of the photo last read, to compare the digits with. */
@Composable
private fun ReadPart(path: String, region: LabelRegion) {
    val image = rememberParcelImage(path, 2048) ?: return
    val part = remember(image, region) {
        val source = image.asAndroidBitmap()
        val left = (region.left * source.width).toInt().coerceIn(0, source.width - 1)
        val top = (region.top * source.height).toInt().coerceIn(0, source.height - 1)
        Bitmap.createBitmap(
            source, left, top,
            ((region.right - region.left) * source.width).toInt().coerceIn(1, source.width - left),
            ((region.bottom - region.top) * source.height).toInt().coerceIn(1, source.height - top),
        ).asImageBitmap()
    }
    Image(part, contentDescription = "Part of the label that was read", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(96.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocketBlock(vm: ParcelsViewModel, p: PendingParcel, onOpenOrder: (Long) -> Unit) {
    val context = LocalContext.current
    val id = p.parcel.id
    var docket by remember(id) { mutableStateOf(p.parcel.docket) }
    var other by remember(id) { mutableStateOf(p.parcel.courier.isNotBlank() && p.parcel.courier !in ParcelLabel.couriers) }
    // A number filled in by the reader arrives after the screen opened. A typed one is left as it is in the box.
    LaunchedEffect(p.parcel.docket, p.parcel.typed) { if (!p.parcel.typed) docket = p.parcel.docket }
    var discard by remember { mutableStateOf(false) }
    val clearer = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.addClearerPhoto(id, readPickedPhoto(context, uri))
    }
    Card {
        Text("Courier and docket", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ParcelLabel.couriers.forEach { name ->
                FilterChip(selected = !other && p.parcel.courier == name, onClick = { other = false; vm.setCourier(id, name) }, label = { Text(name) })
            }
            FilterChip(selected = other, onClick = { other = true; vm.setCourier(id, "") }, label = { Text("Other") })
        }
        if (other) {
            var name by remember(id) { mutableStateOf(p.parcel.courier.takeIf { it !in ParcelLabel.couriers }.orEmpty()) }
            Field("Courier name", name, { name = it; vm.setCourier(id, it) })
        }
        vm.readParts[id]?.let { (path, region) -> ReadPart(path, region) }
        Field("Docket number", docket, {
            docket = ParcelLabel.clean(it)
            vm.setDocket(id, docket)
        }, keyboardType = KeyboardType.Ascii)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                val c = p.confidence
                StatusPill(c.label, if (c.level == "ok") GreenSoft else if (c.level == "warn") AmberSoft else RedSoft, if (c.level == "ok") Green else if (c.level == "warn") Amber else Red)
            }
            TextButton(onClick = { copy(context, "Docket number", docket) }, enabled = docket.isNotEmpty()) { Text("Copy") }
        }
        if (p.conflict) {
            Message("bad", "Neither is filled in. Look at the label and choose.")
        } else if (p.parcel.isRead && p.parcel.docket.isEmpty()) {
            if (p.choices.isNotEmpty()) Message("warn", "No barcode confirms this number. Compare it with the label before using it.")
            else Message("bad", "The number could not be read. Zoom to it and read again, type it, or add a clearer photo.")
        }
        p.choices.forEach { (value, source) ->
            OutlinedButton(onClick = { docket = value; vm.setDocket(id, value) }, modifier = Modifier.fillMaxWidth()) { Text("$source: $value") }
        }
        if (p.parcel.isRead && p.parcel.docket.isEmpty()) {
            OutlinedButton(onClick = { clearer.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Add a clearer photo") }
        }
        ParcelLabel.formatNote(p.parcel.courier, p.parcel.docket)?.let { Message("warn", it) }
        p.duplicateOrderId?.let { order ->
            Message("bad", "This docket is already on shipped order #$order. It cannot be attached again.")
            OutlinedButton(onClick = { onOpenOrder(order) }) { Text("Open that order") }
        }
        TextButton(onClick = { discard = true }) { Text("Discard this parcel", color = Red) }
    }
    if (discard) ConfirmSheet(
        "Discard this parcel?", "Its photo is deleted. No order is changed.",
        confirm = "Discard", onConfirm = { discard = false; vm.discard(id) }, onDismiss = { discard = false },
    )
}

@Composable
private fun Candidate(order: ReadyOrder, selected: Boolean, why: String, matched: Boolean, onClick: () -> Unit) {
    Surface(
        selected = selected, onClick = onClick, shape = RoundedCornerShape(12.dp),
        color = if (selected) Blush else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, if (selected) Plum else MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RadioButton(selected = selected, onClick = null)
            if (order.photo != null) PhotoImage(order.photo, Modifier.width(44.dp).height(54.dp).clip(RoundedCornerShape(6.dp)), maxSide = 200)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("#${order.id} ${order.name}", fontWeight = FontWeight.Bold)
                Text(order.items, fontSize = 13.sp)
                Text("${order.address} \u00B7 ${order.mobile}", color = Muted, fontSize = 12.sp)
                StatusPill(why, if (matched) GreenSoft else AmberSoft, if (matched) Green else Amber)
            }
        }
    }
}

@Composable
private fun OrderBlock(vm: ParcelsViewModel, board: ShippingBoard, p: PendingParcel) {
    if (p.sameAs != null) return MergeBlock(vm, p)
    p.duplicateOrderId?.let { return Message("bad", "Fix the duplicate docket first: it is already on order #$it.") }
    val id = p.parcel.id
    val picks = vm.picks(p)
    var all by remember(id) { mutableStateOf(false) }
    val matched = p.candidates.mapNotNull { c -> board.order(c.orderId)?.let { it to c.why } }
    Text("Ready-to-ship orders", color = Plum, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    if (matched.size > 1) Message("warn", "${matched.size} orders match. Check the saree and colour with the supplier; none is preselected.")
    // Choosing replaces the choice; more than one order only through "in this one parcel" below.
    matched.forEach { (o, why) -> Candidate(o, o.id in picks, why, true) { vm.pick(id, listOf(o.id)) } }
    val together = matched.map { it.first }
    if (together.size > 1 && together.map { it.key }.distinct().size == 1) {
        val ids = together.map { it.id }
        val on = picks.size > 1
        OutlinedButton(onClick = { vm.pick(id, if (on) emptyList() else ids) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (on) "\u2713 One parcel holds all ${ids.size} orders (tap to undo)" else "These ${ids.size} orders are in this one parcel")
        }
    }
    if (matched.isEmpty()) {
        Message("plain", "No ready-to-ship order matches this label. The photo stays in the Shipping Inbox and is matched again later. Orders that are not ready are never offered.")
    }
    val others = board.ready.filter { o -> matched.none { it.first.id == o.id } }
    others.filter { it.id in picks && !all }.forEach { o -> Candidate(o, true, "Picked from all ready orders", false) { vm.pick(id, emptyList()) } }
    TextButton(onClick = { all = !all }) { Text(if (all) "Hide" else "Choose another ready order") }
    if (all) {
        others.forEach { o -> Candidate(o, o.id in picks, "Picked from all ready orders", false) { vm.pick(id, listOf(o.id)) } }
        if (others.isEmpty()) Text("No other ready orders.", color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun Warnings(board: ShippingBoard, p: PendingParcel, picks: List<Long>) {
    val list = board.warnings(p, picks)
    if (list.isEmpty()) Message("ok", "\u2713 No warnings")
    list.forEach { (level, text) -> Message(level, "\u26A0 $text") }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

/** Everything about the chosen order, to check against the label before confirming. */
@Composable
private fun Facts(board: ShippingBoard, p: PendingParcel, picks: List<Long>) {
    val orders = picks.mapNotNull { board.order(it) }
    if (orders.isEmpty()) return Card { Text("No order chosen", fontWeight = FontWeight.Bold) }
    orders.forEach { o ->
        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (o.photo != null) PhotoImage(o.photo, Modifier.width(52.dp).height(64.dp).clip(RoundedCornerShape(6.dp)), maxSide = 200)
                Column {
                    Text("Order #${o.id} \u00B7 ${o.name}", fontWeight = FontWeight.Bold)
                    Text(o.items, fontSize = 13.sp)
                    Text("${o.address} \u00B7 ${o.mobile}", color = Muted, fontSize = 12.sp)
                }
            }
            Line("Supplier", o.wholesalerName)
            Line("Customer paid", "${Pricing.rupees(o.received)} of ${Pricing.rupees(o.price)}")
            Line("Paid to supplier", "${Pricing.rupees(o.paidOut)} of ${Pricing.rupees(o.wholesalePrice)}")
            Line("Now", "Paid, waiting to ship")
            Line("After confirm", "Shipped \u00B7 ${p.parcel.courier.ifEmpty { "-" }} ${p.parcel.docket.ifEmpty { "-" }}")
        }
    }
}

@Composable
private fun SuccessPage(vm: ParcelsViewModel, board: ShippingBoard, s: Shipped, onOpenOrder: (Long) -> Unit) {
    val next = vm.next(board)
    Scaffold(topBar = { BackTopBar("Shipping Inbox", { vm.toList() }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card {
                Text("\u2713 ${s.orderIds.joinToString(" and ") { "Order #$it" }} marked shipped", color = Green, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("${s.name} \u00B7 ${s.courier} ${s.docket}. Photo saved. Nothing was sent to the customer.", color = Muted, fontSize = 13.sp)
                Batch(board)
            }
            if (next != null) {
                if (vm.countdown > 0) Message("plain", "Opening parcel ${next.parcel.id} for review in ${vm.countdown}s. It will not be confirmed for you.")
                Button(onClick = { vm.open(next.parcel.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Next pending parcel (${next.parcel.id})") }
                if (vm.countdown > 0) OutlinedButton(onClick = vm::stopCountdown, modifier = Modifier.fillMaxWidth()) { Text("Stay here") }
            } else {
                Card {
                    Text("Batch summary", fontWeight = FontWeight.Bold)
                    Text("${board.done} shipped. ${board.pending.size} still pending.")
                    board.pending.forEach {
                        val why = when {
                            it.duplicateOrderId != null -> "duplicate docket"
                            vm.putOffReason(it.parcel.id) -> "you chose Decide later"
                            it.candidates.isEmpty() -> "no ready order yet"
                            else -> "needs review"
                        }
                        Text("Parcel ${it.parcel.id}: $why", color = Muted, fontSize = 13.sp)
                    }
                }
            }
            OutlinedButton(onClick = vm::toList, modifier = Modifier.fillMaxWidth()) { Text("Return to queue") }
            TextButton(onClick = { vm.stopCountdown(); onOpenOrder(s.orderIds.first()) }, modifier = Modifier.fillMaxWidth()) { Text("View order (track, reshare, parcel photo)") }
        }
    }
}

fun copy(context: android.content.Context, label: String, text: String) {
    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    android.widget.Toast.makeText(context, "$label copied", android.widget.Toast.LENGTH_SHORT).show()
}
