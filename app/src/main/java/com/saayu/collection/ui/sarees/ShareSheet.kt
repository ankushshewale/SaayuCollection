package com.saayu.collection.ui.sarees

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.data.Saree
import com.saayu.collection.data.SareeVideo
import com.saayu.collection.data.VideoStore
import com.saayu.collection.domain.CustomerMessage
import com.saayu.collection.ui.ColorPhotoGrid
import com.saayu.collection.ui.ColorTile
import com.saayu.collection.ui.ColorViewer
import com.saayu.collection.ui.ColumnSwitch
import com.saayu.collection.ui.colorGridHeight
import com.saayu.collection.ui.colorTiles
import com.saayu.collection.ui.rememberStillSheetScroll
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The one Share button on the saree detail opens this sheet: tick the colors, tap Next, then choose where it goes.
 * All three send label cards: each photo with the saree name, code and color under it. A saree with videos
 * also has a Photos | Video switch, because videos are shared on their own, never together with photos.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareSheet(vm: SareeDetailViewModel, saree: Saree, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors by vm.colors.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val videos by vm.videos.collectAsStateWithLifecycle()
    val wholesalerNumber by vm.wholesalerNumber.collectAsStateWithLifecycle()
    val names = colors.map { it.colorName }.distinct()
    var unpicked by remember { mutableStateOf(setOf<String>()) }
    var videoTab by remember { mutableStateOf(false) }
    // A saree with only videos has nothing to show under Photos.
    val onVideo = videos.isNotEmpty() && (videoTab || photos.isEmpty())
    var busy by remember { mutableStateOf(false) }
    val settings = (context.applicationContext as com.saayu.collection.SaayuApp).container.settings
    var fields by remember { mutableStateOf(settings.cardFields("saree", com.saayu.collection.domain.CardFields.SAREE)) }
    val picked = names.filter { it !in unpicked }

    fun specs(): List<CardSpec> = cardSpecs(vm, saree, picked.toSet(), names.size)

    fun shareCards(style: CardStyle, text: String, number: String, toast: String) {
        if (busy) return
        if (!fields.any) {
            android.widget.Toast.makeText(context, "Tick at least one detail for the card", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        busy = true
        val list = specs()
        scope.launch {
            val cards = withContext(Dispatchers.IO) { buildLabelCards(context, list, style, fields) }
            busy = false
            shareCardsToWhatsApp(context, cards, text, number, toast)
            onDismiss()
        }
    }

    // Two steps: the colors first, then what to print and where to send it. A saree with no colors starts at the second.
    var chosen by remember { mutableStateOf(false) }
    val onColors = names.isNotEmpty() && !chosen
    var columns by remember { mutableStateOf(settings.colorColumns) }
    var viewing by remember { mutableStateOf<ColorTile?>(null) }
    val tiles = colorTiles(colors, photos.firstOrNull()?.filePath)
    // Photos and Video take the height of the longer grid, so the sheet does not jump when switching.
    val gridHeight = if (videos.isNotEmpty() && photos.isNotEmpty() && names.isNotEmpty()) {
        Modifier.height(colorGridHeight(maxOf(tiles.size, videos.size), columns))
    } else Modifier
    fun toggle(name: String) { unpicked = if (name in unpicked) unpicked - name else unpicked + name }
    val count = if (picked.size == names.size) "Colors: all ${names.size}" else "Colors: ${picked.size} of ${names.size}"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        BackHandler(enabled = chosen) { chosen = false }
        if (videos.isNotEmpty() && photos.isNotEmpty() && !chosen) {
            PhotosVideoSwitch(onVideo, Modifier.padding(horizontal = 20.dp).padding(bottom = 14.dp)) { videoTab = it }
        }
        if (onVideo) {
            VideoShare(vm, saree, videos, columns, gridHeight, onColumns = { columns = it; settings.colorColumns = it }, onDone = onDismiss)
        } else if (onColors) {
            Column(
                Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Choose colors", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(count, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    ColumnSwitch(columns) { columns = it; settings.colorColumns = it }
                    Text("All", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { unpicked = emptySet() }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
                    Text("None", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { unpicked = names.toSet() }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
                }
                ColorPhotoGrid(
                    tiles, columns, picked = { it !in unpicked }, ticks = true, onTap = { toggle(it.name) }, onExpand = { viewing = it },
                    modifier = Modifier.weight(1f, fill = false).then(gridHeight).nestedScroll(rememberStillSheetScroll()),
                )
                Button(onClick = { chosen = true }, enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text("Next", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            Column(
                Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Share", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                if (names.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().clickable { chosen = false }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(count, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text("Change", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                CardFieldsPicker(fields, showCustomer = false, onChange = { fields = it; settings.setCardFields("saree", it) })
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Preparing photos\u2026", color = Muted)
                    }
                }
                ShareOption(
                    Icons.Filled.Share, "Share to Status",
                    "Photo cards with name, code and color. Caption is copied to paste.",
                ) {
                    if (!busy && !fields.any) {
                        android.widget.Toast.makeText(context, "Tick at least one detail for the card", android.widget.Toast.LENGTH_SHORT).show()
                    } else if (!busy) {
                        busy = true
                        val list = specs()
                        val caption = CustomerMessage.statusCaption(saree.name, saree.code, emptyList(), saree.notes)
                        scope.launch {
                            val cards = withContext(Dispatchers.IO) { buildLabelCards(context, list, CardStyle.CUSTOMER, fields) }
                            busy = false
                            if (cards.isNotEmpty()) PostedPrompt.expect(setOf(saree.id))
                            shareToWhatsAppStatus(context, cards.map { it to caption })
                            onDismiss()
                        }
                    }
                }
                ShareOption(
                    Icons.Filled.Person, "Share to customer",
                    "Each photo with name, code and color. Details are copied for the last message.",
                ) {
                    val text = buildString {
                        append(saree.name)
                        if (saree.code.isNotBlank()) append("\nCode: ${saree.code}")
                        if (picked.isNotEmpty()) append("\nAvailable colors: ${picked.joinToString(", ")}")
                        val details = CustomerMessage.detailsOf(saree.notes)
                        if (details.isNotBlank()) append("\n\n$details")
                    }
                    shareCards(CardStyle.CUSTOMER, text, "", "Details copied. Paste them as the last message")
                }
                ShareOption(
                    Icons.AutoMirrored.Filled.Send, "Share to wholesaler",
                    "Each photo with name, code and color, to check availability.",
                ) {
                    shareCards(
                        CardStyle.WHOLESALER, "Is this saree available in these colors?", wholesalerNumber,
                        "Message copied. Paste it in the chat if it does not appear",
                    )
                }
            }
        }
    }
    viewing?.let { start ->
        ColorViewer(
            tiles, start, buttonText = { if (it.name in unpicked) "Select" else "\u2713 Selected" },
            picked = { it !in unpicked }, onPick = { toggle(it.name) }, onClose = { viewing = null },
        )
    }
}

/** Photos or Video, in the look of the 2 / 3 column switch. */
@Composable
private fun PhotosVideoSwitch(onVideo: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(modifier.fillMaxWidth().clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
        listOf(false to "Photos", true to "Video").forEach { (video, label) ->
            val on = video == onVideo
            Box(
                Modifier.weight(1f).height(40.dp).background(if (on) Plum else Color.Transparent)
                    .clickable(role = Role.Tab) { onChange(video) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (on) Color.White else Plum, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
    }
}

/** The Video side of the Share sheet: tick the videos, then pick My status or a chat inside WhatsApp. */
@Composable
private fun VideoShare(
    vm: SareeDetailViewModel,
    saree: Saree,
    videos: List<SareeVideo>,
    columns: Int,
    gridHeight: Modifier,
    onColumns: (Int) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    // A restore from a backup without videos leaves entries whose file is not on this phone.
    val files = remember(videos) {
        videos.mapIndexed { i, v ->
            val name = videoName(i, videos.size)
            ColorTile("$name \u00B7 ${VideoStore.formatDuration(v.durationMs)}", "", v.thumbPath.ifEmpty { null }, isVideo = true) to vm.videoFile(v)
        }.filter { it.second.exists() }
    }
    var unpicked by remember { mutableStateOf(setOf<String>()) }
    var playing by remember { mutableStateOf<java.io.File?>(null) }
    val picked = files.filter { it.first.name !in unpicked }
    Column(
        Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(if (videos.size == 1) "Share video" else "Choose videos", fontWeight = FontWeight.Bold, fontSize = 20.sp)
        if (files.isEmpty()) {
            Text("The video is not on this phone. It was left out of the backup.", color = Muted, fontSize = 13.sp, modifier = gridHeight)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (picked.size == files.size) "Videos: all ${files.size}" else "Videos: ${picked.size} of ${files.size}",
                    color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f),
                )
                ColumnSwitch(columns, onColumns)
                Text("All", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { unpicked = emptySet() }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
                Text("None", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable { unpicked = files.map { it.first.name }.toSet() }.padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
            }
            ColorPhotoGrid(
                files.map { it.first }, columns, picked = { it !in unpicked }, ticks = true,
                onTap = { t -> unpicked = if (t.name in unpicked) unpicked - t.name else unpicked + t.name },
                onExpand = { t -> playing = files.firstOrNull { it.first.name == t.name }?.second },
                modifier = Modifier.weight(1f, fill = false).then(gridHeight).nestedScroll(rememberStillSheetScroll()),
            )
        }
        Button(
            onClick = {
                val caption = CustomerMessage.statusCaption(saree.name, saree.code, emptyList(), saree.notes)
                PostedPrompt.expect(setOf(saree.id))
                shareToWhatsAppStatus(context, picked.map { it.second to caption })
                onDone()
            },
            enabled = picked.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
            Text("  Share to WhatsApp", fontWeight = FontWeight.SemiBold)
        }
    }
    playing?.let { f -> VideoViewer(f, onClose = { playing = null }) }
}

@Composable
private fun ShareOption(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Icon(icon, contentDescription = null, tint = Plum, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Text(subtitle, color = Muted, fontSize = 13.sp)
            }
        }
    }
}

/**
 * One card per photo of the ticked colors. A photo with two colors shows both. When a typed color
 * (one without a photo) is ticked, or every color is ticked, photos that have no color go in too.
 */
private fun cardSpecs(vm: SareeDetailViewModel, saree: Saree, picked: Set<String>, colorCount: Int): List<CardSpec> {
    val colors = vm.colors.value
    val byPhoto = colors.filter { it.photoPath.isNotBlank() }.groupBy { it.photoPath }
    val typedPicked = colors.any { it.photoPath.isBlank() && it.colorName in picked }
    val allPicked = picked.size == colorCount
    return vm.photos.value.mapNotNull { p ->
        val file = vm.photoFile(p.filePath)
        if (!file.exists()) return@mapNotNull null
        val own = byPhoto[p.filePath].orEmpty()
        val chosen = own.filter { it.colorName in picked }
        val shown = when {
            chosen.isNotEmpty() -> chosen
            own.isNotEmpty() && typedPicked -> own
            own.isEmpty() && (typedPicked || allPicked || colorCount == 0) -> own
            else -> return@mapNotNull null
        }
        CardSpec(
            photo = file,
            name = saree.name,
            code = saree.code,
            color = shown.map { it.colorName }.distinct().joinToString(" + "),
            colorHex = shown.firstOrNull()?.colorHex.orEmpty(),
        )
    }
}
