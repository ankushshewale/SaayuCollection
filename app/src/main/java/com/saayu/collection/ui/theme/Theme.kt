package com.saayu.collection.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.material3.darkColorScheme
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

/** The burgundy itself, for places that look the same in light and dark: drawing on photos and saved pictures. */
val Burgundy = Color(0xFF79051C)
val BurgundyDark = Color(0xFF5E0415)

/** The app's own colours. [Plum] is for words, icons and outlines; [PlumFill] is for filled areas with white words. */
private class Palette(
    val plum: Color, val plumDark: Color, val plumFill: Color, val ink: Color, val muted: Color, val line: Color,
    val blush: Color, val cream: Color, val green: Color, val greenSoft: Color, val amber: Color, val amberSoft: Color,
    val grey: Color, val greySoft: Color, val red: Color, val redSoft: Color,
)

private val light = Palette(
    plum = Burgundy, plumDark = BurgundyDark, plumFill = Burgundy,
    ink = Color(0xFF2A1B24), muted = Color(0xFF6B5A63), line = Color(0xFFEADFE4),
    blush = Color(0xFFF6E4E6), cream = Color(0xFFFBF7F4),
    green = Color(0xFF2F6B4F), greenSoft = Color(0xFFE3F1EC), amber = Color(0xFF6B4600), amberSoft = Color(0xFFFDF0D5),
    grey = Color(0xFF5A5A5A), greySoft = Color(0xFFEDEDED), red = Color(0xFF9B1C1C), redSoft = Color(0xFFFBE4E1),
)

private val dark = Palette(
    plum = Color(0xFFF4A9B8), plumDark = Color(0xFFFFD9E0), plumFill = Color(0xFF9B1C38),
    ink = Color(0xFFF2E9ED), muted = Color(0xFFB9A8B0), line = Color(0xFF3A2F35),
    blush = Color(0xFF3B2028), cream = Color(0xFF171114),
    green = Color(0xFF9BD8BB), greenSoft = Color(0xFF1B3329), amber = Color(0xFFF3CD7C), amberSoft = Color(0xFF3A2E12),
    grey = Color(0xFFCFC6CA), greySoft = Color(0xFF332C30), red = Color(0xFFFFB4AB), redSoft = Color(0xFF43201D),
)

private val LocalPalette = staticCompositionLocalOf { light }

val Plum: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.plum
val PlumDark: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.plumDark
val PlumFill: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.plumFill
val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
val Line: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.line
val Blush: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.blush
val Cream: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.cream
val Green: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.green
val GreenSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.greenSoft
val Amber: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.amber
val AmberSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.amberSoft
val Grey: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.grey
val GreySoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.greySoft
val Red: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.red
val RedSoft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.redSoft

private val lightColors = lightColorScheme(
    primary = light.plum,
    onPrimary = Color.White,
    primaryContainer = light.blush,
    onPrimaryContainer = light.plumDark,
    secondaryContainer = light.blush,
    onSecondaryContainer = light.plumDark,
    background = light.cream,
    onBackground = light.ink,
    surface = Color.White,
    onSurface = light.ink,
    surfaceVariant = Color(0xFFF6EFF2),
    onSurfaceVariant = light.muted,
    outline = Color(0xFFCDBFC6),
    outlineVariant = light.line,
    error = Color(0xFFB3261E),
)

private val darkColors = darkColorScheme(
    primary = dark.plum,
    onPrimary = Color(0xFF3B0716),
    primaryContainer = dark.blush,
    onPrimaryContainer = dark.plumDark,
    secondaryContainer = dark.blush,
    onSecondaryContainer = dark.plumDark,
    background = dark.cream,
    onBackground = dark.ink,
    surface = Color(0xFF221A1F),
    onSurface = dark.ink,
    surfaceVariant = Color(0xFF2C2329),
    onSurfaceVariant = dark.muted,
    outline = Color(0xFF7A6871),
    outlineVariant = dark.line,
    error = dark.red,
    onError = dark.redSoft,
    // Sheets, menus, dialogs and the bottom bar use these.
    surfaceContainerLowest = Color(0xFF120D10),
    surfaceContainerLow = Color(0xFF1E171B),
    surfaceContainer = Color(0xFF221A1F),
    surfaceContainerHigh = Color(0xFF2A2126),
    surfaceContainerHighest = Color(0xFF332A2F),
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

/** Whether to draw dark. Follows the Appearance setting too, which changes the app's night mode. */
@Composable
fun isDarkNow(): Boolean = !com.saayu.collection.data.Appearance.LIGHT_ONLY && isSystemInDarkTheme()

@Composable
fun SaayuTheme(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val night = isDarkNow()
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * TEXT_SCALE), LocalPalette provides if (night) dark else light) {
        MaterialTheme(colorScheme = if (night) darkColors else lightColors, typography = typography, content = content)
    }
}
