package com.imran.codebook.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SpaceBg = Color(0xFF060B16)
val PanelDark = Color(0xFF0B1426)
val CardSlate = Color(0xFF101C33)
val CodeBg = Color(0xFF040914)
val BorderGlow = Color(0xFF1E3A5F)

val CyanGlow = Color(0xFF22D3EE)
val BlueGlow = Color(0xFF38BDF8)
val VioletGlow = Color(0xFFA78BFA)
val EmeraldOk = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val RoseErr = Color(0xFFF43F5E)

val TextHi = Color(0xFFF1F5F9)
val TextMid = Color(0xFF94A3B8)

private val BookDarkScheme = darkColorScheme(
    primary = CyanGlow,
    secondary = VioletGlow,
    tertiary = EmeraldOk,
    background = SpaceBg,
    surface = PanelDark,
    onPrimary = SpaceBg,
    onSecondary = SpaceBg,
    onBackground = TextHi,
    onSurface = TextHi
)

@Composable
fun CodeVisualTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BookDarkScheme,
        content = content
    )
}
