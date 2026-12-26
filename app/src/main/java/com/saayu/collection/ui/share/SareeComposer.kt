package com.saayu.collection.ui.share

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.saayu.collection.ui.rememberStillSheetScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saayu.collection.SaayuApp
import com.saayu.collection.data.ComposeData
import com.saayu.collection.data.Saree
import com.saayu.collection.data.VideoStore
import com.saayu.collection.domain.SharePhotos
import com.saayu.collection.domain.share.Audience
import com.saayu.collection.domain.share.ComposeKind
import com.saayu.collection.domain.share.PriceVariant
import com.saayu.collection.ui.ColorPhotoGrid
import com.saayu.collection.ui.ColorTile
import com.saayu.collection.ui.ColorViewer
import com.saayu.collection.ui.ColumnSwitch
import com.saayu.collection.ui.PhotoImage
import com.saayu.collection.ui.colorTiles
import com.saayu.collection.ui.orders.openWhatsApp
import com.saayu.collection.ui.sarees.CardSpec
import com.saayu.collection.ui.sarees.CardStyle
import com.saayu.collection.ui.sarees.PostedPrompt
import com.saayu.collection.ui.sarees.SareeDetailViewModel
import com.saayu.collection.ui.sarees.VideoViewer
import com.saayu.collection.ui.sarees.buildLabelCards
import com.saayu.collection.ui.sarees.shareCardsToWhatsApp
import com.saayu.collection.ui.sarees.shareToWhatsAppStatus
import com.saayu.collection.ui.sarees.videoName
import com.saayu.collection.ui.sarees.withLogo
import com.saayu.collection.ui.theme.Muted
import com.saayu.collection.ui.theme.Plum
import java.io.File

@Composable
private fun rememberSareeData(ids: List<Long>, colors: Set<String>? = null, photoColor: String = ""): ComposeData? {
    val container = (LocalContext.current.applicationContext as SaayuApp).container
    val data by produceState<ComposeData?>(null, ids, colors, photoColor) { value = container.composeService.sarees(ids, colors, photoColor) }
    return data
}

/** "All" and "None" beside a count of what is picked. */
@Composable
private fun PickHeading(count: String, columns: Int, onColumns: (Int) -> Unit, onAll: () -> Unit, onNone: () -> Unit) {
    // With large text the count gets its own line: beside the buttons it broke in the middle of a word.
    val large = LocalDensity.current.fontScale > 1.3f
    Column {
        if (large) Text(count, color = Muted, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (large) Spacer(Modifier.weight(1f)) else Text(count, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            ColumnSwitch(columns, onColumns)
            Text("All", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onAll).padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
            Text("None", color = Plum, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onNone).padding(start = 16.dp, top = 8.dp, bottom = 8.dp))
        }
    }
}

/**
 * The one Share button of a saree: Status, a customer or the wholesaler, with the colors, the labels on the
 * cards and the message on one sheet. Videos are shared on their own, never together with photos.
 */
@Composable
fun SareeShareComposer(vm: SareeDetailViewModel, saree: Saree, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val settings = (context.applicationContext as SaayuApp).container.settings
    val colors by vm.colors.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()
    val videos by vm.videos.collectAsStateWithLifecycle()
    val names = colors.map { it.colorName }.distinct()
    var unpicked by remember { mutableStateOf(setOf<String>()) }
    var videoTab by remember { mutableStateOf(false) }
    var unpickedVideos by remember { mutableStateOf(setOf<String>()) }
    var columns by remember { mutableStateOf(settings.colorColumns) }
    var viewing by remember { mutableStateOf<ColorTile?>(null) }
    var playing by remember { mutableStateOf<File?>(null) }
    val picked = names.filter { it !in unpicked }.toSet()
    val state = rememberComposerState(Audience.STATUS)
    // A restore from a backup without videos leaves entries whose file is not on this phone.
    val videoList = remember(videos) {
        videos.mapIndexed { i, v ->
            ColorTile("${videoName(i, videos.size)} \u00B7 ${VideoStore.formatDuration(v.durationMs)}", "", v.thumbPath.ifEmpty { null }, isVideo = true) to vm.videoFile(v)
        }.filter { it.second.exists() }
    }
    // Videos go to Status; a saree with only videos has nothing under Photos.
    val onVideo = state.audience == Audience.STATUS && videos.isNotEmpty() && (videoTab || photos.isEmpty())
    val pickedVideos = videoList.filter { it.first.name !in unpickedVideos }.map { it.second }
    // A video shows the saree whatever photo colors are ticked, so its caption names them all.
    val data = rememberSareeData(listOf(saree.id), if (onVideo) names.toSet() else picked)
    val audience = state.audience
    val tiles = colorTiles(colors, photos.firstOrNull()?.filePath)

    fun specs(): List<CardSpec> = cardSpecs(vm, saree, picked)

    // Nothing to choose with one photo and at most one color and no video, or one video alone.
    val needsPick = tiles.size > 1 || (tiles.size == 1 && photos.size > 1) || videoList.size > 1 || (videoList.isNotEmpty() && photos.isNotEmpty())
    val videoTabOn = videoTab || photos.isEmpty()

    val spec = ComposerSpec(
        kind = ComposeKind.PRODUCT,
        title = "Share \u00B7 ${saree.name}",
        to = when (audience) {
            Audience.STATUS -> "My status"
            Audience.CUSTOMER -> "You choose the chat in WhatsApp"
            Audience.WHOLESALER -> data?.takeIf { it.wholesalerNumber.isNotBlank() }?.let { "To ${it.wholesalerName} \u00B7 ${it.wholesalerNumber}" } ?: "You choose the chat in WhatsApp"
        },
        data = data,
        // Videos go to Status only, so with a video chosen there is no recipient to change.
        audiences = if (videoTab && videos.isNotEmpty() && photos.isNotEmpty()) listOf(Audience.STATUS) else ComposeKind.PRODUCT.audiences,
        images = if (photos.isEmpty()) null else ComposerImages(
            key = listOf(photos, picked, audience, saree),
            build = { fields, logo, folder ->
                buildLabelCards(context, specs(), if (audience == Audience.WHOLESALER) CardStyle.WHOLESALER else CardStyle.CUSTOMER, fields, folder, logo)
            },
            logo = LogoTargets(specs().mapNotNull { s -> s.photo?.let { LogoItem(it.path, it) } }),
            labels = true,
            labelStrings = { f -> specs().flatMap { s -> listOfNotNull(s.name.takeIf { f.name }, s.code.takeIf { f.code }, s.color.takeIf { f.color }) }.distinct() },
            count = specs().size,
        ),
        primary = if (onVideo) "Share to WhatsApp" else if (audience == Audience.STATUS) "Share to Status" else "Open WhatsApp",
        onPrimary = { text, files ->
            when {
                audience == Audience.STATUS -> {
                    if (files.isNotEmpty()) PostedPrompt.expect(setOf(saree.id))
                    shareToWhatsAppStatus(context, files.map { it to text })
                }
                audience == Audience.CUSTOMER -> shareCardsToWhatsApp(context, files, text, "", "Details copied. Paste them as the last message")
                else -> shareCardsToWhatsApp(context, files, text, data?.wholesalerNumber.orEmpty(), "Message copied. Paste it in the chat if it does not appear")
            }
        },
        blocker = when {
            onVideo -> if (pickedVideos.isEmpty()) "Pick at least one video" else null
            photos.isEmpty() -> "Add photos to this saree first"
            names.isNotEmpty() && picked.isEmpty() -> "Pick at least one color"
            else -> null
        },
        videoFiles = if (onVideo) pickedVideos else null,
    )

    val photoGrid = rememberLazyGridState()
    val videoGrid = rememberLazyGridState()
    val pickingVideo = videos.isNotEmpty() && videoTabOn
    val pick = if (!needsPick) null else ComposerPick(
        title = if (pickingVideo) "Choose videos" else "Choose photos",
        chosen = if (pickingVideo) plural(pickedVideos.size, "video") else plural(cardSpecs(vm, saree, picked).size, "photo"),
        blocker = when {
            pickingVideo -> if (pickedVideos.isEmpty()) "Pick at least one video" else null
            photos.isEmpty() -> "Add photos to this saree first"
            names.isNotEmpty() && picked.isEmpty() -> "Pick at least one color"
            else -> null
        },
    ) {
        val tight = isShortScreen()
        val switch: @Composable () -> Unit = {
            if (videos.isNotEmpty() && photos.isNotEmpty()) {
                Segments(listOf(false to "Photos", true to "Video"), videoTab) {
                    videoTab = it
                    if (it) state.audience = Audience.STATUS
                }
            }
        }
        /** The switch and the count: fixed above the grid, or on a short screen scrolling away with it. */
        fun top(heading: @Composable () -> Unit): @Composable () -> Unit = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { switch(); heading() } }
        val grid = Modifier.weight(1f).nestedScroll(rememberStillSheetScroll())
        when {
            pickingVideo && videoList.isEmpty() -> {
                switch()
                Text("The video is not on this phone. It was left out of the backup.", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
            pickingVideo -> {
                val above = top {
                    PickHeading(
                        "Videos: ${pickedVideos.size} of ${videoList.size}", columns, { columns = it; settings.colorColumns = it },
                        onAll = { unpickedVideos = emptySet() }, onNone = { unpickedVideos = videoList.map { it.first.name }.toSet() },
                    )
                }
                if (!tight) above()
                ColorPhotoGrid(
                    videoList.map { it.first }, columns, picked = { it !in unpickedVideos }, ticks = true,
                    onTap = { t -> unpickedVideos = if (t.name in unpickedVideos) unpickedVideos - t.name else unpickedVideos + t.name },
                    onExpand = { t -> playing = videoList.firstOrNull { it.first.name == t.name }?.second },
                    modifier = grid, state = videoGrid, header = above.takeIf { tight },
                )
            }
            tiles.isEmpty() -> {
                switch()
                Text("All ${plural(photos.size, "photo")} of this saree are shared.", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            }
            else -> {
                val above = top {
                    PickHeading(
                        if (picked.size == names.size) "Colors: all ${names.size}" else "Colors: ${picked.size} of ${names.size}", columns,
                        { columns = it; settings.colorColumns = it }, onAll = { unpicked = emptySet() }, onNone = { unpicked = names.toSet() },
                    )
                }
                if (!tight) above()
                ColorPhotoGrid(
                    tiles, columns, picked = { it !in unpicked }, ticks = true,
                    onTap = { unpicked = if (it.name in unpicked) unpicked - it.name else unpicked + it.name },
                    onExpand = { viewing = it }, modifier = grid, state = photoGrid, header = above.takeIf { tight },
                )
            }
        }
    }

    ComposerDialog(state, spec, onDismiss, pick = pick) {
        if (pick != null) {
            if (onVideo) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(videoList.filter { it.first.name !in unpickedVideos }) { (tile, _) ->
                        Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (tile.photo != null) PhotoImage(tile.photo, Modifier.size(96.dp, 128.dp).clip(RoundedCornerShape(10.dp)), maxSide = 300)
                            Text(tile.name, fontSize = 12.sp, color = Muted)
                        }
                    }
                }
            }
            TextButton(onClick = { state.step = 0 }) { Text(if (onVideo) "Change videos" else "Change photos") }
        }
    }
    viewing?.let { start ->
        ColorViewer(
            tiles, start, buttonText = { if (it.name in unpicked) "Select" else "\u2713 Selected" }, picked = { it !in unpicked },
            onPick = { unpicked = if (it.name in unpicked) unpicked - it.name else unpicked + it.name }, onClose = { viewing = null },
        )
    }
    playing?.let { f -> VideoViewer(f, onClose = { playing = null }) }
}

/** One photo from the full-screen view, to a customer or the wholesaler. It goes as it is until a label is ticked. */
@Composable
fun PhotoShareComposer(saree: Saree, file: File, color: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = rememberComposerState(Audience.CUSTOMER)
    val data = rememberSareeData(listOf(saree.id), null, color)
    val audience = state.audience
    val wholesaler = audience == Audience.WHOLESALER
    val number = if (wholesaler) data?.wholesalerNumber.orEmpty() else ""
    val style = if (wholesaler) CardStyle.WHOLESALER else CardStyle.CUSTOMER
    val spec = ComposerSpec(
        kind = ComposeKind.PHOTO,
        title = if (color.isBlank()) "Share this photo" else "Share $color photo",
        to = if (number.isBlank()) "You choose the chat in WhatsApp" else "To ${data?.wholesalerName} \u00B7 $number",
        data = data,
        images = ComposerImages(
            key = listOf(file, audience),
            build = { fields, logo, folder ->
                if (!fields.any) withLogo(context, listOf(file), logo, folder)
                else buildLabelCards(context, listOf(CardSpec(file, saree.name, saree.code, color, "")), style, fields, folder, logo)
            },
            logo = LogoTargets(listOf(LogoItem(file.path, file))),
            labels = true,
            labelStrings = { f -> listOfNotNull(saree.name.takeIf { f.name }, saree.code.takeIf { f.code }, color.takeIf { f.color }) },
            requireLabel = false,
            count = 1,
        ),
        onPrimary = { text, files -> openWhatsApp(context, number, text, files.firstOrNull() ?: file) },
    )
    ComposerDialog(state, spec, onDismiss)
}

/** Several sarees from the Catalogue to Status: their photos as they are, one caption each. */
@Composable
fun StatusShareComposer(sarees: List<Pair<Saree, List<File>>>, onDismiss: () -> Unit, onShared: () -> Unit) {
    val context = LocalContext.current
    var unpicked by remember { mutableStateOf(setOf<Long>()) }
    val chosen = sarees.filter { it.first.id !in unpicked }
    val state = rememberComposerState(Audience.STATUS)
    val data = rememberSareeData(chosen.map { it.first.id })
    val files = chosen.flatMap { it.second }
    val spec = ComposerSpec(
        kind = ComposeKind.STATUS_MANY,
        title = if (sarees.size == 1) "Share 1 saree to Status" else "Share ${sarees.size} sarees to Status",
        to = "My status",
        data = data,
        images = ComposerImages(
            key = files, build = { _, logo, folder -> withLogo(context, files, logo, folder) }, requireLabel = false,
            note = "Your photos, without labels.", count = files.size, logo = LogoTargets(files.map { LogoItem(it.path, it) }),
        ),
        primary = "Share to Status",
        onPrimary = { text, list ->
            PostedPrompt.expect(chosen.map { it.first.id }.toSet())
            shareToWhatsAppStatus(context, list.map { it to text })
            onShared()
        },
        blocker = if (chosen.isEmpty()) "Pick at least one saree" else null,
    )
    val scroll = rememberScrollState()
    val pick = if (sarees.size == 1) null else ComposerPick(
        title = "Choose sarees",
        chosen = "${plural(chosen.size, "saree")}, ${plural(files.size, "photo")}",
        blocker = if (chosen.isEmpty()) "Pick at least one saree" else null,
    ) {
        Column(Modifier.weight(1f).nestedScroll(rememberStillSheetScroll()).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sarees.forEach { (s, photos) ->
                val on = s.id !in unpicked
                fun flip() { unpicked = if (on) unpicked + s.id else unpicked - s.id }
                Row(Modifier.fillMaxWidth().clickable { flip() }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = on, onCheckedChange = { flip() })
                    PhotoImage(
                        photos.first().relativeTo(context.filesDir).path,
                        Modifier.size(width = 40.dp, height = 52.dp).clip(RoundedCornerShape(8.dp)), maxSide = 200,
                    )
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(s.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(s.code, color = Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    ComposerDialog(state, spec, onDismiss, pick = pick) {
        if (pick != null) TextButton(onClick = { state.step = 0 }) { Text("Change sarees") }
    }
}

private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

/** "Message for customer": the price reply, with or without the terms. */
@Composable
fun PriceReplyComposer(sareeId: Long, variant: PriceVariant, onDismiss: () -> Unit) {
    val state = rememberComposerState(Audience.CUSTOMER, variant)
    val data = rememberSareeData(listOf(sareeId))
    val spec = ComposerSpec(
        kind = ComposeKind.PRICE_REPLY,
        title = "Message for customer",
        to = "You paste it in the chat",
        data = data,
        primary = null,
        variants = true,
        blocker = if (state.variant != PriceVariant.MESSAGE && data != null && data.input.terms.isBlank()) "No terms saved yet. Add them in Edit template." else null,
    )
    ComposerDialog(state, spec, onDismiss)
}

/** One card per photo of the ticked colors (see [SharePhotos]). */
private fun cardSpecs(vm: SareeDetailViewModel, saree: Saree, picked: Set<String>): List<CardSpec> {
    val paths = vm.photos.value.map { it.filePath }.filter { vm.photoFile(it).exists() }
    return SharePhotos.choose(paths, vm.colors.value, picked).map { (path, shown) ->
        CardSpec(
            photo = vm.photoFile(path),
            name = saree.name,
            code = saree.code,
            color = shown.map { it.colorName }.distinct().joinToString(" + "),
            colorHex = shown.firstOrNull()?.colorHex.orEmpty(),
        )
    }
}
