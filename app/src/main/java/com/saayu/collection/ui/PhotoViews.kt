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
import com.saayu.collection.SaayuApp
import com.saayu.collection.ui.theme.Blush

/** Shows a saved saree photo, or a soft blank block while it loads. */
@Composable
fun PhotoImage(
    path: String,
    modifier: Modifier = Modifier,
    maxSide: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val app = LocalContext.current.applicationContext as SaayuApp
    val bitmap by produceState<ImageBitmap?>(null, path, maxSide) {
        value = app.container.photos.load(path, maxSide)
    }
    val b = bitmap
    if (b != null) {
        Image(b, contentDescription = null, modifier = modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(Blush))
    }
}
