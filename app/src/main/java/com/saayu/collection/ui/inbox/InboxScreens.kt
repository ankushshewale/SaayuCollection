package com.saayu.collection.ui.inbox

import com.saayu.collection.ui.sarees.videoName
import androidx.compose.ui.graphics.Color
import com.saayu.collection.ui.sarees.VideoViewer
import com.saayu.collection.data.InboxItem
import com.saayu.collection.data.VideoStore
import androidx.compose.material.icons.filled.PlayCircle
import com.saayu.collection.ui.stayAboveKeyboard
import java.util.Locale
import java.time.format.DateTimeFormatter
import com.saayu.collection.domain.DateGroups
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material3.AlertDialog
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.InboxItemType
import com.saayu.collection.data.InboxState
import com.saayu.collection.domain.Pricing
import com.saayu.collection.ui.BackTopBar
import com.saayu.collection.ui.Field
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.StatusPill
import com.saayu.collection.ui.appViewModel
import com.saayu.collection.ui.digitsOnly
import com.saayu.collection.ui.sarees.FormattedField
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

private fun summary(card: DraftCard): String {
    val photos = card.photoCount
    val messages = card.items.count { it.type == InboxItemType.TEXT }
    val videos = card.videoCount
    return listOfNotNull(
        if (card.added?.sareeDeleted == true) "Saree deleted" else "$photos ${if (photos == 1) "photo" else "photos"}",
        "$messages ${if (messages == 1) "message" else "messages"}".takeIf { messages > 0 },
        "$videos ${if (videos == 1) "video" else "videos"}".takeIf { videos > 0 },
    ).joinToString(" \u00B7 ")
}

/** "5 minutes ago" for a week, then the date. */
private fun ago(time: Long): String {
    val now = System.currentTimeMillis()
    return if (now - time < DateUtils.WEEK_IN_MILLIS) DateUtils.getRelativeTimeSpanString(time, now, DateUtils.MINUTE_IN_MILLIS).toString()
    else com.saayu.collection.domain.DisplayDate.day(time)
}

@Composable
private fun StatePill(state: InboxState) = when (state) {
    InboxState.READY -> StatusPill("Ready", GreenSoft, Green)
    InboxState.ADDED -> StatusPill("Added", GreySoft, Grey)
    else -> StatusPill("Collecting", AmberSoft, Amber)
}

@Composable
private fun Note(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(AmberSoft, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = Amber, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun DraftRow(card: DraftCard, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val cover = card.cover
            val shape = Modifier.size(56.dp).clip(RoundedCornerShape(10.dp))
            // An added draft says why it has no picture instead of showing a blank box.
            val why = card.added?.let { if (it.sareeDeleted) "Saree\ndeleted" else "Photos\nmoved to\ncatalogue" }
            val blank: @Composable () -> Unit = {
                Box(shape.background(Blush), contentAlignment = Alignment.Center) {
                    if (why != null) Text(why, color = PlumDark, fontSize = 9.sp, lineHeight = 11.sp, textAlign = TextAlign.Center)
                }
            }
            val picture = cover ?: card.videoThumb
            if (picture != null) PhotoImage(picture, shape, maxSide = 200, onMissing = blank) else blank()
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(card.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summary(card), color = Muted, fontSize = 13.sp)
                Text("Changed ${ago(card.draft.updatedAt)}", color = Muted, fontSize = 12.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Muted)
        }
    }
}

/** One video of a draft: its first frame, length and size. A tap plays it. */
@Composable
private fun DraftVideoRow(item: InboxItem, name: String, onRemove: () -> Unit) {
    val context = LocalContext.current
    val file = remember(item.filePath) { java.io.File(context.filesDir, item.filePath) }
    var playing by rememberSaveable(item.id) { mutableStateOf(false) }
    val there = item.filePath.isNotEmpty() && file.isFile
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).background(Blush).clickable(enabled = there) { playing = true },
            contentAlignment = Alignment.Center,
        ) {
            if (item.thumbPath.isNotEmpty()) PhotoImage(item.thumbPath, Modifier.fillMaxSize(), maxSide = 300)
            Icon(Icons.Filled.PlayCircle, contentDescription = "Play $name", tint = Color.White, modifier = Modifier.size(32.dp).background(Color.Black.copy(alpha = 0.55f), androidx.compose.foundation.shape.CircleShape))
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text("${VideoStore.formatDuration(item.durationMs)} \u00B7 ${VideoStore.formatSize(item.sizeBytes)}", color = Muted, fontSize = 13.sp)
            if (!there) Text("Missing from the phone. Remove it.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, contentDescription = "Remove video") }
    }
    if (playing) VideoViewer(file, onClose = { playing = false })
}

/** The compact way into the inbox on the Sarees screen. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun InboxEntry(onOpen: () -> Unit) {
    val vm = appViewModel { InboxViewModel(it) }
    val cards by vm.cards.collectAsStateWithLifecycle()
    val all = cards.orEmpty()
    val ready = all.count { it.draft.state == InboxState.READY }
    val collecting = all.count { it.draft.state == InboxState.COLLECTING }
    val unsorted = all.count { it.draft.state == InboxState.UNSORTED }
    Surface(onClick = onOpen, shape = RoundedCornerShape(12.dp), color = Blush, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Inbox, contentDescription = null, tint = Plum, modifier = Modifier.size(20.dp))
            // The counts drop under the name when the two do not fit side by side. Sharing one line, large text
            // squeezed the name to a letter wide and the card filled the screen.
            FlowRow(Modifier.weight(1f).padding(start = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Saree Inbox", fontWeight = FontWeight.SemiBold, color = PlumDark, modifier = Modifier.padding(end = 10.dp))
                Text(
                    listOfNotNull("$ready ready", "$collecting collecting".takeIf { collecting > 0 }, "$unsorted to sort".takeIf { unsorted > 0 }).joinToString(" \u00B7 "),
                    color = PlumDark,
                    fontSize = 13.sp,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = PlumDark)
        }
    }
}

/** Asks where a saved share should go. Shown over whatever screen is open, which stays as it was. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareChooser(onOpenDraft: (Long) -> Unit, onAddSareeNow: () -> Unit, onOpenParcels: () -> Unit) {
    val vm = appViewModel(key = "share-chooser") { InboxViewModel(it) }
    val cards by vm.cards.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val later by vm.later.collectAsStateWithLifecycle()
    // The oldest waiting share first, so several are answered in the order they came.
    val share = cards.orEmpty().filter { it.draft.state == InboxState.UNSORTED && it.draft.id !in later }.minByOrNull { it.draft.id } ?: return
    val saving = share.draft.id in busy
    val targets = cards.orEmpty().filter { it.draft.state == InboxState.COLLECTING || it.draft.state == InboxState.READY }
    // Photos can be parcel labels or sarees, so that is asked first; a share without photos can only be sarees.
    var sarees by rememberSaveable(share.draft.id) { mutableStateOf(false) }
    val askKind = !saving && !sarees && share.photos.isNotEmpty()

    // Opened in full: a half-open sheet left the last buttons below the screen, under the navigation bar.
    ModalBottomSheet(
        onDismissRequest = { vm.putOff(share.draft.id) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
      Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 8.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Shared to Saayu's Collection", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(summary(share), color = Muted, fontSize = 13.sp)
            if (saving) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("  Saving what you shared\u2026")
                }
                return@Column
            }
            if (share.draft.missingCount > 0) Note("${share.draft.missingCount} shared file(s) could not be saved. Share them again.")
            vm.error?.let { Note(it) }
            if (askKind) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(share.photos) { PhotoImage(it.filePath, Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)), maxSide = 200) }
                }
                Text("What are these?", color = Muted, fontSize = 13.sp)
                Button(onClick = { vm.toParcels(share.draft.id, onOpenParcels) }, enabled = !vm.sorting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Parcel labels (Shipping Inbox)", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = { sarees = true }, enabled = !vm.sorting, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Sarees (Saree Inbox)", fontWeight = FontWeight.SemiBold)
                }
                if (share.videos.isNotEmpty() || share.items.any { it.type == InboxItemType.TEXT }) {
                    Text("Parcel labels keeps only the photos, not the messages or videos.", color = Muted, fontSize = 12.sp)
                }
                return@Column
            }
            Button(onClick = { vm.newDraft(share.draft.id, onOpenDraft) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("New inbox draft", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(onClick = { vm.addSareeNow(share.draft.id, onAddSareeNow) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Add saree now", fontWeight = FontWeight.SemiBold)
            }
            if (targets.isNotEmpty()) {
                Text("Add to a draft", fontWeight = FontWeight.SemiBold)
                targets.take(8).forEach { t -> DraftRow(t) { vm.addTo(share.draft.id, t.draft.id, onOpenDraft) } }
            }
        }
        // Outside the scrolling part, so these two stay in view however many drafts are listed.
        if (!saving) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.putOff(share.draft.id) }) { Text("Decide later") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.discard(share.draft.id) }) { Text("Discard share", color = MaterialTheme.colorScheme.error) }
            }
        }
      }
    }
}

@Composable
fun InboxScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = appViewModel { InboxViewModel(it) }
    val cards by vm.cards.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(InboxState.COLLECTING) }
    val all = cards.orEmpty()
    val unsorted = all.filter { it.draft.state == InboxState.UNSORTED }
    val shown = all.filter { it.draft.state == filter }

    Scaffold(topBar = { BackTopBar("Saree Inbox", onBack) }) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(InboxState.COLLECTING to "Collecting", InboxState.READY to "Ready", InboxState.ADDED to "Added")) { (state, label) ->
                        FilterChip(selected = filter == state, onClick = { filter = state }, label = { Text("$label (${all.count { it.draft.state == state }})") })
                    }
                }
            }
            if (unsorted.isNotEmpty()) {
                item { Note("${unsorted.size} share(s) waiting to be sorted.", "Sort") { vm.askAgain(unsorted.minOf { it.draft.id }) } }
            }
            if (cards != null && shown.isEmpty()) {
                item {
                    Text(
                        when (filter) {
                            InboxState.READY -> "No drafts are Ready. Open a collecting draft and tap Mark Ready."
                            InboxState.ADDED -> "Nothing added from the inbox yet."
                            else -> "Share a supplier's message or photos from WhatsApp to Saayu's Collection, then choose New inbox draft."
                        },
                        color = Muted,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            DateGroups.byDay(shown, { it.listedAt }).forEach { (day, group) ->
                item(key = "day-$day") {
                    Text(
                        day?.let(com.saayu.collection.domain.DisplayDate::day) ?: "Date not available",
                        color = Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    )
                }
                items(group, key = { it.draft.id }) { card -> DraftRow(card) { onOpen(card.draft.id) } }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
fun InboxDraftScreen(draftId: Long, onBack: () -> Unit, onOpenSaree: (Long) -> Unit) {
    val vm = appViewModel(key = "inbox-draft-$draftId") { InboxDraftViewModel(it, draftId) }
    val card by vm.card.collectAsStateWithLifecycle()
    val wholesalers by vm.wholesalers.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var newMessage by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { vm.addPhotos(it) }

    LaunchedEffect(vm.gone) { if (vm.gone) onBack() }
    // Typed details are kept when leaving the screen or the app.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.save() }
    BackHandler { if (!vm.publishing) vm.save(onBack) }
    val context = LocalContext.current

    val current = card ?: return
    val draft = current.draft
    val added = draft.state == InboxState.ADDED
    val form = vm.form

    Scaffold(
        topBar = { BackTopBar("Inbox draft", onBack = { if (!vm.publishing) vm.save(onBack) }) },
        bottomBar = {
            if (!added) {
                Row(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { vm.save() }, enabled = !vm.publishing, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }
                    if (draft.state == InboxState.READY) {
                        Button(
                            onClick = { vm.addToCatalogue { Toast.makeText(context, "Added to the catalogue", Toast.LENGTH_SHORT).show() } },
                            enabled = !vm.publishing && !vm.adding,
                            modifier = Modifier.weight(1.6f).heightIn(min = 50.dp),
                        ) { Text(if (vm.publishing) "Adding\u2026" else "Add to Catalogue", fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    } else {
                        Button(onClick = { vm.markReady() }, enabled = !vm.adding, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                            Text("Mark Ready", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatePill(draft.state)
                Text("  Changed ${ago(draft.updatedAt)}", color = Muted, fontSize = 13.sp)
            }
            if (added) {
                val sareeId = draft.sareeId
                if (sareeId != null) Button(onClick = { onOpenSaree(sareeId) }, modifier = Modifier.fillMaxWidth()) { Text("Open the saree") }
                else Note("The saree made from this draft was deleted.")
            }
            if (draft.missingCount > 0) Note("${draft.missingCount} shared file(s) could not be saved. Share them again.", "OK") { vm.dismissMissing() }
            if (vm.warnings.sameName) Note("Another saree or draft has this name.")
            if (vm.warnings.sameCode) Note("Another saree or draft of this wholesaler has this code.")
            vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }

            Text("Supplier messages", fontWeight = FontWeight.SemiBold)
            current.items.filter { it.type == InboxItemType.TEXT }.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.Top) {
                        Text(item.text, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
                        if (!added) IconButton(onClick = { vm.removeItem(item.id) }) { Icon(Icons.Filled.Close, contentDescription = "Remove message") }
                    }
                }
            }
            if (!added) OutlinedButton(onClick = { newMessage = "" }) { Text("Add message") }

            if (!added) {
                Text("Photos (${current.photos.size})", fontWeight = FontWeight.SemiBold)
                current.photos.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhotoImage(item.filePath, Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)), maxSide = 300)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Field("Color or label", form.labels[item.id].orEmpty(), { v -> vm.change { it.copy(labels = it.labels + (item.id to v)) } })
                            if (item.id in vm.warnings.samePhotoElsewhere) Text("This photo is also on another draft", color = Amber, fontSize = 12.sp)
                        }
                        IconButton(onClick = { vm.removeItem(item.id) }) { Icon(Icons.Filled.Close, contentDescription = "Remove photo") }
                    }
                }
                if (current.videos.isNotEmpty()) {
                    Text("Videos (${current.videos.size})", fontWeight = FontWeight.SemiBold)
                    current.videos.forEachIndexed { i, item -> DraftVideoRow(item, videoName(i, current.videos.size), onRemove = { vm.removeItem(item.id) }) }
                    if (current.photos.isEmpty()) Text("Add at least one photo before marking Ready.", color = Muted, fontSize = 13.sp)
                }
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }, enabled = !vm.adding) {
                    Text(if (vm.adding) "Adding\u2026" else "Add photos or videos")
                }

                Text("Wholesaler", fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(wholesalers) { w ->
                        FilterChip(selected = form.wholesalerId == w.id, onClick = { vm.change { it.copy(wholesalerId = w.id) } }, label = { Text(w.name) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field(
                        "Wholesale price", form.price, { v -> vm.change { it.copy(price = digitsOnly(v).take(7)) } },
                        modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number, prefix = "\u20B9",
                    )
                    Field(
                        "Your margin", form.margin, { v -> vm.change { it.copy(margin = digitsOnly(v).take(7), marginIsDefault = false) } },
                        modifier = Modifier.weight(1f), keyboardType = KeyboardType.Number, prefix = "\u20B9",
                        supportingText = wholesalers.firstOrNull { it.id == form.wholesalerId }?.let { "Usual: ${Pricing.rupees(it.defaultMargin)}" },
                    )
                }
                val price = form.price.toIntOrNull()
                val margin = form.margin.toIntOrNull()
                Text(
                    "Selling price: " + if (price != null && margin != null) Pricing.rupees(Pricing.sellingPrice(price, margin)) else "-",
                    fontWeight = FontWeight.Bold,
                    color = PlumDark,
                )
                Field("Saree name", form.name, { v -> vm.change { it.copy(name = v) } })
                Field("Product code (optional)", form.code, { v -> vm.change { it.copy(code = v) } })
                Text("Leave the supplier's own terms out of the details; customers see them.", color = Muted, fontSize = 13.sp)
                FormattedField(form.notes, { v -> vm.change { it.copy(notes = v) } })
            }
            TextButton(onClick = { confirmDelete = true }) { Text("Delete draft", color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(8.dp))
        }
    }

    newMessage?.let { text ->
        AlertDialog(
            onDismissRequest = { newMessage = null },
            title = { Text("Add message") },
            text = { OutlinedTextField(text, { newMessage = it }, minLines = 3, maxLines = 6, modifier = Modifier.stayAboveKeyboard(), label = { Text("Supplier's message") }) },
            confirmButton = { TextButton(onClick = { vm.addMessage(text); newMessage = null }, enabled = text.isNotBlank()) { Text("Add") } },
            dismissButton = { TextButton(onClick = { newMessage = null }) { Text("Cancel") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this draft?") },
            text = {
                Text(
                    when {
                        !added -> "Its messages, photos and videos are removed from the app."
                        draft.sareeId == null -> "The saved messages are removed."
                        else -> "The saree in your catalogue stays. The saved messages are removed."
                    },
                )
            },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.delete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
