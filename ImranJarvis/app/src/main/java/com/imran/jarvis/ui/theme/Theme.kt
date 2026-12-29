package com.imran.jarvis.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SpaceBg = Color(0xFF050A14)
val PanelDark = Color(0xFF0B1424)
val CardSlate = Color(0xFF101D33)
val BorderCyan = Color(0xFF1E3A5F)
val ArcCyan = Color(0xFF00E5FF)
val ArcBlue = Color(0xFF38BDF8)
val OkEmerald = Color(0xFF10B981)
val WarnAmber = Color(0xFFFBBF24)
val AlertRose = Color(0xFFFB7185)
val TextHi = Color(0xFFF1F5F9)
val TextMid = Color(0xFF94A3B8)

private val JarvisScheme = darkColorScheme(
    primary = ArcCyan,
    onPrimary = SpaceBg,
    secondary = ArcBlue,
    onSecondary = SpaceBg,
    background = SpaceBg,
    onBackground = TextHi,
    surface = PanelDark,
    onSurface = TextHi,
    error = AlertRose
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisScheme,
        content = content
    )
}
