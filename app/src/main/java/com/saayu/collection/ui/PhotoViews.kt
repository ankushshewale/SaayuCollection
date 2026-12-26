package com.saayu.collection.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.theme.Blush

/** Shows a saved saree photo, or a soft blank block while it loads. */
@Composable
fun PhotoImage(
    path: String,
    modifier: Modifier = Modifier,
    maxSide: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
    /** Shown instead of the blank block when the file cannot be read. */
    onMissing: (@Composable () -> Unit)? = null,
    /** The size of a cropped box on screen, to decode no more pixels than it shows. */
    fill: DpSize? = null,
) {
    val app = LocalContext.current.applicationContext as SaayuApp
    val box = fill?.let { with(LocalDensity.current) { IntSize(it.width.roundToPx(), it.height.roundToPx()) } }
    val photos = app.container.photos
    // A picture already in memory shows in the first frame, without a blank block before it.
    val loaded by produceState(photos.cached(path, maxSide, box)?.let { path to it as ImageBitmap? }, path, maxSide, box) {
        value = path to photos.load(path, maxSide, box)
    }
    val b = loaded?.second
    if (b != null) {
        Image(b, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else if (onMissing != null && loaded?.first == path) {
        onMissing()
    } else {
        Box(modifier.background(Blush))
    }
}
