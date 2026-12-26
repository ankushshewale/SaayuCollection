package com.saayu.collection.ui.brand

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.util.DisplayMetrics
import com.saayu.collection.R

/**
 * The lettering and wordmark of the pictures the app makes (label cards, group cards, invoices): the bundled
 * Open Sans and the approved artwork, never the phone's own font for the brand name. Letters Open Sans does
 * not have, such as Devanagari, still come from the phone's fonts.
 */
class CardType(private val context: Context) {
    val regular: Typeface by lazy { openSans(400) }
    val bold: Typeface by lazy { openSans(700) }

    /** The lettering "SAAYU'S COLLECTION" at its sharpest, as approved; never recoloured. */
    val wordmark: Bitmap by lazy {
        (context.resources.getDrawableForDensity(R.drawable.brand_wordmark, DisplayMetrics.DENSITY_XXXHIGH, null) as BitmapDrawable).bitmap
    }

    private fun openSans(weight: Int): Typeface {
        val font = Font.Builder(context.resources, R.font.open_sans).setWeight(weight).setFontVariationSettings("'wght' $weight").build()
        return Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build())
            .setStyle(font.style)
            .setSystemFallback("sans-serif")
            .build()
    }
}
