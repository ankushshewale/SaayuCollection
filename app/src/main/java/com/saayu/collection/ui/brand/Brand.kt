package com.saayu.collection.ui.brand

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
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
    Image(painterResource(R.drawable.brand_emblem), contentDescription = NAME, modifier = modifier.backed(3.dp).width(width))

/** The lettering alone. */
@Composable
fun BrandWordmark(width: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.brand_wordmark), contentDescription = NAME, modifier = modifier.width(width))

/**
 * In dark, a quiet ivory patch behind the logo. The artwork itself is never recoloured: its burgundy
 * needs a light ground to be read.
 */
@Composable
private fun Modifier.backed(padding: Dp): Modifier =
    if (com.saayu.collection.ui.theme.isDarkNow()) background(Color(0xFFFBF7F4), RoundedCornerShape(padding * 3)).padding(padding) else this

/** Peacock above the lettering, as supplied. */
@Composable
fun BrandLockupVertical(width: Dp, modifier: Modifier = Modifier) =
    Image(painterResource(R.drawable.brand_lockup), contentDescription = NAME, modifier = modifier.backed(12.dp).width(width))

/** Peacock beside the lettering, for a later layout that has width but little height. */
@Composable
fun BrandLockupHorizontal(modifier: Modifier = Modifier, emblemWidth: Dp = 59.dp, wordmarkWidth: Dp = 140.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandEmblem(emblemWidth)
        BrandWordmark(wordmarkWidth)
    }
}
