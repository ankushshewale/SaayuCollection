package com.saayu.collection.ui.brand

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.saayu.collection.R

private const val NAME = "Saayu's Collection"

/** The peacock alone. Its height follows the width. */
@Composable
fun BrandEmblem(width: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.brand_emblem), contentDescription = NAME, modifier = modifier.width(width))

/** The lettering alone. */
@Composable
fun BrandWordmark(width: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.brand_wordmark), contentDescription = NAME, modifier = modifier.width(width))

/** Peacock above the lettering, as supplied. For light backgrounds only. */
@Composable
fun BrandLockupVertical(width: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.brand_lockup), contentDescription = NAME, modifier = modifier.width(width))

/** Peacock beside the lettering, for a later layout that has width but little height. */
@Composable
fun BrandLockupHorizontal(modifier: Modifier = Modifier, emblemWidth: Dp = 59.dp, wordmarkWidth: Dp = 140.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandEmblem(emblemWidth)
        BrandWordmark(wordmarkWidth)
    }
}
