package com.saayu.collection.ui.shipping

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.theme.Muted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

@Composable
fun rememberParcelImage(path: String, maxSide: Int): ImageBitmap? {
    val app = LocalContext.current.applicationContext as SaayuApp
    val image by produceState<ImageBitmap?>(null, path, maxSide) {
        value = withContext(Dispatchers.IO) { app.container.shipping.store.bitmap(path, maxSide)?.asImageBitmap() }
    }
    return image
}

/** The label photo with zoom, rotate and crop. They change the view only; the photo itself is never changed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelViewer(path: String, height: Dp) {
    val image = rememberParcelImage(path, 2048)
    var zoom by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }
    var turns by remember(path) { mutableStateOf(0) }
    var cropping by remember(path) { mutableStateOf(false) }
    var from by remember(path) { mutableStateOf(Offset.Zero) }
    var to by remember(path) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(Size.Zero) }

    fun reset() {
        zoom = 1f; offset = Offset.Zero; turns = 0; cropping = false
    }

    fun applyCrop() {
        val w = abs(to.x - from.x)
        val h = abs(to.y - from.y)
        if (w > 40f && h > 40f) {
            val k = min(box.width / w, box.height / h)
            val middle = Offset((from.x + to.x) / 2, (from.y + to.y) / 2)
            offset = (offset + Offset(box.width / 2, box.height / 2) - middle) * k
            zoom *= k
        }
        cropping = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(Color(0xFF3B3136)).clipToBounds()
                .pointerInput(path, cropping) {
                    box = Size(size.width.toFloat(), size.height.toFloat())
                    if (cropping) {
                        detectDragGestures(onDragStart = { from = it; to = it }) { change, _ -> change.consume(); to = change.position }
                    } else {
                        // One finger scrolls the page unless the photo is zoomed in; two fingers always zoom it.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.size > 1 || zoom > 1f) {
                                    zoom = (zoom * event.calculateZoom()).coerceIn(1f, 8f)
                                    offset = if (zoom == 1f) Offset.Zero else offset + event.calculatePan()
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                },
        ) {
            if (image != null) {
                val sideways = turns % 2 == 1
                Image(
                    image, contentDescription = "Parcel label photo", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        // A quarter turn needs the photo smaller to stay inside the box.
                        val fit = if (sideways) min(1f, size.height / size.width) else 1f
                        scaleX = zoom * fit; scaleY = zoom * fit
                        rotationZ = turns * 90f
                        translationX = offset.x; translationY = offset.y
                    },
                )
            }
            if (cropping) Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    Color.White, Offset(min(from.x, to.x), min(from.y, to.y)), Size(abs(to.x - from.x), abs(to.y - from.y)),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable
            fun tool(label: String, selected: Boolean = false, onClick: () -> Unit) =
                FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
            tool("Zoom +") { zoom = min(8f, zoom * 1.4f) }
            tool("Zoom \u2212") { zoom = (zoom / 1.4f).coerceAtLeast(1f); if (zoom == 1f) offset = Offset.Zero }
            tool("Rotate") { turns = (turns + 1) % 4 }
            tool(if (cropping) "Apply crop" else "Crop", cropping) { if (cropping) applyCrop() else { from = Offset.Zero; to = Offset.Zero; cropping = true } }
            tool("Reset view") { reset() }
        }
        Text(
            if (cropping) "Drag on the photo to mark the part to look at." else "View only: the original photo is kept unchanged.",
            color = Muted, fontSize = 12.sp,
        )
    }
}
