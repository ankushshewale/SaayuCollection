package com.saayu.collection.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.saayu.collection.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Plum = Color(0xFF7A1F4B)
val PlumDark = Color(0xFF5E1438)
val Ink = Color(0xFF2A1B24)
val Muted = Color(0xFF6B5A63)
val Line = Color(0xFFEADFE4)
val Blush = Color(0xFFF1E4EA)
val Cream = Color(0xFFFBF7F4)
val Green = Color(0xFF2F6B4F)
val GreenSoft = Color(0xFFE3F1EC)
val Amber = Color(0xFF6B4600)
val AmberSoft = Color(0xFFFDF0D5)
val Grey = Color(0xFF5A5A5A)
val GreySoft = Color(0xFFEDEDED)
val Red = Color(0xFF9B1C1C)
val RedSoft = Color(0xFFFBE4E1)

private val colors = lightColorScheme(
    primary = Plum,
    onPrimary = Color.White,
    primaryContainer = Blush,
    onPrimaryContainer = PlumDark,
    secondaryContainer = Blush,
    onSecondaryContainer = PlumDark,
    background = Cream,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFF6EFF2),
    onSurfaceVariant = Muted,
    outline = Color(0xFFCDBFC6),
    outlineVariant = Line,
    error = Color(0xFF8A1C10),
)

/** Material's default text is wide and tall; this keeps the letters tight, with a normal line height. */
/** Open Sans, bundled as one variable font file so every weight works offline. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val OpenSans = FontFamily(
    listOf(400, 500, 600, 700).map { w ->
        Font(
            R.font.open_sans,
            weight = FontWeight(w),
            variationSettings = FontVariation.Settings(FontVariation.weight(w)),
        )
    },
)

private fun tight(t: TextStyle) = t.copy(fontFamily = OpenSans, letterSpacing = 0.sp, lineHeight = 1.3.em)

private val base = Typography()
private val typography = Typography(
    displayLarge = tight(base.displayLarge), displayMedium = tight(base.displayMedium), displaySmall = tight(base.displaySmall),
    headlineLarge = tight(base.headlineLarge), headlineMedium = tight(base.headlineMedium), headlineSmall = tight(base.headlineSmall),
    titleLarge = tight(base.titleLarge), titleMedium = tight(base.titleMedium), titleSmall = tight(base.titleSmall),
    bodyLarge = tight(base.bodyLarge), bodyMedium = tight(base.bodyMedium), bodySmall = tight(base.bodySmall),
    labelLarge = tight(base.labelLarge), labelMedium = tight(base.labelMedium), labelSmall = tight(base.labelSmall),
)

/** Text is drawn 10% smaller than the phone's font size setting, so the whole app is a little more compact. */
private const val TEXT_SCALE = 0.9f

@Composable
fun SaayuTheme(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * TEXT_SCALE)) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}
