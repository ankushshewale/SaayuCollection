package com.saayu.collection.ui.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.domain.CardFields
import com.saayu.collection.domain.share.Audience
import com.saayu.collection.domain.share.ComposeText
import com.saayu.collection.domain.share.DeliveryTicks
import com.saayu.collection.domain.share.Finding
import com.saayu.collection.domain.share.PriceVariant
import com.saayu.collection.domain.share.ShareCheck
import com.saayu.collection.domain.share.Tick
import com.saayu.collection.domain.share.TickMemory
import com.saayu.collection.ui.sarees.CardFieldsPicker
import com.saayu.collection.ui.sarees.MarkupText
import com.saayu.collection.ui.sarees.NotesEditor
import com.saayu.collection.ui.sarees.copyMessage
import com.saayu.collection.ui.theme.Amber
import com.saayu.collection.ui.theme.AmberSoft
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Button
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import com.saayu.collection.ui.theme.PlumFill
import com.saayu.collection.ui.theme.Red
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything worked out for one frame of a composer: the words, the findings and what may be done. */
class ComposerResult(
    val ticks: List<Tick>,
    val on: Set<String>,
    val generated: String,
    val text: String,
    val findings: List<Finding>,
    val fields: CardFields,
    val why: String?,
) {
    val blocked: Boolean get() = findings.any { it.block }
}

@Composable
fun composerResult(state: ComposerState, spec: ComposerSpec): ComposerResult {
    val settings = (LocalContext.current.applicationContext as SaayuApp).container.settings
    state.ticksChanged
    val audience = state.audience
    val data = spec.data
    val fields = settings.imageTicks(spec.kind, audience)
    if (data == null) return ComposerResult(emptyList(), emptySet(), "", "", emptyList(), fields, "Loading\u2026")
    val ticks = ComposeText.ticks(spec.kind, audience, data.input, state.variant)
    val on = TickMemory.on(ticks, settings.messageTicks(spec.kind, audience))
    val generated = ComposeText.text(spec.kind, audience, data.input, on, state.variant)
    val text = state.draft.text(generated)
    val labels = spec.images?.takeIf { spec.videoFiles == null }?.labelStrings?.invoke(fields).orEmpty()
    val findings = ShareCheck.check(listOf(text) + labels, audience, data.sensitive)
    val images = spec.images
    val why = spec.blocker
        ?: if (spec.videoFiles == null && images != null && images.labels && images.requireLabel && !fields.any) "Tick at least one label for the image"
        else if (images == null && spec.videoFiles == null && text.isBlank()) "The message is empty" else null
    return ComposerResult(ticks, on, generated, text, findings, fields, why)
}

@Composable
fun SectionHeading(text: String, extra: String = "", trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Plum)
        Text(extra, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
        trailing()
    }
}

/** Two or three choices side by side, in the look of the Photos | Video switch. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, chosen: T, onChoose: (T) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val large = LocalDensity.current.fontScale > 1.3f
    val cell: @Composable (Pair<T, String>, Modifier) -> Unit = { (value, label), modifier ->
        val on = value == chosen
        Box(
            modifier.heightIn(min = 44.dp).background(if (on) PlumFill else Color.Transparent)
                .clickable(role = Role.Tab) { onChoose(value) }.semantics { selected = on }.padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) { Text(label, color = if (on) Color.White else Plum, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
    }
    val frame = Modifier.fillMaxWidth().clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    if (large && options.size > 2) Column(frame) { options.forEach { cell(it, Modifier.fillMaxWidth()) } }
    else Row(frame) { options.forEach { cell(it, Modifier.weight(1f)) } }
}

/** The sections of a composer, always in the same order. [extra] holds the choices of one entry point. */
@Composable
fun ComposerBody(state: ComposerState, spec: ComposerSpec, result: ComposerResult, extra: @Composable () -> Unit = {}) {
    val settings = (LocalContext.current.applicationContext as SaayuApp).container.settings
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (spec.audiences.size > 1) {
            Segments(spec.audiences.map { it to it.label }, state.audience) { state.audience = it; state.editing = false }
        }
        if (spec.variants) Segments(PriceVariant.entries.map { it to it.label }, state.variant) { state.variant = it; state.editing = false }
        extra()
        val images = spec.images
        if (images != null && spec.videoFiles == null) {
            ImageStrip(images, result.fields)
            if (images.labels) {
                SectionHeading("On the image")
                CardFieldsPicker(
                    result.fields, showCustomer = images.orderLabels,
                    onChange = { settings.setImageTicks(spec.kind, state.audience, it); state.ticksChanged++ },
                )
            }
        }
        MessageSection(state, result)
        if (result.ticks.isNotEmpty()) {
            SectionHeading("In the message")
            MessageTicks(result) { key, value ->
                val saved = settings.messageTicks(spec.kind, state.audience)
                settings.setMessageTicks(spec.kind, state.audience, saved + (key to value))
                state.ticksChanged++
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MessageTicks(result: ComposerResult, onChange: (String, Boolean) -> Unit) {
    val (delivery, main) = result.ticks.partition { it.key in DeliveryTicks.keys }
    var open by remember { mutableStateOf(false) }
    @Composable
    fun box(t: Tick) {
        val checked = t.key in result.on
        Row(
            Modifier.toggleable(checked, enabled = t.disabled == null, role = Role.Checkbox) { onChange(t.key, it) }.padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null, enabled = t.disabled == null, modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp))
            Column(Modifier.padding(start = 6.dp)) {
                Text(t.label, fontSize = 14.sp, color = if (t.disabled == null) MaterialTheme.colorScheme.onSurface else Muted)
                if (t.disabled != null) Text(t.disabled, fontSize = 11.sp, color = Muted)
            }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { main.forEach { box(it) } }
    if (delivery.isNotEmpty()) {
        Text(
            "Delivery details: ${delivery.count { it.key in result.on }} of ${delivery.size}  ${if (open) "\u25B4" else "\u25BE"}",
            color = Plum, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 10.dp),
        )
        if (open) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { delivery.forEach { box(it) } }
    }
}

@Composable
private fun MessageSection(state: ComposerState, result: ComposerResult) {
    val draft = state.draft
    SectionHeading("Message", "${result.text.length} characters") {
        TextButton(onClick = { state.editing = !state.editing }) { Text(if (state.editing) "Done" else "Edit") }
    }
    if (draft.stale(result.generated)) {
        Notice(AmberSoft) {
            Text("Your selections changed. Your typed message is kept.", color = Amber, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { state.draft = draft.keep(result.generated) }) { Text("Keep my edit") }
                TextButton(onClick = { state.draft = draft.useNew(); state.editing = false; state.revision++ }) { Text("Use new message") }
            }
            var see by remember { mutableStateOf(false) }
            TextButton(onClick = { see = !see }) { Text(if (see) "Hide new message" else "See new message") }
            if (see) MarkupText(result.generated)
        }
    }
    if (draft.undo != null) TextButton(onClick = { state.draft = draft.undoUseNew(result.generated); state.revision++ }) { Text("Undo: bring back my edit") }
    Findings(state, result)
    if (state.editing) {
        androidx.compose.runtime.key(state.revision, state.audience, state.variant) {
            NotesEditor(result.text, label = "", minLines = 4) { state.draft = state.draft.type(it, result.generated) }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().clickable { state.editing = true },
        ) {
            if (result.text.isBlank()) Text("The message is empty", color = Muted, modifier = Modifier.padding(12.dp))
            else MarkupText(result.text, Modifier.padding(12.dp))
        }
    }
    if (draft.edit != null && !draft.stale(result.generated)) {
        TextButton(onClick = { state.draft = draft.useNew(); state.revision++ }) { Text("Reset to the built message") }
    }
}

@Composable
private fun Notice(color: Color, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = color, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
}

@Composable
private fun Findings(state: ComposerState, result: ComposerResult) {
    if (result.findings.isEmpty()) return
    val blocked = result.blocked
    val ink = if (blocked) Red else Amber
    Notice(if (blocked) Blush else AmberSoft) {
        Text(
            if (blocked) "Blocked: copy and share are off." else "Please check before sharing.",
            color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        )
        result.findings.forEach { f ->
            Text(f.why, color = ink, fontSize = 13.sp)
            Text("\u201C${f.line}\u201D", fontSize = 13.sp)
            if (result.text.lines().any { it.trim() == f.line }) {
                Row {
                    if (f.block) TextButton(onClick = { state.draft = state.draft.removeLine(f.line, result.generated); state.revision++ }) { Text("Remove this line") }
                    TextButton(onClick = { state.editing = true }) { Text("Edit") }
                }
            } else Text("It is printed on the image: untick that label or edit the saree.", color = Muted, fontSize = 12.sp)
        }
        if (blocked) Text("If the line comes from the saree\u2019s details, terms or your template, fix it there too so it does not come back.", color = Muted, fontSize = 12.sp)
    }
}

/** A small copy of each file that will be shared, in order. */
@Composable
private fun ImageStrip(images: ComposerImages, fields: CardFields) {
    val pictures by produceState<List<Bitmap>?>(null, images.key, fields) {
        value = null
        value = withContext(Dispatchers.IO) {
            images.build(fields, "label_preview").mapNotNull { file ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 500) sample *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    }
    var big by remember { mutableStateOf<Bitmap?>(null) }
    val list = pictures
    SectionHeading(
        "Images", if (list == null) "Preparing\u2026" else if (list.size == 1) "1 image" else "${list.size} images, in this order",
    )
    if (list == null) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list) { i, b ->
                Box(Modifier.height(160.dp).clip(RoundedCornerShape(10.dp)).clickable { big = b }) {
                    Image(b.asImageBitmap(), "Image ${i + 1}, enlarge", Modifier.height(160.dp).width(160.dp * b.width / b.height), contentScale = ContentScale.Fit)
                    Text(
                        "${i + 1}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(4.dp).background(Color.Black.copy(alpha = .6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp),
                    )
                }
            }
        }
    }
    if (images.note.isNotEmpty()) Text(images.note, color = Muted, fontSize = 12.sp)
    big?.let { b ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { big = null }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { big = null }, contentAlignment = Alignment.Center) {
                Image(b.asImageBitmap(), "Image, tap to close", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        }
    }
}

/** Little height for the text size: what can scroll should not stay fixed around the content. */
@Composable
fun isShortScreen(): Boolean = LocalConfiguration.current.screenHeightDp / LocalDensity.current.fontScale < 600f

/** How sending works; on a short screen it ends the scrolling content instead of sitting above the buttons. */
@Composable
fun SendNote(state: ComposerState, spec: ComposerSpec) {
    val many = spec.videoFiles != null || (spec.images?.count ?: 0) > 1 || state.audience == Audience.STATUS
    Text(if (many) "The message is copied: paste it in WhatsApp. You press Send." else "You press Send in WhatsApp.", color = Muted, fontSize = 12.sp)
}

/** The buttons of a composer: copy, and the main share action. Both refuse while something is blocked. */
@Composable
fun ComposerFooter(state: ComposerState, spec: ComposerSpec, result: ComposerResult, onShared: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val video = spec.videoFiles != null
    val pictures = spec.images != null && !video
    val copyOk = !result.blocked && result.text.isNotBlank() && (spec.primary != null || result.why == null)
    val goOk = !busy && !result.blocked && result.why == null
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val problem = if (result.blocked) "Blocked: remove the supplier or price information shown above." else result.why
        if (problem != null) Text(problem, color = if (result.blocked) Red else Muted, fontSize = 12.sp)
        else if (!isShortScreen()) SendNote(state, spec)
        val copy: @Composable (Modifier) -> Unit = { m ->
            val click = { copyMessage(context, result.text); state.draft = state.draft.markSent(result.text) }
            if (spec.primary == null) Button(onClick = click, enabled = copyOk, modifier = m.heightIn(min = 48.dp)) { Text("Copy message", fontWeight = FontWeight.SemiBold) }
            else OutlinedButton(onClick = click, enabled = copyOk, modifier = m.heightIn(min = 48.dp)) { Text("Copy message", fontWeight = FontWeight.SemiBold) }
        }
        val go: @Composable (Modifier) -> Unit = { m ->
            Button(
                enabled = goOk, modifier = m.heightIn(min = 48.dp),
                onClick = {
                    val text = result.text
                    val images = spec.images
                    if (!pictures && !video && text.isBlank()) {
                        Toast.makeText(context, "The message is empty", Toast.LENGTH_SHORT).show()
                    } else {
                        busy = true
                        scope.launch {
                            val files = spec.videoFiles ?: images?.let { withContext(Dispatchers.IO) { it.build(result.fields, "label_cards") } }.orEmpty()
                            busy = false
                            state.draft = state.draft.markSent(text)
                            spec.onPrimary(text, files)
                            onShared()
                        }
                    }
                },
            ) { Text(if (busy) "Preparing\u2026" else spec.primary.orEmpty(), fontWeight = FontWeight.SemiBold) }
        }
        val wide = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale >= 300f
        when {
            spec.primary == null -> copy(Modifier.fillMaxWidth())
            wide -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { copy(Modifier.weight(1f)); go(Modifier.weight(1f)) }
            else -> { go(Modifier.fillMaxWidth()); copy(Modifier.fillMaxWidth()) }
        }
    }
}
