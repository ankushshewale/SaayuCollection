package com.saayu.collection.ui.share

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.conflate
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.saayu.collection.data.LogoStamp
import com.saayu.collection.domain.LogoBackground
import com.saayu.collection.domain.LogoChoice
import com.saayu.collection.domain.LogoForm
import com.saayu.collection.domain.LogoLayout
import com.saayu.collection.domain.LogoPlace
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumFill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** How the logo lies on the pictures of one share. */
enum class LogoKind {
    /** On the photo, placed freely. */
    PHOTO,

    /** On the small tiles of a group card: always the peacock, whose shape still reads that small. */
    TILE,

    /** A parcel label: in a strip under the photo unless asked onto it. */
    PARCEL,

    /** An invoice: in a band above the header, never over an amount. */
    HEADER;

    /** Where the logo sits is remembered apart for labels and invoices, so one does not move another. */
    val memory get() = when (this) { PHOTO, TILE -> "photo"; PARCEL -> "parcel"; HEADER -> "invoice" }
}

/** One picture that goes out. [render] draws the finished picture, for kinds where the logo is not simply laid on [file]. */
class LogoItem(val key: String, val file: File?, val render: ((LogoChoice) -> Bitmap?)? = null)

class LogoTargets(val items: List<LogoItem>, val kind: LogoKind = LogoKind.PHOTO) {
    val noun get() = when (kind) { LogoKind.HEADER -> "invoice"; else -> "photo" }
}

private fun count(choice: LogoChoice, targets: LogoTargets) = targets.items.count { choice.has(it.key) }

private fun summary(choice: LogoChoice, targets: LogoTargets): String = when {
    !choice.on -> "Off. Added only to the copies you share."
    targets.items.size == 1 -> if (count(choice, targets) == 1) "On." else "Off for this ${targets.noun}."
    else -> "Logo on ${count(choice, targets)} of ${targets.items.size} ${targets.noun}s"
}

/** The logo line of a composer: off by default, with the editor behind it. */
@Composable
fun LogoRow(choice: LogoChoice, targets: LogoTargets, start: () -> LogoChoice, onChange: (LogoChoice) -> Unit) {
    var editing by remember { mutableStateOf<LogoChoice?>(null) }
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Logo", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Plum)
                Text(summary(choice, targets), color = Muted, fontSize = 12.sp)
            }
            TextButton(onClick = { editing = if (choice.on) choice else start() }, enabled = targets.items.isNotEmpty()) {
                Text(if (choice.on) "Change" else "Add logo")
            }
        }
    }
    editing?.let { first ->
        LogoEditor(first, targets, onDone = { editing = null; onChange(it) })
    }
}

private fun decode(file: File, most: Int): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        var sample = 1
        while (maxOf(info.size.width, info.size.height) / (sample * 2) >= most) sample *= 2
        decoder.setTargetSampleSize(sample)
    }
}.getOrNull()

/**
 * The preview with the size right under it stays put; everything else scrolls below. Back and Done keep the
 * changes, "Remove logo" turns it off.
 */
@Composable
private fun LogoEditor(first: LogoChoice, targets: LogoTargets, onDone: (LogoChoice) -> Unit) {
    val context = LocalContext.current
    val stamp = remember { LogoStamp(context.applicationContext) }
    var choice by remember { mutableStateOf(first) }
    var shown by remember { mutableIntStateOf(0) }
    val item = targets.items[shown.coerceIn(0, targets.items.lastIndex)]
    val free = targets.kind == LogoKind.PHOTO || targets.kind == LogoKind.TILE
    val form = if (targets.kind == LogoKind.TILE) LogoForm.PEACOCK else choice.shownForm
    val place = choice.placeFor(item.key)
    val own = item.key in choice.own

    fun move(change: (LogoPlace) -> LogoPlace) {
        choice = if (item.key in choice.own) choice.copy(own = choice.own + (item.key to change(choice.placeFor(item.key)).tidy()))
        else choice.copy(place = change(choice.place).tidy())
    }

    Dialog(onDismissRequest = { onDone(choice) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        com.saayu.collection.ui.sarees.FullScreenWindow()
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.safeDrawingPadding()) {
                // With little height for the text size, the picture gets less so the size stays on screen with it.
                val previewHeight = maxHeight * if (maxHeight / LocalDensity.current.fontScale < 500.dp) 0.34f else 0.46f
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onDone(choice) }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                        Text("Logo", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onDone(choice) }) { Text("Done") }
                    }
                    Preview(stamp, item, choice, form, free, if (targets.kind == LogoKind.TILE) LogoLayout.TILE_NUMBER else 0f, Modifier.fillMaxWidth().height(previewHeight)) { x, y -> move { it.copy(x = x, y = y) } }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Size", fontSize = 13.sp, color = Muted)
                        Slider(
                            place.size, { s -> move { it.copy(size = s) } }, valueRange = LogoPlace.MIN_SIZE..LogoPlace.MAX_SIZE,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = "Logo size" },
                        )
                        Text("${(place.size * 100).roundToInt()}%", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (form == LogoForm.FULL && place.size < LogoPlace.SMALL) Text("The words are hard to read this small. The peacock reads better.", color = Muted, fontSize = 12.sp)
                        if (targets.items.size > 1) {
                            Text(summary(choice.copy(on = true), targets), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Segments(listOf(true to "All photos", false to "Selected photos"), choice.selected == null) { all ->
                                choice = if (all) choice.everyPhoto() else choice.onlySelected(targets.items.map { it.key })
                            }
                            Thumbnails(targets, choice, shown, onShow = { shown = it }) { key ->
                                val now = choice.selected.orEmpty()
                                choice = choice.copy(selected = if (key in now) now - key else now + key)
                            }
                            if (free) {
                                Check("Place and size differently on this photo", own) {
                                    choice = choice.copy(own = if (own) choice.own - item.key else choice.own + (item.key to place))
                                }
                            }
                        }
                        when (targets.kind) {
                            LogoKind.TILE -> Text("Group cards use the peacock: words would be too small on each tile.", color = Muted, fontSize = 12.sp)
                            else -> {
                                Heading("Logo")
                                Segments(LogoForm.entries.map { it to it.label }, choice.shownForm) {
                                    if (choice.background != LogoBackground.BURGUNDY) choice = choice.copy(form = it)
                                }
                            }
                        }
                        Heading("Background")
                        Segments(LogoBackground.entries.map { it to it.label }, choice.background) { choice = choice.copy(background = it) }
                        if (choice.background == LogoBackground.BURGUNDY && targets.kind != LogoKind.TILE) {
                            Text("Deep Burgundy uses the gold peacock. There is no approved full logo for this background.", color = Muted, fontSize = 12.sp)
                        }
                        when (targets.kind) {
                            LogoKind.PHOTO, LogoKind.TILE -> {
                                Heading("Position (or drag the logo)")
                                Positions(place) { x, y -> move { it.copy(x = x, y = y) } }
                            }
                            LogoKind.PARCEL -> {
                                Heading("Position")
                                Segments(listOf(true to "Strip below", false to "On the photo"), choice.below) { choice = choice.copy(below = it) }
                                if (!choice.below) Text("The logo may cover part of the label.", color = Muted, fontSize = 12.sp)
                                Sides(place.x) { x -> move { it.copy(x = x, y = 1f) } }
                            }
                            LogoKind.HEADER -> {
                                Heading("Position in the header")
                                Sides(place.x) { x -> move { it.copy(x = x) } }
                            }
                        }
                        OutlinedButton(onClick = { onDone(choice.copy(on = false)) }, modifier = Modifier.fillMaxWidth()) { Text("Remove logo") }
                        Button(onClick = { onDone(choice) }, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Text("Done", fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Plum)

@Composable
private fun Check(label: String, on: Boolean, flip: () -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on) { flip() }, verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, null, Modifier.padding(vertical = 10.dp, horizontal = 4.dp))
        Text(label, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun Sides(x: Float, onChoose: (Float) -> Unit) =
    Segments(listOf(0f to "Left", 0.5f to "Centre", 1f to "Right"), x, onChoose)

/** The nine places. */
@Composable
private fun Positions(place: LogoPlace, onChoose: (Float, Float) -> Unit) {
    val across = listOf("left", "centre", "right")
    val down = listOf("Top", "Middle", "Bottom")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (row in 0..2) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (column in 0..2) {
                    val x = column / 2f
                    val y = row / 2f
                    val on = place.x == x && place.y == y
                    Box(
                        Modifier.size(56.dp, 44.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                            .background(if (on) PlumFill else Color.Transparent).clickable { onChoose(x, y) }
                            .semantics { contentDescription = "${down[row]} ${across[column]}" },
                        contentAlignment = Alignment.Center,
                    ) { Box(Modifier.size(10.dp).clip(CircleShape).background(if (on) Color.White else Plum)) }
                }
            }
        }
    }
}

/** The picture with the logo where it will be: the same drawing and the same sums as the shared copy. */
@Composable
private fun Preview(
    stamp: LogoStamp, item: LogoItem, choice: LogoChoice, form: LogoForm, free: Boolean, keepClear: Float, modifier: Modifier,
    onDrag: (Float, Float) -> Unit,
) {
    val render = item.render
    // One drawing at a time, always of the latest choice: a slider asks far faster than pictures are drawn.
    val wanted by rememberUpdatedState(choice)
    val picture by produceState<Bitmap?>(null, item.key) {
        if (render == null) value = withContext(Dispatchers.IO) { item.file?.let { decode(it, 1280) } }
        else snapshotFlow { wanted }.conflate().collect { c -> withContext(Dispatchers.IO) { render(c) }?.let { value = it } }
    }
    val logo = remember(form, choice.background) { stamp.preview(form, choice.background, 640) }
    val now by rememberUpdatedState(choice)
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val p = picture ?: return@BoxWithConstraints
        val density = LocalDensity.current
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val scale = minOf(boxW / p.width, boxH / p.height)
        val w = p.width * scale
        val h = p.height * scale
        Box(Modifier.size(with(density) { w.toDp() }, with(density) { h.toDp() })) {
            Image(p.asImageBitmap(), "Preview", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (free && choice.has(item.key)) {
                val heightPerWidth = stamp.heightPerWidth(form, choice.background)
                val r = LogoLayout.rect(w, h, heightPerWidth, choice.placeFor(item.key), keepClear)
                val latest by rememberUpdatedState(r)
                Image(
                    logo.asImageBitmap(), "Logo, drag to move",
                    Modifier.offset { IntOffset(r.left.roundToInt(), r.top.roundToInt()) }
                        .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
                        .pointerInput(item.key, w, h) {
                            var left = 0f
                            var top = 0f
                            detectDragGestures(onDragStart = { left = latest.left; top = latest.top }) { change, by ->
                                change.consume()
                                left += by.x
                                top += by.y
                                val margin = LogoLayout.MARGIN * w
                                val roomX = (w - 2 * margin - latest.width).coerceAtLeast(1f)
                                val roomY = (h - 2 * margin - latest.height).coerceAtLeast(1f)
                                if (now.on) onDrag(((left - margin) / roomX).coerceIn(0f, 1f), ((top - margin) / roomY).coerceIn(0f, 1f))
                            }
                        },
                    contentScale = ContentScale.FillBounds,
                )
            }
        }
    }
}

@Composable
private fun Thumbnails(targets: LogoTargets, choice: LogoChoice, shown: Int, onShow: (Int) -> Unit, onTick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(targets.items) { i, item ->
            val small by produceState<Bitmap?>(null, item.key) {
                value = withContext(Dispatchers.IO) { item.file?.let { decode(it, 200) } }
            }
            val on = choice.copy(on = true).has(item.key)
            Box(
                Modifier.width(64.dp).height(84.dp).clip(RoundedCornerShape(8.dp))
                    .border(if (i == shown) 3.dp else 1.dp, if (i == shown) Plum else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                    .clickable { onShow(i) }.semantics { contentDescription = "Show photo ${i + 1}" },
            ) {
                small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                if (choice.selected != null) {
                    Box(
                        Modifier.align(Alignment.TopEnd).size(32.dp).clickable { onTick(item.key) }
                            .semantics { contentDescription = if (on) "Logo on photo ${i + 1}, remove" else "Add logo to photo ${i + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape).background(if (on) PlumFill else Color(0x66000000)).border(2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
                if (item.key in choice.own) Box(Modifier.align(Alignment.BottomStart).padding(4.dp).size(10.dp).clip(CircleShape).background(Color(0xFFFFC400)))
                if (on) Text("Logo", color = Color.White, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomEnd).background(Color(0x99000000)).padding(horizontal = 4.dp))
            }
        }
    }
}
