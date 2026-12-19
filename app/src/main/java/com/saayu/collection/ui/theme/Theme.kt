package com.saayu.collection.ui.theme

import androidx.compose.material3.MaterialTheme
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

@Composable
fun SaayuTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}
