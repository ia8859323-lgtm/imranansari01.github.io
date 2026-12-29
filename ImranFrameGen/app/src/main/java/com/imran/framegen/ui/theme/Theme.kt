package com.imran.framegen.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF090D16)
val CardDark = Color(0xFF111827)
val SurfaceDark = Color(0xFF182235)
val BorderDark = Color(0xFF26334D)
val MintGlow = Color(0xFF00E5A0)
val MintDim = Color(0xFF059669)
val CyanAccent = Color(0xFF38BDF8)
val AmberWarn = Color(0xFFFBBF24)
val RoseAlert = Color(0xFFFB7185)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val GamingColorScheme = darkColorScheme(
    primary = MintGlow,
    onPrimary = BgDark,
    secondary = CyanAccent,
    onSecondary = BgDark,
    background = BgDark,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    error = RoseAlert
)

@Composable
fun FrameGenTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GamingColorScheme,
        content = content
    )
}
