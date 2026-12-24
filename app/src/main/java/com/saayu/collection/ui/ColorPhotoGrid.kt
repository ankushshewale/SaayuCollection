package com.saayu.collection.ui

import com.saayu.collection.ui.theme.PlumFill
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PlayArrow
import com.saayu.collection.ui.theme.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.saayu.collection.data.SareeColor
import com.saayu.collection.ui.sarees.Swatch
import com.saayu.collection.ui.sarees.ZoomableImage
import com.saayu.collection.ui.theme.Blush
import com.saayu.collection.ui.theme.Plum
import kotlinx.coroutines.launch

/** One color of a saree as a picture to pick. [photo] is null for a color that has no photo of its own. A video tile shows its first frame. */
data class ColorTile(val name: String, val hex: String, val photo: String?, val photoCount: Int = 0, val isVideo: Boolean = false)

/**
 * One tile per color name, showing that color's first photo. A saree with a single color and no
 * photo tied to it shows the [cover]; with several colors the cover would mislead, so they stay plain.
 */
fun colorTiles(colors: List<SareeColor>, cover: String?): List<ColorTile> {
    val byName = colors.groupBy { it.colorName }
    return byName.map { (name, rows) ->
        val own = rows.map { it.photoPath }.filter { it.isNotBlank() }.distinct()
        ColorTile(name, rows.first().colorHex, own.firstOrNull() ?: cover.takeIf { byName.size == 1 }, own.size)
    }
}

/** For a grid inside a bottom sheet: scrolling past its top or bottom must not drag the sheet. */
@Composable
fun rememberStillSheetScroll(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
        override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
    }
}

/** How tall [ColorPhotoGrid] is with this many tiles in a bottom sheet with 20dp sides, to keep two grids at one height. */
@Composable
fun colorGridHeight(tiles: Int, columns: Int): Dp {
    val width = minOf(LocalConfiguration.current.screenWidthDp.dp, 640.dp) - 40.dp
    val tile = (width - 8.dp * (columns - 1)) / columns * 4f / 3f + 4.dp + with(LocalDensity.current) { 15.sp.toDp() } * 2
    val rows = ((tiles + columns - 1) / columns).coerceAtLeast(1)
    return tile * rows + 10.dp * (rows - 1) + 6.dp
}

/** The two or three column choice beside a color grid. */
@Composable
fun ColumnSwitch(columns: Int, onChange: (Int) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))) {
        listOf(2 to Icons.Filled.GridView, 3 to Icons.Filled.Apps).forEach { (n, icon) ->
            val on = columns == n
            Box(
                Modifier.size(40.dp, 34.dp).background(if (on) PlumFill else Color.Transparent)
                    .clickable(role = Role.Button) { onChange(n) }.semantics { selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = "$n columns", tint = if (on) Color.White else Plum, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Colors as equal-height photos with their names. [picked] draws the plum border; [ticks] adds the
 * round mark for screens where colors are chosen. The arrows at a photo's top left open it full.
 */
@Composable
fun ColorPhotoGrid(
    tiles: List<ColorTile>,
    columns: Int,
    picked: (String) -> Boolean,
    ticks: Boolean,
    onTap: (ColorTile) -> Unit,
    onExpand: (ColorTile) -> Unit,
    modifier: Modifier = Modifier,
    /** When set, each photo has a cart button at its bottom right. */
    onAdd: ((ColorTile) -> Unit)? = null,
    /** Index of the color to open the grid at. */
    startAt: Int = 0,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = rememberLazyGridState(initialFirstVisibleItemIndex = startAt),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(tiles, key = { _, t -> t.name }) { _, tile ->
            val on = picked(tile.name)
            val shape = RoundedCornerShape(12.dp)
            Column(
                Modifier.clickable { onTap(tile) }.semantics { selected = on; contentDescription = tile.name },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(shape).background(Blush)) {
                    if (tile.photo != null) {
                        PhotoImage(tile.photo, Modifier.fillMaxSize(), maxSide = 500)
                    } else if (!tile.isVideo) {
                        Box(Modifier.align(Alignment.Center)) { Swatch(tile.hex, 40) }
                    }
                    if (tile.isVideo) {
                        Box(Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color(0x80000000)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                    if (on) Box(Modifier.fillMaxSize().border(3.dp, Plum, shape))
                    if (ticks) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape)
                                .background(if (on) PlumFill else Color(0x55000000)).border(2.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                    if (tile.photo != null || tile.isVideo) {
                        Box(
                            Modifier.align(Alignment.TopStart).padding(6.dp).size(30.dp).clip(RoundedCornerShape(8.dp))
                                .background(Color(0x80000000)).clickable(role = Role.Button) { onExpand(tile) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.OpenInFull, contentDescription = if (tile.isVideo) "Play ${tile.name}" else "See full photo of ${tile.name}", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (onAdd != null) {
                        Box(
                            Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp).clip(CircleShape)
                                .background(PlumFill).border(1.dp, Color.White, CircleShape).clickable(role = Role.Button) { onAdd(tile) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.AddShoppingCart, contentDescription = "Add ${tile.name} to cart", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (tile.photoCount > 1) {
                        Text(
                            "${tile.photoCount} photos", color = Color.White, fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(8.dp))
                                .background(Color(0x80000000)).padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(
                    tile.name, fontSize = 12.sp, lineHeight = 15.sp, minLines = 2, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The full photo of one color after another: swipe or arrows to move, pinch or double tap to zoom. */
@Composable
fun ColorViewer(
    tiles: List<ColorTile>,
    start: ColorTile,
    buttonText: (ColorTile) -> String,
    picked: (String) -> Boolean,
    onPick: (ColorTile) -> Unit,
    onClose: () -> Unit,
    onAdd: ((ColorTile) -> Unit)? = null,
) {
    val shown = tiles.filter { it.photo != null }
    if (shown.isEmpty()) return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val pager = rememberPagerState(initialPage = shown.indexOfFirst { it.name == start.name }.coerceAtLeast(0)) { shown.size }
        val scope = rememberCoroutineScope()
        val at = pager.currentPage.coerceIn(0, shown.lastIndex)
        val tile = shown[at]
        // A dialog window can reach under the phone's navigation bar, so the viewer is a tall card that stays clear of it.
        val height = (LocalConfiguration.current.screenHeightDp * 0.82f).dp
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(height).clip(RoundedCornerShape(20.dp)).background(Color(0xFF141012))) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White) }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(tile.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("${at + 1} of ${shown.size}", color = Color(0xB3FFFFFF), fontSize = 12.sp)
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                key(shown[page].name) { ZoomableImage(shown[page].photo!!) }
            }
            if (onAdd != null) {
                Button(
                    onClick = { onAdd(tile) },
                    modifier = Modifier.fillMaxWidth().padding(start = 60.dp, end = 60.dp, top = 8.dp).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PlumFill, contentColor = Color.White),
                ) { Text("Add to cart", fontWeight = FontWeight.SemiBold) }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(at - 1) } }, enabled = at > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous color", tint = Color.White)
                }
                Button(
                    onClick = { onPick(tile) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (picked(tile.name)) PlumFill else Color(0xFF3A3236), contentColor = Color.White),
                ) { Text(buttonText(tile), fontWeight = FontWeight.SemiBold) }
                IconButton(onClick = { scope.launch { pager.animateScrollToPage(at + 1) } }, enabled = at < shown.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next color", tint = Color.White)
                }
            }
        }
    }
}
