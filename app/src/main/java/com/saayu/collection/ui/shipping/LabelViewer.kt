package com.saayu.collection.ui.shipping

import androidx.compose.foundation.layout.heightIn
import com.saayu.collection.ui.theme.Button
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import com.saayu.collection.domain.LabelRegion
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import kotlin.math.min

@Composable
fun rememberParcelImage(path: String, maxSide: Int): ImageBitmap? {
    val app = LocalContext.current.applicationContext as SaayuApp
    val image by produceState<ImageBitmap?>(null, path, maxSide) {
        value = withContext(Dispatchers.IO) { app.container.shipping.store.bitmap(path, maxSide)?.asImageBitmap() }
    }
    return image
}

/**
 * The label photo with zoom and rotate, which change the view only; the photo itself is never changed.
 * With [onRead], a button reads just the part in view.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelViewer(path: String, height: Dp, reading: Boolean = false, onRead: ((LabelRegion) -> Unit)? = null) {
    val image = rememberParcelImage(path, 2048)
    var zoom by remember(path) { mutableFloatStateOf(1f) }
    var offset by remember(path) { mutableStateOf(Offset.Zero) }
    var turns by remember(path) { mutableStateOf(0) }
    var box by remember { mutableStateOf(Size.Zero) }
    // A quarter turn needs the photo smaller to stay inside the box.
    fun fit(width: Float, height: Float) = if (turns % 2 == 1) min(1f, height / width) else 1f

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(12.dp)).background(Color(0xFF3B3136)).clipToBounds()
                .onSizeChanged { box = Size(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(path) {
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
                },
        ) {
            if (image != null) {
                Image(
                    image, contentDescription = "Parcel label photo", contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        val k = fit(size.width, size.height)
                        scaleX = zoom * k; scaleY = zoom * k
                        rotationZ = turns * 90f
                        translationX = offset.x; translationY = offset.y
                    },
                )
            }
        }
        if (onRead != null) {
            Button(
                onClick = {
                    val shown = image ?: return@Button
                    LabelRegion.visible(
                        box.width, box.height, shown.width.toFloat(), shown.height.toFloat(),
                        zoom * fit(box.width, box.height), turns, offset.x, offset.y,
                    )?.let(onRead)
                },
                enabled = !reading && image != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(if (reading) "Reading\u2026" else "Read number from this view", fontWeight = FontWeight.Bold) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            @Composable
            fun tool(label: String, onClick: () -> Unit) = FilterChip(selected = false, onClick = onClick, label = { Text(label) })
            tool("Zoom +") { zoom = min(8f, zoom * 1.4f) }
            tool("Zoom \u2212") { zoom = (zoom / 1.4f).coerceAtLeast(1f); if (zoom == 1f) offset = Offset.Zero }
            tool("Rotate") { turns = (turns + 1) % 4 }
            tool("Reset") { zoom = 1f; offset = Offset.Zero; turns = 0 }
        }
        Text(
            if (onRead != null) "Fill the frame with the number and barcode. The photo is never changed."
            else "View only: the original photo is kept unchanged.",
            color = Muted, fontSize = 12.sp,
        )
    }
}
